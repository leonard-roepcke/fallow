package io.github.leonardroepcke.fallow.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupTest {
    private val rule =
        Rule("one", "Videos", listOf(Target.EveryApp, Target.InApp(Section.YOUTUBE_SHORTS)), Condition.HourlyLimit(5))
    private val config = Config(rules = listOf(rule), strictMode = StrictMode(enabled = true, pinHash = "secret-hash"))
    private val usage =
        DayUsage("2026-03-10", mapOf("app.a" to AppUsage("app.a", 5)), sections = mapOf(Section.YOUTUBE_SHORTS to 3L))

    @Test
    fun `survives a round trip without the pin`() {
        val text = encodeBackup(Backup(config = config, days = listOf(usage)))
        assertFalse("secret-hash" in text)
        val restored = requireNotNull(decodeBackup(text))
        assertEquals(listOf(usage), restored.days)
        assertEquals(config, restoredConfig(restored, config))
    }

    @Test
    fun `only a weaker backup needs the pin`() {
        val text = encodeBackup(Backup(config = config))
        assertFalse(importLoosens(text, config))
        assertTrue(importLoosens(text, config.copy(rules = listOf(rule, rule.copy(id = "two")))))
        assertFalse(importLoosens("not json", config))
    }

    @Test
    fun `rejects other files`() {
        assertNull(decodeBackup("{}"))
        assertNull(decodeBackup("not json"))
        assertNull(decodeBackup(encodeBackup(Backup(version = 2, config = config))))
    }

    @Test
    fun `importing twice does not double the focus log`() {
        val record = FocusRecord("2026-03-10", "Focus", 1_000, true)
        val twice = mergeFocusLogs(mergeFocusLogs(emptyList(), listOf(record, record)), listOf(record, record))
        assertEquals(listOf(record, record), twice)
    }
}
