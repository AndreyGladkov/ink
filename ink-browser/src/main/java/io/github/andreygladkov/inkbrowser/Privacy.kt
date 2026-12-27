package io.github.andreygladkov.inkbrowser

import android.app.Activity
import android.os.Build
import android.view.WindowManager
import android.view.inputmethod.EditorInfo

/** What a text field adds to its options so that the keyboard learns nothing typed for a private page. */
fun privateIme(isPrivate: Boolean): Int = if (isPrivate) EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING else 0

/** Before Android 13 the picture in the list of recent apps can be left out only together with the reader's own screenshots. */
fun Activity.hideFromRecents(isHidden: Boolean) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) setRecentsScreenshotEnabled(!isHidden)
    else if (isHidden) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
}
