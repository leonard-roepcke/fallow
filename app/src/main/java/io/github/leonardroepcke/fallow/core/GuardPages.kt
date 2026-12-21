package io.github.leonardroepcke.fallow.core

data class PageText(val text: String, val interactive: Boolean, val viewId: String? = null)

data class SystemPage(val packageName: String, val className: String?, val texts: List<PageText>)

data class GuardWords(
    val appLabel: String,
    val serviceDescription: String,
    val adminDescription: String,
    val uninstall: Set<String> = emptySet(),
    val forceStop: Set<String> = emptySet(),
)

private val settingsPackages = setOf(
    "com.android.settings",
    "com.samsung.accessibility",
    "com.samsung.android.settings",
    "com.miui.securitycenter",
    "com.coloros.securitypermission",
    "com.oplus.safecenter",
)

private val installerPackages = setOf(
    "com.android.packageinstaller",
    "com.google.android.packageinstaller",
    "com.miui.packageinstaller",
    "com.samsung.android.packageinstaller",
)

val guardedPackages: Set<String> = settingsPackages + installerPackages

private const val HEADER_ID = "entity_header_title"

private fun isSubject(page: SystemPage, label: String): Boolean = page.texts.any { entry ->
    val isHeader = !entry.interactive || entry.viewId.orEmpty().endsWith(HEADER_ID)
    isHeader && entry.text.trim().equals(label, ignoreCase = true)
}

private fun mentions(page: SystemPage, words: Set<String>): Boolean =
    page.texts.any { entry -> words.any { entry.text.trim().equals(it, ignoreCase = true) } }

private fun shows(page: SystemPage, description: String): Boolean =
    description.isNotEmpty() && page.texts.any { it.text.contains(description, ignoreCase = true) }

private fun isUninstallDialog(page: SystemPage, words: GuardWords): Boolean {
    if (page.texts.none { it.text.contains(words.appLabel, ignoreCase = true) }) return false
    val namedUninstall = page.className.orEmpty().contains("uninstall", ignoreCase = true)
    return namedUninstall || words.uninstall.isEmpty() || mentions(page, words.uninstall)
}

fun isGuardedPage(page: SystemPage, words: GuardWords, granting: Boolean): Boolean {
    if (page.packageName in installerPackages) return isUninstallDialog(page, words)
    if (page.packageName !in settingsPackages) return false
    if (shows(page, words.serviceDescription)) return true
    val isSubject = isSubject(page, words.appLabel)
    if (granting) return isSubject && mentions(page, words.forceStop)
    return isSubject || shows(page, words.adminDescription)
}
