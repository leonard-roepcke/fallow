package io.github.leonardroepcke.fallow.core

import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private const val lineWidth = 40
private const val nameWidth = 12
private const val barWidth = 12
private const val maxBlockMinutes = 24 * 60
private const val maxLimitMinutes = 24 * 60
private const val maxFocusMinutes = 12 * 60

private val durationPattern = Regex("(?:(\\d{1,4})h)?(?:(\\d{1,5})m?)?")
private val clockWithDay = DateTimeFormatter.ofPattern("d MMM HH:mm", Locale.ENGLISH)

private val helpLines = listOf(
    "usage                  today",
    "usage week             last 7 days",
    "usage <app>            one app",
    "limit                  all limits",
    "limit <app> <minutes>  daily limit",
    "limit <app> off        remove limit",
    "block <app> <1h30m>    strict block",
    "focus [name] [25m]     start focus",
    "focus stop",
    "focus status",
    "streak                 days in goal",
    "help",
)

suspend fun runCommand(hub: Hub, line: String): List<String> {
    val words = line.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    val arguments = words.drop(1)
    val output = when (words.firstOrNull()) {
        null, "help" -> helpLines
        "usage" -> usageCommand(hub, arguments)
        "limit" -> limitCommand(hub, arguments)
        "block" -> blockCommand(hub, arguments)
        "focus" -> focusCommand(hub, arguments)
        "streak" -> streakCommand(hub)
        else -> listOf("Unknown command: ${words.first()}", "Try help.")
    }
    return output.flatMap(::wrapLine).ifEmpty { listOf("Nothing to show") }
}

fun parseMinutes(text: String): Int? {
    val match = durationPattern.matchEntire(text.lowercase()) ?: return null
    val (hours, minutes) = match.destructured
    if (hours.isEmpty() && minutes.isEmpty()) return null
    return (hours.toIntOrNull() ?: 0) * 60 + (minutes.toIntOrNull() ?: 0)
}

fun commandName(label: String): String = label.trim().lowercase().replace(Regex("\\s+"), "-")

private sealed interface AppMatch {
    data class Found(val app: AppInfo) : AppMatch
    data class Failed(val lines: List<String>) : AppMatch
}

fun uniqueCommandNames(apps: List<AppInfo>): Map<String, AppInfo> {
    val ordered = apps.sortedWith(compareBy({ commandName(it.label) }, { it.packageName }))
    val named = LinkedHashMap<String, AppInfo>()
    ordered.forEach { app ->
        val base = commandName(app.label)
        val name = generateSequence(1) { it + 1 }.map { if (it == 1) base else "$base-$it" }.first { it !in named }
        named[name] = app
    }
    return named
}

private fun matchApp(words: List<String>, apps: List<AppInfo>): AppMatch {
    val query = words.joinToString("-")
    val named = uniqueCommandNames(apps)
    named[query]?.let { return AppMatch.Found(it) }
    val matches = named.filterKeys { it.startsWith(query) }
    return when (matches.size) {
        0 -> AppMatch.Failed(listOf("No app called $query"))
        1 -> AppMatch.Found(matches.values.single())
        else -> AppMatch.Failed(ambiguous(query, matches.keys.sorted()))
    }
}

private fun ambiguous(query: String, names: List<String>): List<String> =
    listOf("$query matches ${names.size} apps:") + names.take(5).map { "  $it" }

private suspend fun usageCommand(hub: Hub, arguments: List<String>): List<String> = when {
    arguments.isEmpty() -> usageToday(hub)
    arguments == listOf("week") -> usageWeek(hub)
    else -> withApp(arguments, hub) { usageOf(hub, it) }
}

private suspend fun withApp(
    words: List<String>,
    hub: Hub,
    action: suspend (AppInfo) -> List<String>,
): List<String> = when (val match = matchApp(words, hub.apps.value)) {
    is AppMatch.Failed -> match.lines
    is AppMatch.Found -> action(match.app)
}

private fun usageToday(hub: Hub): List<String> {
    val today = hub.today.value
    val total = formatDuration(totalMillis(today))
    val goal = hub.config.value.goals.dailyScreenMinutes?.let { " of ${formatDuration(it * MINUTE_MILLIS)}" }.orEmpty()
    val top = today.apps.values.filter { it.millis > 0 }.sortedByDescending { it.millis }.take(8)
    val longest = top.maxOfOrNull { it.millis } ?: 0L
    val names = uniqueCommandNames(hub.apps.value).entries.associate { (name, app) -> app.packageName to name }
    val rows = top.map { barRow(names[it.packageName] ?: it.packageName, it.millis, longest) }
    return listOf("Today $total$goal") + rows.ifEmpty { listOf("No app use yet") }
}

private suspend fun usageWeek(hub: Hub): List<String> {
    val days = hub.history(7).sortedBy { it.day }.takeLast(7)
    if (days.isEmpty()) return listOf("No history yet")
    val longest = days.maxOf(::totalMillis)
    val rows = days.map { usage ->
        val weekday = weekdayOf(usage.day).name.lowercase().take(3)
        barRow("$weekday ${usage.day.takeLast(5)}", totalMillis(usage), longest)
    }
    return rows + "Average ${formatDuration(days.sumOf(::totalMillis) / days.size)} a day"
}

private suspend fun usageOf(hub: Hub, app: AppInfo): List<String> {
    val usage = hub.today.value.apps[app.packageName] ?: AppUsage(app.packageName)
    val days = hub.history(7)
    val average = if (days.isEmpty()) 0L else days.sumOf { it.apps[app.packageName]?.millis ?: 0L } / days.size
    val limit = quickLimit(hub.config.value, app.packageName)
    return listOfNotNull(
        app.label,
        "Today          ${formatDuration(usage.millis)}",
        "Opens          ${usage.opens}",
        "Notifications  ${usage.notifications}",
        "Longest        ${formatDuration(usage.longestSessionMillis)}",
        "7 day average  ${formatDuration(average)}".takeIf { days.isNotEmpty() },
        limit?.let { "Daily limit    ${formatDuration(it * MINUTE_MILLIS)}" },
    )
}

private fun quickLimit(config: Config, packageName: String): Int? {
    val rule = config.rules.firstOrNull { it.id == quickId(packageName) && it.enabled }
    return (rule?.condition as? Condition.DailyLimit)?.minutes
}

private fun quickId(packageName: String): String = "quick-$packageName"

private suspend fun limitCommand(hub: Hub, arguments: List<String>): List<String> {
    if (arguments.isEmpty()) return limitList(hub)
    val usage = listOf("Use: limit <app> <minutes|off>")
    if (arguments.size < 2) return usage
    val value = arguments.last()
    val minutes = parseMinutes(value)
    if (value != "off" && minutes == null) return usage
    return withApp(arguments.dropLast(1), hub) { app ->
        when {
            app.isLauncher -> listOf("The launcher can't be limited.")
            app.isEssential -> listOf("${app.label} can't be limited.")
            minutes == null -> removeLimit(hub, app)
            minutes !in 1..maxLimitMinutes -> listOf("Choose 1 to $maxLimitMinutes minutes.")
            else -> setLimit(hub, app, minutes)
        }
    }
}

private fun limitList(hub: Hub): List<String> {
    val config = hub.config.value
    val now = hub.now()
    val rows = config.rules.filter { it.enabled && isLimit(it.condition) }.map { rule ->
        val progress = ruleProgress(rule, config, hub.runtime.value, hub.today.value, now)
        val limit = progress.limit ?: 0L
        val fraction = if (limit > 0) progress.used.toFloat() / limit else 1f
        val name = commandName(rule.name).take(nameWidth).padEnd(nameWidth)
        "$name ${bar(fraction)} ${limitAmount(rule.condition, progress.used, limit)}"
    }
    return rows.ifEmpty { listOf("No limits", "Add one: limit <app> <minutes>") }
}

private fun isLimit(condition: Condition): Boolean =
    condition is Condition.DailyLimit || condition is Condition.HourlyLimit || condition is Condition.OpenLimit

private fun limitAmount(condition: Condition, used: Long, limit: Long): String = when (condition) {
    is Condition.OpenLimit -> "$used/$limit opens"
    is Condition.HourlyLimit -> "${used / MINUTE_MILLIS}/${limit / MINUTE_MILLIS}m/h"
    else -> "${used / MINUTE_MILLIS}/${limit / MINUTE_MILLIS}m"
}

private fun setLimit(hub: Hub, app: AppInfo, minutes: Int): List<String> {
    val id = quickId(app.packageName)
    val fresh = Rule(id, app.label, listOf(Target.App(app.packageName)), Condition.DailyLimit(minutes))
    val result = hub.change { config ->
        val changed = config.rules.firstOrNull { it.id == id }
            ?.copy(condition = fresh.condition, enabled = true)
            ?: fresh
        config.copy(rules = withRule(config.rules, changed))
    }
    return report(result, "${app.label}: ${formatDuration(minutes * MINUTE_MILLIS)} a day", hub.now())
}

private fun removeLimit(hub: Hub, app: AppInfo): List<String> {
    val id = quickId(app.packageName)
    if (hub.config.value.rules.none { it.id == id }) return listOf("No quick limit for ${app.label}.")
    val result = hub.change { config -> config.copy(rules = config.rules.filter { it.id != id }) }
    return report(result, "Limit removed for ${app.label}.", hub.now())
}

private fun withRule(rules: List<Rule>, changed: Rule): List<Rule> =
    if (rules.any { it.id == changed.id }) rules.map { if (it.id == changed.id) changed else it } else rules + changed

private fun report(result: ChangeResult, success: String, now: Moment): List<String> = when (result) {
    ChangeResult.Applied -> listOf(success)
    is ChangeResult.Delayed -> listOf("Not yet: strict mode delays this.", "Applies ${clock(result.appliesAt, now)}.")
    is ChangeResult.Refused -> listOf("Refused: ${result.reason}")
}

private suspend fun blockCommand(hub: Hub, arguments: List<String>): List<String> {
    val minutes = arguments.lastOrNull()?.let(::parseMinutes)
    if (arguments.size < 2 || minutes == null) return listOf("Use: block <app> <duration>", "Like: block youtube 1h30m")
    if (minutes !in 1..maxBlockMinutes) return listOf("Choose 1 minute to 24 hours.")
    return withApp(arguments.dropLast(1), hub) { app ->
        when {
            app.isLauncher -> listOf("The launcher can't be blocked.")
            app.isEssential -> listOf("${app.label} can't be blocked.")
            else -> block(hub, app, minutes)
        }
    }
}

private fun block(hub: Hub, app: AppInfo, minutes: Int): List<String> {
    val now = hub.now()
    val until = now.epochMillis + minutes * MINUTE_MILLIS
    val id = "block-${app.packageName}"
    val running = hub.config.value.rules.firstOrNull { it.id == id && it.enabled }?.expiresAt
    if (running != null && running >= until) return listOf("${app.label} is blocked until ${clock(running, now)}.")
    val rule = Rule(
        id = id,
        name = app.label,
        targets = listOf(Target.App(app.packageName)),
        condition = Condition.Always,
        strictness = Strictness.STRICT,
        expiresAt = until,
    )
    val result = hub.change { config -> config.copy(rules = withRule(config.rules, rule)) }
    return report(result, "${app.label} is blocked until ${clock(until, now)}.", now)
}

private fun clock(at: Long, now: Moment): String {
    val then = localTime(Moment(at, now.zone))
    val isToday = then.toLocalDate() == localTime(now).toLocalDate()
    return if (isToday) formatClock(then.hour * 60 + then.minute) else then.format(clockWithDay)
}

private fun focusCommand(hub: Hub, arguments: List<String>): List<String> = when (arguments) {
    listOf("stop") -> stopFocus(hub)
    listOf("status") -> focusStatus(hub)
    else -> startFocus(hub, arguments)
}

private fun runningFocus(hub: Hub): Pair<ActiveFocus, FocusProgress>? {
    val focus = hub.runtime.value.focus ?: return null
    val progress = focusProgress(focus, hub.now())
    return if (progress.phase == FocusPhase.DONE) null else focus to progress
}

private fun stopFocus(hub: Hub): List<String> {
    val (focus, _) = runningFocus(hub) ?: return listOf("No focus session is running.")
    quickStopRefusal(focus)?.let { return listOf("$it.") }
    return report(hub.stopFocus(), "Focus stopped.", hub.now())
}

private fun focusStatus(hub: Hub): List<String> {
    val (focus, progress) = runningFocus(hub) ?: return listOf("No focus session is running.")
    val now = hub.now()
    val phase = if (progress.phase == FocusPhase.BREAK) "Break" else "Focus"
    val rounds = if (focus.profile.rounds > 1) ", round ${progress.round} of ${focus.profile.rounds}" else ""
    return listOf(
        "${focus.profile.name}$rounds",
        "$phase until ${clock(progress.phaseEndsAt, now)}, ${timeLeft(progress.phaseEndsAt - now.epochMillis)} left",
        "Focused ${formatDuration(progress.focusedMillis)}",
    )
}

private fun timeLeft(millis: Long): String =
    formatDuration((millis + MINUTE_MILLIS - 1) / MINUTE_MILLIS * MINUTE_MILLIS)

private fun startFocus(hub: Hub, arguments: List<String>): List<String> {
    val profiles = hub.config.value.focusProfiles
    if (profiles.isEmpty()) return listOf("No focus profile yet.")
    val query = arguments.joinToString("-")
    val minutes = arguments.lastOrNull()?.let(::parseMinutes)
    val named = if (query.isEmpty()) profiles.first() else matchProfile(query, profiles)
    val profile = named ?: matchProfile(arguments.dropLast(1).joinToString("-"), profiles).takeIf { minutes != null }
    if (profile == null) {
        return listOf("No focus profile called $query", "Profiles:") + profiles.map {
            "  ${commandName(it.name)}"
        }
    }
    if (named == null && minutes !in 1..maxFocusMinutes) return listOf("Choose 1 minute to 12 hours.")
    if (runningFocus(hub) != null) return listOf("A focus session is already running.")
    val chosen = if (named != null || minutes == null) profile else profile.copy(focusMinutes = minutes, rounds = 1)
    val rounds = if (chosen.rounds > 1) "${chosen.rounds} x " else ""
    val length = formatDuration(chosen.focusMinutes * MINUTE_MILLIS)
    return report(hub.startFocus(chosen), "${chosen.name} started: $rounds$length", hub.now())
}

private fun matchProfile(query: String, profiles: List<FocusProfile>): FocusProfile? {
    if (query.isEmpty()) return profiles.first()
    return profiles.firstOrNull { commandName(it.name) == query }
        ?: profiles.firstOrNull { commandName(it.name).startsWith(query) }
}

private suspend fun streakCommand(hub: Hub): List<String> {
    val goals = hub.config.value.goals
    if (goals.dailyScreenMinutes == null && goals.dailyUnlocks == null) return listOf("No daily goal set.")
    val history = hub.history(365)
    val today = logicalDay(hub.now(), hub.config.value.preferences.dayStartHour)
    val current = goalStreak(history, goals, today)
    return listOf(
        "Current  ${dayCount(current)}",
        "Best     ${dayCount(bestStreak(history.filter { it.day < today }, goals))}"
    )
}

private fun dayCount(days: Int): String = if (days == 1) "1 day" else "$days days"

private fun barRow(name: String, value: Long, largest: Long): String {
    val fraction = if (largest > 0) value.toFloat() / largest else 0f
    return "${name.take(nameWidth).padEnd(nameWidth)} ${bar(fraction)} ${formatDuration(value)}"
}

private fun bar(fraction: Float): String {
    val filled = (fraction.coerceIn(0f, 1f) * barWidth).roundToInt()
    val visible = if (fraction > 0f) maxOf(filled, 1) else 0
    return "█".repeat(visible) + "░".repeat(barWidth - visible)
}

private fun wrapLine(line: String): List<String> {
    if (line.length <= lineWidth) return listOf(line)
    return line.split(" ").fold(emptyList()) { lines, word ->
        val last = lines.lastOrNull()
        val startsLine = last == null || last.length + 1 + word.length > lineWidth
        if (startsLine) lines + word else lines.dropLast(1) + "$last $word"
    }
}
