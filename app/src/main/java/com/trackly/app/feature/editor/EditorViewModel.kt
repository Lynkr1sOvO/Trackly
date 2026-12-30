package com.trackly.app.feature.editor

import android.net.Uri
import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.core.net.toUri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.trackly.app.R
import com.trackly.app.core.data.AccountRepository
import com.trackly.app.core.capture.CaptureSource
import com.trackly.app.core.capture.PaymentApp
import com.trackly.app.core.capture.PaymentPageParser
import com.trackly.app.core.capture.ScreenLines
import com.trackly.app.core.data.CaptureRepository
import com.trackly.app.core.data.CategoryRepository
import com.trackly.app.core.data.SaveCategoryResult
import com.trackly.app.core.data.SettingsRepository
import com.trackly.app.core.data.TransactionInput
import com.trackly.app.core.data.TransactionRepository
import com.trackly.app.core.database.entity.AccountEntity
import com.trackly.app.core.database.entity.CategoryEntity
import com.trackly.app.core.designsystem.component.KeypadKey
import com.trackly.app.core.model.CategoryType
import com.trackly.app.core.model.TransactionType
import com.trackly.app.core.model.toCategoryType
import com.trackly.app.core.util.AmountExpression
import com.trackly.app.core.util.DateRanges
import com.trackly.app.core.util.millisOfDay
import com.trackly.app.core.util.toLocalDate
import com.trackly.app.feature.capture.CaptureDiagnostics
import com.trackly.app.feature.capture.ScreenshotReader
import com.trackly.app.feature.home.NEW_RECORD_SHARED_KEY
import com.trackly.app.feature.home.captureSharedKey
import com.trackly.app.feature.lock.AppLockManager
import com.trackly.app.feature.home.recordSharedKey
import com.trackly.app.navigation.EditorRoute
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

enum class EditorError(@StringRes val message: Int) {
    AMOUNT(R.string.editor_error_amount),
    AMOUNT_TOO_LARGE(R.string.editor_error_amount_too_large),
    CATEGORY(R.string.editor_error_category),
    ACCOUNT(R.string.editor_error_account),
    TO_ACCOUNT(R.string.editor_error_to_account),
    SAME_ACCOUNT(R.string.editor_error_same_account),
    SCREENSHOT(R.string.editor_error_screenshot),
    SCREENSHOT_UNREADABLE(R.string.editor_error_screenshot_unreadable),
}

data class EditorUiState(
    val loading: Boolean = true,
    val isEdit: Boolean = false,
    val type: TransactionType = TransactionType.EXPENSE,
    val expression: AmountExpression = AmountExpression(),
    val expenseCategories: List<CategoryEntity> = emptyList(),
    val incomeCategories: List<CategoryEntity> = emptyList(),
    val categoryId: Long? = null,
    /** 顶层分类 id → 它的子分类。 */
    val subcategories: Map<Long, List<CategoryEntity>> = emptyMap(),
    val subcategoryId: Long? = null,
    val accounts: List<AccountEntity> = emptyList(),
    val accountId: Long? = null,
    val toAccountId: Long? = null,
    val date: LocalDate = LocalDate.now(),
    val note: String = "",
    val error: EditorError? = null,
    /** 每次校验失败加一，用来触发抖动动画。 */
    val errorTick: Int = 0,
    /** 正在识别截图。 */
    val recognizing: Boolean = false,
    /** 附近时间已有同金额的记录，可能重复。 */
    val duplicate: DuplicateHint? = null,
    /** 每次“再记”保存成功加一，用来显示“已记下”。 */
    val savedTick: Int = 0,
) {
    val categories: List<CategoryEntity>
        get() = if (type == TransactionType.INCOME) incomeCategories else expenseCategories

    /** 当前选中分类的子分类。 */
    val currentSubcategories: List<CategoryEntity>
        get() = categoryId?.let { subcategories[it] }.orEmpty()

    val account: AccountEntity? get() = accounts.firstOrNull { it.id == accountId }
    val toAccount: AccountEntity? get() = accounts.firstOrNull { it.id == toAccountId }
}

/** 记账页可选的分类、子分类和账户。 */
private data class Choices(
    val expense: List<CategoryEntity>,
    val income: List<CategoryEntity>,
    val accounts: List<AccountEntity>,
    val subcategories: Map<Long, List<CategoryEntity>>,
)

/** “12:30 已有一笔 ¥28.00，可能重复”。 */
data class DuplicateHint(val occurredAt: Long, val amount: Long)

sealed interface EditorEvent {
    data object Close : EditorEvent
}

/** 保存后的附加检查（例如预算提醒）。保存前采样，保存后汇报。 */
fun interface SaveObserver {
    suspend fun beforeSave(input: TransactionInput): (suspend () -> Unit)?
}

class EditorViewModel(
    savedStateHandle: SavedStateHandle,
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
    private val accountRepository: AccountRepository,
    private val settingsRepository: SettingsRepository,
    private val saveObserver: SaveObserver,
    private val captureRepository: CaptureRepository,
    private val screenshotReader: ScreenshotReader,
    private val lockManager: AppLockManager,
    private val diagnostics: CaptureDiagnostics,
) : ViewModel() {

    private val route = savedStateHandle.toRoute<EditorRoute>()

    /** 进入动画所用的共享元素 key，必须在第一帧就确定。 */
    val sharedKey: String = route.sharedKey ?: when {
        route.transactionId != 0L -> recordSharedKey(route.transactionId)
        route.captureId != 0L -> captureSharedKey(route.captureId)
        else -> NEW_RECORD_SHARED_KEY
    }

    private var editingId: Long = route.transactionId

    /** 正在按哪条识别记录记账；保存后把它标记为已记，并记住这次的选择。 */
    private var captureId: Long = route.captureId
    private var millisOfDay: Long? = null
    private var saving = false

    private val _state = MutableStateFlow(EditorUiState(isEdit = editingId != 0L))
    val uiState: StateFlow<EditorUiState> = _state.asStateFlow()

    private val _events = Channel<EditorEvent>(Channel.BUFFERED)
    val events: Flow<EditorEvent> = _events.receiveAsFlow()

    /** 编辑旧记录时，它引用的分类/账户可能已归档，仍要出现在列表里。 */
    private val archivedExtras = MutableStateFlow(Pair(emptyList<CategoryEntity>(), emptyList<AccountEntity>()))

    init {
        viewModelScope.launch {
            loadInitialState()
            // 分享进来的截图：边识别边加载分类和账户，不互相等待
            route.imageUri?.let { uri -> launch { recognize(uri.toUri()) } }
            combine(
                categoryRepository.observeActive(CategoryType.EXPENSE),
                categoryRepository.observeActive(CategoryType.INCOME),
                accountRepository.observeActive(),
                categoryRepository.observeSubcategories(),
                archivedExtras,
            ) { expense, income, accounts, subcategories, extras ->
                val (extraCategories, extraAccounts) = extras
                Choices(
                    expense = expense + extraCategories.filter { it.type == CategoryType.EXPENSE },
                    income = income + extraCategories.filter { it.type == CategoryType.INCOME },
                    accounts = accounts + extraAccounts,
                    subcategories = subcategories,
                )
            }.collect { (expense, income, accounts, subcategories) ->
                _state.update { state ->
                    val accountId = state.accountId?.takeIf { id -> accounts.any { it.id == id } }
                        ?: accounts.firstOrNull()?.id
                    state.copy(
                        loading = false,
                        expenseCategories = expense,
                        incomeCategories = income,
                        subcategories = subcategories,
                        accounts = accounts,
                        accountId = accountId,
                        toAccountId = state.toAccountId?.takeIf { id -> accounts.any { it.id == id } },
                    )
                }
            }
        }
    }

    private suspend fun loadInitialState() {
        val settings = settingsRepository.settings.first()
        val record = if (editingId != 0L) transactionRepository.get(editingId) else null
        if (record != null) {
            millisOfDay = record.occurredAt.millisOfDay()
            val category = record.categoryId?.let { categoryRepository.get(it) }
            val accounts = listOfNotNull(
                accountRepository.get(record.accountId),
                record.toAccountId?.let { accountRepository.get(it) },
            )
            archivedExtras.value = Pair(
                listOfNotNull(category).filter { it.isArchived },
                accounts.filter { it.isArchived },
            )
            _state.update {
                it.copy(
                    type = record.type,
                    expression = AmountExpression.fromMinor(record.amount),
                    categoryId = record.categoryId,
                    subcategoryId = record.subcategoryId,
                    accountId = record.accountId,
                    toAccountId = record.toAccountId,
                    date = record.occurredAt.toLocalDate(),
                    note = record.note,
                )
            }
        } else {
            editingId = 0L
            val presetType = route.type?.let { name -> TransactionType.entries.firstOrNull { it.name == name } }
            val wallet = PaymentApp.entries.firstOrNull { it.name == route.wallet }?.let { captureRepository.walletAccount(it) }
            val occurredAt = route.occurredAt.takeIf { it != 0L }
            millisOfDay = occurredAt?.millisOfDay()
            _state.update {
                it.copy(
                    isEdit = false,
                    type = presetType ?: TransactionType.EXPENSE,
                    accountId = route.accountId.takeIf { id -> id != 0L } ?: wallet ?: settings.lastAccountId,
                    date = occurredAt?.toLocalDate() ?: route.date?.let(LocalDate::parse) ?: it.date,
                )
            }
            if (route.captureId != 0L) applyCapture(route.captureId)
        }
    }

    /** 打开照片选择器前调用：从选择器回来时不触发应用锁。 */
    fun beforeExternalPicker() = lockManager.suppressNextLock()

    /** 记账页右上角的“识别截图”。 */
    fun recognizeScreenshot(uri: Uri) {
        viewModelScope.launch { recognize(uri) }
    }

    private suspend fun recognize(uri: Uri) {
        _state.update { it.copy(recognizing = true, error = null) }
        var failure: EditorError = EditorError.SCREENSHOT
        val parsed = try {
            val started = SystemClock.elapsedRealtime()
            val lines = ScreenLines.build(screenshotReader.read(uri))
            PaymentPageParser.parse(lines, app = null, now = System.currentTimeMillis()).also { result ->
                val elapsed = SystemClock.elapsedRealtime() - started
                diagnostics.record(CaptureSource.SCREENSHOT, result?.app ?: PaymentApp.OTHER, lines.map { it.text }, result, elapsed)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // 图片打不开、识别引擎出错：和“认不出付款”分开提示，原因留在识别诊断里
            diagnostics.recordFailure(CaptureSource.SCREENSHOT, e)
            failure = EditorError.SCREENSHOT_UNREADABLE
            null
        } catch (e: LinkageError) {
            // 识别引擎的原生库在这台设备上加载不了
            diagnostics.recordFailure(CaptureSource.SCREENSHOT, e)
            failure = EditorError.SCREENSHOT_UNREADABLE
            null
        }
        if (parsed == null) {
            _state.update { it.copy(recognizing = false, error = failure, errorTick = it.errorTick + 1) }
            return
        }
        // 也存成一条识别记录：之后无障碍再认到同一笔就不会重复提醒；没保存的话还能在待确认里找到
        val capture = captureRepository.ingest(parsed, CaptureSource.SCREENSHOT).capture
        applyCapture(capture.id)
        _state.update { it.copy(recognizing = false) }
    }

    /** 按识别记录预填：收支、金额、时间、推荐的账户和分类，备注填商户名。 */
    private suspend fun applyCapture(id: Long) {
        val capture = captureRepository.get(id) ?: return
        val suggestion = captureRepository.suggest(capture)
        val nearby = captureRepository.findNearbyRecord(capture.type, capture.amount, capture.occurredAt)
        captureId = id
        millisOfDay = capture.occurredAt.millisOfDay()
        _state.update {
            it.copy(
                type = capture.type,
                expression = AmountExpression.fromMinor(capture.amount),
                date = capture.occurredAt.toLocalDate(),
                accountId = suggestion.accountId ?: it.accountId,
                categoryId = suggestion.categoryId,
                subcategoryId = suggestion.subcategoryId,
                note = capture.merchant.take(MAX_NOTE_LENGTH),
                duplicate = nearby?.let { record -> DuplicateHint(record.occurredAt, record.amount) },
                error = null,
            )
        }
    }

    fun onKey(key: KeypadKey) {
        _state.update { state ->
            val expression = state.expression
            val next = when (key) {
                is KeypadKey.Digit -> expression.inputDigit(key.char)
                KeypadKey.Dot -> expression.inputDot()
                KeypadKey.Plus -> expression.inputOperator('+')
                KeypadKey.Minus -> expression.inputOperator('-')
                KeypadKey.Backspace -> expression.backspace()
                KeypadKey.Clear -> expression.clear()
            }
            state.copy(
                expression = next,
                error = state.error.takeUnless { it == EditorError.AMOUNT || it == EditorError.AMOUNT_TOO_LARGE },
            )
        }
    }

    /** “完成”键：有算式时先算出结果，否则保存并关闭。 */
    fun onDone() {
        if (_state.value.expression.hasOperator) {
            _state.update { it.copy(expression = it.expression.collapse()) }
        } else {
            save(another = false)
        }
    }

    /** “再记”键：保存后清空金额，继续记下一笔。 */
    fun onAgain() = save(another = true)

    fun selectType(type: TransactionType) {
        _state.update { state ->
            if (state.type == type) return@update state
            val keepCategory = type.toCategoryType() != null && type.toCategoryType() == state.type.toCategoryType()
            state.copy(
                type = type,
                categoryId = if (keepCategory) state.categoryId else null,
                subcategoryId = if (keepCategory) state.subcategoryId else null,
                error = null,
            )
        }
    }

    fun selectCategory(id: Long) {
        _state.update {
            it.copy(
                categoryId = id,
                // 换了分类，原来的子分类就不适用了
                subcategoryId = if (it.categoryId == id) it.subcategoryId else null,
                error = it.error.takeUnless { e -> e == EditorError.CATEGORY },
            )
        }
    }

    /** 点已选中的子分类会取消选择。 */
    fun selectSubcategory(id: Long) {
        _state.update { it.copy(subcategoryId = if (it.subcategoryId == id) null else id) }
    }

    /** 在当前分类下新建子分类并选中它。名称已由对话框校验过。 */
    fun addSubcategory(name: String) {
        val parentId = _state.value.categoryId ?: return
        viewModelScope.launch {
            val result = categoryRepository.addSubcategory(parentId, name)
            if (result is SaveCategoryResult.Saved) {
                _state.update { if (it.categoryId == parentId) it.copy(subcategoryId = result.id) else it }
            }
        }
    }

    fun selectAccount(id: Long) {
        _state.update {
            it.copy(
                accountId = id,
                error = it.error.takeUnless { e -> e == EditorError.ACCOUNT || e == EditorError.SAME_ACCOUNT },
            )
        }
    }

    fun selectToAccount(id: Long) {
        _state.update {
            it.copy(
                toAccountId = id,
                error = it.error.takeUnless { e -> e == EditorError.TO_ACCOUNT || e == EditorError.SAME_ACCOUNT },
            )
        }
    }

    fun swapAccounts() {
        _state.update { it.copy(accountId = it.toAccountId ?: it.accountId, toAccountId = it.accountId) }
    }

    fun setDate(date: LocalDate) {
        _state.update { it.copy(date = date) }
    }

    fun setNote(note: String) {
        _state.update { it.copy(note = note.take(MAX_NOTE_LENGTH)) }
    }

    fun delete() {
        val id = editingId
        viewModelScope.launch {
            if (id != 0L) transactionRepository.delete(id)
            _events.send(EditorEvent.Close)
        }
    }

    private fun validate(state: EditorUiState, amount: Long?): EditorError? = when {
        amount == null || amount <= 0 -> EditorError.AMOUNT
        amount > AmountExpression.MAX_AMOUNT -> EditorError.AMOUNT_TOO_LARGE
        state.accountId == null -> EditorError.ACCOUNT
        state.type == TransactionType.TRANSFER && state.toAccountId == null -> EditorError.TO_ACCOUNT
        state.type == TransactionType.TRANSFER && state.toAccountId == state.accountId -> EditorError.SAME_ACCOUNT
        state.type != TransactionType.TRANSFER && state.categoryId == null -> EditorError.CATEGORY
        else -> null
    }

    private fun save(another: Boolean) {
        if (saving) return
        val state = _state.value
        val amount = state.expression.evaluate()
        val error = validate(state, amount)
        if (error != null) {
            _state.update { it.copy(error = error, errorTick = it.errorTick + 1) }
            return
        }
        saving = true
        viewModelScope.launch {
            try {
                val occurredAt = DateRanges.combine(
                    state.date,
                    millisOfDay ?: System.currentTimeMillis().millisOfDay(),
                )
                val input = TransactionInput(
                    id = editingId,
                    type = state.type,
                    amount = requireNotNull(amount),
                    accountId = requireNotNull(state.accountId),
                    toAccountId = state.toAccountId,
                    categoryId = state.categoryId,
                    subcategoryId = state.subcategoryId,
                    occurredAt = occurredAt,
                    note = state.note,
                )
                val report = saveObserver.beforeSave(input)
                val savedId = transactionRepository.save(input)
                settingsRepository.setLastAccountId(input.accountId)
                captureId.takeIf { it != 0L }?.let {
                    captureRepository.markRecorded(it, savedId, input.accountId, input.categoryId, input.subcategoryId)
                }
                report?.invoke()
                if (another) {
                    editingId = 0L
                    captureId = 0L
                    millisOfDay = null
                    _state.update {
                        it.copy(
                            isEdit = false,
                            expression = AmountExpression(),
                            note = "",
                            categoryId = null,
                            subcategoryId = null,
                            duplicate = null,
                            error = null,
                            savedTick = it.savedTick + 1,
                        )
                    }
                } else {
                    _events.send(EditorEvent.Close)
                }
            } finally {
                saving = false
            }
        }
    }

    companion object {
        const val MAX_NOTE_LENGTH = 100
    }
}
