package io.github.andreygladkov.inkphone.call

import android.os.Handler
import android.os.Looper
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService

class InkInCallService : InCallService() {
    private val main = Handler(Looper.getMainLooper())
    private var awaitsCallScreen = false
    private val listener: () -> Unit = { if (!awaitsCallScreen) CallNotifications.update(this) }
    private val stopAwaiting = Runnable {
        awaitsCallScreen = false
        CallNotifications.update(this)
    }

    override fun onCreate() {
        super.onCreate()
        CallNotifications.createChannels(this)
        CallManager.attach(this)
        val app = applicationContext
        CallManager.nameResolver = { number -> ContactLookup.find(app, number)?.name }
        CallManager.addListener(listener)
    }

    override fun onDestroy() {
        main.removeCallbacks(stopAwaiting)
        CallManager.removeListener(listener)
        CallManager.detach(this)
        CallNotifications.update(this)
        super.onDestroy()
    }

    override fun onCallAdded(call: Call) {
        // Posted at once, the heads-up notification would flash up before the call screen has had time to open.
        CallNotifications.onCallAdded()
        awaitsCallScreen = !CallNotifications.isCallScreenShown
        main.removeCallbacks(stopAwaiting)
        if (awaitsCallScreen) main.postDelayed(stopAwaiting, CALL_SCREEN_WAIT_MS)
        CallManager.onCallAdded(call)
        startActivity(CallActivity.intent(this))
    }

    override fun onCallRemoved(call: Call) {
        CallManager.onCallRemoved(call)
    }

    @Deprecated("Deprecated in Java")
    override fun onCallAudioStateChanged(audioState: CallAudioState) {
        CallManager.onAudioChanged()
    }

    private companion object {
        const val CALL_SCREEN_WAIT_MS = 1000L
    }
}
