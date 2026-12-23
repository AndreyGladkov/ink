package io.github.andreygladkov.inkgallery

import android.app.AppOpsManager
import android.content.Context
import android.os.Process
import org.robolectric.Shadows.shadowOf

fun allowManagingMedia(context: Context, isAllowed: Boolean) {
    val mode = if (isAllowed) AppOpsManager.MODE_ALLOWED else AppOpsManager.MODE_ERRORED
    shadowOf(context.getSystemService(AppOpsManager::class.java)).setMode("android:manage_media", Process.myUid(), context.packageName, mode)
}
