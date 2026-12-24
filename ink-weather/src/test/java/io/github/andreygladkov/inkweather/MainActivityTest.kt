package io.github.andreygladkov.inkweather

import android.app.Activity
import android.app.Application
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.SMALL_HEIGHT
import io.github.andreygladkov.ink.SMALL_QUALIFIERS
import io.github.andreygladkov.ink.SMALL_WIDTH
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.descendants
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.idleUntil
import io.github.andreygladkov.ink.inkPrefs
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkFloatingBar
import io.github.andreygladkov.ink.ui.InkPagedList
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inkweather.forecast.ForecastCache
import io.github.andreygladkov.inkweather.forecast.HttpTransport
import io.github.andreygladkov.inkweather.forecast.Place
import io.github.andreygladkov.inkweather.forecast.Source
import io.github.andreygladkov.inkweather.forecast.Weather
import io.github.andreygladkov.inkweather.places.PlaceStore
import io.github.andreygladkov.inkweather.places.PlacesActivity
import io.github.andreygladkov.inkweather.places.SearchActivity
import io.github.andreygladkov.inkweather.settings.SettingsActivity
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.IOException
import java.time.Clock
import java.time.Duration
import java.time.ZoneOffset
import java.util.TimeZone
import java.util.concurrent.CountDownLatch
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class MainActivityTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val store = PlaceStore.of(context)
    private val cache = ForecastCache(context)

    private val machineZone = TimeZone.getDefault()

    /** The phone is in Moscow, so the time a forecast was fetched reads the same on any machine running the tests. */
    @Before fun freezeTime() {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Moscow"))
        Weather.clock = Clock.fixed(Fixtures.NOW, ZoneOffset.UTC)
        Weather.transport = Fixtures.offline()
    }

    @After fun restore() {
        Fixtures.finishBackgroundWork()
        TimeZone.setDefault(machineZone)
        Weather.transport = HttpTransport
        Weather.clock = Clock.systemDefaultZone()
    }

    @Test fun theForecastFillsOneScreenInBlackAndWhite() {
        seed(Fixtures.MOSCOW)
        val activity = open()
        render(contentRoot(activity))
        val texts = texts(activity)
        listOf("Москва", "−3°", "Пасмурно", "Ощущается как −8°", "Ветер 4 м/с, СЗ", "Давление 760 мм рт. ст.", "Осадки 0,4 мм", "Сегодня", "Вт 10", "Данные: MET Norway, Open-Meteo", "1 / 1")
            .forEach { assertTrue(it in texts, "$it not in $texts") }
        assertEquals(listOf("15", "18", "21", "0", "3", "6", "9", "12"), texts.filter { it.toIntOrNull() in 0..23 })
        assertTrue("Обновлено в 14:20" !in texts)
        assertPureBlackAndWhite(render(contentRoot(activity)))
    }

    @Test fun theCityFloatsAboveAPageRowWithSettingsUnderThePageNumber() {
        seed(Fixtures.MOSCOW)
        val activity = open()
        val city = contentRoot(activity).find<InkFloatingBar>().single().find<InkButton>().single()
        assertEquals("Москва", city.text.toString())
        assertTrue(city.isSelected)
        val settings = contentRoot(activity).find<InkButton>().single { it.contentDescription == "Настройки" }
        assertTrue(IntArray(2).also(settings::getLocationInWindow)[1] > IntArray(2).also(city::getLocationInWindow)[1])
        city.performClick()
        assertEquals(PlacesActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
        settings.performClick()
        assertEquals(SettingsActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
    }

    @Test fun everythingFitsAtTheLargestTextSize() {
        context.inkPrefs().edit().putFloat(InkStyle.PREF_TEXT_SIZE_SP, InkStyle.TEXT_SIZES_SP.max()).commit()
        seed(Fixtures.MOSCOW)
        val activity = open()
        val root = contentRoot(activity)
        render(root)
        assertNothingCut(root)
    }

    /** A page is rebuilt after the list learns its new size, so the screen is drawn again once that has run. */
    private fun settle(root: View) {
        render(root, SMALL_WIDTH, SMALL_HEIGHT)
        shadowOf(Looper.getMainLooper()).idle()
        render(root, SMALL_WIDTH, SMALL_HEIGHT)
    }

    private fun assertNothingCut(root: View) {
        val bottom = (root as ViewGroup).height - root.paddingBottom
        descendants(root).filterIsInstance<TextView>().filter { it.isShown && it.text.isNotEmpty() }.forEach { view ->
            val location = IntArray(2).also(view::getLocationInWindow)
            assertTrue(location[1] + view.height <= bottom, "'${view.text}' ends at ${location[1] + view.height}, below $bottom")
            assertTrue(view.height >= view.paddingTop + view.layout.height + view.paddingBottom, "'${view.text}' is cut")
        }
    }

    @Test fun anOldForecastSaysWhenItWasFetched() {
        seed(Fixtures.MOSCOW)
        Weather.clock = Clock.fixed(Fixtures.NOW.plus(Duration.ofHours(4)), ZoneOffset.UTC)
        assertTrue("Обновлено в 14:20" in texts(open()))
    }

    @Test fun aStaleForecastIsRefreshedAndRedrawn() {
        seed(Fixtures.MOSCOW)
        Weather.clock = Clock.fixed(Fixtures.NOW.plus(Duration.ofMinutes(35)), ZoneOffset.UTC)
        Weather.transport = Fixtures.FakeTransport { Fixtures.forecast(current = 21.0) }
        val activity = open()
        idleUntil { "21°" in texts(activity) }
        assertTrue("Обновлено в 14:20" !in texts(activity))
    }

    @Test fun withoutAForecastTheReasonIsShownWithARetry() {
        store.add(Fixtures.MOSCOW)
        val activity = open()
        idleUntil { "Нет сети" in texts(activity) }
        Weather.transport = Fixtures.FakeTransport { Fixtures.forecast() }
        contentRoot(activity).find<InkButton>().single { it.text.toString() == "Повторить" }.performClick()
        idleUntil { "−3°" in texts(activity) }
    }

    @Test fun aServiceErrorIsToldFromNoConnection() {
        store.add(Fixtures.MOSCOW)
        Weather.transport = Fixtures.FakeTransport { "{}" }
        val activity = open()
        idleUntil { "Сервис погоды не ответил" in texts(activity) }
    }

    @Test fun theRoomBesideTheCityTurnsToTheNextCityAndShowsAStopAfterTheLast() {
        seed(Fixtures.MOSCOW)
        seed(Fixtures.PARIS)
        val activity = open()
        val root = contentRoot(activity)
        render(root)
        val next = root.find<View>().single { it.contentDescription == "Следующий город" }
        assertTrue(next.width > root.width / 5, "${next.width} of ${root.width}")
        next.performClick()
        assertTrue("Париж" in texts(activity))
        assertEquals(Fixtures.PARIS, PlaceStore.of(context).current)
        next.performClick()
        assertTrue("Париж" in texts(activity))
        assertPureBlackAndWhite(render(contentRoot(activity)))
    }

    @Config(qualifiers = SMALL_QUALIFIERS)
    @Test fun onASmallScreenTheForecastIsTurnedInPagesWithNothingCut() {
        context.inkPrefs().edit().putFloat(InkStyle.PREF_TEXT_SIZE_SP, InkStyle.TEXT_SIZES_SP.max()).commit()
        seed(Fixtures.MOSCOW)
        val activity = open()
        val root = contentRoot(activity)
        settle(root)
        val first = texts(activity)
        assertTrue("−3°" in first && "Данные: MET Norway, Open-Meteo" !in first, first.toString())
        assertNothingCut(root)
        root.find<InkButton>().single { it.contentDescription == "Следующая страница" }.performClick()
        settle(root)
        assertTrue("−3°" !in texts(activity))
        assertNothingCut(root)
    }

    @Config(qualifiers = SMALL_QUALIFIERS)
    @Test fun daysAndHoursAreWholeInTheLargestBoldTextInAFrost() {
        context.inkPrefs().edit().putFloat(InkStyle.PREF_TEXT_SIZE_SP, InkStyle.TEXT_SIZES_SP.max()).putInt(InkStyle.PREF_WEIGHT, 700).commit()
        store.add(Fixtures.MOSCOW)
        cache.save(Fixtures.MOSCOW.id, Fixtures.forecast(shift = -40.0), Fixtures.NOW, Source.MET_NO)
        val root = contentRoot(open())
        settle(root)
        val shown = root.find<InkTextView>().filter { it.isShown && it.text.isNotEmpty() }
        assertTrue(shown.any { it.text.toString() == "Сегодня" })
        assertTrue(shown.any { it.text.startsWith("−2") && !it.text.contains('/') })
        shown.filter { it.maxLines == 1 && it.parent is LinearLayout }.forEach { view ->
            val room = view.width - view.paddingLeft - view.paddingRight
            assertTrue(view.paint.measureText(view.text.toString()) <= room, "'${view.text}' does not fit $room")
        }
    }

    @Test fun aForecastThatHasRunOutAndCannotBeRefreshedOffersARetry() {
        seed(Fixtures.MOSCOW)
        Weather.clock = Clock.fixed(Fixtures.NOW.plus(Duration.ofDays(30)), ZoneOffset.UTC)
        val activity = open()
        idleUntil { "Нет сети" in texts(activity) }
        assertTrue(contentRoot(activity).find<InkButton>().any { it.text.toString() == "Повторить" })
    }

    @Test fun aTapOnTheWidgetOfACityDeletedFromTheListPutsItBack() {
        seed(Fixtures.MOSCOW)
        cache.save(Fixtures.PARIS.id, Fixtures.forecast(), Fixtures.NOW, Source.MET_NO)
        store.bind(4, Fixtures.PARIS)
        val activity = Robolectric.buildActivity(MainActivity::class.java, MainActivity.intent(context, Fixtures.PARIS.id, 4)).setup().get()
        assertTrue("Париж" in texts(activity))
        assertEquals(listOf(Fixtures.MOSCOW, Fixtures.PARIS), store.places)
    }

    @Test fun aSwitchedSourceFetchesAnewAndNamesItself() {
        seed(Fixtures.MOSCOW)
        Source.choose(context, Source.OPEN_METEO)
        Weather.transport = Fixtures.FakeTransport { Fixtures.openMeteo(current = 12.0) }
        val activity = open()
        idleUntil { "12°" in texts(activity) && "Данные: Open-Meteo" in texts(activity) }
    }

    @Test fun aSourceThatDoesNotAnswerIsSaidOverTheOtherSourcesForecast() {
        seed(Fixtures.MOSCOW)
        Source.choose(context, Source.OPEN_METEO)
        val activity = open()
        idleUntil { "Open-Meteo не ответил, показан прогноз MET Norway" in texts(activity) }
        assertTrue("Данные: MET Norway, Open-Meteo" in texts(activity))
    }

    @Test fun aChosenSourcesForecastThatCannotBeSavedIsSaidOverTheOtherSourcesForecast() {
        seed(Fixtures.MOSCOW)
        File(context.filesDir, "forecasts/${Fixtures.MOSCOW.id}.tmp/blocked").apply { parentFile!!.mkdirs(); writeText("") }
        Source.choose(context, Source.OPEN_METEO)
        Weather.transport = Fixtures.FakeTransport { Fixtures.openMeteo() }
        val activity = open()
        idleUntil { "Прогноз Open-Meteo не удалось сохранить, показан прогноз MET Norway" in texts(activity) }
    }

    @Test fun aChosenSourceThatDoesNotAnswerIsReplacedByAFreshForecastFromTheOther() {
        seed(Fixtures.MOSCOW)
        Fixtures.onValidatedNetwork(context)
        Weather.clock = Clock.fixed(Fixtures.NOW.plus(Duration.ofHours(4)), ZoneOffset.UTC)
        Weather.transport = Fixtures.FakeTransport { url -> if ("met.no" in url) throw IOException("blocked") else Fixtures.openMeteo() }
        val activity = open()
        idleUntil { "MET Norway не ответил, показан прогноз Open-Meteo" in texts(activity) }
        assertTrue("Данные: Open-Meteo" in texts(activity))
        assertTrue(texts(activity).none { it.startsWith("Обновлено") })
    }

    @Test fun switchingSourcesDuringAFetchStillFetchesFromTheNewOne() {
        seed(Fixtures.MOSCOW)
        Weather.clock = Clock.fixed(Fixtures.NOW.plus(Duration.ofHours(1)), ZoneOffset.UTC)
        val metStarted = CountDownLatch(1)
        val metMayFinish = CountDownLatch(1)
        Weather.transport = Fixtures.FakeTransport { url ->
            if ("met.no" in url) {
                metStarted.countDown()
                metMayFinish.await()
                Fixtures.forecast()
            } else Fixtures.openMeteo(current = 12.0)
        }
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        metStarted.await()
        controller.pause()
        Source.choose(context, Source.OPEN_METEO)
        controller.resume()
        metMayFinish.countDown()
        idleUntil { "Данные: Open-Meteo" in texts(controller.get()) }
    }

    @Test fun anIntentNamingAPlaceShowsIt() {
        seed(Fixtures.MOSCOW)
        seed(Fixtures.PARIS)
        val activity = Robolectric.buildActivity(MainActivity::class.java, MainActivity.intent(context, Fixtures.PARIS.id)).setup().get()
        assertTrue("Париж" in texts(activity))
    }

    @Test fun withoutCitiesTheSearchOpensAndCancellingItCloses() {
        val activity = open()
        val search = shadowOf(activity).nextStartedActivityForResult
        assertEquals(SearchActivity::class.java.name, search.intent.component?.className)
        shadowOf(activity).receiveResult(search.intent, Activity.RESULT_CANCELED, null)
        assertTrue(activity.isFinishing)
    }

    @Test fun aCityFoundOnFirstLaunchIsShown() {
        Weather.transport = Fixtures.FakeTransport { url -> if ("geocoding" in url) Fixtures.places(Fixtures.MOSCOW, Fixtures.PARIS) else Fixtures.forecast() }
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        val asked = shadowOf(activity).nextStartedActivityForResult
        controller.pause()
        shadowOf(activity).receiveResult(asked.intent, Activity.RESULT_OK, findInSearch(asked.intent, Fixtures.PARIS))
        controller.resume()
        idleUntil { "Париж" in texts(activity) && "−3°" in texts(activity) }
    }

    private fun seed(place: Place) {
        store.add(place)
        cache.save(place.id, Fixtures.forecast(), Fixtures.NOW, Source.MET_NO)
    }

    @Test fun sharedLookSettingsChangedWhileAwayRebuildTheScreenOnReturn() {
        listOf(InkPagedList.PREF_NUMBER_ICON, InkPagedList.PREF_SCROLL).forEach { key ->
            val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
            val shown = controller.get()
            controller.pause().stop()
            val prefs = context.inkPrefs()
            prefs.edit().putBoolean(key, !prefs.getBoolean(key, key == InkPagedList.PREF_NUMBER_ICON)).commit()
            controller.restart().start().resume()
            shadowOf(Looper.getMainLooper()).idle()
            assertNotSame(shown, controller.get(), key)
        }
    }

    private fun open(): MainActivity = Robolectric.buildActivity(MainActivity::class.java).setup().get()

    private fun texts(activity: MainActivity): List<String> {
        if (contentRoot(activity).width == 0) render(contentRoot(activity))
        shadowOf(Looper.getMainLooper()).idle()
        return contentRoot(activity).find<InkTextView>().filter { it.isShown }.map { it.text.toString() }
    }
}
