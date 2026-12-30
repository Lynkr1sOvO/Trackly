package com.trackly.app.feature.capture

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Build
import android.provider.Settings
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.annotation.RequiresApi
import com.trackly.app.core.capture.AccessibilityText
import com.trackly.app.core.capture.CaptureSource
import com.trackly.app.core.capture.ParsedPayment
import com.trackly.app.core.capture.PaymentApp
import com.trackly.app.core.capture.PaymentPageParser
import com.trackly.app.core.capture.ScreenLines
import com.trackly.app.core.capture.TextPiece
import com.trackly.app.core.capture.TransferFlow
import com.trackly.app.core.data.CaptureRepository
import com.trackly.app.core.data.IngestResult
import com.trackly.app.core.data.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.koin.android.ext.android.inject
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.min

/**
 * 无障碍实时识别：只接收微信和支付宝的窗口变化（由 res/xml/payment_accessibility.xml 的 packageNames
 * 交给系统强制执行，其他 App 的内容根本收不到）。页面有变化时读出可见文字交给解析器，
 * 认出付款后存为待确认，并发通知请用户确认。
 *
 * 微信给个人转账的页面是例外：它的文字微信不给读。转完账后截一次结果页，在手机上识别，见 [readTransferResult]。
 *
 * 隐私：不写日志，不保存页面原文和截图；只有打开“识别诊断”时才在内存里留最近读到的文字和页面事件。
 */
class PaymentAccessibilityService : AccessibilityService() {
    private val captures: CaptureRepository by inject()
    private val notifier: CaptureNotifier by inject()
    private val diagnostics: CaptureDiagnostics by inject()
    private val settings: SettingsRepository by inject()
    private val bitmapReader: BitmapReader by inject()

    /**
     * 任何意外都不能让进程崩溃：进程一崩，系统就把服务记成“已崩溃”不再连接，要用户在设置里关掉再打开才恢复。
     * 出错只记进识别诊断。一次只检查一个页面，去重用的 lastKey 不用加锁。
     */
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default.limitedParallelism(1) +
            CoroutineExceptionHandler { _, error -> diagnostics.recordFailure(CaptureSource.ACCESSIBILITY, error) },
    )

    /**
     * 页面有变化的信号，只留最新一个。检查完一次、隔一小段时间再处理下一个：页面一直在动时也会定期读，
     * 不会像“等页面停下来再读”那样错过只停留一两秒的支付成功弹窗。
     */
    private val changes = Channel<Unit>(Channel.CONFLATED)
    private var lastKey: String? = null
    private var lastKeyAt = 0L

    /** 最近一次页面切换到的页面类名，只用于识别诊断。 */
    @Volatile
    private var lastPage: String? = null

    /**
     * 最近几个事件的来源节点。微信把页面外层容器的节点挡掉了（没有类名、标成看不到、没有子节点），
     * 从窗口根节点往下读不到任何内容；事件来源的节点却是正常的，所以从它们读。在主线程收集，读取协程取走。
     */
    private val recentSources = ArrayDeque<AccessibilityNodeInfo>()

    /** 每个窗口里已知的内容起点：事件来源往上能找到的最外层节点。只在读取协程里用。 */
    private val anchors = mutableMapOf<Int, MutableList<AccessibilityNodeInfo>>()

    /** 按页面切换顺序判断是不是刚转完账。只在主线程用。 */
    private val transferFlow = TransferFlow()
    private var transferJob: Job? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        running = true
        scope.launch {
            for (change in changes) {
                delay(RENDER_DELAY)
                inspectSafely()
                delay(MIN_INTERVAL)
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || PaymentApp.fromPackage(event.packageName?.toString()) == PaymentApp.OTHER) return
        val type = event.eventType
        val className = event.className?.toString()?.substringAfterLast('.').orEmpty()
        if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            lastPage = className
            val app = PaymentApp.fromPackage(event.packageName?.toString())
            if (transferFlow.onPage(app, className, System.currentTimeMillis())) onTransferFinished(event.windowId)
        }
        val relevant = (type and DEFAULT_EVENT_TYPES) != 0
        val diagnosing = diagnostics.enabled.value
        val source = if (relevant || diagnosing) event.source else null
        if (diagnosing) {
            diagnostics.event(type, className, event.windowId) { describeSource(event, source) }
        }
        if (!relevant) return
        if (source != null && !isBlocked(source)) {
            synchronized(recentSources) {
                recentSources.addLast(source)
                while (recentSources.size > MAX_RECENT_SOURCES) recentSources.removeFirst()
            }
        }
        changes.trySend(Unit)
    }

    /** 被挡掉的节点：没有类名、也没有子节点，从它读不到任何东西。 */
    private fun isBlocked(node: AccessibilityNodeInfo): Boolean = node.className == null && node.childCount == 0

    /** 事件来源节点的简要描述：类名、是否可见、子节点数、文字开头、父节点类名。只用于识别诊断。 */
    private fun describeSource(event: AccessibilityEvent, source: AccessibilityNodeInfo?): String? {
        val eventText = event.text.joinToString(" ").take(SNIPPET).ifBlank { null }
        if (source == null) return eventText?.let { "e=$it" }
        return buildString {
            append(simpleName(source.className))
            append(if (source.isVisibleToUser) " vis" else " hid")
            append(" c=").append(source.childCount)
            source.text?.takeIf { it.isNotBlank() }?.let { append(" t=").append(it.toString().take(SNIPPET)) }
            source.contentDescription?.takeIf { it.isNotBlank() }?.let { append(" d=").append(it.toString().take(SNIPPET)) }
            append(" p=").append(source.parent?.className?.let(::simpleName) ?: "-")
            eventText?.let { append(" e=").append(it) }
        }
    }

    private fun onTransferFinished(windowId: Int) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val finishedAt = System.currentTimeMillis()
        transferJob?.cancel()
        transferJob = scope.launch {
            if (settings.settings.first().readTransferResult) readTransferResult(windowId, finishedAt)
        }
    }

    /**
     * 微信刚转完账：截结果页这一个窗口，在手机上识别出金额和对方，图片识别完就回收。
     * 结果页要等动画和内容出来，所以隔一会儿再截，认不出就再试。已经离开结果页就不再截，免得截到别的页面。
     * 到最后也没认出来（不让截屏、离开得太快）时，提醒用户自己记。
     */
    @RequiresApi(Build.VERSION_CODES.R)
    private suspend fun readTransferResult(windowId: Int, finishedAt: Long) {
        for (wait in TRANSFER_READ_DELAYS) {
            delay(wait)
            if (lastPage != TransferFlow.RESULT_PAGE || windows.none { it.id == windowId }) break
            val lines = try {
                ScreenLines.build(bitmapReader.read(screenshot(windowId)))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                diagnostics.recordFailure(CaptureSource.SCREENSHOT, e)
                continue
            } catch (e: LinkageError) {
                // 识别引擎的原生库在这台设备上加载不了：再试也没用
                diagnostics.recordFailure(CaptureSource.SCREENSHOT, e)
                break
            }
            val parsed = PaymentPageParser.parse(lines, PaymentApp.WECHAT, finishedAt)
                ?.let { it.copy(occurredAt = it.occurredAt ?: finishedAt) }
            // 截图文字可能认错字：按截图来源存，之后读到账单详情的原文时会换成原文
            val outcome = parsed?.let { handle(it, finishedAt, CaptureSource.SCREENSHOT) }
            diagnostics.record(
                CaptureSource.SCREENSHOT, PaymentApp.WECHAT, lines.map { it.text }, parsed,
                detail = "transfer result · window $windowId", outcome = outcome, windowId = windowId,
            )
            if (parsed != null) return
        }
        notifier.remindTransfer(finishedAt)
    }

    /** 截一个窗口（Android 14 起）；更早的系统只能截整个屏幕。对方页面禁止截屏时抛出 IOException。 */
    @RequiresApi(Build.VERSION_CODES.R)
    private suspend fun screenshot(windowId: Int): Bitmap = suspendCancellableCoroutine { continuation ->
        val callback = object : TakeScreenshotCallback {
            override fun onSuccess(screenshot: ScreenshotResult) {
                // 硬件位图不能直接读像素，复制成普通位图；原图随缓冲区一起关掉
                val bitmap = screenshot.hardwareBuffer.use { buffer ->
                    Bitmap.wrapHardwareBuffer(buffer, screenshot.colorSpace)?.copy(Bitmap.Config.ARGB_8888, false)
                }
                if (bitmap != null) {
                    continuation.resume(bitmap)
                } else {
                    continuation.resumeWithException(IOException("Cannot read the screenshot"))
                }
            }

            override fun onFailure(errorCode: Int) =
                continuation.resumeWithException(IOException("Screenshot failed, error $errorCode"))
        }
        val executor = Dispatchers.Default.asExecutor()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            takeScreenshotOfWindow(windowId, executor, callback)
        } else {
            takeScreenshot(Display.DEFAULT_DISPLAY, executor, callback)
        }
    }

    private suspend fun inspectSafely() {
        try {
            val diagnosing = diagnostics.enabled.value
            val windowList = if (diagnosing) describeWindows() else null
            for (reading in readings()) {
                if (inspect(reading, windowList)) break
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            diagnostics.recordFailure(CaptureSource.ACCESSIBILITY, e)
        }
    }

    private class PaymentWindow(val root: AccessibilityNodeInfo, val title: String?)

    /** 要读的一个窗口：从窗口根节点和这个窗口里已知的内容起点往下读。 */
    private class Reading(val windowId: Int, val app: PaymentApp, val title: String?, val starts: List<AccessibilityNodeInfo>)

    /**
     * 这次要读哪些窗口、从哪些节点读。先把新收到的事件来源往上找到最外层，记成所在窗口的内容起点；
     * 已经不在屏幕上的窗口、已经消失的节点都丢掉。
     */
    private fun readings(): List<Reading> {
        val fresh = synchronized(recentSources) { recentSources.toList().also { recentSources.clear() } }
        for (source in fresh) {
            if (PaymentApp.fromPackage(source.packageName?.toString()) == PaymentApp.OTHER) continue
            val top = topOf(source)
            val known = anchors.getOrPut(top.windowId) { mutableListOf() }
            if (top !in known) {
                known.add(top)
                if (known.size > MAX_ANCHORS) known.removeAt(0)
            }
        }
        val listed = paymentWindows()
        val onScreen = windows.map { it.id }.toSet()
        if (onScreen.isNotEmpty()) anchors.keys.retainAll(onScreen)
        anchors.values.forEach { known -> known.removeAll { !it.refresh() || isBlocked(it) } }
        anchors.values.removeAll { it.isEmpty() }

        return (listed.map { it.root.windowId } + anchors.keys).distinct().take(MAX_WINDOWS).map { id ->
            val window = listed.firstOrNull { it.root.windowId == id }
            val starts = listOfNotNull(window?.root) + anchors[id].orEmpty()
            val app = PaymentApp.fromPackage(starts.first().packageName?.toString())
            Reading(id, app, window?.title, starts)
        }
    }

    /** 从节点往上找到能找到的最外层节点，遇到被挡掉的容器就停。 */
    private fun topOf(node: AccessibilityNodeInfo): AccessibilityNodeInfo {
        var current = node
        repeat(MAX_ASCENT) {
            val parent = current.parent ?: return current
            if (isBlocked(parent)) return current
            current = parent
        }
        return current
    }

    /** 屏幕上属于微信、支付宝的窗口，有焦点的排前面。付款弹窗、小程序页面不一定是有焦点的那个窗口，所以都看一遍。 */
    private fun paymentWindows(): List<PaymentWindow> {
        val all = buildList {
            windows.sortedByDescending { it.isActive }.forEach { window ->
                window.root?.let { add(PaymentWindow(it, window.title?.toString())) }
            }
            // 拿不到窗口列表时退回到有焦点的窗口
            rootInActiveWindow?.let { add(PaymentWindow(it, null)) }
        }
        return all
            .filter { PaymentApp.fromPackage(it.root.packageName?.toString()) != PaymentApp.OTHER }
            .distinctBy { it.root.windowId }
            .take(MAX_WINDOWS)
    }

    /** 屏幕上全部窗口的编号、类型、焦点、标题和层级，只用于识别诊断。 */
    private fun describeWindows(): String = windows.joinToString("\n") { window ->
        val type = when (window.type) {
            AccessibilityWindowInfo.TYPE_APPLICATION -> "app"
            AccessibilityWindowInfo.TYPE_INPUT_METHOD -> "ime"
            AccessibilityWindowInfo.TYPE_SYSTEM -> "sys"
            AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY -> "a11y"
            else -> "t${window.type}"
        }
        val flags = (if (window.isActive) "A" else "") + (if (window.isFocused) "F" else "")
        "${window.id} $type$flags L${window.layer} ${window.title ?: "-"}"
    }

    /**
     * 检查一个窗口，认出付款（不管是不是新的一笔）时返回 true。
     * 读出全部可见文字再交给解析器判断：按关键词查找节点要靠对方控件自己支持，自绘文字的控件可能查不到。
     */
    private suspend fun inspect(reading: Reading, windowList: String?): Boolean {
        val diagnosing = windowList != null
        val page = collectText(reading.starts, describe = diagnosing)
        val lines = ScreenLines.build(page.pieces)
        val now = System.currentTimeMillis()
        val parsed = PaymentPageParser.parse(lines, reading.app, now)
        val outcome = parsed?.let { handle(it, now, CaptureSource.ACCESSIBILITY) }
        if (diagnosing) {
            val detail = listOfNotNull(
                "window ${reading.windowId}",
                reading.title,
                lastPage,
                "starts ${reading.starts.size}",
                "nodes ${page.visited}${if (page.truncated) "+" else ""} · text ${page.fromText} · desc ${page.fromDescription} · hidden ${page.hidden}",
            ).joinToString(" · ")
            diagnostics.record(
                CaptureSource.ACCESSIBILITY, reading.app, lines.map { it.text }, parsed,
                detail = detail,
                outcome = outcome,
                windowId = reading.windowId,
                windows = windowList,
                structure = page.structure,
                hiddenLines = ScreenLines.build(page.hiddenPieces).map { it.text },
            )
        }
        return parsed != null
    }

    /** 认出付款之后：只提醒刚发生的、没提醒过的。 */
    private suspend fun handle(parsed: ParsedPayment, now: Long, source: CaptureSource): CaptureDiagnostics.Outcome {
        // 只提醒刚发生的付款：翻看历史账单时不打扰，旧账用截图补记
        if (now - (parsed.occurredAt ?: now) > RECENT_WINDOW) return CaptureDiagnostics.Outcome.TOO_OLD
        val key = "${parsed.type}|${parsed.amount}|${parsed.merchant}"
        if (key == lastKey && now - lastKeyAt < REPEAT_WINDOW) return CaptureDiagnostics.Outcome.REPEATED
        lastKey = key
        lastKeyAt = now

        // 存下和发通知不能被打断，否则会留下一笔没提醒过的待确认
        return withContext(NonCancellable) {
            when (val result = captures.ingest(parsed, source)) {
                is IngestResult.Existing -> CaptureDiagnostics.Outcome.EXISTING
                is IngestResult.New -> if (notifier.notify(captures.describe(result.capture))) {
                    CaptureDiagnostics.Outcome.NOTIFIED
                } else {
                    CaptureDiagnostics.Outcome.NO_PERMISSION
                }
            }
        }
    }

    private class PageText(
        val pieces: List<TextPiece>,
        val hiddenPieces: List<TextPiece>,
        val visited: Int,
        val truncated: Boolean,
        val fromText: Int,
        val fromDescription: Int,
        val hidden: Int,
        val structure: String?,
    )

    /**
     * 从几个起点往下收集节点的文字和位置，起点之间重叠的节点只读一次。只有用户看得到的节点参与识别；
     * 描述文字只取叶子节点，避免父子重复。看不到的节点也往下找：有的页面外层容器被标成看不到，
     * 里面的内容却是看得到的。先读完看得到的部分，再读看不到的，免得节点数用完时漏掉正文。
     */
    private fun collectText(starts: List<AccessibilityNodeInfo>, describe: Boolean): PageText {
        val pieces = mutableListOf<TextPiece>()
        val hiddenPieces = mutableListOf<TextPiece>()
        val structure = if (describe) StringBuilder() else null
        val bounds = Rect()
        val stack = ArrayDeque<Pair<AccessibilityNodeInfo, Int>>()
        starts.asReversed().forEach { stack.addLast(it to 0) }
        val deferred = ArrayDeque<Pair<AccessibilityNodeInfo, Int>>()
        val seen = HashSet<AccessibilityNodeInfo>()
        var visited = 0
        var fromText = 0
        var fromDescription = 0
        var hidden = 0
        while (visited < MAX_NODES) {
            val (node, depth) = stack.removeLastOrNull() ?: deferred.removeFirstOrNull() ?: break
            if (!seen.add(node)) continue
            visited++
            val visible = node.isVisibleToUser
            if (!visible) hidden++
            val text = node.text?.toString()?.takeIf { it.isNotBlank() }
            val description = if (text == null) {
                node.contentDescription?.toString()?.takeIf { it.isNotBlank() && node.childCount == 0 }
            } else {
                null
            }
            val shown = (text ?: description)?.let(AccessibilityText::normalize)?.takeIf { it.isNotBlank() }
            if (shown != null) {
                node.getBoundsInScreen(bounds)
                val piece = TextPiece(shown, bounds.left, bounds.top, bounds.right, bounds.bottom)
                if (visible) {
                    pieces += piece
                    if (text != null) fromText++ else fromDescription++
                } else {
                    hiddenPieces += piece
                }
            }
            if (structure != null && visited <= STRUCTURE_NODES) {
                if (depth == 0) structure.append("# ")
                structure.append("  ".repeat(min(depth, MAX_INDENT))).append(simpleName(node.className))
                if (!visible) structure.append(" (h)")
                if (node.childCount > 0) structure.append(" c=").append(node.childCount)
                shown?.let { structure.append(" \"").append(it.take(SNIPPET)).append('"') }
                structure.append('\n')
            }
            val children = (node.childCount - 1 downTo 0).mapNotNull { i -> node.getChild(i)?.let { it to depth + 1 } }
            if (visible) children.forEach(stack::addLast) else children.asReversed().forEach(deferred::addLast)
        }
        return PageText(
            pieces, hiddenPieces, visited,
            truncated = stack.isNotEmpty() || deferred.isNotEmpty(),
            fromText, fromDescription, hidden,
            structure = structure?.toString()?.trimEnd(),
        )
    }

    private fun simpleName(className: CharSequence?): String =
        className?.toString()?.substringAfterLast('.')?.ifEmpty { null } ?: "?"

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        running = false
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        running = false
        changes.close()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val RENDER_DELAY = 150L
        private const val MIN_INTERVAL = 350L
        private const val RECENT_WINDOW = 10 * 60_000L
        private const val REPEAT_WINDOW = 30_000L
        private const val MAX_NODES = 600
        private const val MAX_WINDOWS = 3
        private const val MAX_RECENT_SOURCES = 8
        private const val MAX_ANCHORS = 4
        private const val MAX_ASCENT = 30
        private const val STRUCTURE_NODES = 60
        private const val MAX_INDENT = 12
        private const val SNIPPET = 16

        /** 转账结果页出现后，隔多久截第一次，没认出来时再隔多久重试。 */
        private val TRANSFER_READ_DELAYS = listOf(700L, 900L, 1_400L)

        /** 和 res/xml/payment_accessibility.xml 里的 accessibilityEventTypes 一致。 */
        private const val DEFAULT_EVENT_TYPES =
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED

        /** 本进程里服务是否连着。进程被杀后系统没有重新连上服务时为 false。 */
        @Volatile
        var running: Boolean = false
            private set

        /** 系统设置里是否已经开启了 Trackly 的无障碍识别。 */
        fun isEnabled(context: Context): Boolean {
            val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
                ?: return false
            val self = ComponentName(context, PaymentAccessibilityService::class.java)
            return enabled.split(':').any { ComponentName.unflattenFromString(it) == self }
        }

        /**
         * 服务是否真的在工作。开关开着、服务却可能已经被系统停掉：进程崩溃或被省电策略杀掉后，
         * 系统不会自动重连，要在设置里关掉再打开。
         */
        fun isRunning(context: Context): Boolean {
            if (running) return true
            val manager = context.getSystemService(AccessibilityManager::class.java) ?: return false
            val self = ComponentName(context, PaymentAccessibilityService::class.java)
            return manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                .any { info -> info.id?.let(ComponentName::unflattenFromString) == self }
        }
    }
}
