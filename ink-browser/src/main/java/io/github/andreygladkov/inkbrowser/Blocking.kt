package io.github.andreygladkov.inkbrowser

import androidx.annotation.StringRes
import org.mozilla.geckoview.ContentBlocking.AntiTracking

/** What of the sites is not loaded: [categories] by the engine's own lists, and with [hasAdBlocker] the rest by uBlock Origin. */
enum class Blocking(@StringRes val title: Int, @StringRes val hint: Int, val categories: Int, val hasAdBlocker: Boolean) {
    NOTHING(R.string.blocking_nothing, R.string.blocking_nothing_hint, AntiTracking.NONE, false),
    TRACKERS(R.string.blocking_trackers, R.string.blocking_trackers_hint, Categories.TRACKERS, false),
    ADS(R.string.blocking_ads, R.string.blocking_ads_hint, Categories.TRACKERS, true);

    private object Categories {
        /** Social networks are left out, as signing in with one of them would stop working. */
        const val TRACKERS = AntiTracking.AD or AntiTracking.ANALYTIC or AntiTracking.CRYPTOMINING or AntiTracking.FINGERPRINTING
    }
}
