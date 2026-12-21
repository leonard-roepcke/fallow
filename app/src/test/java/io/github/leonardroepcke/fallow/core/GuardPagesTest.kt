package io.github.leonardroepcke.fallow.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GuardPagesTest {
    private val words = GuardWords(
        appLabel = "Fallow",
        serviceDescription = "Fallow reads which app is open",
        adminDescription = "Keeps Fallow installed",
        uninstall = setOf("Do you want to uninstall this app?"),
        forceStop = setOf("Force stop", "Beenden erzwingen"),
    )

    private fun page(packageName: String, vararg texts: PageText) = SystemPage(packageName, null, texts.toList())

    private fun header(text: String) = PageText(text, interactive = false)

    private fun row(text: String) = PageText(text, interactive = true)

    private fun guarded(page: SystemPage, granting: Boolean = false) = isGuardedPage(page, words, granting)

    @Test
    fun `guards the pages about Fallow`() {
        assertTrue(guarded(page("com.android.settings", header("App info"), header("Fallow"), row("Force stop"))))
        assertTrue(guarded(page("com.android.settings", header("Fallow reads which app is open and more"))))
        assertTrue(guarded(page("com.android.settings", header("Keeps Fallow installed"))))
        val linkedHeader =
            PageText("Fallow", interactive = true, viewId = "com.android.settings:id/entity_header_title")
        assertTrue(guarded(page("com.android.settings", linkedHeader)))
    }

    @Test
    fun `leaves lists and other apps open`() {
        assertFalse(guarded(page("com.android.settings", header("Accessibility"), row("Fallow"), row("TalkBack"))))
        assertFalse(guarded(page("com.android.settings", header("App info"), header("Maps"), row("Force stop"))))
        assertFalse(guarded(page("com.android.settings", header("Settings"), row("Network"))))
        assertFalse(guarded(page("com.android.dialer", header("Fallow"))))
    }

    @Test
    fun `guards uninstalling but not updating`() {
        val installer = "com.google.android.packageinstaller"
        assertTrue(guarded(page(installer, header("Fallow"), header("Do you want to uninstall this app?"))))
        assertFalse(guarded(page(installer, header("Fallow"), header("Do you want to update this app?"))))
        assertFalse(guarded(page(installer, header("Maps"), header("Do you want to uninstall this app?"))))
    }

    @Test
    fun `granting a permission opens only the grant pages`() {
        assertFalse(guarded(page("com.android.settings", header("Usage access"), header("Fallow")), granting = true))
        val appInfo = page("com.android.settings", header("Fallow"), row("Beenden erzwingen"))
        assertTrue(guarded(appInfo, granting = true))
    }
}
