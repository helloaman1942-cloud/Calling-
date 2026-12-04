package com.example.telecom

enum class CallPhase(val label: String) {
    RINGING("Incoming Call"),
    DIALING("Dialing..."),
    CONNECTING("Connecting..."),
    ACTIVE("Active Call"),
    HOLDING("On Hold"),
    DISCONNECTING("Ending..."),
    DISCONNECTED("Call Ended")
}

enum class CallAudioRoute(val label: String) {
    EARPIECE("Phone"),
    SPEAKER("Speaker"),
    BLUETOOTH("Bluetooth HFP")
}

data class ActiveCallState(
    val callerName: String,
    val callerNumber: String,
    val phase: CallPhase,
    val durationSeconds: Long = 0L,
    val isMuted: Boolean = false,
    val audioRoute: CallAudioRoute = CallAudioRoute.EARPIECE,
    val isBluetoothAvailable: Boolean = false
)
