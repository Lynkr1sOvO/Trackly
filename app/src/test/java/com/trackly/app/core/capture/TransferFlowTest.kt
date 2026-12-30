package com.trackly.app.core.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 页面切换的顺序照真机记录（2026-12-15，微信 8.0.80，给好友转账）。 */
class TransferFlowTest {
    private val flow = TransferFlow()
    private var clock = 1_000L

    private fun page(name: String, app: PaymentApp = PaymentApp.WECHAT, after: Long = 1_000L): Boolean {
        clock += after
        return flow.onPage(app, name, clock)
    }

    @Test
    fun resultPageAfterThePaySheet() {
        val seen = listOf("LauncherUI", "RemittanceUI", "k2", "UIPageFragmentActivity", "LauncherUI").map { page(it) }
        assertEquals(listOf(false, false, false, true, false), seen)
    }

    @Test
    fun transferPageRegainingFocusDoesNotMatter() {
        assertFalse(page("RemittanceAdapterUI"))
        assertFalse(page("RemittanceUI"))
        assertFalse(page("k2"))
        // 付款弹窗收起时，转账页可能重新得到焦点
        assertFalse(page("RemittanceUI"))
        assertTrue(page("UIPageFragmentActivity"))
    }

    @Test
    fun walletPageAloneIsNotATransfer() {
        // 钱包也用 UIPageFragmentActivity
        assertFalse(page("MallIndexUIv2"))
        assertFalse(page("UIPageFragmentActivity"))
    }

    @Test
    fun cancelledTransferIsForgotten() {
        page("RemittanceUI")
        page("k2")
        // 取消付款，回到聊天，再去看钱包
        page("RemittanceUI")
        page("LauncherUI")
        assertFalse(page("UIPageFragmentActivity"))
    }

    @Test
    fun resultIsReportedOnce() {
        page("RemittanceUI")
        page("k2")
        assertTrue(page("UIPageFragmentActivity"))
        assertFalse(page("UIPageFragmentActivity"))
    }

    @Test
    fun tooSlowOrFromAnotherAppDoesNotCount() {
        page("RemittanceUI")
        page("k2")
        assertFalse(page("UIPageFragmentActivity", after = 6 * 60_000L))

        page("RemittanceUI")
        page("k2")
        assertFalse(page("UIPageFragmentActivity", app = PaymentApp.ALIPAY))
        assertFalse(page("UIPageFragmentActivity"))
    }
}
