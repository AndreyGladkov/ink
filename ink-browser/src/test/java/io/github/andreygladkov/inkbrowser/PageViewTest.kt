package io.github.andreygladkov.inkbrowser

import android.app.Activity
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class PageViewTest {
    @Test
    fun `the password manager is shown the page`() =
        assertTrue(PageView(Robolectric.buildActivity(Activity::class.java).setup().get()) {}.isImportantForAutofill)
}
