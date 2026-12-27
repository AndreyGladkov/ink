package io.github.andreygladkov.inkbrowser

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.core.content.edit
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import io.github.andreygladkov.ink.inkPrefs
import io.github.andreygladkov.ink.shared.SharedSettings
import io.github.andreygladkov.ink.ui.InkAction
import io.github.andreygladkov.ink.ui.InkActionMenu
import io.github.andreygladkov.ink.ui.InkEditText
import io.github.andreygladkov.ink.ui.InkHeader
import io.github.andreygladkov.ink.ui.InkWindow
import io.github.andreygladkov.inkbrowser.places.LibraryActivity
import io.github.andreygladkov.inkbrowser.places.Place
import io.github.andreygladkov.inkbrowser.places.Suggestions
import io.github.andreygladkov.inkbrowser.prompts.FileRequest
import io.github.andreygladkov.inkbrowser.prompts.PromptPanel
import io.github.andreygladkov.inkbrowser.prompts.Question
import io.github.andreygladkov.inkbrowser.settings.SettingsActivity
import kotlin.math.roundToInt
import io.github.andreygladkov.ink.R as InkR

class MainActivity : Activity(), Browser.Screen {
    private val browser by lazy { Browser.of(this) }
    private lateinit var look: List<Any>
    private lateinit var page: PageView
    private lateinit var address: InkEditText
    private lateinit var addressRow: View
    private lateinit var failure: FailureView
    private lateinit var suggestions: SuggestionList
    private var known = emptyList<Place>()
    private lateinit var row: PageRow
    private lateinit var find: FindBar
    private lateinit var menu: InkActionMenu
    private lateinit var prompts: PromptPanel
    override val activity get() = this
    private var shownTab: Pair<Long, Boolean>? = null
    private var filledIn = ""
    private var wantsKeyboard = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        look = SharedSettings.look(this)
        page = PageView(this, ::turn)
        address = InkEditText(this).apply {
            isBordered = true
            hint = getString(R.string.address)
            contentDescription = getString(R.string.address)
            imeOptions = EditorInfo.IME_ACTION_GO or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            setOnEditorActionListener { _, _, _ -> openTyped() }
            doAfterTextChanged {
                removeCallbacks(suggest)
                postDelayed(suggest, SUGGEST_AFTER_MS)
            }
        }
        failure = FailureView(this) { browser.reload() }
        suggestions = SuggestionList(this) { url ->
            hideAddress()
            browser.open(url)
        }
        addressRow = LinearLayout(this).apply {
            val padding = (PADDING_DP * resources.displayMetrics.density).roundToInt()
            setPadding(padding, padding, padding, padding)
            addView(address, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        menu = InkActionMenu(this)
        row = PageRow(this, InkHeader.button(this, R.drawable.ic_search, getString(R.string.address)) { if (addressRow.isVisible) hideAddress() else showAddress() },
            menu, { browser.stop() }, ::turn) { toEnd -> browser.current?.link?.jump(toEnd) }
        find = FindBar(this) {
            row.isVisible = true
            page.requestFocus()
        }
        prompts = PromptPanel(this, { browser.fileRequest.choose(this, it) }, { browser.fileRequest.takePhoto(this, it) })
        val screen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(FrameLayout(this@MainActivity).apply {
                addView(page)
                addView(failure, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
                addView(suggestions, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM))
            }, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(InkHeader.line(this@MainActivity))
            addView(addressRow, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(find, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        InkWindow.setContent(this, FrameLayout(this).apply {
            addView(screen)
            addView(prompts)
        }, padForKeyboard = false)
        screen.padForKeyboard { !prompts.isVisible }
        prompts.padForKeyboard { true }
        val isReopened = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (savedInstanceState == null && !isReopened) intent.dataString?.let(browser::openInNewTab)
        browser.start()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.dataString?.let(browser::openInNewTab)
    }

    override fun onStart() {
        super.onStart()
        if (SharedSettings.look(this) != look) return recreate()
        browser.screen = this
        onPageChanged()
    }

    override fun onStop() {
        super.onStop()
        if (browser.screen === this) browser.screen = null
        browser.save()
    }

    override fun onDestroy() {
        super.onDestroy()
        find.close()
        if (isFinishing) browser.location.onAndroidAnswered()
        page.releaseSession()
    }

    /** The page keeps its height under a question that is typed into, or the site would lay itself out anew behind it. */
    private fun View.padForKeyboard(applies: () -> Boolean) = setOnApplyWindowInsetsListener { view, insets ->
        val bars = insets.getInsets(WindowInsets.Type.systemBars()).bottom
        val keyboard = insets.getInsets(WindowInsets.Type.ime()).bottom
        if (applies()) view.setPadding(0, 0, 0, (keyboard - bars).coerceAtLeast(0))
        insets
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == FileRequest.REQUEST) browser.fileRequest.onResult(resultCode, data)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        if (requestCode == SiteLocation.REQUEST) browser.location.onAndroidAnswered()
    }

    override fun onPageChanged() {
        val shown = browser.current
        if (page.session !== shown?.session || shown?.canBeSearched != true) find.close()
        if (page.session !== shown?.session) {
            page.releaseSession()
            if (shown?.session?.isOpen == true) page.setSession(shown.session)
        }
        page.visibility = if (shown == null) View.INVISIBLE else View.VISIBLE
        page.canTurnBySwipe = shown?.turnable?.isZoomed == false
        row.show(shown?.turnable, shown?.isLoading ?: !browser.tabs.current.isBlank,
            shown?.opening?.url?.let { InkDisplay.hostOf(it) ?: it }, if (browser.isCurrentStopped) getString(R.string.page_stopped) else null)
        failure.show(shown?.opening?.failure)
        showMenu()
        val question = shown?.prompts?.question
        if (question != null) {
            if (addressRow.isVisible) hideAddress()
            find.close()
        }
        showQuestion(question)
        val tab = browser.tabs.current
        val showing = tab.id to tab.isBlank
        if (showing == shownTab) return
        shownTab = showing
        if (tab.isBlank) showAddress() else hideAddress()
    }

    private fun showQuestion(question: Question?) {
        val wasAsking = page.isAsking
        page.isAsking = question != null
        prompts.show(question)
        if (!wasAsking || question != null) return
        page.requestFocus()
        page.requestApplyInsets()
    }

    /** Without the permission a file is still saved, only its progress is not seen outside the app, so it is asked for once. */
    override fun onDownloadStarted() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || inkPrefs().getBoolean(PREF_NOTIFICATIONS_ASKED, false)) return
        inkPrefs().edit { putBoolean(PREF_NOTIFICATIONS_ASKED, true) }
        requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_NOTIFICATIONS)
    }

    private fun openTyped(): Boolean {
        if (address.text.isNullOrBlank()) return true
        hideAddress()
        val typed = address.text.toString()
        browser.open(Address.of(typed), Address.withoutHttps(typed))
        return true
    }

    /** Typing goes on for a moment before the panel is redrawn for it. */
    private val suggest = Runnable {
        val typed = address.text.toString()
        suggestions.show(if (addressRow.isVisible && typed != filledIn) Suggestions.of(typed, known) else emptyList())
    }

    private fun showFind() {
        val shown = browser.current ?: return
        if (addressRow.isVisible) hideAddress()
        row.isVisible = false
        find.open(shown.words)
    }

    private fun showAddress() {
        known = browser.places.bookmarks() + browser.places.history()
        addressRow.isVisible = true
        filledIn = browser.current?.opening?.failure?.url ?: browser.tabs.current.url
        address.setText(filledIn)
        address.selectAll()
        address.requestFocus()
        wantsKeyboard = true
        if (hasWindowFocus()) showKeyboard()
    }

    /** Asked for from the menu, the keyboard has to wait until the menu gives the focus back to this window. */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && wantsKeyboard) address.post(::showKeyboard)
    }

    private fun showKeyboard() {
        if (!wantsKeyboard) return
        wantsKeyboard = false
        getSystemService(InputMethodManager::class.java).showSoftInput(address, 0)
    }

    private fun hideAddress() {
        addressRow.isVisible = false
        suggestions.show(emptyList())
        wantsKeyboard = false
        address.windowInsetsController?.hide(WindowInsets.Type.ime())
        page.requestFocus()
    }

    private fun turn(by: Int) {
        browser.current?.link?.turn(by)
    }

    private fun showMenu() {
        val tab = browser.tabs.current
        menu.actions = listOfNotNull(
            InkAction(R.drawable.ic_tabs, getString(R.string.tabs_count, browser.tabs.all.count { !it.isBlank })) { startActivity(Intent(this, LibraryActivity::class.java)) },
            InkAction(R.drawable.ic_add, getString(R.string.tab_new)) { browser.openBlank() }.takeIf { !tab.isBlank },
            bookmarkAction().takeIf { !tab.isBlank },
            InkAction(R.drawable.ic_find, getString(R.string.find)) { showFind() }.takeIf { browser.current?.canBeSearched == true },
            colorsAction().takeIf { browser.inkDisplay.isOn && InkDisplay.siteOf(tab.url) != null },
            locationAction(),
            InkAction(R.drawable.ic_forward, getString(R.string.forward)) { browser.current?.session?.goForward() }.takeIf { browser.current?.canGoForward == true },
            InkAction(R.drawable.ic_refresh, getString(R.string.reload)) { browser.reload() }.takeIf { !tab.isBlank },
            InkAction(InkR.drawable.ic_settings, getString(InkR.string.settings)) { startActivity(Intent(this, SettingsActivity::class.java)) },
        )
    }

    private fun bookmarkAction(): InkAction {
        val tab = browser.tabs.current
        val isKept = browser.places.isBookmarked(tab.url)
        return InkAction(R.drawable.ic_bookmark, getString(if (isKept) R.string.bookmark_remove else R.string.bookmark_add)) {
            if (isKept) browser.places.removeBookmark(tab.url) else browser.places.bookmark(tab.url, tab.title, System.currentTimeMillis())
            showMenu()
        }.apply { isOn = isKept }
    }

    /** Only for a site that was answered once, to change the mind about it. */
    private fun locationAction(): InkAction? {
        val url = browser.tabs.current.url
        val isAllowed = browser.location.isAllowed(url) ?: return null
        return InkAction(R.drawable.ic_location, getString(R.string.location)) {
            browser.changeLocation(url, !isAllowed, this)
        }.apply { isOn = isAllowed }
    }

    private fun colorsAction(): InkAction {
        val url = browser.tabs.current.url
        val hasOwnColors = browser.inkDisplay.hasOwnColors(url)
        return InkAction(R.drawable.ic_colors, getString(R.string.site_colors)) { browser.changeInkDisplay { setOwnColors(url, !hasOwnColors) } }.apply { isOn = hasOwnColors }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val by = pageOf(keyCode) ?: return super.onKeyDown(keyCode, event)
        if (prompts.isVisible) {
            if (event.repeatCount == 0) prompts.turnPage(by)
            return true
        }
        if (find.isOpen) {
            if (event.repeatCount == 0) find.turn(by)
            return true
        }
        if (browser.current?.turnable == null) return super.onKeyDown(keyCode, event)
        if (event.repeatCount == 0) turn(by)
        return true
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean =
        pageOf(keyCode) != null && (find.isOpen || browser.current?.turnable != null) || super.onKeyUp(keyCode, event)

    private fun pageOf(keyCode: Int): Int? = when (keyCode) {
        KeyEvent.KEYCODE_VOLUME_DOWN -> 1
        KeyEvent.KEYCODE_VOLUME_UP -> -1
        else -> null
    }

    @SuppressLint("GestureBackNavigation")
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        val tab = browser.tabs.current
        when {
            prompts.isVisible -> prompts.cancel()
            find.isOpen -> find.close()
            addressRow.isVisible && !tab.isBlank -> hideAddress()
            tab.isBlank && browser.tabs.all.size > 1 -> browser.close(tab)
            !browser.goBack() -> @Suppress("DEPRECATION") super.onBackPressed()
        }
    }

    private companion object {
        const val PADDING_DP = 12f
        const val SUGGEST_AFTER_MS = 300L
        const val PREF_NOTIFICATIONS_ASKED = "notifications_asked"
        const val REQUEST_NOTIFICATIONS = 2
    }
}
