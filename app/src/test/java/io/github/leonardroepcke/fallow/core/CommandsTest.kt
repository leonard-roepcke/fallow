package io.github.leonardroepcke.fallow.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

private const val minute = 60_000L
private const val today = "2026-12-21"
private val zone = ZoneId.of("Europe/Berlin")
private val start = LocalDateTime.parse("2026-12-21T14:00:00").atZone(zone).toInstant().toEpochMilli()

private fun info(packageName: String, label: String, isLauncher: Boolean = false, isEssential: Boolean = isLauncher) =
    AppInfo(packageName, label, AppCategory.OTHER, isLauncher, isEssential)

private class FakeHub(
    initial: Config = Config(),
    private val result: ChangeResult = ChangeResult.Applied,
    private val days: List<DayUsage> = emptyList(),
) : Hub {
    override val config = MutableStateFlow(initial)
    override val runtime = MutableStateFlow(RuntimeState())
    override val today = MutableStateFlow(
        DayUsage(
            "2026-12-21",
            listOf(
                AppUsage("yt", 62 * minute, opens = 9, notifications = 3, longestSessionMillis = 30 * minute),
                AppUsage("chat", 15 * minute, opens = 4),
            ).associateBy { it.packageName },
        ),
    )
    override val apps = MutableStateFlow(
        listOf(
            info("yt", "YouTube"),
            info("ytm", "YouTube Music"),
            info("chat", "Signal"),
            info("clock", "A Very Long Application Label"),
            info("term", "Term", isLauncher = true),
            info("dial", "Phone", isEssential = true),
        ),
    )
    override val permissions = MutableStateFlow(emptySet<Permission>())
    var started: FocusProfile? = null

    override fun now() = Moment(start, zone)
    override suspend fun history(days: Int) = this.days.takeLast(days)
    override fun change(transform: (Config) -> Config): ChangeResult {
        if (result == ChangeResult.Applied) config.value = transform(config.value)
        return result
    }

    override fun cancelPending() = Unit
    override fun startFocus(profile: FocusProfile): ChangeResult {
        if (result == ChangeResult.Applied) {
            started = profile
            runtime.value = RuntimeState(focus = ActiveFocus(profile, start))
        }
        return result
    }

    override fun stopFocus(): ChangeResult {
        if (result == ChangeResult.Applied) runtime.value = RuntimeState()
        return result
    }

    override fun grant(block: Decision.Block, packageName: String, minutes: Int, useEarnedTime: Boolean) = result
    override fun walkAway(packageName: String) = Unit
    override fun pauseRules(minutes: Int) = result
    override fun resumeRules() = Unit
    override fun checkPin(pin: String) = true
    override fun refresh() = Unit
    override fun request(permission: Permission) = Unit
    override suspend fun exportBackup() = ""
    override suspend fun importBackup(text: String) = result
    override suspend fun exportCsv() = ""
}

private fun run(hub: Hub, line: String): List<String> = runBlocking { runCommand(hub, line) }

private fun past(count: Int, minutes: Long) = (0 until count).map { back ->
    DayUsage(daysBefore(today, back), mapOf("yt" to AppUsage("yt", minutes * minute)))
}.reversed()

class CommandsTest {
    @Test
    fun durationsAreParsed() {
        val cases = mapOf("25m" to 25, "1h" to 60, "1h30m" to 90, "1h30" to 90, "45" to 45, "0m" to 0)
        cases.forEach { (text, minutes) -> assertEquals(text, minutes, parseMinutes(text)) }
        listOf("", "h", "m", "5x", "-5", "99999999999").forEach { assertNull(it, parseMinutes(it)) }
    }

    @Test
    fun usageShowsTotalGoalAndBars() {
        val lines = run(FakeHub(), "usage")
        assertEquals("Today ${formatDuration(77 * minute)} of ${formatDuration(180 * minute)}", lines[0])
        assertEquals("youtube      ████████████ ${formatDuration(62 * minute)}", lines[1])
        assertEquals("signal       ███░░░░░░░░░ ${formatDuration(15 * minute)}", lines[2])
        assertEquals(3, lines.size)
    }

    @Test
    fun emptyDayIsSaid() {
        val hub = FakeHub().apply { today.value = DayUsage("2026-12-21") }
        assertEquals("No app use yet", run(hub, "usage").last())
    }

    @Test
    fun exactNameBeatsLongerNames() {
        assertEquals("YouTube", run(FakeHub(), "usage youtube").first())
        assertEquals("YouTube Music", run(FakeHub(), "usage youtube-m").first())
        assertEquals("YouTube Music", run(FakeHub(), "usage YouTube Music").first())
        assertEquals("Signal", run(FakeHub(), "usage sig").first())
    }

    @Test
    fun unclearNamesAreNotGuessed() {
        val hub = FakeHub()
        assertEquals(listOf("you matches 2 apps:", "  youtube", "  youtube-music"), run(hub, "block you 1h"))
        assertEquals(listOf("No app called nope"), run(hub, "usage nope"))
        assertEquals(emptyList<Rule>(), hub.config.value.rules)
    }

    @Test
    fun duplicateNamesAreNumbered() {
        val hub = FakeHub().apply {
            apps.value = listOf(info("b.clock", "Clock"), info("a.clock", "Clock"), info("c.clock", "Clock Pro"))
        }
        run(hub, "limit clock 5")
        run(hub, "limit clock-2 5")
        assertEquals(listOf("quick-a.clock", "quick-b.clock"), hub.config.value.rules.map { it.id })
        assertEquals("Clock Pro", run(hub, "usage clock-p").first())
    }

    @Test
    fun weekShowsEachDay() {
        val lines = run(FakeHub(days = past(7, 30)), "usage week")
        assertEquals(8, lines.size)
        assertTrue(lines[6], lines[6].startsWith("mon 12-21 "))
        assertEquals("Average ${formatDuration(30 * minute)} a day", lines.last())
        assertEquals(listOf("No history yet"), run(FakeHub(), "usage week"))
    }

    @Test
    fun limitIsCreatedChangedAndRemoved() {
        val hub = FakeHub()
        assertEquals(listOf("YouTube: ${formatDuration(30 * minute)} a day"), run(hub, "limit youtube 30"))
        val rule = hub.config.value.rules.single()
        val expected = Rule("quick-yt", "YouTube", listOf(Target.App("yt")), Condition.DailyLimit(30))
        assertEquals(expected, rule)
        run(hub, "limit youtube 1h")
        assertEquals(Condition.DailyLimit(60), hub.config.value.rules.single().condition)
        assertEquals(listOf("Limit removed for YouTube."), run(hub, "limit youtube off"))
        assertEquals(emptyList<Rule>(), hub.config.value.rules)
        assertEquals(listOf("No quick limit for YouTube."), run(hub, "limit youtube off"))
    }

    @Test
    fun changingALimitKeepsItsOtherSettings() {
        val firm =
            Rule("quick-yt", "Mine", listOf(Target.App("yt")), Condition.DailyLimit(9), strictness = Strictness.FIRM)
        val hub = FakeHub(Config(rules = listOf(firm)))
        run(hub, "limit youtube 20")
        assertEquals(firm.copy(condition = Condition.DailyLimit(20)), hub.config.value.rules.single())
    }

    @Test
    fun wrongLimitsAreExplained() {
        val hub = FakeHub()
        val usage = listOf("Use: limit <app> <minutes|off>")
        assertEquals(usage, run(hub, "limit youtube"))
        assertEquals(usage, run(hub, "limit youtube soon"))
        assertEquals(listOf("Choose 1 to 1440 minutes."), run(hub, "limit youtube 0"))
        assertEquals(listOf("The launcher can't be limited."), run(hub, "limit term 5"))
        assertEquals(listOf("Phone can't be limited."), run(hub, "limit phone 5"))
        assertEquals(listOf("Phone can't be blocked."), run(hub, "block phone 1h"))
        assertEquals(emptyList<Rule>(), hub.config.value.rules)
    }

    @Test
    fun limitListShowsProgress() {
        val hub = FakeHub()
        assertEquals("No limits", run(hub, "limit").first())
        run(hub, "limit youtube 124")
        assertEquals(listOf("youtube      ██████░░░░░░ 62/124m"), run(hub, "limit"))
    }

    @Test
    fun delayedAndRefusedChangesAreHonest() {
        val quick = Rule("quick-yt", "YouTube", listOf(Target.App("yt")), Condition.DailyLimit(9))
        val delayed = FakeHub(Config(rules = listOf(quick)), ChangeResult.Delayed(start + 24 * 60 * minute))
        assertEquals(
            listOf("Not yet: strict mode delays this.", "Applies 22 Dec 14:00."),
            run(delayed, "limit youtube off"),
        )
        val refused =
            FakeHub(Config(rules = listOf(quick)), ChangeResult.Refused("This strict rule is blocking right now."))
        val lines = run(refused, "limit youtube off")
        assertEquals("Refused: This strict rule is blocking right now.", lines.joinToString(" "))
        assertTrue(lines.all { it.length <= 40 })
    }

    @Test
    fun blockCreatesAStrictExpiringRule() {
        val hub = FakeHub()
        assertEquals(listOf("YouTube is blocked until 15:30."), run(hub, "block youtube 1h30m"))
        val rule = hub.config.value.rules.single()
        assertEquals("block-yt", rule.id)
        assertEquals(Strictness.STRICT, rule.strictness)
        assertEquals(start + 90 * minute, rule.expiresAt)
    }

    @Test
    fun blockIsNeverShortened() {
        val hub = FakeHub()
        run(hub, "block youtube 2h")
        assertEquals(listOf("YouTube is blocked until 16:00."), run(hub, "block youtube 5m"))
        assertEquals(start + 120 * minute, hub.config.value.rules.single().expiresAt)
        assertEquals(listOf("YouTube is blocked until 17:00."), run(hub, "block youtube 3h"))
        assertEquals(1, hub.config.value.rules.size)
    }

    @Test
    fun wrongBlocksAreExplained() {
        val hub = FakeHub()
        assertEquals("Use: block <app> <duration>", run(hub, "block youtube").first())
        assertEquals("Use: block <app> <duration>", run(hub, "block 1h").first())
        assertEquals(listOf("Choose 1 minute to 24 hours."), run(hub, "block youtube 25h"))
        assertEquals(listOf("The launcher can't be blocked."), run(hub, "block term 1h"))
        assertEquals(emptyList<Rule>(), hub.config.value.rules)
    }

    private val softProfile = FocusProfile("easy", "Easy", strictness = Strictness.SOFT)

    @Test
    fun focusStartsReportsAndStops() {
        val hub = FakeHub()
        assertEquals(listOf("No focus session is running."), run(hub, "focus status"))
        assertEquals(listOf("No focus session is running."), run(hub, "focus stop"))
        assertEquals(listOf("Focus started: ${formatDuration(25 * minute)}"), run(hub, "focus"))
        assertEquals(listOf("A focus session is already running."), run(hub, "focus"))
        val status = run(hub, "focus status")
        assertEquals("Focus", status.first())
        assertEquals("Focus until 14:25, ${formatDuration(25 * minute)} left", status[1])
        assertEquals(listOf("$HOLD_TO_STOP."), run(hub, "focus stop"))
        hub.runtime.value = RuntimeState(focus = ActiveFocus(softProfile, start))
        assertEquals(listOf("Focus stopped."), run(hub, "focus stop"))
    }

    @Test
    fun focusTakesNameAndDuration() {
        val profiles = listOf(FocusProfile("focus", "Focus"), FocusProfile("deep", "Deep work", rounds = 4))
        val config = Config(focusProfiles = profiles)
        assertEquals("deep", FakeHub(config).also { run(it, "focus deep") }.started?.id)
        val timed = FakeHub(config).also { run(it, "focus deep-work 1h") }.started
        assertEquals(profiles[1].copy(focusMinutes = 60, rounds = 1), timed)
        assertEquals(profiles[0].copy(focusMinutes = 50), FakeHub(config).also { run(it, "focus 50m") }.started)
        assertEquals("No focus profile called gym", run(FakeHub(config), "focus gym").first())
        assertEquals("No focus profile called gym-20m", run(FakeHub(config), "focus gym 20m").first())
        assertEquals(listOf("Choose 1 minute to 12 hours."), run(FakeHub(config), "focus 0m"))
    }

    @Test
    fun refusedFocusStopIsReported() {
        val hub = FakeHub(result = ChangeResult.Refused("Strict focus runs to the end."))
        hub.runtime.value = RuntimeState(focus = ActiveFocus(softProfile, start))
        assertEquals(listOf("Refused: Strict focus runs to the end."), run(hub, "focus stop"))
    }

    @Test
    fun streakShowsCurrentAndBest() {
        assertEquals(listOf("Current  4 days", "Best     4 days"), run(FakeHub(days = past(5, 30)), "streak"))
        val noGoal = Config(goals = Goals(dailyScreenMinutes = null))
        assertEquals(listOf("No daily goal set."), run(FakeHub(noGoal), "streak"))
    }

    @Test
    fun helpAndUnknownCommands() {
        assertEquals(run(FakeHub(), "help"), run(FakeHub(), "  "))
        assertEquals("Unknown command: dance", run(FakeHub(), "dance").first())
    }

    @Test
    fun outputFitsTheTerminal() {
        val hub = FakeHub(days = past(7, 1439)).apply {
            today.value = DayUsage("2026-12-21", mapOf("clock" to AppUsage("clock", 1439 * minute)))
        }
        val lines = listOf("help", "usage", "usage week", "usage a-very", "streak", "block x").flatMap { run(hub, it) }
        assertTrue(lines.filter { it.length > 40 }.toString(), lines.all { it.length <= 40 })
    }
}
