package io.github.leonardroepcke.fallow.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class Backup(
    val version: Int = 1,
    val config: Config,
    val focusLog: List<FocusRecord> = emptyList(),
    val days: List<DayUsage> = emptyList(),
)

private val backupJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    prettyPrint = true
}

private fun withPin(config: Config, pinHash: String?): Config =
    config.copy(strictMode = config.strictMode.copy(pinHash = pinHash))

fun encodeBackup(backup: Backup): String =
    backupJson.encodeToString(backup.copy(config = withPin(backup.config, null)))

fun decodeBackup(text: String): Backup? =
    runCatching { backupJson.decodeFromString<Backup>(text) }.getOrNull()?.takeIf { it.version == 1 }

fun restoredConfig(backup: Backup, current: Config): Config = withPin(backup.config, current.strictMode.pinHash)

fun importLoosens(text: String, current: Config): Boolean =
    decodeBackup(text)?.let { isLoosening(current, restoredConfig(it, current)) } ?: false

fun mergeFocusLogs(current: List<FocusRecord>, imported: List<FocusRecord>): List<FocusRecord> {
    val knownDays = current.map { it.day }.toSet()
    return (imported.filter { it.day !in knownDays } + current).sortedBy { it.day }
}
