package io.github.andreygladkov.inknotes.note

import android.app.Application
import android.content.Intent
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.idleUntil
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inknotes.MainActivity
import io.github.andreygladkov.inknotes.note.render.NotePageView
import io.github.andreygladkov.inknotes.vault.TestVault
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class NoteActivityTest {
    @get:Rule val temp = TemporaryFolder()
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val sample = javaClass.getResource("/notes/sample.md")!!.readText()

    private fun open(text: String, path: String = "Notes/Sample.md"): NoteActivity {
        val vault = TestVault(temp.root)
        vault.write(path, text)
        vault.choose(context)
        val note = vault.treeOf(context).listing().notes.single()
        return Robolectric.buildActivity(NoteActivity::class.java, NoteActivity.intent(context, note)).setup().get()
    }

    private fun waitForPages(activity: NoteActivity) = idleUntil {
        render(contentRoot(activity))
        contentRoot(activity).find<InkTextView>().any { it.text.matches(Regex("\\d+ / \\d+")) }
    }

    private fun pageLabel(activity: NoteActivity) = contentRoot(activity).find<InkTextView>().single { it.text.matches(Regex("\\d+ / \\d+")) }.text.toString()

    @Test fun aNoteIsLaidOutInPagesInBlackAndWhite() {
        val activity = open(sample.replace("🚀", ""))
        waitForPages(activity)
        assertTrue(pageLabel(activity).startsWith("1 / "))
        assertTrue(contentRoot(activity).find<InkTextView>().any { it.text.toString() == "Sample" })
        assertPureBlackAndWhite(render(contentRoot(activity)))
    }

    @Test fun volumeKeysAndSideTapsTurnPages() {
        val activity = open(sample)
        waitForPages(activity)
        activity.onKeyDown(KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_DOWN))
        assertTrue(pageLabel(activity).startsWith("2 / "))
        val page = contentRoot(activity).find<NotePageView>().single()
        tap(page, page.width * 0.1f, page.height * 0.98f)
        assertTrue(pageLabel(activity).startsWith("1 / "))
        tap(page, page.width * 0.95f, page.height * 0.98f)
        assertTrue(pageLabel(activity).startsWith("2 / "))
        activity.onKeyDown(KeyEvent.KEYCODE_VOLUME_UP, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_UP))
        assertTrue(pageLabel(activity).startsWith("1 / "))
    }

    @Test fun pageButtonsAndVerticalSwipesTurnPages() {
        val activity = open(sample)
        waitForPages(activity)
        val buttons = contentRoot(activity).find<InkButton>().filter { it.contentDescription != null && it.icon != 0 }
        val previous = buttons.single { it.contentDescription == "Предыдущая страница" }
        val next = buttons.single { it.contentDescription == "Следующая страница" }
        assertEquals(View.INVISIBLE, previous.visibility)
        next.performClick()
        assertTrue(pageLabel(activity).startsWith("2 / "))
        assertEquals(View.VISIBLE, previous.visibility)
        previous.performClick()
        assertTrue(pageLabel(activity).startsWith("1 / "))
        val page = contentRoot(activity).find<NotePageView>().single()
        swipe(page, page.height * 0.8f, page.height * 0.2f)
        assertTrue(pageLabel(activity).startsWith("2 / "))
        swipe(page, page.height * 0.2f, page.height * 0.8f)
        assertTrue(pageLabel(activity).startsWith("1 / "))
    }

    private fun swipe(view: NotePageView, fromY: Float, toY: Float) {
        val x = view.width / 2f
        view.dispatchTouchEvent(MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, x, fromY, 0))
        view.dispatchTouchEvent(MotionEvent.obtain(0, 50, MotionEvent.ACTION_UP, x, toY, 0))
    }

    @Test fun theNoteOpensAgainOnThePageItWasLeftOn() {
        val first = open(sample)
        waitForPages(first)
        first.onKeyDown(KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_DOWN))
        first.onKeyDown(KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_DOWN))
        val note = io.github.andreygladkov.inknotes.vault.Vault(context).tree!!.listing().notes.single()
        val second = Robolectric.buildActivity(NoteActivity::class.java, NoteActivity.intent(context, note)).setup().get()
        waitForPages(second)
        assertTrue(pageLabel(second).startsWith("3 / "))
    }

    @Test fun anOpenNoteIsReopenedOnLaunchUntilClosedWithBack() {
        val activity = open("Text")
        waitForPages(activity)
        val main = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        assertEquals(NoteActivity::class.java.name, shadowOf(main).nextStartedActivity?.component?.className)
        @Suppress("DEPRECATION") activity.onBackPressed()
        assertNull(ReadingMemory.lastNote(context))
        val again = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        assertNull(shadowOf(again).nextStartedActivity)
    }

    @Test fun aWebLinkOpensTheBrowser() {
        val activity = open("[site](https://example.org)")
        waitForPages(activity)
        val page = contentRoot(activity).find<NotePageView>().single()
        tap(page, page.paddingLeft + 20f, page.paddingTop + 20f)
        val started = shadowOf(activity).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, started.action)
        assertEquals("https://example.org", started.dataString)
    }

    @Test fun anEmptyNoteSaysSo() {
        val activity = open("---\ntags: []\n---\n")
        idleUntil { contentRoot(activity).find<InkTextView>().any { it.isShown && it.text.toString() == "Заметка пуста" } }
    }

    @Test fun aNoteThatCannotBeReadSaysSo() {
        val vault = TestVault(temp.root)
        vault.write("Plan.md")
        vault.choose(context)
        val note = vault.treeOf(context).listing().notes.single()
        vault.root.resolve("Plan.md").delete()
        val activity = Robolectric.buildActivity(NoteActivity::class.java, NoteActivity.intent(context, note)).setup().get()
        idleUntil { contentRoot(activity).find<InkTextView>().any { it.isShown && it.text.toString() == "Эту заметку не удалось открыть" } }
    }

    private fun tap(view: NotePageView, x: Float, y: Float) {
        view.dispatchTouchEvent(MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, x, y, 0))
        view.dispatchTouchEvent(MotionEvent.obtain(0, 10, MotionEvent.ACTION_UP, x, y, 0))
    }
}
