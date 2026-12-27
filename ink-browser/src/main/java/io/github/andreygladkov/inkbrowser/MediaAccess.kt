package io.github.andreygladkov.inkbrowser

import android.app.Activity
import android.content.Context
import android.widget.Toast

/** Android's own leave to use the camera and the microphone, which a site needs besides the reader's. */
class MediaAccess(private val context: Context, private val android: AndroidPermissions) {
    fun ask(activity: Activity?, permissions: List<String>, onAnswer: (Boolean) -> Unit) {
        val areGranted = { permissions.all(android::isGranted) }
        if (areGranted()) return onAnswer(true)
        if (activity == null) return onAnswer(false)
        android.request(activity, permissions) {
            if (!areGranted()) Toast.makeText(context, R.string.media_not_granted, Toast.LENGTH_LONG).show()
            onAnswer(areGranted())
        }
    }
}
