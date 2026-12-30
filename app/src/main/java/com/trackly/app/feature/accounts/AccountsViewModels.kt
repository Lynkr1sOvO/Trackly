package com.trackly.app.feature.accounts

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.trackly.app.core.data.AccountRepository
import com.trackly.app.core.data.DeleteResult
import com.trackly.app.core.data.TransactionRepository
import com.trackly.app.core.database.entity.AccountEntity
import com.trackly.app.core.database.model.AccountWithBalance
import com.trackly.app.core.designsystem.theme.CategoryPalette
import com.trackly.app.core.model.AccountType
import com.trackly.app.core.util.Aggregations
import com.trackly.app.core.util.DayGroup
import com.trackly.app.core.util.MoneyFormatter
import com.trackly.app.navigation.AccountDetailRoute
import com.trackly.app.navigation.AccountEditorRoute
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal
import kotlin.math.abs

/** 净资产 = 计入净资产的账户余额之和；正余额算资产，负余额算负债。 */
data class NetWorth(val assets: Long = 0, val liabilities: Long = 0) {
    val total: Long get() = assets - liabilities

    companion object {
        fun of(accounts: List<AccountWithBalance>): NetWorth {
            val included = accounts.filter { it.account.includeInNetWorth && !it.account.isArchived }
            return NetWorth(
                assets = included.sumOf { if (it.balance > 0) it.balance else 0L },
                liabilities = included.sumOf { if (it.balance < 0) -it.balance else 0L },
            )
        }
    }
}

data class AccountsUiState(
    val loading: Boolean = true,
    val active: List<AccountWithBalance> = emptyList(),
    val archived: List<AccountWithBalance> = emptyList(),
    val netWorth: NetWorth = NetWorth(),
)

class AccountsViewModel(accountRepository: AccountRepository) : ViewModel() {
    val uiState: StateFlow<AccountsUiState> = accountRepository.observeWithBalance()
        .map { all ->
            AccountsUiState(
                loading = false,
                active = all.filterNot { it.account.isArchived },
                archived = all.filter { it.account.isArchived },
                netWorth = NetWorth.of(all),
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AccountsUiState())
}

data class AccountDetailUiState(
    val loading: Boolean = true,
    val account: AccountWithBalance? = null,
    val groups: List<DayGroup> = emptyList(),
)

class AccountDetailViewModel(
    savedStateHandle: SavedStateHandle,
    accountRepository: AccountRepository,
    transactionRepository: TransactionRepository,
) : ViewModel() {
    val accountId: Long = savedStateHandle.toRoute<AccountDetailRoute>().accountId

    val uiState: StateFlow<AccountDetailUiState> = combine(
        accountRepository.observeWithBalance(accountId),
        transactionRepository.observeDetailsForAccount(accountId),
    ) { account, records ->
        AccountDetailUiState(loading = false, account = account, groups = Aggregations.groupByDay(records))
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AccountDetailUiState())
}

data class AccountEditorUiState(
    val loading: Boolean = true,
    val isEdit: Boolean = false,
    val name: String = "",
    val type: AccountType = AccountType.DEBIT_CARD,
    /** 初始余额（信用卡为“当前欠款”，填正数）。 */
    val balanceText: String = "",
    val colorKey: String = defaultColorFor(AccountType.DEBIT_CARD),
    val includeInNetWorth: Boolean = true,
    val isArchived: Boolean = false,
    val nameError: Boolean = false,
    val balanceError: Boolean = false,
    val recordCount: Int = 0,
)

sealed interface AccountEditorEvent {
    data object Close : AccountEditorEvent
}

class AccountEditorViewModel(
    savedStateHandle: SavedStateHandle,
    private val accountRepository: AccountRepository,
) : ViewModel() {
    private val route = savedStateHandle.toRoute<AccountEditorRoute>()
    private var original: AccountEntity? = null
    private var colorTouched = false

    private val _state = MutableStateFlow(AccountEditorUiState(isEdit = route.accountId != 0L))
    val uiState: StateFlow<AccountEditorUiState> = _state.asStateFlow()

    private val _events = Channel<AccountEditorEvent>(Channel.BUFFERED)
    val events: Flow<AccountEditorEvent> = _events.receiveAsFlow()

    init {
        viewModelScope.launch {
            val account = if (route.accountId != 0L) accountRepository.get(route.accountId) else null
            original = account
            if (account != null) {
                colorTouched = true
                val shown = if (account.type == AccountType.CREDIT_CARD) -account.initialBalance else account.initialBalance
                _state.update {
                    it.copy(
                        loading = false,
                        name = account.name,
                        type = account.type,
                        balanceText = toInputText(shown),
                        colorKey = account.colorKey,
                        includeInNetWorth = account.includeInNetWorth,
                        isArchived = account.isArchived,
                        recordCount = accountRepository.recordCount(account.id),
                    )
                }
            } else {
                _state.update { it.copy(loading = false, isEdit = false) }
            }
        }
    }

    fun setName(name: String) = _state.update { it.copy(name = name.take(MAX_NAME_LENGTH), nameError = false) }

    fun setType(type: AccountType) = _state.update {
        it.copy(type = type, colorKey = if (colorTouched) it.colorKey else defaultColorFor(type))
    }

    fun setBalance(text: String) = _state.update { it.copy(balanceText = text.take(16), balanceError = false) }

    fun setColor(key: String) {
        colorTouched = true
        _state.update { it.copy(colorKey = key) }
    }

    fun setIncludeInNetWorth(include: Boolean) = _state.update { it.copy(includeInNetWorth = include) }

    fun save() {
        val state = _state.value
        val name = state.name.trim()
        val parsed = if (state.balanceText.isBlank()) 0L else MoneyFormatter.parse(state.balanceText)
        if (name.isEmpty() || parsed == null) {
            _state.update { it.copy(nameError = name.isEmpty(), balanceError = parsed == null) }
            return
        }
        val initialBalance = if (state.type == AccountType.CREDIT_CARD) -abs(parsed) else parsed
        viewModelScope.launch {
            val base = original ?: AccountEntity(name = name, type = state.type, iconKey = "", colorKey = "", createdAt = 0)
            accountRepository.save(
                base.copy(
                    name = name,
                    type = state.type,
                    initialBalance = initialBalance,
                    iconKey = state.type.name.lowercase(),
                    colorKey = state.colorKey,
                    includeInNetWorth = state.includeInNetWorth,
                ),
            )
            _events.send(AccountEditorEvent.Close)
        }
    }

    fun toggleArchived() {
        val id = original?.id ?: return
        viewModelScope.launch {
            accountRepository.setArchived(id, !_state.value.isArchived)
            _events.send(AccountEditorEvent.Close)
        }
    }

    fun delete() {
        val id = original?.id ?: return
        viewModelScope.launch {
            when (val result = accountRepository.deleteIfUnused(id)) {
                DeleteResult.Deleted -> _events.send(AccountEditorEvent.Close)
                is DeleteResult.InUse -> _state.update { it.copy(recordCount = result.recordCount) }
            }
        }
    }

    companion object {
        const val MAX_NAME_LENGTH = 20
    }
}

fun defaultColorFor(type: AccountType): String = when (type) {
    AccountType.CASH -> CategoryPalette.Green.key
    AccountType.DEBIT_CARD -> CategoryPalette.Indigo.key
    AccountType.CREDIT_CARD -> CategoryPalette.Violet.key
    AccountType.ALIPAY -> CategoryPalette.Sky.key
    AccountType.WECHAT -> CategoryPalette.Green.key
    AccountType.OTHER -> CategoryPalette.Slate.key
}

/** 金额（分）→ 输入框文本：0 显示为空，去掉多余的 0。 */
internal fun toInputText(minor: Long): String =
    if (minor == 0L) "" else BigDecimal.valueOf(minor).movePointLeft(2).stripTrailingZeros().toPlainString()
