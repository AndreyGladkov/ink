package io.github.andreygladkov.inklauncher

import android.app.ActivityOptions
import android.os.Build
import android.os.Bundle

/**
 * Since Android 14 a pending intent sent by the visible launcher may start another app's activity only when the
 * launcher lends it its own right to start activities. Without it the system drops the start and tells nobody.
 */
object StartRight {
    fun lent(): Bundle? = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA -> ActivityOptions.makeBasic()
            .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_ALWAYS).toBundle()
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> @Suppress("DEPRECATION") ActivityOptions.makeBasic()
            .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle()
        else -> null
    }
}
