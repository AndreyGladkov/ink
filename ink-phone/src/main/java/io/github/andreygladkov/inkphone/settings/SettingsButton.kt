package io.github.andreygladkov.inkphone.settings

import android.app.Activity
import android.content.Intent
import io.github.andreygladkov.ink.ui.InkPagedList
import io.github.andreygladkov.inkphone.R
import io.github.andreygladkov.ink.R as InkR

fun InkPagedList.opensSettings(activity: Activity) = setPageNumberAction(InkR.drawable.ic_settings, activity.getString(R.string.settings)) {
    activity.startActivity(Intent(activity, SettingsActivity::class.java))
}
