package io.github.andreygladkov.inkchats.contacts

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
import android.widget.Toast
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.ui.ConversationRow
import io.github.andreygladkov.ink.ui.InkEditText
import io.github.andreygladkov.ink.ui.InkHeader
import io.github.andreygladkov.ink.ui.InkPagedList
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.ui.InkWindow
import io.github.andreygladkov.inkchats.LookActivity
import io.github.andreygladkov.inkchats.R
import io.github.andreygladkov.inkchats.chat.ChatActivity
import io.github.andreygladkov.inkchats.session
import org.drinkless.tdlib.TdApi
import java.text.Collator

/** Chooses whom to write to and opens the chat ready for typing. */
class ContactsActivity : LookActivity() {
    private data class Contact(val userId: Long, val name: String, val username: String)

    private val main = Handler(Looper.getMainLooper())
    private lateinit var field: InkEditText
    private lateinit var list: InkPagedList
    private lateinit var note: InkTextView
    private var asked: String? = null
    private var isOpening = false
    private val search = Runnable(::find)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        field = InkEditText(this).apply {
            isBordered = true
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            imeOptions = EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            hint = getString(R.string.contacts_search)
            contentDescription = hint
            doAfterTextChanged {
                main.removeCallbacks(search)
                main.postDelayed(search, TYPING_PAUSE_MS)
            }
        }
        list = InkPagedList(this).apply { addFooterView(InkHeader.back(this@ContactsActivity, ::finish), atStart = true) }
        val pageRow = list.detachFooter()
        note = InkTextView(this).apply {
            gravity = Gravity.CENTER
            setText(R.string.chats_loading)
            setBackgroundColor(InkStyle.of(this@ContactsActivity).background)
        }
        InkWindow.setContent(this, LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(InkHeader.ofField(this@ContactsActivity, field))
            addView(FrameLayout(this@ContactsActivity).apply {
                addView(list)
                addView(note)
            }, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(pageRow, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }, underKeyboard = pageRow)
        find()
    }

    override fun onDestroy() {
        super.onDestroy()
        main.removeCallbacksAndMessages(null)
    }

    private fun find() {
        val query = field.text.toString().trim()
        if (query == asked) return
        asked = query
        session.whenReady {
            if (isDestroyed || query != asked) return@whenReady
            session.send(TdApi.SearchContacts(query, MAX_CONTACTS)) { result ->
                if (isDestroyed || query != asked) return@send
                when (result) {
                    is TdApi.Users -> show(contacts(result, query), getString(if (query.isEmpty()) R.string.contacts_empty else R.string.search_nothing))
                    is TdApi.Error -> show(emptyList(), result.message)
                }
            }
        }
    }

    /** TDLib puts the best matches first, but all contacts together come in no order a reader could follow. */
    private fun contacts(found: TdApi.Users, query: String): List<Contact> {
        val contacts = found.userIds.map { Contact(it, session.chats.userName(it), session.chats.username(it)) }.filter { it.name.isNotEmpty() }
        return if (query.isEmpty()) contacts.sortedWith(compareBy(Collator.getInstance()) { it.name }) else contacts
    }

    private fun show(contacts: List<Contact>, otherwise: String) {
        note.text = otherwise
        note.isVisible = contacts.isEmpty()
        list.setAdapter(object : InkPagedList.Adapter {
            override val count = contacts.size
            override fun itemId(position: Int) = contacts[position].userId
            override fun createView(position: Int): View = view(contacts[position])
        })
    }

    private fun view(contact: Contact) = ConversationRow(this).apply {
        title.title = contact.name
        preview.text = if (contact.username.isEmpty()) "" else "@${contact.username}"
        setOnClickListener { write(contact.userId) }
    }

    private fun write(userId: Long) {
        if (isOpening) return
        isOpening = true
        session.send(TdApi.CreatePrivateChat(userId, false)) { result ->
            isOpening = false
            if (isDestroyed) return@send
            if (result !is TdApi.Chat) {
                return@send Toast.makeText(this, (result as? TdApi.Error)?.message ?: getString(R.string.chat_missing), Toast.LENGTH_LONG).show()
            }
            startActivity(ChatActivity.toWrite(this, result.id))
            finish()
        }
    }

    private companion object {
        /** Results wait for a pause in typing, since every redraw costs the e-ink panel a refresh. */
        const val TYPING_PAUSE_MS = 500L
        const val MAX_CONTACTS = 10_000
    }
}
