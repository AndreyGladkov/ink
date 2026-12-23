package io.github.andreygladkov.ink.ui

import android.app.Activity
import android.widget.FrameLayout
import io.github.andreygladkov.ink.R
import io.github.andreygladkov.ink.SMALL_HEIGHT
import io.github.andreygladkov.ink.SMALL_QUALIFIERS
import io.github.andreygladkov.ink.SMALL_WIDTH
import io.github.andreygladkov.ink.render
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = SMALL_QUALIFIERS)
class InkFloatingBarTest {
    @Test fun aLongNameIsCutShortSoTheIconsBesideItKeepTheirSize() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val bar = InkFloatingBar(activity)
        val place = bar.add(R.drawable.ic_tab_general, "Города") {}
        val settings = bar.add(R.drawable.ic_settings, "Настройки") {}
        bar.name(place, "Петропавловск-Камчатский, Камчатский край, Россия")
        val root = FrameLayout(activity).apply { addView(bar, InkFloatingBar.layoutParams(activity)) }
        render(root, SMALL_WIDTH, SMALL_HEIGHT)
        assertTrue(settings.width >= settings.minWidth && settings.width > 0, "settings is ${settings.width} wide")
        assertTrue(settings.right <= bar.width, "settings ends at ${settings.right} of ${bar.width}")
        assertTrue(place.right <= settings.left, "the name runs under settings: ${place.right} > ${settings.left}")
    }

    @Test fun aLongNameLeavesRoomToTapOnEitherSide() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val bar = InkFloatingBar(activity)
        bar.name(bar.add(R.drawable.ic_tab_general, "Списки") {}, "Ремонт квартиры на Ленинградском проспекте")
        val row = InkTabRow(activity, bar, R.string.tab_prev, R.string.tab_next) { true }
        render(FrameLayout(activity).apply { addView(row) }, SMALL_WIDTH, SMALL_HEIGHT)
        val side = (InkButton.MIN_HEIGHT_DP * activity.resources.displayMetrics.density).toInt()
        assertTrue(bar.left >= side - 1 && row.width - bar.right >= side - 1, "${bar.left}..${bar.right} of ${row.width}")
    }
}
