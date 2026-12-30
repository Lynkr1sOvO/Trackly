package com.trackly.app.feature

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.trackly.app.TracklyApp
import com.trackly.app.feature.home.HomeViewModel
import com.trackly.app.feature.stats.StatsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.koin.core.context.stopKoin
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth

/** 应用一直留在后台、隔月再打开：明细和统计翻到新的月份。 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(application = TracklyApp::class)
class FollowTodayTest {
    private val today = LocalDate.now()
    private val month = YearMonth.from(today)
    private val nextMonth = today.plusMonths(1)

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        stopKoin()
    }

    private fun <T> Flow<T>.awaitUntil(condition: (T) -> Boolean) = runBlocking { withTimeout(5_000) { first(condition) } }

    @Test
    fun recordsMoveOnToTheNewMonth() {
        val viewModel = GlobalContext.get().run { HomeViewModel(get(), get(), get()) }
        fun assertShows(expected: YearMonth) = viewModel.uiState.awaitUntil { !it.loading && it.month == expected }
        assertShows(month)
        // 同一天里反复回到前台，什么都不变
        viewModel.followToday(today)
        assertShows(month)

        viewModel.followToday(nextMonth)
        assertShows(month.plusMonths(1))

        // 特意翻到的月份留着
        viewModel.showMonth(month.minusMonths(3))
        viewModel.followToday(nextMonth.plusMonths(1))
        assertShows(month.minusMonths(3))
    }

    @Test
    fun statsMoveOnToTheNewMonth() {
        val viewModel = GlobalContext.get().run { StatsViewModel(get(), get()) }
        fun assertShows(expected: YearMonth) = viewModel.uiState.awaitUntil { !it.loading && it.query.month == expected }
        assertShows(month)

        viewModel.followToday(nextMonth)
        assertShows(month.plusMonths(1))

        viewModel.previous()
        assertShows(month)
        viewModel.followToday(nextMonth.plusMonths(1))
        assertShows(month)
    }
}
