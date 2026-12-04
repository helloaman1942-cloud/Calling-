package com.example.bluetooth

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.data.local.DeviceEntity
import com.example.data.local.VivaRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class VivaBluetoothManager(
    private val context: Context,
    private val repository: VivaRepository,
    val qrSecurityManager: QrPairingSecurityManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val bluetoothManager: BluetoothManager? =
        context.getSystemService(BluetoothManager::class.java)
    private val adapter: BluetoothAdapter? = bluetoothManager?.adapter

    private var headsetProxy: BluetoothHeadset? = null
    private var a2dpProxy: BluetoothA2dp? = null
    private var receiverRegistered = false

    private val connectMutex = Mutex()
    private var activeConnectJob: Job? = null
    private var autoReconnectJob: Job? = null
    private var rssiPollJob: Job? = null
    private var rfcommServerJob: Job? = null
    private var serverSocket: BluetoothServerSocket? = null

    @Volatile
    private var connectingAddress: String? = null

    private val discoveredMap = ConcurrentHashMap<String, BluetoothDeviceUi>()
    private val liveRssiMap = ConcurrentHashMap<String, Int>()
    private val liveBatteryMap = ConcurrentHashMap<String, Int>()

    // Track per-transport connectedness so a single profile bounce never drops the whole session
    private val aclConnectedAddresses = ConcurrentHashMap.newKeySet<String>()
    private val hfpConnectedAddresses = ConcurrentHashMap.newKeySet<String>()
    private val a2dpConnectedAddresses = ConcurrentHashMap.newKeySet<String>()
    private val bleConnectedAddresses = ConcurrentHashMap.newKeySet<String>()
    private val rfcommSockets = ConcurrentHashMap<String, BluetoothSocket>()
    private val rfcommJobs = ConcurrentHashMap<String, Job>()
    private val gattClients = ConcurrentHashMap<String, BluetoothGatt>()

    // Prevent auto-reconnect loops when user explicitly pressed Disconnect
    private val manuallyDisconnectedAddresses = ConcurrentHashMap.newKeySet<String>()

    private val _state = MutableStateFlow(
        BluetoothManagerState(
            isBluetoothSupported = adapter != null,
            isBluetoothEnabled = adapter?.isEnabled == true
        )
    )
    val state: StateFlow<BluetoothManagerState> = _state.asStateFlow()

    private val profileListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile?) {
            when (profile) {
                BluetoothProfile.HEADSET -> if (proxy is BluetoothHeadset) {
                    headsetProxy = proxy
                }
                BluetoothProfile.A2DP -> if (proxy is BluetoothA2dp) {
                    a2dpProxy = proxy
                }
            }
            refreshDevices()
        }

        override fun onServiceDisconnected(profile: Int) {
            when (profile) {
                BluetoothProfile.HEADSET -> {
                    headsetProxy = null
                    hfpConnectedAddresses.clear()
                }
                BluetoothProfile.A2DP -> {
                    a2dpProxy = null
                    a2dpConnectedAddresses.clear()
                }
            }
            refreshDevices()
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            val device = gatt.device ?: return
            val address = device.address
            val name = safeDeviceName(device)

            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                bleConnectedAddresses.add(address)
                manuallyDisconnectedAddresses.remove(address)
                if (connectingAddress == address) {
                    connectingAddress = null
                }
                try {
                    gatt.readRemoteRssi()
                    gatt.discoverServices()
                } catch (_: SecurityException) {
                }
                scope.launch {
                    val wasReconnecting = _state.value.reconnectAttempt > 0
                    _state.update { it.copy(reconnectAttempt = 0) }
                    persistDevice(device, qrVerified = false, connectedNow = true)
                    repository.recordConnectionEvent(
                        deviceAddress = address,
                        deviceName = name,
                        eventType = if (wasReconnecting) "Reconnected" else "Connected",
                        detail = "BLE GATT link established",
                        rssiDbm = liveRssiMap[address]
                    )
                    maybeNotifyReconnect(name)
                    refreshDevices()
                    startRssiPollingIfNeeded()
                }
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                val hadBle = bleConnectedAddresses.remove(address)
                closeGattClient(address)
                if (connectingAddress == address) {
                    connectingAddress = null
                }
                if (hadBle) {
                    handleTransportDisconnected(device, transportLabel = "BLE link lost (status $status)")
                } else {
                    if (status != BluetoothGatt.GATT_SUCCESS) {
                        postBanner("Could not reach $name over BLE (status $status).", isError = true)
                    }
                    refreshDevices()
                }
            }
        }

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) return
            val batteryService = gatt.getService(BATTERY_SERVICE_UUID) ?: return
            val batteryChar = batteryService.getCharacteristic(BATTERY_LEVEL_CHAR_UUID) ?: return
            try {
                gatt.readCharacteristic(batteryChar)
            } catch (_: SecurityException) {
            }
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            if (status == BluetoothGatt.GATT_SUCCESS && characteristic.uuid == BATTERY_LEVEL_CHAR_UUID) {
                @Suppress("DEPRECATION")
                val level = characteristic.value?.firstOrNull()?.toInt()?.and(0xFF)
                if (level != null && level in 0..100) {
                    liveBatteryMap[gatt.device.address] = level
                    refreshDevices()
                }
            }
        }

        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
            status: Int
        ) {
            if (status == BluetoothGatt.GATT_SUCCESS && characteristic.uuid == BATTERY_LEVEL_CHAR_UUID) {
                val level = value.firstOrNull()?.toInt()?.and(0xFF)
                if (level != null && level in 0..100) {
                    liveBatteryMap[gatt.device.address] = level
                    refreshDevices()
                }
            }
        }

        override fun onReadRemoteRssi(gatt: BluetoothGatt, rssi: Int, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                liveRssiMap[gatt.device.address] = rssi
                _state.update { it.copy(lastSignalMeasuredAt = System.currentTimeMillis()) }
                refreshDevices()
            }
        }
    }

    private val btReceiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(ctx: Context, intent: Intent) {
            when (intent.action) {
                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    val btState = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                    val enabled = btState == BluetoothAdapter.STATE_ON
                    _state.update { it.copy(isBluetoothEnabled = enabled) }
                    if (enabled) {
                        manuallyDisconnectedAddresses.clear()
                        bindProfileProxies()
                        refreshDevices()
                        scheduleAutoReconnect(resetAttempts = true)
                    } else {
                        clearAllLiveTransports()
                        autoReconnectJob?.cancel()
                        _state.update {
                            it.copy(
                                isScanning = false,
                                reconnectAttempt = 0,
                                connectionStatus = BluetoothConnectionStatus.DISCONNECTED,
                                activeDevice = null
                            )
                        }
                    }
                }

                BluetoothAdapter.ACTION_DISCOVERY_STARTED -> {
                    _state.update { it.copy(isScanning = true) }
                }

                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    _state.update { it.copy(isScanning = false) }
                }

                BluetoothDevice.ACTION_FOUND -> {
                    if (!hasScanAndConnectPermissions()) return
                    val device = getParcelableDevice(intent) ?: return
                    val rssiShort = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE)
                    val rssi = if (rssiShort != Short.MIN_VALUE) rssiShort.toInt() else null
                    if (rssi != null) {
                        liveRssiMap[device.address] = rssi
                        _state.update { it.copy(lastSignalMeasuredAt = System.currentTimeMillis()) }
                    }
                    val ui = buildDeviceUi(device, rssiOverride = rssi)
                    if (device.bondState != BluetoothDevice.BOND_BONDED) {
                        discoveredMap[device.address] = ui
                    }
                    refreshDevices()
                }

                BluetoothDevice.ACTION_BOND_STATE_CHANGED -> {
                    val device = getParcelableDevice(intent) ?: return
                    val bondState = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.ERROR)
                    val prevState = intent.getIntExtra(BluetoothDevice.EXTRA_PREVIOUS_BOND_STATE, BluetoothDevice.ERROR)
                    val name = safeDeviceName(device)

                    when (bondState) {
                        BluetoothDevice.BOND_BONDED -> {
                            discoveredMap.remove(device.address)
                            _state.update { it.copy(pairingPrompt = null) }
                            postBanner("Paired with $name")
                            scope.launch {
                                persistDevice(device, qrVerified = false, connectedNow = false)
                                repository.recordConnectionEvent(
                                    deviceAddress = device.address,
                                    deviceName = name,
                                    eventType = "Paired",
                                    detail = "Bluetooth pairing completed",
                                    rssiDbm = liveRssiMap[device.address]
                                )
                                refreshDevices()
                                connectDevice(device.address)
                            }
                        }

                        BluetoothDevice.BOND_NONE -> {
                            _state.update { it.copy(pairingPrompt = null) }
                            if (prevState == BluetoothDevice.BOND_BONDING) {
                                postBanner("Pairing cancelled or failed for $name.", isError = true)
                            }
                            refreshDevices()
                        }

                        BluetoothDevice.BOND_BONDING -> {
                            postBanner("Pairing with $name...")
                            refreshDevices()
                        }
                    }
                }

                BluetoothDevice.ACTION_PAIRING_REQUEST -> {
                    val device = getParcelableDevice(intent) ?: return
                    val variant = intent.getIntExtra(BluetoothDevice.EXTRA_PAIRING_VARIANT, -1)
                    val passkey = intent.getIntExtra(BluetoothDevice.EXTRA_PAIRING_KEY, -1)
                    _state.update {
                        it.copy(
                            pairingPrompt = PairingPromptState(
                                address = device.address,
                                deviceName = safeDeviceName(device),
                                pairingVariant = variant,
                                passkey = if (passkey >= 0) passkey else null
                            )
                        )
                    }
                }

                BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED -> {
                    val device = getParcelableDevice(intent) ?: return
                    val newState = intent.getIntExtra(BluetoothProfile.EXTRA_STATE, BluetoothProfile.STATE_DISCONNECTED)
                    val prevState = intent.getIntExtra(BluetoothProfile.EXTRA_PREVIOUS_STATE, BluetoothProfile.STATE_DISCONNECTED)
                    handleProfileStateChange(
                        device = device,
                        connected = newState == BluetoothProfile.STATE_CONNECTED,
                        wasConnected = prevState == BluetoothProfile.STATE_CONNECTED,
                        profileSet = hfpConnectedAddresses,
                        profileLabel = "HFP"
                    )
                }

                BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED -> {
                    val device = getParcelableDevice(intent) ?: return
                    val newState = intent.getIntExtra(BluetoothProfile.EXTRA_STATE, BluetoothProfile.STATE_DISCONNECTED)
                    val prevState = intent.getIntExtra(BluetoothProfile.EXTRA_PREVIOUS_STATE, BluetoothProfile.STATE_DISCONNECTED)
                    handleProfileStateChange(
                        device = device,
                        connected = newState == BluetoothProfile.STATE_CONNECTED,
                        wasConnected = prevState == BluetoothProfile.STATE_CONNECTED,
                        profileSet = a2dpConnectedAddresses,
                        profileLabel = "Audio"
                    )
                }

                BluetoothDevice.ACTION_ACL_CONNECTED -> {
                    val device = getParcelableDevice(intent) ?: return
                    val wasAlreadyConnected = isAddressConnected(device.address)
                    aclConnectedAddresses.add(device.address)
                    manuallyDisconnectedAddresses.remove(device.address)
                    if (!wasAlreadyConnected) {
                        val name = safeDeviceName(device)
                        scope.launch {
                            val wasReconnecting = _state.value.reconnectAttempt > 0
                            _state.update { it.copy(reconnectAttempt = 0) }
                            persistDevice(device, qrVerified = false, connectedNow = true)
                            repository.recordConnectionEvent(
                                deviceAddress = device.address,
                                deviceName = name,
                                eventType = if (wasReconnecting) "Reconnected" else "Connected",
                                detail = "Bluetooth ACL link active",
                                rssiDbm = liveRssiMap[device.address]
                            )
                            maybeNotifyReconnect(name)
                            refreshDevices()
                        }
                    } else {
                        refreshDevices()
                    }
                }

                BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                    val device = getParcelableDevice(intent) ?: return
                    val hadAcl = aclConnectedAddresses.remove(device.address)
                    hfpConnectedAddresses.remove(device.address)
                    a2dpConnectedAddresses.remove(device.address)
                    if (hadAcl && !isAddressConnected(device.address)) {
                        handleTransportDisconnected(device, transportLabel = "Bluetooth link disconnected")
                    } else {
                        refreshDevices()
                    }
                }
            }
        }
    }

    fun initialize() {
        updatePermissionState()
        if (!receiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
                addAction(BluetoothAdapter.ACTION_DISCOVERY_STARTED)
                addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
                addAction(BluetoothDevice.ACTION_FOUND)
                addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
                addAction(BluetoothDevice.ACTION_PAIRING_REQUEST)
                addAction(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED)
                addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
                addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
                addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(btReceiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                context.registerReceiver(btReceiver, filter)
            }
            receiverRegistered = true
        }
        bindProfileProxies()
        refreshDevices()
        scheduleAutoReconnect(resetAttempts = true)
    }

    fun updatePermissionState() {
        val granted = hasScanAndConnectPermissions()
        _state.update {
            it.copy(
                hasBluetoothPermissions = granted,
                isBluetoothEnabled = adapter?.isEnabled == true
            )
        }
        if (granted) {
            bindProfileProxies()
            refreshDevices()
        }
    }

    fun hasScanAndConnectPermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH) ==
                PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        }
    }

    @SuppressLint("MissingPermission")
    fun getLocalDeviceInfo(): Pair<String, String?> {
        if (!hasScanAndConnectPermissions() || adapter == null) {
            return "VIVA Companion" to null
        }
        val name = try {
            adapter.name?.takeIf { it.isNotBlank() } ?: Build.MODEL
        } catch (_: SecurityException) {
            Build.MODEL
        }
        val address = try {
            adapter.address?.takeIf { it != "02:00:00:00:00:00" && it.isNotBlank() }
        } catch (_: SecurityException) {
            null
        }
        return name to address
    }

    @SuppressLint("MissingPermission")
    fun startDiscovery() {
        if (adapter == null) {
            postBanner("Bluetooth hardware is not available on this device.", isError = true)
            return
        }
        if (!hasScanAndConnectPermissions()) {
            postBanner("Grant Nearby Devices / Bluetooth permission to scan.", isError = true)
            return
        }
        if (!adapter.isEnabled) {
            postBanner("Enable Bluetooth to discover nearby devices.", isError = true)
            return
        }
        try {
            if (adapter.isDiscovering) adapter.cancelDiscovery()
            discoveredMap.clear()
            val started = adapter.startDiscovery()
            if (!started) {
                postBanner("Could not start Bluetooth scan. Check Bluetooth adapter state.", isError = true)
            } else {
                _state.update { it.copy(isScanning = true) }
            }
        } catch (se: SecurityException) {
            postBanner("Bluetooth scan permission denied: ${se.message}", isError = true)
        }
    }

    @SuppressLint("MissingPermission")
    fun stopDiscovery() {
        if (!hasScanAndConnectPermissions() || adapter == null) return
        try {
            if (adapter.isDiscovering) adapter.cancelDiscovery()
        } catch (_: Exception) {
        } finally {
            _state.update { it.copy(isScanning = false) }
        }
    }

    @SuppressLint("MissingPermission")
    fun refreshLiveSignal() {
        val activeBle = _state.value.activeDevice?.address?.let { gattClients[it] }
        if (activeBle != null && hasScanAndConnectPermissions()) {
            try {
                activeBle.readRemoteRssi()
                return
            } catch (_: SecurityException) {
            }
        }
        startDiscovery()
    }

    @SuppressLint("MissingPermission")
    fun pairDevice(address: String) {
        if (!hasScanAndConnectPermissions() || adapter == null) {
            postBanner("Bluetooth permission required to pair.", isError = true)
            return
        }
        try {
            if (adapter.isDiscovering) adapter.cancelDiscovery()
            val device = adapter.getRemoteDevice(address)
            if (device.bondState == BluetoothDevice.BOND_BONDED) {
                connectDevice(address)
                return
            }
            val started = device.createBond()
            if (!started) {
                postBanner("Android could not start pairing with ${safeDeviceName(device)}.", isError = true)
            } else {
                postBanner("Sending pairing request to ${safeDeviceName(device)}...")
            }
        } catch (e: Exception) {
            postBanner("Pairing error: ${e.message ?: "Unknown error"}", isError = true)
        }
    }

    @SuppressLint("MissingPermission")
    fun respondToPairingPrompt(confirm: Boolean, pinText: String? = null) {
        val prompt = _state.value.pairingPrompt ?: return
        _state.update { it.copy(pairingPrompt = null) }
        if (!hasScanAndConnectPermissions() || adapter == null) return
        try {
            val device = adapter.getRemoteDevice(prompt.address)
            if (!confirm) {
                device.javaClass.getMethod("cancelBondProcess").invoke(device)
                postBanner("Pairing rejected.")
                return
            }
            if (!pinText.isNullOrBlank()) {
                device.setPin(pinText.toByteArray(Charsets.UTF_8))
            } else {
                device.setPairingConfirmation(true)
            }
        } catch (_: Exception) {
        }
    }

    /**
     * Manual reconnect button entrypoint: targets active/last connected/first trusted bonded device.
     */
    fun manualReconnect() {
        val currentState = _state.value
        val target = currentState.activeDevice?.address
            ?: currentState.lastConnectedDevice?.address
            ?: currentState.pairedDevices.firstOrNull { it.isTrustedAutoReconnect }?.address
            ?: currentState.pairedDevices.firstOrNull()?.address

        if (target == null) {
            postBanner("No paired device found to reconnect. Pair a device first.", isError = true)
            return
        }
        manuallyDisconnectedAddresses.remove(target)
        _state.update { it.copy(reconnectAttempt = 0) }
        connectDevice(target, isManualReconnect = true)
    }

    @SuppressLint("MissingPermission")
    fun connectDevice(address: String, isManualReconnect: Boolean = false) {
        if (!hasScanAndConnectPermissions() || adapter == null) {
            postBanner("Bluetooth Connect permission required.", isError = true)
            return
        }
        if (!adapter.isEnabled) {
            postBanner("Turn on Bluetooth before connecting.", isError = true)
            return
        }
        if (isAddressConnected(address) && !isManualReconnect) {
            refreshDevices()
            return
        }
        if (connectingAddress == address && activeConnectJob?.isActive == true) {
            // Avoid unnecessary repeated overlapping connection attempts
            return
        }

        manuallyDisconnectedAddresses.remove(address)
        autoReconnectJob?.cancel()
        activeConnectJob?.cancel()

        activeConnectJob = scope.launch {
            connectMutex.withLock {
                connectingAddress = address
                try {
                    val device = adapter.getRemoteDevice(address)
                    val name = safeDeviceName(device)
                    if (device.bondState != BluetoothDevice.BOND_BONDED && device.type != BluetoothDevice.DEVICE_TYPE_LE) {
                        connectingAddress = null
                        pairDevice(address)
                        return@withLock
                    }

                    _state.update {
                        it.copy(
                            connectionStatus = if (it.reconnectAttempt > 0) BluetoothConnectionStatus.RECONNECTING
                            else BluetoothConnectionStatus.CONNECTING
                        )
                    }
                    updateForegroundServiceStatus(null)

                    if (adapter.isDiscovering) {
                        try {
                            adapter.cancelDiscovery()
                        } catch (_: SecurityException) {
                        }
                    }

                    val completed = withTimeoutOrNull(CONNECTION_TIMEOUT_MS) {
                        var transportStarted = false

                        // 1) Classic HFP / A2DP profile connection where supported
                        if (device.type != BluetoothDevice.DEVICE_TYPE_LE) {
                            val hfpOk = tryConnectProfile(headsetProxy, device)
                            val a2dpOk = tryConnectProfile(a2dpProxy, device)
                            transportStarted = hfpOk || a2dpOk
                        }

                        // 2) Persistent BLE GATT connection for BLE / Dual-mode devices
                        if (device.type == BluetoothDevice.DEVICE_TYPE_LE ||
                            device.type == BluetoothDevice.DEVICE_TYPE_DUAL ||
                            !transportStarted
                        ) {
                            connectBleGatt(device)
                            transportStarted = true
                        }

                        // 3) Persistent VIVA RFCOMM companion link if Classic non-audio peer
                        if (!transportStarted || (!supportsHfp(device) && device.type != BluetoothDevice.DEVICE_TYPE_LE)) {
                            openPersistentRfcommLink(device)
                        }

                        // Wait briefly until at least one transport reports connected or timeout hits
                        val deadline = System.currentTimeMillis() + (CONNECTION_TIMEOUT_MS - 1000L)
                        while (System.currentTimeMillis() < deadline && isActive) {
                            if (isAddressConnected(address)) break
                            delay(400L)
                        }
                        isAddressConnected(address)
                    } ?: false

                    if (!completed && !isAddressConnected(address)) {
                        closeGattClient(address)
                        closeRfcommSocket(address)
                        repository.recordConnectionEvent(
                            deviceAddress = address,
                            deviceName = name,
                            eventType = "Timeout",
                            detail = "Connection timed out after 12s"
                        )
                        postBanner(
                            "Connection to $name timed out. Ensure the device is awake and in range, then tap Reconnect.",
                            isError = true
                        )
                    } else if (isAddressConnected(address)) {
                        _state.update { it.copy(reconnectAttempt = 0) }
                        postBanner("Connected to $name")
                    }
                } catch (e: Exception) {
                    postBanner("Connection error: ${e.message ?: "Device unreachable"}", isError = true)
                } finally {
                    if (connectingAddress == address) connectingAddress = null
                    refreshDevices()
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun disconnectDevice(address: String) {
        if (!hasScanAndConnectPermissions() || adapter == null) return
        manuallyDisconnectedAddresses.add(address)
        autoReconnectJob?.cancel()
        if (connectingAddress == address) {
            activeConnectJob?.cancel()
            connectingAddress = null
        }

        scope.launch {
            try {
                val device = adapter.getRemoteDevice(address)
                val name = safeDeviceName(device)

                closeGattClient(address)
                closeRfcommSocket(address)
                tryDisconnectProfile(headsetProxy, device)
                tryDisconnectProfile(a2dpProxy, device)

                aclConnectedAddresses.remove(address)
                hfpConnectedAddresses.remove(address)
                a2dpConnectedAddresses.remove(address)
                bleConnectedAddresses.remove(address)

                repository.recordConnectionEvent(
                    deviceAddress = address,
                    deviceName = name,
                    eventType = "Disconnected",
                    detail = "Disconnected manually"
                )
                postBanner("Disconnected $name")
                refreshDevices()
            } catch (e: Exception) {
                postBanner("Disconnect error: ${e.message}", isError = true)
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun forgetDevice(address: String) {
        manuallyDisconnectedAddresses.add(address)
        autoReconnectJob?.cancel()
        scope.launch {
            try {
                closeGattClient(address)
                closeRfcommSocket(address)
                if (hasScanAndConnectPermissions() && adapter != null) {
                    val device = adapter.getRemoteDevice(address)
                    if (device.bondState == BluetoothDevice.BOND_BONDED) {
                        try {
                            device.javaClass.getMethod("removeBond").invoke(device)
                        } catch (_: Exception) {
                            postBanner("Removed from VIVA list. Unpair in Android Bluetooth Settings if system retains bond.")
                        }
                    }
                }
                aclConnectedAddresses.remove(address)
                hfpConnectedAddresses.remove(address)
                a2dpConnectedAddresses.remove(address)
                bleConnectedAddresses.remove(address)
                discoveredMap.remove(address)
                repository.deleteDevice(address)
                refreshDevices()
            } catch (e: Exception) {
                postBanner("Could not forget device: ${e.message}", isError = true)
            }
        }
    }

    fun renameDevice(address: String, newAlias: String) {
        scope.launch {
            repository.renameDevice(address, newAlias)
            refreshDevices()
        }
    }

    fun setTrustedAutoReconnect(address: String, trusted: Boolean) {
        scope.launch {
            repository.setTrustedAutoReconnect(address, trusted)
            refreshDevices()
        }
    }

    @SuppressLint("MissingPermission")
    fun completeQrPairingConfirmation(payload: QrPairingPayload) {
        scope.launch {
            val address = payload.btAddress
            if (address == null) {
                postBanner(
                    "QR verified (${payload.verifyCode}) for ${payload.deviceName}. Scan Nearby Devices to pair.",
                    isError = false
                )
                return@launch
            }
            if (!hasScanAndConnectPermissions() || adapter == null) {
                postBanner("Bluetooth permission required after QR verification.", isError = true)
                return@launch
            }

            try {
                val device = adapter.getRemoteDevice(address)
                persistDevice(
                    device = device,
                    qrVerified = true,
                    connectedNow = false,
                    overrideName = payload.deviceName
                )
                tryVivaQrHandshake(device, payload.token)
                if (device.bondState != BluetoothDevice.BOND_BONDED) {
                    pairDevice(address)
                } else {
                    connectDevice(address)
                }
            } catch (e: Exception) {
                postBanner("QR pairing failed: ${e.message}", isError = true)
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun startQrServerSession() {
        if (!hasScanAndConnectPermissions() || adapter == null || !adapter.isEnabled) return
        stopQrServerSession()
        rfcommServerJob = scope.launch {
            try {
                serverSocket = adapter.listenUsingRfcommWithServiceRecord("VIVA_QR_PAIR", VIVA_RFCOMM_UUID)
                _state.update { it.copy(qrConnectionSessionActive = true) }
                while (isActive) {
                    val socket = serverSocket?.accept() ?: break
                    handleIncomingVivaSocket(socket)
                }
            } catch (_: IOException) {
            } finally {
                _state.update { it.copy(qrConnectionSessionActive = false) }
            }
        }
    }

    fun stopQrServerSession() {
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        serverSocket = null
        rfcommServerJob?.cancel()
        rfcommServerJob = null
        _state.update { it.copy(qrConnectionSessionActive = false) }
    }

    fun openSystemBluetoothSettings() {
        val intent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
    }

    fun refreshDevices() {
        scope.launch {
            val savedList = repository.rememberedDevices.first()
            val savedMap = savedList.associateBy { it.address }

            if (!hasScanAndConnectPermissions() || adapter == null) {
                val fallbackPaired = savedList.map { entity ->
                    BluetoothDeviceUi(
                        address = entity.address,
                        originalName = entity.originalName,
                        customAlias = entity.customAlias,
                        deviceType = entity.deviceType,
                        transportType = entity.transportType,
                        isBonded = true,
                        isConnected = false,
                        supportsHfp = entity.supportsHfp,
                        rssiDbm = entity.lastRssi,
                        batteryLevel = entity.lastBatteryLevel,
                        lastConnectedAt = entity.lastConnectedAt,
                        isTrustedAutoReconnect = entity.isTrustedAutoReconnect,
                        isQrVerified = entity.isQrVerified
                    )
                }
                _state.update {
                    it.copy(
                        pairedDevices = fallbackPaired,
                        discoveredDevices = emptyList(),
                        connectionStatus = BluetoothConnectionStatus.DISCONNECTED,
                        activeDevice = null,
                        lastConnectedDevice = fallbackPaired.maxByOrNull { d -> d.lastConnectedAt ?: 0L }
                    )
                }
                return@launch
            }

            @SuppressLint("MissingPermission")
            val bondedSet = try {
                adapter.bondedDevices.orEmpty()
            } catch (_: SecurityException) {
                emptySet()
            }

            @SuppressLint("MissingPermission")
            val hfpLive = try {
                headsetProxy?.connectedDevices.orEmpty().map { it.address }.toSet()
            } catch (_: Exception) {
                emptySet()
            }
            hfpConnectedAddresses.clear()
            hfpConnectedAddresses.addAll(hfpLive)

            @SuppressLint("MissingPermission")
            val a2dpLive = try {
                a2dpProxy?.connectedDevices.orEmpty().map { it.address }.toSet()
            } catch (_: Exception) {
                emptySet()
            }
            a2dpConnectedAddresses.clear()
            a2dpConnectedAddresses.addAll(a2dpLive)

            // Also include any BLE-connected non-bonded devices in our paired/saved UI
            val pairedUis = bondedSet.map { device ->
                buildDeviceUi(device, savedEntity = savedMap[device.address])
            }.sortedWith(
                compareByDescending<BluetoothDeviceUi> { it.isConnected }
                    .thenByDescending { it.lastConnectedAt ?: 0L }
                    .thenBy { it.displayName.lowercase() }
            )

            val active = pairedUis.firstOrNull { it.isConnected }
                ?: bleConnectedAddresses.firstNotNullOfOrNull { addr ->
                    try {
                        val dev = adapter.getRemoteDevice(addr)
                        buildDeviceUi(dev, savedEntity = savedMap[addr])
                    } catch (_: Exception) {
                        null
                    }
                }

            val lastConn = active ?: pairedUis
                .filter { it.lastConnectedAt != null }
                .maxByOrNull { it.lastConnectedAt ?: 0L }
                ?: savedList.maxByOrNull { it.lastConnectedAt ?: 0L }?.let { e ->
                    BluetoothDeviceUi(
                        address = e.address,
                        originalName = e.originalName,
                        customAlias = e.customAlias,
                        deviceType = e.deviceType,
                        transportType = e.transportType,
                        isBonded = bondedSet.any { it.address == e.address },
                        supportsHfp = e.supportsHfp,
                        rssiDbm = e.lastRssi,
                        batteryLevel = e.lastBatteryLevel,
                        lastConnectedAt = e.lastConnectedAt,
                        isTrustedAutoReconnect = e.isTrustedAutoReconnect,
                        isQrVerified = e.isQrVerified
                    )
                }

            val status = when {
                active != null -> BluetoothConnectionStatus.CONNECTED
                connectingAddress != null -> {
                    if (_state.value.reconnectAttempt > 0) BluetoothConnectionStatus.RECONNECTING
                    else BluetoothConnectionStatus.CONNECTING
                }
                _state.value.reconnectAttempt > 0 -> BluetoothConnectionStatus.RECONNECTING
                else -> BluetoothConnectionStatus.DISCONNECTED
            }

            val discoveredUis = discoveredMap.values
                .filter { disc -> bondedSet.none { it.address == disc.address } }
                .sortedByDescending { it.rssiDbm ?: -120 }

            _state.update {
                it.copy(
                    isBluetoothEnabled = adapter.isEnabled,
                    pairedDevices = pairedUis,
                    discoveredDevices = discoveredUis,
                    activeDevice = active,
                    lastConnectedDevice = lastConn,
                    connectionStatus = status
                )
            }

            updateForegroundServiceStatus(active)
        }
    }

    @SuppressLint("MissingPermission")
    private fun handleProfileStateChange(
        device: BluetoothDevice,
        connected: Boolean,
        wasConnected: Boolean,
        profileSet: MutableSet<String>,
        profileLabel: String
    ) {
        val address = device.address
        val name = safeDeviceName(device)
        if (connected) {
            val alreadyConnected = isAddressConnected(address)
            profileSet.add(address)
            manuallyDisconnectedAddresses.remove(address)
            readBatteryLevel(device)?.let { liveBatteryMap[address] = it }

            scope.launch {
                val wasReconnecting = _state.value.reconnectAttempt > 0
                _state.update { it.copy(reconnectAttempt = 0) }
                persistDevice(device, qrVerified = false, connectedNow = true)
                if (!alreadyConnected) {
                    repository.recordConnectionEvent(
                        deviceAddress = address,
                        deviceName = name,
                        eventType = if (wasReconnecting) "Reconnected" else "Connected",
                        detail = "$profileLabel profile connected",
                        rssiDbm = liveRssiMap[address]
                    )
                    maybeNotifyReconnect(name)
                }
                refreshDevices()
            }
        } else {
            profileSet.remove(address)
            if (wasConnected && !isAddressConnected(address)) {
                handleTransportDisconnected(device, "$profileLabel profile disconnected")
            } else {
                refreshDevices()
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun handleTransportDisconnected(device: BluetoothDevice, transportLabel: String) {
        val address = device.address
        val name = safeDeviceName(device)
        val wasManual = manuallyDisconnectedAddresses.contains(address)

        scope.launch {
            if (!wasManual) {
                repository.recordConnectionEvent(
                    deviceAddress = address,
                    deviceName = name,
                    eventType = "Disconnected",
                    detail = transportLabel,
                    rssiDbm = liveRssiMap[address]
                )
                val settings = repository.settings.first()
                if (settings.notifyOnDisconnect) {
                    NotificationHelper.postConnectionAlert(
                        context,
                        "Bluetooth Disconnected",
                        "$name lost connection ($transportLabel)"
                    )
                }
                refreshDevices()
                if (settings.autoReconnectEnabled) {
                    scheduleAutoReconnect(resetAttempts = false)
                }
            } else {
                refreshDevices()
            }
        }
    }

    private suspend fun maybeNotifyReconnect(deviceName: String) {
        val settings = repository.settings.first()
        if (settings.notifyOnReconnect) {
            NotificationHelper.postConnectionAlert(
                context,
                "Bluetooth Connected",
                "$deviceName is connected"
            )
        }
    }

    /**
     * Bounded exponential backoff auto-reconnect (4s -> 10s -> 25s -> 60s, max 4 attempts)
     * to avoid excessive battery drain and unnecessary repeated connection loops.
     */
    private fun scheduleAutoReconnect(resetAttempts: Boolean) {
        autoReconnectJob?.cancel()
        if (resetAttempts) {
            _state.update { it.copy(reconnectAttempt = 0) }
        }
        autoReconnectJob = scope.launch {
            val settings = repository.settings.first()
            if (!settings.autoReconnectEnabled) return@launch
            if (!hasScanAndConnectPermissions() || adapter == null || !adapter.isEnabled) return@launch
            if (_state.value.activeDevice != null) return@launch

            val candidate = repository.rememberedDevices.first()
                .firstOrNull { it.isTrustedAutoReconnect && !manuallyDisconnectedAddresses.contains(it.address) }
                ?: return@launch

            val delays = longArrayOf(4_000L, 10_000L, 25_000L, 60_000L)
            for (index in delays.indices) {
                if (!isActive || !adapter.isEnabled) break
                if (_state.value.activeDevice != null) break
                if (manuallyDisconnectedAddresses.contains(candidate.address)) break

                _state.update {
                    it.copy(
                        reconnectAttempt = index + 1,
                        connectionStatus = BluetoothConnectionStatus.RECONNECTING
                    )
                }
                delay(delays[index])

                if (!isActive || !adapter.isEnabled || _state.value.activeDevice != null) break
                if (manuallyDisconnectedAddresses.contains(candidate.address)) break

                connectDevice(candidate.address)
                delay(CONNECTION_TIMEOUT_MS + 1000L)
                if (isAddressConnected(candidate.address)) {
                    _state.update { it.copy(reconnectAttempt = 0) }
                    return@launch
                }
            }
            _state.update { it.copy(reconnectAttempt = 0) }
            refreshDevices()
        }
    }

    @SuppressLint("MissingPermission")
    private fun connectBleGatt(device: BluetoothDevice) {
        val address = device.address
        if (gattClients.containsKey(address)) return
        try {
            val gatt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
            } else {
                device.connectGatt(context, false, gattCallback)
            }
            if (gatt != null) {
                gattClients[address] = gatt
            }
        } catch (_: Exception) {
        }
    }

    @SuppressLint("MissingPermission")
    private fun closeGattClient(address: String) {
        gattClients.remove(address)?.let { gatt ->
            try {
                gatt.disconnect()
                gatt.close()
            } catch (_: Exception) {
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun openPersistentRfcommLink(device: BluetoothDevice) {
        val address = device.address
        if (rfcommSockets.containsKey(address)) return
        try {
            val socket = device.createRfcommSocketToServiceRecord(VIVA_RFCOMM_UUID)
            socket.connect()
            rfcommSockets[address] = socket
            aclConnectedAddresses.add(address)
            rfcommJobs[address] = scope.launch {
                try {
                    val buffer = ByteArray(256)
                    val input = socket.inputStream
                    while (isActive) {
                        val read = input.read(buffer)
                        if (read == -1) break
                    }
                } catch (_: IOException) {
                } finally {
                    closeRfcommSocket(address)
                    if (!isAddressConnected(address)) {
                        handleTransportDisconnected(device, "Companion RFCOMM link closed")
                    }
                }
            }
        } catch (_: Exception) {
            // Peer may not run VIVA RFCOMM service (e.g. standard headset/watch); HFP/BLE handles it
        }
    }

    private fun closeRfcommSocket(address: String) {
        rfcommJobs.remove(address)?.cancel()
        rfcommSockets.remove(address)?.let { socket ->
            try {
                socket.close()
            } catch (_: Exception) {
            }
        }
    }

    private fun startRssiPollingIfNeeded() {
        if (rssiPollJob?.isActive == true) return
        rssiPollJob = scope.launch {
            while (isActive && gattClients.isNotEmpty()) {
                delay(6_000L)
                if (!hasScanAndConnectPermissions()) break
                gattClients.values.forEach { gatt ->
                    try {
                        @SuppressLint("MissingPermission")
                        gatt.readRemoteRssi()
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun handleIncomingVivaSocket(socket: BluetoothSocket) {
        try {
            val input = socket.inputStream.bufferedReader()
            val output = socket.outputStream.bufferedWriter()
            val incomingLine = input.readLine() ?: return
            if (qrSecurityManager.verifyIncomingHandshakeToken(incomingLine.trim())) {
                output.write("VIVA_ACK_OK\n")
                output.flush()
                val remote = socket.remoteDevice
                scope.launch {
                    persistDevice(remote, qrVerified = true, connectedNow = true)
                    repository.recordConnectionEvent(
                        deviceAddress = remote.address,
                        deviceName = safeDeviceName(remote),
                        eventType = "Paired",
                        detail = "QR token verified over Bluetooth"
                    )
                    postBanner("QR session verified with ${safeDeviceName(remote)}")
                    refreshDevices()
                }
            } else {
                output.write("VIVA_ERR_TOKEN\n")
                output.flush()
            }
        } catch (_: Exception) {
        } finally {
            try {
                socket.close()
            } catch (_: Exception) {
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun tryVivaQrHandshake(device: BluetoothDevice, token: String): Boolean {
        return try {
            val socket = device.createRfcommSocketToServiceRecord(VIVA_RFCOMM_UUID)
            socket.connect()
            val writer = socket.outputStream.bufferedWriter()
            val reader = socket.inputStream.bufferedReader()
            writer.write("$token\n")
            writer.flush()
            val ack = reader.readLine()
            socket.close()
            ack == "VIVA_ACK_OK"
        } catch (_: Exception) {
            false
        }
    }

    private fun tryConnectProfile(proxy: BluetoothProfile?, device: BluetoothDevice): Boolean {
        if (proxy == null) return false
        return try {
            val connectMethod = proxy.javaClass.getMethod("connect", BluetoothDevice::class.java)
            connectMethod.invoke(proxy, device) as? Boolean ?: false
        } catch (_: Exception) {
            false
        }
    }

    private fun tryDisconnectProfile(proxy: BluetoothProfile?, device: BluetoothDevice): Boolean {
        if (proxy == null) return false
        return try {
            val method = proxy.javaClass.getMethod("disconnect", BluetoothDevice::class.java)
            method.invoke(proxy, device) as? Boolean ?: false
        } catch (_: Exception) {
            false
        }
    }

    private fun isAddressConnected(address: String): Boolean {
        return hfpConnectedAddresses.contains(address) ||
            a2dpConnectedAddresses.contains(address) ||
            bleConnectedAddresses.contains(address) ||
            aclConnectedAddresses.contains(address) ||
            rfcommSockets.containsKey(address)
    }

    private fun clearAllLiveTransports() {
        aclConnectedAddresses.clear()
        hfpConnectedAddresses.clear()
        a2dpConnectedAddresses.clear()
        bleConnectedAddresses.clear()
        gattClients.keys.toList().forEach { closeGattClient(it) }
        rfcommSockets.keys.toList().forEach { closeRfcommSocket(it) }
        rssiPollJob?.cancel()
    }

    @SuppressLint("MissingPermission")
    private suspend fun persistDevice(
        device: BluetoothDevice,
        qrVerified: Boolean,
        connectedNow: Boolean,
        overrideName: String? = null
    ) {
        val existing = repository.getDevice(device.address)
        val name = overrideName?.takeIf { it.isNotBlank() } ?: safeDeviceName(device)
        val battery = readBatteryLevel(device) ?: liveBatteryMap[device.address] ?: existing?.lastBatteryLevel
        val rssi = liveRssiMap[device.address] ?: existing?.lastRssi
        repository.upsertDevice(
            DeviceEntity(
                address = device.address,
                originalName = name,
                customAlias = existing?.customAlias,
                deviceType = classifyDeviceType(device),
                transportType = classifyTransport(device),
                isTrustedAutoReconnect = existing?.isTrustedAutoReconnect ?: true,
                supportsHfp = supportsHfp(device) || (existing?.supportsHfp == true),
                lastConnectedAt = if (connectedNow) System.currentTimeMillis() else existing?.lastConnectedAt,
                lastRssi = rssi,
                lastBatteryLevel = battery,
                isQrVerified = qrVerified || (existing?.isQrVerified == true)
            )
        )
    }

    @SuppressLint("MissingPermission")
    private fun buildDeviceUi(
        device: BluetoothDevice,
        savedEntity: DeviceEntity? = null,
        rssiOverride: Int? = null
    ): BluetoothDeviceUi {
        val address = device.address
        val isHfp = hfpConnectedAddresses.contains(address)
        val isBle = bleConnectedAddresses.contains(address)
        val isConn = isAddressConnected(address)
        val battery = if (isConn) {
            liveBatteryMap[address] ?: readBatteryLevel(device)
        } else {
            savedEntity?.lastBatteryLevel
        }
        val rssi = rssiOverride ?: liveRssiMap[address] ?: savedEntity?.lastRssi

        return BluetoothDeviceUi(
            address = address,
            originalName = safeDeviceName(device),
            customAlias = savedEntity?.customAlias,
            deviceType = savedEntity?.deviceType ?: classifyDeviceType(device),
            transportType = savedEntity?.transportType ?: classifyTransport(device),
            isBonded = device.bondState == BluetoothDevice.BOND_BONDED,
            isBonding = device.bondState == BluetoothDevice.BOND_BONDING,
            isConnected = isConn,
            isHfpConnected = isHfp,
            isBleConnected = isBle,
            supportsHfp = supportsHfp(device) || (savedEntity?.supportsHfp == true),
            rssiDbm = rssi,
            batteryLevel = battery,
            lastConnectedAt = savedEntity?.lastConnectedAt,
            isTrustedAutoReconnect = savedEntity?.isTrustedAutoReconnect ?: true,
            isQrVerified = savedEntity?.isQrVerified ?: false
        )
    }

    @SuppressLint("MissingPermission")
    private fun safeDeviceName(device: BluetoothDevice): String {
        return try {
            device.name?.takeIf { it.isNotBlank() } ?: "Device ${device.address.takeLast(5)}"
        } catch (_: SecurityException) {
            "Device ${device.address.takeLast(5)}"
        }
    }

    @SuppressLint("MissingPermission")
    private fun classifyDeviceType(device: BluetoothDevice): String {
        val btClass = try {
            device.bluetoothClass
        } catch (_: SecurityException) {
            null
        }
        return when (btClass?.majorDeviceClass) {
            BluetoothClass.Device.Major.WEARABLE -> "Smartwatch"
            BluetoothClass.Device.Major.AUDIO_VIDEO -> {
                if (btClass.deviceClass == BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO) "Car Audio"
                else "Audio / Headset"
            }
            BluetoothClass.Device.Major.PHONE -> "Smartphone"
            BluetoothClass.Device.Major.COMPUTER -> "Computer"
            else -> if (device.type == BluetoothDevice.DEVICE_TYPE_LE) "BLE Companion" else "Bluetooth Device"
        }
    }

    @SuppressLint("MissingPermission")
    private fun classifyTransport(device: BluetoothDevice): String {
        return when (device.type) {
            BluetoothDevice.DEVICE_TYPE_LE -> "BLE"
            BluetoothDevice.DEVICE_TYPE_DUAL -> "Dual (Classic + BLE)"
            else -> "Classic"
        }
    }

    @SuppressLint("MissingPermission")
    private fun supportsHfp(device: BluetoothDevice): Boolean {
        return try {
            val uuids: Array<ParcelUuid> = device.uuids ?: return false
            uuids.any { uuid ->
                val str = uuid.uuid.toString().lowercase()
                str.startsWith("0000111e") || str.startsWith("0000111f") || str.startsWith("00001108")
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun readBatteryLevel(device: BluetoothDevice): Int? {
        return try {
            val method = device.javaClass.getMethod("getBatteryLevel")
            val level = method.invoke(device) as? Int ?: -1
            if (level in 0..100) level else null
        } catch (_: Exception) {
            null
        }
    }

    private fun bindProfileProxies() {
        if (adapter == null || !adapter.isEnabled || !hasScanAndConnectPermissions()) return
        try {
            if (headsetProxy == null) {
                adapter.getProfileProxy(context, profileListener, BluetoothProfile.HEADSET)
            }
            if (a2dpProxy == null) {
                adapter.getProfileProxy(context, profileListener, BluetoothProfile.A2DP)
            }
        } catch (_: Exception) {
        }
    }

    private fun updateForegroundServiceStatus(active: BluetoothDeviceUi?) {
        val serviceIntent = Intent(context, VivaBluetoothService::class.java)
        val btOn = adapter?.isEnabled == true && hasScanAndConnectPermissions()
        val reconnecting = _state.value.reconnectAttempt > 0

        if (btOn && (active != null || reconnecting)) {
            val statusText = when {
                active != null -> "Connected to ${active.displayName}"
                reconnecting -> "Reconnecting to companion device (attempt ${_state.value.reconnectAttempt})..."
                else -> "Monitoring Bluetooth companion link"
            }
            serviceIntent.putExtra(VivaBluetoothService.EXTRA_STATUS_TEXT, statusText)
            try {
                ContextCompat.startForegroundService(context, serviceIntent)
            } catch (_: Exception) {
            }
        } else if (!btOn || (!reconnecting && active == null)) {
            try {
                context.stopService(serviceIntent)
            } catch (_: Exception) {
            }
        }
    }

    private fun postBanner(message: String, isError: Boolean = false) {
        _state.update { it.copy(statusBanner = BluetoothEventBanner(message, isError)) }
    }

    fun clearBanner() {
        _state.update { it.copy(statusBanner = null) }
    }

    @Suppress("DEPRECATION")
    private fun getParcelableDevice(intent: Intent): BluetoothDevice? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }
    }

    fun release() {
        stopQrServerSession()
        autoReconnectJob?.cancel()
        activeConnectJob?.cancel()
        clearAllLiveTransports()
        if (receiverRegistered) {
            try {
                context.unregisterReceiver(btReceiver)
            } catch (_: Exception) {
            }
            receiverRegistered = false
        }
        headsetProxy?.let { adapter?.closeProfileProxy(BluetoothProfile.HEADSET, it) }
        a2dpProxy?.let { adapter?.closeProfileProxy(BluetoothProfile.A2DP, it) }
    }

    companion object {
        private const val CONNECTION_TIMEOUT_MS = 12_000L
        val VIVA_RFCOMM_UUID: UUID = UUID.fromString("8a2b1c40-9c74-4e3f-9d1a-5c78f2e109b4")
        val BATTERY_SERVICE_UUID: UUID = UUID.fromString("0000180F-0000-1000-8000-00805f9b34fb")
        val BATTERY_LEVEL_CHAR_UUID: UUID = UUID.fromString("00002A19-0000-1000-8000-00805f9b34fb")
    }
}
