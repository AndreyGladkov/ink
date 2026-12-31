package io.github.andreygladkov.inkbrowser

import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class TrackerExceptionsTest {
    private val kept = mutableListOf<Int>()
    private val exceptions = TrackerExceptions { _, value -> kept += value }

    private fun site(uri: String, value: Int) = ContentPermission.fromJson(JSONObject().put("uri", uri).put("thirdPartyOrigin", "")
        .put("principal", "").put("privateMode", false).put("perm", "trackingprotection").put("value", value))!!

    @Test
    fun `a change stands over the older answer the engine still gives`() {
        val before = site("https://a.com", VALUE_DENY)
        assertFalse(exceptions.has(before))
        exceptions.change(before)
        assertTrue(exceptions.has(before))
        assertFalse(exceptions.has(site("https://b.com", VALUE_DENY)))
        exceptions.change(before)
        assertFalse(exceptions.has(before))
        assertEquals(listOf(VALUE_ALLOW, VALUE_DENY), kept)
    }

    @Test
    fun `what the engine kept from before stands`() = assertTrue(exceptions.has(site("https://a.com", VALUE_ALLOW)))
}
