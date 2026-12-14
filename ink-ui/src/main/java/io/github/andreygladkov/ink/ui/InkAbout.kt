package io.github.andreygladkov.ink.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.core.net.toUri
import io.github.andreygladkov.ink.R
import io.github.andreygladkov.ink.eink.InkStyle
import kotlin.math.roundToInt

/** An app's version, its own notes and the licenses of what it is built from. */
object InkAbout {
    const val APACHE = "Apache-2.0.txt"
    private const val GPL = "GPL-3.0.txt"
    private const val OFL = "OFL-1.1.txt"
    private const val NOTE_GAP_DP = 8f
    private const val SOURCE_URL = "https://github.com/AndreyGladkov/ink"

    /** [ownComponents] are the components only this app uses, listed before the ones every ink app has. */
    fun addTo(items: InkPagedItems, activity: Activity, notes: List<String>, ownComponents: InkPagedItems.() -> Unit) = with(items) {
        item {
            InkTextView(activity).apply {
                text = activity.applicationInfo.loadLabel(activity.packageManager)
                textScale = InkStyle.TITLE_SCALE
                isBold = true
            }
        }
        item { InkTextView(activity).apply { text = activity.getString(R.string.about_version, activity.packageManager.getPackageInfo(activity.packageName, 0).versionName) } }
        val gap = (NOTE_GAP_DP * activity.resources.displayMetrics.density).roundToInt()
        notes.forEach { note ->
            item {
                InkTextView(activity).apply {
                    text = note
                    setPadding(0, gap, 0, 0)
                }
            }
        }
        license(this, activity, activity.getString(R.string.about_gpl), GPL)
        link(this, activity, activity.getString(R.string.about_source), SOURCE_URL)
        section(activity.getString(R.string.about_components))
        ownComponents()
        license(this, activity, activity.getString(R.string.about_noto), OFL)
        license(this, activity, activity.getString(R.string.about_material), APACHE)
    }

    fun license(items: InkPagedItems, activity: Activity, label: String, asset: String) =
        component(items, activity, label) { activity.startActivity(InkLicenseActivity.intent(activity, asset)) }

    fun link(items: InkPagedItems, activity: Activity, label: String, url: String) = component(items, activity, label) {
        try {
            activity.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
        } catch (_: ActivityNotFoundException) {
        }
    }

    private fun component(items: InkPagedItems, activity: Activity, label: String, onClick: () -> Unit) = items.item {
        InkSettings.rowButton(activity, label, onClick).apply { textScale = InkStyle.SECONDARY_SCALE }
    }
}
