package com.example.bluetooth

enum class BluetoothConnectionStatus(val label: String) {
    DISCONNECTED("Disconnected"),
    CONNECTING("Connecting..."),
    RECONNECTING("Reconnecting..."),
    CONNECTED("Connected")
}

enum class ProximityLevel(val label: String, val rangeHint: String) {
    IMMEDIATE("Very Close", "< 1.5 m"),
    NEAR("Nearby", "1.5 – 5 m"),
    FAR("Far", "5 – 12 m"),
    UNKNOWN("Signal Unavailable", "Tap Refresh Signal to measure")
}

data class BluetoothDeviceUi(
    val address: String,
    val originalName: String,
    val customAlias: String? = null,
    val deviceType: String = "Bluetooth Device",
    val transportType: String = "Classic",
    val isBonded: Boolean = false,
    val isBonding: Boolean = false,
    val isConnected: Boolean = false,
    val isHfpConnected: Boolean = false,
    val isBleConnected: Boolean = false,
    val supportsHfp: Boolean = false,
    val rssiDbm: Int? = null,
    val batteryLevel: Int? = null,
    val lastConnectedAt: Long? = null,
    val isTrustedAutoReconnect: Boolean = true,
    val isQrVerified: Boolean = false
) {
    val displayName: String
        get() = customAlias?.takeIf { it.isNotBlank() } ?: originalName

    val proximity: ProximityLevel
        get() = when (val rssi = rssiDbm) {
            null -> ProximityLevel.UNKNOWN
            in -58..0 -> ProximityLevel.IMMEDIATE
            in -74..-59 -> ProximityLevel.NEAR
            else -> ProximityLevel.FAR
        }
}

data class PairingPromptState(
    val address: String,
    val deviceName: String,
    val pairingVariant: Int,
    val passkey: Int?
)

data class BluetoothEventBanner(
    val message: String,
    val isError: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

data class BluetoothManagerState(
    val isBluetoothSupported: Boolean = true,
    val isBluetoothEnabled: Boolean = false,
    val hasBluetoothPermissions: Boolean = false,
    val isScanning: Boolean = false,
    val connectionStatus: BluetoothConnectionStatus = BluetoothConnectionStatus.DISCONNECTED,
    val activeDevice: BluetoothDeviceUi? = null,
    val lastConnectedDevice: BluetoothDeviceUi? = null,
    val pairedDevices: List<BluetoothDeviceUi> = emptyList(),
    val discoveredDevices: List<BluetoothDeviceUi> = emptyList(),
    val pairingPrompt: PairingPromptState? = null,
    val qrConnectionSessionActive: Boolean = false,
    val reconnectAttempt: Int = 0,
    val statusBanner: BluetoothEventBanner? = null,
    val lastSignalMeasuredAt: Long? = null
)
