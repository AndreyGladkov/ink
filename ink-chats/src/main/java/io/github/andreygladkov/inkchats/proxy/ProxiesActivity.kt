package io.github.andreygladkov.inkchats.proxy

import android.content.Intent
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import io.github.andreygladkov.ink.ui.InkAction
import io.github.andreygladkov.ink.ui.InkActionMenu
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkHeader
import io.github.andreygladkov.ink.ui.InkPagedActivity
import io.github.andreygladkov.ink.ui.InkPagedItems
import io.github.andreygladkov.ink.ui.InkSettings
import io.github.andreygladkov.inkchats.R
import io.github.andreygladkov.inkchats.session
import org.drinkless.tdlib.TdApi
import kotlin.math.roundToInt
import io.github.andreygladkov.ink.R as InkR

class ProxiesActivity : InkPagedActivity() {
    private data class Row(val id: Int, val address: String, val kind: ProxyKind?, val isEnabled: Boolean)

    private sealed interface Reply {
        data class After(val ms: Int) : Reply
        data object None : Reply
    }

    private var proxies: List<Row>? = null
    private val replies = HashMap<Int, Reply>()

    override fun outsideState(): Any? = listOf(proxies, replies.toMap(), session.isConnected)

    private val observer: (TdApi.Object) -> Unit = { if (it is TdApi.UpdateConnectionState) rebuildIfChanged() }

    override fun startAction(): View = InkHeader.button(this, R.drawable.ic_add, getString(R.string.proxy_add)) {
        startActivity(Intent(this, ProxyEditActivity::class.java))
    }

    override fun endAction(): View = InkHeader.back(this, ::finish)

    override fun onResume() {
        super.onResume()
        session.observe(observer)
        load(ping = true)
    }

    override fun onPause() {
        super.onPause()
        session.stopObserving(observer)
    }

    override fun InkPagedItems.build() {
        section(getString(R.string.proxies))
        val rows = proxies ?: return
        item {
            InkSettings.rowButton(this@ProxiesActivity, getString(R.string.proxy_none)) { change(TdApi.DisableProxy()) }
                .apply { isSelected = rows.none(Row::isEnabled) }
        }
        rows.forEach { row -> item { proxyRow(row) } }
        if (rows.isEmpty()) item { InkSettings.hint(this@ProxiesActivity, getString(R.string.proxy_hint)) }
    }

    private fun proxyRow(row: Row) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, (GAP_DP * resources.displayMetrics.density).roundToInt(), 0, 0)
        addView(InkSettings.rowButton(this@ProxiesActivity, listOfNotNull(row.address, status(row), connection().takeIf { row.isEnabled }).joinToString("\n")) { change(TdApi.EnableProxy(row.id)) }.apply { isSelected = row.isEnabled },
            LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        addView(InkActionMenu(this@ProxiesActivity, InkR.drawable.ic_delete, getString(R.string.proxy_delete)).apply {
            actions = listOf(InkAction(InkR.drawable.ic_delete, getString(R.string.proxy_delete), getString(R.string.proxy_delete_confirm)) { change(TdApi.RemoveProxy(row.id)) })
        })
    }

    private fun status(row: Row): String {
        val kind = getString(row.kind?.title ?: R.string.proxy_other)
        return when (val reply = replies[row.id]) {
            null -> kind
            Reply.None -> getString(R.string.proxy_silent, kind)
            is Reply.After -> getString(R.string.proxy_replied, kind, reply.ms)
        }
    }

    private fun connection() = getString(if (session.isConnected) R.string.proxy_connected else R.string.proxy_disconnected)

    private fun change(query: TdApi.Function<*>) = session.send(query) { if (!isDestroyed) load(ping = false) }

    private fun load(ping: Boolean) = session.send(TdApi.GetProxies()) { result ->
        if (isDestroyed) return@send
        val added = (result as? TdApi.AddedProxies)?.proxies.orEmpty()
        proxies = added.map { Row(it.id, "${it.proxy.server}:${it.proxy.port}", ProxyKind.of(it.proxy.type), it.isEnabled) }
        rebuildIfChanged()
        if (ping) added.forEach(::ping)
    }

    private fun ping(added: TdApi.AddedProxy) = session.send(TdApi.PingProxy(added.proxy)) { result ->
        replies[added.id] = if (result is TdApi.Seconds) Reply.After((result.seconds * 1000).roundToInt()) else Reply.None
        if (!isDestroyed) rebuildIfChanged()
    }

    private companion object {
        const val GAP_DP = 8f
    }
}
