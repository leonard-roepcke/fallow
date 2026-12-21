package io.github.leonardroepcke.fallow.android

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import io.github.leonardroepcke.fallow.FallowApplication
import io.github.leonardroepcke.fallow.core.runCommand
import kotlinx.coroutines.runBlocking

class CommandProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val fallow = context?.applicationContext as? FallowApplication ?: return null
        fallow.enforceCallingPermission(PERMISSION, null)
        if (method != "run") return null
        val lines = runBlocking {
            fallow.hub.reload()
            runCommand(fallow.hub, arg.orEmpty())
        }
        return Bundle().apply { putStringArray("lines", lines.toTypedArray()) }
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0

    private companion object {
        const val PERMISSION = "io.github.leonardroepcke.fallow.permission.COMMANDS"
    }
}
