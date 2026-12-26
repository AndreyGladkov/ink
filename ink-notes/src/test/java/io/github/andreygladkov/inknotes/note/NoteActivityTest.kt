package io.github.andreygladkov.inknotes.note

import android.app.Application
import android.content.Intent
import android.os.Looper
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
import io.github.andreygladkov.ink.windowLeft
import io.github.andreygladkov.inknotes.MainActivity
import io.github.andreygladkov.inknotes.index.NoteIndex
import io.github.andreygladkov.inknotes.note.render.NoteLayout
import io.github.andreygladkov.inknotes.note.render.NotePageView
import io.github.andreygladkov.inknotes.note.render.TextBlock
import io.github.andreygladkov.inknotes.search.SearchActivity
import io.github.andreygladkov.inknotes.vault.TestVault
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowToast
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutorService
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

    /** The test's own render lays the window out at the panel's exact size, a pixel off the first layout, and the index may rebuild the note. */
    private fun waitForSettledPages(activity: NoteActivity) = idleUntil {
        render(contentRoot(activity))
        val page = contentRoot(activity).find<NotePageView>().single()
        val layout = activity.javaClass.getDeclaredField("layout").apply { isAccessible = true }.get(activity) as NoteLayout?
        layout != null && layout.width == page.contentWidth && layout.height == page.contentHeight && NoteIndex.isComplete && !NoteIndex.isUpdating
    }

    private fun pageLabel(activity: NoteActivity) = contentRoot(activity).find<InkTextView>().single { it.text.matches(Regex("\\d+ / \\d+")) }.text.toString()

    @Test fun aNoteIsLaidOutInPagesInBlackAndWhite() {
        val activity = open(sample.replace("🚀", ""))
        waitForPages(activity)
        assertTrue(pageLabel(activity).startsWith("1 / "))
        assertTrue(contentRoot(activity).find<InkTextView>().any { it.text.toString() == "Sample" })
        assertPureBlackAndWhite(render(contentRoot(activity)))
    }

    @Test fun aNoteThatTakesLongToOpenSaysSoUntilItIsShown() {
        val mayRead = CountDownLatch(1)
        val worker = NoteActivity::class.java.getDeclaredField("worker").apply { isAccessible = true }.get(null) as ExecutorService
        worker.execute { mayRead.await() }
        val activity = open(sample)
        fun message() = contentRoot(activity).find<InkTextView>().filter { it.isShown }.map { it.text.toString() }
        assertTrue("Открываю заметку…" !in message())
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        assertTrue("Открываю заметку…" in message())
        mayRead.countDown()
        waitForPages(activity)
        assertTrue("Открываю заметку…" !in message())
        assertEquals(View.VISIBLE, contentRoot(activity).find<NotePageView>().single().visibility)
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
        waitForSettledPages(first)
        first.onKeyDown(KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_DOWN))
        first.onKeyDown(KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_DOWN))
        val note = io.github.andreygladkov.inknotes.vault.Vault(context).tree!!.listing().notes.single()
        val second = Robolectric.buildActivity(NoteActivity::class.java, NoteActivity.intent(context, note)).setup().get()
        waitForSettledPages(second)
        assertTrue(pageLabel(second).startsWith("3 / "))
    }

    @Test fun theArrowAtTheLeftClosesTheNoteForGood() {
        val activity = open("Text")
        waitForPages(activity)
        val root = contentRoot(activity)
        val back = root.find<InkButton>().single { it.contentDescription == "Назад" }
        val search = root.find<InkButton>().single { it.contentDescription == "Поиск" }
        assertTrue(back.isShown && back.windowLeft() < root.width / 4 && search.windowLeft() > root.width / 2)
        back.performClick()
        assertTrue(activity.isFinishing)
        assertNull(shadowOf(Robolectric.buildActivity(MainActivity::class.java).setup().get()).nextStartedActivity)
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

    @Test fun aLinkOpensItsNoteAtTheSection() {
        val vault = TestVault(temp.root)
        vault.write("Notes/Start.md", "Go to [[Target#Far]]")
        vault.write("Other/Target.md", (1..40).joinToString("\n\n") { "Paragraph $it with some words to fill the page." } + "\n\n## Far\n\nEnd")
        vault.choose(context)
        val listing = vault.treeOf(context).listing()
        val start = Robolectric.buildActivity(NoteActivity::class.java, NoteActivity.intent(context, listing.notes.single { it.name == "Start" })).setup().get()
        waitForPages(start)
        val page = contentRoot(start).find<NotePageView>().single()
        tap(page, page.paddingLeft + 160f, page.paddingTop + 20f)
        val opened = shadowOf(start).nextStartedActivity
        assertEquals(NoteActivity::class.java.name, opened.component?.className)
        val target = Robolectric.buildActivity(NoteActivity::class.java, opened).setup().get()
        waitForPages(target)
        val layout = target.javaClass.getDeclaredField("layout").apply { isAccessible = true }.get(target) as NoteLayout
        val shown = layout.pages[pageLabel(target).substringBefore(" /").toInt() - 1]
        assertTrue(shown.slices.any { "Far" in it.piece.block.anchors }, pageLabel(target))
    }

    @Test fun aMissingLinkSaysSoAndOpensNothing() {
        val activity = open("Go to [[Nowhere]]")
        waitForPages(activity)
        val page = contentRoot(activity).find<NotePageView>().single()
        tap(page, page.paddingLeft + 160f, page.paddingTop + 20f)
        assertNull(shadowOf(activity).nextStartedActivity)
        assertEquals("Заметки «Nowhere» нет", ShadowToast.getTextOfLatestToast())
    }

    @Test fun aLinkToAnotherFileOpensItInAnApp() {
        val vault = TestVault(temp.root)
        vault.write("Notes/Start.md", "[[Manual.pdf]]")
        vault.write("Docs/Manual.pdf", "%PDF")
        vault.choose(context)
        val note = vault.treeOf(context).listing().notes.single()
        val activity = Robolectric.buildActivity(NoteActivity::class.java, NoteActivity.intent(context, note)).setup().get()
        waitForPages(activity)
        val page = contentRoot(activity).find<NotePageView>().single()
        tap(page, page.paddingLeft + 20f, page.paddingTop + 20f)
        val started = shadowOf(activity).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, started.action)
        assertTrue(started.dataString!!.endsWith("Manual.pdf"), started.dataString)
        assertTrue(started.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }

    @Test fun aLinkToAnImageShowsIt() {
        val vault = TestVault(temp.root)
        vault.write("Notes/Start.md", "[[photo.png]]")
        vault.write("Notes/photo.png")
        vault.choose(context)
        val note = vault.treeOf(context).listing().notes.single()
        val activity = Robolectric.buildActivity(NoteActivity::class.java, NoteActivity.intent(context, note)).setup().get()
        waitForPages(activity)
        val page = contentRoot(activity).find<NotePageView>().single()
        tap(page, page.paddingLeft + 20f, page.paddingTop + 20f)
        assertEquals(ImageActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
    }

    @Test fun aLinkToASectionOfTheOpenNoteTurnsToItInPlace() {
        val activity = open("[[Sample#Far]]\n\n" + (1..40).joinToString("\n\n") { "Paragraph $it with some words to fill the page." } + "\n\n## Far\n\nEnd")
        waitForPages(activity)
        val page = contentRoot(activity).find<NotePageView>().single()
        tap(page, page.paddingLeft + 20f, page.paddingTop + 20f)
        assertNull(shadowOf(activity).nextStartedActivity)
        assertTrue(!pageLabel(activity).startsWith("1 / "), pageLabel(activity))
    }

    @Test fun aLinkWhileTheVaultCannotBeListedSaysSo() {
        val vault = TestVault(temp.root)
        vault.write("Notes/Start.md", "Go to [[Plan]]")
        vault.write("Plan.md", "The plan")
        vault.choose(context)
        val note = vault.treeOf(context).listing().notes.single { it.name == "Start" }
        vault.makeUnlistable("")
        val activity = Robolectric.buildActivity(NoteActivity::class.java, NoteActivity.intent(context, note)).setup().get()
        waitForPages(activity)
        val page = contentRoot(activity).find<NotePageView>().single()
        tap(page, page.paddingLeft + 160f, page.paddingTop + 20f)
        assertNull(shadowOf(activity).nextStartedActivity)
        assertEquals("Папка хранилища недоступна. Выберите её снова.", ShadowToast.getTextOfLatestToast())
    }

    @Test fun aTagOpensTheSearchForIt() {
        val activity = open("#work")
        waitForPages(activity)
        val page = contentRoot(activity).find<NotePageView>().single()
        tap(page, page.paddingLeft + 20f, page.paddingTop + 20f)
        val started = shadowOf(activity).nextStartedActivity
        assertEquals(SearchActivity::class.java.name, started.component?.className)
        assertEquals("#work", started.getStringExtra("query"))
    }

    @Test fun tappingABoxTicksItInTheFile() {
        val activity = open("Intro\n\n- [ ] milk\n- [x] bread\n")
        waitForPages(activity)
        val page = contentRoot(activity).find<NotePageView>().single()
        val layout = activity.javaClass.getDeclaredField("layout").apply { isAccessible = true }.get(activity) as NoteLayout
        val milk = layout.pages[0].slices.first { (it.piece.block as? TextBlock)?.task?.line == 2 }
        tap(page, page.paddingLeft + milk.piece.left - 10f, page.paddingTop + milk.contentTop + 10f)
        idleUntil { temp.root.walk().first { it.name == "Sample.md" }.readText() == "Intro\n\n- [x] milk\n- [x] bread\n" }
    }

    @Test fun theMarginBesideABoxTurnsPagesInsteadOfTicking() {
        val activity = open("- [ ] milk\n\n" + sample)
        waitForPages(activity)
        activity.onKeyDown(KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_DOWN))
        activity.onKeyDown(KeyEvent.KEYCODE_VOLUME_UP, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_UP))
        val page = contentRoot(activity).find<NotePageView>().single()
        tap(page, 2f, page.paddingTop + 10f)
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertTrue(temp.root.walk().first { it.name == "Sample.md" }.readText().startsWith("- [ ] milk"))
    }

    @Test fun aNoteNotInUtf8IsNeverRewritten() {
        val vault = TestVault(temp.root)
        val bytes = "- [ ] caf".toByteArray() + byteArrayOf(0xE9.toByte()) + "\n".toByteArray()
        vault.write("Latin.md").writeBytes(bytes)
        vault.choose(context)
        val note = vault.treeOf(context).listing().notes.single()
        val activity = Robolectric.buildActivity(NoteActivity::class.java, NoteActivity.intent(context, note)).setup().get()
        waitForPages(activity)
        val page = contentRoot(activity).find<NotePageView>().single()
        val layout = activity.javaClass.getDeclaredField("layout").apply { isAccessible = true }.get(activity) as NoteLayout
        val box = layout.pages[0].slices.first()
        tap(page, page.paddingLeft + box.piece.left - 10f, page.paddingTop + box.contentTop + 10f)
        idleUntil { ShadowToast.getTextOfLatestToast() == "Заметка не в UTF-8, поэтому здесь не меняется" }
        assertTrue(bytes.contentEquals(vault.root.resolve("Latin.md").readBytes()))
    }

    @Test fun aBoxThatChangedInTheFileIsNotTicked() {
        val activity = open("- [ ] milk\n")
        waitForPages(activity)
        val file = temp.root.walk().first { it.name == "Sample.md" }
        file.writeText("- [x] milk\n")
        val page = contentRoot(activity).find<NotePageView>().single()
        val layout = activity.javaClass.getDeclaredField("layout").apply { isAccessible = true }.get(activity) as NoteLayout
        val milk = layout.pages[0].slices.first()
        tap(page, page.paddingLeft + milk.piece.left - 10f, page.paddingTop + milk.contentTop + 10f)
        idleUntil { ShadowToast.getTextOfLatestToast() == "Заметка изменилась, отметьте ещё раз" }
        assertEquals("- [x] milk\n", file.readText())
    }

    @Test fun backlinksAreListedOnceTheIndexIsReady() {
        val vault = TestVault(temp.root)
        vault.write("Plan.md", "The plan")
        vault.write("Diary.md", "See [[Plan]]")
        vault.choose(context)
        val listing = vault.treeOf(context).listing()
        val activity = Robolectric.buildActivity(NoteActivity::class.java, NoteActivity.intent(context, listing.notes.single { it.name == "Plan" })).setup().get()
        idleUntil {
            val layout = activity.javaClass.getDeclaredField("layout").apply { isAccessible = true }.get(activity) as NoteLayout?
            layout?.pieces?.any { (it.block as? TextBlock)?.text?.toString() == "Ссылаются (1)" } == true
        }
    }

    @Test fun anEmptyNoteSaysSo() {
        val activity = open("---\ntags: []\n---\n")
        idleUntil { contentRoot(activity).find<InkTextView>().any { it.isShown && it.text.toString() == "Заметка пуста" } }
    }

    @Test fun aPageKeyDoesNotBringBackANoteThatIsGone() {
        val activity = open("- [ ] milk\n\n" + sample)
        waitForSettledPages(activity)
        val page = contentRoot(activity).find<NotePageView>().single()
        val layout = activity.javaClass.getDeclaredField("layout").apply { isAccessible = true }.get(activity) as NoteLayout
        val milk = layout.pages[0].slices.first()
        temp.root.walk().first { it.name == "Sample.md" }.delete()
        tap(page, page.paddingLeft + milk.piece.left - 10f, page.paddingTop + milk.contentTop + 10f)
        fun isGone() = contentRoot(activity).find<InkTextView>().any { it.isShown && it.text.toString() == "Эту заметку не удалось открыть" }
        idleUntil { isGone() }
        activity.onKeyDown(KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_DOWN))
        assertTrue(isGone())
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
