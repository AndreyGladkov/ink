package io.github.andreygladkov.inklauncher

import android.app.Application
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.inkPrefs
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
class LauncherPrefsTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val prefs = context.inkPrefs()

    @Test fun outsideARomThereIsNoPackAndNoFrame() {
        assertNull(LauncherPrefs.iconPack(context))
        assertFalse(LauncherPrefs.iconFrame(context))
    }

    @Test fun theRomPackIsUsedUntilTheUserPicks() {
        assertEquals(ROM_PACK, LauncherPrefs.iconPack(prefs, ROM_PACK))
    }

    @Test fun thePackTheUserPickedWinsOverTheRomPack() {
        prefs.edit { putString(LauncherPrefs.ICON_PACK, "user.pack") }
        assertEquals("user.pack", LauncherPrefs.iconPack(prefs, ROM_PACK))
    }

    @Test fun appIconsPickedByTheUserStayOverTheRomPack() {
        prefs.edit { putString(LauncherPrefs.ICON_PACK, LauncherPrefs.NO_ICON_PACK) }
        assertNull(LauncherPrefs.iconPack(prefs, ROM_PACK))
    }

    private companion object {
        const val ROM_PACK = "rom.pack"
    }
}
