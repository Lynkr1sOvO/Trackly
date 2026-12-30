package com.trackly.app.feature.capture

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.net.Uri
import android.os.Build
import androidx.core.graphics.createBitmap
import androidx.core.graphics.get
import androidx.core.graphics.scale
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.trackly.app.core.capture.OcrText
import com.trackly.app.core.capture.OcrVote
import com.trackly.app.core.capture.TextPiece
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.min

/** 读一张已经在内存里的图片（无障碍服务截到的转账结果页）。读完会回收这张图片。 */
fun interface BitmapReader {
    suspend fun read(bitmap: Bitmap): List<TextPiece>
}

/** 从一张截图里读出带位置的文字行。测试时换成假实现。 */
fun interface ScreenshotReader {
    /** 读不了图片时抛出 IOException。 */
    suspend fun read(uri: Uri): List<TextPiece>
}

/**
 * 用 ML Kit 中文离线模型识别截图。模型打包在安装包里，不需要谷歌服务，也不联网
 * （Trackly 没有网络权限，ML Kit 自带的统计上报发不出去）。
 *
 * 深色模式的截图（黑底白字）识别错字明显更多，先反色成白底黑字再识别。
 */
class MlKitScreenshotReader(private val context: Context) : ScreenshotReader, BitmapReader {
    private val recognizer by lazy { TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build()) }

    override suspend fun read(uri: Uri): List<TextPiece> = withContext(Dispatchers.Default) { read(decode(uri)) }

    override suspend fun read(bitmap: Bitmap): List<TextPiece> = withContext(Dispatchers.Default) {
        val base = if (isDark(bitmap)) invert(bitmap).also { bitmap.recycle() } else bitmap
        try {
            // 三种处理方式各识别一遍再投票：单次识别在不同处理下认错的字不一样（每遍一两百毫秒）
            val scale = min(ENLARGE, MAX_ENLARGED_HEIGHT.toFloat() / base.height)
            val passes = listOf(
                recognize(base),
                withVariant(contrasted(base)) { recognize(it) },
                withVariant(enlarged(base, scale)) { recognize(it, scale) },
            )
            OcrVote.merge(passes)
        } finally {
            base.recycle()
        }
    }

    /** 识别一张图；[scale] 是相对原图的放大倍数，坐标换算回原图。 */
    private suspend fun recognize(bitmap: Bitmap, scale: Float = 1f): List<TextPiece> {
        val text = recognizer.process(InputImage.fromBitmap(bitmap, 0)).await()
        return text.textBlocks.flatMap { it.lines }.mapNotNull { line ->
            val box = line.boundingBox ?: return@mapNotNull null
            TextPiece(
                OcrText.normalize(line.text),
                (box.left / scale).toInt(),
                (box.top / scale).toInt(),
                (box.right / scale).toInt(),
                (box.bottom / scale).toInt(),
            )
        }
    }

    private suspend fun withVariant(variant: Bitmap?, block: suspend (Bitmap) -> List<TextPiece>): List<TextPiece> {
        variant ?: return emptyList()
        return try {
            block(variant)
        } finally {
            variant.recycle()
        }
    }

    /** 灰度并拉高对比度。 */
    private fun contrasted(source: Bitmap): Bitmap {
        val contrast = 1.3f
        val offset = 128f * (1 - contrast)
        val matrix = ColorMatrix().apply { setSaturation(0f) }
        matrix.postConcat(
            ColorMatrix(
                floatArrayOf(
                    contrast, 0f, 0f, 0f, offset,
                    0f, contrast, 0f, 0f, offset,
                    0f, 0f, contrast, 0f, offset,
                    0f, 0f, 0f, 1f, 0f,
                ),
            ),
        )
        return filtered(source, matrix)
    }

    /** 放大一些再识别。超长截图放大后太占内存：放大倍数受总高度限制，放大不了多少就跳过这一遍。 */
    private fun enlarged(source: Bitmap, scale: Float): Bitmap? {
        if (scale < MIN_ENLARGE) return null
        return source.scale((source.width * scale).toInt(), (source.height * scale).toInt())
    }

    /** 解码成可读像素的位图；超长截图按比例缩小，免得占太多内存（模型本身也会缩小）。 */
    private fun decode(uri: Uri): Bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val scale = min(1f, min(MAX_WIDTH.toFloat() / info.size.width, MAX_HEIGHT.toFloat() / info.size.height))
            if (scale < 1f) decoder.setTargetSize((info.size.width * scale).toInt(), (info.size.height * scale).toInt())
        }
    } else {
        context.contentResolver.openInputStream(uri).use { stream -> BitmapFactory.decodeStream(stream) }
            ?: throw IOException("Cannot decode image")
    }

    /** 抽样估算整张图的平均亮度。 */
    private fun isDark(bitmap: Bitmap): Boolean {
        val stepX = maxOf(1, bitmap.width / SAMPLES)
        val stepY = maxOf(1, bitmap.height / SAMPLES)
        var total = 0.0
        var count = 0
        for (y in 0 until bitmap.height step stepY) {
            for (x in 0 until bitmap.width step stepX) {
                val color = bitmap[x, y]
                val r = (color shr 16) and 0xFF
                val g = (color shr 8) and 0xFF
                val b = color and 0xFF
                total += 0.299 * r + 0.587 * g + 0.114 * b
                count++
            }
        }
        return count > 0 && total / count < DARK_LUMINANCE
    }

    private fun invert(source: Bitmap): Bitmap = filtered(
        source,
        ColorMatrix(
            floatArrayOf(
                -1f, 0f, 0f, 0f, 255f,
                0f, -1f, 0f, 0f, 255f,
                0f, 0f, -1f, 0f, 255f,
                0f, 0f, 0f, 1f, 0f,
            ),
        ),
    )

    private fun filtered(source: Bitmap, matrix: ColorMatrix): Bitmap {
        val result = createBitmap(source.width, source.height)
        Canvas(result).drawBitmap(source, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(matrix) })
        return result
    }

    private companion object {
        const val ENLARGE = 1.4f
        const val MIN_ENLARGE = 1.15f
        const val MAX_ENLARGED_HEIGHT = 4400
        const val MAX_WIDTH = 1600
        const val MAX_HEIGHT = 8000
        const val SAMPLES = 48
        /** 0–255 的平均亮度低于它就当作深色模式。浅色页面（白底、浅灰底）都在 200 以上。 */
        const val DARK_LUMINANCE = 100.0
    }
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { continuation.resume(it) }
    addOnFailureListener { continuation.resumeWithException(it) }
    addOnCanceledListener { continuation.cancel() }
}
