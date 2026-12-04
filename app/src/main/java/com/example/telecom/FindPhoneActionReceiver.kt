package com.example.telecom

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.VivaApplication

class FindPhoneActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val container = (context.applicationContext as? VivaApplication)?.container ?: return
        if (intent.action == ACTION_STOP_FIND_PHONE) {
            container.findPhoneController.stopAlarm()
        }
    }

    companion object {
        const val ACTION_STOP_FIND_PHONE = "com.example.action.STOP_FIND_PHONE"
    }
}
