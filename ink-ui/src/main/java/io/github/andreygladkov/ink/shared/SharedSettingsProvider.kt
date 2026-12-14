package io.github.andreygladkov.ink.shared

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import kotlin.concurrent.thread

/**
 * Hands this app's shared settings to the other ink apps. It is exported with no permission: the apps are signed
 * with different keys, so a signature permission cannot admit them alone, and all it gives is how screens look.
 * Created when the app's process starts, it is also where the one-time pull from the other apps begins.
 */
class SharedSettingsProvider : ContentProvider() {
    override fun onCreate(): Boolean {
        val app = context?.applicationContext as? Application ?: return true
        ResumedActivity.track(app)
        thread(name = "shared-settings-pull") { if (SharedSettings.pullOnce(app)) ResumedActivity.recreate() }
        return true
    }

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? =
        if (method == SharedSettings.METHOD_GET) context?.let(SharedSettings::snapshot) else null

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
