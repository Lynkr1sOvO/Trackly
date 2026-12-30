package com.trackly.app.feature.capture

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.trackly.app.TracklyApp
import com.trackly.app.core.capture.CaptureSource
import com.trackly.app.core.capture.CaptureStatus
import com.trackly.app.core.capture.PageKind
import com.trackly.app.core.capture.ParsedPayment
import com.trackly.app.core.capture.PaymentApp
import com.trackly.app.core.data.CaptureRepository
import com.trackly.app.core.database.dao.TransactionDao
import com.trackly.app.core.model.TransactionType
import com.trackly.app.navigation.ExternalAction
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.koin.core.context.stopKoin
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** 通知的内容和按钮，以及在后台按“记下”直接入账（真机上要真实付款才能触发，这里在电脑上验证）。 */
@RunWith(AndroidJUnit4::class)
@Config(application = TracklyApp::class, qualifiers = "zh-rCN")
class CaptureNotifierTest {
    private val app: Application = ApplicationProvider.getApplicationContext()

    @After
    fun tearDown() {
        stopKoin()
    }

    private fun notifications() = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications

    private fun Notification.title() = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()

    private fun Notification.text() = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()

    /** “记下”在后台线程里入账：一边推进主线程，一边等它完成。 */
    private fun waitUntil(condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            Thread.sleep(50)
        }
    }

    @Test
    fun notificationOffersRecordAndEditAndRecordsInTheBackground() = runBlocking {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val koin = GlobalContext.get()
        val captures = koin.get<CaptureRepository>()
        val notifier = koin.get<CaptureNotifier>()
        val capture = captures.ingest(
            ParsedPayment(PaymentApp.WECHAT, PageKind.PAYMENT_SUCCESS, TransactionType.EXPENSE, 2_800, "瑞幸咖啡"),
            CaptureSource.ACCESSIBILITY,
        ).capture

        assertTrue(notifier.notify(captures.describe(capture)))
        val posted = notifications().single()
        assertEquals("微信付款 ¥28.00", posted.title())
        assertEquals("瑞幸咖啡 · 餐饮 · 饮品 · 微信", posted.text())
        assertEquals(listOf("记下", "修改"), posted.actions.map { it.title.toString() })
        // 锁屏上只显示“识别到一笔付款”
        assertEquals(Notification.VISIBILITY_PRIVATE, posted.visibility)
        assertEquals("识别到一笔付款", posted.publicVersion.title())

        // 按“记下”：后台入账，不打开 App
        app.sendBroadcast(
            Intent(app, CaptureActionReceiver::class.java)
                .setAction(CaptureActionReceiver.ACTION_RECORD)
                .putExtra(ExternalAction.EXTRA_CAPTURE_ID, capture.id),
        )
        waitUntil { notifications().singleOrNull()?.title()?.startsWith("已记下") == true }
        assertEquals(CaptureStatus.RECORDED, captures.get(capture.id)?.status)
        val record = koin.get<TransactionDao>().getAll().single()
        assertEquals(2_800L, record.amount)
        assertEquals("瑞幸咖啡", record.note)
        assertEquals("已记下 ¥28.00", notifications().single().title())
    }

    @Test
    fun noRecordButtonWithoutACategory() = runBlocking {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val koin = GlobalContext.get()
        val captures = koin.get<CaptureRepository>()
        val capture = captures.ingest(
            ParsedPayment(PaymentApp.ALIPAY, PageKind.PAYMENT_SUCCESS, TransactionType.EXPENSE, 1_000, "张记小卖部"),
            CaptureSource.ACCESSIBILITY,
        ).capture
        koin.get<CaptureNotifier>().notify(captures.describe(capture))
        val posted = notifications().single()
        assertEquals("支付宝付款 ¥10.00", posted.title())
        assertEquals(listOf("修改"), posted.actions.map { it.title.toString() })
    }

    @Test
    fun unreadableTransferRemindsToRecordItByHand() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertTrue(GlobalContext.get().get<CaptureNotifier>().remindTransfer(1_234L))
        val posted = notifications().single()
        assertEquals("刚在微信转了一笔账", posted.title())
        val intent = shadowOf(posted.contentIntent).savedIntent
        assertEquals(ExternalAction.RecordTransfer(1_234L), ExternalAction.from(intent))
    }

    @Test
    fun nothingIsPostedWithoutNotificationPermission() = runBlocking {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val koin = GlobalContext.get()
        val captures = koin.get<CaptureRepository>()
        val capture = captures.ingest(
            ParsedPayment(PaymentApp.WECHAT, PageKind.PAYMENT_SUCCESS, TransactionType.EXPENSE, 2_800, "瑞幸咖啡"),
            CaptureSource.ACCESSIBILITY,
        ).capture
        assertFalse(koin.get<CaptureNotifier>().notify(captures.describe(capture)))
        assertEquals(0, notifications().size)
    }
}
