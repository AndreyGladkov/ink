package io.github.andreygladkov.inkmessages.conversations

import io.github.andreygladkov.ink.ui.MessageDates
import io.github.andreygladkov.ink.ui.ConversationRow
import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import androidx.annotation.DrawableRes
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.ui.InkPagedList
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.ui.Picking
import io.github.andreygladkov.inkmessages.Category
import io.github.andreygladkov.inkmessages.Labels
import io.github.andreygladkov.inkmessages.R
import kotlin.math.roundToInt

class ConversationListScreen(
    context: Context,
    private val category: Category,
    private val labels: Labels,
    private val dates: MessageDates,
    private val picking: Picking<Long>,
    private val open: (Conversation) -> Unit,
    private val startPicking: (Conversation) -> Unit,
    private val toggle: (Conversation) -> Unit,
) : FrameLayout(context) {
    private val list = InkPagedList(context)
    private val empty = InkTextView(context).apply {
        gravity = Gravity.CENTER
        setText(category.empty)
        visibility = GONE
        val padding = (PADDING_DP * resources.displayMetrics.density).roundToInt()
        setPadding(padding, padding, padding, padding)
        setBackgroundColor(InkStyle.of(context).background)
    }

    fun addFooterView(view: View, atStart: Boolean = false) = list.addFooterView(view, atStart)

    fun detachFooter() = list.detachFooter()

    fun setPageNumberAction(@DrawableRes icon: Int, description: String, onClick: () -> Unit) =
        list.setPageNumberAction(icon, description, onClick)

    private var visible: List<Conversation> = emptyList()
    private var now = 0L
    private var drafts: Map<Long, String> = emptyMap()

    val shownThreads: List<Long> get() = visible.map { it.threadId }

    init {
        addView(list)
        addView(empty)
    }

    fun show(conversations: List<Conversation>, now: Long, drafts: Map<Long, String>) {
        visible = conversations.filter(category::includes)
        this.now = now
        this.drafts = drafts
        redraw()
    }

    fun redraw() {
        val shown = visible
        val anchor = list.firstPosition.takeIf { it < shown.size } ?: 0
        list.setAdapter(object : InkPagedList.Adapter {
            override val count = shown.size
            override fun itemId(position: Int) = shown[position].threadId
            override fun createView(position: Int): View = row(shown[position], now, drafts[shown[position].threadId])
        }, anchor)
        empty.visibility = if (shown.isEmpty()) VISIBLE else GONE
    }

    private fun row(conversation: Conversation, now: Long, draft: String?) = ConversationRow(context).apply {
        title.title = labels.shortTitle(conversation.participants)
        title.suffix = if (conversation.unread > 0) " (${conversation.unread})" else ""
        date.text = dates.listLabel(conversation.last.date, now)
        preview.text = draft?.let { context.getString(R.string.draft_prefix, it) } ?: labels.preview(conversation.last)
        isUnread = conversation.unread > 0
        picked = if (picking.isActive) conversation.threadId in picking else null
        setOnClickListener { if (picking.isActive) toggle(conversation) else open(conversation) }
        setOnLongClickListener {
            if (!picking.isActive) startPicking(conversation)
            true
        }
    }

    private companion object {
        const val PADDING_DP = 24f
    }
}
