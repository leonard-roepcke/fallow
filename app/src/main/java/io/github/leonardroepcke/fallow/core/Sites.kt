package io.github.leonardroepcke.fallow.core

data class AddressBar(val viewIds: List<String>, val composeTags: List<String> = emptyList())

private val chromiumBrowsers = setOf(
    "com.android.chrome",
    "com.chrome.beta",
    "com.chrome.dev",
    "com.chrome.canary",
    "org.chromium.chrome",
    "com.brave.browser",
    "com.brave.browser_beta",
    "com.brave.browser_nightly",
    "com.microsoft.emmx",
    "com.microsoft.emmx.beta",
    "com.vivaldi.browser",
    "com.vivaldi.browser.snapshot",
    "com.kiwibrowser.browser",
    "com.ecosia.android",
    "org.cromite.cromite",
    "app.vanadium.browser",
    "org.ungoogled.chromium.stable",
    "io.github.jqssun.helium",
)

private val firefoxBrowsers = setOf(
    "org.mozilla.firefox",
    "org.mozilla.firefox_beta",
    "org.mozilla.fenix",
    "org.mozilla.fennec_fdroid",
    "org.mozilla.focus",
    "org.mozilla.klar",
    "org.ironfoxoss.ironfox",
    "us.spotco.fennec_dos",
    "io.github.forkmaintainers.iceraven",
    "org.torproject.torbrowser",
)

private val otherBrowsers = mapOf(
    "com.sec.android.app.sbrowser" to listOf("location_bar_edit_text", "url_bar"),
    "com.sec.android.app.sbrowser.beta" to listOf("location_bar_edit_text", "url_bar"),
    "com.opera.browser" to listOf("url_field", "address_field"),
    "com.opera.browser.beta" to listOf("url_field", "address_field"),
    "com.opera.mini.native" to listOf("url_field"),
    "com.opera.gx" to listOf("addressbarEdit"),
    "com.duckduckgo.mobile.android" to listOf("omnibarTextInput"),
)

val browserPackages: Set<String> = chromiumBrowsers + firefoxBrowsers + otherBrowsers.keys

fun addressBarOf(browser: String): AddressBar? = when (browser) {
    in chromiumBrowsers -> AddressBar(listOf("$browser:id/url_bar"))
    in firefoxBrowsers -> AddressBar(
        listOf("$browser:id/mozac_browser_toolbar_url_view"),
        listOf("ADDRESSBAR_URL_BOX")
    )
    else -> otherBrowsers[browser]?.let { names -> AddressBar(names.map { "$browser:id/$it" }) }
}

private val hostLabel = Regex("[\\p{L}\\p{N}_]([\\p{L}\\p{N}_-]*[\\p{L}\\p{N}_])?")
private val invisible = Regex("[\\p{Cf}\\p{Cc}]")
private val scheme = Regex("^[a-z][a-z0-9+.-]*:(?!\\d)")

private fun withoutScheme(address: String): String? {
    val found = scheme.find(address)?.value ?: return address
    val isWeb = found == "http:" || found == "https:"
    return if (isWeb) address.removePrefix(found).removePrefix("//") else null
}

private fun cleanAddress(text: String): String? {
    val address = text.replace(invisible, "").trim().lowercase()
    if (address.isEmpty() || address.any { it.isWhitespace() }) return null
    return withoutScheme(address)
}

fun parseDomain(text: String): String? {
    val authority = cleanAddress(text)?.takeWhile { it !in "/?#" } ?: return null
    val host = authority.substringAfterLast('@').substringBefore(':').trimEnd('.')
    val labels = host.split('.')
    val isHost = labels.size >= 2 && labels.all(hostLabel::matches) && labels.last().any { it.isLetter() }
    return if (isHost) host.removePrefix("www.") else null
}

fun addressInDescription(description: String): String? =
    description.split(Regex("\\s+")).map { it.trimEnd('.', ',') }.firstOrNull { parseDomain(it) != null }

private val sectionPaths = listOf(
    Triple("youtube.com", listOf("shorts"), Section.YOUTUBE_SHORTS),
    Triple("instagram.com", listOf("reel", "reels"), Section.INSTAGRAM_REELS),
    Triple("facebook.com", listOf("reel", "reels"), Section.FACEBOOK_REELS),
    Triple("snapchat.com", listOf("spotlight"), Section.SNAPCHAT_SPOTLIGHT),
)

fun sectionOfAddress(text: String): Section? {
    val domain = parseDomain(text) ?: return null
    val path = cleanAddress(text).orEmpty().substringAfter('/', "").takeWhile { it !in "/?#" }
    return sectionPaths.firstOrNull { (site, paths, _) ->
        (domain == site || domain.endsWith(".$site")) && path in paths
    }?.third
}
