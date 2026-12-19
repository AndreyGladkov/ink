package io.github.andreygladkov.inkphone.contacts

import android.Manifest
import android.app.Activity
import android.database.ContentObserver
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.text.Editable
import android.text.SpannableString
import android.text.Spanned
import android.text.TextWatcher
import android.text.style.RelativeSizeSpan
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.core.view.isGone
import androidx.core.view.isInvisible
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.inkPrefs
import io.github.andreygladkov.ink.ui.BackToStart
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkEditText
import io.github.andreygladkov.ink.ui.InkHeader
import io.github.andreygladkov.ink.ui.InkPagedList
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.ui.LetterIndexView
import io.github.andreygladkov.ink.ui.PermissionGate
import io.github.andreygladkov.ink.ui.Picking
import io.github.andreygladkov.ink.ui.PickingBar
import io.github.andreygladkov.ink.ui.iconButton
import io.github.andreygladkov.inkphone.R
import io.github.andreygladkov.inkphone.TabScreen
import io.github.andreygladkov.inkphone.settings.opensSettings
import java.util.concurrent.Executors
import kotlin.math.roundToInt

class ContactsScreen(private val activity: Activity) : LinearLayout(activity), TabScreen {
    private val style = InkStyle.of(activity)
    private val repository = ContactsRepository(activity.contentResolver)
    private val permission = PermissionGate(activity, Manifest.permission.READ_CONTACTS, REQUEST_CONTACTS)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val density = resources.displayMetrics.density

    private val search = InkEditText(activity).apply {
        hint = SpannableString(context.getString(R.string.search_hint)).apply {
            setSpan(RelativeSizeSpan(InkStyle.SECONDARY_SCALE), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        setPadding((InkButton.PADDING_DP * resources.displayMetrics.density).roundToInt(), 0, 0, 0)
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) = applyQuery()
        })
    }
    private val clear = iconButton(activity, R.drawable.ic_close, activity.getString(R.string.clear_search)).apply {
        setOnClickListener { if (search.text.isNullOrEmpty()) closeSearch() else search.text = null }
    }
    private val list = InkPagedList(activity).apply {
        addFooterView(iconButton(activity, R.drawable.ic_add, activity.getString(R.string.contact_new)).apply {
            setOnClickListener { activity.startActivity(ContactEditActivity.intentForNew(activity)) }
        }, atStart = true)
        addFooterView(iconButton(activity, R.drawable.ic_search, activity.getString(R.string.search_hint)).apply {
            setOnClickListener { openSearch() }
        })
        opensSettings(activity)
    }
    override val pageRow = checkNotNull(list.detachFooter())
    private var isSearching = false
    private val index = LetterIndexView(activity) { letter -> jumpTo(letter) }
    private val message = InkTextView(activity).apply { gravity = Gravity.CENTER }
    private val action = InkButton(activity).apply { visibility = GONE }
    private val state = LinearLayout(activity).apply {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        visibility = GONE
        setBackgroundColor(style.background)
        val padding = (PADDING_DP * density).roundToInt()
        setPadding(padding, padding, padding, padding)
        addView(message, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(action, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            topMargin = padding
        })
    }

    private val writer = ContactWriter(activity.contentResolver)
    private val picking = Picking<Long>()
    private val back = BackToStart(activity) { if (picking.isActive) stopPicking() else closeSearch() }
    private val searchBar = searchBar()
    private val pickingBar = PickingBar(activity, ::stopPicking, onPickAll = {
        picking.pickAll(shown.map { it.contact.id })
        showPicking()
    }, onClearAll = {
        picking.clear()
        showPicking()
    }, onDelete = ::deletePicked).apply { isInvisible = true }

    private var entries: List<ContactEntry> = emptyList()
    private var shown: List<ContactEntry> = emptyList()
    private var loaded = false
    private var shownSignature: List<Pair<ContactSummary, String>> = emptyList()
    private val reload = Runnable { load() }
    private val observer = object : ContentObserver(mainHandler) {
        override fun onChange(selfChange: Boolean) {
            mainHandler.removeCallbacks(reload)
            mainHandler.postDelayed(reload, RELOAD_DEBOUNCE_MS)
        }
    }

    private val header = LinearLayout(activity).apply {
        orientation = VERTICAL
        addView(FrameLayout(activity).apply {
            addView(searchBar, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
            addView(pickingBar, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(InkHeader.line(activity))
        isGone = true
    }

    init {
        orientation = VERTICAL
        addView(header, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        list.setAside(index, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT).apply {
            topMargin = (INDEX_GAP_DP * density).roundToInt()
        })
        addView(FrameLayout(activity).apply {
            addView(list)
            addView(state)
        }, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        list.onPageShown = { first -> index.current = shown.getOrNull(first)?.letter }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        refresh()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        activity.contentResolver.unregisterContentObserver(observer)
        mainHandler.removeCallbacks(reload)
        back.isAway = false
    }

    override fun onResume() = refresh()

    override fun onHidden() = stopPicking()

    override fun onBackPressed() = back.onBackPressed()

    override fun onPermissionsResult() = refresh()

    private fun refresh() {
        if (!permission.isGranted) {
            showPermissionRequest()
            return
        }
        activity.contentResolver.unregisterContentObserver(observer)
        activity.contentResolver.registerContentObserver(ContactsContract.Contacts.CONTENT_URI, true, observer)
        load()
    }

    private fun load() {
        val options = ContactListOptions.from(activity.inkPrefs())
        loader.execute {
            val built = ContactList.build(repository.loadSummaries(), options, activity.resources.configuration.locales[0])
            val signature = built.map { it.contact to it.displayName }
            mainHandler.post {
                if (loaded && signature == shownSignature) return@post
                shownSignature = signature
                entries = built
                loaded = true
                applyQuery()
            }
        }
    }

    private fun applyQuery() {
        val query = search.text.toString()
        if (!loaded) return
        val anchorId = shown.getOrNull(list.firstPosition)?.contact?.id
        val previous = shown
        shown = ContactList.search(entries, query)
        val position = if (previous.size == shown.size) shown.indexOfFirst { it.contact.id == anchorId }.coerceAtLeast(0) else 0
        index.letters = ContactList.letters(shown)
        updatePicking()
        list.setAdapter(adapter(shown), position)
        when {
            shown.isNotEmpty() -> state.visibility = GONE
            query.isNotEmpty() -> showMessage(R.string.search_empty)
            else -> showMessage(R.string.contacts_empty)
        }
    }

    private fun startPicking(entry: ContactEntry) {
        if (activity.checkSelfPermission(Manifest.permission.WRITE_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            activity.requestPermissions(arrayOf(Manifest.permission.WRITE_CONTACTS), REQUEST_CONTACTS)
            return
        }
        search.clearFocus()
        activity.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(windowToken, 0)
        picking.start(entry.contact.id)
        showPicking()
    }

    private fun stopPicking() {
        if (!picking.isActive) return
        picking.stop()
        showPicking()
    }

    private fun toggle(entry: ContactEntry) {
        picking.toggle(entry.contact.id)
        showPicking()
    }

    private fun deletePicked() {
        val ids = shown.map { it.contact.id }.filter { it in picking }
        val deleted = ids.toSet()
        entries = entries.filter { it.contact.id !in deleted }
        shownSignature = shownSignature.filter { (contact, _) -> contact.id !in deleted }
        picking.stop()
        applyQuery()
        loader.execute {
            val failed = ids.count { !runCatching { writer.delete(it) }.getOrDefault(false) }
            mainHandler.post {
                PickingBar.reportFailedDeletes(activity, failed)
                if (failed > 0) {
                    shownSignature = emptyList()
                    load()
                }
            }
        }
    }

    private fun showPicking() {
        updatePicking()
        list.setAdapter(adapter(shown), list.firstPosition.takeIf { it < shown.size } ?: 0)
    }

    private fun updatePicking() {
        val ids = shown.map { it.contact.id }
        picking.keepOnly(ids)
        if (ids.isEmpty()) picking.stop()
        back.isAway = picking.isActive || isSearching
        header.isGone = !picking.isActive && !isSearching
        searchBar.isInvisible = picking.isActive
        pickingBar.isInvisible = !picking.isActive
        if (picking.isActive) pickingBar.show(picking.size, picking.allPicked(ids))
    }

    private fun openSearch() {
        isSearching = true
        updatePicking()
        search.requestFocus()
        activity.getSystemService(InputMethodManager::class.java)?.showSoftInput(search, 0)
    }

    private fun closeSearch() {
        isSearching = false
        search.clearFocus()
        activity.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(windowToken, 0)
        search.text = null
        updatePicking()
    }

    private fun jumpTo(letter: String) {
        val position = shown.indexOfFirst { it.letter == letter }
        if (position >= 0) list.showPageStartingAt(position)
    }

    private fun adapter(items: List<ContactEntry>) = object : InkPagedList.Adapter {
        override val count = items.size
        override fun itemId(position: Int) = items[position].contact.id
        override fun createView(position: Int): View = row(items[position])
    }

    private fun row(entry: ContactEntry): View {
        val name = InkButton(activity).apply {
            text = entry.displayName
            minHeight = (ROW_HEIGHT_DP * density).roundToInt()
            isBordered = false
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            if (picking.isActive) setOnClickListener { toggle(entry) } else {
                setOnClickListener { activity.startActivity(ContactCardActivity.intent(activity, entry.contact.id)) }
                setOnLongClickListener {
                    startPicking(entry)
                    true
                }
            }
        }
        if (!picking.isActive) return name
        val picked = entry.contact.id in picking
        return LinearLayout(activity).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(name, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
            addView(iconButton(activity, if (picked) R.drawable.ic_check_box else R.drawable.ic_check_box_blank, entry.displayName).apply {
                minHeight = (ROW_HEIGHT_DP * density).roundToInt()
                setOnClickListener { toggle(entry) }
            })
        }
    }

    private fun searchBar() = LinearLayout(activity).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(search, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        addView(InkHeader.fit(clear))
    }

    private fun showMessage(text: Int) {
        state.visibility = VISIBLE
        message.setText(text)
        action.visibility = GONE
    }

    private fun showPermissionRequest() {
        state.visibility = VISIBLE
        message.setText(R.string.contacts_permission_rationale)
        action.visibility = VISIBLE
        permission.bind(action)
    }


    companion object {
        const val REQUEST_CONTACTS = 1
        private const val PADDING_DP = 24f

        // Ten contacts fill a page of the Hisense A9; 48 dp is still Android's smallest comfortable touch target.
        private const val ROW_HEIGHT_DP = 48f
        private const val INDEX_GAP_DP = 8f
        private const val RELOAD_DEBOUNCE_MS = 500L
        private val loader = Executors.newSingleThreadExecutor()
    }
}
