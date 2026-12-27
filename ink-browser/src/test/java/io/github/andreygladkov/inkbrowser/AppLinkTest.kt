package io.github.andreygladkov.inkbrowser

import android.content.Intent
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class AppLinkTest {
    private fun link(url: String) = AppLink.of(url, "own.app")

    @Test
    fun `pages stay in the browser and other schemes go to apps`() {
        listOf("https://a.com", "about:blank", "blob:https://a.com/1", "moz-extension://1/a", "a.com").forEach { assertFalse(AppLink.isForApps(it), it) }
        listOf("intent://a#Intent;end", "tel:123", "sberpay://pay?x=1", "MAILTO:a@b.c").forEach { assertTrue(AppLink.isForApps(it), it) }
    }

    @Test
    fun `an intent opens its app and falls back to the page the site gives`() {
        val link = link("intent://pay/1#Intent;scheme=bank;package=com.bank;S.browser_fallback_url=https%3A%2F%2Fbank.com%2Fpay;S.sum=5;end")
        val intent = assertNotNull(link.intent)
        assertEquals("bank://pay/1" to "com.bank", intent.dataString to intent.`package`)
        assertEquals("5", intent.getStringExtra("sum"))
        assertFalse(intent.hasExtra("browser_fallback_url"))
        assertEquals("https://bank.com/pay", link.webInstead)
    }

    @Test
    fun `an app that is missing is looked for in the store when the site gives no page`() {
        val link = link("intent://pay/1#Intent;scheme=bank;package=com.bank;end")
        assertEquals("market://details?id=com.bank", link.instead)
        assertNull(link.webInstead)
        assertNull(link("intent://pay/1#Intent;scheme=bank;end").instead)
    }

    @Test
    fun `a site cannot name a component nor hand out rights`() {
        val intent = assertNotNull(link("intent://a#Intent;scheme=x;component=own.app/.Secret;launchFlags=0x3;SEL;component=own.app/.Other;end").intent)
        assertNull(intent.component)
        assertNull(intent.selector)
        assertEquals(0, intent.flags)
        assertTrue(Intent.CATEGORY_BROWSABLE in intent.categories)
    }

    @Test
    fun `a page wrapped in an intent opens here unless it is for another app`() {
        listOf("", "package=own.app;").forEach {
            val link = link("intent://a.com/x#Intent;scheme=https;${it}end")
            assertNull(link.intent)
            assertEquals("https://a.com/x", link.webInstead)
        }
        val foreign = link("intent://a.com/x#Intent;scheme=https;package=com.other;end")
        assertEquals("com.other", foreign.intent?.`package`)
        assertEquals("https://a.com/x", foreign.webInstead)
    }

    @Test
    fun `a page that is no web page is not taken for the way back`() = assertNull(link("intent://a#Intent;scheme=x;S.browser_fallback_url=javascript%3Aalert(1);end").instead)

    @Test
    fun `what would crash the browser opens nothing`() {
        listOf("intent:#Intent;i.a=b;end", "intent://a#Intent;scheme=x;launchFlags=z;end", "intent:///sdcard/a#Intent;scheme=file;end", "intent://a/b#Intent;scheme=content;end", "tel:" + "1".repeat(2_000_000))
            .forEach { assertNull(link(it).intent, it.take(40)) }
    }

    @Test
    fun `a broken intent opens nothing`() {
        val link = link("intent://a#Intent;nonsense")
        assertNull(link.intent)
        assertNull(link.instead)
    }
}
