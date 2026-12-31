package io.github.andreygladkov.inkbrowser

import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.geckoview.GeckoResult
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
class AdBlockerTest {
    private val asked = mutableListOf<Pair<Boolean, GeckoResult<Unit>>>()
    private val states = mutableListOf<AdBlocker.State>()
    private val blocker: AdBlocker = AdBlocker({ isOn -> GeckoResult<Unit>().also { asked += isOn to it } }) { tell() }

    private fun tell() {
        states += blocker.state
    }

    private fun GeckoResult<Unit>.done() {
        complete(Unit)
        ShadowLooper.idleMainLooper()
    }

    @Test
    fun `it is on only once it is in`() {
        blocker.want(true)
        assertEquals(AdBlocker.State.LOADING, blocker.state)
        asked.single().second.done()
        assertEquals(listOf(AdBlocker.State.LOADING, AdBlocker.State.ON), states)
    }

    @Test
    fun `a failure is told and can be tried again`() {
        blocker.want(true)
        asked.single().second.completeExceptionally(IllegalStateException())
        ShadowLooper.idleMainLooper()
        assertEquals(AdBlocker.State.FAILED, blocker.state)
        blocker.want(true)
        asked.last().second.done()
        assertEquals(AdBlocker.State.ON, blocker.state)
    }

    @Test
    fun `one put away while still on its way is put away once it is in`() {
        blocker.want(true)
        blocker.want(false)
        assertEquals(1, asked.size)
        asked.first().second.done()
        assertEquals(listOf(true, false), asked.map { it.first })
        asked.last().second.done()
        assertEquals(AdBlocker.State.OFF, blocker.state)
    }
}
