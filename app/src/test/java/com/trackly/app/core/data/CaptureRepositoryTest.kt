package com.trackly.app.core.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.trackly.app.core.capture.CaptureSource
import com.trackly.app.core.capture.CaptureStatus
import com.trackly.app.core.capture.PageKind
import com.trackly.app.core.capture.ParsedPayment
import com.trackly.app.core.capture.PaymentApp
import com.trackly.app.core.database.SeedCallback
import com.trackly.app.core.database.TracklyDatabase
import com.trackly.app.core.database.entity.AccountEntity
import com.trackly.app.core.model.AccountType
import com.trackly.app.core.model.CategoryType
import com.trackly.app.core.model.TransactionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "zh-rCN")
class CaptureRepositoryTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val zone = ZoneId.of("Asia/Shanghai")
    private var now = LocalDateTime.of(2026, 12, 9, 12, 30).atZone(zone).toInstant().toEpochMilli()

    private lateinit var db: TracklyDatabase
    private lateinit var transactions: TransactionRepository
    private lateinit var captures: CaptureRepository

    @Before
    fun setUp() {
        // 带预置分类（含子分类）和账户的新库
        db = Room.inMemoryDatabaseBuilder(context, TracklyDatabase::class.java)
            .addCallback(SeedCallback(context))
            .allowMainThreadQueries()
            .build()
        transactions = TransactionRepository(db.transactionDao()) { now }
        captures = CaptureRepository(
            db.captureDao(), db.ruleDao(), db.categoryDao(), db.accountDao(), db.transactionDao(),
            transactions, context.resources, zone = { zone }, clock = { now },
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun payment(
        merchant: String,
        amount: Long = 2_800,
        app: PaymentApp = PaymentApp.WECHAT,
        kind: PageKind = PageKind.PAYMENT_SUCCESS,
        type: TransactionType = TransactionType.EXPENSE,
        method: String = "",
        occurredAt: Long? = null,
    ) = ParsedPayment(app, kind, type, amount, merchant, method, occurredAt)

    private suspend fun accountOfType(type: AccountType) = db.accountDao().getAll().first { it.type == type }
    private suspend fun category(type: CategoryType, iconKey: String) = requireNotNull(db.categoryDao().findActiveByIcon(type, iconKey))
    private suspend fun subcategory(parentId: Long, name: String) = db.categoryDao().getSubcategories(parentId).first { it.name == name }

    @Test
    fun theSamePaymentSeenTwiceIsMerged() = runTest {
        val first = captures.ingest(payment("瑞幸咖啡"), CaptureSource.ACCESSIBILITY)
        assertTrue(first is IngestResult.New)

        // 半分钟后又在账单详情里看到同一笔：带全称和支付方式
        val again = captures.ingest(
            payment("瑞幸咖啡（深圳）有限公司", kind = PageKind.BILL_DETAIL, method = "零钱", occurredAt = now - 30_000),
            CaptureSource.SCREENSHOT,
        )
        assertTrue(again is IngestResult.Existing)
        assertEquals(first.capture.id, again.capture.id)
        assertEquals("瑞幸咖啡", again.capture.merchant)
        assertEquals("零钱", again.capture.method)

        // 金额不同、商户不同、或者隔了很久，都是另一笔
        assertTrue(captures.ingest(payment("瑞幸咖啡", amount = 1_900), CaptureSource.ACCESSIBILITY) is IngestResult.New)
        assertTrue(captures.ingest(payment("滴滴出行"), CaptureSource.ACCESSIBILITY) is IngestResult.New)
        now += 10 * 60_000
        assertTrue(captures.ingest(payment("瑞幸咖啡"), CaptureSource.ACCESSIBILITY) is IngestResult.New)
        assertEquals(4, captures.observePending().first().size)
    }

    @Test
    fun ocrVariantsOfTheSamePaymentAreMergedAndCorrected() = runTest {
        val paidAt = LocalDateTime.of(2026, 12, 9, 11, 20, 33).atZone(zone).toInstant().toEpochMilli()
        fun detail(merchant: String, amount: Long, at: Long) =
            payment(merchant, amount = amount, kind = PageKind.BILL_DETAIL, occurredAt = at)

        val first = captures.ingest(detail("抗州深度求索", 3_000, paidAt), CaptureSource.SCREENSHOT)
        assertTrue(first is IngestResult.New)
        // 同一张截图再识别一次，认错的字对上了：同一笔，商户换成新的读法
        val again = captures.ingest(detail("杭州深度求索", 3_000, paidAt), CaptureSource.SCREENSHOT)
        assertTrue(again is IngestResult.Existing)
        assertEquals(first.capture.id, again.capture.id)
        assertEquals("杭州深度求索", captures.get(first.capture.id)?.merchant)

        // 页面上的付款时间精确到秒相同：商户读得完全不一样（旧规则把标签栏当成了商户）也是同一笔
        val otherAt = paidAt + 60_000
        val wrong = captures.ingest(detail("服务 交易详情", 2_340, otherAt), CaptureSource.SCREENSHOT).capture
        val fixed = captures.ingest(detail("饿了么", 2_340, otherAt), CaptureSource.SCREENSHOT)
        assertEquals(wrong.id, fixed.capture.id)
        assertEquals("饿了么", fixed.capture.merchant)
        assertEquals(2, captures.observePending().first().size)

        // 无障碍读到的原文不会被截图识别覆盖
        val exact = captures.ingest(payment("瑞幸咖啡", amount = 1_800), CaptureSource.ACCESSIBILITY).capture
        captures.ingest(payment("瑞幸咖晡", amount = 1_800), CaptureSource.SCREENSHOT)
        assertEquals("瑞幸咖啡", captures.get(exact.id)?.merchant)
    }

    @Test
    fun suggestsWalletAccountAndCategoryFromKeywords() = runTest {
        val capture = captures.ingest(payment("瑞幸咖啡（科技园店）"), CaptureSource.ACCESSIBILITY).capture
        val described = captures.describe(capture)
        val food = category(CategoryType.EXPENSE, "restaurant")
        assertEquals(accountOfType(AccountType.WECHAT).id, described.suggestion.accountId)
        assertEquals(food.id, described.suggestion.categoryId)
        assertEquals("饮品", described.subcategory?.name)
        assertTrue(described.suggestion.complete)

        // 用银行卡付的就推荐银行卡
        val byCard = captures.ingest(payment("滴滴出行", method = "招商银行储蓄卡(1234)"), CaptureSource.ACCESSIBILITY).capture
        assertEquals(accountOfType(AccountType.DEBIT_CARD).id, captures.suggest(byCard).accountId)
    }

    @Test
    fun creditPaymentsFallBackToTheWalletWithoutACreditCard() = runTest {
        // 预置账户里没有信用卡：花呗付款先推荐支付宝账户，总比上次用的现金接近
        val huabei = captures.ingest(payment("滴滴出行", app = PaymentApp.ALIPAY, method = "花呗"), CaptureSource.SCREENSHOT).capture
        assertEquals(accountOfType(AccountType.ALIPAY).id, captures.suggest(huabei).accountId)

        // 建了信用卡账户之后就推荐它
        val card = db.accountDao().insert(
            AccountEntity(name = "招行信用卡", type = AccountType.CREDIT_CARD, iconKey = "card", colorKey = "red", sortOrder = 9, createdAt = now),
        )
        assertEquals(card, captures.suggest(huabei).accountId)
    }

    @Test
    fun refundsAreSuggestedAsRefundIncome() = runTest {
        val refund = captures.ingest(
            payment("瑞幸咖啡", kind = PageKind.REFUND, type = TransactionType.INCOME),
            CaptureSource.ACCESSIBILITY,
        ).capture
        assertEquals(category(CategoryType.INCOME, "refund").id, captures.suggest(refund).categoryId)
    }

    @Test
    fun remembersWhatTheUserChose() = runTest {
        val shop = category(CategoryType.EXPENSE, "shopping_bag")
        val card = accountOfType(AccountType.DEBIT_CARD)
        val first = captures.ingest(payment("张记小卖部"), CaptureSource.ACCESSIBILITY).capture
        assertNull("没有关键词，第一次推荐不出分类", captures.suggest(first).categoryId)

        val recordId = transactions.save(
            TransactionInput(
                type = TransactionType.EXPENSE, amount = 2_800, accountId = card.id, categoryId = shop.id, occurredAt = now,
            ),
        )
        captures.markRecorded(first.id, recordId, card.id, shop.id, null)
        assertEquals(CaptureStatus.RECORDED, captures.get(first.id)?.status)
        assertEquals(recordId, captures.get(first.id)?.transactionId)

        now += 60 * 60_000
        val next = captures.ingest(payment("张记小卖部（二店）", amount = 1_500), CaptureSource.ACCESSIBILITY).capture
        val suggestion = captures.suggest(next)
        assertEquals(shop.id, suggestion.categoryId)
        assertEquals("微信付款时没认出支付方式，也记住了用的哪个账户", card.id, suggestion.accountId)
    }

    @Test
    fun archivedSubcategoryIsNotSuggestedAgain() = runTest {
        val food = category(CategoryType.EXPENSE, "restaurant")
        val lunch = subcategory(food.id, "午餐")
        val wechat = accountOfType(AccountType.WECHAT)
        val first = captures.ingest(payment("张记小卖部"), CaptureSource.ACCESSIBILITY).capture
        val recordId = transactions.save(
            TransactionInput(
                type = TransactionType.EXPENSE, amount = 2_800, accountId = wechat.id,
                categoryId = food.id, subcategoryId = lunch.id, occurredAt = now,
            ),
        )
        captures.markRecorded(first.id, recordId, wechat.id, food.id, lunch.id)
        db.categoryDao().update(lunch.copy(isArchived = true))

        now += 60 * 60_000
        val next = captures.ingest(payment("张记小卖部"), CaptureSource.ACCESSIBILITY).capture
        val suggestion = captures.suggest(next)
        assertEquals(food.id, suggestion.categoryId)
        assertNull(suggestion.subcategoryId)
    }

    @Test
    fun recordWithSuggestionCreatesTheRecordOnce() = runTest {
        val capture = captures.ingest(payment("滴滴出行", amount = 1_560), CaptureSource.ACCESSIBILITY).capture
        val recordId = requireNotNull(captures.recordWithSuggestion(capture.id))
        val record = requireNotNull(db.transactionDao().getById(recordId))
        val transport = category(CategoryType.EXPENSE, "bus")
        assertEquals(1_560L, record.amount)
        assertEquals(transport.id, record.categoryId)
        assertEquals(subcategory(transport.id, "打车").id, record.subcategoryId)
        assertEquals("滴滴出行", record.note)
        assertEquals(accountOfType(AccountType.WECHAT).id, record.accountId)
        assertEquals(CaptureStatus.RECORDED, captures.get(capture.id)?.status)
        // 已经记过的不会再记一次；推荐不出分类的也不会被直接记下
        assertNull(captures.recordWithSuggestion(capture.id))
        val unknown = captures.ingest(payment("张记小卖部"), CaptureSource.ACCESSIBILITY).capture
        assertNull(captures.recordWithSuggestion(unknown.id))
    }

    @Test
    fun ignoreRestoreAndPurge() = runTest {
        val capture = captures.ingest(payment("瑞幸咖啡"), CaptureSource.ACCESSIBILITY).capture
        captures.ignore(capture.id)
        assertTrue(captures.observePending().first().isEmpty())
        captures.restore(capture.id)
        assertEquals(1, captures.observePending().first().size)

        captures.ignore(capture.id)
        now += 61L * 24 * 60 * 60 * 1000
        captures.purgeOld()
        assertNull("已处理的记录 60 天后清理", captures.get(capture.id))
    }

    @Test
    fun findsNearbyRecordsForTheDuplicateHint() = runTest {
        val wechat = accountOfType(AccountType.WECHAT)
        val food = category(CategoryType.EXPENSE, "restaurant")
        transactions.save(
            TransactionInput(
                type = TransactionType.EXPENSE, amount = 2_800, accountId = wechat.id, categoryId = food.id, occurredAt = now - 5 * 60_000,
            ),
        )
        assertNotNull(captures.findNearbyRecord(TransactionType.EXPENSE, 2_800, now))
        assertNull(captures.findNearbyRecord(TransactionType.EXPENSE, 2_900, now))
        assertNull(captures.findNearbyRecord(TransactionType.EXPENSE, 2_800, now + 60 * 60_000))
    }
}
