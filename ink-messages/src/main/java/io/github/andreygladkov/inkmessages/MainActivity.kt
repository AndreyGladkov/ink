package io.github.andreygladkov.inkmessages

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Telephony
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.core.content.edit
import androidx.core.view.isGone
import androidx.core.view.isVisible
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.inkPrefs
import io.github.andreygladkov.ink.shared.SharedSettings
import io.github.andreygladkov.ink.ui.BackToStart
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkHeader
import io.github.andreygladkov.ink.ui.InkTabBar
import io.github.andreygladkov.ink.ui.InkTabRow
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.ui.InkWindow
import io.github.andreygladkov.ink.ui.PermissionGate
import io.github.andreygladkov.ink.ui.Picking
import io.github.andreygladkov.ink.ui.PickingBar
import io.github.andreygladkov.ink.ui.iconButton
import io.github.andreygladkov.inkmessages.compose.ComposeActivity
import io.github.andreygladkov.inkmessages.contacts.Blocking
import io.github.andreygladkov.inkmessages.contacts.ContactDirectory
import io.github.andreygladkov.inkmessages.conversations.Conversation
import io.github.andreygladkov.inkmessages.conversations.ConversationListScreen
import io.github.andreygladkov.inkmessages.conversations.ConversationRepository
import io.github.andreygladkov.inkmessages.data.Loader
import io.github.andreygladkov.inkmessages.data.MessageEdits
import io.github.andreygladkov.inkmessages.data.TelephonyStore
import io.github.andreygladkov.inkmessages.notify.MessageNotifications
import io.github.andreygladkov.inkmessages.search.SearchActivity
import io.github.andreygladkov.inkmessages.settings.SettingsActivity
import io.github.andreygladkov.inkmessages.sms.Drafts
import io.github.andreygladkov.inkmessages.sms.SmsRole
import io.github.andreygladkov.inkmessages.thread.ThreadActivity
import kotlin.math.roundToInt
import io.github.andreygladkov.ink.R as InkR

class MainActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private val gate by lazy { PermissionGate(this, listOf(Manifest.permission.READ_SMS, Manifest.permission.READ_CONTACTS), REQUEST_PERMISSIONS) }
    private lateinit var tabBar: InkTabBar<Category>
    private lateinit var look: List<Any>
    private lateinit var screens: Map<Category, ConversationListScreen>
    private lateinit var state: LinearLayout
    private lateinit var stateAction: InkButton
    private lateinit var roleBanner: View
    private val composeButtons = mutableListOf<InkButton>()
    private lateinit var pickingHeader: View
    private var conversations: List<Conversation>? = null
    private var drafts: Map<Long, String>? = null
    private val reload = Runnable { load() }
    private val observer = object : ContentObserver(main) {
        override fun onChange(selfChange: Boolean) {
            main.removeCallbacks(reload)
            main.postDelayed(reload, RELOAD_DEBOUNCE_MS)
        }
    }

    private var startCategory = Category.entries.first()
    private var category = startCategory
    private val backToStart = BackToStart(this) { tabBar.select(startCategory) }
    private val picking = Picking<Long>()
    private var pickingDrawn = false
    private val backFromPicking = BackToStart(this) { stopPicking() }
    private lateinit var pickingBar: PickingBar
    private lateinit var footers: Map<Category, View>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        look = SharedSettings.look(this)
        val labels = Labels(this)
        val dates = MessageDates.of(this)
        screens = Category.entries.associateWith { category ->
            ConversationListScreen(this, category, labels, dates, picking,
                open = { startActivity(ThreadActivity.intent(this, it.threadId)) },
                startPicking = ::startPicking,
                toggle = { conversation ->
                    picking.toggle(conversation.threadId)
                    showPicking(redraw = true)
                },
            ).apply { addActions(this) }
        }
        val content = FrameLayout(this).apply {
            screens.values.forEach { addView(it.apply { visibility = View.INVISIBLE }) }
            addView(stateView())
        }
        footers = screens.mapValues { (_, screen) -> checkNotNull(screen.detachFooter()) }
        val pageRows = FrameLayout(this).apply {
            footers.values.forEach { addView(it.apply { visibility = View.INVISIBLE }, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)) }
        }
        tabBar = InkTabBar(this, Category.entries, inkPrefs().getBoolean(InkTabBar.PREF_LABELS, InkTabBar.LABELS_BY_DEFAULT), ::showCategory, floating = true)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            pickingBar = PickingBar(this@MainActivity, ::stopPicking, onPickAll = {
                picking.pickAll(screens.getValue(category).shownThreads)
                showPicking(redraw = true)
            }, onClearAll = {
                picking.clear()
                showPicking(redraw = true)
            }, onDelete = ::deletePicked)
            pickingHeader = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                addView(pickingBar, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
                addView(InkHeader.line(this@MainActivity))
                isGone = true
            }
            addView(pickingHeader, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(roleBanner(), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(content, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(InkTabRow(this@MainActivity, tabBar), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(pageRows, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        InkWindow.setContent(this, root)
        startCategory = StartCategory.resolve(inkPrefs())
        tabBar.select(tabBar.savedSelection(savedInstanceState) ?: startCategory)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        tabBar.saveSelection(outState)
    }

    @SuppressLint("GestureBackNavigation")
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (backFromPicking.onBackPressed()) return
        if (!backToStart.onBackPressed()) @Suppress("DEPRECATION") super.onBackPressed()
    }

    override fun onResume() {
        super.onResume()
        if (SharedSettings.look(this) != look) return recreate()
        refresh()
    }

    override fun onPause() {
        super.onPause()
        contentResolver.unregisterContentObserver(observer)
        main.removeCallbacks(reload)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == SmsRole.REQUEST_ROLE && SmsRole.isDefault(this)) requestDefaultAppPermissions()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_PERMISSIONS) refresh()
    }

    private fun refresh() {
        val isDefault = SmsRole.isDefault(this)
        roleBanner.visibility = if (isDefault) View.GONE else View.VISIBLE
        composeButtons.forEach { it.isVisible = isDefault }
        if (!gate.isGranted) {
            state.visibility = View.VISIBLE
            gate.bind(stateAction)
            return
        }
        state.visibility = View.GONE
        contentResolver.unregisterContentObserver(observer)
        contentResolver.registerContentObserver(Telephony.MmsSms.CONTENT_URI, true, observer)
        contentResolver.registerContentObserver(Telephony.Sms.CONTENT_URI, true, observer)
        contentResolver.registerContentObserver(Telephony.Mms.CONTENT_URI, true, observer)
        load()
    }

    private fun load() {
        val repository = ConversationRepository(TelephonyStore(contentResolver), ContactDirectory(contentResolver), Blocking(this)::isBlocked)
        Loader.executor.execute {
            val loaded = runCatching { repository.load() }.getOrDefault(emptyList())
            main.post { if (!isDestroyed) show(loaded) }
        }
    }

    private fun show(loaded: List<Conversation>) {
        val currentDrafts = Drafts(inkPrefs()).all()
        if (loaded == conversations && currentDrafts == drafts) return
        display(loaded, currentDrafts)
    }

    private fun display(loaded: List<Conversation>, currentDrafts: Map<Long, String>) {
        conversations = loaded
        drafts = currentDrafts
        val now = System.currentTimeMillis()
        screens.values.forEach { it.show(loaded, now, currentDrafts) }
        showPicking(redraw = false)
        Category.entries.forEach { category -> tabBar.setBadge(category, loaded.count { it.unread > 0 && category.includes(it) }) }
    }

    private fun showCategory(category: Category) {
        stopPicking()
        this.category = category
        inkPrefs().edit { putString(StartCategory.PREF_LAST_OPENED, category.name) }
        // Hidden lists stay INVISIBLE rather than GONE so they are still laid out and their pages are ready.
        screens.forEach { (c, screen) -> screen.visibility = if (c == category) View.VISIBLE else View.INVISIBLE }
        footers.forEach { (c, footer) -> footer.visibility = if (c == category) View.VISIBLE else View.INVISIBLE }
        backToStart.isAway = category != startCategory
    }

    private fun startPicking(conversation: Conversation) {
        if (!SmsRole.isDefault(this)) return SmsRole.request(this)
        picking.start(conversation.threadId)
        showPicking(redraw = true)
    }

    private fun stopPicking() {
        if (!picking.isActive) return
        picking.stop()
        showPicking(redraw = true)
    }

    private fun deletePicked() {
        val threads = screens.getValue(category).shownThreads.filter { it in picking }
        val draftStore = Drafts(inkPrefs())
        threads.forEach { threadId ->
            draftStore.set(threadId, "")
            MessageNotifications.cancel(this, threadId)
        }
        picking.stop()
        val deleted = threads.toSet()
        display(conversations.orEmpty().filter { it.threadId !in deleted }, draftStore.all())
        val edits = MessageEdits(applicationContext.contentResolver)
        val app = applicationContext
        Loader.executor.execute {
            val failed = threads.count { !edits.deleteThread(it) }
            main.post {
                PickingBar.reportFailedDeletes(app, failed)
                if (failed > 0 && !isDestroyed) load()
            }
        }
    }

    private fun showPicking(redraw: Boolean) {
        val screen = screens.getValue(category)
        val shown = screen.shownThreads
        picking.keepOnly(shown)
        if (shown.isEmpty()) picking.stop()
        backFromPicking.isAway = picking.isActive
        pickingHeader.isGone = !picking.isActive
        if (picking.isActive) pickingBar.show(picking.size, picking.allPicked(shown))
        when {
            pickingDrawn != picking.isActive -> screens.values.forEach(ConversationListScreen::redraw)
            redraw -> screen.redraw()
        }
        pickingDrawn = picking.isActive
    }

    private fun requestDefaultAppPermissions() {
        val wanted = buildList {
            add(Manifest.permission.READ_CONTACTS)
            add(Manifest.permission.READ_PHONE_STATE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
        }.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (wanted.isNotEmpty()) requestPermissions(wanted.toTypedArray(), REQUEST_PERMISSIONS)
    }

    private fun roleBanner(): View {
        val padding = (BANNER_PADDING_DP * resources.displayMetrics.density).roundToInt()
        roleBanner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padding, 0, padding, padding)
            addView(InkTextView(this@MainActivity).apply {
                setText(R.string.not_default_banner)
                textScale = InkStyle.SECONDARY_SCALE
            })
            addView(InkButton(this@MainActivity).apply {
                setText(R.string.make_default)
                setOnClickListener { SmsRole.request(this@MainActivity) }
            }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = padding })
        }
        return roleBanner
    }

    private fun addActions(screen: ConversationListScreen) {
        screen.addFooterView(iconButton(this, R.drawable.ic_compose, getString(R.string.compose)).apply {
            setOnClickListener { startActivity(Intent(this@MainActivity, ComposeActivity::class.java)) }
            composeButtons += this
        }, atStart = true)
        screen.addFooterView(iconButton(this, R.drawable.ic_search, getString(R.string.search)).apply {
            setOnClickListener { startActivity(SearchActivity.intent(this@MainActivity)) }
        })
        screen.setPageNumberAction(InkR.drawable.ic_settings, getString(R.string.settings)) {
            startActivity(SettingsActivity.intent(this))
        }
    }

    private fun stateView(): View {
        val padding = (STATE_PADDING_DP * resources.displayMetrics.density).roundToInt()
        stateAction = InkButton(this)
        state = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            visibility = View.GONE
            setBackgroundColor(InkStyle.of(this@MainActivity).background)
            setPadding(padding, padding, padding, padding)
            addView(InkTextView(this@MainActivity).apply {
                gravity = Gravity.CENTER
                setText(R.string.permission_rationale)
            }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(stateAction, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = padding
            })
        }
        return state
    }

    private companion object {
        const val REQUEST_PERMISSIONS = 1
        const val RELOAD_DEBOUNCE_MS = 500L
        const val STATE_PADDING_DP = 24f
        const val BANNER_PADDING_DP = 12f
    }
}
