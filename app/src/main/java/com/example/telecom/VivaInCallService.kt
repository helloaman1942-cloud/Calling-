package com.example.telecom

import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import com.example.VivaApplication

class VivaInCallService : InCallService() {

    private val callManager: VivaCallManager
        get() = (application as VivaApplication).container.callManager

    override fun onCreate() {
        super.onCreate()
        callManager.attachInCallService(this)
    }

    override fun onDestroy() {
        callManager.detachInCallService(this)
        super.onDestroy()
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        callManager.onCallAdded(call)
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        callManager.onCallRemoved(call)
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onCallAudioStateChanged(audioState: CallAudioState?) {
        super.onCallAudioStateChanged(audioState)
        callManager.onCallAudioStateChanged(audioState)
    }
}
