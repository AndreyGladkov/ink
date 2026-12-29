package io.github.andreygladkov.inkchats

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Looper
import android.view.View
import androidx.core.graphics.createBitmap
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.pixels
import io.github.andreygladkov.ink.ui.InkPagedList
import org.robolectric.Shadows.shadowOf
import java.time.Duration
import kotlin.test.assertTrue

/** Draws the screen as its window has laid it out; a paged list stays blank until it has made its page for that size. */
fun drawn(root: View): Bitmap {
    root.requestLayout()
    repeat(3) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100)) }
    return createBitmap(root.width, root.height).also { root.draw(Canvas(it)) }
}

/** Checks the colors of a screen whose list has rows to draw. */
fun assertDrawnBlackAndWhite(root: View) {
    val bitmap = drawn(root)
    assertPureBlackAndWhite(bitmap)
    val list = root.find<InkPagedList>().single()
    val top = IntArray(2).also(list::getLocationInWindow)[1] - IntArray(2).also(root::getLocationInWindow)[1]
    assertTrue(bitmap.pixels().drop(top * root.width).take(list.height * root.width).any { it == Color.BLACK }, "the list is blank")
}
