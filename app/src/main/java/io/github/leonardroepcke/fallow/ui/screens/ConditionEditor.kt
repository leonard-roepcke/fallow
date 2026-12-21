package io.github.leonardroepcke.fallow.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import io.github.leonardroepcke.fallow.core.ConditionKind
import io.github.leonardroepcke.fallow.core.RuleDraft
import io.github.leonardroepcke.fallow.core.TimeWindow
import io.github.leonardroepcke.fallow.core.Weekday
import io.github.leonardroepcke.fallow.core.dayName
import io.github.leonardroepcke.fallow.core.describeWindow
import io.github.leonardroepcke.fallow.core.minutesText
import io.github.leonardroepcke.fallow.core.needsAccessibility
import io.github.leonardroepcke.fallow.core.timesText
import io.github.leonardroepcke.fallow.ui.kit.Button
import io.github.leonardroepcke.fallow.ui.kit.ButtonKind
import io.github.leonardroepcke.fallow.ui.kit.Card
import io.github.leonardroepcke.fallow.ui.kit.ClockField
import io.github.leonardroepcke.fallow.ui.kit.Divider
import io.github.leonardroepcke.fallow.ui.kit.Glyph
import io.github.leonardroepcke.fallow.ui.kit.IconButton
import io.github.leonardroepcke.fallow.ui.kit.Notice
import io.github.leonardroepcke.fallow.ui.kit.NoticeTone
import io.github.leonardroepcke.fallow.ui.kit.SectionHeading
import io.github.leonardroepcke.fallow.ui.kit.Space
import io.github.leonardroepcke.fallow.ui.kit.Text
import io.github.leonardroepcke.fallow.ui.kit.Type
import io.github.leonardroepcke.fallow.ui.kit.WeekdayPicker
import io.github.leonardroepcke.fallow.ui.kit.palette

private val appOnlyKinds = setOf(ConditionKind.OPEN_LIMIT, ConditionKind.HOURLY_LIMIT)

private fun conditionText(kind: ConditionKind): Pair<String, String> = when (kind) {
    ConditionKind.DAILY_LIMIT -> "Time per day" to "Blocks once the time for the day is used up."
    ConditionKind.HOURLY_LIMIT -> "Time per hour" to "Gives a few minutes that renew at every full hour."
    ConditionKind.OPEN_LIMIT -> "Opens per day" to "Blocks after you opened it a set number of times."
    ConditionKind.SESSION_LIMIT -> "Time per session" to "Stops one long session and makes you take a break."
    ConditionKind.SCHEDULE -> "Fixed hours" to "Blocks during time windows, such as 9:00 to 17:00."
    ConditionKind.OPEN_DELAY -> "Pause before opening" to "Shows a countdown at every opening, then lets you in."
    ConditionKind.ALWAYS -> "Always" to "Blocks all day on the days you choose."
}

@Composable
fun ConditionSection(draft: RuleDraft, onChange: (RuleDraft) -> Unit) {
    Stacked {
        SectionHeading("When")
        Card {
            ConditionKind.entries.forEachIndexed { i, kind ->
                val (title, text) = conditionText(kind)
                val chosen = kind == draft.kind
                if (i > 0) Divider()
                OptionRow(title, text, chosen) { onChange(draft.copy(kind = kind)) }
                if (chosen) ConditionSettings(draft, onChange)
            }
        }
        if (draft.kind in appOnlyKinds && !draft.coversEverything && needsAccessibility(draft.targets)) {
            Notice("This kind of rule only counts apps, not websites and in-app sections.", NoticeTone.INFO)
        }
    }
}

@Composable
private fun ConditionSettings(draft: RuleDraft, onChange: (RuleDraft) -> Unit) {
    when (draft.kind) {
        ConditionKind.DAILY_LIMIT -> DailySettings(draft, onChange)
        ConditionKind.HOURLY_LIMIT -> StepperRow("Minutes per hour", draft.hourlyMinutes, 1..55, 5) {
            onChange(draft.copy(hourlyMinutes = it))
        }
        ConditionKind.OPEN_LIMIT -> StepperRow("Opens", draft.opens, 1..200, 1, format = ::timesText) {
            onChange(draft.copy(opens = it))
        }
        ConditionKind.SESSION_LIMIT -> {
            StepperRow("Session", draft.sessionMinutes, 1..240, 5) { onChange(draft.copy(sessionMinutes = it)) }
            StepperRow("Break", draft.breakMinutes, 1..480, 5) { onChange(draft.copy(breakMinutes = it)) }
        }
        ConditionKind.OPEN_DELAY -> StepperRow("Pause", draft.delaySeconds, 3..120, 1, format = { "$it s" }) {
            onChange(draft.copy(delaySeconds = it))
        }
        ConditionKind.SCHEDULE, ConditionKind.ALWAYS -> Unit
    }
}

private fun limitText(minutes: Int): String = if (minutes == 0) "Blocked" else minutesText(minutes)

@Composable
private fun DailySettings(draft: RuleDraft, onChange: (RuleDraft) -> Unit) {
    val varies = draft.minutesByDay.isNotEmpty()
    if (!varies) {
        StepperRow("Time per day", draft.dailyMinutes, 1..720, 5) { onChange(draft.copy(dailyMinutes = it)) }
    }
    SwitchRow("Different time per weekday", null, varies) { chosen ->
        val byDay = if (chosen) Weekday.entries.associateWith { draft.dailyMinutes } else emptyMap()
        onChange(draft.copy(minutesByDay = byDay))
    }
    if (!varies) return
    Weekday.entries.filter { it in draft.days }.forEach { day ->
        StepperRow(dayName(day), draft.minutesByDay[day] ?: draft.dailyMinutes, 0..720, 5, format = ::limitText) {
            onChange(draft.copy(minutesByDay = draft.minutesByDay + (day to it)))
        }
    }
}

@Composable
fun WindowsSection(windows: List<TimeWindow>, error: String?, onChange: (List<TimeWindow>) -> Unit) {
    Stacked {
        SectionHeading("Time windows")
        windows.forEachIndexed { i, window ->
            WindowCard(
                window = window,
                onChange = { next -> onChange(windows.mapIndexed { index, old -> if (index == i) next else old }) },
                onRemove = { onChange(windows.filterIndexed { index, _ -> index != i }) },
            )
        }
        FieldError(error)
        Button(
            text = "Add time window",
            onClick = { onChange(windows + TimeWindow(startMinute = 20 * 60, endMinute = 22 * 60)) },
            modifier = Modifier.fillMaxWidth(),
            kind = ButtonKind.SECONDARY,
        )
    }
}

@Composable
private fun WindowCard(window: TimeWindow, onChange: (TimeWindow) -> Unit, onRemove: () -> Unit) {
    Card {
        Stacked {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val text = "Blocks ${describeWindow(window)}"
                Text(text, Modifier.weight(1f), Type.sm, palette.muted)
                IconButton(Glyph.TRASH, "Remove time window", onRemove)
            }
            WindowFields(window, onChange)
        }
    }
}

@Composable
fun WindowFields(window: TimeWindow, onChange: (TimeWindow) -> Unit) {
    Stacked {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s3)) {
            ClockField(window.startMinute, { onChange(window.copy(startMinute = it)) }, "Start", Modifier.weight(1f))
            ClockField(window.endMinute, { onChange(window.copy(endMinute = it)) }, "End", Modifier.weight(1f))
        }
        WeekdayPicker(window.days, { onChange(window.copy(days = it)) })
        if (window.startMinute > window.endMinute) {
            Text("Ends on the next day. The days name when it starts.", style = Type.sm, color = palette.muted)
        }
    }
}
