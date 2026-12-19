package io.github.andreygladkov.inkweather.ui

import android.content.Context
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.annotation.DrawableRes
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.eink.MonochromeIcons
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkHeader
import io.github.andreygladkov.ink.ui.InkPagedList
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inkweather.R
import io.github.andreygladkov.inkweather.forecast.Forecast
import io.github.andreygladkov.inkweather.forecast.Source
import io.github.andreygladkov.inkweather.forecast.Weather
import io.github.andreygladkov.inkweather.forecast.WeatherFormat
import java.time.Instant
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * The forecast is turned in whole pages rather than scrolled, since a scrolled e-ink panel smears until its next full
 * refresh. The days share out what a page leaves, so a tall screen shows it all on one page with no blank band.
 */
class ForecastView(context: Context, private val format: WeatherFormat, private val onRetry: () -> Unit) : LinearLayout(context) {
    private val style = InkStyle.of(context)
    private val density = resources.displayMetrics.density
    val pages = InkPagedList(context, dividers = false)
    private val message = LinearLayout(context).apply {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        val padding = dp(PADDING_DP)
        setPadding(padding, 0, padding, 0)
    }

    private class Item(val stretches: Boolean = false, val create: () -> View)

    init {
        orientation = VERTICAL
        addView(pages, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        addView(message, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
    }

    fun show(forecast: Forecast?, loading: Boolean, failure: Weather.Failure?, chosen: Source, now: Instant) {
        val current = forecast?.current(now)
        val items = if (forecast == null || current == null) emptyList() else items(forecast, current, sourceNote(forecast, failure, chosen), now)
        pages.visibility = if (items.isEmpty()) GONE else VISIBLE
        message.visibility = if (items.isEmpty()) VISIBLE else GONE
        message.removeAllViews()
        if (items.isEmpty()) showMessage(loading, failure)
        pages.setAdapter(object : InkPagedList.Adapter {
            override val count get() = items.size
            override fun itemId(position: Int) = position.toLong()
            override fun createView(position: Int) = items[position].create()
            override fun stretches(position: Int) = items[position].stretches
        }, pages.firstPosition.coerceAtMost(items.lastIndex).coerceAtLeast(0))
    }

    private fun items(forecast: Forecast, current: Forecast.Hour, sourceNote: String?, now: Instant): List<Item> {
        val today = forecast.localTime(now).toLocalDate()
        return listOf(
            Item { padded(current(current)) },
            Item { padded(details(forecast, current, sourceNote, now), bottom = dp(SECTION_GAP_DP)) },
            Item { padded(hours(forecast, now)) },
        ) + forecast.daysFrom(now, DAYS).map { day -> Item(stretches = true) { padded(day(day, today)) } } +
            Item { padded(text(context.getString(forecast.source.attribution), ATTRIBUTION_SCALE).apply { gravity = Gravity.CENTER_HORIZONTAL }, bottom = dp(GAP_DP)) }
    }

    private fun padded(view: View, bottom: Int = 0) = FrameLayout(context).apply {
        val padding = dp(PADDING_DP)
        setPadding(padding, 0, padding, bottom)
        addView(view, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER_VERTICAL))
    }

    private fun showMessage(loading: Boolean, failure: Weather.Failure?) {
        val message = when {
            loading || failure == null -> R.string.loading
            failure == Weather.Failure.NETWORK -> R.string.error_network
            failure == Weather.Failure.STORAGE -> R.string.error_storage
            else -> R.string.error_service
        }
        this.message.addView(text(context.getString(message)).apply { gravity = Gravity.CENTER }, wide())
        if (!loading && failure != null) {
            this.message.addView(InkButton(context).apply {
                setText(R.string.retry)
                setOnClickListener { onRetry() }
            }, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = dp(SECTION_GAP_DP)
            })
        }
    }

    private fun current(now: Forecast.Hour) = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(GAP_DP), 0, dp(GAP_DP))
        addView(icon(now.symbol.icon, NOW_ICON_DP), LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(PADDING_DP) })
        addView(LinearLayout(context).apply {
            orientation = VERTICAL
            addView(text(format.temperature(now.temperature), TEMPERATURE_SCALE, bold = true))
            addView(text(format.description(now.symbol)))
        })
    }

    private fun sourceNote(forecast: Forecast, failure: Weather.Failure?, chosen: Source): String? = when {
        forecast.source == chosen -> null
        failure == Weather.Failure.STORAGE -> context.getString(R.string.source_not_saved, chosen.title, forecast.source.title)
        failure in UNANSWERED || forecast.requested == chosen -> context.getString(R.string.source_failed, chosen.title, forecast.source.title)
        else -> null
    }

    private fun details(forecast: Forecast, current: Forecast.Hour, sourceNote: String?, now: Instant) = LinearLayout(context).apply {
        orientation = VERTICAL
        listOfNotNull(
            sourceNote,
            current.feelsLike?.let(format::feelsLike),
            current.windSpeed?.let { format.wind(it, current.windDegrees) },
            current.pressureHpa?.let(format::pressure),
            current.precipitationMm?.let(format::precipitation),
            forecast.takeIf { it.age(now) > Weather.STALE_AFTER }?.let { format.updated(it.fetchedAt, now) },
        ).forEach { addView(text(it, InkStyle.SECONDARY_SCALE)) }
    }

    private fun hours(forecast: Forecast, now: Instant) = LinearLayout(context).apply {
        orientation = VERTICAL
        addView(InkHeader.line(context))
        addView(hourColumns(forecast, now), wide().apply { topMargin = dp(GAP_DP); bottomMargin = dp(GAP_DP) })
        addView(InkHeader.line(context))
    }

    private fun hourColumns(forecast: Forecast, now: Instant) = LinearLayout(context).apply {
        forecast.hoursAfter(now, HOURS, HOUR_STEP).forEach { hour ->
            addView(LinearLayout(context).apply {
                orientation = VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                addView(centered(format.hour(hour.time)))
                addView(icon(hour.symbol.icon, SMALL_ICON_DP), LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(GAP_DP)
                    bottomMargin = dp(GAP_DP)
                })
                addView(centered(format.temperature(hour.temperature), bold = true))
                addView(centered(format.number(hour.precipitationMm).orEmpty()))
            }, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        }
    }

    private fun day(day: Forecast.Day, today: LocalDate) = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        addView(text(format.day(day.date, today)).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        addView(text(format.amount(day.precipitationMm).orEmpty(), InkStyle.SECONDARY_SCALE).apply { gravity = Gravity.END },
            LayoutParams(width(text(format.amount(WIDEST_AMOUNT).orEmpty(), InkStyle.SECONDARY_SCALE)), LayoutParams.WRAP_CONTENT))
        addView(icon(day.symbol.icon, SMALL_ICON_DP), LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            marginStart = dp(SECTION_GAP_DP)
            marginEnd = dp(SECTION_GAP_DP)
        })
        addView(text(format.range(day.max, day.min)).apply { gravity = Gravity.END },
            LayoutParams(width(text(format.range(WIDEST_TEMPERATURE, WIDEST_TEMPERATURE))), LayoutParams.WRAP_CONTENT))
    }

    private fun icon(@DrawableRes res: Int, sizeDp: Float): View = ImageView(context).apply {
        scaleType = ImageView.ScaleType.CENTER
        setImageBitmap(MonochromeIcons.bitmap(context, res, dp(sizeDp), style.foreground))
    }

    private fun text(value: String, scale: Float = 1f, bold: Boolean = false) = InkTextView(context).apply {
        text = value
        textScale = scale
        isBold = bold
    }

    private fun width(view: InkTextView) = view.paint.measureText(view.text.toString()).roundToInt() + 1

    private fun centered(value: String, bold: Boolean = false) = text(value, InkStyle.SECONDARY_SCALE, bold).apply {
        gravity = Gravity.CENTER_HORIZONTAL
        maxLines = 1
    }

    private fun wide() = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)

    private fun dp(value: Float) = (value * density).roundToInt()

    private companion object {
        val UNANSWERED = setOf(Weather.Failure.NETWORK, Weather.Failure.SERVICE)
        const val HOURS = 8
        const val HOUR_STEP = 3L
        const val DAYS = 7
        const val PADDING_DP = 16f
        const val GAP_DP = 4f
        const val SECTION_GAP_DP = 8f
        const val NOW_ICON_DP = 64f
        const val SMALL_ICON_DP = 28f
        const val TEMPERATURE_SCALE = 2.5f
        const val ATTRIBUTION_SCALE = 0.7f
        const val WIDEST_TEMPERATURE = -88.0
        const val WIDEST_AMOUNT = 88.8
    }
}
