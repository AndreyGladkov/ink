package io.github.andreygladkov.inknotes.browse

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.idleUntil
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inknotes.vault.TestVault
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class FolderActivityTest {
    @get:Rule val temp = TemporaryFolder()
    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Test fun aFolderShowsItsOwnFoldersAndNotesUnderItsName() {
        val vault = TestVault(temp.root)
        vault.write("Projects/Ink/Plan.md")
        vault.write("Projects/Idea 10.md")
        vault.write("Projects/Idea 2.md")
        vault.write("Inbox.md")
        vault.choose(context)
        val activity = Robolectric.buildActivity(FolderActivity::class.java, FolderActivity.intent(context, "Projects")).setup().get()
        idleUntil { rows(activity).isNotEmpty() }
        assertEquals(listOf("Ink ›", "Idea 2", "Idea 10"), rows(activity))
        assertTrue(contentRoot(activity).find<InkTextView>().any { it.text.toString() == "Projects" })
        assertPureBlackAndWhite(render(contentRoot(activity)))
    }

    @Test fun anEmptyFolderSaysSo() {
        val vault = TestVault(temp.root)
        vault.folder("Empty")
        vault.choose(context)
        val activity = Robolectric.buildActivity(FolderActivity::class.java, FolderActivity.intent(context, "Empty")).setup().get()
        idleUntil { contentRoot(activity).find<InkTextView>().any { it.isShown && it.text.toString() == "Здесь нет заметок" } }
    }

    @Test fun aFolderThatIsGoneCloses() {
        val vault = TestVault(temp.root)
        vault.write("Inbox.md")
        vault.choose(context)
        val activity = Robolectric.buildActivity(FolderActivity::class.java, FolderActivity.intent(context, "Gone")).setup().get()
        idleUntil { activity.isFinishing }
    }

    private fun rows(activity: FolderActivity) =
        contentRoot(activity).find<InkButton>().filter { it.isShown && it.icon == 0 && !it.text.isNullOrEmpty() }.map { it.text.toString() }
}
