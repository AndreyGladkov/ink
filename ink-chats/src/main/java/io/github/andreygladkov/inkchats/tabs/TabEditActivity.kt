package io.github.andreygladkov.inkchats.tabs

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.annotation.StringRes
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.ui.BackToStart
import io.github.andreygladkov.ink.ui.ConversationRow
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkEditText
import io.github.andreygladkov.ink.ui.InkHeader
import io.github.andreygladkov.ink.ui.InkPagedList
import io.github.andreygladkov.ink.ui.InkSettings
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.ui.InkWindow
import io.github.andreygladkov.inkchats.LookActivity
import io.github.andreygladkov.inkchats.MessageLabels
import io.github.andreygladkov.inkchats.R
import io.github.andreygladkov.inkchats.session
import org.drinkless.tdlib.TdApi
import kotlin.math.roundToInt

/** Names a tab and ticks the chats in it: a folder, a new one without [EXTRA_FOLDER], or the favorites kept on this phone. */
class TabEditActivity : LookActivity() {
    private val labels by lazy { MessageLabels(this) }
    private val folderId by lazy { intent.getIntExtra(EXTRA_FOLDER, 0) }
    private val isFavorites by lazy { intent.getBooleanExtra(EXTRA_FAVORITES, false) }
    private lateinit var name: InkEditText
    private lateinit var search: InkEditText
    private lateinit var iconButton: InkButton
    private lateinit var icons: IconGrid
    private lateinit var error: InkTextView
    private lateinit var list: InkPagedList
    private lateinit var note: InkTextView
    private var folder: TdApi.ChatFolder? = null
    private var before: Set<Long> = emptySet()
    private var choices: List<TdApi.Chat>? = null
    private var loadedName: String? = null
    private var restoredName: String? = null
    private var chosenIcon: String? = null
    private var isSaving = false
    private val changes = HashMap<Long, Boolean>()
    private val backToChats = BackToStart(this) { showIcons(false) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        list = InkPagedList(this).apply {
            addFooterView(InkHeader.save(this@TabEditActivity, ::save), atStart = true)
            addFooterView(InkHeader.cancel(this@TabEditActivity, ::finish))
        }
        val pageRow = list.detachFooter()
        name = field(R.string.tab_name).apply { filters = arrayOf(CodePointLimit(MAX_NAME)) }
        iconButton = InkButton(this).apply {
            paddingDp = ICON_PADDING_DP
            iconSizeDp = ICON_DP
            setOnClickListener { showIcons(!icons.isVisible) }
        }
        icons = IconGrid(this) {
            chosenIcon = it
            showIcon()
            showIcons(false)
        }.apply { isVisible = false }
        search = field(R.string.tab_find_chat).apply { doAfterTextChanged { show() } }
        error = InkSettings.hint(this, "").apply {
            isBold = true
            isVisible = false
        }
        note = InkTextView(this).apply {
            gravity = Gravity.CENTER
            setText(R.string.chats_loading)
            setBackgroundColor(InkStyle.of(this@TabEditActivity).background)
        }
        InkWindow.setContent(this, LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(LinearLayout(this@TabEditActivity).apply {
                orientation = LinearLayout.VERTICAL
                val padding = (PADDING_DP * resources.displayMetrics.density).roundToInt()
                setPadding(padding, padding / 2, padding, padding / 2)
                if (!isFavorites) addField(R.string.tab_name, nameRow())
                addField(R.string.tab_find_chat, search)
                addView(error)
            })
            addView(InkHeader.line(this@TabEditActivity))
            addView(FrameLayout(this@TabEditActivity).apply {
                addView(list)
                addView(note)
                addView(icons)
            }, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(pageRow, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }, underKeyboard = pageRow)
        savedInstanceState?.let { saved ->
            restoredName = saved.getString(STATE_NAME)
            chosenIcon = saved.getString(STATE_ICON)
            saved.getLongArray(STATE_ADDED)?.forEach { changes[it] = true }
            saved.getLongArray(STATE_REMOVED)?.forEach { changes[it] = false }
        }
        restoredName?.let(name::setText)
        showIcon()
        session.whenReady { if (!isDestroyed) load() }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (loadedName != null || !name.text.isNullOrEmpty()) outState.putString(STATE_NAME, name.text.toString())
        outState.putString(STATE_ICON, chosenIcon)
        outState.putLongArray(STATE_ADDED, changes.filterValues { it }.keys.toLongArray())
        outState.putLongArray(STATE_REMOVED, changes.filterValues { !it }.keys.toLongArray())
    }

    private fun field(@StringRes label: Int) = InkEditText(this).apply {
        isBordered = true
        imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        contentDescription = getString(label)
    }

    private fun nameRow() = LinearLayout(this).apply {
        isBaselineAligned = false
        addView(name, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        addView(iconButton, LinearLayout.LayoutParams(WRAP_CONTENT, MATCH_PARENT).apply { marginStart = (ICON_PADDING_DP * resources.displayMetrics.density).roundToInt() })
    }

    private fun showIcon() {
        val icon = chosenIcon ?: folder?.icon?.name
        iconButton.showFolderIcon(icon)
        icons.chosen = icon?.takeIf { it in FolderIcons.all } ?: FolderIcons.NONE
    }

    private fun showIcons(areShown: Boolean) {
        icons.isVisible = areShown
        iconButton.isSelected = areShown
        backToChats.isAway = areShown
        list.isPagerHidden = areShown
        if (areShown) getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(name.windowToken, 0)
    }

    @SuppressLint("GestureBackNavigation")
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (!backToChats.onBackPressed()) @Suppress("DEPRECATION") super.onBackPressed()
    }

    private fun LinearLayout.addField(@StringRes label: Int, field: View) {
        addView(InkSettings.hint(this@TabEditActivity, getString(label)))
        addView(field, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }

    private fun load() = loadAll(TdApi.ChatListMain()) {
        if (folderId == 0) return@loadAll ready(if (isFavorites) Favorites.get(this) else emptySet())
        loadAll(TdApi.ChatListFolder(folderId)) {
            session.send(TdApi.GetChatFolder(folderId)) { result ->
                if (isDestroyed) return@send
                if (result !is TdApi.ChatFolder) return@send finish()
                folder = result
                showIcon()
                val typed = name.text.toString().ifEmpty { restoredName }
                name.setText(result.name.text.text)
                loadedName = name.text.toString()
                typed?.let(name::setText)
                name.setSelection(name.length())
                ready(session.chats.list(TdApi.ChatListFolder(folderId)).map { it.id }.toSet() + result.includedChatIds.toSet() + result.pinnedChatIds.toSet())
            }
        }
    }

    /** TDLib gives a list in parts and answers with an error once there is no more of it. */
    private fun loadAll(source: TdApi.ChatList, onLoaded: () -> Unit) {
        session.send(TdApi.LoadChats(source, LOAD_COUNT)) { result ->
            when {
                isDestroyed -> Unit
                result is TdApi.Error && result.code == NOTHING_LEFT -> onLoaded()
                result is TdApi.Error -> window.decorView.postDelayed({ if (!isDestroyed) loadAll(source, onLoaded) }, RETRY_MS)
                else -> loadAll(source, onLoaded)
            }
        }
    }

    private fun ready(chosen: Set<Long>) {
        before = chosen
        val chats = session.chats.mainList().filterNot { isFavorites && session.chats.isSaved(it) }
        choices = chats.sortedByDescending { it.id in chosen }
        show()
    }

    private fun show() {
        val query = search.text.toString().trim()
        val shown = choices?.filter { labels.title(it, session.chats).contains(query, ignoreCase = true) } ?: return
        note.isVisible = shown.isEmpty()
        note.setText(R.string.tab_nothing_found)
        list.setAdapter(object : InkPagedList.Adapter {
            override val count = shown.size
            override fun itemId(position: Int) = shown[position].id
            override fun createView(position: Int): View = row(shown[position])
        })
    }

    private fun row(chat: TdApi.Chat) = ConversationRow(this).apply {
        title.title = labels.title(chat, session.chats)
        preview.setText(when {
            session.chats.isGroup(chat) -> R.string.kind_group
            session.chats.isChannel(chat) -> R.string.kind_channel
            session.chats.isBot(chat) -> R.string.kind_bot
            else -> R.string.kind_private
        })
        picked = isIn(chat.id)
        setOnClickListener {
            val isIn = !isIn(chat.id)
            if (isIn == chat.id in before) changes.remove(chat.id) else changes[chat.id] = isIn
            picked = isIn
        }
    }

    private fun isIn(id: Long) = changes[id] ?: (id in before)

    private fun save() {
        if (choices == null || isSaving) return
        val chosen = before + changes.filterValues { it }.keys - changes.filterValues { !it }.keys
        if (isFavorites) {
            Favorites.set(this, chosen)
            return finish()
        }
        val title = folder?.name?.text?.text?.takeIf { name.text.toString() == loadedName } ?: name.text.toString().trim()
        if (title.isEmpty()) return showError(getString(R.string.tab_needs_name))
        if (chosen.isEmpty() && folder?.let(FolderEdit::hasRule) != true) return showError(getString(R.string.tab_needs_chats))
        val edited = folder?.let { TdApi.EditChatFolder(folderId, FolderEdit.apply(it, title, changes, chosenIcon)) } ?: TdApi.CreateChatFolder(FolderEdit.create(title, chosen, chosenIcon))
        isSaving = true
        session.send(edited) { result ->
            isSaving = false
            if (isDestroyed) return@send
            if (result is TdApi.ChatFolderInfo) setResult(RESULT_OK, Intent().putExtra(EXTRA_FOLDER, result.id))
            if (result is TdApi.Error) showError(getString(R.string.tab_not_saved, result.message)) else finish()
        }
    }

    private fun showError(text: String) {
        error.text = text
        error.isVisible = true
    }

    companion object {
        const val EXTRA_FOLDER = "folder"
        private const val EXTRA_FAVORITES = "favorites"

        // The server cuts longer folder names.
        private const val MAX_NAME = 12
        private const val STATE_NAME = "name"
        private const val STATE_ICON = "icon"
        private const val STATE_ADDED = "added"
        private const val STATE_REMOVED = "removed"
        private const val LOAD_COUNT = 100
        private const val NOTHING_LEFT = 404
        private const val RETRY_MS = 5_000L
        private const val PADDING_DP = 16f
        private const val ICON_PADDING_DP = 12f
        private const val ICON_DP = 24f

        /** Null for a tab whose chats are not chosen one by one. */
        fun intent(context: Context, tab: ChatTab): Intent? = when (tab) {
            is ChatTab.Folder -> create(context).putExtra(EXTRA_FOLDER, tab.id)
            ChatTab.Kind.FAVORITES -> create(context).putExtra(EXTRA_FAVORITES, true)
            else -> null
        }

        fun create(context: Context) = Intent(context, TabEditActivity::class.java)
    }
}
