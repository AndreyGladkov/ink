package io.github.andreygladkov.inklauncher.screentime

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import io.github.andreygladkov.ink.inkPrefs
import io.github.andreygladkov.inklauncher.LauncherPrefs

/** Lets InkLine OS pause endless scrolling in the apps the user marked as drifting. */
class DriftingAppsProvider : ContentProvider() {
    override fun onCreate() = true

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor {
        val context = requireContext()
        return MatrixCursor(arrayOf(COLUMN_PACKAGE)).apply {
            context.inkPrefs().getStringSet(LauncherPrefs.DRIFTING_APPS, null).orEmpty().sorted().forEach { addRow(arrayOf(it)) }
            setNotificationUri(context.contentResolver, uri(context))
        }
    }

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = throw UnsupportedOperationException()

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = throw UnsupportedOperationException()

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException()

    companion object {
        const val COLUMN_PACKAGE = "package"

        fun uri(context: Context): Uri = Uri.parse("content://${context.packageName}.drifting/apps")
    }
}
