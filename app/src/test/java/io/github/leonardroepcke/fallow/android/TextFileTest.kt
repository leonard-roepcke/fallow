package io.github.leonardroepcke.fallow.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class TextFileTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val file by lazy { TextFile(folder.root, "state.json") }

    private fun read(): String? = file.read { text -> text.takeIf { it.startsWith("ok") } }

    @Test
    fun `reads back the last text`() {
        assertNull(read())
        file.write("ok 1")
        file.write("ok 2")
        assertEquals("ok 2", read())
    }

    @Test
    fun `falls back to the previous text and keeps it as the backup`() {
        file.write("ok 1")
        file.write("ok 2")
        File(folder.root, "state.json").writeText("brok")
        assertEquals("ok 1", read())
        file.write("ok 3")
        File(folder.root, "state.json").writeText("")
        assertEquals("ok 1", read())
    }

    @Test
    fun `survives a stop between the two renames`() {
        file.write("ok 1")
        File(folder.root, "state.json").renameTo(File(folder.root, "state.json.bak"))
        assertEquals("ok 1", read())
    }
}
