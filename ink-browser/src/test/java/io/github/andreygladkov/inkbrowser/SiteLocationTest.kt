package io.github.andreygladkov.inkbrowser

import android.Manifest
import android.app.Activity
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.inkbrowser.prompts.PagePrompts
import io.github.andreygladkov.inkbrowser.prompts.Question
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission.VALUE_PROMPT
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowLooper
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
class SiteLocationTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
    private val kept = mutableListOf<Int>()
    private val android = AndroidPermissions(app)
    private val location = SiteLocation(app, android) { _, value -> kept += value }
    private val prompts = PagePrompts(app, { SITE }, { _, _ -> false }) {}
    private var answered = 0
    private val permissions = PagePermissions(location, prompts, { location.askAndroid(activity, it) }, { _, _ -> }) { answered++ }

    private fun permission(value: Int) = ContentPermission.fromJson(JSONObject().put("uri", SITE).put("thirdPartyOrigin", SITE)
        .put("principal", "").put("privateMode", false).put("perm", "geolocation").put("value", value))!!

    private fun grant() = shadowOf(app).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)

    private fun GeckoResult<Int>.told(): Int? {
        var told: Int? = null
        accept { value -> told = value }
        ShadowLooper.idleMainLooper()
        return told
    }

    private fun ask() = permissions.onContentPermissionRequest(GeckoSession(), permission(VALUE_PROMPT))!!

    private fun confirm() = (prompts.question as Question.Message).onConfirm(emptyList())

    @Test
    fun `a site gets the location once both the reader and Android agree`() {
        val asked = ask()
        confirm()
        assertNull(asked.told())
        grant()
        android.onAnswered(activity)
        assertEquals(VALUE_ALLOW, asked.told())
        assertEquals(true, location.isAllowed("$SITE/map?x=1"))
    }

    @Test
    fun `a refusal by Android is not kept as the reader's`() {
        val asked = ask()
        confirm()
        android.onAnswered(activity)
        assertEquals(VALUE_PROMPT, asked.told())
        assertNull(location.isAllowed(SITE))
    }

    @Test
    fun `a refused site is not asked about again until the reader allows it`() {
        val refused = ask()
        prompts.question!!.onCancel()
        assertEquals(VALUE_DENY, refused.told())
        assertEquals(VALUE_DENY, ask().told())
        grant()
        location.change(SITE, true, activity) {}
        assertEquals(listOf(VALUE_ALLOW), kept)
        assertEquals(VALUE_ALLOW, ask().told())
        assertNull(prompts.question)
    }

    @Test
    fun `requests made together share one question and one answer`() {
        val both = listOf(ask(), ask())
        prompts.question!!.onCancel()
        assertNull(prompts.question)
        assertEquals(listOf<Int?>(VALUE_DENY, VALUE_DENY), both.map { it.told() })
        assertEquals(1, answered)
    }

    @Test
    fun `whoever waits for Android gets its one answer`() {
        val told = mutableListOf<Boolean>()
        repeat(2) { location.askAndroid(activity) { isGranted -> told += isGranted } }
        grant()
        android.onAnswered(activity)
        assertEquals(listOf(true, true), told)
    }

    @Test
    fun `a page loaded right after a refusal does not bring the old answer back`() {
        location.onSiteOpened(listOf(permission(VALUE_ALLOW)))
        location.change(SITE, false, activity) {}
        location.onSiteOpened(listOf(permission(VALUE_ALLOW)))
        assertEquals(VALUE_DENY, ask().told())
    }

    @Test
    fun `a question left unanswered comes again`() {
        val left = ask()
        prompts.onNewPage()
        assertEquals(VALUE_PROMPT, left.told())
        ask()
        assertNotNull(prompts.question)
    }

    @Test
    fun `a site allowed before is not asked about but Android is once it took the location back`() {
        location.onSiteOpened(listOf(permission(VALUE_ALLOW)))
        val asked = ask()
        assertNull(prompts.question)
        assertNull(asked.told())
        grant()
        android.onAnswered(activity)
        assertEquals(VALUE_ALLOW, asked.told())
    }

    private companion object {
        const val SITE = "https://example.com"
    }
}
