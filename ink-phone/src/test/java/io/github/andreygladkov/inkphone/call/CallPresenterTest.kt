package io.github.andreygladkov.inkphone.call

import android.view.KeyEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CallPresenterTest {
    private val audio = AudioSnapshot()

    private fun call(id: String, phase: CallPhase, canHold: Boolean = true, canMerge: Boolean = false, connectedAt: Long? = null) =
        CallSnapshot(id, "+7701$id", null, phase, connectedAt, canHold, canMerge)

    @Test fun ringingAloneIsIncoming() {
        val model = CallPresenter.present(listOf(call("1", CallPhase.RINGING)), audio, null)
        assertEquals("1", assertIs<CallScreenModel.Incoming>(model).call.id)
    }

    @Test fun ringingDuringCallIsWaiting() {
        val model = CallPresenter.present(listOf(call("1", CallPhase.ACTIVE), call("2", CallPhase.RINGING)), audio, null)
        val waiting = assertIs<CallScreenModel.Waiting>(model)
        assertEquals("2", waiting.incoming.id)
        assertEquals("1", waiting.current.id)
    }

    @Test fun activeAndHeldCanSwap() {
        val model = assertIs<CallScreenModel.InCall>(
            CallPresenter.present(listOf(call("1", CallPhase.HOLDING), call("2", CallPhase.ACTIVE, canMerge = true)), audio, null),
        )
        assertEquals("2", model.primary.id)
        assertEquals("1", model.held?.id)
        assertTrue(model.canSwap)
        assertTrue(model.canMerge)
        assertFalse(model.canHold)
    }

    @Test fun singleHeldCallCanBeResumed() {
        val model = assertIs<CallScreenModel.InCall>(CallPresenter.present(listOf(call("1", CallPhase.HOLDING, canHold = false)), audio, null))
        assertNull(model.held)
        assertTrue(model.canHold)
        assertFalse(model.canSwap)
    }

    @Test fun simSelectionComesFirst() {
        val model = CallPresenter.present(listOf(call("1", CallPhase.ACTIVE), call("2", CallPhase.SELECT_ACCOUNT)), audio, null)
        assertIs<CallScreenModel.SelectAccount>(model)
    }

    @Test fun noCallsShowsLastEndedThenIdle() {
        val ended = call("1", CallPhase.DISCONNECTED)
        assertIs<CallScreenModel.Ended>(CallPresenter.present(emptyList(), audio, ended))
        assertEquals(CallScreenModel.Idle, CallPresenter.present(emptyList(), audio, null))
    }

    @Test fun nextMinuteIsCountedFromConnectionNotFromScreenStart() {
        val connectedAt = 1_000_000L
        val active = call("1", CallPhase.ACTIVE, connectedAt = connectedAt)
        assertEquals(55_000L, CallPresenter.millisUntilNextMinute(active, connectedAt + 5_000))
        assertEquals(60_000L, CallPresenter.millisUntilNextMinute(active, connectedAt + 60_000))
        assertEquals(1L, CallPresenter.millisUntilNextMinute(active, connectedAt + 2 * 60_000 - 1))
        assertEquals(60_000L, CallPresenter.millisUntilNextMinute(active, connectedAt - 3_000))
        assertNull(CallPresenter.millisUntilNextMinute(call("1", CallPhase.HOLDING, connectedAt = connectedAt), connectedAt + 5_000))
        assertNull(CallPresenter.millisUntilNextMinute(call("1", CallPhase.DIALING), connectedAt + 5_000))
    }

    @Test fun elapsedMinutesOnlyForActiveCalls() {
        assertEquals(3L, CallPresenter.elapsedMinutes(call("1", CallPhase.ACTIVE, connectedAt = 1_000L), 1_000L + 3 * 60_000 + 59_000))
        assertNull(CallPresenter.elapsedMinutes(call("1", CallPhase.HOLDING, connectedAt = 1_000L), 500_000L))
        assertNull(CallPresenter.elapsedMinutes(call("1", CallPhase.DIALING), 500_000L))
    }

    @Test fun nameArrivingKeepsRingingControls() {
        val ringing = call("1", CallPhase.RINGING)
        val named = ringing.copy(name = "Anna")
        assertEquals(CallPresenter.controlsKey(CallScreenModel.Incoming(ringing)), CallPresenter.controlsKey(CallScreenModel.Incoming(named)))
        val current = call("2", CallPhase.ACTIVE)
        assertEquals(
            CallPresenter.controlsKey(CallScreenModel.Waiting(ringing, current)),
            CallPresenter.controlsKey(CallScreenModel.Waiting(named, current.copy(name = "Boris"))),
        )
    }

    @Test fun replyBecomingPossibleRebuildsRingingControls() {
        val ringing = call("1", CallPhase.RINGING)
        assertNotEquals(
            CallPresenter.controlsKey(CallScreenModel.Incoming(ringing)),
            CallPresenter.controlsKey(CallScreenModel.Incoming(ringing.copy(canRespondViaText = true))),
        )
    }

    @Test fun anotherCallRebuildsRingingControls() {
        assertNotEquals(
            CallPresenter.controlsKey(CallScreenModel.Incoming(call("1", CallPhase.RINGING))),
            CallPresenter.controlsKey(CallScreenModel.Incoming(call("2", CallPhase.RINGING))),
        )
    }

    @Test fun anyVolumeKeySilencesRingingAndWaitingCalls() {
        val incoming = CallScreenModel.Incoming(call("1", CallPhase.RINGING))
        val waiting = CallScreenModel.Waiting(call("2", CallPhase.RINGING), call("1", CallPhase.ACTIVE))
        listOf(KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE).forEach { key ->
            assertTrue(CallPresenter.silencesRinger(key, incoming))
            assertTrue(CallPresenter.silencesRinger(key, waiting))
        }
    }

    @Test fun volumeKeysKeepTheirJobOutsideRinging() {
        val inCall = CallScreenModel.InCall(call("1", CallPhase.ACTIVE), null, audio)
        assertFalse(CallPresenter.silencesRinger(KeyEvent.KEYCODE_VOLUME_DOWN, inCall))
        assertFalse(CallPresenter.silencesRinger(KeyEvent.KEYCODE_VOLUME_UP, CallScreenModel.Idle))
        assertFalse(CallPresenter.silencesRinger(KeyEvent.KEYCODE_BACK, CallScreenModel.Incoming(call("1", CallPhase.RINGING))))
    }
}
