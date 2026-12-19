package io.github.andreygladkov.inkphone.settings

import android.app.Activity
import android.content.Intent
import android.view.View
import io.github.andreygladkov.ink.ui.InkPagedList
import io.github.andreygladkov.inkphone.R
import io.github.andreygladkov.ink.R as InkR

fun InkPagedList.opensSettings(activity: Activity) = setPageNumberAction(InkR.drawable.ic_settings, activity.getString(R.string.settings)) {
    activity.startActivity(Intent(activity, SettingsActivity::class.java))
}

/** The page row of a screen with no list, so settings stay where every other tab has them. */
fun settingsRow(activity: Activity): View = checkNotNull(InkPagedList(activity).apply { opensSettings(activity) }.detachFooter())
