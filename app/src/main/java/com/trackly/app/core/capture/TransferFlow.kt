package com.trackly.app.core.capture

/**
 * 判断“刚在微信里转完账”。微信的转账页面读不到文字，只能看页面切换的先后：
 * 填金额的转账页 → 付款弹窗 → 结果页（2026-12 在微信 8.0.80 上实测）。中途去了别的页面，或者隔得太久，都不算。
 *
 * 宁可漏掉也不误判：认定转完账之后会去截一次屏，不能截到无关的页面，更不能截到输密码的弹窗。
 */
class TransferFlow {
    private enum class Stage { IDLE, FILLING, PAYING }

    private var stage = Stage.IDLE
    private var since = 0L

    /** 切换到了一个页面。[page] 是页面的类名（不含包名）。返回 true 表示这是转账完成后的结果页。 */
    fun onPage(app: PaymentApp, page: String, at: Long): Boolean {
        val expired = stage != Stage.IDLE && at - since > MAX_DURATION
        if (app != PaymentApp.WECHAT || expired) stage = Stage.IDLE
        if (app != PaymentApp.WECHAT) return false
        when {
            page.startsWith(TRANSFER_PAGE) && page.isActivity() -> {
                // 付款弹窗关掉时转账页会重新得到焦点：仍算在付款，等结果页
                if (stage == Stage.IDLE) {
                    stage = Stage.FILLING
                    since = at
                }
            }
            // 弹窗的类名是混淆过的短名字（实测是 k2），不以 UI、Activity 结尾
            !page.isActivity() -> if (stage == Stage.FILLING) stage = Stage.PAYING
            else -> {
                val finished = stage == Stage.PAYING && page == RESULT_PAGE
                stage = Stage.IDLE
                return finished
            }
        }
        return false
    }

    private fun String.isActivity() = endsWith("UI") || endsWith("Activity")

    companion object {
        /** 转账页：RemittanceAdapterUI、RemittanceUI。 */
        private const val TRANSFER_PAGE = "Remittance"

        /** 结果页用的是微信的通用容器，单看它分不出是什么页面（钱包也用它），所以要看前面的顺序。 */
        const val RESULT_PAGE = "UIPageFragmentActivity"
        private const val MAX_DURATION = 5 * 60_000L
    }
}
