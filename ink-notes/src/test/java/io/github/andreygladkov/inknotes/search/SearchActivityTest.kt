package io.github.andreygladkov.inknotes.search

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.idleUntil
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkEditText
import io.github.andreygladkov.inknotes.note.NoteActivity
import io.github.andreygladkov.inknotes.vault.TestVault
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class SearchActivityTest {
    @get:Rule val temp = TemporaryFolder()
    private val context = ApplicationProvider.getApplicationContext<Application>()

    private fun waitFor(condition: () -> Boolean) = idleUntil {
        ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS)
        condition()
    }

    private fun rows(activity: SearchActivity) =
        contentRoot(activity).find<InkButton>().filter { it.isShown && it.icon == 0 && !it.text.isNullOrEmpty() }.map { it.text.toString() }

    @Test fun typedWordsFindNotesByNameAndText() {
        val vault = TestVault(temp.root)
        vault.write("Trips/Shanghai.md", "Hotels in Pudong")
        vault.write("Diary.md", "Nothing about it")
        vault.choose(context)
        val activity = Robolectric.buildActivity(SearchActivity::class.java, SearchActivity.intent(context)).setup().get()
        contentRoot(activity).find<InkEditText>().single().setText("pudong")
        waitFor { rows(activity).isNotEmpty() }
        assertEquals(listOf("Shanghai\nTrips · Hotels in Pudong"), rows(activity))
        assertPureBlackAndWhite(render(contentRoot(activity)))
        contentRoot(activity).find<InkButton>().first { it.text.startsWith("Shanghai") }.performClick()
        assertEquals(NoteActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
    }

    @Test fun aTagQueryIsSearchedAtOnce() {
        val vault = TestVault(temp.root)
        vault.write("Work.md", "Tasks #work")
        vault.write("Home.md", "Rest")
        vault.choose(context)
        val activity = Robolectric.buildActivity(SearchActivity::class.java, SearchActivity.intent(context, "#work")).setup().get()
        waitFor { rows(activity) == listOf("Work") }
    }
}
