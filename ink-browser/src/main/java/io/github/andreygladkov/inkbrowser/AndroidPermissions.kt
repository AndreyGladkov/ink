package io.github.andreygladkov.inkbrowser

import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager

/** All that is asked of Android itself. It refuses at once a request made while its question is open, so each waits for the one before. */
class AndroidPermissions(private val context: Context) {
    private class Request(val permissions: List<String>, val onAnswered: () -> Unit)

    private val waiting = ArrayDeque<Request>()
    private var isAnswering = false

    fun isGranted(permission: String) = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    fun request(activity: Activity, permissions: List<String>, onAnswered: () -> Unit) {
        waiting += Request(permissions, onAnswered)
        if (waiting.size == 1 && !isAnswering) ask(activity)
    }

    /** Without an [activity] nothing more can be asked, and all who wait go by what is granted already. */
    fun onAnswered(activity: Activity?) {
        if (waiting.isEmpty()) return
        isAnswering = true
        do waiting.removeFirst().onAnswered() while (waiting.isNotEmpty() && (activity == null || waiting.first().permissions.all(::isGranted)))
        isAnswering = false
        if (waiting.isNotEmpty() && activity != null) ask(activity)
    }

    private fun ask(activity: Activity) = activity.requestPermissions(waiting.first().permissions.toTypedArray(), REQUEST)

    companion object {
        const val REQUEST = 3
    }
}
