package io.github.andreygladkov.inklauncher.apps

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.idleUntil
import io.github.andreygladkov.inklauncher.home.AppKey
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
class AppCatalogTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val catalog = AppCatalog(context)
    private val mail = AppKey("com.mail", "com.mail.Inbox")
    private val chat = AppKey("com.chat", "com.chat.Main")
    private val maps = AppKey("org.maps", "org.maps.Map")

    @Test fun aReloadKeepsServingTheOldListUntilTheNewOneIsReadOffTheMainThread() {
        install(mail, "Почта")
        assertEquals(listOf("Почта"), labels())
        var reloaded = false
        catalog.onReloaded = { reloaded = true }
        install(chat, "Чат")
        catalog.reload()
        Thread.sleep(200)
        assertEquals(listOf("Почта"), labels())
        idleUntil { reloaded }
        assertEquals(listOf("Почта", "Чат"), labels())
    }

    @Test fun aBurstOfReloadsEndsInOneCallbackWithTheLatestApps() {
        install(mail, "Почта")
        var reloads = 0
        catalog.onReloaded = { reloads++ }
        catalog.reload()
        install(chat, "Чат")
        catalog.reload()
        install(maps, "Карты")
        catalog.reload()
        idleUntil { reloads > 0 }
        Thread.sleep(200)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1, reloads)
        assertEquals(listOf("Карты", "Почта", "Чат"), labels())
    }

    private fun labels() = catalog.apps().map { it.label }

    private fun install(key: AppKey, label: String) {
        val pm = shadowOf(context.packageManager)
        pm.installPackage(PackageInfo().apply {
            packageName = key.packageName
            applicationInfo = ApplicationInfo().apply {
                packageName = key.packageName
                nonLocalizedLabel = label
            }
        })
        val component = ComponentName(key.packageName, key.className)
        pm.addActivityIfNotPresent(component).nonLocalizedLabel = label
        pm.addIntentFilterForActivity(component, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
    }
}
