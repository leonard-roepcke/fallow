package io.github.leonardroepcke.fallow.core

import org.junit.Assert.assertEquals
import org.junit.Test

class PeriodsTest {
    private val today = "2026-12-21"

    @Test
    fun weekStartsOnMonday() {
        assertEquals(Period(Span.WEEK, "2026-12-21", "2026-12-27"), periodOf(Span.WEEK, today, 0))
        assertEquals("2026-12-14", periodOf(Span.WEEK, "2026-12-20", 0).first)
    }

    @Test
    fun monthsHaveTheirRealLength() {
        assertEquals(30, periodOf(Span.MONTH, today, 1).days.size)
        assertEquals("2026-02-28", periodOf(Span.MONTH, today, 10).last)
    }

    @Test
    fun titlesNameThePeriod() {
        assertEquals("Today", periodTitle(periodOf(Span.DAY, today, 0), today))
        assertEquals("Yesterday", periodTitle(periodOf(Span.DAY, today, 1), today))
        assertEquals("Fri 18 Dec", periodTitle(periodOf(Span.DAY, today, 3), today))
        assertEquals("14 Dec to 20 Dec", periodTitle(periodOf(Span.WEEK, today, 1), today))
        assertEquals("December 2026", periodTitle(periodOf(Span.MONTH, today, 0), today))
    }

    @Test
    fun todayReplacesItsStoredCopy() {
        val stored = listOf(DayUsage("2026-12-21", unlocks = 1), DayUsage("2026-12-20"))
        val merged = withToday(stored, DayUsage(today, unlocks = 5))
        assertEquals(listOf("2026-12-20", today), merged.map { it.day })
        assertEquals(5, merged.last().unlocks)
    }

    @Test
    fun groupAndEveryAppRulesApplyUnlessExcluded() {
        val rules = listOf(
            Rule("one", "Group", listOf(Target.Group("social")), Condition.Always),
            Rule("two", "All", listOf(Target.EveryApp), Condition.Always, excludedPackages = setOf("app.a")),
            Rule("three", "Site", listOf(Target.Site("a.com")), Condition.Always),
        )
        val config = Config(groups = listOf(AppGroup("social", "Social", setOf("app.a"))), rules = rules)
        assertEquals(listOf("one"), rulesForPackage("app.a", config).map { it.id })
        assertEquals(listOf("two"), rulesForPackage("app.b", config).map { it.id })
    }
}
