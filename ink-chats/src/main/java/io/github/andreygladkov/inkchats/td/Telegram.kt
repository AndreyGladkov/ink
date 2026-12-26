package io.github.andreygladkov.inkchats.td

import android.os.Handler
import android.os.Looper
import io.github.andreygladkov.inkchats.BuildConfig
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi

/** Requests to TDLib. Results and updates come on the main thread. */
interface Telegram {
    fun send(query: TdApi.Function<*>, onResult: (TdApi.Object) -> Unit = {})
}

class TdClient(onUpdate: (TdApi.Object) -> Unit) : Telegram {
    private val main = Handler(Looper.getMainLooper())
    private val client: Client

    init {
        Client.setLogMessageHandler(0, null)
        runCatching { Client.execute(TdApi.SetLogVerbosityLevel(if (BuildConfig.DEBUG) 2 else 0)) }
        client = Client.create({ update -> main.post { onUpdate(update) } }, null, null)
    }

    override fun send(query: TdApi.Function<*>, onResult: (TdApi.Object) -> Unit) =
        client.send(query) { result -> main.post { onResult(result) } }
}

class TelegramKey(val id: Int, val hash: String) {
    companion object {
        fun ofBuild(): TelegramKey? = TelegramKey(BuildConfig.API_ID, BuildConfig.API_HASH).takeIf { it.id > 0 && it.hash.isNotEmpty() }
    }
}
