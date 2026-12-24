package io.github.andreygladkov.inknotes.browse

import android.app.Application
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
        assertEquals(listOf("Ink\u00A0›", "Idea 2", "Idea 10"), rows(activity))
        assertTrue(contentRoot(activity).find<InkTextView>().any { it.text.toString() == "Projects" })
        assertPureBlackAndWhite(render(contentRoot(activity)))
    }

    @Test fun theArrowOfAFolderStaysWithTheEndOfItsName() {
        val vault = TestVault(temp.root)
        vault.write("Projects/Рецепты бабушки Константины из Преображенского района/Plan.md")
        vault.choose(context)
        val activity = Robolectric.buildActivity(FolderActivity::class.java, FolderActivity.intent(context, "Projects")).setup().get()
        idleUntil { rows(activity).isNotEmpty() }
        val row = contentRoot(activity).find<InkButton>().first { it.isShown && it.text.endsWith("›") }
        for (width in 300..800 step 4) {
            row.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED)
            val lastLine = row.text.substring(row.layout.getLineStart(row.lineCount - 1))
            assertTrue(lastLine.length > 3, "$width: '$lastLine'")
        }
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
