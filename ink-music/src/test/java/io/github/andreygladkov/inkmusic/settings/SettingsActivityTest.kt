package io.github.andreygladkov.inkmusic.settings

import android.app.Activity
import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.descendants
import io.github.andreygladkov.ink.eink.InkPixels
import io.github.andreygladkov.ink.findOnPages
import io.github.andreygladkov.ink.firstOnPages
import io.github.andreygladkov.ink.idleUntil
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.inkPrefs
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkChoiceRow
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inkmusic.TestMusic
import io.github.andreygladkov.inkmusic.library.Libraries
import io.github.andreygladkov.inkmusic.library.MusicFolder
import io.github.andreygladkov.inkmusic.library.TagIndex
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
import kotlin.test.assertFalse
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

    @Test fun theLibraryIsReadAgainFromTheSettings() {
        TestMusic(temp.root, "Music").apply { write("a.mp3") }.choose(context)
        val activity = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        button(activity, "Перечитать библиотеку").performClick()
        assertTrue(Libraries.music.isReindexing)
        idleUntil { !Libraries.music.isWalking && !TagIndex.music.isUpdating }
        idleUntil { "Перечитываю библиотеку…" !in texts(activity) }
        button(activity, "Перечитать библиотеку")
    }

    @Test fun thePixelStyleIsOnUntilTurnedOffInTheDisplaySettings() {
        val activity = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        assertTrue(InkPixels.isOn)
        val row = contentRoot(activity).firstOnPages<InkChoiceRow<*>> { it.title() == "Пиксельный стиль" }
        descendants(row).filterIsInstance<InkButton>().single { it.text.toString() == "Выкл" }.performClick()
        assertFalse(InkPixels.isOn)
        assertFalse(context.inkPrefs().getBoolean(InkPixels.PREF_PIXELS, true))
    }

    @Test fun aboutListsThePixelFontWithItsLicense() {
        val about = Robolectric.buildActivity(AboutActivity::class.java).setup().get()
        contentRoot(about).firstOnPages<InkButton> { it.text.toString().startsWith("Шрифт Press Start 2P") }.performClick()
        val license = Robolectric.buildActivity(AboutActivity::class.java, shadowOf(about).nextStartedActivity).setup().get()
        assertTrue(contentRoot(license).findOnPages<InkTextView>().joinToString("\n") { it.text.toString() }.contains("Press Start 2P Project Authors"))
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

    @Test fun aboutListsMedia3WithItsLicense() {
        val about = Robolectric.buildActivity(AboutActivity::class.java).setup().get()
        assertTrue(contentRoot(about).findOnPages<InkTextView>().any { "не ходит в интернет" in it.text })
        contentRoot(about).firstOnPages<InkButton> { it.text.toString().startsWith("AndroidX Media3") }.performClick()
        val license = Robolectric.buildActivity(AboutActivity::class.java, shadowOf(about).nextStartedActivity).setup().get()
        assertTrue(contentRoot(license).findOnPages<InkTextView>().joinToString("\n") { it.text.toString() }.contains("Apache License"))
    }

    private fun InkChoiceRow<*>.title() = descendants(this).filterIsInstance<InkTextView>().firstOrNull { it !is InkButton }?.text?.toString()

    private fun texts(activity: SettingsActivity) = contentRoot(activity).findOnPages<InkTextView>().map { it.text.toString() }

    private fun button(activity: SettingsActivity, label: String) = contentRoot(activity).firstOnPages<InkButton> { it.text.toString() == label }
}
