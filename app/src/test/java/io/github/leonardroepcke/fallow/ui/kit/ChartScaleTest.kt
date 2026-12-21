package io.github.leonardroepcke.fallow.ui.kit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val MINUTE = 60_000L

class ChartScaleTest {
    @Test
    fun durationTicksAreRoundAndFew() {
        assertEquals(listOf(60 * MINUTE, 120 * MINUTE), durationTicks(170 * MINUTE))
        assertEquals(listOf(15 * MINUTE, 30 * MINUTE), durationTicks(40 * MINUTE))
        assertEquals(emptyList<Long>(), durationTicks(0))
        assertTrue(durationTicks(500 * 60 * MINUTE).size in 1..3)
    }

    @Test
    fun countTicksCoverSmallAndLargeCounts() {
        assertEquals(listOf(1L, 2L), countTicks(2))
        assertEquals(listOf(50L, 100L), countTicks(120))
    }

    @Test
    fun labelsNeverOverlap() {
        assertEquals(1, labelStep(7, 40f, 30f))
        assertEquals(3, labelStep(24, 12f, 34f))
        assertEquals(7, labelStep(30, 5f, 33f))
        assertEquals(30, labelStep(30, 1f, 33f))
    }

    @Test
    fun stepperSnapsToMultiplesAndStaysInRange() {
        assertEquals(25, steppedValue(22, 1, 5, 5..60))
        assertEquals(20, steppedValue(22, -1, 5, 5..60))
        assertEquals(15, steppedValue(20, -1, 5, 5..60))
        assertEquals(5, steppedValue(5, -1, 5, 5..60))
        assertEquals(60, steppedValue(60, 1, 5, 5..60))
    }
}
