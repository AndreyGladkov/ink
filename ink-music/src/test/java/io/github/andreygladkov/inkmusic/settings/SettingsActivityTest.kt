package io.github.andreygladkov.inkmusic.settings

import android.app.Activity
import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.findOnPages
import io.github.andreygladkov.ink.firstOnPages
import io.github.andreygladkov.ink.openTab
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.selectedTab
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkLicenseActivity
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inkmusic.TestMusic
import io.github.andreygladkov.inkmusic.library.MusicFolder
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
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class SettingsActivityTest {
    @get:Rule val temp = TemporaryFolder()
    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Test fun aChosenFolderIsNamedAndCanBeReplaced() {
        val first = TestMusic(temp.root, "Music")
        first.choose(context)
        val activity = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        assertTrue("Папка: Music" in texts(activity))
        assertPureBlackAndWhite(render(contentRoot(activity)))

        val second = TestMusic(temp.root, "Old")
        button(activity, "Выбрать другую папку…").performClick()
        val asked = shadowOf(activity).nextStartedActivityForResult
        assertEquals(Intent.ACTION_OPEN_DOCUMENT_TREE, asked.intent.action)
        shadowOf(activity).receiveResult(asked.intent, Activity.RESULT_OK, second.pickResult())

        assertEquals(second.tree, MusicFolder(context).tree?.uri)
        assertTrue("Папка: Old" in texts(activity))
        assertTrue(context.contentResolver.persistedUriPermissions.none { it.uri == first.tree })
    }

    @Test fun withoutAFolderTheSettingsOfferToChooseOne() {
        val activity = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        assertTrue("Выберите папку с музыкой, чтобы её слушать." in texts(activity))
        button(activity, "Выбрать папку…")
    }

    @Test fun theBooksFolderIsChosenApartFromTheMusic() {
        val music = TestMusic(temp.root, "Music")
        music.choose(context)
        val books = TestMusic(temp.root, "Books")
        val activity = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        assertTrue("Выберите папку с аудиокнигами, чтобы их слушать. Каждая вложенная папка — книга." in texts(activity))

        button(activity, "Выбрать папку…").performClick()
        val asked = shadowOf(activity).nextStartedActivityForResult
        shadowOf(activity).receiveResult(asked.intent, Activity.RESULT_OK, books.pickResult())

        assertEquals(books.tree, MusicFolder(context, MusicFolder.Kind.BOOKS).tree?.uri)
        assertEquals(music.tree, MusicFolder(context).tree?.uri)
        assertTrue("Папка: Books" in texts(activity))
        assertTrue(context.contentResolver.persistedUriPermissions.any { it.uri == music.tree })
    }

    @Test fun aFolderUsedForBothKeepsItsAccessWhenOneMovesOn() {
        val shared = TestMusic(temp.root, "Shared")
        shared.choose(context)
        shared.choose(context, MusicFolder.Kind.BOOKS)
        TestMusic(temp.root, "Books").choose(context, MusicFolder.Kind.BOOKS)
        assertTrue(context.contentResolver.persistedUriPermissions.any { it.uri == shared.tree })
    }

    @Test fun theMusicTabOpensFirst() {
        val activity = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        assertEquals("Музыка", selectedTab(activity))
    }

    @Test fun aboutListsMedia3WithItsLicense() {
        val activity = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        openTab(activity, "О приложении")
        assertTrue(contentRoot(activity).findOnPages<InkTextView>().any { "не ходит в интернет" in it.text })
        contentRoot(activity).firstOnPages<InkButton> { it.text.toString().startsWith("AndroidX Media3") }.performClick()
        val license = Robolectric.buildActivity(InkLicenseActivity::class.java, shadowOf(activity).nextStartedActivity).setup().get()
        assertTrue(contentRoot(license).findOnPages<InkTextView>().joinToString("\n") { it.text.toString() }.contains("Apache License"))
    }

    private fun texts(activity: SettingsActivity) = contentRoot(activity).findOnPages<InkTextView>().map { it.text.toString() }

    private fun button(activity: SettingsActivity, label: String) = contentRoot(activity).firstOnPages<InkButton> { it.text.toString() == label }
}
