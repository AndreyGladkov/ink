package io.github.andreygladkov.inkbrowser.places

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class Place(val url: String, val title: String, val visitedAt: Long)

/** Pages that were visited or bookmarked, each kept once; one that is neither any more is forgotten. */
class Places(context: Context, name: String? = "places.db") {
    private val db = object : SQLiteOpenHelper(context, name, null, 1) {
        override fun onCreate(db: SQLiteDatabase) =
            db.execSQL("CREATE TABLE places (url TEXT PRIMARY KEY, title TEXT NOT NULL DEFAULT '', visited INTEGER NOT NULL DEFAULT 0, bookmarked INTEGER NOT NULL DEFAULT 0)")

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    }

    fun visit(url: String, at: Long) {
        if (url.length > MAX_URL) return
        put(url, "visited", at)
        db.writableDatabase.execSQL("UPDATE places SET visited = 0 WHERE visited > 0 AND url NOT IN (SELECT url FROM places ORDER BY visited DESC LIMIT $MAX_HISTORY)")
        forgetUnused()
    }

    fun name(url: String, title: String) {
        db.writableDatabase.update("places", ContentValues().apply { put("title", title.take(MAX_TITLE)) }, "url = ?", arrayOf(url))
    }

    fun bookmark(url: String, title: String, at: Long) {
        if (url.length > MAX_URL) return
        put(url, "bookmarked", at)
        if (title.isNotBlank()) name(url, title)
    }

    fun removeBookmark(url: String) = clear("bookmarked", url)

    fun removeVisit(url: String) = clear("visited", url)

    fun clearHistory() = clear("visited", null)

    fun isBookmarked(url: String): Boolean =
        db.readableDatabase.rawQuery("SELECT 1 FROM places WHERE url = ? AND bookmarked > 0", arrayOf(url)).use { it.moveToFirst() }

    fun bookmarks(): List<Place> = select("bookmarked")

    fun history(): List<Place> = select("visited")

    fun close() = db.close()

    private fun put(url: String, column: String, at: Long) =
        db.writableDatabase.execSQL("INSERT INTO places (url, $column) VALUES (?, ?) ON CONFLICT(url) DO UPDATE SET $column = excluded.$column", arrayOf<Any>(url, at))

    private fun clear(column: String, url: String?) {
        db.writableDatabase.update("places", ContentValues().apply { put(column, 0) }, url?.let { "url = ?" }, url?.let { arrayOf(it) })
        forgetUnused()
    }

    private fun forgetUnused() {
        db.writableDatabase.delete("places", "visited = 0 AND bookmarked = 0", null)
    }

    private fun select(column: String): List<Place> =
        db.readableDatabase.rawQuery("SELECT url, substr(title, 1, $MAX_TITLE), visited FROM places WHERE $column > 0 AND length(url) <= $MAX_URL ORDER BY $column DESC, rowid DESC", null).use { rows ->
            buildList { while (rows.moveToNext()) add(Place(rows.getString(0), rows.getString(1), rows.getLong(2))) }
        }

    private companion object {
        const val MAX_HISTORY = 1000

        /** A row over two megabytes cannot be read back from the database at all, and a site may call itself anything. */
        const val MAX_TITLE = 500
        const val MAX_URL = 100_000
    }
}
