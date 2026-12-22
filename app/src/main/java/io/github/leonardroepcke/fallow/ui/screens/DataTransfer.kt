package io.github.leonardroepcke.fallow.ui.screens

import android.content.ActivityNotFoundException
import android.content.ContentResolver
import android.net.Uri
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import io.github.leonardroepcke.fallow.core.importLoosens
import io.github.leonardroepcke.fallow.core.logicalDay
import io.github.leonardroepcke.fallow.ui.LocalHub
import io.github.leonardroepcke.fallow.ui.LocalToaster
import io.github.leonardroepcke.fallow.ui.kit.Button
import io.github.leonardroepcke.fallow.ui.kit.ButtonKind
import io.github.leonardroepcke.fallow.ui.kit.Card
import io.github.leonardroepcke.fallow.ui.kit.Divider
import io.github.leonardroepcke.fallow.ui.kit.SectionHeading
import io.github.leonardroepcke.fallow.ui.kit.Sheet
import io.github.leonardroepcke.fallow.ui.kit.Text
import io.github.leonardroepcke.fallow.ui.kit.palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

private suspend fun writeText(resolver: ContentResolver, uri: Uri, text: String): Boolean =
    withContext(Dispatchers.IO) {
        try {
            val stream = resolver.openOutputStream(uri, "wt")
            stream?.bufferedWriter()?.use { it.write(text) }
            stream != null
        } catch (_: IOException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

private suspend fun readText(resolver: ContentResolver, uri: Uri): String? = withContext(Dispatchers.IO) {
    try {
        resolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    }
}

@Composable
private fun rememberExport(mimeType: String, export: suspend () -> String): (String) -> Unit {
    val scope = rememberCoroutineScope()
    val toaster = LocalToaster.current
    val resolver = LocalContext.current.contentResolver
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mimeType)) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val written = writeText(resolver, uri, export())
            toaster.show(if (written) "File saved." else "The file could not be saved. Choose another place.")
        }
    }
    return { name -> openPicker(launcher, name, toaster::show) }
}

private fun <Input> openPicker(
    launcher: ManagedActivityResultLauncher<Input, *>,
    input: Input,
    show: (String) -> Unit,
) {
    try {
        launcher.launch(input)
    } catch (_: ActivityNotFoundException) {
        show("This phone has no app to choose files.")
    }
}

@Composable
fun DataRows(changes: Changes) {
    val hub = LocalHub.current
    val toaster = LocalToaster.current
    val scope = rememberCoroutineScope()
    val resolver = LocalContext.current.contentResolver
    var imported by remember { mutableStateOf<String?>(null) }
    val exportBackup = rememberExport("application/json", hub::exportBackup)
    val exportCsv = rememberExport("text/csv", hub::exportCsv)
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            imported = readText(resolver, uri)
            if (imported == null) toaster.show("The file could not be read.")
        }
    }
    val day = { logicalDay(hub.now(), 0) }
    Stacked {
        SectionHeading("Data")
        Card {
            LinkRow(
                "Export a backup",
                "Rules, settings and history in one file."
            ) { exportBackup("fallow-${day()}.json") }
            Divider()
            LinkRow("Import a backup", "Replaces rules and settings.") {
                openPicker(import, arrayOf("application/json", "text/*", "application/octet-stream"), toaster::show)
            }
            Divider()
            LinkRow(
                "Export usage as CSV",
                "Time per app and day, for a spreadsheet."
            ) { exportCsv("fallow-${day()}.csv") }
        }
    }
    ImportSheet(imported != null, { imported = null }) {
        val text = imported.orEmpty()
        imported = null
        changes.guardedIf(importLoosens(text, hub.config.value)) {
            scope.launch { changes.report(hub.importBackup(text), "Backup imported.") }
        }
    }
}

@Composable
private fun ImportSheet(visible: Boolean, onDismiss: () -> Unit, onImport: () -> Unit) {
    Sheet(visible, "Replace your settings?", onDismiss) {
        Text(
            "Your current rules, groups and settings are replaced by the ones in the file. " +
                "Usage history is only added for days this phone does not know.",
            color = palette.muted,
        )
        Button("Import", onImport, Modifier.fillMaxWidth(), kind = ButtonKind.DANGER)
        Button("Cancel", onDismiss, Modifier.fillMaxWidth(), kind = ButtonKind.GHOST)
    }
}
