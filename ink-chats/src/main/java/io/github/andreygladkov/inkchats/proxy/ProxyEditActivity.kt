package io.github.andreygladkov.inkchats.proxy

import android.content.ClipboardManager
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import androidx.annotation.StringRes
import androidx.core.widget.doAfterTextChanged
import androidx.core.widget.doOnTextChanged
import io.github.andreygladkov.ink.ui.InkChoiceRow
import io.github.andreygladkov.ink.ui.InkEditText
import io.github.andreygladkov.ink.ui.InkHeader
import io.github.andreygladkov.ink.ui.InkPagedActivity
import io.github.andreygladkov.ink.ui.InkPagedItems
import io.github.andreygladkov.ink.ui.InkSettings
import io.github.andreygladkov.inkchats.R
import io.github.andreygladkov.inkchats.session
import org.drinkless.tdlib.TdApi

/** A new proxy from its fields. A link, pasted or opened from another app, only fills them in: nothing is used until saved. */
class ProxyEditActivity : InkPagedActivity() {
    private var link = ""
    private var kind = ProxyKind.MTPROTO
    private var server = ""
    private var port = ""
    private var secret = ""
    private var username = ""
    private var password = ""
    private var isHttpOnly = false
    private var other: TdApi.Proxy? = null
    private var offered: String? = null
    private var error: String? = null

    override fun startAction(): View = InkHeader.save(this, ::save)

    override fun endAction(): View = InkHeader.cancel(this, ::finish)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        intent.dataString?.let { opened ->
            read(opened) { showError(getString(R.string.proxy_link_invalid)) }
        }
    }

    override fun InkPagedItems.build() {
        section(getString(R.string.proxy_add))
        error?.let { item { InkSettings.hint(this@ProxyEditActivity, it).apply { isBold = true } } }
        item { InkSettings.rowButton(this@ProxyEditActivity, getString(R.string.proxy_paste), ::paste) }
        item {
            field(R.string.proxy_link, link, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI) {
                link = it
            }.apply { field().readLinkWhenWhole() }
        }
        val unnamed = other
        if (unnamed != null) return item { InkSettings.hint(this@ProxyEditActivity, "${unnamed.server}:${unnamed.port}") }
        item {
            InkChoiceRow(this@ProxyEditActivity, getString(R.string.proxy_kind), ProxyKind.entries.map { it to getString(it.title) }, kind) {
                kind = it
                window.decorView.post(::rebuild)
            }
        }
        item { field(R.string.proxy_server, server, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI) { server = it } }
        item { field(R.string.proxy_port, port, InputType.TYPE_CLASS_NUMBER) { port = it } }
        if (kind == ProxyKind.MTPROTO) return item { field(R.string.proxy_secret, secret, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD) { secret = it }.apply { field().wrapLine() } }
        item { field(R.string.proxy_username, username, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD) { username = it } }
        item { field(R.string.proxy_password, password, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD) { password = it } }
    }

    private fun field(@StringRes name: Int, value: String, type: Int, onChange: (String) -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(InkSettings.hint(this@ProxyEditActivity, getString(name)))
        addView(InkEditText(this@ProxyEditActivity).apply {
            isBordered = true
            inputType = type
            imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            contentDescription = getString(name)
            setText(value)
            doAfterTextChanged { onChange(it.toString()) }
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }

    /** A link typed by hand looks whole from the first digit of its port on, so it waits for Done. */
    private fun InkEditText.readLinkWhenWhole() {
        doOnTextChanged { text, start, before, count ->
            val inserted = text?.substring(start, start + count).orEmpty()
            if (count - before > 1) ProxyText.link(inserted)?.let { found -> read(found) { } }
        }
        setOnEditorActionListener { _, _, _ ->
            readTypedLink()
            false
        }
    }

    private fun readTypedLink() {
        if (link.isNotBlank()) read(ProxyText.link(link) ?: link) { showError(getString(R.string.proxy_link_invalid)) }
    }

    private fun LinearLayout.field() = getChildAt(1) as InkEditText

    /** Android lets an app read the clipboard only once its window has the focus. */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus || !isBlank() || intent.dataString != null) return
        val found = ProxyText.link(copied())?.takeIf { it != offered } ?: return
        offered = found
        read(found) { }
    }

    private fun isBlank() = other == null && listOf(link, server, port, secret, username, password).all(String::isBlank)

    private fun copied(): String {
        val clip = getSystemService(ClipboardManager::class.java)?.primaryClip?.takeIf { it.itemCount > 0 }
        return clip?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()
    }

    private fun paste() {
        val text = copied()
        val onInvalid = { showError(getString(R.string.proxy_paste_nothing)) }
        val secretAlone = ProxyText.secret(text)
        val found = ProxyText.link(text)
        when {
            found != null -> read(found, onInvalid)
            kind == ProxyKind.MTPROTO && ProxyText.isWholeSecret(secretAlone) -> {
                secret = secretAlone
                error = null
                rebuild()
            }
            else -> onInvalid()
        }
    }

    private fun showError(text: String) {
        error = text
        rebuildFromTop()
    }

    private fun read(text: String, onInvalid: () -> Unit) = session.send(TdApi.GetInternalLinkType(text)) { result ->
        if (isDestroyed) return@send
        val proxy = (result as? TdApi.InternalLinkTypeProxy)?.proxy ?: return@send onInvalid()
        error = null
        fill(proxy)
        rebuild()
    }

    private fun fill(proxy: TdApi.Proxy) {
        link = ""
        server = proxy.server
        port = proxy.port.toString()
        kind = ProxyKind.of(proxy.type) ?: kind
        other = proxy.takeIf { ProxyKind.of(it.type) == null }
        when (val type = proxy.type) {
            is TdApi.ProxyTypeMtproto -> secret = type.secret
            is TdApi.ProxyTypeSocks5 -> {
                username = type.username
                password = type.password
            }
            is TdApi.ProxyTypeHttp -> {
                username = type.username
                password = type.password
                isHttpOnly = type.httpOnly
            }
        }
    }

    private fun entered(): TdApi.Proxy = other ?: TdApi.Proxy(server.trim(), port.toIntOrNull() ?: 0, when (kind) {
        ProxyKind.MTPROTO -> TdApi.ProxyTypeMtproto(ProxyText.secret(secret))
        ProxyKind.SOCKS5 -> TdApi.ProxyTypeSocks5(username, password)
        ProxyKind.HTTP -> TdApi.ProxyTypeHttp(username, password, isHttpOnly)
    })

    private fun save() {
        if (link.isNotBlank()) return readTypedLink()
        if (other == null && (server.isBlank() || port.isBlank())) return showError(getString(R.string.proxy_empty))
        if (other == null && kind == ProxyKind.MTPROTO && !ProxyText.isWholeSecret(ProxyText.secret(secret))) {
            return showError(getString(R.string.proxy_secret_incomplete))
        }
        session.send(TdApi.AddProxy(entered(), true, "")) { result ->
            if (isDestroyed) return@send
            if (result is TdApi.Error) showError(getString(R.string.proxy_invalid, result.message)) else finish()
        }
    }
}
