package io.github.andreygladkov.inklauncher

import android.app.Activity
import android.content.pm.LauncherApps.PinItemRequest
import android.content.pm.ShortcutInfo
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.core.graphics.drawable.toBitmap
import io.github.andreygladkov.ink.ui.InkWindow
import io.github.andreygladkov.inklauncher.apps.Shortcuts
import io.github.andreygladkov.inklauncher.home.AppTile
import io.github.andreygladkov.inklauncher.home.LayoutStore
import io.github.andreygladkov.inklauncher.home.PinnedShortcut
import io.github.andreygladkov.inklauncher.icons.CustomPictures
import io.github.andreygladkov.inklauncher.icons.InkIcons
import io.github.andreygladkov.inklauncher.ui.ActionSheet
import kotlin.math.roundToInt

/** Asks whether to add the shortcut an app wants on the home screen; the system opens it for the default launcher. */
class PinShortcutActivity : Activity() {
    private val shortcuts by lazy { Shortcuts(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val request = shortcuts.requested(intent) ?: return finish()
        val shortcut = request.shortcutInfo ?: return finish()
        val name = (shortcut.shortLabel ?: shortcut.longLabel ?: shortcut.id).toString()
        val icon = shortcuts.icon(shortcut)
        val sheet = ActionSheet(this, getString(R.string.pin_shortcut, name), ::finish).apply {
            if (icon != null) content(preview(icon))
            action(getString(R.string.add_to_home)) {
                add(request, shortcut, name, icon)
                finish()
            }
            action(getString(R.string.cancel), ::finish)
        }
        InkWindow.setContent(this, FrameLayout(this).apply { addView(sheet) })
    }

    private fun preview(icon: Drawable) = FrameLayout(this).apply {
        val size = (PREVIEW_DP * resources.displayMetrics.density).roundToInt()
        addView(ImageView(context).apply {
            setImageBitmap(InkIcons.picture(icon.toBitmap(size, size), size))
        }, FrameLayout.LayoutParams(size, size, Gravity.CENTER))
    }

    private fun add(request: PinItemRequest, shortcut: ShortcutInfo, name: String, icon: Drawable?) {
        if (!runCatching { request.accept() }.getOrDefault(false)) return
        val app = shortcuts.appOf(shortcut)
        LayoutStore(this).update { layout ->
            if (shortcut.id in layout.shortcuts()[app.packageName].orEmpty()) return@update layout
            val pinned = PinnedShortcut(shortcut.id, name, icon?.let { CustomPictures.save(this, it) })
            layout.placeFirstFree(AppTile(layout.nextId(), app, shortcut = pinned))
        }
    }

    private companion object {
        const val PREVIEW_DP = 64f
    }
}
