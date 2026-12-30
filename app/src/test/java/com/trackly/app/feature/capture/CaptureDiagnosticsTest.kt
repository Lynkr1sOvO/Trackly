package com.trackly.app.feature.capture

import com.trackly.app.core.capture.CaptureSource
import com.trackly.app.core.capture.PaymentApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptureDiagnosticsTest {
    private var now = 1_000L
    private val diagnostics = CaptureDiagnostics(clock = { now })

    @Test
    fun nothingIsKeptWhileOff() {
        diagnostics.event(STATE, "WalletPayUI", windowId = 1)
        diagnostics.record(CaptureSource.ACCESSIBILITY, PaymentApp.WECHAT, listOf("支付成功"), null)
        assertTrue(diagnostics.events.value.isEmpty())
        assertTrue(diagnostics.entries.value.isEmpty())
    }

    @Test
    fun repeatedEventsAreCountedOnOneLine() {
        diagnostics.setEnabled(true)
        var sourceReads = 0
        diagnostics.event(STATE, "LauncherUI", windowId = 1)
        repeat(3) { diagnostics.event(CONTENT, "TextView", windowId = 1) { sourceReads++; "TextView vis" } }
        // 同类事件来自另一个窗口：另起一条
        diagnostics.event(CONTENT, "TextView", windowId = 2)
        now = 2_000L
        diagnostics.event(STATE, "WalletPayUI", windowId = 2)

        val events = diagnostics.events.value
        assertEquals(listOf("WalletPayUI", "TextView", "TextView", "LauncherUI"), events.map { it.className })
        assertEquals(listOf(1, 1, 3, 1), events.map { it.count })
        assertEquals(2_000L, events.first().at)
        // 来源节点只在开始新的一条时读一次
        assertEquals(1, sourceReads)
        assertEquals("TextView vis", events[2].source)
    }

    @Test
    fun windowsReadInTurnAreNotRecordedTwice() {
        diagnostics.setEnabled(true)
        val sheet = listOf("¥28.00", "支付成功")
        val page = listOf("美团", "订单详情")
        // 两个窗口轮流读到：最近几条里已经有同一窗口、一模一样的就不再记
        repeat(3) {
            diagnostics.record(CaptureSource.ACCESSIBILITY, PaymentApp.WECHAT, sheet, null, windowId = 1)
            diagnostics.record(CaptureSource.ACCESSIBILITY, PaymentApp.WECHAT, page, null, windowId = 2)
        }
        assertEquals(listOf(page, sheet), diagnostics.entries.value.map { it.lines })

        // 另一个窗口读到同样的文字（例如都是空的）也要记下来
        diagnostics.record(CaptureSource.ACCESSIBILITY, PaymentApp.WECHAT, sheet, null, windowId = 3)
        assertEquals(3, diagnostics.entries.value.first().windowId)

        // 同样的文字、不同的处理结果要记下来
        diagnostics.record(
            CaptureSource.ACCESSIBILITY, PaymentApp.WECHAT, sheet, null,
            outcome = CaptureDiagnostics.Outcome.NOTIFIED, windowId = 1,
        )
        assertEquals(CaptureDiagnostics.Outcome.NOTIFIED, diagnostics.entries.value.first().outcome)
    }

    @Test
    fun turningOffClearsEverything() {
        diagnostics.setEnabled(true)
        diagnostics.event(STATE, "WalletPayUI", windowId = 1)
        diagnostics.record(CaptureSource.ACCESSIBILITY, PaymentApp.WECHAT, listOf("支付成功"), null)
        diagnostics.setEnabled(false)
        assertTrue(diagnostics.events.value.isEmpty())
        assertTrue(diagnostics.entries.value.isEmpty())
    }

    private companion object {
        /** AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED / TYPE_WINDOW_CONTENT_CHANGED。 */
        const val STATE = 32
        const val CONTENT = 2048
    }
}
