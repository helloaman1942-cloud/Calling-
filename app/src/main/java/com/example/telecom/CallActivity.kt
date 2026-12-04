package com.example.telecom

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.VivaApplication
import com.example.ui.screens.ActiveCallScreen
import com.example.ui.theme.VivaBluetoothTheme

class CallActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as VivaApplication).container

        setContent {
            val settings by container.repository.settings.collectAsStateWithLifecycle(
                initialValue = com.example.data.local.VivaSettings()
            )
            val callState by container.callManager.activeCall.collectAsStateWithLifecycle()

            LaunchedEffect(callState) {
                if (callState == null) {
                    finish()
                }
            }

            VivaBluetoothTheme(themeMode = settings.themeMode) {
                callState?.let { active ->
                    ActiveCallScreen(
                        callState = active,
                        onAnswer = { container.callManager.answerCall() },
                        onReject = { container.callManager.rejectCall() },
                        onEndCall = { container.callManager.endCall() },
                        onToggleMute = { container.callManager.toggleMute() },
                        onSelectAudioRoute = { container.callManager.setAudioRoute(it) },
                        onDtmfDigit = { container.callManager.playDtmf(it) },
                        onMinimize = { finish() }
                    )
                }
            }
        }
    }
}
