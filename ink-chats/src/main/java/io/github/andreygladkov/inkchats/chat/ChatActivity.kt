package io.github.andreygladkov.inkchats.chat

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast
import androidx.core.net.toUri
import androidx.core.view.isGone
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.inkPrefs
import io.github.andreygladkov.ink.ui.BackToStart
import io.github.andreygladkov.ink.ui.InkAction
import io.github.andreygladkov.ink.ui.InkActionMenu
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkHeader
import io.github.andreygladkov.ink.ui.InkPagedList
import io.github.andreygladkov.ink.ui.InkSettings
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.ui.InkWindow
import io.github.andreygladkov.ink.ui.MessageDates
import io.github.andreygladkov.ink.ui.iconButton
import io.github.andreygladkov.inkchats.LookActivity
import io.github.andreygladkov.inkchats.MessageLabels
import io.github.andreygladkov.inkchats.R
import io.github.andreygladkov.inkchats.chats.MainActivity
import io.github.andreygladkov.inkchats.media.DocumentKind
import io.github.andreygladkov.inkchats.media.DocumentRow
import io.github.andreygladkov.inkchats.media.FileRef
import io.github.andreygladkov.inkchats.media.FileState
import io.github.andreygladkov.inkchats.media.Media
import io.github.andreygladkov.inkchats.media.PhotoActivity
import io.github.andreygladkov.inkchats.media.PhotoPreview
import io.github.andreygladkov.inkchats.media.Picture
import io.github.andreygladkov.inkchats.media.Recording
import io.github.andreygladkov.inkchats.media.SavedFiles
import io.github.andreygladkov.inkchats.media.StickerPreview
import io.github.andreygladkov.inkchats.media.VoicePlayer
import io.github.andreygladkov.inkchats.media.VoiceRecorder
import io.github.andreygladkov.inkchats.media.VoiceRow
import io.github.andreygladkov.inkchats.proxy.ProxyEditActivity
import io.github.andreygladkov.inkchats.search.SearchActivity
import io.github.andreygladkov.inkchats.session
import org.drinkless.tdlib.TdApi
import kotlin.math.roundToInt
import io.github.andreygladkov.ink.R as InkR

class ChatActivity : LookActivity() {
    private val main = Handler(Looper.getMainLooper())
    private val chatId by lazy { intent.getLongExtra(EXTRA_CHAT_ID, 0) }
    private val history by lazy { ChatHistory(chatId) }
    private val labels by lazy { MessageLabels(this) }
    private val dates by lazy { MessageDates.of(this) }
    private val scrolls by lazy { inkPrefs().getBoolean(InkPagedList.PREF_SCROLL, false) }
    private lateinit var header: View
    private lateinit var list: InkPagedList
    private lateinit var note: InkTextView
    private lateinit var composeBar: ComposeBar
    private lateinit var voiceBar: VoiceBar
    private lateinit var join: InkButton
    private lateinit var start: InkButton
    private lateinit var botKeyboardView: BotKeyboardView
    private var botKeyboard: BotKeyboard? = null
    private var wantsBotKeyboard = true
    private var numberAskedBy: BotKeyboard? = null
    private var lastSaid: Pair<MessageButton.Action.Say, Long>? = null
    private var isTyping = false
    private lateinit var askBar: LinearLayout
    private lateinit var agree: InkButton
    private lateinit var replyBar: LinearLayout
    private lateinit var replyText: InkTextView
    private lateinit var back: View
    private lateinit var reply: View
    private lateinit var menu: InkActionMenu
    private var items: List<ChatItem>? = null
    private var isLoading = false
    private var isResumed = false
    private var isFound = false
    private var removable: TdApi.Chat? = null
    private var isBeingDeleted = false
    private var isToWrite = false
    private var isOpen = false
    private var shownDraft: String? = null
    private var shownReply = 0L
    private var replyingTo = 0L
    private var place = 0
    private var jumpingTo = 0L
    private var isLoadingNewer = false
    private var hasLostNewest = false
    private var hasLoadedNewer = false
    private var wasAtNewest = true
    private var opensAtEnd = false
    private var target: Long? = null
    private var selected: ChatMessage? = null
    private var allowed: TdApi.MessageProperties? = null
    private var highlighted: Long? = null
    private var isLeavingSelection = false
    private val bubbles = HashMap<Long, ChatBubble>()
    private val originals = HashMap<Long, TdApi.Message?>()
    private val voices = HashMap<Long, VoiceRow>()
    private val player by lazy { VoicePlayer(this, ::showPlayback) }
    private var voiceToPlay: Pair<Long, Int>? = null
    private val ad by lazy { ChannelAd(session, chatId, labels, links, adScreen) }
    private val adScreen = object : ChannelAd.Screen {
        override val isGone get() = isDestroyed
        override fun onAdChanged() = scheduleRedraw()
        override fun say(text: Int) = this@ChatActivity.say(text)
        override fun say(text: String) = this@ChatActivity.say(text)
        override fun enlarge(remoteFileId: String, width: Int, height: Int) = startActivity(PhotoActivity.intent(this@ChatActivity, remoteFileId, width, height))
    }
    private val links by lazy { LinkOpener(session, linkScreen) }
    private val linkScreen = object : LinkOpener.Screen {
        override val isGone get() = isDestroyed
        override fun openChat(chatId: Long, messageId: Long) =
            if (chatId == this@ChatActivity.chatId && messageId != 0L) goTo(messageId) else startActivity(intent(this@ChatActivity, chatId, messageId))
        override fun openProxy(url: String) = startActivity(Intent(this@ChatActivity, ProxyEditActivity::class.java).setData(url.toUri()))
        override fun openLink(url: String) = open(url)
        override fun askToOpen(url: String) = this@ChatActivity.askToOpen(url)
    }
    private val backToChat = BackToStart(this, ::clearSelection)
    private val askedPhotos = HashMap<Int, Long>()
    private val fileStates = HashMap<Int, FileState>()
    private var scrolledTo = 0L
    private var viewedTo = 0L
    private val redraw = Runnable { if (isResumed) show() }
    private val markRead = Runnable(::markShownRead)
    private val observer: (TdApi.Object) -> Unit = ::onUpdate

    private val chat: TdApi.Chat? get() = session.chats.chat(chatId)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        list = InkPagedList(this, anchorEnd = true, dividers = false, alignEnd = false).apply {
            onPageShown = ::onPageShown
            back = InkHeader.back(this@ChatActivity, ::finish)
            reply = iconButton(this@ChatActivity, R.drawable.ic_reply, getString(R.string.reply)).apply {
                isVisible = false
                setOnClickListener { selected?.let(::startReply) }
            }
            menu = InkActionMenu(this@ChatActivity).apply { isVisible = false }
            addFooterView(back, atStart = true)
            addFooterView(reply, atStart = true)
            addFooterView(menu)
        }
        val pageRow = list.detachFooter()
        header = InkHeader.of(this, "", null)
        note = InkTextView(this).apply {
            gravity = Gravity.CENTER
            setText(R.string.chats_loading)
            setBackgroundColor(InkStyle.of(this@ChatActivity).background)
        }
        composeBar = ComposeBar(this, ::sendText, ::record, ::switchKeyboard).apply { isVisible = false }
        voiceBar = VoiceBar(this, session.unsentVoices, chatId, ::sendVoice, ::showCompose)
        join = InkSettings.rowButton(this, getString(R.string.join), ::join).apply { isVisible = false }
        start = InkSettings.rowButton(this, getString(R.string.bot_start), ::startBot).apply { isVisible = false }
        botKeyboardView = BotKeyboardView(this) { button -> botKeyboard?.let { onButton(it.messageId, button.action) } }.apply {
            isVisible = false
            setOnApplyWindowInsetsListener { _, insets ->
                isTyping = insets.isVisible(WindowInsets.Type.ime())
                showBotKeyboard()
                insets
            }
        }
        replyText = InkTextView(this).apply {
            textScale = InkStyle.SECONDARY_SCALE
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        replyBar = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            isVisible = false
            setPadding((DAY_PADDING_DP * resources.displayMetrics.density).roundToInt(), 0, 0, 0)
            addView(replyText, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(iconButton(this@ChatActivity, InkR.drawable.ic_close, getString(R.string.reply_cancel)).apply { setOnClickListener { setReply(0) } })
        }
        agree = InkButton(this).apply {
            isBordered = false
            textScale = InkStyle.SECONDARY_SCALE
            maxLines = 3
            ellipsize = TextUtils.TruncateAt.MIDDLE
        }
        askBar = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            isVisible = false
            addView(agree, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(iconButton(this@ChatActivity, InkR.drawable.ic_close, getString(R.string.link_cancel)).apply { setOnClickListener { closeQuestion() } })
        }
        InkWindow.setContent(this, LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(header)
            addView(FrameLayout(this@ChatActivity).apply {
                addView(list)
                addView(note)
            }, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(askBar, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(botKeyboardView, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(replyBar, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(composeBar, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(voiceBar, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(join, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(start, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(pageRow, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }, underKeyboard = pageRow)
        if (savedInstanceState == null && intent.getBooleanExtra(EXTRA_WRITE, false)) {
            isToWrite = true
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        session.observe(observer)
        openChat()
    }

    override fun onResume() {
        super.onResume()
        isResumed = true
        voiceBar.showUnsent()
        scheduleRedraw()
        if (selected == null) showCompose()
        if (isFound) {
            setOpen(true)
            loadNewer()
        }
        markShownRead()
    }

    override fun onPause() {
        super.onPause()
        isResumed = false
        voiceBar.hold()
        if (!session.isReady) return
        saveDraft()
        setOpen(false)
        if (items != null) history.detach()
    }

    /** TDLib counts how many times a chat was opened, and lets go of it only after as many closings. */
    private fun setOpen(open: Boolean) {
        if (open == isOpen) return
        isOpen = open
        session.send(if (open) TdApi.OpenChat(chatId) else TdApi.CloseChat(chatId))
        if (open && chat?.let(session.chats::isChannel) == true) ad.load()
    }

    override fun onDestroy() {
        super.onDestroy()
        session.stopObserving(observer)
        player.stop()
        main.removeCallbacksAndMessages(null)
    }

    /** Opened from a notification after the process was gone, the screen comes before TDLib has its chats back. */
    private fun openChat() {
        if (!session.isReady) return
        session.send(TdApi.GetChat(chatId)) { result ->
            if (isDestroyed) return@send
            if (result is TdApi.Error) return@send note.setText(R.string.chat_missing)
            isFound = true
            // TDLib sends no update when what may be deleted changes, so only a fresh answer tells it.
            removable = result as? TdApi.Chat
            if (chat?.isMarkedAsUnread == true) session.send(TdApi.ToggleChatIsMarkedAsUnread(chatId, false))
            if (isResumed) setOpen(true)
            loadBotKeyboard()
            val wanted = intent.getLongExtra(EXTRA_MESSAGE_ID, 0)
            if (wanted != 0L) goTo(wanted) else openAtUnread()
        }
    }

    private fun onUpdate(update: TdApi.Object) {
        if (update is TdApi.UpdateAuthorizationState) {
            if (session.isReady) openChat() else if (update.authorizationState is TdApi.AuthorizationStateLoggingOut) finish()
            return
        }
        if (update is TdApi.UpdateBasicGroup) return scheduleRedraw()
        if (update is TdApi.UpdateFile) return onFile(update.file)
        if (update is TdApi.UpdateChatDraftMessage && update.chatId == chatId) return followDraft()
        if (update is TdApi.UpdateChatReplyMarkup && update.chatId == chatId) return useBotKeyboard(update.replyMarkupMessage)
        if (update is TdApi.UpdateChatLastMessage && update.chatId == chatId) return onLastMessage(update.lastMessage?.id ?: 0)
        if (history.apply(update)) {
            scheduleRedraw()
            if (history.size == 0) loadNewer()
        } else if (update is TdApi.UpdateChatTitle || update is TdApi.UpdateChatPermissions || update is TdApi.UpdateSupergroup) {
            scheduleRedraw()
        }
    }

    private fun scheduleRedraw() {
        if (items != null && !main.hasCallbacks(redraw)) main.postDelayed(redraw, REDRAW_DELAY_MS)
    }

    /** A download reports every part of a file it gets; the panel is redrawn only when it starts, stops or ends. */
    private fun onFile(file: TdApi.File) {
        val state = FileState.of(file)
        if (fileStates.put(file.id, state) != state) scheduleRedraw()
        val (message, awaited) = voiceToPlay ?: return
        if (awaited != file.id || state != FileState.READY) return
        voiceToPlay = null
        if (isResumed) play(message, FileRef.of(file) { null }, canDownload = false)
    }

    /** Paging back from the newest message through a long unread stretch could stop short of its start, and so mark what is before as read. */
    private fun openAtUnread() {
        val lastRead = chat?.lastReadInboxMessageId ?: 0
        if (lastRead == 0L || (chat?.unreadCount ?: 0) <= LOAD_NEWER_COUNT) return loadOlder()
        leavePlace(toNewest = false)
        load(TdApi.GetChatHistory(chatId, lastRead, LOAD_AHEAD - LOAD_NEWER_COUNT, LOAD_NEWER_COUNT, false)) { result ->
            if (result is TdApi.Messages && result.messages.any { it != null && it.id > lastRead }) {
                history.addNewer(result, lastRead, chat?.lastMessage?.id ?: 0)
                return@load show()
            }
            leavePlace(toNewest = true)
            loadOlder()
        }
    }

    private fun loadOlder() {
        if (isLoading || history.hasAll) return
        isLoading = true
        val from = history.oldestId
        load(TdApi.GetChatHistory(chatId, from, 0, LOAD_COUNT, false)) { result ->
            isLoading = false
            if (result !is TdApi.Messages) {
                if (items == null) note.text = (result as? TdApi.Error)?.message.orEmpty()
                return@load retry(::loadOlder)
            }
            history.addOlder(result, from)
            if (needsMoreToOpen()) loadOlder() else show()
        }
    }

    private fun onLastMessage(id: Long) {
        if (items == null) return
        if (id == 0L && history.hasNewest && history.size > 0) {
            // After a long break TDLib first takes the last message away, and then tells only of the newest one.
            history.detach()
            hasLostNewest = true
        } else if (hasLostNewest || history.hasNewest && id > history.newestId) {
            history.detach()
            loadNewer()
        }
    }

    /** TDLib tells of every new message only in an open chat, and after a long break only of the last one. */
    private fun loadNewer() {
        if (isLoadingNewer || history.hasNewest || items == null || !isResumed) return
        if (history.size == 0) return goToNewest()
        isLoadingNewer = true
        val from = history.newestId
        load(TdApi.GetChatHistory(chatId, from, 1 - LOAD_NEWER_COUNT, LOAD_NEWER_COUNT, false)) { result ->
            if (result !is TdApi.Messages) return@load retry {
                isLoadingNewer = false
                loadNewer()
            }
            isLoadingNewer = false
            hasLostNewest = false
            history.addNewer(result, from, chat?.lastMessage?.id ?: 0)
            hasLoadedNewer = true
            scheduleRedraw()
        }
    }

    /** An answer that comes after the chat was opened at another place is dropped. */
    private fun load(query: TdApi.GetChatHistory, onLoaded: (TdApi.Object) -> Unit) {
        val asked = place
        session.send(query) { if (!isDestroyed && asked == place) onLoaded(it) }
    }

    private fun retry(load: () -> Unit) {
        val asked = place
        main.postDelayed({ if (asked == place) load() }, RETRY_MS)
    }

    private fun leavePlace(toNewest: Boolean) {
        place++
        jumpingTo = 0
        main.removeCallbacks(redraw)
        history.clear(endsAtNewest = toNewest)
        items = null
        isLoading = false
        isLoadingNewer = false
        hasLostNewest = false
    }

    private fun goToNewest() {
        leavePlace(toNewest = true)
        opensAtEnd = true
        loadOlder()
    }

    /** The place being read is left only when the message is found. */
    private fun goTo(messageId: Long) {
        val position = items?.indexOfFirst { it.id == messageId } ?: -1
        if (position >= 0) {
            highlight(messageId)
            return list.showPageOf(position)
        }
        jumpingTo = messageId
        session.send(TdApi.GetChatHistory(chatId, messageId, -LOAD_COUNT / 2, LOAD_COUNT, false)) { result ->
            if (isDestroyed || jumpingTo != messageId) return@send
            jumpingTo = 0
            if (result !is TdApi.Messages || result.messages.none { it?.id == messageId }) {
                if (result is TdApi.Error) say(result.message) else say(R.string.message_gone)
                if (items == null) openAtUnread()
                return@send
            }
            leavePlace(toNewest = false)
            history.addNewer(result, messageId, chat?.lastMessage?.id ?: 0)
            highlight(messageId)
            target = messageId
            show()
        }
    }

    /** TDLib may first give only the few messages it has at hand; the first page to open is the one with the first unread message. */
    private fun needsMoreToOpen(): Boolean {
        if (items != null || history.hasAll) return false
        val lastRead = chat?.lastReadInboxMessageId ?: 0
        val hasUnreadBefore = (chat?.unreadCount ?: 0) > 0 && history.oldestId > lastRead
        return history.size < LOAD_COUNT || hasUnreadBefore && history.size < MAX_TO_OPEN
    }

    private fun show() {
        val chat = chat ?: return
        InkHeader.setTitle(header, labels.title(chat, session.chats))
        if (selected == null) showCompose()
        if (selected.let { it != null && it.id !in history }) clearSelection()
        val messages = history.all.map { message(it, chat) }
        val sponsored = ad.shown?.takeIf { history.hasNewest && messages.isNotEmpty() }
        val shown = ChatItems.build(messages, session.chats.isGroup(chat), dates::dayOf) + listOfNotNull(sponsored?.let(ChatItem::Sponsored))
        note.isVisible = shown.isEmpty()
        note.setText(R.string.chat_empty)
        val before = items
        val position = placeIn(shown, before, chat)
        target = null
        opensAtEnd = false
        hasLoadedNewer = false
        wasAtNewest = history.hasNewest || wasAtNewest && (isLoadingNewer || hasLostNewest)
        items = shown
        updateMenu()
        if (shown == before) return
        bubbles.clear()
        voices.clear()
        val adapter = object : InkPagedList.Adapter {
            override val count = shown.size
            override fun itemId(position: Int) = shown[position].id
            override fun createView(position: Int): View {
                if (scrolls) onRowScrolledTo(position)
                return view(shown[position])
            }
        }
        list.replaceAdapter(adapter, position.coerceAtLeast(0))
    }

    private fun firstUnread(shown: List<ChatItem>, chat: TdApi.Chat): Int {
        if (chat.unreadCount == 0) return lastPost(shown)
        return shown.indexOfFirst { it is ChatItem.Bubble && !it.message.isOutgoing && it.id > chat.lastReadInboxMessageId }.takeIf { it >= 0 } ?: lastPost(shown)
    }

    private fun lastPost(shown: List<ChatItem>) = shown.indexOfLast { it is ChatItem.Bubble }

    private fun placeIn(shown: List<ChatItem>, before: List<ChatItem>?, chat: TdApi.Chat): Int {
        val isAtEnd = !scrolls && list.page == 0 && wasAtNewest
        return when {
            target != null -> shown.indexOfFirst { it.id == target }
            opensAtEnd -> lastPost(shown)
            before == null || isAtEnd && hasLoadedNewer -> firstUnread(shown, chat)
            isAtEnd && before.lastOrNull() !is ChatItem.Sponsored -> lastPost(shown)
            isAtEnd -> shown.lastIndex
            else -> {
                placeOf(before, shown, list.firstPosition) ?: list.firstPosition.coerceAtMost(shown.lastIndex)
            }
        }
    }

    /** The title of a day moves up when more of that day is loaded, so the place is held by the message after it. */
    private fun placeOf(before: List<ChatItem>, shown: List<ChatItem>, first: Int): Int? {
        val held = (first..before.lastIndex).find { before[it] is ChatItem.Bubble } ?: return null
        val place = shown.indexOfFirst { it.id == before[held].id }.takeIf { it >= 0 } ?: return null
        val withTitle = place - (held - first)
        return if (shown.getOrNull(withTitle)?.id == before[first].id) withTitle else place
    }

    private fun message(message: TdApi.Message, chat: TdApi.Chat): ChatMessage {
        val sender = message.senderId
        val media = Media.of(message.content, session.chats::file)
        val delivery = when {
            message.sendingState is TdApi.MessageSendingStateFailed -> Delivery.FAILED
            message.sendingState != null -> Delivery.SENDING
            !message.isOutgoing || message.isChannelPost -> Delivery.INCOMING
            message.id <= chat.lastReadOutboxMessageId -> Delivery.READ
            else -> Delivery.SENT
        }
        return ChatMessage(message.id, message.date * 1000L, (sender as? TdApi.MessageSenderUser)?.userId ?: (sender as? TdApi.MessageSenderChat)?.chatId ?: 0,
            session.chats.senderName(sender), if (media == null) labels.body(message.content) else labels.caption(message.content), delivery, media, message.canBeSaved,
            (message.sendingState as? TdApi.MessageSendingStateFailed)?.let { Failure(it.canRetry, it.error.message) }, reply(message), MessageButton.rows(message.replyMarkup))
    }

    private fun reply(message: TdApi.Message): Reply? {
        val replyTo = message.replyTo as? TdApi.MessageReplyToMessage ?: return null
        val isHere = replyTo.chatId == chatId
        val original = if (isHere) history[replyTo.messageId] ?: originals[replyTo.messageId] else null
        val said = replyTo.quote?.text?.text ?: (original?.content ?: replyTo.content)?.let { labels.body(it).text } ?: "…"
        val author = original?.let { session.chats.senderName(it.senderId) }.orEmpty()
        return Reply(if (isHere) replyTo.messageId else 0, listOf(author, said.replace('\n', ' ')).filter(String::isNotEmpty).joinToString(": "))
    }

    /** The line keeps its height when the words come, so the page stays as it is laid out. */
    private fun loadOriginals(positions: IntRange) {
        positions.mapNotNull { (items?.getOrNull(it) as? ChatItem.Bubble)?.message?.reply?.messageId }
            .filter { it != 0L && it !in history && it !in originals }
            .forEach { id ->
                originals[id] = null
                session.send(TdApi.GetMessage(chatId, id)) { result ->
                    if (isDestroyed || result !is TdApi.Message) return@send
                    originals[id] = result
                    scheduleRedraw()
                }
            }
    }

    private fun highlight(messageId: Long?) {
        highlighted = messageId
        bubbles.forEach { (id, bubble) -> bubble.isHighlighted = id == messageId }
    }

    private fun select(message: ChatMessage) {
        selected = message
        highlight(message.id)
        backToChat.isAway = true
        back.isVisible = false
        list.isPagerHidden = true
        // It keeps its room, so the messages do not move under the finger that picks one of them.
        if (composeBar.isVisible) composeBar.isInvisible = true
        getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(composeBar.windowToken, 0)
        updateMenu()
        session.send(TdApi.GetMessageProperties(chatId, message.id)) { result ->
            if (isDestroyed || selected?.id != message.id || result !is TdApi.MessageProperties) return@send
            allowed = result
            updateMenu()
        }
    }

    private fun clearSelection() {
        selected = null
        allowed = null
        highlight(null)
        backToChat.isAway = false
        back.isVisible = true
        list.isPagerHidden = false
        showCompose()
        updateMenu()
    }

    private fun showCompose() {
        val chat = chat ?: return
        join.isVisible = session.chats.canJoin(chat)
        composeBar.canRecord = session.chats.canSendVoice(chat)
        start.isVisible = session.chats.canWrite(chat) && session.chats.isBot(chat) && chat.lastMessage == null && history.hasAll && history.size == 0
        if (!start.isVisible) start.isEnabled = true
        composeBar.isVisible = session.chats.canWrite(chat) && !voiceBar.isVisible && !start.isVisible
        showBotKeyboard()
        replyBar.isVisible = replyingTo != 0L && (composeBar.isVisible || voiceBar.isVisible)
        if (shownDraft == null) followDraft()
        if (isToWrite && composeBar.isVisible) {
            isToWrite = false
            composeBar.field.requestFocus()
        }
    }

    private fun loadBotKeyboard() {
        val messageId = chat?.replyMarkupMessageId?.takeIf { it != 0L } ?: return useBotKeyboard(null)
        session.send(TdApi.GetMessage(chatId, messageId)) { result ->
            if (!isDestroyed && chat?.replyMarkupMessageId == messageId) useBotKeyboard(result as? TdApi.Message)
        }
    }

    private fun useBotKeyboard(message: TdApi.Message?) {
        val keyboard = BotKeyboard.of(message)
        if (keyboard == botKeyboard) return
        botKeyboard = keyboard
        wantsBotKeyboard = keyboard?.opensItself == true
        if (numberAskedBy != null && numberAskedBy?.messageId != keyboard?.messageId) closeQuestion()
        composeBar.hasKeyboard = keyboard != null
        composeBar.field.hint = keyboard?.placeholder
        botKeyboardView.rows = keyboard?.rows.orEmpty()
        showBotKeyboard()
    }

    /** With the letters open as well the chat would have no room left. */
    private fun showBotKeyboard() {
        botKeyboardView.isVisible = botKeyboard != null && wantsBotKeyboard && !isTyping && !composeBar.isGone
    }

    private fun switchKeyboard() {
        wantsBotKeyboard = isTyping || !wantsBotKeyboard
        if (isTyping) getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(composeBar.windowToken, 0) else showBotKeyboard()
    }

    private fun startBot() {
        val botId = chat?.let(session.chats::botId) ?: return
        start.isEnabled = false
        session.send(TdApi.SendBotStartMessage(botId, chatId, "")) { result ->
            if (isDestroyed) return@send
            if (result !is TdApi.Error) return@send
            start.isEnabled = true
            say(result.message)
        }
    }

    private fun askToGivePhone() {
        val me = session.chats.me() ?: return
        val keyboard = botKeyboard ?: return
        ask(getString(R.string.bot_give_phone, "+${me.phoneNumber.removePrefix("+")}")) {
            answerBot(keyboard, TdApi.InputMessageContact(TdApi.Contact(me.phoneNumber, me.firstName, me.lastName, "", me.id)))
        }
        numberAskedBy = keyboard
    }

    /** An e-ink panel shows a tap late, and TDLib takes a message at once, so only time tells a second tap from another answer. */
    private fun say(answer: MessageButton.Action.Say) {
        val keyboard = botKeyboard ?: return
        val now = SystemClock.uptimeMillis()
        if (lastSaid?.let { (said, at) -> said == answer && now - at < REPEATED_TAP_MS } == true) return
        lastSaid = answer to now
        answerBot(keyboard, TdApi.InputMessageText(TdApi.FormattedText(answer.text, emptyArray()), null, false))
    }

    /** What is typed in the field stays there. In a group a bot may see only the answers to its own messages. */
    private fun answerBot(keyboard: BotKeyboard, content: TdApi.InputMessageContent) {
        val isAlone = chat?.type is TdApi.ChatTypePrivate
        session.send(TdApi.SendMessage(chatId, null, replyTo(if (isAlone) 0 else keyboard.messageId), null, null, content)) { result ->
            if (result is TdApi.Error) {
                if (isDestroyed) return@send
                lastSaid = null
                opensAtEnd = false
                return@send say(result.message)
            }
            if (!keyboard.isOneTime) return@send
            session.send(TdApi.DeleteChatReplyMarkup(chatId, keyboard.messageId))
            if (isDestroyed || botKeyboard?.messageId != keyboard.messageId) return@send
            wantsBotKeyboard = false
            showBotKeyboard()
        }
        showSent()
    }

    private fun updateMenu() {
        reply.isVisible = allowed?.canBeReplied == true && chat?.let(session.chats::canWrite) == true
        val message = selected
        menu.actions = if (message != null) actionsOn(message) else listOfNotNull(
            InkAction(R.drawable.ic_search, getString(R.string.search_in_chat)) { startActivity(SearchActivity.intent(this, chatId)) }.takeIf { items != null },
            InkAction(InkR.drawable.ic_page_down, getString(R.string.to_newest), onClick = ::goToNewest).takeIf { !history.hasNewest && items != null },
        ) + removals()
        menu.isVisible = menu.actions.isNotEmpty()
    }

    /** For a group "for all users" would mean everyone's messages, so only a chat of two offers it. */
    private fun removals(): List<InkAction> {
        val chat = removable ?: return emptyList()
        val isPrivate = chat.type is TdApi.ChatTypePrivate
        return listOfNotNull(
            removal(R.string.chat_clear, R.string.chat_clear_confirm, TdApi.DeleteChatHistory(chatId, false, false)).takeIf { chat.canBeDeletedOnlyForSelf && !items.isNullOrEmpty() },
            removal(R.string.chat_delete_for_me, R.string.delete_confirm, TdApi.DeleteChatHistory(chatId, true, false)).takeIf { chat.canBeDeletedOnlyForSelf && isPrivate },
            removal(R.string.chat_delete_for_both, R.string.chat_delete_for_both_confirm, TdApi.DeleteChatHistory(chatId, true, true)).takeIf { chat.canBeDeletedForAllUsers && isPrivate },
        )
    }

    private fun removal(name: Int, question: Int, query: TdApi.DeleteChatHistory) = InkAction(InkR.drawable.ic_delete, getString(name), getString(question)) {
        val spoken = items.orEmpty().filterIsInstance<ChatItem.Bubble>().map(ChatItem.Bubble::message)
        if (query.removeFromChatList) holdDraft()
        session.send(query) { result ->
            if (result is TdApi.Error) {
                if (query.removeFromChatList) returnDraft()
                if (!isDestroyed) say(result.message)
                return@send
            }
            spoken.forEach(::forgetRecording)
            if (query.removeFromChatList) voiceBar.discardAll()
            if (isDestroyed) return@send
            if (query.removeFromChatList) finish() else goToNewest()
        }
    }

    /** A chat with a draft stays in the list, or comes back to it, even with no messages left. */
    private fun holdDraft() {
        isBeingDeleted = true
        if (chat?.draftMessage != null) session.send(TdApi.SetChatDraftMessage(chatId, null, null))
    }

    private fun returnDraft() {
        isBeingDeleted = false
        shownDraft = ""
        shownReply = 0
        if (!isResumed) saveDraft()
    }

    private fun forgetDraft() {
        composeBar.field.setText("")
        setReply(0)
        shownDraft = ""
        shownReply = 0
    }

    private fun actionsOn(message: ChatMessage) = listOfNotNull(
        InkAction(R.drawable.ic_copy, getString(R.string.copy)) { copy(message) }.takeIf { message.canSave && message.words.isNotEmpty() },
        delete(message, R.string.delete_for_all, isForAll = true).takeIf { allowed?.canBeDeletedForAllUsers == true },
        delete(message, R.string.delete_for_me, isForAll = false).takeIf { allowed?.canBeDeletedOnlyForSelf == true },
    )

    private fun copy(message: ChatMessage) {
        copy(message.words)
        clearSelection()
    }

    private fun copy(text: String) = getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(null, text))

    private fun onButton(messageId: Long, action: MessageButton.Action) {
        when (action) {
            is MessageButton.Action.Open -> links.open(action.url, isDisguised = true)
            is MessageButton.Action.Answer -> askBot(messageId, action.data.toByteArray())
            is MessageButton.Action.Copy -> {
                copy(action.text)
                say(R.string.button_copied)
            }
            is MessageButton.Action.Write -> session.send(TdApi.CreatePrivateChat(action.userId, false)) { result ->
                if (isDestroyed) return@send
                if (result is TdApi.Chat) startActivity(intent(this, result.id)) else if (result is TdApi.Error) say(result.message)
            }
            is MessageButton.Action.Say -> say(action)
            MessageButton.Action.GivePhone -> askToGivePhone()
            MessageButton.Action.Unsupported -> say(R.string.button_unsupported)
        }
    }

    private fun askBot(messageId: Long, data: ByteArray) = session.send(TdApi.GetCallbackQueryAnswer(chatId, messageId, TdApi.CallbackQueryPayloadData(data))) { result ->
        if (isDestroyed) return@send
        if (result is TdApi.Error) return@send say(result.message)
        if (result !is TdApi.CallbackQueryAnswer) return@send
        if (result.text.isNotEmpty()) say(result.text)
        if (result.url.isNotEmpty()) links.open(result.url, isDisguised = true)
    }

    private fun delete(message: ChatMessage, name: Int, isForAll: Boolean) = InkAction(InkR.drawable.ic_delete, getString(name), getString(R.string.delete_confirm)) {
        forgetRecording(message)
        session.send(TdApi.DeleteMessages(chatId, longArrayOf(message.id), isForAll)) { result ->
            if (result is TdApi.Error && !isDestroyed) say(result.message)
        }
        clearSelection()
    }

    private fun forgetRecording(message: ChatMessage) {
        (message.media as? Media.Document)?.takeIf { it.kind == DocumentKind.VOICE }?.let { VoiceRecorder.delete(this, it.file.path) }
    }

    private fun askToOpen(url: String) = ask(getString(R.string.link_open, url)) { open(url) }

    private fun closeQuestion() {
        askBar.isVisible = false
        numberAskedBy = null
    }

    private fun ask(question: String, onAgreed: () -> Unit) {
        numberAskedBy = null
        agree.text = question
        agree.setOnClickListener {
            closeQuestion()
            onAgreed()
        }
        askBar.isVisible = true
    }

    private fun open(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, url.toUri().normalizeScheme()))
        } catch (_: ActivityNotFoundException) {
            say(R.string.link_no_app)
        }
    }

    private fun startReply(message: ChatMessage) {
        clearSelection()
        setReply(message.id)
        composeBar.field.requestFocus()
        getSystemService(InputMethodManager::class.java)?.showSoftInput(composeBar.field, 0)
    }

    private fun setReply(messageId: Long) {
        replyingTo = messageId
        val original = history[messageId] ?: originals[messageId]
        replyText.text = original?.let {
            getString(R.string.reply_line, "${session.chats.senderName(it.senderId)}: ${labels.body(it.content).text.replace('\n', ' ')}")
        } ?: getString(R.string.reply_line, "…")
        replyBar.isVisible = messageId != 0L && (composeBar.isVisible || voiceBar.isVisible)
        if (messageId == 0L || original != null) return
        session.send(TdApi.GetMessage(chatId, messageId)) { result ->
            if (isDestroyed || replyingTo != messageId) return@send
            if (result !is TdApi.Message) return@send setReply(0)
            originals[messageId] = result
            setReply(messageId)
        }
    }

    /** While a message is selected, a tap anywhere but on its actions only leaves the selection. */
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) isLeavingSelection = selected != null && listOf(reply, menu).none { it.isUnder(event) }
        if (!isLeavingSelection) return super.dispatchTouchEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_UP) clearSelection()
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) isLeavingSelection = false
        return true
    }

    private fun View.isUnder(event: MotionEvent): Boolean {
        if (!isShown) return false
        val at = IntArray(2).also(::getLocationOnScreen)
        return event.rawX >= at[0] && event.rawX < at[0] + width && event.rawY >= at[1] && event.rawY < at[1] + height
    }

    @SuppressLint("GestureBackNavigation")
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (!backToChat.onBackPressed()) @Suppress("DEPRECATION") super.onBackPressed()
    }

    private fun view(item: ChatItem): View = when (item) {
        is ChatItem.Day -> InkTextView(this).apply {
            text = dates.dayHeader(item.day, System.currentTimeMillis())
            textScale = InkStyle.SECONDARY_SCALE
            gravity = Gravity.CENTER
            val padding = (DAY_PADDING_DP * resources.displayMetrics.density).roundToInt()
            setPadding(padding, padding, padding, padding)
        }
        is ChatItem.Sponsored -> AdView(this, item.ad, ad)
        is ChatItem.Bubble -> ChatBubble(this, item.message, item.message.sender.takeIf { item.showSender }, item.message.media?.let { mediaView(item.message, it) }, if (item.showTime) footer(item.message) else null,
            onReply = { item.message.reply?.messageId?.takeIf { it != 0L }?.let(::goTo) }, onLink = { links.open(it.url, it.isDisguised) }, onButton = { onButton(item.message.id, it.action) }).apply {
            bubbles[item.message.id] = this
            isHighlighted = item.message.id == highlighted
            setOnMessageLongClick { select(item.message) }
        }
    }

    private fun mediaView(message: ChatMessage, media: Media): View = when (media) {
        is Media.Photo -> (if (media.isHidden) hiddenPhoto(message) else PhotoPreview(this, media).apply { contentDescription = getString(R.string.photo) }).apply {
            setOnClickListener { startActivity(PhotoActivity.intent(this@ChatActivity, chatId, message.id)) }
        }
        is Media.Sticker -> StickerPreview(this, media).apply { contentDescription = getString(R.string.content_sticker, media.emoji) }
        is Media.Document -> if (media.kind == DocumentKind.VOICE) voice(message, media) else DocumentRow(this, media, message.canSave, ChatBubble.borderDp(message), onTap = { onDocument(message, media) }, onSave = { button ->
            button.isEnabled = false
            SavedFiles.save(this, media.file.path, media.mimeType) { isSaved ->
                button.isEnabled = !isSaved
                say(if (isSaved) R.string.file_saved else R.string.file_not_saved)
            }
        })
    }

    private fun voice(message: ChatMessage, voice: Media.Document) = VoiceRow(this, voice, ChatBubble.borderDp(message), onTap = { onVoice(message.id, voice.file) }, onSpeed = { player.nextSpeed() }).apply {
        voices[message.id] = this
        playback = player.playbackOf(message.id)
    }

    private fun showPlayback(messageId: Long) {
        voices[messageId]?.playback = player.playbackOf(messageId)
    }

    private fun onVoice(messageId: Long, file: FileRef) {
        voiceToPlay = null
        when (file.state) {
            FileState.ABSENT -> downloadVoice(messageId, file)
            FileState.LOADING -> session.send(TdApi.CancelDownloadFile(file.id, false))
            FileState.READY -> play(messageId, file, canDownload = true)
        }
    }

    private fun downloadVoice(messageId: Long, file: FileRef) {
        voiceToPlay = messageId to file.id
        download(file.id)
    }

    /** The file of a voice message recorded here is deleted once it is sent, which TDLib notices only when asked to download it. */
    private fun play(messageId: Long, file: FileRef, canDownload: Boolean) {
        if (voiceBar.isRecording) return
        if (!player.toggle(messageId, file.path)) return if (canDownload) downloadVoice(messageId, file) else say(R.string.voice_failed)
        val message = history[messageId] ?: return
        if ((message.content as? TdApi.MessageVoiceNote)?.isListened == false) session.send(TdApi.OpenMessageContent(chatId, messageId))
    }

    private fun record() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            return requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_MICROPHONE)
        }
        player.stop()
        voiceToPlay = null
        if (!voiceBar.start()) return say(R.string.voice_not_recorded)
        showCompose()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        if (requestCode != REQUEST_MICROPHONE || grantResults.isEmpty()) return
        if (grantResults[0] == PackageManager.PERMISSION_GRANTED) record() else say(R.string.voice_no_permission)
    }

    private fun sendVoice(recording: Recording) {
        val voice = TdApi.InputVoiceNote(TdApi.InputFileLocal(recording.path), recording.seconds, recording.waveform)
        val content = TdApi.InputMessageVoiceNote(voice, null, null)
        val repliedTo = replyingTo
        session.send(TdApi.SendMessage(chatId, null, replyTo(repliedTo), null, null, content)) { result ->
            if (result !is TdApi.Error) return@send
            session.unsentVoices.add(chatId, recording)
            if (isDestroyed) return@send
            opensAtEnd = false
            say(result.message)
            voiceBar.showUnsent()
            showCompose()
            if (replyingTo == 0L) setReply(repliedTo)
        }
        setReply(0)
        showSent()
    }

    private fun join() = session.send(TdApi.JoinChat(chatId)) { result ->
        if (isDestroyed) return@send
        if (result is TdApi.ChatJoinResultRequestSent) say(R.string.join_requested) else if (result is TdApi.Error) say(result.message)
    }

    private fun hiddenPhoto(message: ChatMessage) = InkButton(this).apply {
        setText(R.string.photo_hidden)
        borderDp = ChatBubble.borderDp(message)
    }

    private fun onDocument(message: ChatMessage, document: Media.Document) {
        val file = document.file
        when (file.state) {
            FileState.ABSENT -> download(file.id)
            FileState.LOADING -> session.send(TdApi.CancelDownloadFile(file.id, false))
            FileState.READY -> when {
                !message.canSave -> say(R.string.file_protected)
                !SavedFiles.open(this, file.path, document.mimeType) -> say(R.string.file_no_app)
            }
        }
    }

    private fun download(fileId: Int) = session.send(TdApi.DownloadFile(fileId, DOWNLOAD_PRIORITY, 0, 0, false)) { result ->
        if (isDestroyed) return@send
        if (result is TdApi.File) {
            session.chats.keep(result)
            onFile(result)
        } else if (result is TdApi.Error) say(R.string.file_not_loaded)
    }

    private fun say(text: Int) = say(getString(text))

    private fun say(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    /** Photos come by themselves, but only for the page being read. One that failed is asked for again after a pause. */
    private fun loadPhotos(positions: IntRange) {
        val now = SystemClock.elapsedRealtime()
        positions.mapNotNull { (items?.getOrNull(it) as? ChatItem.Bubble)?.message?.media as? Picture }
            .filterNot { it is Media.Photo && it.isHidden }
            .map(Picture::preview)
            .filter { it.state == FileState.ABSENT && now - (askedPhotos[it.id] ?: -PHOTO_RETRY_MS) >= PHOTO_RETRY_MS }
            .forEach {
                askedPhotos[it.id] = now
                download(it.id)
            }
    }

    private fun footer(message: ChatMessage): View {
        message.failure?.let { return failed(message, it) }
        val time = dates.time(message.date)
        return InkTextView(this).apply {
            textScale = InkStyle.SECONDARY_SCALE
            text = when (message.delivery) {
                Delivery.SENDING -> getString(R.string.message_sending)
                Delivery.SENT -> "$time ✓"
                Delivery.READ -> "$time ✓✓"
                else -> time
            }
        }
    }

    private fun failed(message: ChatMessage, failure: Failure) = InkButton(this).apply {
        textScale = InkStyle.SECONDARY_SCALE
        val canReturn = message.media == null && chat?.let(session.chats::canWrite) == true
        text = when {
            failure.canRetry -> getString(R.string.message_failed)
            canReturn -> getString(R.string.message_failed_return, failure.reason)
            else -> getString(R.string.message_failed_delete, failure.reason)
        }
        setOnClickListener {
            if (failure.canRetry) return@setOnClickListener resend(message)
            if (canReturn) composeBar.field.setText(joined(message.body.text, composeBar.field.text.toString()))
            forgetRecording(message)
            session.send(TdApi.DeleteMessages(chatId, longArrayOf(message.id), false))
        }
    }

    private fun resend(message: ChatMessage) = session.send(TdApi.ResendMessages(chatId, longArrayOf(message.id), null, 0)) { result ->
        val isSent = (result as? TdApi.Messages)?.messages?.any { it != null } == true
        if (!isSent && !isDestroyed) say(R.string.message_not_resent)
    }

    private fun onPageShown(first: Int) {
        if (!scrolls && first < LOAD_AHEAD && items != null) main.post(::loadOlder)
        if (!scrolls) list.positionsOf(list.page)?.let { shown ->
            loadPhotos(shown)
            loadOriginals(shown)
            if (shown.last + LOAD_AHEAD > (items?.size ?: 0)) main.post(::loadNewer)
        }
        markShownRead()
    }

    private fun onRowScrolledTo(position: Int) {
        if (position < LOAD_AHEAD) main.post(::loadOlder)
        if (position + LOAD_AHEAD > (items?.size ?: 0)) main.post(::loadNewer)
        main.post {
            loadPhotos(position..position)
            loadOriginals(position..position)
        }
        scrolledTo = maxOf(scrolledTo, (items?.getOrNull(position) as? ChatItem.Bubble)?.id ?: 0)
        main.removeCallbacks(markRead)
        main.post(markRead)
    }

    /** Reading a message reads all before it, so the newest one shown is enough. */
    private fun markShownRead() {
        if (!isResumed || !session.isReady) return
        val shown = items ?: return
        val last = if (scrolls) scrolledTo else list.positionsOf(list.page)?.mapNotNull { shown.getOrNull(it) as? ChatItem.Bubble }?.maxOfOrNull { it.id } ?: return
        val lastRead = maxOf(viewedTo, chat?.lastReadInboxMessageId ?: 0)
        val unread = shown.filterIsInstance<ChatItem.Bubble>().map(ChatItem.Bubble::message).filter { !it.isOutgoing && it.id in (lastRead + 1)..last }
        if (unread.isEmpty()) return
        viewedTo = unread.last().id
        session.send(TdApi.ViewMessages(chatId, unread.map(ChatMessage::id).toLongArray(), TdApi.MessageSourceChatHistory(), true))
    }

    private fun sendText(text: String) {
        val content = TdApi.InputMessageText(TdApi.FormattedText(text, emptyArray()), null, true)
        val repliedTo = replyingTo
        session.send(TdApi.SendMessage(chatId, null, replyTo(repliedTo), null, null, content)) { result ->
            if (result !is TdApi.Error) return@send
            if (isDestroyed) return@send keepDraft(joined(text, chat?.let(MessageLabels::draft).orEmpty()), repliedTo)
            opensAtEnd = false
            say(result.message)
            composeBar.field.setText(joined(text, composeBar.field.text.toString()))
            composeBar.field.setSelection(composeBar.field.length())
            if (replyingTo == 0L) setReply(repliedTo)
            if (!isResumed) saveDraft()
        }
        forgetDraft()
        showSent()
    }

    private fun showSent() {
        jumpingTo = 0
        if (!history.hasNewest) return goToNewest()
        opensAtEnd = true
        if (list.page != 0) items?.let { list.showPageOf(it.lastIndex) }
    }

    private fun replyTo(messageId: Long) = if (messageId == 0L) null else TdApi.InputMessageReplyToMessage(messageId, null, 0, "")

    /** The draft may be written on another device; it is taken while nothing else was typed here. */
    private fun followDraft() {
        if (isBeingDeleted) return
        val chat = chat ?: return
        if (shownDraft != null && (composeBar.field.text.toString() != shownDraft || replyingTo != shownReply)) return
        val draft = MessageLabels.draft(chat).orEmpty()
        shownDraft = draft
        shownReply = (chat.draftMessage?.replyTo as? TdApi.InputMessageReplyToMessage)?.messageId ?: 0
        if (composeBar.field.text.toString() != draft) composeBar.field.setText(draft)
        if (replyingTo != shownReply) setReply(shownReply)
    }

    private fun saveDraft() {
        if (isBeingDeleted) return
        val text = composeBar.field.text.toString()
        if (shownDraft == null || text.trim() == shownDraft?.trim() && replyingTo == shownReply) return
        shownDraft = text
        shownReply = replyingTo
        keepDraft(text, replyingTo)
    }

    private fun joined(first: String, second: String) = listOf(first, second).filter(String::isNotBlank).joinToString("\n")

    private fun keepDraft(text: String, repliedTo: Long) {
        val draft = if (text.isBlank() && repliedTo == 0L) null
        else TdApi.DraftMessage(replyTo(repliedTo), (System.currentTimeMillis() / 1000).toInt(), TdApi.DraftMessageContentText(TdApi.FormattedText(text, emptyArray()), null), 0, null)
        session.send(TdApi.SetChatDraftMessage(chatId, null, draft))
    }

    companion object {
        private const val EXTRA_CHAT_ID = "chat_id"
        private const val EXTRA_MESSAGE_ID = "message_id"
        private const val EXTRA_WRITE = "write"
        private const val REQUEST_MICROPHONE = 1
        private const val DOWNLOAD_PRIORITY = 16
        private const val LOAD_COUNT = 40
        private const val LOAD_NEWER_COUNT = 100
        private const val MAX_TO_OPEN = 400
        private const val LOAD_AHEAD = 20
        private const val PHOTO_RETRY_MS = 30_000L
        private const val RETRY_MS = 5_000L
        const val REPEATED_TAP_MS = 1000L
        private const val REDRAW_DELAY_MS = 150L
        private const val DAY_PADDING_DP = 8f

        fun intent(context: Context, chatId: Long, messageId: Long = 0): Intent = Intent(context, ChatActivity::class.java)
            .putExtra(EXTRA_CHAT_ID, chatId)
            .putExtra(EXTRA_MESSAGE_ID, messageId)

        /** The keyboard is open at once. */
        fun toWrite(context: Context, chatId: Long): Intent = intent(context, chatId).putExtra(EXTRA_WRITE, true)

        fun stack(context: Context, chatId: Long): Array<Intent> = arrayOf(
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), intent(context, chatId))
    }
}
