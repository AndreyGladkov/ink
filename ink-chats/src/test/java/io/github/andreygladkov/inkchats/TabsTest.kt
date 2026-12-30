package io.github.andreygladkov.inkchats

import android.app.Activity
import android.graphics.Rect
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.SMALL_HEIGHT
import io.github.andreygladkov.ink.SMALL_QUALIFIERS
import io.github.andreygladkov.ink.SMALL_WIDTH
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.inkPrefs
import io.github.andreygladkov.ink.letQuestionBeRead
import io.github.andreygladkov.ink.menuItem
import io.github.andreygladkov.ink.openMenu
import io.github.andreygladkov.ink.openTab
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.selectedTab
import io.github.andreygladkov.ink.tabBar
import io.github.andreygladkov.ink.tabLabels
import io.github.andreygladkov.ink.ui.ConversationRow
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkEditText
import io.github.andreygladkov.ink.ui.InkPagedList
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.ui.InkToggleRow
import io.github.andreygladkov.inkchats.chats.MainActivity
import io.github.andreygladkov.inkchats.tabs.ChatTab
import io.github.andreygladkov.inkchats.tabs.Favorites
import io.github.andreygladkov.inkchats.tabs.FolderEdit
import io.github.andreygladkov.inkchats.tabs.FolderIcons
import io.github.andreygladkov.inkchats.tabs.IconGrid
import io.github.andreygladkov.inkchats.tabs.TabEditActivity
import io.github.andreygladkov.inkchats.tabs.TabOrder
import io.github.andreygladkov.inkchats.tabs.TabsActivity
import org.drinkless.tdlib.TdApi
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = TestChatsApp::class, qualifiers = A9_QUALIFIERS)
class TabsTest {
    private val telegram = TestChatsApp.connected()
    private val me = 1L
    private val bot = 13L

    init {
        telegram.update(TdApi.UpdateOption("my_id", TdApi.OptionValueInteger(me)))
        telegram.update(TdApi.UpdateUser(Samples.user(bot, "Погода").apply { type = TdApi.UserTypeBot() }))
        add(Samples.privateChat(order = 9))
        add(Samples.chat(me, "Мое Имя", TdApi.ChatTypePrivate(me), 8))
        add(Samples.chat(bot, "Погода", TdApi.ChatTypePrivate(bot), 7))
        add(Samples.chat(Samples.GROUP, "Дача", TdApi.ChatTypeSupergroup(100, false), 6, unread = 3))
        add(Samples.chat(Samples.CHANNEL, "Новости", TdApi.ChatTypeSupergroup(200, true), 5))
        telegram.authorize(TdApi.AuthorizationStateReady())
    }

    private fun add(chat: TdApi.Chat) = telegram.update(TdApi.UpdateNewChat(chat))

    private fun name(text: String) = TdApi.ChatFolderName(TdApi.FormattedText(text, emptyArray()), false)

    private fun folders(vararg folders: Pair<Int, String>) = telegram.update(
        TdApi.UpdateChatFolders(folders.map { TdApi.ChatFolderInfo(it.first, name(it.second), null, -1, false, false) }.toTypedArray(), 0, false))

    private fun put(chatId: Long, folder: Int, order: Long = 1) =
        telegram.update(TdApi.UpdateChatPosition(chatId, TdApi.ChatPosition(TdApi.ChatListFolder(folder), order, false, null)))

    private fun settle(activity: Activity, width: Int = 824, height: Int = 1648): ViewGroup = contentRoot(activity).also {
        repeat(3) { _ ->
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
            render(it, width, height)
        }
    }

    private fun main() = Robolectric.buildActivity(MainActivity::class.java).setup().get().also(::settle)

    private fun edit(tab: ChatTab?) = Robolectric.buildActivity(TabEditActivity::class.java,
        tab?.let { TabEditActivity.intent(TestChatsApp.get(), it) } ?: TabEditActivity.create(TestChatsApp.get())).setup().get().also(::settle)

    private fun ViewGroup.titles() = find<ConversationRow>().map { it.title.title }

    private fun ViewGroup.row(title: String) = find<ConversationRow>().single { it.title.title == title }

    private fun ViewGroup.save() = find<InkButton>().single { it.contentDescription == "Сохранить" }.performClick()

    @Test
    fun `each tab shows its own chats`() {
        folders(5 to "Семья")
        put(Samples.GROUP, 5)
        Favorites.set(TestChatsApp.get(), setOf(Samples.CHANNEL))
        val activity = main()
        assertEquals(listOf("Все", "Избранное", "Личные", "Семья", "Группы", "Каналы"), tabLabels(activity))
        fun on(tab: String): List<String> {
            openTab(activity, tab)
            return settle(activity).titles()
        }
        assertEquals(listOf("Анна", "Сохранённые сообщения", "Погода", "Дача", "Новости"), settle(activity).titles())
        assertEquals(listOf("Сохранённые сообщения", "Новости"), on("Избранное"))
        assertEquals(listOf("Анна"), on("Личные"))
        assertEquals(listOf("Дача"), on("Семья"))
        assertEquals(listOf("Дача"), on("Группы"))
        assertEquals(listOf("Новости"), on("Каналы"))
        assertDrawnBlackAndWhite(contentRoot(activity))
    }

    @Test
    fun `back returns to all chats`() {
        val activity = main()
        openTab(activity, "Группы")
        @Suppress("DEPRECATION") activity.onBackPressed()
        assertEquals("Все", selectedTab(activity))
        assertFalse(activity.isFinishing)
    }

    @Test
    fun `a folder made on another device appears, and one deleted there gives way to all chats`() {
        val activity = main()
        folders(5 to "Семья")
        put(Samples.GROUP, 5)
        openTab(activity, "Семья")
        assertEquals(listOf("Дача"), settle(activity).titles())
        folders()
        assertEquals("Все", selectedTab(activity))
        assertEquals(5, settle(activity).titles().size)
    }

    @Test
    fun `deleting a tab asks first and leaves its chats`() {
        folders(5 to "Семья")
        val activity = main()
        openTab(activity, "Семья")
        val item = contentRoot(activity).menuItem("Удалить вкладку")
        item.performClick()
        assertTrue(telegram.sent<TdApi.DeleteChatFolder>().isEmpty())
        letQuestionBeRead()
        item.performClick()
        val deleted = telegram.sent<TdApi.DeleteChatFolder>().single()
        assertEquals(5 to 0, deleted.chatFolderId to deleted.leaveChatIds.size)
    }

    @Test
    fun `only tabs of chosen chats can be edited`() {
        val activity = main()
        fun actions() = contentRoot(activity).openMenu().map { it.text.toString() }
        assertEquals(listOf("Поиск", "Новая вкладка", "Настроить вкладки"), actions())
        openTab(activity, "Избранное")
        assertEquals(listOf("Поиск", "Изменить вкладку", "Новая вкладка", "Настроить вкладки"), actions())
    }

    @Test
    fun `a new tab takes a name and the ticked chats`() {
        val root = contentRoot(edit(null))
        root.save()
        assertTrue(root.find<InkTextView>().any { it.isShown && it.text.toString() == "Дайте вкладке название" })
        root.find<InkEditText>().single { it.contentDescription == "Название вкладки" }.setText("Семья")
        root.save()
        assertTrue(telegram.sent<TdApi.CreateChatFolder>().isEmpty())
        root.row("Дача").performClick()
        root.find<InkEditText>().single { it.contentDescription == "Найти чат" }.setText("анн")
        assertEquals(listOf("Анна"), root.titles())
        root.row("Анна").performClick()
        root.save()
        val folder = telegram.sent<TdApi.CreateChatFolder>().single().folder
        assertEquals("Семья", folder.name.text.text)
        assertEquals(-1, folder.colorId)
        assertEquals(setOf(Samples.GROUP, Samples.ANNA), folder.includedChatIds.toSet())
    }

    @Test
    fun `editing a folder starts from its chats`() {
        folders(5 to "Семья")
        put(Samples.GROUP, 5)
        telegram.answer = { if (it is TdApi.GetChatFolder) FolderEdit.create("Семья", setOf(Samples.GROUP)) else null }
        val activity = edit(ChatTab.Folder(5, "Семья"))
        val root = contentRoot(activity)
        assertEquals("Дача", root.titles().first())
        assertEquals(listOf(true, false), listOf("Дача", "Новости").map { root.row(it).picked })
        root.row("Дача").performClick()
        root.row("Новости").performClick()
        root.save()
        assertEquals(listOf(Samples.CHANNEL), telegram.sent<TdApi.EditChatFolder>().single().folder.includedChatIds.toList())
        assertTrue(activity.isFinishing)
    }

    @Test
    fun `a name with emoji is kept whole while the chats are edited`() {
        val family = "👨‍👩‍👧 Семья"
        folders(5 to family)
        telegram.answer = { if (it is TdApi.GetChatFolder) FolderEdit.create(family, setOf(Samples.GROUP)) else null }
        val root = contentRoot(edit(ChatTab.Folder(5, family)))
        root.row("Новости").performClick()
        root.save()
        assertEquals(family, telegram.sent<TdApi.EditChatFolder>().single().folder.name.text.text)
        root.find<InkEditText>().single { it.contentDescription == "Название вкладки" }.run {
            setText("очень длинное имя")
            assertEquals("очень длинно", text.toString())
        }
    }

    @Test
    fun `a slow save is sent once and may be repeated after a refusal`() {
        var answer: ((TdApi.Object) -> Unit)? = null
        telegram.hold = { query, onResult -> (query is TdApi.CreateChatFolder).also { if (it) answer = onResult } }
        val activity = edit(null)
        val root = contentRoot(activity)
        root.find<InkEditText>().single { it.contentDescription == "Название вкладки" }.setText("Семья")
        root.row("Дача").performClick()
        root.save()
        root.save()
        assertEquals(1, telegram.sent<TdApi.CreateChatFolder>().size)
        answer!!(TdApi.Error(400, "too many"))
        root.save()
        assertEquals(2, telegram.sent<TdApi.CreateChatFolder>().size)
        assertFalse(activity.isFinishing)
    }

    @Test
    fun `an editor restored before the login is back waits for it and keeps what was entered`() {
        val first = Robolectric.buildActivity(TabEditActivity::class.java, TabEditActivity.create(TestChatsApp.get())).setup()
        settle(first.get())
        contentRoot(first.get()).find<InkEditText>().single { it.contentDescription == "Название вкладки" }.setText("Семья")
        contentRoot(first.get()).row("Дача").performClick()
        val saved = Bundle().also { first.saveInstanceState(it) }
        telegram.authorize(TdApi.AuthorizationStateWaitTdlibParameters())
        telegram.sent.clear()
        val second = Robolectric.buildActivity(TabEditActivity::class.java, TabEditActivity.create(TestChatsApp.get())).setup(saved).get()
        settle(second)
        assertTrue(telegram.sent<TdApi.LoadChats>().isEmpty())
        telegram.authorize(TdApi.AuthorizationStateReady())
        settle(second)
        assertEquals(true, contentRoot(second).row("Дача").picked)
        contentRoot(second).save()
        assertEquals("Семья", telegram.sent<TdApi.CreateChatFolder>().single().folder.name.text.text)
    }

    @Test
    fun `a tab goes on loading after another tab's list has ended`() {
        folders(5 to "Семья")
        val waiting = mutableListOf<Pair<TdApi.LoadChats, (TdApi.Object) -> Unit>>()
        telegram.hold = { query, onResult -> (query is TdApi.LoadChats).also { if (query is TdApi.LoadChats) waiting += query to onResult } }
        val activity = main()
        waiting.removeAt(0).second(TdApi.Ok())
        waiting.clear()
        openTab(activity, "Семья")
        settle(activity)
        openTab(activity, "Каналы")
        settle(activity)
        waiting.toList().also { waiting.clear() }.forEach { it.second(TdApi.Error(404, "Not Found")) }
        assertTrue(waiting.any { it.first.chatList is TdApi.ChatListMain } || telegram.sent<TdApi.LoadChats>().last().chatList is TdApi.ChatListMain)
    }

    @Test
    fun `a scrolled tab with nothing to show loads on until the end`() {
        TestChatsApp.get().inkPrefs().edit().putBoolean(InkPagedList.PREF_SCROLL, true).commit()
        var left = 4
        telegram.hold = { query, onResult ->
            (query is TdApi.LoadChats).also { if (it) Handler(Looper.getMainLooper()).post { onResult(if (left-- > 0) TdApi.Ok() else TdApi.Error(404, "Not Found")) } }
        }
        telegram.update(TdApi.UpdateChatPosition(Samples.CHANNEL, TdApi.ChatPosition(TdApi.ChatListMain(), 0, false, null)))
        val activity = main()
        openTab(activity, "Каналы")
        settle(activity)
        assertTrue(left < 0)
        assertTrue(contentRoot(activity).find<InkTextView>().none { it.isShown && it.text.toString() == "Загрузка…" })
    }

    private fun arranging() = Robolectric.buildActivity(TabsActivity::class.java).setup().get().also(::settle)

    private fun ViewGroup.raise(tab: String) = find<InkButton>().single { it.contentDescription == "Поднять «$tab» выше" }.performClick()

    private fun ViewGroup.toggle(tab: String) = find<InkToggleRow>().single { it.contentDescription == tab }.performClick()

    @Test
    fun `tabs are moved up and hidden, and the main screen follows on return`() {
        folders(5 to "Семья")
        val main = Robolectric.buildActivity(MainActivity::class.java).setup()
        settle(main.get())
        openTab(main.get(), "Группы")
        main.pause()
        val activity = arranging()
        repeat(3) {
            contentRoot(activity).raise("Семья")
            settle(activity)
        }
        contentRoot(activity).toggle("Группы")
        contentRoot(activity).toggle("Избранное")
        assertTrue(contentRoot(activity).find<InkToggleRow>().none { it.contentDescription == "Все" })
        assertDrawnBlackAndWhite(contentRoot(activity))
        main.resume()
        settle(main.get())
        assertEquals(listOf("Семья", "Все", "Личные", "Каналы"), tabLabels(main.get()))
        assertEquals("Семья", selectedTab(main.get()))
        contentRoot(activity).toggle("Избранное")
        assertEquals(listOf("Семья", "Все", "Избранное", "Личные", "Каналы"), TabOrder.shown(activity, activity.session.chats).map { it.label(activity) })
    }

    @Test
    fun `the app opens on the first tab and back returns to it`() {
        val app = TestChatsApp.get()
        val before = Robolectric.buildActivity(MainActivity::class.java).setup()
        settle(before.get())
        assertEquals("Все", selectedTab(before.get()))
        before.pause()
        repeat(2) { TabOrder.moveUp(app, app.session.chats, ChatTab.Kind.PRIVATE) }
        before.resume()
        assertEquals(listOf("Анна"), settle(before.get()).titles())

        val activity = main()
        assertEquals("Личные", selectedTab(activity))
        openTab(activity, "Все")
        @Suppress("DEPRECATION") activity.onBackPressed()
        assertEquals("Личные", selectedTab(activity))
        assertEquals(listOf("Анна"), settle(activity).titles())
        assertFalse(activity.isFinishing)
        @Suppress("DEPRECATION") activity.onBackPressed()
        assertTrue(activity.isFinishing)
    }

    @Test
    fun `a folder put first is opened once Telegram tells of it, unless another tab was chosen`() {
        val app = TestChatsApp.get()
        folders(5 to "Семья")
        repeat(3) { TabOrder.moveUp(app, app.session.chats, ChatTab.Folder(5, "Семья")) }
        folders()
        val waiting = main()
        val chosen = main()
        openTab(chosen, "Группы")
        folders(5 to "Семья")
        assertEquals(listOf("Семья", "Группы"), listOf(waiting, chosen).map(::selectedTab))
    }

    @Test
    fun `a new folder takes its usual place and a late one keeps the place it was given`() {
        val app = TestChatsApp.get()
        fun names() = TabOrder.all(app, app.session.chats).map { it.label(app) }
        folders(5 to "Семья")
        TabOrder.moveUp(app, app.session.chats, ChatTab.Folder(5, "Семья"))
        folders()
        TabOrder.moveUp(app, app.session.chats, ChatTab.Kind.CHANNELS)
        assertEquals(listOf("Все", "Избранное", "Личные", "Каналы", "Группы"), names())
        folders(5 to "Семья", 6 to "Работа")
        assertEquals(listOf("Все", "Избранное", "Семья", "Работа", "Личные", "Каналы", "Группы"), names())
    }

    @Test
    fun `logging out brings the tabs back to their usual order`() {
        val app = TestChatsApp.get()
        TabOrder.moveUp(app, app.session.chats, ChatTab.Kind.CHANNELS)
        TabOrder.setHidden(app, ChatTab.Kind.GROUPS, true)
        telegram.authorize(TdApi.AuthorizationStateLoggingOut())
        assertEquals(ChatTab.Kind.entries.toList<ChatTab>(), TabOrder.shown(app, app.session.chats))
    }

    @Test
    fun `favorites are kept on the phone`() {
        val root = contentRoot(edit(ChatTab.Kind.FAVORITES))
        assertFalse("Сохранённые сообщения" in root.titles())
        root.row("Дача").performClick()
        root.save()
        assertEquals(setOf(Samples.GROUP), Favorites.get(TestChatsApp.get()))
    }

    @Test
    fun `a chat leaves a folder made by a rule only by being excluded`() {
        val byRule = FolderEdit.create("Все группы", emptySet()).apply {
            includeGroups = true
            pinnedChatIds = longArrayOf(1)
        }
        val edited = FolderEdit.apply(byRule, "Все группы", mapOf(1L to false, 2L to true))
        assertEquals(listOf(emptyList(), listOf(2L), listOf(1L)), listOf(edited.pinnedChatIds, edited.includedChatIds, edited.excludedChatIds).map { it.toList() })
        assertEquals(listOf(1L) to emptyList(), byRule.pinnedChatIds.toList() to byRule.includedChatIds.toList())
        val returned = FolderEdit.apply(edited, "Группы", mapOf(1L to true))
        assertEquals(listOf(2L, 1L) to emptyList(), returned.includedChatIds.toList() to returned.excludedChatIds.toList())
        assertEquals("Группы" to true, returned.name.text.text to returned.includeGroups)
    }

    @Test
    @Config(qualifiers = SMALL_QUALIFIERS)
    fun `many tabs fit a small screen and every one can be reached`() {
        folders(*(1..10).map { it to "Папка номер$it" }.toTypedArray())
        val activity = main()
        settle(activity, SMALL_WIDTH, SMALL_HEIGHT)
        val bar = tabBar(activity)
        val seen = mutableListOf(selectedTab(activity))
        while (bar.step(1)) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
            assertDrawnBlackAndWhite(contentRoot(activity))
            val shown = bar.find<InkButton>().filter { it.isShown }
            assertEquals(5, shown.size)
            assertTrue(shown.any { it.isSelected } && shown.last().right <= bar.width && bar.width <= SMALL_WIDTH, "${selectedTab(activity)}: ${bar.width}")
            seen += selectedTab(activity)
        }
        assertEquals(tabLabels(activity), seen)
    }

    private fun folderWithIcon(icon: String) =
        telegram.update(TdApi.UpdateChatFolders(arrayOf(TdApi.ChatFolderInfo(5, name("Семья"), TdApi.ChatFolderIcon(icon), -1, false, false)), 0, false))

    @Test
    fun `a tab shows the icon of its folder, and letters while it has only the usual one`() {
        folderWithIcon("Custom")
        val activity = main()
        fun tab() = tabBar(activity).find<InkButton>().single { it.contentDescription == "Семья" }.let { it.text.toString() to it.icon }
        assertEquals("Сем" to 0, tab())
        folderWithIcon("Home")
        settle(activity)
        assertEquals("" to R.drawable.ic_folder_home, tab())
        assertDrawnBlackAndWhite(contentRoot(activity))
    }

    @Test
    @Config(qualifiers = SMALL_QUALIFIERS)
    fun `an icon is chosen for a tab, survives a restart of the editor and is kept while others change`() {
        val home = FolderEdit.create("Семья", setOf(Samples.GROUP), "Home")
        folders(5 to "Семья")
        telegram.answer = { if (it is TdApi.GetChatFolder) home else null }
        val controller = Robolectric.buildActivity(TabEditActivity::class.java, TabEditActivity.intent(TestChatsApp.get(), ChatTab.Folder(5, "Семья"))).setup()
        val root = settle(controller.get(), SMALL_WIDTH, SMALL_HEIGHT)
        fun icon(name: String) = root.find<InkButton>().filter { it.isShown && it.contentDescription == name }
        root.save()
        assertEquals("Home", telegram.sent<TdApi.EditChatFolder>().single().folder.icon?.name)
        icon("Значок: Home").single().performClick()
        settle(controller.get(), SMALL_WIDTH, SMALL_HEIGHT)
        assertTrue(icon("Значок: Home").last().isSelected)
        assertTrue(icon("Значок: Palette").single().run { height > 0 && width > 0 })
        assertPureBlackAndWhite(drawn(root))
        icon("Значок: Cat").single().performClick()
        assertEquals(1, icon("Значок: Cat").size)

        val saved = Bundle().also { controller.saveInstanceState(it) }
        val restored = Robolectric.buildActivity(TabEditActivity::class.java, TabEditActivity.intent(TestChatsApp.get(), ChatTab.Folder(5, "Семья"))).setup(saved).get()
        settle(restored).save()
        assertEquals("Cat", telegram.sent<TdApi.EditChatFolder>().last().folder.icon?.name)
    }

    @Test
    fun `an empty folder with a rule can be renamed`() {
        folders(7 to "Новые")
        telegram.answer = { if (it is TdApi.GetChatFolder) FolderEdit.create("Новые", emptySet()).apply { includeGroups = true; excludeRead = true } else null }
        val root = contentRoot(edit(ChatTab.Folder(7, "Новые")))
        root.find<InkEditText>().single { it.contentDescription == "Название вкладки" }.setText("Свежие")
        root.save()
        assertEquals("Свежие", telegram.sent<TdApi.EditChatFolder>().single().folder.name.text.text)
    }

    @Test
    fun `the chats of every folder are asked for at once, so its badge is right`() {
        folders(5 to "Семья", 6 to "Работа")
        main()
        val asked = telegram.sent<TdApi.LoadChats>().mapNotNull { (it.chatList as? TdApi.ChatListFolder)?.chatFolderId }
        assertEquals(listOf(5, 6), asked.sorted())
    }

    @Test
    fun `a tab editor restarted before the folder came still gets its name`() {
        folders(5 to "Семья")
        telegram.hold = { query, _ -> query is TdApi.GetChatFolder }
        val intent = TabEditActivity.intent(TestChatsApp.get(), ChatTab.Folder(5, "Семья"))
        val saved = Bundle().also { Robolectric.buildActivity(TabEditActivity::class.java, intent).setup().saveInstanceState(it) }
        telegram.hold = { _, _ -> false }
        telegram.answer = { if (it is TdApi.GetChatFolder) FolderEdit.create("Семья", setOf(Samples.GROUP)) else null }
        val root = settle(Robolectric.buildActivity(TabEditActivity::class.java, intent).setup(saved).get())
        assertEquals("Семья", root.find<InkEditText>().single { it.contentDescription == "Название вкладки" }.text.toString())
    }

    @Test
    fun `a tab editor goes on loading chats after an error`() {
        telegram.answer = { if (it is TdApi.LoadChats) TdApi.Error(500, "Request aborted") else null }
        val activity = edit(null)
        val before = telegram.sent<TdApi.LoadChats>().size
        telegram.answer = { null }
        repeat(3) { settle(activity) }
        assertTrue(telegram.sent<TdApi.LoadChats>().size > before)
    }

    @Test
    @Config(qualifiers = SMALL_QUALIFIERS)
    fun `all icons are on one page, and nothing offers to turn it`() {
        (1L..60L).forEach { add(Samples.chat(1000 + it, "Чат $it", TdApi.ChatTypePrivate(1000 + it), 100 + it)) }
        val activity = edit(null)
        val root = settle(activity, SMALL_WIDTH, SMALL_HEIGHT)
        fun arrows() = root.find<InkButton>().filter { it.isShown && it.contentDescription in listOf("Предыдущая страница", "Следующая страница") }
        assertTrue(arrows().isNotEmpty())
        root.find<InkButton>().single { it.isShown && it.contentDescription == "Без значка" }.performClick()
        settle(activity, SMALL_WIDTH, SMALL_HEIGHT)
        assertTrue(arrows().isEmpty())
        val cells = root.find<IconGrid>().single().find<InkButton>()
        assertEquals(FolderIcons.all.size + 1, cells.size)
        val grid = root.find<IconGrid>().single()
        cells.forEach { cell ->
            val bounds = Rect(0, 0, cell.width, cell.height).also { grid.offsetDescendantRectToMyCoords(cell, it) }
            assertTrue(!bounds.isEmpty && bounds.bottom <= grid.height && cell.height >= cell.iconSizeDp * cell.resources.displayMetrics.density, "$bounds ${grid.height}")
        }
        cells.last().performClick()
        settle(activity, SMALL_WIDTH, SMALL_HEIGHT)
        assertTrue(arrows().isNotEmpty())
    }

    @Test
    fun `back closes the icons and not the editor`() {
        val activity = edit(null)
        val root = contentRoot(activity)
        fun icons() = root.find<InkButton>().filter { it.isShown && it.contentDescription == "Значок: Cat" }
        root.find<InkButton>().single { it.isShown && it.contentDescription == "Без значка" }.performClick()
        settle(activity)
        assertEquals(1, icons().size)
        @Suppress("DEPRECATION") activity.onBackPressed()
        settle(activity)
        assertTrue(icons().isEmpty())
        assertFalse(activity.isFinishing)
    }

    @Test
    fun `a name typed while the folder loads is not replaced by the old one`() {
        folders(5 to "Работа")
        var answer: ((TdApi.Object) -> Unit)? = null
        telegram.hold = { query, onResult -> (query is TdApi.GetChatFolder).also { if (it) answer = onResult } }
        val root = contentRoot(edit(ChatTab.Folder(5, "Работа")))
        root.find<InkEditText>().single { it.contentDescription == "Название вкладки" }.setText("Семья")
        answer!!(FolderEdit.create("Работа", setOf(Samples.GROUP)))
        root.save()
        assertEquals("Семья", telegram.sent<TdApi.EditChatFolder>().single().folder.name.text.text)
    }

    @Test
    fun `a tab chosen by hand is not left for the one open before the restart`() {
        folders(5 to "Семья")
        val first = Robolectric.buildActivity(MainActivity::class.java).setup()
        settle(first.get())
        openTab(first.get(), "Семья")
        val saved = Bundle().also { first.saveInstanceState(it) }
        folders()
        val second = Robolectric.buildActivity(MainActivity::class.java).setup(saved).get()
        settle(second)
        openTab(second, "Группы")
        folders(5 to "Семья")
        settle(second)
        assertEquals("Группы", selectedTab(second))
    }
}
