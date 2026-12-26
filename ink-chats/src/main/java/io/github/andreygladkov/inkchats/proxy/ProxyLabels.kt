package io.github.andreygladkov.inkchats.proxy

import androidx.annotation.StringRes
import io.github.andreygladkov.inkchats.R
import org.drinkless.tdlib.TdApi

enum class ProxyKind(@StringRes val title: Int) {
    MTPROTO(R.string.proxy_mtproto),
    SOCKS5(R.string.proxy_socks5),
    HTTP(R.string.proxy_http);

    companion object {
        /** Null for a kind this app has no fields for; such a proxy is still added from its link and used. */
        fun of(type: TdApi.ProxyType): ProxyKind? = when (type) {
            is TdApi.ProxyTypeMtproto -> MTPROTO
            is TdApi.ProxyTypeSocks5 -> SOCKS5
            is TdApi.ProxyTypeHttp -> HTTP
            else -> null
        }
    }
}
