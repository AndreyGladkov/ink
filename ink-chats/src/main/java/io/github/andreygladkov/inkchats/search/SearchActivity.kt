package io.github.andreygladkov.inkchats.search

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.EditorInfo
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.inkPrefs
import io.github.andreygladkov.ink.ui.ConversationRow
import io.github.andreygladkov.ink.ui.InkEditText
import io.github.andreygladkov.ink.ui.InkHeader
import io.github.andreygladkov.ink.ui.InkPagedList
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.ui.InkWindow
import io.github.andreygladkov.ink.ui.MessageDates
import io.github.andreygladkov.inkchats.LookActivity
import io.github.andreygladkov.inkchats.MessageLabels
import io.github.andreygladkov.inkchats.R
import io.github.andreygladkov.inkchats.chat.ChatActivity
import io.github.andreygladkov.inkchats.session
import org.drinkless.tdlib.TdApi
import kotlin.math.roundToInt

/** Finds chats and messages everywhere, or messages in the one chat of [EXTRA_CHAT]. */
class SearchActivity : LookActivity() {
    private sealed interface Item {
        data class Section(val title: Int) : Item
        data class Found(val chat: TdApi.Chat) : Item
        data class Said(val message: TdApi.Message) : Item
    }

    private val main = Handler(Looper.getMainLooper())
    private val chatId by lazy { intent.getLongExtra(EXTRA_CHAT, 0) }
    private val labels by lazy { MessageLabels(this) }
    private val dates by lazy { MessageDates.of(this) }
    private val scrolls by lazy { inkPrefs().getBoolean(InkPagedList.PREF_SCROLL, false) }
    private lateinit var field: InkEditText
    private lateinit var list: InkPagedList
    private lateinit var note: InkTextView
    private var asked = ""
    private var turn = 0
    private var waiting = 0
    private var problem: String? = null
    private var mine: List<TdApi.Chat> = emptyList()
    private var public: List<TdApi.Chat> = emptyList()
    private var messages: List<TdApi.Message> = emptyList()
    private var next: Next? = null
    private var items: List<Item> = emptyList()
    private val search = Runnable(::find)

    private sealed interface Next {
        data class Everywhere(val offset: String) : Next
        data class InChat(val from: Long) : Next

        /** The server cannot read a secret chat, so TDLib searches it on the phone by another request. */
        data class InSecretChat(val offset: String) : Next
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        field = InkEditText(this).apply {
            isBordered = true
            inputType = InputType.TYPE_CLASS_TEXT
            imeOptions = EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            contentDescription = getString(if (chatId == 0L) R.string.search else R.string.search_in_chat)
            doAfterTextChanged {
                main.removeCallbacks(search)
                main.postDelayed(search, TYPING_PAUSE_MS)
            }
        }
        list = InkPagedList(this).apply {
            addFooterView(InkHeader.back(this@SearchActivity, ::finish), atStart = true)
            onPageShown = { first -> if (!scrolls) loadNear(first) }
        }
        val pageRow = list.detachFooter()
        note = InkTextView(this).apply {
            gravity = Gravity.CENTER
            isVisible = false
            setBackgroundColor(InkStyle.of(this@SearchActivity).background)
        }
        InkWindow.setContent(this, LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(InkHeader.ofField(this@SearchActivity, field))
            addView(FrameLayout(this@SearchActivity).apply {
                addView(list)
                addView(note)
            }, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(pageRow, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }, underKeyboard = pageRow)
        field.requestFocus()
    }

    override fun onDestroy() {
        super.onDestroy()
        main.removeCallbacksAndMessages(null)
    }

    private fun find() {
        val query = field.text.toString().trim()
        if (query == asked) return
        asked = query
        turn++
        waiting = 0
        problem = null
        mine = emptyList()
        public = emptyList()
        messages = emptyList()
        next = null
        if (query.isEmpty()) return show()
        session.whenReady {
            if (isDestroyed || query != asked) return@whenReady
            if (chatId == 0L) {
                ask(TdApi.SearchChats(query, null, CHAT_COUNT)) {
                    mine = chatsOf(it)
                    show()
                }
                if (query.length >= MIN_PUBLIC_QUERY) ask(TdApi.SearchPublicChats(query, null)) { public = chatsOf(it) }
            }
            askMessages(firstMessages())
        }
    }

    /** What the server finds comes together, as a redraw for each part would only flash the panel. The user's own chats are found on the phone and do not wait. */
    private fun ask(query: TdApi.Function<*>, take: (TdApi.Object) -> Unit) {
        val asking = turn
        waiting++
        session.send(query) { result ->
            if (isDestroyed || asking != turn) return@send
            waiting--
            if (result is TdApi.Error) problem = result.message
            take(result)
            if (waiting == 0) show()
        }
        if (waiting > 0 && items.isEmpty()) say(getString(R.string.chats_loading))
    }

    private fun firstMessages() = when {
        chatId == 0L -> Next.Everywhere("")
        session.chats.chat(chatId)?.type is TdApi.ChatTypeSecret -> Next.InSecretChat("")
        else -> Next.InChat(0)
    }

    private fun askMessages(from: Next) {
        next = null
        when (from) {
            is Next.Everywhere -> ask(TdApi.SearchMessages(null, asked, from.offset, MESSAGE_COUNT, null, null, 0, 0)) { result ->
                if (result !is TdApi.FoundMessages) return@ask askLater(from)
                messages = messages + result.messages
                next = result.nextOffset.takeIf(String::isNotEmpty)?.let(Next::Everywhere)
            }
            is Next.InChat -> ask(TdApi.SearchChatMessages(chatId, null, asked, null, from.from, 0, MESSAGE_COUNT, null)) { result ->
                if (result !is TdApi.FoundChatMessages) return@ask askLater(from)
                messages = messages + result.messages
                next = result.nextFromMessageId.takeIf { it != 0L }?.let(Next::InChat)
            }
            is Next.InSecretChat -> ask(TdApi.SearchSecretMessages(chatId, asked, from.offset, MESSAGE_COUNT, null)) { result ->
                if (result !is TdApi.FoundMessages) return@ask askLater(from)
                messages = messages + result.messages
                next = result.nextOffset.takeIf(String::isNotEmpty)?.let(Next::InSecretChat)
            }
        }
    }

    private fun askLater(from: Next) {
        val asking = turn
        main.postDelayed({
            if (asking != turn || items.isEmpty()) return@postDelayed
            next = from
            loadNear(list.firstPosition)
        }, RETRY_MS)
    }

    private fun loadNear(position: Int) {
        val more = next ?: return
        if (waiting == 0 && position + LOAD_AHEAD > items.size) main.post { if (next == more) askMessages(more) }
    }

    private fun chatsOf(result: TdApi.Object) = (result as? TdApi.Chats)?.chatIds?.toList().orEmpty().mapNotNull(session.chats::chat)

    private fun show() {
        val shown = buildList {
            addSection(R.string.search_chats, mine.map(Item::Found))
            addSection(R.string.search_public, public.filter { found -> mine.none { it.id == found.id } }.map(Item::Found))
            addSection(R.string.search_messages, messages.map(Item::Said))
        }
        note.isVisible = false
        if (shown.isEmpty() && asked.isNotEmpty()) say(if (waiting > 0) getString(R.string.chats_loading) else problem ?: getString(R.string.search_nothing))
        if (shown == items) return loadNear(list.firstPosition)
        val goesOn = items.isNotEmpty() && shown.size > items.size && shown.take(items.size) == items
        val place = if (goesOn) list.firstPosition else 0
        items = shown
        val adapter = object : InkPagedList.Adapter {
            override val count = shown.size
            override fun itemId(position: Int) = position.toLong()
            override fun createView(position: Int): View {
                if (scrolls) main.post { loadNear(position) }
                return view(shown[position])
            }
        }
        if (goesOn) list.replaceAdapter(adapter, place) else list.setAdapter(adapter)
    }

    private fun MutableList<Item>.addSection(title: Int, found: List<Item>) {
        if (found.isEmpty()) return
        if (chatId == 0L) add(Item.Section(title))
        addAll(found)
    }

    private fun say(text: String) {
        note.text = text
        note.isVisible = true
    }

    private fun view(item: Item): View = when (item) {
        is Item.Section -> InkTextView(this).apply {
            setText(item.title)
            textScale = InkStyle.SECONDARY_SCALE
            isBold = true
            setPadding(dp(PADDING_DP), dp(PADDING_DP), dp(PADDING_DP), dp(TITLE_GAP_DP))
        }
        is Item.Found -> ConversationRow(this).apply {
            title.title = labels.title(item.chat, session.chats)
            preview.text = labels.preview(item.chat, session.chats)
            setOnClickListener { startActivity(ChatActivity.intent(this@SearchActivity, item.chat.id)) }
        }
        is Item.Said -> ConversationRow(this).apply {
            val message = item.message
            title.title = if (chatId == 0L) session.chats.chat(message.chatId)?.let { labels.title(it, session.chats) }.orEmpty() else session.chats.senderName(message.senderId)
            date.text = dates.listLabel(message.date * 1000L, System.currentTimeMillis())
            preview.text = Snippet.around(labels.body(message.content).text, asked)
            setOnClickListener { startActivity(ChatActivity.intent(this@SearchActivity, message.chatId, message.id)) }
        }
    }

    private fun dp(value: Float) = (value * resources.displayMetrics.density).roundToInt()

    companion object {
        private const val EXTRA_CHAT = "chat"

        /** Results wait for a pause in typing, since every redraw costs the e-ink panel a refresh. */
        private const val TYPING_PAUSE_MS = 500L

        // The server does not search public names by less.
        private const val MIN_PUBLIC_QUERY = 4
        private const val CHAT_COUNT = 20
        private const val MESSAGE_COUNT = 50
        private const val LOAD_AHEAD = 20
        private const val RETRY_MS = 5_000L
        private const val PADDING_DP = 12f
        private const val TITLE_GAP_DP = 4f

        fun intent(context: Context, chatId: Long = 0): Intent = Intent(context, SearchActivity::class.java).putExtra(EXTRA_CHAT, chatId)
    }
}
