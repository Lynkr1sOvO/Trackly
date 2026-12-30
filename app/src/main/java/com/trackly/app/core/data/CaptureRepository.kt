package com.trackly.app.core.data

import android.content.res.Resources
import com.trackly.app.core.capture.CaptureSource
import com.trackly.app.core.capture.CaptureStatus
import com.trackly.app.core.capture.CategorySuggester
import com.trackly.app.core.capture.MerchantName
import com.trackly.app.core.capture.ParsedPayment
import com.trackly.app.core.capture.PaymentApp
import com.trackly.app.core.database.DefaultData
import com.trackly.app.core.database.dao.AccountDao
import com.trackly.app.core.database.dao.CaptureDao
import com.trackly.app.core.database.dao.CategoryDao
import com.trackly.app.core.database.dao.RuleDao
import com.trackly.app.core.database.dao.TransactionDao
import com.trackly.app.core.database.entity.AccountEntity
import com.trackly.app.core.database.entity.CapturedPaymentEntity
import com.trackly.app.core.database.entity.CategoryEntity
import com.trackly.app.core.database.entity.MerchantRuleEntity
import com.trackly.app.core.database.entity.PaymentMethodRuleEntity
import com.trackly.app.core.database.entity.TransactionEntity
import com.trackly.app.core.model.AccountType
import com.trackly.app.core.model.CategoryType
import com.trackly.app.core.model.TransactionType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.mapLatest
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

sealed interface IngestResult {
    val capture: CapturedPaymentEntity

    /** 新的一笔，需要提醒用户确认。 */
    data class New(override val capture: CapturedPaymentEntity) : IngestResult

    /** 之前已经识别过（可能已入账或已忽略），不再重复提醒。 */
    data class Existing(override val capture: CapturedPaymentEntity) : IngestResult
}

/** 识别记录的推荐账户和分类，都可能为空。 */
data class CaptureSuggestion(val accountId: Long? = null, val categoryId: Long? = null, val subcategoryId: Long? = null) {
    /** 账户和分类都有了，才能不打开记账页直接入账。 */
    val complete: Boolean get() = accountId != null && categoryId != null
}

/** 一条识别记录连同推荐结果，供首页待确认列表和通知显示。 */
data class DescribedCapture(
    val capture: CapturedPaymentEntity,
    val suggestion: CaptureSuggestion,
    val account: AccountEntity?,
    val category: CategoryEntity?,
    val subcategory: CategoryEntity?,
)

/**
 * 自动记账的识别记录：去重、推荐账户和分类、入账后记住用户的选择。
 * 推荐顺序：先看记住的规则，再按内置关键词，都没有就留空让用户选。
 */
class CaptureRepository(
    private val captureDao: CaptureDao,
    private val ruleDao: RuleDao,
    private val categoryDao: CategoryDao,
    private val accountDao: AccountDao,
    private val transactionDao: TransactionDao,
    private val transactionRepository: TransactionRepository,
    private val resources: Resources,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    private val clock: () -> Long = System::currentTimeMillis,
    /** 一条识别记录处理完（入账或忽略）时调用，用来收起它的通知。 */
    private val onHandled: (Long) -> Unit = {},
) {
    fun observePending(): Flow<List<DescribedCapture>> =
        captureDao.observePending().mapLatest { captures -> captures.map { describe(it) } }

    fun observeLearnedMerchantCount(): Flow<Int> = ruleDao.observeMerchantRuleCount()

    suspend fun get(id: Long): CapturedPaymentEntity? = captureDao.getById(id)

    /**
     * 收下一笔识别结果。同收支、同金额、前后 3 分钟内、商户对得上（或有一边没认出商户）的算同一笔，不新建。
     * 页面上写着的付款时间精确到秒都一样时，商户认错了字也算同一笔。
     *
     * 合并时：截图识别来的商户、支付方式可能认错字，再识别一次或无障碍读到原文时换成新的；
     * 无障碍读到的是原文，不会被截图识别覆盖。
     */
    suspend fun ingest(parsed: ParsedPayment, source: CaptureSource): IngestResult {
        val now = clock()
        val occurredAt = parsed.occurredAt ?: now
        val similar = captureDao.findSimilar(parsed.type, parsed.amount, occurredAt - DEDUPE_WINDOW, occurredAt + DEDUPE_WINDOW)
            .firstOrNull { (parsed.occurredAt != null && it.occurredAt == parsed.occurredAt) || sameMerchant(it.merchant, parsed.merchant) }
        if (similar != null) {
            val replace = similar.source == CaptureSource.SCREENSHOT
            val merged = similar.copy(
                source = if (replace) source else similar.source,
                app = if (similar.app == PaymentApp.OTHER) parsed.app else similar.app,
                merchant = if (replace && parsed.merchant.isNotBlank()) parsed.merchant else similar.merchant.ifBlank { parsed.merchant },
                method = if (replace && parsed.method.isNotBlank()) parsed.method else similar.method.ifBlank { parsed.method },
            )
            if (merged != similar) captureDao.update(merged)
            return IngestResult.Existing(merged)
        }
        val entity = CapturedPaymentEntity(
            source = source,
            app = parsed.app,
            kind = parsed.kind,
            type = parsed.type,
            amount = parsed.amount,
            merchant = parsed.merchant,
            method = parsed.method,
            occurredAt = occurredAt,
            capturedAt = now,
        )
        return IngestResult.New(entity.copy(id = captureDao.insert(entity)))
    }

    suspend fun describe(capture: CapturedPaymentEntity): DescribedCapture {
        val suggestion = suggest(capture)
        return DescribedCapture(
            capture = capture,
            suggestion = suggestion,
            account = suggestion.accountId?.let { accountDao.getById(it) },
            category = suggestion.categoryId?.let { categoryDao.getById(it) },
            subcategory = suggestion.subcategoryId?.let { categoryDao.getById(it) },
        )
    }

    suspend fun suggest(capture: CapturedPaymentEntity): CaptureSuggestion {
        val (categoryId, subcategoryId) = learnedCategory(capture) ?: hintedCategory(capture)
        return CaptureSuggestion(accountId = suggestAccount(capture.app, capture.method), categoryId = categoryId, subcategoryId = subcategoryId)
    }

    /** 入账后：标记为已记，并记住这次选的分类和账户，下次同一商户、同一支付方式直接推荐。 */
    suspend fun markRecorded(captureId: Long, transactionId: Long, accountId: Long, categoryId: Long?, subcategoryId: Long?) {
        val capture = captureDao.getById(captureId) ?: return
        captureDao.setStatus(captureId, CaptureStatus.RECORDED, transactionId)
        onHandled(captureId)
        val now = clock()
        val merchant = MerchantName.normalize(capture.merchant)
        if (merchant.isNotEmpty() && categoryId != null) {
            ruleDao.upsertMerchantRule(MerchantRuleEntity(merchant, categoryId, subcategoryId, now))
        }
        // 没认出支付方式时记在“空支付方式”下：例如总用银行卡付微信，就记住“微信 → 那张卡”
        ruleDao.upsertMethodRule(PaymentMethodRuleEntity(capture.app, MerchantName.normalizeMethod(capture.method), accountId, now))
    }

    /**
     * 通知上的“记下”：按推荐直接入账，返回新记录的 id；推荐不完整或已处理过时返回 null。
     * 不经过预算提醒：后台入账时界面不在，提醒也显示不出来。
     */
    suspend fun recordWithSuggestion(captureId: Long): Long? {
        val capture = captureDao.getById(captureId)?.takeIf { it.status == CaptureStatus.PENDING } ?: return null
        val suggestion = suggest(capture)
        val accountId = suggestion.accountId ?: return null
        val categoryId = suggestion.categoryId ?: return null
        val transactionId = transactionRepository.save(
            TransactionInput(
                type = capture.type,
                amount = capture.amount,
                accountId = accountId,
                categoryId = categoryId,
                subcategoryId = suggestion.subcategoryId,
                occurredAt = capture.occurredAt,
                note = capture.merchant.take(MAX_NOTE_LENGTH),
            ),
        )
        markRecorded(captureId, transactionId, accountId, categoryId, suggestion.subcategoryId)
        return transactionId
    }

    suspend fun ignore(id: Long) {
        captureDao.setStatus(id, CaptureStatus.IGNORED, null)
        onHandled(id)
    }

    suspend fun restore(id: Long) = captureDao.setStatus(id, CaptureStatus.PENDING, null)

    /** 前后 10 分钟内同收支同金额的已有记录，用于“可能重复”提示。 */
    suspend fun findNearbyRecord(type: TransactionType, amount: Long, occurredAt: Long): TransactionEntity? =
        transactionDao.findNear(type, amount, occurredAt - NEARBY_WINDOW, occurredAt + NEARBY_WINDOW, occurredAt)

    /** 清理 60 天前已处理的识别记录。 */
    suspend fun purgeOld() {
        captureDao.purgeHandled(clock() - KEEP_HANDLED)
    }

    suspend fun clearLearnedRules() {
        ruleDao.clearMerchantRules()
        ruleDao.clearMethodRules()
    }

    private suspend fun learnedCategory(capture: CapturedPaymentEntity): Pair<Long?, Long?>? {
        val merchant = MerchantName.normalize(capture.merchant).ifEmpty { return null }
        val rule = ruleDao.merchantRule(merchant) ?: return null
        val category = categoryDao.getById(rule.categoryId) ?: return null
        if (category.isArchived || category.type != capture.type.categoryType()) return null
        // 子分类后来被归档或挪走了，就只推荐大类
        val subcategoryId = rule.subcategoryId
            ?.let { categoryDao.getById(it) }
            ?.takeIf { !it.isArchived && it.parentId == category.id }
            ?.id
        return category.id to subcategoryId
    }

    private suspend fun hintedCategory(capture: CapturedPaymentEntity): Pair<Long?, Long?> {
        val hour = Instant.ofEpochMilli(capture.occurredAt).atZone(zone()).hour
        val hint = CategorySuggester.suggest(capture.type, capture.kind, capture.merchant, hour) ?: return null to null
        val category = categoryDao.findActiveByIcon(hint.type, hint.iconKey) ?: return null to null
        val subcategoryName = hint.subcategoryIndex?.let {
            DefaultData.subcategoryNames(resources, hint.type, hint.iconKey).getOrNull(it)
        }
        val subcategory = subcategoryName?.let { name ->
            categoryDao.getSubcategories(category.id).firstOrNull { it.name == name && !it.isArchived }
        }
        return category.id to subcategory?.id
    }

    /** 用这个 App 付款、但不知道具体支付方式时推荐的账户。 */
    suspend fun walletAccount(app: PaymentApp): Long? = suggestAccount(app, method = "")

    private suspend fun suggestAccount(app: PaymentApp, method: String): Long? {
        val active = accountDao.getAll().filterNot { it.isArchived }
        ruleDao.methodRule(app, MerchantName.normalizeMethod(method))
            ?.accountId?.takeIf { id -> active.any { it.id == id } }
            ?.let { return it }
        fun firstOf(type: AccountType?) = type?.let { wanted ->
            active.filter { it.type == wanted }.minByOrNull { it.sortOrder }?.id
        }
        // 用花呗付但没建信用卡账户时，退回到这个 App 的钱包账户；选过一次正确的账户后就会记住
        return firstOf(CategorySuggester.accountType(app, method)) ?: firstOf(walletOf(app))
    }

    private fun walletOf(app: PaymentApp): AccountType? = when (app) {
        PaymentApp.WECHAT -> AccountType.WECHAT
        PaymentApp.ALIPAY -> AccountType.ALIPAY
        PaymentApp.OTHER -> null
    }

    private fun sameMerchant(a: String, b: String): Boolean {
        if (a.isBlank() || b.isBlank()) return true
        val x = MerchantName.normalize(a)
        val y = MerchantName.normalize(b)
        // 成功页常写简称，账单详情写全称：“瑞幸咖啡” 和 “瑞幸咖啡（深圳）有限公司”
        if (x.contains(y) || y.contains(x)) return true
        // 截图识别认错一两个字：“杭州深度求索”和“抗州深度求索”。差的字不超过较短一方的四分之一
        val shorter = min(x.length, y.length)
        if (shorter < 3) return false
        val limit = max(1, shorter / 4)
        return abs(x.length - y.length) <= limit && editDistance(x, y) <= limit
    }

    private fun editDistance(a: String, b: String): Int {
        var previous = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val current = IntArray(b.length + 1)
            current[0] = i
            for (j in 1..b.length) {
                val substitution = previous[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1
                current[j] = minOf(substitution, previous[j] + 1, current[j - 1] + 1)
            }
            previous = current
        }
        return previous[b.length]
    }

    private fun TransactionType.categoryType(): CategoryType? = when (this) {
        TransactionType.EXPENSE -> CategoryType.EXPENSE
        TransactionType.INCOME -> CategoryType.INCOME
        TransactionType.TRANSFER -> null
    }

    companion object {
        private const val DEDUPE_WINDOW = 3 * 60_000L
        private const val NEARBY_WINDOW = 10 * 60_000L
        private const val KEEP_HANDLED = 60L * 24 * 60 * 60 * 1000
        private const val MAX_NOTE_LENGTH = 100
    }
}
