package io.github.leonardroepcke.fallow.core

private val sectionHosts = mapOf(
    Section.YOUTUBE_SHORTS to "com.google.android.youtube",
    Section.INSTAGRAM_REELS to "com.instagram.android",
    Section.FACEBOOK_REELS to "com.facebook.katana",
    Section.SNAPCHAT_SPOTLIGHT to "com.snapchat.android",
)

fun isSiteWithin(site: String, domain: String): Boolean {
    val host = bareDomain(site)
    val parent = bareDomain(domain)
    return parent.isNotEmpty() && (host == parent || host.endsWith(".$parent"))
}

fun namedPackages(targets: List<Target>, config: Config): Set<String> = targets.flatMap { target ->
    when (target) {
        is Target.App -> listOf(target.packageName)
        is Target.Group -> config.groups.filter { it.id == target.groupId }.flatMap { it.packages }
        else -> emptyList()
    }
}.toSet()

fun matchesApp(targets: List<Target>, config: Config, packageName: String): Boolean =
    packageName in namedPackages(targets, config) || (Target.EveryApp in targets && !isIgnored(config, packageName))

fun matchesTargets(targets: List<Target>, config: Config, foreground: Foreground): Boolean =
    matchesApp(targets, config, foreground.packageName) || targets.any { target ->
        when (target) {
            is Target.Site -> foreground.site != null && isSiteWithin(foreground.site, target.domain)
            is Target.InApp -> foreground.section == target.section
            else -> false
        }
    }

fun matchesAllowed(allowed: List<Target>, config: Config, foreground: Foreground): Boolean {
    val isOnUnknownSite = foreground.site == null && foreground.packageName in browserPackages
    return matchesTargets(allowed, config, foreground) || (isOnUnknownSite && allowed.any { it is Target.Site })
}

fun matchesRule(rule: Rule, config: Config, foreground: Foreground): Boolean {
    if (foreground.packageName in rule.excludedPackages) return false
    if (rule.condition is Condition.HourlyLimit) return matchesApp(rule.targets, config, foreground.packageName)
    return matchesTargets(rule.targets, config, foreground)
}

fun isIgnored(config: Config, packageName: String): Boolean = packageName in config.preferences.ignoredPackages

fun coversTargets(wide: List<Target>, wideConfig: Config, narrow: List<Target>, narrowConfig: Config): Boolean {
    val packages = namedPackages(wide, wideConfig)
    return narrow.all { target ->
        when (target) {
            is Target.App, is Target.Group -> packages.containsAll(namedPackages(listOf(target), narrowConfig))
            is Target.Site -> wide.any { it is Target.Site && isSiteWithin(target.domain, it.domain) }
            is Target.InApp, Target.EveryApp -> target in wide
        }
    }
}

data class RuleUsage(val millis: Long, val opens: Int, val hourly: List<Long>)

fun usageOf(rule: Rule, config: Config, usage: DayUsage): RuleUsage {
    val apps = usage.apps.values.filter { app ->
        app.packageName !in rule.excludedPackages && matchesApp(rule.targets, config, app.packageName)
    }
    val domains = rule.targets.filterIsInstance<Target.Site>().map { it.domain }
    val siteMillis = usage.sites.filterKeys { site -> domains.any { isSiteWithin(site, it) } }.values.sum()
    return RuleUsage(
        millis = apps.sumOf { it.millis } + siteMillis + sectionMillis(rule, config, usage),
        opens = apps.sumOf { it.opens },
        hourly = List(24) { hour -> apps.sumOf { it.hourlyMillis.getOrElse(hour) { 0L } } },
    )
}

private fun sectionMillis(rule: Rule, config: Config, usage: DayUsage): Long {
    val sections = rule.targets.filterIsInstance<Target.InApp>().map { it.section }.toSet()
    return sections.filterNot { section ->
        val host = sectionHosts.getValue(section)
        host in rule.excludedPackages || (host in usage.apps && matchesApp(rule.targets, config, host))
    }.sumOf { usage.sections[it] ?: 0L }
}

private fun bareDomain(text: String): String = text.trim().lowercase().removePrefix("www.").trimEnd('.')
