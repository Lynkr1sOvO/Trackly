package com.trackly.app.core.capture

import kotlin.math.max
import kotlin.math.min

/**
 * 同一张截图换几种处理方式（原样、灰度加对比度、放大）各识别一遍，按位置对上同一行文字，
 * 取多数一致的读法。文字识别认错字往往只在某一种处理方式下出现（“杭州深度求索”放大后认成“杭州深食求索”），
 * 三次里有两次一样就以它为准。
 */
object OcrVote {

    /** 第一遍是基准：行的位置和条数都以它为准，其余几遍只用来投票改字。 */
    fun merge(passes: List<List<TextPiece>>): List<TextPiece> {
        val base = passes.firstOrNull() ?: return emptyList()
        val others = passes.drop(1)
        return base.map { piece ->
            val readings = listOf(piece.text) + others.mapNotNull { pass -> pass.bestMatch(piece)?.text }
            piece.copy(text = vote(readings))
        }
    }

    /**
     * 整行有两次以上一样就用它；否则长度都一样时逐字取多数；都不成立时用第一个（基准）。
     */
    fun vote(readings: List<String>): String {
        val first = readings.first()
        if (readings.size < 3) return first
        readings.groupingBy { it }.eachCount()
            .filter { it.value >= 2 }
            .maxByOrNull { it.value }
            ?.let { return it.key }
        if (readings.any { it.length != first.length }) return first
        return buildString(first.length) {
            for (i in first.indices) {
                val chars = readings.map { it[i] }
                val winner = chars.groupingBy { it }.eachCount().filter { it.value >= 2 }.keys.firstOrNull()
                append(winner ?: chars.first())
            }
        }
    }

    private fun List<TextPiece>.bestMatch(target: TextPiece): TextPiece? =
        map { it to overlap(it, target) }
            .filter { it.second >= MIN_OVERLAP }
            .maxByOrNull { it.second }
            ?.first

    /** 两个框的交并比。 */
    private fun overlap(a: TextPiece, b: TextPiece): Float {
        val width = min(a.right, b.right) - max(a.left, b.left)
        val height = min(a.bottom, b.bottom) - max(a.top, b.top)
        if (width <= 0 || height <= 0) return 0f
        val intersection = width.toFloat() * height
        val union = area(a) + area(b) - intersection
        return if (union <= 0f) 0f else intersection / union
    }

    private fun area(piece: TextPiece) = (piece.right - piece.left).toFloat() * (piece.bottom - piece.top)

    private const val MIN_OVERLAP = 0.5f
}
