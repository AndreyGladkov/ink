package io.github.andreygladkov.inkbrowser

import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
class PagePositionTest {
    @Test
    fun `a place is read from what the page tells`() {
        val told = JSONObject("""{"page":3,"pages":12,"atStart":false,"atEnd":false,"zoomed":true}""")
        assertEquals(PagePosition(3, 12, atStart = false, atEnd = false, isZoomed = true), PagePosition.of(told))
    }

    @Test
    fun `anything else is left out`() =
        listOf(null, "3", JSONObject(), JSONObject("""{"page":5,"pages":4}""")).forEach { assertNull(PagePosition.of(it)) }
}
