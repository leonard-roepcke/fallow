package io.github.leonardroepcke.fallow.core

import org.junit.Assert.assertEquals
import org.junit.Test

class ModelTest {
    @Test
    fun everyDayHoldsSevenDays() = assertEquals(7, everyDay.size)
}
