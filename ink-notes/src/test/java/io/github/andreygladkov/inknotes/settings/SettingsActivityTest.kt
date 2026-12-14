package io.github.andreygladkov.inknotes.settings

import android.app.Activity
import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.findOnPages
import io.github.andreygladkov.ink.firstOnPages
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.openTab
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkLicenseActivity
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inknotes.vault.TestVault
import io.github.andreygladkov.inknotes.vault.Vault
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

    @Test fun aChosenVaultIsNamedAndCanBeReplaced() {
        val first = TestVault(temp.root, "Work")
        first.choose(context)
        val activity = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        assertTrue("Папка: Work" in texts(activity))
        assertPureBlackAndWhite(render(contentRoot(activity)))

        val second = TestVault(temp.root, "Home")
        button(activity, "Выбрать другое хранилище…").performClick()
        val asked = shadowOf(activity).nextStartedActivityForResult
        assertEquals(Intent.ACTION_OPEN_DOCUMENT_TREE, asked.intent.action)
        shadowOf(activity).receiveResult(asked.intent, Activity.RESULT_OK, second.pickResult())

        assertEquals(second.tree, Vault(context).tree?.uri)
        assertTrue("Папка: Home" in texts(activity))
        assertTrue(context.contentResolver.persistedUriPermissions.none { it.uri == first.tree })
    }

    @Test fun withoutAVaultTheSettingsOfferToChooseOne() {
        val activity = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        assertTrue("Выберите папку хранилища Obsidian, чтобы читать заметки." in texts(activity))
        button(activity, "Выбрать хранилище…")
    }

    @Test fun aboutListsTheMarkdownParserWithItsLicense() {
        val about = Robolectric.buildActivity(SettingsActivity::class.java).setup().get().also { openTab(it, "О приложении") }
        contentRoot(about).firstOnPages<InkButton> { it.text.toString().startsWith("commonmark-java") }.performClick()
        val license = Robolectric.buildActivity(InkLicenseActivity::class.java, shadowOf(about).nextStartedActivity).setup().get()
        assertTrue(contentRoot(license).findOnPages<InkTextView>().joinToString("\n") { it.text.toString() }.contains("Copyright (c) 2015, Atlassian Pty Ltd"))
    }

    private fun texts(activity: SettingsActivity) = contentRoot(activity).findOnPages<InkTextView>().map { it.text.toString() }

    private fun button(activity: SettingsActivity, label: String) = contentRoot(activity).firstOnPages<InkButton> { it.text.toString() == label }
}
