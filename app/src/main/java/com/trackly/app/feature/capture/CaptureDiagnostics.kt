package com.trackly.app.feature.capture

import com.trackly.app.core.capture.CaptureSource
import com.trackly.app.core.capture.ParsedPayment
import com.trackly.app.core.capture.PaymentApp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * 识别诊断：打开时在内存里保留最近读到的页面文字（无障碍）或截图文字（截图识别）、识别结果和每一步的处理结果，
 * 以及最近收到的页面事件，用来排查“为什么没认出来”。不写入磁盘、不打日志；关掉开关或 App 退出就清空。
 */
class CaptureDiagnostics(private val clock: () -> Long = System::currentTimeMillis) {

    /** 无障碍认出付款之后走到了哪一步，用来看是卡在哪里。 */
    enum class Outcome {
        /** 付款时间早于 10 分钟前：在翻看旧账单，不提醒。 */
        TOO_OLD,

        /** 30 秒内刚处理过同一笔。 */
        REPEATED,

        /** 和已有的识别记录是同一笔，不再提醒。 */
        EXISTING,

        /** 新的一笔，已发通知。 */
        NOTIFIED,

        /** 新的一笔，但没有通知权限，只放进了待确认。 */
        NO_PERMISSION,
    }

    data class Entry(
        /** 列表里的唯一标识。 */
        val id: Long,
        val source: CaptureSource,
        val app: PaymentApp,
        val at: Long,
        val lines: List<String>,
        val parsed: ParsedPayment?,
        /** 读取或识别过程出错时的原因（例如图片打不开），此时 lines 为空。 */
        val error: String? = null,
        /** 截图识别用了多久。 */
        val durationMs: Long? = null,
        /** 无障碍读的是哪个窗口、哪个页面、遍历了多少节点，方便对照页面结构。 */
        val detail: String? = null,
        val outcome: Outcome? = null,
        /** 无障碍：读的是哪个窗口。不同窗口读到同样的文字也分开记。 */
        val windowId: Int? = null,
        /** 无障碍：当时屏幕上的全部窗口（编号、类型、标题、层级）。 */
        val windows: String? = null,
        /** 无障碍：节点树的前几十个节点（类名、是否可见、子节点数、文字开头），看页面是怎么搭的。 */
        val structure: String? = null,
        /** 无障碍：系统标为“用户看不到”的节点上的文字。不参与识别，只用来排查。 */
        val hiddenLines: List<String> = emptyList(),
    )

    /**
     * 一条页面事件：事件类型（AccessibilityEvent 的类型值）、页面或控件的类名、所在窗口，
     * 以及事件来源节点的简要描述。连续收到同一类型、同一类名、同一窗口的事件时合并成一条，[count] 记次数。
     */
    data class PageEvent(
        val at: Long,
        val type: Int,
        val className: String,
        val windowId: Int = -1,
        val source: String? = null,
        val count: Int = 1,
    )

    private val _enabled = MutableStateFlow(false)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val _entries = MutableStateFlow<List<Entry>>(emptyList())
    val entries: StateFlow<List<Entry>> = _entries.asStateFlow()

    private val _events = MutableStateFlow<List<PageEvent>>(emptyList())
    val events: StateFlow<List<PageEvent>> = _events.asStateFlow()

    fun setEnabled(enabled: Boolean) {
        _enabled.value = enabled
        if (!enabled) {
            _entries.value = emptyList()
            _events.value = emptyList()
        }
    }

    fun record(
        source: CaptureSource,
        app: PaymentApp,
        lines: List<String>,
        parsed: ParsedPayment?,
        durationMs: Long? = null,
        detail: String? = null,
        outcome: Outcome? = null,
        windowId: Int? = null,
        windows: String? = null,
        structure: String? = null,
        hiddenLines: List<String> = emptyList(),
    ) {
        if (!_enabled.value) return
        // 同一页面会连续触发：最近几条里有同一窗口、一模一样的内容就不重复记录
        val repeated = _entries.value.take(DEDUPE_DEPTH).any {
            it.source == source && it.error == null && it.lines == lines && it.outcome == outcome &&
                it.windowId == windowId && it.hiddenLines == hiddenLines
        }
        if (repeated) return
        add { id ->
            Entry(
                id, source, app, clock(), lines, parsed,
                durationMs = durationMs, detail = detail, outcome = outcome,
                windowId = windowId, windows = windows, structure = structure, hiddenLines = hiddenLines,
            )
        }
    }

    fun recordFailure(source: CaptureSource, error: Throwable) {
        if (!_enabled.value) return
        add { id -> Entry(id, source, PaymentApp.OTHER, clock(), emptyList(), null, describe(error)) }
    }

    /**
     * 无障碍收到的一个事件。页面切换时 [className] 是页面的类名，内容变化时是变化的控件。
     * [source] 只在开始新的一条时才调用（要跨进程读节点），连续的同类事件只计数。
     */
    fun event(type: Int, className: String, windowId: Int, source: () -> String? = { null }) {
        if (!_enabled.value) return
        val last = _events.value.firstOrNull()
        if (last != null && last.type == type && last.className == className && last.windowId == windowId) {
            _events.update { events ->
                val first = events.firstOrNull() ?: return@update events
                listOf(first.copy(count = first.count + 1)) + events.drop(1)
            }
            return
        }
        val event = PageEvent(clock(), type, className, windowId, source())
        _events.update { events -> (listOf(event) + events).take(MAX_EVENTS) }
    }

    /** 异常和最上面几层调用栈（含一层 cause），方便对照混淆映射查原因。 */
    private fun describe(error: Throwable): String = buildString {
        append(error)
        error.stackTrace.take(STACK_DEPTH).forEach { append("\n  at ").append(it) }
        error.cause?.let { cause ->
            append("\nCaused by: ").append(cause)
            cause.stackTrace.take(STACK_DEPTH).forEach { append("\n  at ").append(it) }
        }
    }

    private var nextId = 0L

    /** 无障碍服务和记账页可能同时记录：编号和插入放在同一把锁里。 */
    @Synchronized
    private fun add(create: (id: Long) -> Entry) {
        val entry = create(nextId++)
        _entries.update { (listOf(entry) + it).take(MAX_ENTRIES) }
    }

    companion object {
        private const val MAX_ENTRIES = 40
        private const val MAX_EVENTS = 80
        private const val DEDUPE_DEPTH = 6
        private const val STACK_DEPTH = 8
    }
}
