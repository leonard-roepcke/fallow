package io.github.leonardroepcke.fallow.ui.kit

private const val MINUTE = 60_000L
private const val HOUR = 60 * MINUTE

private val durationSteps = listOf(1, 5, 10, 15, 30, 60, 120, 180, 240, 360, 480, 720, 1440).map { it * MINUTE }

data class ChartAxis(val ticks: List<Long>, val format: (Long) -> String)

private fun ticksFor(highest: Long, steps: Sequence<Long>): List<Long> {
    if (highest <= 0) return emptyList()
    val step = steps.first { it * 3 > highest }
    return (1..3).map { it * step }.filter { it <= highest }.ifEmpty { listOf(step) }
}

fun durationTicks(highest: Long): List<Long> =
    ticksFor(highest, durationSteps.asSequence() + generateSequence(48 * HOUR) { it * 2 })

fun countTicks(highest: Long): List<Long> =
    ticksFor(highest, generateSequence(1L) { it * 10 }.flatMap { sequenceOf(it, it * 2, it * 5) })

fun labelStep(count: Int, slotWidth: Float, labelWidth: Float): Int {
    val fitting = listOf(1, 2, 3, 4, 6, 7, 12, 14).firstOrNull { it * slotWidth >= labelWidth }
    return fitting ?: maxOf(count, 1)
}
