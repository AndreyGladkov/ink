package io.github.andreygladkov.ink.shared

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.os.UserManager
import androidx.core.content.edit
import io.github.andreygladkov.ink.eink.A9Panel
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.haptics.HapticChannel
import io.github.andreygladkov.ink.haptics.HapticStrength
import io.github.andreygladkov.ink.inkPrefs
import io.github.andreygladkov.ink.lockSafeStorage
import io.github.andreygladkov.ink.ui.InkPagedList
import io.github.andreygladkov.ink.ui.InkTabBar

/**
 * The settings of the «Общие» and «A9» tabs, kept alike in every installed ink app. Each setting is stamped with the
 * time it was last changed; a change is sent to the other apps, which take a setting when its stamp is newer than
 * their own. An app opened for the first time takes the newest of each from the others once.
 */
object SharedSettings {
    const val ACTION = "io.github.andreygladkov.ink.SHARED_SETTINGS"
    const val METHOD_GET = "get"
    private const val STAMP = "shared_settings_changed_at:"
    private const val PULLED = "shared_settings_pulled"
    internal const val INK_PACKAGES = "io.github.andreygladkov."

    private class Kind<T : Any>(
        val read: (SharedPreferences, String, T) -> T,
        val write: (SharedPreferences.Editor, String, T) -> Unit,
        val get: (Bundle, String) -> T?,
        val put: (Bundle, String, T) -> Unit,
    )

    private val FLOAT = Kind<Float>({ p, k, d -> p.getFloat(k, d) }, { e, k, v -> e.putFloat(k, v) }, { b, k -> b.getFloat(k, Float.NaN) }, Bundle::putFloat)
    private val INT = Kind<Int>({ p, k, d -> p.getInt(k, d) }, { e, k, v -> e.putInt(k, v) }, { b, k -> b.getInt(k, Int.MIN_VALUE) }, Bundle::putInt)
    private val BOOLEAN = Kind<Boolean>({ p, k, d -> p.getBoolean(k, d) }, { e, k, v -> e.putBoolean(k, v) },
        { b, k -> if (b.containsKey(k)) b.getBoolean(k) else null }, Bundle::putBoolean)

    private class Taken(val changesValue: Boolean, val write: SharedPreferences.Editor.() -> Unit)

    private class Setting<T : Any>(val key: String, private val kind: Kind<T>, private val allowed: Collection<T>, private val default: T) {
        val stampKey = STAMP + key

        fun read(prefs: SharedPreferences): T = kind.read(prefs, key, default)

        fun stamp(prefs: SharedPreferences) = prefs.getLong(stampKey, 0)

        fun send(prefs: SharedPreferences, to: Bundle) {
            kind.put(to, key, read(prefs))
            to.putLong(stampKey, stamp(prefs))
        }

        /** A stamp from the future is read as now, so a wrong one cannot hold back every later change. */
        fun take(from: Bundle, prefs: SharedPreferences, now: Long): Taken? {
            val value = kind.get(from, key)?.takeIf { it in allowed } ?: return null
            val stamp = minOf(from.getLong(stampKey, 0), now)
            if (stamp <= stamp(prefs)) return null
            return Taken(value != read(prefs)) {
                kind.write(this, key, value)
                putLong(stampKey, stamp)
            }
        }
    }

    private val settings = listOf(
        Setting(InkStyle.PREF_TEXT_SIZE_SP, FLOAT, InkStyle.TEXT_SIZES_SP, InkStyle.DEFAULT_TEXT_SIZE_SP),
        Setting(InkStyle.PREF_CORNER_RADIUS_DP, FLOAT, InkStyle.CORNER_RADII_DP, InkStyle.DEFAULT_CORNER_RADIUS_DP),
        Setting(InkStyle.PREF_WEIGHT, INT, InkStyle.WEIGHTS, InkStyle.DEFAULT_WEIGHT),
        Setting(HapticChannel.BUTTONS.prefKey, INT, (HapticStrength.OFF..HapticStrength.MAX).toList(), HapticStrength.DEFAULT),
        Setting(A9Panel.PREF_CLEAR_EVERY_PAGES, INT, A9Panel.PAGE_INTERVALS, 0),
        Setting(InkStyle.PREF_INVERTED, BOOLEAN, listOf(true, false), false),
        Setting(InkPagedList.PREF_SCROLL, BOOLEAN, listOf(true, false), false),
        Setting(InkTabBar.PREF_LABELS, BOOLEAN, listOf(true, false), InkTabBar.LABELS_BY_DEFAULT),
        Setting(InkTabBar.PREF_CHOSEN_NAME, BOOLEAN, listOf(true, false), InkTabBar.CHOSEN_NAME_BY_DEFAULT),
        Setting(InkPagedList.PREF_NUMBER_ICON, BOOLEAN, listOf(true, false), true),
    )

    /** What a screen takes from the shared settings when it is built; a screen built with another look is out of date. */
    fun look(context: Context): List<Any> = context.inkPrefs().let { prefs ->
        listOf(InkStyle.from(prefs), prefs.getBoolean(InkPagedList.PREF_SCROLL, false), prefs.getBoolean(InkTabBar.PREF_LABELS, InkTabBar.LABELS_BY_DEFAULT),
            prefs.getBoolean(InkTabBar.PREF_CHOSEN_NAME, InkTabBar.CHOSEN_NAME_BY_DEFAULT),
            prefs.getBoolean(InkPagedList.PREF_NUMBER_ICON, true))
    }

    /** Saves a change to shared settings and sends the settings it changed to the other ink apps. */
    fun edit(context: Context, change: SharedPreferences.Editor.() -> Unit) {
        val prefs = context.inkPrefs()
        val before = settings.map { it.read(prefs) }
        prefs.edit(commit = true, action = change)
        val changed = settings.filterIndexed { i, setting -> setting.read(prefs) != before[i] }
        if (changed.isEmpty()) return
        val now = System.currentTimeMillis()
        val stamp = maxOf(now, changed.maxOf { minOf(it.stamp(prefs), now) } + 1)
        prefs.edit(commit = true) { changed.forEach { putLong(it.stampKey, stamp) } }
        val sent = Bundle().also { bundle -> changed.forEach { it.send(prefs, bundle) } }
        @Suppress("DEPRECATION")
        context.packageManager.queryBroadcastReceivers(Intent(ACTION), 0).map { it.activityInfo.packageName }.distinct()
            .filter { isOtherInkApp(context, it) }
            .forEach { context.sendBroadcast(Intent(ACTION).setPackage(it).addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES).putExtras(sent)) }
        redrawWidgets(context)
    }

    /** Every shared setting with its stamp; one never changed has stamp 0, so no app takes its default. */
    fun snapshot(context: Context): Bundle {
        val prefs = context.inkPrefs()
        return Bundle().also { bundle -> settings.forEach { it.send(prefs, bundle) } }
    }

    /**
     * Takes each setting in [sent] that is newer than this app's and one of its choices, and says whether any value
     * changed. What another app sent may be malformed, so a bundle that cannot be read is taken as nothing.
     */
    fun adopt(context: Context, sent: () -> Bundle?): Boolean {
        if (!isUnlocked(context)) return false
        val prefs = context.inkPrefs()
        val now = System.currentTimeMillis()
        val taken = runCatching { sent()?.let { bundle -> settings.mapNotNull { it.take(bundle, prefs, now) } } }.getOrNull().orEmpty()
        if (taken.isEmpty()) return false
        prefs.edit(commit = true) { taken.forEach { it.write(this) } }
        val changed = taken.any { it.changesValue }
        if (changed) redrawWidgets(context)
        return changed
    }

    /**
     * Asks the other ink apps for their settings the first time this app runs. It starts their processes, so it is
     * asked again only when none of them answered.
     */
    fun pullOnce(context: Context): Boolean {
        if (!isUnlocked(context)) return false
        val prefs = context.inkPrefs()
        if (prefs.getBoolean(PULLED, false)) return false
        @Suppress("DEPRECATION")
        val authorities = context.packageManager.queryIntentContentProviders(Intent(ACTION), 0)
            .mapNotNull { it.providerInfo }
            .filter { isOtherInkApp(context, it.packageName) }
            .map { it.authority }
        val answers = authorities.mapNotNull { runCatching { context.contentResolver.call(it, METHOD_GET, null, null) }.getOrNull() }
        if (authorities.isNotEmpty() && answers.isEmpty()) return false
        val changed = answers.map { answer -> adopt(context) { answer } }.any { it }
        prefs.edit(commit = true) { putBoolean(PULLED, true) }
        return changed
    }

    /** Asks this app's home-screen widgets to draw again, since they read the look only when drawn. */
    private fun redrawWidgets(context: Context) {
        val manager = context.getSystemService(AppWidgetManager::class.java) ?: return
        @Suppress("DEPRECATION")
        val widgets = context.packageManager.queryBroadcastReceivers(Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE).setPackage(context.packageName), 0)
        widgets.map { ComponentName(it.activityInfo.packageName, it.activityInfo.name) }.forEach { provider ->
            val ids = manager.getAppWidgetIds(provider)
            if (ids.isNotEmpty()) {
                context.sendBroadcast(Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE).setComponent(provider).putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids))
            }
        }
    }

    /** Before the first unlock the preferences at hand are the throwaway device-protected copy, see [lockSafeStorage]. */
    private fun isUnlocked(context: Context) = context.getSystemService(UserManager::class.java).isUserUnlocked

    private fun isOtherInkApp(context: Context, packageName: String) = packageName.startsWith(INK_PACKAGES) && packageName != context.packageName
}
