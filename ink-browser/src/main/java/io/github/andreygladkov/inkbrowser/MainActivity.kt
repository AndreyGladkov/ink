package io.github.andreygladkov.inkbrowser

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.view.WindowInsetsController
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
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkEditText
import io.github.andreygladkov.ink.ui.InkHeader
import io.github.andreygladkov.ink.ui.InkWindow
import io.github.andreygladkov.inkbrowser.places.LibraryActivity
import io.github.andreygladkov.inkbrowser.places.Place
import io.github.andreygladkov.inkbrowser.places.Suggestions
import io.github.andreygladkov.inkbrowser.playback.PlaybackService
import io.github.andreygladkov.inkbrowser.prompts.FileRequest
import io.github.andreygladkov.inkbrowser.prompts.PromptPanel
import io.github.andreygladkov.inkbrowser.prompts.Question
import io.github.andreygladkov.inkbrowser.settings.SettingsActivity
import io.github.andreygladkov.inkbrowser.tabs.Tab
import kotlin.math.roundToInt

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
    private lateinit var tabs: InkButton
    private lateinit var line: View
    private lateinit var privateNote: View
    private var isFullScreen = false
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
            imeOptions = ADDRESS_IME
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
        tabs = InkHeader.button(this, R.drawable.ic_tabs, getString(R.string.tabs)) { startActivity(Intent(this, LibraryActivity::class.java)) }
        line = InkHeader.line(this)
        privateNote = PrivateNoteView(this)
        row = PageRow(this, tabs, menu, { startActivity(Intent(this, SettingsActivity::class.java)) }, { browser.stop() }, ::turn) { toEnd -> browser.current?.link?.jump(toEnd) }
        find = FindBar(this) {
            row.isVisible = true
            page.requestFocus()
        }
        prompts = PromptPanel(this, { browser.fileRequest.choose(this, it) }, ::takePhoto)
        val screen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(FrameLayout(this@MainActivity).apply {
                addView(page)
                addView(privateNote, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
                addView(failure, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
                addView(suggestions, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM))
            }, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(line)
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
        if (savedInstanceState == null && !isReopened) pageIn(intent)?.let { browser.openInNewTab(it, isPrivate = false) }
        browser.start()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pageIn(intent)?.let { browser.openInNewTab(it, isPrivate = false) }
    }

    /** An intent that names this screen gets past the schemes in the manifest, and could open a file as if the user had asked for it. */
    private fun pageIn(intent: Intent): String? = intent.dataString?.takeIf(Address::isWebPage)

    override fun onStart() {
        super.onStart()
        if (SharedSettings.look(this) != look) return recreate()
        browser.screen = this
        browser.playback.tell()
        onPageChanged()
    }

    override fun onStop() {
        super.onStop()
        if (browser.screen === this) browser.screen = null
        browser.save()
        if (isFinishing) {
            browser.playback.pause()
            browser.stopRecording()
        } else if (!isChangingConfigurations && (browser.playback.isPlaying || browser.playback.isInterrupted)) PlaybackService.start(this)
    }

    override fun onDestroy() {
        super.onDestroy()
        find.close()
        if (isFinishing) browser.android.onAnswered(null)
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
        if (requestCode == AndroidPermissions.REQUEST) browser.android.onAnswered(this)
    }

    override fun onPageChanged() {
        val shown = browser.current
        if (page.session !== shown?.session || shown?.canBeSearched != true) find.close()
        if (page.session !== shown?.session) {
            page.releaseSession()
            if (shown?.session?.isOpen == true) page.setSession(shown.session)
        }
        page.visibility = if (shown == null) View.INVISIBLE else View.VISIBLE
        page.canTurnBySwipe = shown?.turnable?.isZoomed == false && !shown.isFullScreen
        row.show(shown?.turnable, shown?.isLoading ?: !browser.tabs.current.isBlank,
            shown?.opening?.url?.let { InkDisplay.hostOf(it) ?: it }, if (browser.isCurrentStopped) getString(R.string.page_stopped) else null, isSecure())
        failure.show(shown?.opening?.failure)
        showMenu()
        val question = shown?.prompts?.question
        if (question != null) {
            if (addressRow.isVisible) hideAddress()
            find.close()
        }
        showQuestion(question)
        val tab = browser.tabs.current
        showPrivacy(tab)
        showFullScreen(shown)
        val showing = tab.id to tab.isBlank
        if (showing == shownTab) return
        shownTab = showing
        if (tab.isBlank) showAddress() else hideAddress()
    }

    private fun showPrivacy(tab: Tab) {
        privateNote.isVisible = tab.isPrivate && tab.isBlank
        val (icon, description) = when {
            browser.isRecordingElsewhere -> R.drawable.ic_recording to R.string.tabs_recording
            tab.isPrivate -> R.drawable.ic_private to R.string.tabs_private
            else -> R.drawable.ic_tabs to R.string.tabs
        }
        tabs.icon = icon
        tabs.contentDescription = getString(description)
        hideFromRecents(tab.isPrivate)
    }

    /** A video wider than tall is turned on its side whatever Android's own rotation is set to. */
    private fun showFullScreen(shown: LivePage?) {
        val fills = shown?.isFullScreen == true
        page.keepScreenOn = fills && shown.isPlaying || shown?.isRecording == true
        requestedOrientation = if (fills && shown.isWide == true) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        if (fills == isFullScreen) return
        isFullScreen = fills
        if (fills) {
            if (addressRow.isVisible) hideAddress()
            find.close()
        }
        row.isVisible = !fills
        line.isVisible = !fills
        window.insetsController?.apply {
            systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (fills) hide(WindowInsets.Type.systemBars()) else show(WindowInsets.Type.systemBars())
        }
    }

    /** Having asked for the camera for sites, the app needs it from Android even to have the camera's own app take a photo. */
    private fun takePhoto(asked: Question.Files) = browser.media.ask(this, listOf(Manifest.permission.CAMERA)) { isGranted ->
        if (isGranted) browser.fileRequest.takePhoto(this, asked) else asked.onCancel()
    }

    private fun showQuestion(question: Question?) {
        val wasAsking = page.isAsking
        page.isAsking = question != null
        prompts.isPrivate = browser.tabs.current.isPrivate
        prompts.show(question)
        if (!wasAsking || question != null) return
        page.requestFocus()
        page.requestApplyInsets()
    }

    /** Without the permission files are still saved and calls go on, only this is not seen outside the app, so it is asked for once. */
    override fun askToNotify(onAnswered: () -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || inkPrefs().getBoolean(PREF_NOTIFICATIONS_ASKED, false)) return
        inkPrefs().edit { putBoolean(PREF_NOTIFICATIONS_ASKED, true) }
        browser.android.request(this, listOf(Manifest.permission.POST_NOTIFICATIONS), onAnswered)
    }

    private fun openTyped(): Boolean {
        if (address.text.isNullOrBlank()) return true
        hideAddress()
        val typed = address.text.toString()
        browser.open(Address.of(typed, browser.searchEngine), Address.withoutHttps(typed))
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
        find.open(shown.words, shown.tab.isPrivate)
    }

    private fun showAddress() {
        known = browser.places.bookmarks() + browser.places.history()
        addressRow.isVisible = true
        filledIn = browser.current?.opening?.failure?.url ?: browser.tabs.current.takeUnless { it.isUnnamed }?.url.orEmpty()
        address.setText(filledIn)
        address.imeOptions = ADDRESS_IME or privateIme(browser.tabs.current.isPrivate)
        address.selectAll()
        address.requestFocus()
        showMenu()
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
        showMenu()
    }

    private fun turn(by: Int) {
        browser.current?.link?.turn(by)
    }

    private fun showMenu() {
        val tab = browser.tabs.current
        val isFailed = browser.current?.opening?.failure != null
        val (address, title) = shownPage()
        menu.actions = listOfNotNull(
            addressAction().takeIf { !addressRow.isVisible },
            InkAction(R.drawable.ic_add, getString(R.string.tab_new)) { browser.openBlank() }.takeIf { !tab.isBlank },
            bookmarkAction().takeIf { !tab.isBlank },
            InkAction(R.drawable.ic_share, getString(R.string.share)) { browser.share(tab, address, title) }.takeIf { InkDisplay.siteOf(address) != null },
            InkAction(R.drawable.ic_find, getString(R.string.find)) { showFind() }.takeIf { browser.current?.canBeSearched == true },
            colorsAction().takeIf { browser.inkDisplay.isOn && !isFailed && !tab.isPrivate && InkDisplay.siteOf(tab.url) != null },
            desktopAction().takeIf { (tab.isDesktop || !isFailed && browser.current?.hasPage == true) && InkDisplay.siteOf(tab.url) != null },
            locationAction().takeUnless { isFailed },
            trackersAction().takeUnless { isFailed },
            InkAction(R.drawable.ic_forward, getString(R.string.forward)) { browser.current?.session?.goForward() }.takeIf { browser.current?.canGoForward == true },
            InkAction(R.drawable.ic_refresh, getString(R.string.reload)) { browser.reload() }.takeIf { !tab.isBlank },
        )
        menu.visibility = if (menu.actions.isEmpty()) View.INVISIBLE else View.VISIBLE
    }

    private fun shownSite() = browser.current?.takeIf { it.hasPage && it.opening.failure == null }?.let { InkDisplay.hostOf(it.tab.url) }

    private fun isSecure(): Boolean? = shownSite()?.let { browser.current?.isInsecure == false }

    /** Names the site shown, as its page may pretend to be of another. */
    private fun addressAction(): InkAction {
        val site = shownSite()
        val (icon, label) = when {
            site == null -> R.drawable.ic_search to getString(R.string.address)
            isSecure() == false -> R.drawable.ic_lock_open to getString(R.string.site_insecure, site)
            else -> R.drawable.ic_lock to site
        }
        return InkAction(icon, label) { showAddress() }
    }

    /** Offered only where it works: uBlock Origin would go on blocking whatever is answered here, and GeckoView 162 looks an exception up under https even for a page over http. */
    private fun trackersAction(): InkAction? {
        val page = browser.current ?: return null
        val site = page.trackers?.takeIf { browser.blocking == Blocking.TRACKERS && !page.tab.isPrivate && page.tab.url.startsWith("https://") } ?: return null
        return InkAction(R.drawable.ic_shield, getString(R.string.site_trackers)) {
            browser.trackerExceptions.change(site)
            browser.reload()
        }.apply { isOn = browser.trackerExceptions.has(site) }
    }

    /** The address and the title of what is on the screen: a page that did not open has the address of its own, while the tab still holds the page before it. */
    private fun shownPage(): Pair<String, String> {
        val tab = browser.tabs.current
        return browser.current?.opening?.failure?.let { it.url to "" } ?: (tab.url to tab.title)
    }

    private fun bookmarkAction(): InkAction {
        val (address, title) = shownPage()
        val isKept = browser.places.isBookmarked(address)
        return InkAction(R.drawable.ic_bookmark, getString(if (isKept) R.string.bookmark_remove else R.string.bookmark_add)) {
            if (isKept) browser.places.removeBookmark(address) else browser.places.bookmark(address, title, System.currentTimeMillis())
            showMenu()
        }.apply { isOn = isKept }
    }

    /** Only for a site that was answered once, to change the mind about it. */
    private fun locationAction(): InkAction? {
        val tab = browser.tabs.current
        val isAllowed = browser.locationOf(tab).isAllowed(tab.url) ?: return null
        return InkAction(R.drawable.ic_location, getString(R.string.location)) {
            browser.changeLocation(tab, !isAllowed, this)
        }.apply { isOn = isAllowed }
    }

    private fun desktopAction() = InkAction(R.drawable.ic_desktop, getString(R.string.site_desktop)) { browser.changeDesktop() }.apply { isOn = browser.tabs.current.isDesktop }

    private fun colorsAction(): InkAction {
        val url = browser.tabs.current.url
        val hasOwnColors = browser.inkDisplay.hasOwnColors(url)
        return InkAction(R.drawable.ic_colors, getString(R.string.site_colors)) { browser.changeInkDisplay { setOwnColors(url, !hasOwnColors) } }.apply { isOn = hasOwnColors }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val by = pageOf(keyCode)?.takeUnless { isFullScreen } ?: return super.onKeyDown(keyCode, event)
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
        pageOf(keyCode) != null && !isFullScreen && (find.isOpen || browser.current?.turnable != null) || super.onKeyUp(keyCode, event)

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
            isFullScreen -> browser.current?.session?.exitFullScreen()
            find.isOpen -> find.close()
            addressRow.isVisible && !tab.isBlank -> hideAddress()
            tab.isBlank && browser.tabs.all.size > 1 -> browser.close(tab)
            !browser.goBack() -> @Suppress("DEPRECATION") super.onBackPressed()
        }
    }

    private companion object {
        const val PADDING_DP = 12f
        const val ADDRESS_IME = EditorInfo.IME_ACTION_GO or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        const val SUGGEST_AFTER_MS = 300L
        const val PREF_NOTIFICATIONS_ASKED = "notifications_asked"
    }
}
