package io.github.andreygladkov.inkphone.call

import android.view.KeyEvent
import io.github.andreygladkov.ink.ui.PhoneNumbers

enum class CallPhase { NEW, RINGING, DIALING, CONNECTING, SELECT_ACCOUNT, ACTIVE, HOLDING, DISCONNECTING, DISCONNECTED }

enum class AudioRoute { EARPIECE, SPEAKER, BLUETOOTH, WIRED_HEADSET }

data class CallSnapshot(
    val id: String,
    val number: String?,
    val name: String?,
    val phase: CallPhase,
    val connectedAtMillis: Long?,
    val canHold: Boolean = false,
    val canMerge: Boolean = false,
    val isConference: Boolean = false,
    val canRespondViaText: Boolean = false,
) {
    fun title(numbers: PhoneNumbers): String? = name ?: number?.let(numbers::display)
    val canReply: Boolean get() = canRespondViaText && number != null
}

data class AudioSnapshot(
    val muted: Boolean = false,
    val route: AudioRoute = AudioRoute.EARPIECE,
    val supportedRoutes: Set<AudioRoute> = setOf(AudioRoute.EARPIECE, AudioRoute.SPEAKER),
)

sealed interface CallScreenModel {
    val isRinging: Boolean get() = this is Incoming || this is Waiting

    data class SelectAccount(val call: CallSnapshot) : CallScreenModel
    data class Incoming(val call: CallSnapshot) : CallScreenModel
    data class Waiting(val incoming: CallSnapshot, val current: CallSnapshot) : CallScreenModel
    data class InCall(
        val primary: CallSnapshot,
        val held: CallSnapshot?,
        val audio: AudioSnapshot,
    ) : CallScreenModel {
        val canSwap: Boolean get() = held != null && primary.phase == CallPhase.ACTIVE
        val canMerge: Boolean get() = held != null && primary.canMerge
        val canHold: Boolean get() = held == null && (primary.canHold || primary.phase == CallPhase.HOLDING)
    }
    data class Ended(val call: CallSnapshot) : CallScreenModel
    data object Idle : CallScreenModel
}

object CallPresenter {
    private val LIVE = setOf(CallPhase.ACTIVE, CallPhase.DIALING, CallPhase.CONNECTING, CallPhase.NEW)
    private val RINGER_SILENCE_KEYS = setOf(KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE)

    fun present(calls: List<CallSnapshot>, audio: AudioSnapshot, lastEnded: CallSnapshot?): CallScreenModel {
        calls.firstOrNull { it.phase == CallPhase.SELECT_ACCOUNT }?.let { return CallScreenModel.SelectAccount(it) }
        val ringing = calls.firstOrNull { it.phase == CallPhase.RINGING }
        val live = calls.firstOrNull { it.phase in LIVE }
        val held = calls.firstOrNull { it.phase == CallPhase.HOLDING }
        val current = live ?: held
        return when {
            ringing != null && current != null -> CallScreenModel.Waiting(ringing, current)
            ringing != null -> CallScreenModel.Incoming(ringing)
            live != null -> CallScreenModel.InCall(live, held, audio)
            held != null -> CallScreenModel.InCall(held, null, audio)
            lastEnded != null -> CallScreenModel.Ended(lastEnded)
            else -> CallScreenModel.Idle
        }
    }

    fun controlsKey(model: CallScreenModel): Any = when (model) {
        is CallScreenModel.Incoming -> model.call.id to model.call.canReply
        is CallScreenModel.Waiting -> model.incoming.id to model.current.id
        else -> model
    }

    fun silencesRinger(keyCode: Int, model: CallScreenModel) = keyCode in RINGER_SILENCE_KEYS && model.isRinging

    fun elapsedMinutes(call: CallSnapshot, nowMillis: Long): Long? =
        activeSince(call)?.let { (nowMillis - it) / MINUTE_MS }

    fun millisUntilNextMinute(call: CallSnapshot, nowMillis: Long): Long? =
        activeSince(call)?.let { MINUTE_MS - (nowMillis - it).coerceAtLeast(0) % MINUTE_MS }

    private fun activeSince(call: CallSnapshot): Long? =
        call.connectedAtMillis?.takeIf { it > 0 && call.phase == CallPhase.ACTIVE }

    private const val MINUTE_MS = 60_000L
}
