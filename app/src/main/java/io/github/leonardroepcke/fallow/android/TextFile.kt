package io.github.leonardroepcke.fallow.android

import java.io.File
import java.io.FileOutputStream

class TextFile(folder: File, name: String) {
    private val current = File(folder, name)
    private val backup = File(folder, "$name.bak")
    private val draft = File(folder, "$name.tmp")

    fun <Value : Any> read(decode: (String) -> Value?): Value? {
        val value = readOne(current, decode)
        if (value != null) return value
        current.delete()
        return readOne(backup, decode)
    }

    fun write(text: String) {
        FileOutputStream(draft).use { stream ->
            stream.write(text.toByteArray())
            stream.fd.sync()
        }
        if (current.exists()) current.renameTo(backup)
        draft.renameTo(current)
    }

    private fun <Value : Any> readOne(file: File, decode: (String) -> Value?): Value? =
        runCatching { decode(file.readText()) }.getOrNull()
}
