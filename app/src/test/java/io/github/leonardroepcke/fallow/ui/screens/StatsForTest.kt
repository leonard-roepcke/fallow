package io.github.leonardroepcke.fallow.ui.screens

import io.github.leonardroepcke.fallow.core.Config
import io.github.leonardroepcke.fallow.core.DayUsage
import io.github.leonardroepcke.fallow.core.Span
import io.github.leonardroepcke.fallow.core.weeklyReport
import org.junit.Assert.assertEquals
import org.junit.Test

class StatsForTest {
    @Test
    fun firstDayWithoutUsageGivesEmptyStats() {
        val history = listOf(DayUsage("2026-12-21"))
        val stats = statsFor(history, Span.WEEK, 0, Config(), emptyList(), emptyList())
        assertEquals(0L, stats.total)
        assertEquals(0, weeklyReport(history, emptyList(), Config().goals, "2026-12-21").daysCounted)
    }
}
