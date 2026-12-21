package io.github.leonardroepcke.fallow.core

import java.time.LocalDateTime
import java.time.ZoneId

internal object EngineFixtures {
    val berlin: ZoneId = ZoneId.of("Europe/Berlin")
    const val CHAT = "com.chat"
    const val VIDEO = "com.video"
    const val WEDNESDAY = "2026-06-10"

    fun at(local: String): Moment = Moment(LocalDateTime.parse(local).atZone(berlin).toInstant().toEpochMilli(), berlin)

    fun later(moment: Moment, minutes: Long): Moment =
        moment.copy(epochMillis = moment.epochMillis + minutes * MINUTE_MILLIS)

    fun rule(condition: Condition, vararg targets: Target = arrayOf(Target.App(CHAT)), id: String = "limit"): Rule =
        Rule(id, id, targets.toList(), condition)

    fun configOf(vararg rules: Rule): Config = Config(rules = rules.toList())

    fun app(packageName: String, minutes: Long, opens: Int = 1, hour: Int = 12): AppUsage {
        val hourly = List(24) { if (it == hour) minutes * MINUTE_MILLIS else 0L }
        return AppUsage(packageName, minutes * MINUTE_MILLIS, opens, hourlyMillis = hourly)
    }

    fun usage(vararg apps: AppUsage, day: String = WEDNESDAY): DayUsage =
        DayUsage(day, apps.associateBy { it.packageName })

    fun opened(moment: Moment, packageName: String = CHAT, site: String? = null, section: Section? = null): Foreground =
        Foreground(packageName, site, section, moment.epochMillis)

    fun minutes(count: Long): Long = count * MINUTE_MILLIS

    fun grant(from: Moment, minutes: Long, subject: String = "rule:limit", earned: Boolean = false): Grant =
        Grant(subject, logicalDay(from, 4), from.epochMillis, from.epochMillis + minutes(minutes), earned)

    fun block(decision: Decision): Decision.Block = decision as Decision.Block

    fun allow(decision: Decision): Decision.Allow = decision as Decision.Allow
}
