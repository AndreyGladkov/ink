package io.github.andreygladkov.inkchats.td

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.edit
import io.github.andreygladkov.ink.inkPrefs
import io.github.andreygladkov.inkchats.BuildConfig
import io.github.andreygladkov.inkchats.media.UnsentVoices
import io.github.andreygladkov.inkchats.media.VoiceRecorder
import io.github.andreygladkov.inkchats.tabs.Favorites
import io.github.andreygladkov.inkchats.tabs.TabOrder
import org.drinkless.tdlib.TdApi
import java.io.File
import java.util.Locale

class Session(
    private val context: Context,
    private val key: TelegramKey?,
    private val connect: ((TdApi.Object) -> Unit) -> Telegram,
) {
    private lateinit var telegram: Telegram
    private val directory = File(context.filesDir, "td")
    private val downloads = File(directory, "files")
    private var isLeaving = false
    private val observers = LinkedHashSet<(TdApi.Object) -> Unit>()

    var chats = ChatStore()
        private set
    var authorization: TdApi.AuthorizationState? = null
        private set
    var connection: TdApi.ConnectionState = TdApi.ConnectionStateConnecting()
        private set
    var hasProxy = false
        private set
    val isConnected: Boolean get() = connection is TdApi.ConnectionStateReady || connection is TdApi.ConnectionStateUpdating

    val unsentVoices = UnsentVoices(context)

    /** Why TDLib did not start; it tells of that only in its answer and goes on waiting for the parameters. */
    var failure: String? = null
        private set

    val hasKey: Boolean get() = key != null
    val isReady: Boolean get() = authorization is TdApi.AuthorizationStateReady

    var isOnline = false
        set(value) {
            if (value == field) return
            field = value
            sendOnline()
        }

    fun start() {
        telegram = connect(::onUpdate)
        watchNetwork()
    }

    fun startAgain() = sendParameters()

    fun send(query: TdApi.Function<*>, onResult: (TdApi.Object) -> Unit = {}) = telegram.send(query, onResult)

    fun observe(observer: (TdApi.Object) -> Unit) {
        observers += observer
    }

    fun stopObserving(observer: (TdApi.Object) -> Unit) {
        observers -= observer
    }

    /** Until then TDLib refuses requests instead of queueing them. */
    fun whenReady(action: () -> Unit) {
        if (isReady) return action()
        observe(object : (TdApi.Object) -> Unit {
            override fun invoke(update: TdApi.Object) {
                if (!isReady) return
                stopObserving(this)
                action()
            }
        })
    }

    private fun onUpdate(update: TdApi.Object) {
        chats.apply(update)
        when (update) {
            is TdApi.UpdateAuthorizationState -> onAuthorization(update.authorizationState)
            is TdApi.UpdateConnectionState -> connection = update.state
            is TdApi.UpdateOption -> if (update.name == OPTION_PROXY) hasProxy = update.value is TdApi.OptionValueInteger
            is TdApi.UpdateMessageSendSucceeded -> (update.message.content as? TdApi.MessageVoiceNote)?.let { VoiceRecorder.delete(context, it.voiceNote.voice.local.path) }
        }
        observers.toList().forEach { it(update) }
    }

    private fun onAuthorization(state: TdApi.AuthorizationState) {
        authorization = state
        when (state) {
            is TdApi.AuthorizationStateWaitTdlibParameters -> sendParameters()
            is TdApi.AuthorizationStateReady -> context.inkPrefs().edit { putBoolean(PREF_LOGGED_IN, true) }
            is TdApi.AuthorizationStateLoggingOut -> {
                isLeaving = true
                context.inkPrefs().edit { putBoolean(PREF_LOGGED_IN, false) }
                Favorites.set(context, emptySet())
                TabOrder.clear(context)
                unsentVoices.clear()
                VoiceRecorder.folder(context).deleteRecursively()
            }
            is TdApi.AuthorizationStateClosed -> {
                chats = ChatStore()
                hasProxy = false
                connection = TdApi.ConnectionStateConnecting()
                if (isLeaving) downloads.deleteRecursively()
                isLeaving = false
                telegram = connect(::onUpdate)
            }
            else -> Unit
        }
    }

    private fun sendParameters() {
        failure = null
        val key = key ?: return
        send(TdApi.SetTdlibParameters().apply {
            databaseDirectory = directory.path
            filesDirectory = downloads.path
            databaseEncryptionKey = ByteArray(0)
            useFileDatabase = true
            useChatInfoDatabase = true
            useMessageDatabase = true
            apiId = key.id
            apiHash = key.hash
            systemLanguageCode = Locale.getDefault().toLanguageTag()
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}"
            systemVersion = Build.VERSION.RELEASE
            applicationVersion = BuildConfig.VERSION_NAME
        }) { result ->
            if (result !is TdApi.Error) return@send
            failure = result.message
            observers.toList().forEach { it(result) }
        }
        setOption("notification_group_count_max", TdApi.OptionValueInteger(NOTIFIED_CHATS))
        setOption("notification_group_size_max", TdApi.OptionValueInteger(NOTIFIED_MESSAGES))
        setOption("use_storage_optimizer", TdApi.OptionValueBoolean(true))
        sendOnline()
    }

    private fun sendOnline() = setOption("online", TdApi.OptionValueBoolean(isOnline))

    private fun setOption(name: String, value: TdApi.OptionValue) = send(TdApi.SetOption(name, value))

    /** Without being told of a new network TDLib only finds the old connection dead after a timeout. */
    private fun watchNetwork() {
        val connectivity = context.getSystemService(ConnectivityManager::class.java) ?: return
        connectivity.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            private var shown: Pair<Network, Int>? = null

            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                val type = typeOf(capabilities)
                if (shown == network to type.constructor) return
                shown = network to type.constructor
                send(TdApi.SetNetworkType(type))
            }

            override fun onLost(network: Network) {
                shown = null
                send(TdApi.SetNetworkType(TdApi.NetworkTypeNone()))
            }
        }, Handler(Looper.getMainLooper()))
    }

    private fun typeOf(capabilities: NetworkCapabilities): TdApi.NetworkType = when {
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> TdApi.NetworkTypeWiFi()
        !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> TdApi.NetworkTypeOther()
        capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_ROAMING) -> TdApi.NetworkTypeMobile()
        else -> TdApi.NetworkTypeMobileRoaming()
    }

    companion object {
        const val OPTION_PROXY = "enabled_proxy_id"
        const val PREF_LOGGED_IN = "logged_in"
        private const val NOTIFIED_CHATS = 10L
        private const val NOTIFIED_MESSAGES = 6L
    }
}
