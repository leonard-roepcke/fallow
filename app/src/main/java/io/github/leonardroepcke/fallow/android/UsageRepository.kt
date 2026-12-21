package io.github.leonardroepcke.fallow.android

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import io.github.leonardroepcke.fallow.core.AppUsage
import io.github.leonardroepcke.fallow.core.ArchiveSource
import io.github.leonardroepcke.fallow.core.ArchivedDay
import io.github.leonardroepcke.fallow.core.COVER_PACKAGE
import io.github.leonardroepcke.fallow.core.DayUsage
import io.github.leonardroepcke.fallow.core.HOUR_MILLIS
import io.github.leonardroepcke.fallow.core.Moment
import io.github.leonardroepcke.fallow.core.Preferences
import io.github.leonardroepcke.fallow.core.Section
import io.github.leonardroepcke.fallow.core.UsageEvent
import io.github.leonardroepcke.fallow.core.UsageEventKind
import io.github.leonardroepcke.fallow.core.aggregateDay
import io.github.leonardroepcke.fallow.core.chooseArchive
import io.github.leonardroepcke.fallow.core.coversDay
import io.github.leonardroepcke.fallow.core.dayBounds
import io.github.leonardroepcke.fallow.core.daysBefore
import io.github.leonardroepcke.fallow.core.logicalDay
import io.github.leonardroepcke.fallow.core.shouldStore
import io.github.leonardroepcke.fallow.core.withExtras
import io.github.leonardroepcke.fallow.core.withoutExtras
import io.github.leonardroepcke.fallow.core.withoutPackages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate

private const val lookbackMillis = 6 * HOUR_MILLIS
private const val backfillDays = 10
private const val firstDay = "0000-01-01"
private const val lastDay = "9999-12-31"

private val eventKinds = mapOf(
    UsageEvents.Event.ACTIVITY_RESUMED to UsageEventKind.RESUMED,
    UsageEvents.Event.ACTIVITY_PAUSED to UsageEventKind.PAUSED,
    UsageEvents.Event.SCREEN_INTERACTIVE to UsageEventKind.SCREEN_ON,
    UsageEvents.Event.SCREEN_NON_INTERACTIVE to UsageEventKind.SCREEN_OFF,
    UsageEvents.Event.KEYGUARD_HIDDEN to UsageEventKind.UNLOCKED,
    UsageEvents.Event.DEVICE_SHUTDOWN to UsageEventKind.SHUTDOWN,
    UsageEvents.Event.DEVICE_STARTUP to UsageEventKind.SHUTDOWN,
)

class UsageRepository(context: Context) {
    private val manager = context.getSystemService(UsageStatsManager::class.java)
    private val ownPackage = context.packageName
    private val archive = UsageArchive.of(context)
    private val archiving = Mutex()
    private var archivedOn: String? = null

    suspend fun events(from: Long, to: Long): List<UsageEvent> = withContext(Dispatchers.IO) { readEvents(from, to) }

    suspend fun loadDay(day: String, now: Moment, preferences: Preferences): DayUsage = withContext(Dispatchers.IO) {
        val isFinished = day < logicalDay(now, preferences.dayStartHour)
        val usage = archive.find(day)?.usage?.takeIf { isFinished } ?: measure(day, now, preferences.dayStartHour)
        withoutPackages(withCounters(usage, archive.counters(day, day)[day].orEmpty()), preferences.ignoredPackages)
    }

    suspend fun history(days: Int, now: Moment, preferences: Preferences): List<DayUsage> {
        archiveFinishedDays(now, preferences)
        val today = logicalDay(now, preferences.dayStartHour)
        val finished = if (days > 1) archived(daysBefore(today, days - 1), daysBefore(today, 1)) else emptyList()
        return finished.map { withoutPackages(it, preferences.ignoredPackages) } + loadDay(today, now, preferences)
    }

    suspend fun archiveFinishedDays(now: Moment, preferences: Preferences) = withContext(Dispatchers.IO) {
        archiving.withLock { archiveMissing(now, preferences.dayStartHour) }
    }

    suspend fun addSiteTime(day: String, domain: String, millis: Long) = add(day, Counter.SITE, domain, millis)

    suspend fun addSectionTime(day: String, section: Section, millis: Long) =
        add(day, Counter.SECTION, section.name, millis)

    suspend fun addNotification(day: String, packageName: String) = add(day, Counter.NOTIFICATION, packageName, 1)

    suspend fun exportDays(): List<DayUsage> = archived(firstDay, lastDay)

    suspend fun importDays(days: List<DayUsage>) = withContext(Dispatchers.IO) {
        archiving.withLock { archive.transaction { days.filter(::hasValidDay).forEach(::importDay) } }
    }

    private suspend fun add(day: String, kind: Counter, name: String, amount: Long) = withContext(Dispatchers.IO) {
        archive.add(day, kind, name, amount)
    }

    private suspend fun archived(from: String, to: String): List<DayUsage> = withContext(Dispatchers.IO) {
        val counters = archive.counters(from, to)
        archive.days(from, to).map { withCounters(it.usage, counters[it.usage.day].orEmpty()) }
    }

    private fun importDay(usage: DayUsage) {
        store(ArchivedDay(withoutExtras(usage), ArchiveSource.IMPORTED))
        usage.sites.forEach { (domain, millis) -> archive.raise(usage.day, Counter.SITE, domain, millis) }
        usage.sections.forEach { (section, millis) -> archive.raise(usage.day, Counter.SECTION, section.name, millis) }
        usage.apps.values.filter { it.notifications > 0 }.forEach {
            archive.raise(usage.day, Counter.NOTIFICATION, it.packageName, it.notifications.toLong())
        }
    }

    private fun store(candidate: ArchivedDay) {
        if (shouldStore(archive.find(candidate.usage.day), candidate)) archive.save(candidate)
    }

    private fun measure(day: String, now: Moment, dayStartHour: Int): DayUsage {
        val bounds = dayBounds(day, now, dayStartHour)
        val events = readEvents(bounds.first - lookbackMillis, minOf(bounds.last, now.epochMillis))
        return aggregateDay(events, day, now, dayStartHour, emptySet())
    }

    private fun archiveMissing(now: Moment, dayStartHour: Int) {
        val today = logicalDay(now, dayStartHour)
        if (archivedOn == today) return
        val oldest = daysBefore(today, backfillDays)
        val settled = archive.days(oldest, today).filter { it.source != ArchiveSource.IMPORTED }.map { it.usage.day }
        val missing = (1..backfillDays).map { daysBefore(today, it) }.filter { it !in settled }
        if (missing.isNotEmpty() && !backfill(missing, now, dayStartHour)) return
        archivedOn = today
    }

    private fun backfill(missing: List<String>, now: Moment, dayStartHour: Int): Boolean {
        val from = dayBounds(missing.min(), now, dayStartHour).first - lookbackMillis
        val events = readEvents(from, now.epochMillis)
        if (events.isEmpty()) return false
        val coarse = readCoarseDays(from, now, dayStartHour)
        missing.forEach { day ->
            val bounds = dayBounds(day, now, dayStartHour)
            val nearby = events.filter { it.at in bounds.first - lookbackMillis..bounds.last }
            val measured = aggregateDay(nearby, day, now, dayStartHour, emptySet())
            chooseArchive(measured, coversDay(events, bounds), coarse[day])?.let(::store)
        }
        return true
    }

    private fun readEvents(from: Long, to: Long): List<UsageEvent> {
        val source = runCatching { manager.queryEvents(from, to) }.getOrNull() ?: return emptyList()
        val event = UsageEvents.Event()
        return buildList {
            while (source.getNextEvent(event)) {
                val kind = eventKinds[event.eventType] ?: continue
                add(UsageEvent(event.timeStamp, kind, packageOf(event)))
            }
        }
    }

    private fun packageOf(event: UsageEvents.Event): String = when {
        event.packageName != ownPackage -> event.packageName
        event.className == BlockActivity::class.java.name -> COVER_PACKAGE
        else -> event.packageName
    }

    private fun readCoarseDays(from: Long, now: Moment, dayStartHour: Int): Map<String, DayUsage> {
        val stats = runCatching {
            manager.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, from, now.epochMillis)
        }.getOrNull().orEmpty()
        return stats
            .filter { it.totalTimeInForeground > 0 }
            .groupBy { logicalDay(Moment((it.firstTimeStamp + it.lastTimeStamp) / 2, now.zone), dayStartHour) }
            .mapValues { (day, ofDay) ->
                val totals = ofDay.groupBy({ it.packageName }, { it.totalTimeInForeground })
                DayUsage(day, totals.mapValues { (name, millis) -> AppUsage(name, millis.sum()) })
            }
    }
}

private fun withCounters(usage: DayUsage, counters: DayCounters): DayUsage {
    val sections = Section.entries.associateBy { it.name }
    return withExtras(
        usage = usage,
        sites = counters[Counter.SITE].orEmpty(),
        sections = counters[Counter.SECTION].orEmpty()
            .mapNotNull { (name, millis) -> sections[name]?.let { it to millis } }
            .toMap(),
        notifications = counters[Counter.NOTIFICATION].orEmpty().mapValues { it.value.toInt() },
    )
}

private fun hasValidDay(usage: DayUsage): Boolean = runCatching { LocalDate.parse(usage.day) }.isSuccess
