package com.trackly.app.feature.capture

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.trackly.app.MainActivity
import com.trackly.app.R
import com.trackly.app.core.capture.PaymentApp
import com.trackly.app.core.data.DescribedCapture
import com.trackly.app.core.model.TransactionType
import com.trackly.app.core.util.MoneyFormatter
import com.trackly.app.navigation.ExternalAction

/**
 * “识别到一笔付款”的通知。按钮“记下”在后台按推荐入账（只在推荐出了账户和分类时显示），
 * “修改”和点通知本身都打开预填好的记账页。锁屏上只显示“识别到一笔付款”，不露出金额和商户。
 */
class CaptureNotifier(private val context: Context) {
    private val manager = NotificationManagerCompat.from(context)

    fun canNotify(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** 发出提醒；没有通知权限、没能发出时返回 false（识别记录仍在首页的“待确认”里）。 */
    fun notify(described: DescribedCapture): Boolean {
        if (!canNotify()) return false
        ensureChannel()
        val capture = described.capture
        val open = openIntent(capture.id)
        val details = listOfNotNull(
            capture.merchant.ifBlank { null },
            categoryLabel(described) ?: context.getString(R.string.capture_choose_category),
            described.account?.name,
        ).joinToString(" · ")
        val builder = baseBuilder(capture.id)
            .setContentTitle(title(capture.app, capture.type, capture.amount))
            .setContentText(details)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setPublicVersion(
                baseBuilder(capture.id)
                    .setContentTitle(context.getString(R.string.capture_public_title))
                    .build(),
            )
        if (described.suggestion.complete) {
            builder.addAction(0, context.getString(R.string.capture_action_record), recordIntent(capture.id))
        }
        builder.addAction(0, context.getString(R.string.capture_action_edit), open)
        return post(capture.id, builder)
    }

    /** 微信转完账但没认出金额：提醒用户自己记，点开是填好时间和微信账户的记账页。 */
    fun remindTransfer(occurredAt: Long): Boolean {
        if (!canNotify()) return false
        ensureChannel()
        val open = PendingIntent.getActivity(
            context,
            TRANSFER_REQUEST,
            Intent(context, MainActivity::class.java)
                .setAction(ExternalAction.ACTION_RECORD_TRANSFER)
                .putExtra(ExternalAction.EXTRA_OCCURRED_AT, occurredAt),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_trackly)
            .setColor(ContextCompat.getColor(context, R.color.brand))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentTitle(context.getString(R.string.capture_transfer_title))
            .setContentText(context.getString(R.string.capture_transfer_text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
        return post(TRANSFER_TAG, TRANSFER_REQUEST, builder)
    }

    /** “记下”之后换成一条安静的“已记下”，几秒后自动消失。 */
    fun notifyRecorded(described: DescribedCapture) {
        if (!canNotify()) return
        val capture = described.capture
        val builder = baseBuilder(capture.id)
            .setContentTitle(context.getString(R.string.capture_recorded_title, MoneyFormatter.format(capture.amount)))
            .setContentText(listOfNotNull(capture.merchant.ifBlank { null }, categoryLabel(described)).joinToString(" · "))
            .setSilent(true)
            .setTimeoutAfter(RECORDED_TIMEOUT)
            .setAutoCancel(true)
        post(capture.id, builder)
    }

    fun cancel(captureId: Long) = manager.cancel(TAG, captureId.toInt())

    private fun post(captureId: Long, builder: NotificationCompat.Builder): Boolean = post(TAG, captureId.toInt(), builder)

    private fun post(tag: String, id: Int, builder: NotificationCompat.Builder): Boolean = try {
        manager.notify(tag, id, builder.build())
        true
    } catch (_: SecurityException) {
        // 通知权限刚被收回：识别记录仍在首页的“待确认”里
        false
    }

    private fun baseBuilder(captureId: Long) = NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_stat_trackly)
        .setColor(ContextCompat.getColor(context, R.color.brand))
        .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        .setGroup(GROUP)
        .setSortKey(captureId.toString())

    /** “微信付款 ¥28.00”“支付宝收入 ¥50.00”；认不出 App 时就是“付款 ¥28.00”。 */
    private fun title(app: PaymentApp, type: TransactionType, amount: Long): String {
        val appName = when (app) {
            PaymentApp.WECHAT -> context.getString(R.string.capture_app_wechat)
            PaymentApp.ALIPAY -> context.getString(R.string.capture_app_alipay)
            PaymentApp.OTHER -> ""
        }
        val res = if (type == TransactionType.INCOME) R.string.capture_title_income else R.string.capture_title_expense
        return context.getString(res, appName, MoneyFormatter.format(amount)).trim()
    }

    private fun categoryLabel(described: DescribedCapture): String? {
        val category = described.category ?: return null
        return listOfNotNull(category.name, described.subcategory?.name).joinToString(" · ")
    }

    private fun openIntent(captureId: Long): PendingIntent = PendingIntent.getActivity(
        context,
        captureId.toInt(),
        Intent(context, MainActivity::class.java)
            .setAction(ExternalAction.ACTION_OPEN_CAPTURE)
            .putExtra(ExternalAction.EXTRA_CAPTURE_ID, captureId),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun recordIntent(captureId: Long): PendingIntent = PendingIntent.getBroadcast(
        context,
        captureId.toInt(),
        Intent(context, CaptureActionReceiver::class.java)
            .setAction(CaptureActionReceiver.ACTION_RECORD)
            .putExtra(ExternalAction.EXTRA_CAPTURE_ID, captureId),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun ensureChannel() {
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_HIGH)
                .setName(context.getString(R.string.capture_channel_name))
                .setDescription(context.getString(R.string.capture_channel_description))
                .build(),
        )
    }

    companion object {
        const val CHANNEL_ID = "captures"
        private const val TAG = "capture"
        private const val TRANSFER_TAG = "transfer"
        private const val TRANSFER_REQUEST = 0
        private const val GROUP = "com.trackly.app.captures"
        private const val RECORDED_TIMEOUT = 4_000L
    }
}
