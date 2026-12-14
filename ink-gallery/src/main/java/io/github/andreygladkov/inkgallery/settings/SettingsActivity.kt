package io.github.andreygladkov.inkgallery.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import android.view.View
import androidx.annotation.RequiresApi
import io.github.andreygladkov.ink.ui.InkChoiceRow
import io.github.andreygladkov.ink.ui.InkPagedItems
import io.github.andreygladkov.ink.ui.InkSettings
import io.github.andreygladkov.ink.ui.InkSettingsActivity
import io.github.andreygladkov.inkgallery.GalleryPrefs
import io.github.andreygladkov.inkgallery.R
import io.github.andreygladkov.inkgallery.viewer.ClearMode
import io.github.andreygladkov.inkgallery.viewer.PhotoDither
import io.github.andreygladkov.ink.R as InkR

class SettingsActivity : InkSettingsActivity() {
    override val appTab = AppTab(R.string.settings_tab_gallery, R.drawable.ic_tab_photos) {
        val activity = this@SettingsActivity
        section(getString(R.string.settings_viewer))
        item { InkSettings.onOff(activity, R.string.settings_rotate_landscape, GalleryPrefs.rotatesLandscape(activity)) { GalleryPrefs.setRotatesLandscape(activity, it) } }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) addDeletion()
    }

    override fun outsideState() = canManageMedia()

    override fun a9Rows(): List<() -> View> = listOf(
        { InkSettings.onOff(this, R.string.settings_clear_for_photos, ClearMode.isWanted(this)) { ClearMode.setWanted(this, it) } },
        {
            val options = listOf(PhotoDither.AUTO to getString(R.string.dither_auto), PhotoDither.ON to getString(InkR.string.on), PhotoDither.OFF to getString(InkR.string.off))
            InkChoiceRow(this, getString(R.string.settings_photo_dither), options, PhotoDither.of(this)) { PhotoDither.choose(this, it) }
        },
    )

    override fun aboutNotes() = listOf(getString(R.string.about_license), getString(R.string.about_privacy))

    /** With the "manage media" right the system deletes a photo without asking again in its own dialog. */
    @RequiresApi(Build.VERSION_CODES.S)
    private fun InkPagedItems.addDeletion() {
        val activity = this@SettingsActivity
        section(getString(R.string.settings_deletion))
        item { InkSettings.hint(activity, getString(if (canManageMedia()) R.string.manage_media_granted else R.string.manage_media_hint)) }
        item {
            InkSettings.rowButton(activity, getString(R.string.manage_media_open)) {
                startActivity(Intent(Settings.ACTION_REQUEST_MANAGE_MEDIA, Uri.fromParts("package", packageName, null)))
            }
        }
    }

    private fun canManageMedia() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && MediaStore.canManageMedia(this)

    companion object {
        fun intent(context: Context) = Intent(context, SettingsActivity::class.java)
    }
}
