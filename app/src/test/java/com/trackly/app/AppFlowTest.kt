package com.trackly.app

import android.content.Intent
import android.net.Uri
import android.os.Looper
import androidx.activity.BackEventCompat
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.trackly.app.core.capture.CaptureSource
import com.trackly.app.core.capture.PageKind
import com.trackly.app.core.capture.ParsedPayment
import com.trackly.app.core.capture.PaymentApp
import com.trackly.app.core.capture.TextPiece
import com.trackly.app.core.data.BudgetRepository
import com.trackly.app.core.data.CaptureRepository
import com.trackly.app.core.data.SettingsRepository
import com.trackly.app.core.data.TransactionInput
import com.trackly.app.core.data.TransactionRepository
import com.trackly.app.core.database.dao.AccountDao
import com.trackly.app.core.database.dao.CategoryDao
import com.trackly.app.core.database.dao.RuleDao
import com.trackly.app.core.database.dao.TransactionDao
import com.trackly.app.core.model.AccountType
import com.trackly.app.core.model.CategoryType
import com.trackly.app.core.model.TransactionType
import com.trackly.app.core.util.DateRanges
import com.trackly.app.core.util.toLocalDate
import com.trackly.app.core.util.toLocalDateTime
import com.trackly.app.feature.capture.ScreenshotReader
import com.trackly.app.navigation.ExternalAction
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.koin.core.context.loadKoinModules
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import java.util.TimeZone

/**
 * 在 JVM 上启动完整的 App（真实的 Koin、Room、DataStore），走一遍主要页面和“记一笔”流程。
 * 用 `gradlew recordRoborazziDebug` 运行时会把截图保存到 app/build/outputs/roborazzi。
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    application = TracklyApp::class,
    qualifiers = "zh-rCN-w411dp-h914dp-normal-long-notround-any-420dpi-keyshidden-nonav",
)
class AppFlowTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @After
    fun tearDown() {
        stopKoin()
    }

    private fun shot(name: String) {
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    /** 本月写入一批示例记录，并设置预算。 */
    private fun seedSampleData() = runBlocking {
        val koin = GlobalContext.get()
        val categories = koin.get<CategoryDao>().getAll().filter { it.parentId == null }
        val accounts = koin.get<AccountDao>().getAll()
        val transactions = koin.get<TransactionRepository>()
        val expense = categories.filter { it.type == CategoryType.EXPENSE }
        val income = categories.filter { it.type == CategoryType.INCOME }
        val today = LocalDate.now()

        fun at(daysAgo: Long, hour: Int): Long {
            val date = today.minusDays(daysAgo).let { if (it.month != today.month) today else it }
            return DateRanges.combine(date, hour * 3_600_000L)
        }

        val samples = listOf(
            Triple(0L, 0, 2_800L) to "午饭",
            Triple(0L, 1, 1_200L) to "地铁",
            Triple(1L, 2, 25_900L) to "",
            Triple(1L, 0, 3_650L) to "和同事聚餐",
            Triple(2L, 3, 8_900L) to "洗衣液",
            Triple(2L, 6, 6_800L) to "电影",
            Triple(3L, 0, 1_850L) to "",
            Triple(4L, 4, 300_000L) to "房租",
            Triple(5L, 5, 9_900L) to "话费",
        )
        samples.forEachIndexed { index, (spec, note) ->
            val (daysAgo, categoryIndex, amount) = spec
            transactions.save(
                TransactionInput(
                    type = TransactionType.EXPENSE,
                    amount = amount,
                    accountId = accounts[index % 3].id,
                    categoryId = expense[categoryIndex].id,
                    occurredAt = at(daysAgo, 9 + index),
                    note = note,
                ),
            )
        }
        transactions.save(
            TransactionInput(
                type = TransactionType.INCOME,
                amount = 1_250_000,
                accountId = accounts[3].id,
                categoryId = income[0].id,
                occurredAt = at(3, 10),
            ),
        )
        transactions.save(
            TransactionInput(
                type = TransactionType.TRANSFER,
                amount = 200_000,
                accountId = accounts[3].id,
                toAccountId = accounts[2].id,
                occurredAt = at(3, 11),
            ),
        )
        val budgets = koin.get<BudgetRepository>()
        budgets.setTotal(600_000)
        budgets.setForCategory(expense[0].id, 60_000)
    }

    @Test
    fun mainScreensRender() {
        seedSampleData()
        composeRule.onNodeWithText("本月预算").assertExists()
        shot("01_home")

        composeRule.onAllNodesWithText("统计").onFirst().performClick()
        composeRule.onNodeWithText("分类排行").assertExists()
        shot("02_stats")

        composeRule.onAllNodesWithText("资产").onFirst().performClick()
        composeRule.onNodeWithText("净资产").assertExists()
        shot("03_accounts")

        composeRule.onAllNodesWithText("我的").onFirst().performClick()
        composeRule.onNodeWithText("分类管理").assertExists()
        shot("04_me")
    }

    @Test
    @Config(qualifiers = "+night")
    fun darkThemeRenders() {
        seedSampleData()
        shot("07_home_dark")
        openCalendar()
        shot("18_calendar_dark")
        composeRule.onAllNodesWithText("统计").onFirst().performClick()
        composeRule.onNodeWithText("分类排行").assertExists()
        shot("08_stats_dark")
    }

    @Test
    @Config(qualifiers = "+en-rUS")
    fun englishLocaleRenders() {
        seedSampleData()
        composeRule.onNodeWithText("This month's budget").assertExists()
        shot("09_home_en")
        openCalendar("Calendar", "Today")
        shot("19_calendar_en")
        composeRule.onAllNodesWithText("Me").onFirst().performClick()
        composeRule.onNodeWithText("Export backup").assertExists()
        shot("10_me_en")
    }

    @Test
    fun addRecordWithKeypad() {
        seedSampleData()
        val before = runBlocking { GlobalContext.get().get<TransactionDao>().getAll().size }

        composeRule.onNodeWithContentDescription("记一笔").performClick()
        composeRule.waitForIdle()
        listOf("3", "8", ".", "5").forEach { key ->
            composeRule.onNode(hasContentDescription(key, substring = false)).performClick()
        }
        composeRule.onNode(hasText("餐饮")).performClick()
        // 选了分类后出现它的子分类，点一个就不用写备注
        composeRule.waitForIdle()
        composeRule.onNodeWithText("午餐").performClick()
        shot("05_editor")

        composeRule.onNodeWithText("完成").performClick()
        // 保存先在 Room 的后台线程执行，再回到主线程继续；Robolectric 的主线程消息循环
        // 只有被推进时才会执行这些回调，所以每次检查前先推进一次主循环
        val dao = GlobalContext.get().get<TransactionDao>()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            shadowOf(Looper.getMainLooper()).idle()
            runBlocking { dao.getAll().size } == before + 1
        }
        // 写库之后还会记住账户、检查预算，然后才关闭记账页；等它真正回到首页
        composeRule.waitUntil(timeoutMillis = 5_000) {
            shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodesWithText("完成").fetchSemanticsNodes().isEmpty()
        }
        composeRule.waitForIdle()

        val records = runBlocking { dao.getAll() }
        assertEquals(before + 1, records.size)
        val added = records.maxBy { it.createdAt }
        assertEquals(3_850L, added.amount)
        val lunch = runBlocking { GlobalContext.get().get<CategoryDao>().getAll() }
            .first { it.name == "午餐" && it.parentId == added.categoryId }
        assertEquals(lunch.id, added.subcategoryId)
        composeRule.onNodeWithText("−38.50").assertExists()
        composeRule.onNode(hasText("午餐 · ", substring = true)).assertExists()
        shot("06_home_after_add")
    }

    @Test
    fun undoAfterSwipeDeleteKeepsRecord() {
        seedSampleData()
        val dao = GlobalContext.get().get<TransactionDao>()
        val before = runBlocking { dao.getAll().size }
        val row = hasText("和同事聚餐", substring = true)

        // 一路滑到底也只是露出删除按钮，不会直接删掉
        composeRule.onNode(row).performTouchInput { swipeLeft() }
        composeRule.waitForIdle()
        shot("12_swipe_revealed")
        assertEquals(before, runBlocking { dao.getAll().size })

        // 点一下条目只是收起按钮，不会打开记录
        composeRule.onNode(row).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("删除").assertDoesNotExist()
        composeRule.onAllNodesWithText("完成").assertCountEquals(0)

        composeRule.onNode(row).performTouchInput { swipeLeft() }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("删除").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            shadowOf(Looper.getMainLooper()).idle()
            runBlocking { dao.getAll().size } == before - 1 &&
                composeRule.onAllNodesWithText("撤销").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("撤销").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            shadowOf(Looper.getMainLooper()).idle()
            runBlocking { dao.getAll().size } == before
        }

        // 记录回到列表后再多跑一会儿：曾经出现过恢复的那一帧又把它删掉的问题
        val deadline = System.currentTimeMillis() + 1_500
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            composeRule.waitForIdle()
            Thread.sleep(50)
        }
        assertEquals(before, runBlocking { dao.getAll().size })
        composeRule.onNode(row).assertExists()
    }

    @Test
    fun predictiveBackSlidesPageAwayInsteadOfShrinking() {
        composeRule.onAllNodesWithText("我的").onFirst().performClick()
        composeRule.onNodeWithText("分类管理").performClick()
        composeRule.waitForIdle()
        val before = composeRule.onNodeWithText("餐饮").getBoundsInRoot()
        val root = composeRule.onRoot().getBoundsInRoot()
        val screenWidth = (root.right - root.left).value

        // 模拟从屏幕左边缘开始的返回手势，停在一半的位置
        val dispatcher = composeRule.activity.onBackPressedDispatcher
        composeRule.runOnIdle {
            dispatcher.dispatchOnBackStarted(BackEventCompat(0f, 800f, 0f, BackEventCompat.EDGE_LEFT))
            dispatcher.dispatchOnBackProgressed(BackEventCompat(540f, 800f, 0.5f, BackEventCompat.EDGE_LEFT))
        }
        composeRule.waitForIdle()
        shot("11_predictive_back_half")
        val during = composeRule.onNodeWithText("餐饮").getBoundsInRoot()

        // 当前页跟着手指向右平移了半屏，大小不变（Navigation 默认会把它缩小到 70%）。
        // 右半边已经移出屏幕会被裁掉，所以用高度判断有没有缩放
        assertEquals((before.bottom - before.top).value, (during.bottom - during.top).value, 0.5f)
        assertEquals(before.left.value + screenWidth / 2, during.left.value, screenWidth * 0.05f)

        composeRule.runOnIdle { dispatcher.dispatchOnBackCancelled() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("餐饮").assertExists()
    }

    private fun idleUntil(condition: () -> Boolean) {
        composeRule.waitUntil(timeoutMillis = 5_000) {
            shadowOf(Looper.getMainLooper()).idle()
            condition()
        }
    }

    @Test
    fun pendingPaymentOpensAPrefilledEditor() {
        seedSampleData()
        val captures = GlobalContext.get().get<CaptureRepository>()
        runBlocking {
            captures.ingest(
                ParsedPayment(PaymentApp.WECHAT, PageKind.PAYMENT_SUCCESS, TransactionType.EXPENSE, 2_800, "瑞幸咖啡"),
                CaptureSource.ACCESSIBILITY,
            )
        }
        idleUntil { composeRule.onAllNodesWithText("待确认").fetchSemanticsNodes().isNotEmpty() }
        shot("13_pending")

        composeRule.onNodeWithText("瑞幸咖啡").performClick()
        // 等预填的金额出现（分类、账户在同一次更新里到位）再截图
        idleUntil { composeRule.onAllNodesWithText("28").fetchSemanticsNodes().isNotEmpty() }
        composeRule.waitForIdle()
        shot("14_editor_from_capture")
        composeRule.onNodeWithText("完成").performClick()

        val dao = GlobalContext.get().get<TransactionDao>()
        idleUntil { runBlocking { dao.getAll().any { it.note == "瑞幸咖啡" } } }
        val record = runBlocking { dao.getAll().first { it.note == "瑞幸咖啡" } }
        val categories = runBlocking { GlobalContext.get().get<CategoryDao>().getAll() }
        assertEquals(2_800L, record.amount)
        assertEquals(categories.first { it.iconKey == "restaurant" && it.parentId == null }.id, record.categoryId)
        assertEquals("饮品", categories.first { it.id == record.subcategoryId }.name)
        // 记账页关闭，待确认里没有这一笔了；规则在标记已记之后才写入，所以等它而不是立刻断言
        idleUntil { composeRule.onAllNodesWithText("完成").fetchSemanticsNodes().isEmpty() }
        idleUntil { composeRule.onAllNodesWithText("待确认").fetchSemanticsNodes().isEmpty() }
        val rules = GlobalContext.get().get<RuleDao>()
        idleUntil { runBlocking { rules.allMerchantRules().map { it.merchant } == listOf("瑞幸咖啡") } }
    }

    /** 切到日历页签，等原来那页退场、今天的记录读出来（日期标题出现在月历下面）。 */
    private fun openCalendar(tab: String = "日历", today: String = "今天") {
        composeRule.onNodeWithText(tab).performClick()
        composeRule.waitForIdle()
        idleUntil { composeRule.onAllNodesWithText(today).fetchSemanticsNodes().isNotEmpty() }
        composeRule.waitForIdle()
    }

    /** 月历里的某一天。 */
    private fun dayCell(date: LocalDate) =
        composeRule.onNodeWithContentDescription("${date.monthValue}月${date.dayOfMonth}日", substring = true)

    /** 等下面的日期标题换成这一天。 */
    private fun waitForDay(date: LocalDate) = idleUntil {
        composeRule.onAllNodesWithText("${date.monthValue}月${date.dayOfMonth}日").fetchSemanticsNodes().isNotEmpty()
    }

    @Test
    fun calendarShowsADayAndBackfillsAnother() {
        seedSampleData()
        openCalendar()
        // 今天的记录列在月历下面
        composeRule.onNode(hasText("午饭 · ", substring = true)).assertExists()
        shot("16_calendar")

        // 左右滑动翻月：停在上个月时选中 1 号，那天没有记录
        val target = LocalDate.now().minusMonths(1).withDayOfMonth(12)
        dayCell(LocalDate.now().withDayOfMonth(12))
            .performTouchInput { swipeRight(startX = centerX, endX = centerX + 600f) }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("${target.year}年${target.monthValue}月").assertExists()
        waitForDay(target.withDayOfMonth(1))
        composeRule.onNodeWithText("这一天没有记录，点 + 补记").assertExists()

        // 点 12 号，再点 + 连着补两笔：点“再记”后日期不变
        val dao = GlobalContext.get().get<TransactionDao>()
        fun amounts() = runBlocking { dao.getAll() }.filter { it.occurredAt.toLocalDate() == target }.map { it.amount }
        fun enter(vararg keys: String) {
            keys.forEach { key -> composeRule.onNode(hasContentDescription(key, substring = false)).performClick() }
            composeRule.onNode(hasText("餐饮")).performClick()
            composeRule.waitForIdle()
        }
        dayCell(target).performClick()
        waitForDay(target)
        composeRule.onNodeWithContentDescription("记一笔").performClick()
        composeRule.waitForIdle()
        enter("1", "2")
        composeRule.onNodeWithText("再记").performClick()
        // 等到提示“已记下”：这时上一笔的金额和分类才清空，可以输下一笔
        idleUntil { composeRule.onAllNodesWithText("已记下").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(listOf(1_200L), amounts())
        enter("5")
        composeRule.onNodeWithText("完成").performClick()
        idleUntil { amounts().sorted() == listOf(500L, 1_200L) }

        // 回到日历：还停在那一天，列表和格子里都有刚补的两笔
        idleUntil { composeRule.onAllNodesWithText("−12.00").fetchSemanticsNodes().isNotEmpty() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("−5.00").assertExists()
        composeRule.onNode(
            hasContentDescription("${target.monthValue}月12日", substring = true) and
                hasContentDescription("支出 17.00", substring = true),
        ).assertIsSelected()
        shot("17_calendar_backfilled")

        // “今天”回到本月，选中今天
        composeRule.onNodeWithText("今天").performClick()
        idleUntil { composeRule.onAllNodes(hasText("午饭 · ", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("${LocalDate.now().year}年${LocalDate.now().monthValue}月").assertExists()
    }

    @Test
    fun calendarCountsEveryTapOnTheArrows() {
        openCalendar()
        // 第一下的翻页动画还没过半就点第二下，也要算数
        composeRule.mainClock.autoAdvance = false
        repeat(2) {
            composeRule.onNodeWithContentDescription("上一页").performClick()
            composeRule.mainClock.advanceTimeBy(48)
        }
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        val target = LocalDate.now().minusMonths(2)
        composeRule.onNodeWithText("${target.year}年${target.monthValue}月").assertExists()
        waitForDay(target.withDayOfMonth(1))
    }

    @Test
    fun calendarJumpsStraightToAPickedMonth() {
        openCalendar()
        val now = LocalDate.now()
        composeRule.onNodeWithText("${now.year}年${now.monthValue}月").performClick()
        composeRule.waitForIdle()
        // 月份选择器里退回一年，选同一个月
        composeRule.onNode(hasContentDescription("上一页") and hasAnyAncestor(isDialog())).performClick()
        composeRule.waitForIdle()
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithText("${now.monthValue}月").performClick()

        // 月历会先跳到目标旁边再滑过去，标题不能跟着闪过那个月
        val target = now.minusYears(1)
        val neighbour = target.plusMonths(1)
        repeat(30) {
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.onNodeWithText("${neighbour.year}年${neighbour.monthValue}月").assertDoesNotExist()
        }
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        composeRule.onNodeWithText("${target.year}年${target.monthValue}月").assertExists()
        waitForDay(target.withDayOfMonth(1))
    }

    @Test
    fun calendarStartsWeeksOnTheChosenDay() {
        runBlocking { GlobalContext.get().get<SettingsRepository>().setFirstDayOfWeek(DayOfWeek.SUNDAY) }
        openCalendar()
        val sunday = LocalDate.now().withDayOfMonth(1).with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
        // 周日在最左边一列；从周一开始的话，周日会在最右边
        assertTrue(dayCell(sunday).getBoundsInRoot().left < dayCell(sunday.plusDays(1)).getBoundsInRoot().left)
    }

    @Test
    fun calendarKeepsTheChosenDay() {
        openCalendar()
        composeRule.onNodeWithContentDescription("上一页").performClick()
        composeRule.waitForIdle()
        val target = LocalDate.now().minusMonths(1).withDayOfMonth(12)
        dayCell(target).performClick()
        waitForDay(target)
        fun assertStillThere() {
            composeRule.waitForIdle()
            waitForDay(target)
            composeRule.onNodeWithText("${target.year}年${target.monthValue}月").assertExists()
            dayCell(target).assertIsSelected()
        }

        // 切到别的页签再回来
        composeRule.onNodeWithText("统计").performClick()
        composeRule.waitForIdle()
        dayCell(target).assertDoesNotExist()
        composeRule.onNodeWithText("日历").performClick()
        assertStillThere()

        // 转屏、切换深色模式这类重建
        composeRule.activityRule.scenario.recreate()
        assertStillThere()
    }

    /** 应用留在后台、隔天再打开。用时区让“今天”往后走：最西和最东的时区差 26 小时，日期永远不同。 */
    @Test
    fun calendarFollowsTheDateWhenReopened() {
        val original = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Etc/GMT+12"))
            val before = LocalDate.now()
            openCalendar()
            dayCell(before).assertIsSelected()

            composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
            TimeZone.setDefault(TimeZone.getTimeZone("Etc/GMT-14"))
            val after = LocalDate.now()
            assertTrue(after > before)
            composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
            composeRule.waitForIdle()
            waitForDay(after)
            composeRule.waitForIdle()
            dayCell(after).assertIsSelected()
            composeRule.onNodeWithText("${after.year}年${after.monthValue}月").assertExists()
        } finally {
            TimeZone.setDefault(original)
        }
    }

    /** 新版的页面可能和旧版不一样：带着旧版保存的页面状态恢复会崩溃。 */
    @Test
    fun startsFromHomeAfterAnUpdate() {
        openCalendar()
        val context = composeRule.activity
        shadowOf(context.packageManager).getInternalMutablePackageInfo(context.packageName).lastUpdateTime += 1_000
        composeRule.activityRule.scenario.recreate()
        idleUntil { composeRule.onAllNodesWithText("这个月还没有记账").fetchSemanticsNodes().isNotEmpty() }
    }

    /** App 已经打开时，从外面（分享、通知）进来一个 Intent。 */
    private fun deliver(intent: Intent) = composeRule.runOnUiThread {
        val activity = composeRule.activity
        val launchIntent = activity.intent
        MainActivity::class.java.getDeclaredMethod("onNewIntent", Intent::class.java)
            .apply { isAccessible = true }
            .invoke(activity, intent)
        // onNewIntent 会 setIntent(intent)。ActivityScenario 只认启动时的 intent，不换回来的话
        // 测试结束关闭页面时它会一直等下去（Robolectric 里时间不走，永不超时）
        activity.intent = launchIntent
    }

    @Test
    fun transferReminderOpensAnEditorWithTimeAndAccount() {
        seedSampleData()
        val yesterday = LocalDate.now().minusDays(1).atTime(20, 15)
        val occurredAt = DateRanges.combine(yesterday.toLocalDate(), (20 * 60 + 15) * 60_000L)
        // 点“刚在微信转了一笔账”的通知
        deliver(
            Intent(ExternalAction.ACTION_RECORD_TRANSFER).putExtra(ExternalAction.EXTRA_OCCURRED_AT, occurredAt),
        )
        idleUntil { composeRule.onAllNodes(hasContentDescription("7", substring = false)).fetchSemanticsNodes().isNotEmpty() }
        composeRule.waitForIdle()
        listOf("7", "7").forEach { key -> composeRule.onNode(hasContentDescription(key, substring = false)).performClick() }
        composeRule.onNode(hasText("餐饮")).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("完成").performClick()

        val dao = GlobalContext.get().get<TransactionDao>()
        idleUntil { runBlocking { dao.getAll().any { it.amount == 7_700L } } }
        val record = runBlocking { dao.getAll().first { it.amount == 7_700L } }
        assertEquals(yesterday, record.occurredAt.toLocalDateTime())
        val account = runBlocking { GlobalContext.get().get<AccountDao>().getById(record.accountId) }
        assertEquals(AccountType.WECHAT, account?.type)
    }

    @Test
    fun sharedScreenshotIsRecognizedIntoTheEditor() {
        seedSampleData()
        val today = LocalDate.now()
        val page = listOf(
            "账单详情", "滴滴出行", "-15.60", "当前状态 支付成功",
            "支付时间 ${today.year}年${today.monthValue}月${today.dayOfMonth}日 08:30:00", "支付方式 零钱",
        ).mapIndexed { index, text ->
            val height = if (text.startsWith("-")) 80 else 40
            TextPiece(text, 40, 200 + index * 100, 1000, 200 + index * 100 + height)
        }
        loadKoinModules(module { single<ScreenshotReader> { ScreenshotReader { page } } })

        // 模拟从截图预览分享给 Trackly
        deliver(
            Intent(Intent.ACTION_SEND)
                .setType("image/png")
                .putExtra(Intent.EXTRA_STREAM, Uri.parse("content://test/screenshot.png")),
        )
        idleUntil { composeRule.onAllNodes(hasText("滴滴出行", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        composeRule.waitForIdle()
        shot("15_editor_from_screenshot")
        composeRule.onNodeWithText("完成").performClick()

        val dao = GlobalContext.get().get<TransactionDao>()
        idleUntil { runBlocking { dao.getAll().any { it.note == "滴滴出行" } } }
        val record = runBlocking { dao.getAll().first { it.note == "滴滴出行" } }
        val categories = runBlocking { GlobalContext.get().get<CategoryDao>().getAll() }
        assertEquals(1_560L, record.amount)
        assertEquals("打车", categories.first { it.id == record.subcategoryId }.name)
        assertEquals(today.atTime(8, 30), record.occurredAt.toLocalDateTime())
    }
}
