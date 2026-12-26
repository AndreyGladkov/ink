package io.github.andreygladkov.inkchats

import androidx.annotation.StringRes
import org.drinkless.tdlib.TdApi

/** Null once connected, when there is nothing to say. */
@StringRes
fun connectionLabel(state: TdApi.ConnectionState): Int? = when (state) {
    is TdApi.ConnectionStateReady -> null
    is TdApi.ConnectionStateWaitingForNetwork -> R.string.connection_no_network
    is TdApi.ConnectionStateConnectingToProxy -> R.string.connection_proxy
    is TdApi.ConnectionStateUpdating -> R.string.connection_updating
    else -> R.string.connection_connecting
}
