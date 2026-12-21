package io.github.leonardroepcke.fallow.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SitesTest {
    @Test
    fun `reads domains the way browsers show them`() {
        val expected = mapOf(
            "https://www.youtube.com/watch?v=1" to "youtube.com",
            "m.youtube.com/shorts/abc" to "m.youtube.com",
            "Example.org:8080/path" to "example.org",
            "https://user:secret@news.example.co.uk/#top" to "news.example.co.uk",
            "\u200Ereddit.com\u200E" to "reddit.com",
            "müller.de" to "müller.de",
            "example.com." to "example.com",
        )
        assertEquals(expected, expected.mapValues { (text, _) -> parseDomain(text) })
    }

    @Test
    fun `ignores searches and browser pages`() {
        val texts =
            listOf(
                "",
                "how to focus",
                "youtube",
                "chrome://settings.html",
                "about:blank",
                "localhost:80",
                "3.14",
                "a..b"
            )
        assertEquals(emptyList<String>(), texts.mapNotNull(::parseDomain))
    }

    @Test
    fun `keeps a site path from hiding behind an at sign in the path`() {
        assertEquals("youtube.com", parseDomain("youtube.com/@example.org"))
    }

    @Test
    fun `reads the address in a Firefox description`() {
        assertEquals("youtube.com", addressInDescription("youtube.com. Search or enter address"))
        assertNull(addressInDescription("Search or enter address"))
    }

    @Test
    fun `finds sections by path`() {
        assertEquals(Section.YOUTUBE_SHORTS, sectionOfAddress("m.youtube.com/shorts/abc"))
        assertEquals(Section.INSTAGRAM_REELS, sectionOfAddress("https://www.instagram.com/reels/"))
        assertNull(sectionOfAddress("youtube.com/watch?v=shorts"))
        assertNull(sectionOfAddress("notyoutube.com/shorts/abc"))
    }

    @Test
    fun `knows the address bar of each supported browser`() {
        assertEquals(listOf("com.android.chrome:id/url_bar"), addressBarOf("com.android.chrome")?.viewIds)
        assertEquals(listOf("ADDRESSBAR_URL_BOX"), addressBarOf("org.mozilla.firefox")?.composeTags)
        assertEquals(emptyList<String>(), browserPackages.filter { addressBarOf(it) == null })
        assertNull(addressBarOf("com.example"))
    }
}
