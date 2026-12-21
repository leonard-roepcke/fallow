package io.github.leonardroepcke.fallow.core

import kotlinx.serialization.Serializable

enum class ConditionKind { DAILY_LIMIT, HOURLY_LIMIT, OPEN_LIMIT, SESSION_LIMIT, SCHEDULE, OPEN_DELAY, ALWAYS }

enum class DraftField { NAME, TARGETS, WINDOWS, DAYS }

@Serializable
data class RuleDraft(
    val id: String,
    val name: String = "",
    val targets: List<Target> = emptyList(),
    val coversEverything: Boolean = false,
    val excludedPackages: Set<String> = emptySet(),
    val kind: ConditionKind = ConditionKind.DAILY_LIMIT,
    val dailyMinutes: Int = 30,
    val minutesByDay: Map<Weekday, Int> = emptyMap(),
    val hourlyMinutes: Int = 10,
    val opens: Int = 10,
    val sessionMinutes: Int = 15,
    val breakMinutes: Int = 30,
    val windows: List<TimeWindow> = listOf(TimeWindow(startMinute = 9 * 60, endMinute = 17 * 60)),
    val delaySeconds: Int = 10,
    val days: Set<Weekday> = everyDay,
    val strictness: Strictness = Strictness.SOFT,
    val extraMinutesPerDay: Int = 10,
    val acceptsEarnedTime: Boolean = false,
    val mutesNotifications: Boolean = false,
    val enabled: Boolean = true,
    val expiresAt: Long? = null,
)

fun draftOf(rule: Rule): RuleDraft {
    val base = RuleDraft(
        id = rule.id,
        name = rule.name,
        targets = rule.targets.filter { it != Target.EveryApp },
        coversEverything = Target.EveryApp in rule.targets,
        excludedPackages = rule.excludedPackages,
        days = rule.days,
        strictness = rule.strictness,
        extraMinutesPerDay = rule.extraMinutesPerDay,
        acceptsEarnedTime = rule.acceptsEarnedTime,
        mutesNotifications = rule.mutesNotifications,
        enabled = rule.enabled,
        expiresAt = rule.expiresAt,
    )
    return withCondition(base, rule.condition)
}

fun withCondition(draft: RuleDraft, condition: Condition): RuleDraft = when (condition) {
    Condition.Always -> draft.copy(kind = ConditionKind.ALWAYS)
    is Condition.DailyLimit -> draft.copy(
        kind = ConditionKind.DAILY_LIMIT,
        dailyMinutes = condition.minutes,
        minutesByDay = condition.minutesByDay,
    )
    is Condition.HourlyLimit -> draft.copy(kind = ConditionKind.HOURLY_LIMIT, hourlyMinutes = condition.minutes)
    is Condition.OpenLimit -> draft.copy(kind = ConditionKind.OPEN_LIMIT, opens = condition.opens)
    is Condition.SessionLimit -> draft.copy(
        kind = ConditionKind.SESSION_LIMIT,
        sessionMinutes = condition.minutes,
        breakMinutes = condition.breakMinutes,
    )
    is Condition.Schedule -> draft.copy(kind = ConditionKind.SCHEDULE, windows = condition.windows)
    is Condition.OpenDelay -> draft.copy(kind = ConditionKind.OPEN_DELAY, delaySeconds = condition.seconds)
}

fun conditionOf(draft: RuleDraft): Condition = when (draft.kind) {
    ConditionKind.ALWAYS -> Condition.Always
    ConditionKind.DAILY_LIMIT -> Condition.DailyLimit(draft.dailyMinutes, draft.minutesByDay)
    ConditionKind.HOURLY_LIMIT -> Condition.HourlyLimit(draft.hourlyMinutes)
    ConditionKind.OPEN_LIMIT -> Condition.OpenLimit(draft.opens)
    ConditionKind.SESSION_LIMIT -> Condition.SessionLimit(draft.sessionMinutes, draft.breakMinutes)
    ConditionKind.SCHEDULE -> Condition.Schedule(draft.windows)
    ConditionKind.OPEN_DELAY -> Condition.OpenDelay(draft.delaySeconds)
}

private fun targetsOf(draft: RuleDraft): List<Target> =
    if (draft.coversEverything) listOf(Target.EveryApp) else draft.targets

fun suggestedName(draft: RuleDraft, config: Config, apps: List<AppInfo>): String {
    val targets = targetsOf(draft)
    if (targets.isEmpty()) return "New rule"
    return shortNames(targets.map { describeTarget(it, config, apps) }).replaceFirstChar(Char::uppercaseChar)
}

fun ruleOf(draft: RuleDraft, config: Config, apps: List<AppInfo>): Rule = Rule(
    id = draft.id,
    name = draft.name.trim().ifEmpty { suggestedName(draft, config, apps) },
    targets = targetsOf(draft),
    condition = conditionOf(draft),
    excludedPackages = if (draft.coversEverything) draft.excludedPackages else emptySet(),
    days = draft.days,
    strictness = if (draft.kind == ConditionKind.OPEN_DELAY) Strictness.SOFT else draft.strictness,
    extraMinutesPerDay = draft.extraMinutesPerDay,
    acceptsEarnedTime = draft.acceptsEarnedTime,
    mutesNotifications = draft.mutesNotifications,
    enabled = draft.enabled,
    expiresAt = draft.expiresAt,
)

fun hasNoEnd(draft: RuleDraft): Boolean {
    if (draft.expiresAt != null || draft.days != everyDay) return false
    val wholeDays = draft.windows.filter { it.startMinute == it.endMinute }.flatMap { it.days }.toSet()
    return when (draft.kind) {
        ConditionKind.ALWAYS -> true
        ConditionKind.SCHEDULE -> wholeDays == everyDay
        else -> false
    }
}

fun isFirm(block: Decision.Block, config: Config): Boolean = when (val cause = block.cause) {
    is Cause.ByRule -> cause.rule.strictness == Strictness.FIRM
    is Cause.ByFocus -> cause.focus.profile.strictness == Strictness.FIRM
    Cause.ByBedtime -> config.bedtime.strictness == Strictness.FIRM
    Cause.ByGuard -> false
}

private fun windowsProblem(draft: RuleDraft): String? = when {
    draft.kind != ConditionKind.SCHEDULE -> null
    draft.windows.isEmpty() -> "Add at least one time window."
    draft.windows.any { it.days.isEmpty() } -> "Choose at least one day for every time window."
    else -> null
}

private fun targetsProblem(draft: RuleDraft): String? {
    val countsApps = draft.kind == ConditionKind.HOURLY_LIMIT || draft.kind == ConditionKind.OPEN_LIMIT
    return when {
        draft.coversEverything -> null
        draft.targets.isEmpty() -> "Choose at least one app, group, website or section."
        countsApps && !coversApps(draft.targets) -> "This kind of rule needs an app. Add one or choose time per day."
        else -> null
    }
}

fun ruleProblems(draft: RuleDraft): Map<DraftField, String> {
    val targets = targetsProblem(draft)
    val days = "Choose at least one day.".takeIf { draft.days.isEmpty() }
    return listOfNotNull(
        targets?.let { DraftField.TARGETS to it },
        windowsProblem(draft)?.let { DraftField.WINDOWS to it },
        days?.let { DraftField.DAYS to it },
    ).toMap()
}

fun groupProblems(group: AppGroup, config: Config): Map<DraftField, String> {
    val taken = config.groups.any { it.id != group.id && it.name.equals(group.name.trim(), ignoreCase = true) }
    val name = when {
        group.name.isBlank() -> "Give the group a name."
        taken -> "Another group already has this name."
        else -> null
    }
    val packages = "Choose at least one app.".takeIf { group.packages.isEmpty() }
    return listOfNotNull(name?.let { DraftField.NAME to it }, packages?.let { DraftField.TARGETS to it }).toMap()
}

fun profileProblems(profile: FocusProfile): Map<DraftField, String> {
    val name = "Give the profile a name.".takeIf { profile.name.isBlank() }
    val targets = "Choose what to block."
        .takeIf { profile.mode == FocusMode.BLOCK_SELECTED && profile.targets.isEmpty() }
    return listOfNotNull(name?.let { DraftField.NAME to it }, targets?.let { DraftField.TARGETS to it }).toMap()
}

fun bedtimeProblems(bedtime: Bedtime): Map<DraftField, String> {
    val sameTime = bedtime.window.startMinute == bedtime.window.endMinute
    val windows = "Start and end can't be the same time.".takeIf { sameTime }
    val days = "Choose at least one day.".takeIf { bedtime.window.days.isEmpty() }
    return listOfNotNull(windows?.let { DraftField.WINDOWS to it }, days?.let { DraftField.DAYS to it }).toMap()
}

private val domainPattern = Regex("""([\p{L}\p{N}]([\p{L}\p{N}-]*[\p{L}\p{N}])?\.)+\p{L}[\p{L}\p{N}-]*[\p{L}\p{N}]""")

fun normalizeDomain(text: String): String? {
    val host = text.trim().lowercase()
        .substringAfter("://")
        .takeWhile { it !in "/?#" }
        .substringAfterLast('@')
        .substringBefore(':')
        .removePrefix("www.")
        .removeSuffix(".")
    return host.takeIf(domainPattern::matches)
}

fun needsAccessibility(targets: List<Target>): Boolean = targets.any { it is Target.Site || it is Target.InApp }

fun coversApps(targets: List<Target>): Boolean =
    targets.any { it is Target.App || it is Target.Group || it == Target.EveryApp }

fun toggled(targets: List<Target>, target: Target): List<Target> =
    if (target in targets) targets - target else targets + target

fun packagesOf(targets: List<Target>): Set<String> =
    targets.filterIsInstance<Target.App>().map { it.packageName }.toSet()

fun appTargets(packages: Set<String>): List<Target> = packages.map { Target.App(it) }

private fun <Item> upserted(items: List<Item>, item: Item, idOf: (Item) -> String): List<Item> =
    if (items.none { idOf(it) == idOf(item) }) {
        items + item
    } else {
        items.map { if (idOf(it) == idOf(item)) item else it }
    }

fun withRule(config: Config, rule: Rule): Config = config.copy(rules = upserted(config.rules, rule, Rule::id))

fun withoutRule(config: Config, ruleId: String): Config = config.copy(rules = config.rules.filter { it.id != ruleId })

fun withRuleEnabled(config: Config, ruleId: String, enabled: Boolean): Config =
    config.copy(rules = config.rules.map { if (it.id == ruleId) it.copy(enabled = enabled) else it })

fun withGroup(config: Config, group: AppGroup): Config =
    config.copy(groups = upserted(config.groups, group.copy(name = group.name.trim()), AppGroup::id))

fun withoutGroup(config: Config, groupId: String): Config {
    val target = Target.Group(groupId)
    val rules = config.rules
        .map { it.copy(targets = it.targets - target) }
        .filter { it.targets.isNotEmpty() }
    return config.copy(
        groups = config.groups.filter { it.id != groupId },
        rules = rules,
        focusProfiles = config.focusProfiles.map { it.copy(targets = it.targets - target) },
        bedtime = config.bedtime.copy(allowed = config.bedtime.allowed - target),
    )
}

fun rulesOnlyUsing(config: Config, groupId: String): List<Rule> =
    config.rules.filter { it.targets.isNotEmpty() && it.targets.all { target -> target == Target.Group(groupId) } }

fun withProfile(config: Config, profile: FocusProfile): Config =
    config.copy(
        focusProfiles = upserted(config.focusProfiles, profile.copy(name = profile.name.trim()), FocusProfile::id),
    )

fun withoutProfile(config: Config, profileId: String): Config =
    config.copy(focusProfiles = config.focusProfiles.filter { it.id != profileId })

fun millisByPackage(days: List<DayUsage>): Map<String, Long> =
    days.flatMap { it.apps.values }.groupBy { it.packageName }.mapValues { (_, uses) -> uses.sumOf { it.millis } }

fun appsByUse(apps: List<AppInfo>, use: Map<String, Long>, query: String = ""): List<AppInfo> {
    val words = query.trim()
    return apps
        .filter { it.label.contains(words, ignoreCase = true) || it.packageName.equals(words, ignoreCase = true) }
        .sortedWith(compareByDescending<AppInfo> { use[it.packageName] ?: 0L }.thenBy { it.label.lowercase() })
}

fun categoryName(category: AppCategory): String = when (category) {
    AppCategory.SOCIAL -> "Social"
    AppCategory.VIDEO -> "Video"
    AppCategory.GAME -> "Games"
    AppCategory.MUSIC -> "Music"
    AppCategory.NEWS -> "News"
    AppCategory.PRODUCTIVITY -> "Productivity"
    AppCategory.OTHER -> "Other"
}

data class CategorySuggestion(val category: AppCategory, val packages: Set<String>)

fun categorySuggestions(apps: List<AppInfo>, selected: Set<String>): List<CategorySuggestion> =
    (AppCategory.entries - AppCategory.OTHER)
        .map { category -> CategorySuggestion(category, packagesIn(apps, category)) }
        .filter { it.packages.isNotEmpty() && !selected.containsAll(it.packages) }

private fun packagesIn(apps: List<AppInfo>, category: AppCategory): Set<String> =
    apps.filter { it.category == category }.map { it.packageName }.toSet()

@Serializable
enum class RuleTemplate(val title: String, val description: String) {
    SOCIAL_LIMIT("Social media, 30 min a day", "One shared budget for all social apps."),
    NO_SHORTS("No short videos", "Shorts, Reels and Spotlight close, the rest of each app stays open."),
    LATE_START("Nothing before 9:00", "Every app is blocked from 5:00 to 9:00, except the ones you choose."),
    PAUSE_FIRST("10 s pause before opening", "A short countdown before social and video apps open."),
    WEEKEND_GAMES("Games only on weekends", "Games are blocked from Monday to Friday."),
}

private fun targetsIn(apps: List<AppInfo>, vararg categories: AppCategory): List<Target> =
    apps.filter { it.category in categories }.sortedBy { it.label.lowercase() }.map { Target.App(it.packageName) }

fun draftFrom(template: RuleTemplate, id: String, apps: List<AppInfo>): RuleDraft {
    val base = RuleDraft(id = id, name = template.title)
    return when (template) {
        RuleTemplate.SOCIAL_LIMIT -> base.copy(targets = targetsIn(apps, AppCategory.SOCIAL))
        RuleTemplate.NO_SHORTS -> base.copy(
            targets = Section.entries.map { Target.InApp(it) },
            kind = ConditionKind.ALWAYS,
        )
        RuleTemplate.LATE_START -> base.copy(
            coversEverything = true,
            kind = ConditionKind.SCHEDULE,
            windows = listOf(TimeWindow(startMinute = 5 * 60, endMinute = 9 * 60)),
        )
        RuleTemplate.PAUSE_FIRST -> base.copy(
            targets = targetsIn(apps, AppCategory.SOCIAL, AppCategory.VIDEO),
            kind = ConditionKind.OPEN_DELAY,
        )
        RuleTemplate.WEEKEND_GAMES -> base.copy(
            targets = targetsIn(apps, AppCategory.GAME),
            kind = ConditionKind.ALWAYS,
            days = everyDay - setOf(Weekday.SATURDAY, Weekday.SUNDAY),
        )
    }
}

fun unusedTemplates(rules: List<Rule>): List<RuleTemplate> =
    RuleTemplate.entries.filter { template -> rules.none { it.name == template.title } }

fun finishedOnboarding(config: Config, goalMinutes: Int?, limited: RuleDraft?, apps: List<AppInfo>): Config {
    val withGoal = config.copy(
        goals = goalMinutes?.let { config.goals.copy(dailyScreenMinutes = it) } ?: config.goals,
        preferences = config.preferences.copy(onboardingDone = true),
    )
    if (limited == null || limited.targets.isEmpty()) return withGoal
    return withRule(withGoal, ruleOf(limited, withGoal, apps))
}

fun focusedMillis(log: List<FocusRecord>, days: Set<String>): Long =
    log.filter { it.day in days }.sumOf { it.focusedMillis }

fun daysOfWeekUntil(today: String): Set<String> =
    (0..weekdayOf(today).ordinal).map { daysBefore(today, it) }.toSet()

fun focusEndsAt(focus: ActiveFocus): Long {
    val profile = focus.profile
    val minutes = profile.focusMinutes * profile.rounds + profile.breakMinutes * (profile.rounds - 1)
    return focus.startedAt + minutes * MINUTE_MILLIS
}

fun pinProblem(pin: String, repeated: String): String? = when {
    pin.length < 4 -> "Use at least 4 digits."
    pin.any { !it.isDigit() } -> "Use digits only."
    pin != repeated -> "The two PINs are not the same."
    else -> null
}

fun isTyped(before: String, after: String): Boolean = after.length <= before.length + 1

fun matchesPhrase(typed: String, phrase: String): Boolean = typed.trim().equals(phrase.trim(), ignoreCase = true)

fun earnedOptions(usableMinutes: Int): List<Int> {
    if (usableMinutes <= 0) return emptyList()
    val fitting = listOf(5, 15, 30).filter { it < usableMinutes }
    return fitting + usableMinutes.coerceAtMost(60)
}
