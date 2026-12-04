package com.example.telecom

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.VivaApplication

class CallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val container = (context.applicationContext as? VivaApplication)?.container ?: return
        when (intent.action) {
            ACTION_ANSWER_CALL -> container.callManager.answerCall()
            ACTION_REJECT_CALL -> container.callManager.rejectCall()
            ACTION_END_CALL -> container.callManager.endCall()
            ACTION_STOP_FIND_PHONE -> container.findPhoneController.stopAlarm()
        }
    }

    companion object {
        const val ACTION_ANSWER_CALL = "com.example.action.ANSWER_CALL"
        const val ACTION_REJECT_CALL = "com.example.action.REJECT_CALL"
        const val ACTION_END_CALL = "com.example.action.END_CALL"
        const val ACTION_STOP_FIND_PHONE = "com.example.action.STOP_FIND_PHONE"
    }
}
