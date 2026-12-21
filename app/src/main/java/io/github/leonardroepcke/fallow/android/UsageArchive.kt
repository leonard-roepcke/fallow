package io.github.leonardroepcke.fallow.android

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import io.github.leonardroepcke.fallow.core.ArchiveSource
import io.github.leonardroepcke.fallow.core.ArchivedDay
import io.github.leonardroepcke.fallow.core.DayUsage
import kotlinx.serialization.json.Json

enum class Counter { SITE, SECTION, NOTIFICATION }

typealias DayCounters = Map<Counter, Map<String, Long>>

private const val createDays = "CREATE TABLE days (day TEXT PRIMARY KEY, usage TEXT NOT NULL, source TEXT NOT NULL)"
private const val createCounters =
    "CREATE TABLE counters (day TEXT NOT NULL, kind TEXT NOT NULL, name TEXT NOT NULL, " +
        "amount INTEGER NOT NULL, PRIMARY KEY (day, kind, name))"
private const val insertCounter = "INSERT OR IGNORE INTO counters (day, kind, name, amount) VALUES (?, ?, ?, 0)"
private const val addToCounter = "UPDATE counters SET amount = amount + ? WHERE day = ? AND kind = ? AND name = ?"
private const val raiseCounter = "UPDATE counters SET amount = MAX(amount, ?) WHERE day = ? AND kind = ? AND name = ?"

private val archiveJson = Json { ignoreUnknownKeys = true }

class UsageArchive private constructor(context: Context) : SQLiteOpenHelper(context, "usage.db", null, 1) {
    override fun onCreate(database: SQLiteDatabase) {
        database.execSQL(createDays)
        database.execSQL(createCounters)
    }

    override fun onUpgrade(database: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun find(day: String): ArchivedDay? = days(day, day).firstOrNull()

    fun days(from: String, to: String): List<ArchivedDay> =
        readableDatabase.rawQuery(
            "SELECT usage, source FROM days WHERE day BETWEEN ? AND ? ORDER BY day",
            arrayOf(from, to),
        ).use { cursor -> cursor.rows { archivedDay(it.getString(0), it.getString(1)) }.filterNotNull() }

    fun save(archived: ArchivedDay) {
        val values = ContentValues().apply {
            put("day", archived.usage.day)
            put("usage", archiveJson.encodeToString(DayUsage.serializer(), archived.usage))
            put("source", archived.source.name)
        }
        writableDatabase.insertWithOnConflict("days", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun counters(from: String, to: String): Map<String, DayCounters> {
        val rows = readableDatabase.rawQuery(
            "SELECT day, kind, name, amount FROM counters WHERE day BETWEEN ? AND ?",
            arrayOf(from, to),
        ).use { cursor ->
            cursor.rows { CounterRow(it.getString(0), it.getString(1), it.getString(2), it.getLong(3)) }
        }
        return rows.groupBy { it.day }.mapValues { (_, ofDay) -> dayCounters(ofDay) }
    }

    fun add(day: String, kind: Counter, name: String, amount: Long) = write(addToCounter, day, kind, name, amount)

    fun raise(day: String, kind: Counter, name: String, amount: Long) = write(raiseCounter, day, kind, name, amount)

    fun transaction(block: () -> Unit) {
        val database = writableDatabase
        database.beginTransaction()
        try {
            block()
            database.setTransactionSuccessful()
        } finally {
            database.endTransaction()
        }
    }

    private fun write(update: String, day: String, kind: Counter, name: String, amount: Long) = transaction {
        writableDatabase.execSQL(insertCounter, arrayOf<Any>(day, kind.name, name))
        writableDatabase.execSQL(update, arrayOf<Any>(amount, day, kind.name, name))
    }

    companion object {
        @Volatile
        private var shared: UsageArchive? = null

        fun of(context: Context): UsageArchive = shared ?: synchronized(this) {
            shared ?: UsageArchive(context.applicationContext).also { shared = it }
        }
    }
}

private data class CounterRow(val day: String, val kind: String, val name: String, val amount: Long)

private fun dayCounters(rows: List<CounterRow>): DayCounters = Counter.entries.associateWith { kind ->
    rows.filter { it.kind == kind.name }.associate { it.name to it.amount }
}

private fun archivedDay(usage: String, source: String): ArchivedDay? = runCatching {
    ArchivedDay(archiveJson.decodeFromString(DayUsage.serializer(), usage), ArchiveSource.valueOf(source))
}.getOrNull()

private fun <Row> Cursor.rows(read: (Cursor) -> Row): List<Row> =
    generateSequence { if (moveToNext()) read(this) to true else null }.map { it.first }.toList()
