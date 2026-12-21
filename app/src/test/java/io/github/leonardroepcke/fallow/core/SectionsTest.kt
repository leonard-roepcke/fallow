package io.github.leonardroepcke.fallow.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SectionsTest {
    private val video = ScreenNode(className = "android.view.SurfaceView", width = 1f, height = 0.9f)
    private val page = ScreenNode(width = 1f, height = 0.9f, longClickable = true, children = listOf(video))
    private val pager = ScreenNode(width = 1f, height = 0.9f, scrollable = true, children = listOf(page))

    @Test
    fun `looks up patched YouTube apps under both resource names`() {
        val ids = sectionLookup("app.morphe.android.youtube")?.viewIds.orEmpty()
        assertTrue("app.morphe.android.youtube:id/reel_recycler" in ids)
        assertTrue("com.google.android.youtube:id/reel_recycler" in ids)
    }

    @Test
    fun `every section has an app`() {
        assertEquals(Section.entries.toSet(), sectionPackages.mapNotNull { sectionLookup(it)?.section }.toSet())
        assertNull(sectionLookup("com.example"))
    }

    @Test
    fun `ignores small and hidden players`() {
        assertTrue(fillsScreen(ScreenNode(width = 1f, height = 0.9f)))
        assertFalse(fillsScreen(ScreenNode(width = 1f, height = 0.2f)))
        assertFalse(fillsScreen(ScreenNode(width = 1f, height = 0.9f, visible = false)))
    }

    @Test
    fun `recognises a reel by its shape`() {
        assertTrue(showsReelTree(ScreenNode(children = listOf(pager))))
        val feedVideo = page.copy(height = 0.4f, children = listOf(video.copy(height = 0.4f)))
        assertFalse(showsReelTree(ScreenNode(children = listOf(pager.copy(children = listOf(feedVideo))))))
    }

    @Test
    fun `recognises the selected Reels tab only`() {
        val tab = ScreenNode(description = "Reels, tab 2 of 6", selected = true)
        assertTrue(showsReelTree(ScreenNode(children = listOf(tab))))
        assertFalse(showsReelTree(ScreenNode(children = listOf(tab.copy(selected = false)))))
    }
}
