package io.github.andreygladkov.inknotes

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.view.View
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.idleUntil
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.selectedTab
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkTabBar
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inknotes.browse.FolderActivity
import io.github.andreygladkov.inknotes.note.NoteActivity
import io.github.andreygladkov.inknotes.search.SearchActivity
import io.github.andreygladkov.inknotes.settings.SettingsActivity
import io.github.andreygladkov.inknotes.vault.TestVault
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class MainActivityTest {
    @get:Rule val temp = TemporaryFolder()
    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Test fun withoutAVaultTheUserIsAskedToChooseOne() {
        val vault = TestVault(temp.root, "Obsidian")
        vault.write("Inbox.md")
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        assertTrue("Выберите папку хранилища Obsidian, чтобы читать заметки." in visibleTexts(activity))
        assertTrue(contentRoot(activity).find<View>().none { it.isShown && it.contentDescription in listOf("Предыдущая вкладка", "Следующая вкладка") })
        assertPureBlackAndWhite(render(contentRoot(activity)))

        button(activity, "Выбрать хранилище…").performClick()
        val asked = shadowOf(activity).nextStartedActivityForResult
        assertEquals(Intent.ACTION_OPEN_DOCUMENT_TREE, asked.intent.action)
        shadowOf(activity).receiveResult(asked.intent, Activity.RESULT_OK, vault.pickResult())

        idleUntil { "Inbox" in rows(activity) }
        assertEquals("Папки", selectedTab(activity))
    }

    @Test fun theRootShowsFoldersFirstThenNotes() {
        val vault = TestVault(temp.root)
        vault.write("Zettel.md")
        vault.write("Alpha.md")
        vault.write("Projects/Plan.md")
        vault.folder("Archive")
        vault.choose(context)
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        idleUntil { rows(activity).isNotEmpty() }
        assertEquals(listOf("Archive\u00A0›", "Projects\u00A0›", "Alpha", "Zettel"), rows(activity))
        assertPureBlackAndWhite(render(contentRoot(activity)))
    }

    @Test fun aFolderAndANoteOpenTheirScreens() {
        val vault = TestVault(temp.root)
        vault.write("Projects/Plan.md")
        vault.write("Inbox.md")
        vault.choose(context)
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        idleUntil { rows(activity).isNotEmpty() }

        row(activity, "Projects\u00A0›").performClick()
        val folder = shadowOf(activity).nextStartedActivity
        assertEquals(FolderActivity::class.java.name, folder.component?.className)

        row(activity, "Inbox").performClick()
        val note = shadowOf(activity).nextStartedActivity
        assertEquals(NoteActivity::class.java.name, note.component?.className)
    }

    @Test fun recentNotesShowTheirFolderAndWhenTheyChanged() {
        val vault = TestVault(temp.root)
        val yesterday = ZonedDateTime.now().minusDays(1).toInstant().toEpochMilli()
        vault.write("Projects/Plan.md", modified = yesterday)
        vault.write("Old.md", modified = yesterday - 400L * 24 * 60 * 60 * 1000)
        vault.choose(context)
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        idleUntil { rows(activity).isNotEmpty() }

        tab(activity, Tab.RECENT)
        assertEquals("Недавние", selectedTab(activity))
        val recent = rows(activity)
        assertEquals("Plan\nProjects · вчера", recent.first())
        assertTrue(recent[1].startsWith("Old\n"))
        assertPureBlackAndWhite(render(contentRoot(activity)))
    }

    @Test fun theLastTabIsOpenedAgain() {
        val vault = TestVault(temp.root)
        vault.write("Inbox.md")
        vault.choose(context)
        val first = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        tab(first, Tab.RECENT)
        val second = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        idleUntil { rows(second).isNotEmpty() }
        assertEquals("Недавние", selectedTab(second))
    }

    @Test fun aVaultThatCannotBeReadAsksToChooseAgain() {
        val vault = TestVault(temp.root)
        vault.choose(context)
        vault.root.deleteRecursively()
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        idleUntil { "Папка хранилища недоступна. Выберите её снова." in visibleTexts(activity) }
        assertTrue(button(activity, "Выбрать хранилище…").isShown)
    }

    private fun tab(activity: MainActivity, tab: Tab) {
        @Suppress("UNCHECKED_CAST")
        val bar = contentRoot(activity).find<InkTabBar<*>>().single() as InkTabBar<Tab>
        bar.select(tab)
        idleUntil { bar.selected == tab }
    }

    @Test fun searchAndSettingsSitInThePageRowUnderTheTabs() {
        val vault = TestVault(temp.root)
        vault.write("Inbox.md")
        vault.choose(context)
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        idleUntil { rows(activity).isNotEmpty() }
        val root = contentRoot(activity)
        render(root)
        assertTrue(root.find<InkTextView>().none { it.tag == "ink_header_title" })
        val top = { view: View -> IntArray(2).also(view::getLocationInWindow)[1] }
        val tabs = root.find<InkTabBar<*>>().single()
        val search = root.find<InkButton>().single { it.isShown && it.contentDescription == "Поиск" }
        val settings = root.find<InkButton>().single { it.isShown && it.contentDescription == "Настройки" }
        assertTrue(top(search) > top(tabs) && top(settings) > top(tabs))
        search.performClick()
        assertEquals(SearchActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
        settings.performClick()
        assertEquals(SettingsActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
    }

    private fun visibleTexts(activity: MainActivity) = contentRoot(activity).find<InkTextView>().filter { it.isShown }.map { it.text.toString() }

    private fun rows(activity: MainActivity) =
        contentRoot(activity).find<InkButton>().filter { it.isShown && it.icon == 0 && !it.text.isNullOrEmpty() }.map { it.text.toString() }
            .filter { it != "Выбрать хранилище…" }

    private fun row(activity: MainActivity, text: String) = contentRoot(activity).find<InkButton>().first { it.isShown && it.text.toString() == text }

    private fun button(activity: MainActivity, label: String) = contentRoot(activity).find<InkButton>().first { it.text.toString() == label }
}
