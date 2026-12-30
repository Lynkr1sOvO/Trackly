package com.trackly.app.feature.calendar

import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.trackly.app.TracklyApp
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.koin.core.context.stopKoin
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth

@RunWith(AndroidJUnit4::class)
@Config(application = TracklyApp::class)
class CalendarViewModelTest {
    private val today = LocalDate.now()

    @After
    fun tearDown() = stopKoin()

    private fun viewModel(state: SavedStateHandle = SavedStateHandle()) =
        GlobalContext.get().run { CalendarViewModel(state, get(), get()) }

    @Test
    fun todayMovesOnWithTheDate() {
        val viewModel = viewModel()
        assertFalse(viewModel.followToday(today))
        assertEquals(today, viewModel.selected.value)

        // 隔天再打开：原来停在“今天”的，跟到新的今天
        val tomorrow = today.plusDays(1)
        assertTrue(viewModel.followToday(tomorrow))
        assertEquals(tomorrow, viewModel.selected.value)
        // 同一天里反复回到前台，什么都不变
        assertFalse(viewModel.followToday(tomorrow))
    }

    @Test
    fun aChosenDayStaysPut() {
        val viewModel = viewModel()
        viewModel.followToday(today)
        val chosen = today.minusDays(40)
        viewModel.select(chosen)

        assertFalse(viewModel.followToday(today.plusDays(1)))
        assertEquals(chosen, viewModel.selected.value)
    }

    @Test
    fun remembersAcrossProcessDeath() {
        val state = SavedStateHandle()
        viewModel(state).followToday(today)

        val restored = viewModel(state)
        val later = today.plusDays(45)
        assertTrue(restored.followToday(later))
        assertEquals(later, restored.selected.value)
        assertEquals(YearMonth.from(later), viewModel(state).initialMonth)
    }

    @Test
    fun changingMonthPicksADayInThatMonth() {
        val viewModel = viewModel()
        val other = YearMonth.from(today).minusMonths(3)
        viewModel.settleOn(other)
        assertEquals(other.atDay(1), viewModel.selected.value)
        viewModel.select(other.atDay(9))
        viewModel.settleOn(other)
        assertEquals(other.atDay(9), viewModel.selected.value)
        viewModel.settleOn(YearMonth.from(today))
        assertEquals(today, viewModel.selected.value)
    }
}
