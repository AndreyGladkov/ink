package io.github.andreygladkov.inklauncher

import android.content.Context
import android.content.SharedPreferences
import io.github.andreygladkov.ink.inkPrefs

object LauncherPrefs {
    const val ICON_PACK = "icon_pack"
    const val LABELS = "labels_shown"
    const val ICON_FRAME = "icon_frame"
    const val DRIFTING_APPS = "drifting_apps"
    const val ON_PURPOSE_APPS = "on_purpose_apps"
    const val UNCOUNTED_APPS = "uncounted_apps"
    const val NOTIFICATION_BADGE = "notification_badge"
    const val OPEN_ONLY_MATCH = "open_only_match"
    const val SEARCH_AT_ONCE = "search_at_once"

    /** Stored rather than removing the key, so that a ROM's default pack does not come back once the user turned packs off. */
    const val NO_ICON_PACK = ""

    fun packInvertKey(packageName: String) = "icon_pack_invert_$packageName"

    fun iconPack(context: Context, prefs: SharedPreferences = context.inkPrefs()): String? =
        iconPack(prefs, context.getString(R.string.default_icon_pack))

    fun iconPack(prefs: SharedPreferences, default: String): String? =
        (prefs.getString(ICON_PACK, null) ?: default).ifEmpty { null }

    fun iconFrame(context: Context, prefs: SharedPreferences = context.inkPrefs()): Boolean =
        prefs.getBoolean(ICON_FRAME, context.resources.getBoolean(R.bool.default_icon_frame))
}
