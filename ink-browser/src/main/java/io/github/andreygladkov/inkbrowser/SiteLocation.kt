package io.github.andreygladkov.inkbrowser

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.core.net.toUri
import org.mozilla.geckoview.GeckoSession.PermissionDelegate
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission

/** Which sites may know where the phone is. The engine keeps the answers, and this is what is known of them since the app was started. */
class SiteLocation(private val context: Context, private val keep: (String, Int) -> Unit) {
    private val answers = mutableMapOf<String, Boolean>()
    private val awaitingAndroid = mutableListOf<(Boolean) -> Unit>()

    /** Null for a site that was never answered. */
    fun isAllowed(url: String): Boolean? = answers[originOf(url)]

    /** What the engine keeps of the site just opened. A page loaded right after a change still brings the answer before it, so one known already stands. */
    fun onSiteOpened(kept: List<ContentPermission>) = kept.filter { it.permission == GEOLOCATION && isAllowed(it.uri) == null }.forEach { remember(it.uri, it.value) }

    fun remember(url: String, value: Int) {
        when (value) {
            ContentPermission.VALUE_ALLOW -> answers[originOf(url)] = true
            ContentPermission.VALUE_DENY -> answers[originOf(url)] = false
            else -> answers -= originOf(url)
        }
    }

    fun change(url: String, isAllowed: Boolean, activity: Activity, onChanged: () -> Unit) {
        val change = { value: Int ->
            keep(url, value)
            remember(url, value)
            onChanged()
        }
        if (isAllowed) askAndroid(activity) { isGranted -> if (isGranted) change(ContentPermission.VALUE_ALLOW) } else change(ContentPermission.VALUE_DENY)
    }

    /** Android itself has to let the app know the place before any site can. It refuses at once a request made while its question is open, so there is only one. */
    fun askAndroid(activity: Activity?, onAnswer: (Boolean) -> Unit) {
        if (isGranted()) return answer(onAnswer)
        if (activity == null) return onAnswer(false)
        awaitingAndroid += onAnswer
        if (awaitingAndroid.size == 1) activity.requestPermissions(PERMISSIONS, REQUEST)
    }

    fun onAndroidAnswered() {
        val awaiting = awaitingAndroid.toList()
        awaitingAndroid.clear()
        if (awaiting.isNotEmpty()) answer { isGranted -> awaiting.forEach { it(isGranted) } }
    }

    fun isGranted() = PERMISSIONS.any { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    private fun answer(onAnswer: (Boolean) -> Unit) {
        val isGranted = isGranted()
        if (!isGranted) say(R.string.location_not_granted)
        else if (!context.getSystemService(LocationManager::class.java).isLocationEnabled) say(R.string.location_off)
        onAnswer(isGranted)
    }

    private fun say(@StringRes words: Int) = Toast.makeText(context, words, Toast.LENGTH_LONG).show()

    companion object {
        const val REQUEST = 3
        const val GEOLOCATION = PermissionDelegate.PERMISSION_GEOLOCATION
        private val PERMISSIONS = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

        fun isSameSite(one: String, other: String) = originOf(one) == originOf(other)

        private fun originOf(url: String) = url.toUri().let { "${it.scheme}://${it.authority}".lowercase() }
    }
}
