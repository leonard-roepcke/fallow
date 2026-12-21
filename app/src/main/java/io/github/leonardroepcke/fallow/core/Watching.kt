package io.github.leonardroepcke.fallow.core

data class ActivityKey(val packageName: String, val className: String)

data class ActivityChange(val at: Long, val activity: ActivityKey, val resumed: Boolean)

data class SessionMark(val startedAt: Long, val lastSeenAt: Long)

data class Screen(
    val packages: List<String>,
    val site: String? = null,
    val section: Section? = null,
    val isSplit: Boolean = false,
    val floating: List<String> = emptyList(),
)

const val sessionGapMillis = 30_000L
const val longestWaitMillis = 30_000L

fun resumedActivities(before: List<ActivityKey>, changes: List<ActivityChange>): List<ActivityKey> =
    changes.fold(before) { resumed, change ->
        val others = resumed - change.activity
        if (change.resumed) others + change.activity else others
    }

fun screenOf(resumed: List<ActivityKey>): Screen {
    val packages = resumed.asReversed().map { it.packageName }.distinct()
    return Screen(packages, isSplit = packages.size > 1)
}

fun markSessions(
    sessions: Map<String, SessionMark>,
    visible: Collection<String>,
    now: Long,
): Map<String, SessionMark> {
    val recent = sessions.filterValues { now - it.lastSeenAt <= sessionGapMillis }
    return recent + visible.associateWith { SessionMark(recent[it]?.startedAt ?: now, now) }
}

fun foregroundsOf(screen: Screen, sessions: Map<String, SessionMark>, now: Long): List<Foreground> =
    screen.packages.mapIndexed { i, packageName ->
        Foreground(
            packageName = packageName,
            site = screen.site.takeIf { i == 0 },
            section = screen.section.takeIf { i == 0 },
            sessionStartedAt = sessions[packageName]?.startedAt ?: now,
        )
    }

enum class BlockScope { APP, SITE, SECTION }

data class Verdict(val block: Decision.Block, val scope: BlockScope)

fun judge(foreground: Foreground, decide: (Foreground) -> Decision): Verdict? {
    val block = decide(foreground) as? Decision.Block ?: return null
    val plain = foreground.copy(site = null, section = null)
    if (plain == foreground || decide(plain) is Decision.Block) return Verdict(block, BlockScope.APP)
    val withoutSection = foreground.copy(section = null)
    val isSection = foreground.section != null && decide(withoutSection) !is Decision.Block
    return Verdict(block, if (isSection) BlockScope.SECTION else BlockScope.SITE)
}

fun warningDue(remainingMillis: Long, warningMinutes: Set<Int>): Int? =
    warningMinutes.filter { it > 0 && remainingMillis <= it * MINUTE }.minOrNull()

data class Warning(val subject: String, val minutes: Int)

fun currentWarnings(warned: Set<Warning>, subject: String, remainingMillis: Long): Set<Warning> =
    warned.filterNot { it.subject == subject && remainingMillis > it.minutes * MINUTE }.toSet()

fun warningsUpTo(subject: String, minutes: Int, warningMinutes: Set<Int>): Set<Warning> =
    warningMinutes.filter { it >= minutes }.map { Warning(subject, it) }.toSet()

fun waitMillis(remainingMillis: Long?, warningMinutes: Set<Int>): Long {
    val remaining = remainingMillis ?: return longestWaitMillis
    val steps = warningMinutes.map { remaining - it * MINUTE } + remaining
    val next = steps.filter { it > 0 }.minOrNull() ?: 0
    return (next + 50).coerceIn(250, longestWaitMillis)
}

fun pollMillis(config: Config, runtime: RuntimeState): Long {
    val enforces = config.rules.any { it.enabled } || config.bedtime.enabled || runtime.focus != null
    return if (enforces) 1_000 else 5_000
}

private const val MINUTE = 60_000L
