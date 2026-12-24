package io.github.andreygladkov.inklauncher.ui

import android.app.Application
import android.graphics.Color
import android.view.View.MeasureSpec
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.SMALL_QUALIFIERS
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.pixels
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.inklauncher.screentime.DayUsage
import io.github.andreygladkov.inklauncher.screentime.Span
import io.github.andreygladkov.inklauncher.screentime.TimeKind
import io.github.andreygladkov.inklauncher.screentime.TimeScale
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class ScreenTimeChartTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val ink = InkStyle.of(context).foreground
    private val week = (0 until 7).map { index ->
        ScreenTimeChart.Day("д$index", index == 6, DayUsage(Span(0, 1), index * 10 * MINUTE, 30 * MINUTE, 0, uncounted = 5 * MINUTE))
    }

    @Test fun theScaleReachesTheLongestColumnShown() {
        val chart = ScreenTimeChart(context)
        chart.show(week, TimeKind.entries)
        assertEquals(TimeScale.of(95 * MINUTE), chart.scale)
        chart.show(week, listOf(TimeKind.UNCOUNTED))
        assertEquals(TimeScale(5, 1), chart.scale)
    }

    @Test fun everyKindIsDrawnInPureBlackAndWhite() {
        val chart = ScreenTimeChart(context).apply {
            setBackgroundColor(Color.WHITE)
            show(week, TimeKind.entries)
        }
        assertPureBlackAndWhite(render(chart, 1000, 500))
    }

    @Test fun aDayWithMoreTimeHasTallerColumns() {
        val chart = ScreenTimeChart(context).apply { show(week, listOf(TimeKind.DRIFTING)) }
        val width = 1000
        val height = 500
        val pixels = render(chart, width, height).pixels()
        fun inkIn(xs: IntRange) = xs.sumOf { x -> (0 until height).count { pixels[it * width + x] == ink } }
        val half = width / 2
        assertTrue(inkIn(half until width) > inkIn(0 until half))
    }

    @Test fun onATallScreenTheChartTakesItsFullHeight() = assertEquals(180f, wantedHeightDp(), 1f)

    @Config(qualifiers = SMALL_QUALIFIERS)
    @Test fun onAShortScreenTheChartLeavesRoomForTheDays() = assertEquals(128f, wantedHeightDp(), 1f)

    private fun wantedHeightDp(): Float {
        val chart = ScreenTimeChart(context)
        chart.measure(MeasureSpec.makeMeasureSpec(480, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
        return chart.measuredHeight / context.resources.displayMetrics.density
    }

    private companion object {
        const val MINUTE = 60_000L
    }
}
