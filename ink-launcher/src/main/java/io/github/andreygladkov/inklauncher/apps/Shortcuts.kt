package io.github.andreygladkov.inklauncher.apps

import android.app.ActivityOptions
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.LauncherApps.PinItemRequest
import android.content.pm.ShortcutInfo
import android.graphics.drawable.Drawable
import android.os.Process
import io.github.andreygladkov.inklauncher.home.AppKey

/** Shortcuts other apps pin to the home screen. The system lets only the default launcher see and start them. */
class Shortcuts(private val context: Context) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)

    /** Null for a request already answered, for a widget, and for another profile, whose apps the launcher does not show. */
    fun requested(intent: Intent): PinItemRequest? = launcherApps.getPinItemRequest(intent)
        ?.takeIf { it.isValid && it.requestType == PinItemRequest.REQUEST_TYPE_SHORTCUT && it.shortcutInfo?.userHandle == Process.myUserHandle() }

    fun icon(shortcut: ShortcutInfo): Drawable? = runCatching { launcherApps.getShortcutIconDrawable(shortcut, 0) }.getOrNull()

    fun appOf(shortcut: ShortcutInfo): AppKey {
        val activity = shortcut.activity ?: context.packageManager.getLaunchIntentForPackage(shortcut.`package`)?.component
        return AppKey(shortcut.`package`, activity?.className ?: shortcut.`package`)
    }

    fun launch(packageName: String, id: String): Boolean = attempt {
        launcherApps.startShortcut(packageName, id, null, ActivityOptions.makeCustomAnimation(context, 0, 0).toBundle(), Process.myUserHandle())
    }

    /** Unpins the shortcuts of [packageName] other than [ids], so the app no longer counts them as pinned. */
    fun keepOnly(packageName: String, ids: Set<String>): Boolean = attempt {
        launcherApps.pinShortcuts(packageName, ids.toList(), Process.myUserHandle())
    }

    private fun attempt(call: () -> Unit): Boolean = try {
        call()
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: IllegalStateException) {
        false
    } catch (_: SecurityException) {
        false
    }
}
