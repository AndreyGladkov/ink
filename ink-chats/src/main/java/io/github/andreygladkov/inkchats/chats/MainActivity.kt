package io.github.andreygladkov.inkchats.chats

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.core.view.isVisible
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.inkPrefs
import io.github.andreygladkov.ink.shared.SharedSettings
import io.github.andreygladkov.ink.ui.BackToStart
import io.github.andreygladkov.ink.ui.ConversationRow
import io.github.andreygladkov.ink.ui.InkAction
import io.github.andreygladkov.ink.ui.InkActionMenu
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkPagedList
import io.github.andreygladkov.ink.ui.InkTabBar
import io.github.andreygladkov.ink.ui.InkTabRow
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.ui.InkWindow
import io.github.andreygladkov.ink.ui.MessageDates
import io.github.andreygladkov.ink.ui.iconButton
import io.github.andreygladkov.inkchats.MessageLabels
import io.github.andreygladkov.inkchats.R
import io.github.andreygladkov.inkchats.chat.ChatActivity
import io.github.andreygladkov.inkchats.connectionLabel
import io.github.andreygladkov.inkchats.contacts.ContactsActivity
import io.github.andreygladkov.inkchats.login.LoginActivity
import io.github.andreygladkov.inkchats.proxy.ProxiesActivity
import io.github.andreygladkov.inkchats.search.SearchActivity
import io.github.andreygladkov.inkchats.service.ConnectionService
import io.github.andreygladkov.inkchats.session
import io.github.andreygladkov.inkchats.settings.SettingsActivity
import io.github.andreygladkov.inkchats.tabs.ChatTab
import io.github.andreygladkov.inkchats.tabs.Favorites
import io.github.andreygladkov.inkchats.tabs.TabEditActivity
import io.github.andreygladkov.inkchats.tabs.TabOrder
import io.github.andreygladkov.inkchats.tabs.TabsActivity
import io.github.andreygladkov.inkchats.td.Session
import org.drinkless.tdlib.TdApi
import kotlin.math.roundToInt
import io.github.andreygladkov.ink.R as InkR

class MainActivity : Activity() {
    private data class Row(val chatId: Long, val title: String, val unread: Int, val isBold: Boolean, val date: String, val preview: String)

    private val main = Handler(Looper.getMainLooper())
    private val labels by lazy { MessageLabels(this) }
    private val dates by lazy { MessageDates.of(this) }
    private val scrolls by lazy { inkPrefs().getBoolean(InkPagedList.PREF_SCROLL, false) }
    private lateinit var look: List<Any>
    private lateinit var list: InkPagedList
    private lateinit var message: InkTextView
    private lateinit var connection: InkButton
    private var rows: List<Row>? = null
    private lateinit var proxy: InkButton
    private lateinit var menu: InkActionMenu
    private lateinit var tabSlot: FrameLayout
    private lateinit var tabBar: InkTabBar<ChatTab>
    private var tabs: List<ChatTab> = emptyList()
    private var tab: ChatTab = ChatTab.Kind.ALL
    private var tabToOpen: String? = null

    /** The app opens on it, and the way back leads to it. */
    private val home get() = tabs.first()
    private val placeOnTab = HashMap<String, Long>()
    private val proxyIcon get() = if (session.isConnected) R.drawable.ic_proxy_on else R.drawable.ic_proxy_off
    private val proxyState get() = getString(if (session.isConnected) R.string.proxy_connected else R.string.proxy_disconnected)
    private val backToStart = BackToStart(this) { tabBar.select(home) }
    private var isLoading = false
    private var isWaitingToRetry = false
    private val askedFolders = HashSet<String>()
    private var reached = 0
    private val loaded = HashSet<String>()
    private val redraw = Runnable(::show)
    private val showConnection = Runnable { showConnection() }
    private val observer: (TdApi.Object) -> Unit = ::onUpdate

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        look = SharedSettings.look(this)
        list = InkPagedList(this).apply {
            onPageShown = { first -> if (!scrolls) onReached(first) }
            menu = InkActionMenu(this@MainActivity).also(::addFooterView)
            addFooterView(iconButton(this@MainActivity, R.drawable.ic_edit, getString(R.string.write)).apply {
                setOnClickListener { startActivity(Intent(this@MainActivity, ContactsActivity::class.java)) }
            }, atStart = true)
            setPageNumberAction(InkR.drawable.ic_settings, getString(InkR.string.settings)) {
                startActivity(Intent(this@MainActivity, SettingsActivity::class.java))
            }
        }
        proxy = iconButton(this, R.drawable.ic_proxy_off, getString(R.string.proxy_disconnected)).apply {
            isVisible = false
            isBordered = true
            cornerRadiusDp = PROXY_DP / 2
            minWidth = dp(PROXY_DP)
            minHeight = dp(PROXY_DP)
            setOnClickListener { openProxies() }
        }
        message = InkTextView(this).apply {
            gravity = Gravity.CENTER
            setText(R.string.chats_loading)
            setBackgroundColor(InkStyle.of(this@MainActivity).background)
        }
        connection = InkButton(this).apply {
            isBordered = false
            textScale = InkStyle.SECONDARY_SCALE
            isVisible = false
            setOnClickListener { openProxies() }
        }
        val pageRow = list.detachFooter()
        tabSlot = FrameLayout(this)
        tabToOpen = savedInstanceState?.getString(STATE_TAB)
        InkWindow.setContent(this, LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(connection, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(FrameLayout(this@MainActivity).apply {
                addView(list)
                addView(message)
                addView(proxy, FrameLayout.LayoutParams(dp(PROXY_DP), dp(PROXY_DP), Gravity.BOTTOM or Gravity.END).apply { setMargins(0, 0, dp(PROXY_MARGIN_DP), dp(PROXY_MARGIN_DP)) })
            }, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(tabSlot, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(pageRow, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        })
        showTabs()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_TAB, tab.key)
    }

    @SuppressLint("GestureBackNavigation")
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (!backToStart.onBackPressed()) @Suppress("DEPRECATION") super.onBackPressed()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_TAB || resultCode != RESULT_OK || data == null) return
        tabToOpen = ChatTab.Folder(data.getIntExtra(TabEditActivity.EXTRA_FOLDER, 0), "").key
        showTabs()
    }

    /** The bar is made again only when the tabs changed; [tabToOpen] waits for a folder TDLib has yet to tell of. */
    private fun showTabs() {
        val current = TabOrder.shown(this, session.chats)
        val wanted = current.find { it.key == tabToOpen }
        if (wanted != null) tabToOpen = null
        if (current == tabs) {
            if (wanted != null) tabBar.select(wanted)
            return
        }
        val isAtHome = tabs.isEmpty() || tab.key == home.key
        tabs = current
        tabBar = InkTabBar(this, current, inkPrefs().getBoolean(InkTabBar.PREF_LABELS, InkTabBar.LABELS_BY_DEFAULT), ::openTab, floating = true, maxShown = MAX_TABS)
        tabSlot.removeAllViews()
        tabSlot.addView(InkTabRow(this, tabBar))
        val awaited = tabToOpen
        tabBar.select(wanted ?: current.find { it.key == tab.key && !isAtHome } ?: home)
        tabToOpen = awaited
    }

    private fun openTab(chosen: ChatTab) {
        val isSame = chosen.key == tab.key
        if (!isSame) rows?.getOrNull(list.firstPosition)?.let { placeOnTab[tab.key] = it.chatId }
        tab = chosen
        tabToOpen = null
        backToStart.isAway = chosen.key != home.key
        showMenu()
        if (!isSame) {
            rows = null
            reached = 0
        }
        if (session.isReady) show()
    }

    private fun showMenu() {
        menu.actions = listOfNotNull(
            InkAction(R.drawable.ic_search, getString(R.string.search)) { startActivity(SearchActivity.intent(this)) },
            TabEditActivity.intent(this, tab)?.let { edit -> InkAction(R.drawable.ic_edit, getString(R.string.tab_edit)) { editTab(edit) } },
            InkAction(R.drawable.ic_add, getString(R.string.tab_new)) { editTab(TabEditActivity.create(this)) },
            InkAction(R.drawable.ic_reorder, getString(R.string.tabs_arrange)) { startActivity(Intent(this, TabsActivity::class.java)) },
            (tab as? ChatTab.Folder)?.let { folder ->
                InkAction(InkR.drawable.ic_delete, getString(R.string.tab_delete), getString(R.string.tab_delete_confirm)) { session.send(TdApi.DeleteChatFolder(folder.id, longArrayOf())) }
            },
        )
    }

    @Suppress("DEPRECATION")
    private fun editTab(edit: Intent) = startActivityForResult(edit, REQUEST_TAB)

    override fun onResume() {
        super.onResume()
        if (SharedSettings.look(this) != look) return recreate()
        session.observe(observer)
        showProxy()
        if (session.authorization == null && !session.hasKey) return openLogin()
        onAuthorization()
        main.postDelayed(showConnection, CONNECTION_SHOWN_AFTER_MS)
    }

    override fun onPause() {
        super.onPause()
        session.stopObserving(observer)
        main.removeCallbacksAndMessages(null)
        isWaitingToRetry = false
    }

    private fun onUpdate(update: TdApi.Object) {
        when (update) {
            is TdApi.UpdateAuthorizationState -> onAuthorization()
            is TdApi.UpdateConnectionState -> {
                main.removeCallbacks(showConnection)
                main.postDelayed(showConnection, if (update.state is TdApi.ConnectionStateReady) 0 else CONNECTION_SHOWN_AFTER_MS)
            }
            is TdApi.UpdateOption -> if (update.name == Session.OPTION_PROXY) showProxy()
            is TdApi.UpdateChatFolders -> {
                showTabs()
                if (session.isReady) loadFolders()
            }
            is TdApi.Error -> showFailure()
            else -> if (session.isReady && update.affectsList()) scheduleRedraw()
        }
    }

    private fun scheduleRedraw() {
        if (!main.hasCallbacks(redraw)) main.postDelayed(redraw, REDRAW_DELAY_MS)
    }

    private fun TdApi.Object.affectsList() = this is TdApi.UpdateNewChat || this is TdApi.UpdateChatTitle || this is TdApi.UpdateChatLastMessage ||
        this is TdApi.UpdateChatPosition || this is TdApi.UpdateChatReadInbox || this is TdApi.UpdateChatDraftMessage ||
        this is TdApi.UpdateChatNotificationSettings || this is TdApi.UpdateScopeNotificationSettings || this is TdApi.UpdateChatIsMarkedAsUnread || this is TdApi.UpdateUser

    private fun onAuthorization() {
        when (session.authorization) {
            null, is TdApi.AuthorizationStateWaitTdlibParameters -> if (!session.hasKey) openLogin() else showFailure()
            is TdApi.AuthorizationStateReady -> {
                ConnectionService.startIfWanted(this)
                askToNotify()
                message.setOnClickListener(null)
                message.isClickable = false
                showTabs()
                show()
                loadFolders()
            }
            else -> openLogin()
        }
    }

    private fun showFailure() {
        val reason = session.failure ?: return
        message.text = "${getString(R.string.start_failed, reason)}\n\n${getString(R.string.start_again)}"
        message.setOnClickListener {
            message.setText(R.string.chats_loading)
            session.startAgain()
        }
    }

    private fun openLogin() {
        startActivity(Intent(this, LoginActivity::class.java))
        finish()
    }

    private fun askToNotify() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || inkPrefs().getBoolean(PREF_ASKED, false)) return
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        inkPrefs().edit().putBoolean(PREF_ASKED, true).apply()
        requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 0)
    }

    private fun onReached(position: Int) {
        reached = position
        loadMoreIfShort()
    }

    /** A tab that shows a part of all chats may need many more of them before it has a page of its own. */
    private fun loadMoreIfShort() {
        val shown = rows ?: return
        if (reached + LOAD_AHEAD > shown.size) loadMore()
    }

    private fun loadMore() {
        val source = tab.source
        val key = sourceKey(source)
        if (isLoading || isWaitingToRetry || key in loaded || !session.isReady) return
        isLoading = true
        session.send(TdApi.LoadChats(source, LOAD_COUNT)) { result ->
            isLoading = false
            if (result is TdApi.Error) if (result.code == NOTHING_LEFT) loaded += key else isWaitingToRetry = true
            if (isDestroyed) return@send
            show()
            if (result is TdApi.Ok || result is TdApi.Error && result.code == NOTHING_LEFT) return@send loadMoreIfShort()
            main.postDelayed({
                isWaitingToRetry = false
                loadMoreIfShort()
            }, RETRY_MS)
        }
    }

    /** TDLib places a chat in a folder only once the folder's list is loaded, and the badges count the chats placed there. */
    private fun loadFolders() = tabs.filterIsInstance<ChatTab.Folder>().filter { askedFolders.add(it.key) }.forEach { folder ->
        session.send(TdApi.LoadChats(folder.source, LOAD_COUNT)) { result ->
            if (result is TdApi.Error && result.code != NOTHING_LEFT) askedFolders -= folder.key
        }
    }

    private fun sourceKey(source: TdApi.ChatList) = (source as? TdApi.ChatListFolder)?.chatFolderId.toString()

    private fun show() {
        val favorites = Favorites.get(this)
        val shown = tab.chats(session.chats, favorites).map(::row)
        message.isVisible = shown.isEmpty()
        message.setText(if (sourceKey(tab.source) in loaded) R.string.chats_empty else R.string.chats_loading)
        tabs.forEach { each -> tabBar.setBadge(each, each.chats(session.chats, favorites).count(::isUnread)) }
        if (shown == rows) return loadMoreIfShort()
        val isFirst = rows == null
        rows = shown
        val adapter = object : InkPagedList.Adapter {
            override val count = shown.size
            override fun itemId(position: Int) = shown[position].chatId
            override fun createView(position: Int): View {
                if (scrolls) main.post { onReached(maxOf(reached, position)) }
                return view(shown[position])
            }
        }
        if (isFirst) {
            val place = placeOnTab[tab.key]
            list.setAdapter(adapter, shown.indexOfFirst { it.chatId == place }.coerceAtLeast(0))
        } else {
            list.replaceAdapter(adapter, list.firstPosition.coerceIn(0, shown.lastIndex.coerceAtLeast(0)))
        }
        loadMoreIfShort()
    }

    private fun isUnread(chat: TdApi.Chat): Boolean {
        return (chat.unreadCount > 0 || chat.isMarkedAsUnread) && !session.chats.isMuted(chat)
    }

    private fun row(chat: TdApi.Chat) = Row(chat.id, labels.title(chat, session.chats), chat.unreadCount, isUnread(chat),
        chat.lastMessage?.let { dates.listLabel(it.date * 1000L, System.currentTimeMillis()) }.orEmpty(), labels.preview(chat, session.chats))

    private fun view(row: Row) = ConversationRow(this).apply {
        title.title = row.title
        title.suffix = if (row.unread > 0) " (${row.unread})" else ""
        date.text = row.date
        preview.text = row.preview
        isUnread = row.isBold
        setOnClickListener { startActivity(ChatActivity.intent(this@MainActivity, row.chatId)) }
    }

    private fun showConnection() {
        val label = connectionLabel(session.connection)
        connection.isVisible = label != null
        label?.let(connection::setText)
        showProxy()
    }

    private fun showProxy() {
        proxy.isVisible = session.hasProxy
        proxy.icon = proxyIcon
        proxy.contentDescription = proxyState
    }

    private fun dp(value: Float) = (value * resources.displayMetrics.density).roundToInt()

    private fun openProxies() = startActivity(Intent(this, ProxiesActivity::class.java))

    private companion object {
        const val STATE_TAB = "tab"
        const val REQUEST_TAB = 1
        const val MAX_TABS = 5
        const val PROXY_DP = 48f
        const val PROXY_MARGIN_DP = 8f
        const val PREF_ASKED = "asked_to_notify"
        const val NOTHING_LEFT = 404
        const val LOAD_COUNT = 50
        const val LOAD_AHEAD = 25
        const val RETRY_MS = 5_000L
        const val REDRAW_DELAY_MS = 500L
        const val CONNECTION_SHOWN_AFTER_MS = 2000L
    }
}
