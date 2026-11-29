package io.github.andreygladkov.inknotes.note

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.findOnPages
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inknotes.vault.TestVault
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = A9_QUALIFIERS)
class NoteActivityTest {
    @get:Rule val temp = TemporaryFolder()
    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Test fun aNoteShowsItsNameAndText() {
        val vault = TestVault(temp.root)
        vault.write("Projects/Plan.md", "# План\n\nПервый шаг\n")
        vault.choose(context)
        val note = vault.treeOf(context).listing().notes.single()
        val activity = Robolectric.buildActivity(NoteActivity::class.java, NoteActivity.intent(context, note)).setup().get()
        val texts = contentRoot(activity).findOnPages<InkTextView>().map { it.text.toString() }
        assertTrue("Plan" in texts)
        assertTrue("# План" in texts)
        assertTrue("Первый шаг" in texts)
    }

    @Test fun aNoteThatCannotBeReadSaysSo() {
        val vault = TestVault(temp.root)
        vault.write("Plan.md")
        vault.choose(context)
        val note = vault.treeOf(context).listing().notes.single()
        vault.root.resolve("Plan.md").delete()
        val activity = Robolectric.buildActivity(NoteActivity::class.java, NoteActivity.intent(context, note)).setup().get()
        assertTrue("Эту заметку не удалось открыть" in contentRoot(activity).findOnPages<InkTextView>().map { it.text.toString() })
    }
}
