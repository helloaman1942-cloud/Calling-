package com.example.bluetooth

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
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
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.UUID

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
    private var receiverRegistered = false
    private var autoReconnectJob: Job? = null
    private var rfcommServerJob: Job? = null
    private var serverSocket: BluetoothServerSocket? = null

    private val discoveredMap = LinkedHashMap<String, BluetoothDeviceUi>()
    private val liveRssiMap = mutableMapOf<String, Int>()
    private val liveBatteryMap = mutableMapOf<String, Int>()
    private val connectedAddresses = mutableSetOf<String>()
    private val hfpConnectedAddresses = mutableSetOf<String>()

    private val _state = MutableStateFlow(
        BluetoothManagerState(
            isBluetoothSupported = adapter != null,
            isBluetoothEnabled = adapter?.isEnabled == true
        )
    )
    val state: StateFlow<BluetoothManagerState> = _state.asStateFlow()

    private val profileListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile?) {
            if (profile == BluetoothProfile.HEADSET && proxy is BluetoothHeadset) {
                headsetProxy = proxy
                refreshDevices()
            }
        }

        override fun onServiceDisconnected(profile: Int) {
            if (profile == BluetoothProfile.HEADSET) {
                headsetProxy = null
                hfpConnectedAddresses.clear()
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
                        bindHeadsetProxy()
                        refreshDevices()
                        scheduleAutoReconnect()
                    } else {
                        connectedAddresses.clear()
                        hfpConnectedAddresses.clear()
                        _state.update {
                            it.copy(
                                isScanning = false,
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

                    when (bondState) {
                        BluetoothDevice.BOND_BONDED -> {
                            discoveredMap.remove(device.address)
                            _state.update { it.copy(pairingPrompt = null) }
                            val name = safeDeviceName(device)
                            postBanner("Paired with $name")
                            scope.launch {
                                persistDevice(device, qrVerified = false, connectedNow = false)
                                refreshDevices()
                                if (supportsHfp(device)) {
                                    connectDevice(device.address)
                                }
                            }
                        }

                        BluetoothDevice.BOND_NONE -> {
                            _state.update { it.copy(pairingPrompt = null) }
                            if (prevState == BluetoothDevice.BOND_BONDING) {
                                postBanner("Pairing cancelled or failed for ${safeDeviceName(device)}.", isError = true)
                            }
                            refreshDevices()
                        }

                        BluetoothDevice.BOND_BONDING -> {
                            postBanner("Pairing with ${safeDeviceName(device)}...")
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
                    handleConnectionChange(device, newState == BluetoothProfile.STATE_CONNECTED, isHfp = true, wasConnected = prevState == BluetoothProfile.STATE_CONNECTED)
                }

                BluetoothDevice.ACTION_ACL_CONNECTED -> {
                    val device = getParcelableDevice(intent) ?: return
                    handleConnectionChange(device, isConnected = true, isHfp = false, wasConnected = false)
                }

                BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                    val device = getParcelableDevice(intent) ?: return
                    handleConnectionChange(device, isConnected = false, isHfp = false, wasConnected = true)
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
        bindHeadsetProxy()
        refreshDevices()
        scheduleAutoReconnect()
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
            bindHeadsetProxy()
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
                val cancelMethod = device.javaClass.getMethod("cancelBondProcess")
                cancelMethod.invoke(device)
                postBanner("Pairing rejected.")
                return
            }
            if (!pinText.isNullOrBlank()) {
                device.setPin(pinText.toByteArray(Charsets.UTF_8))
            } else {
                device.setPairingConfirmation(true)
            }
        } catch (_: Exception) {
            // System pairing dialog handles confirmation if hidden API is restricted
        }
    }

    @SuppressLint("MissingPermission")
    fun connectDevice(address: String) {
        if (!hasScanAndConnectPermissions() || adapter == null) {
            postBanner("Bluetooth Connect permission required.", isError = true)
            return
        }
        scope.launch {
            try {
                val device = adapter.getRemoteDevice(address)
                if (device.bondState != BluetoothDevice.BOND_BONDED) {
                    pairDevice(address)
                    return@launch
                }
                _state.update { it.copy(connectionStatus = BluetoothConnectionStatus.CONNECTING) }

                val proxy = headsetProxy
                var invoked = false
                if (proxy != null) {
                    try {
                        val connectMethod = proxy.javaClass.getMethod("connect", BluetoothDevice::class.java)
                        val result = connectMethod.invoke(proxy, device) as? Boolean ?: false
                        invoked = result
                    } catch (_: Exception) {
                        invoked = false
                    }
                }

                if (!invoked) {
                    // Fallback: attempt standard RFCOMM link if VIVA companion or open system BT settings
                    val rfcommOk = tryRfcommConnect(device)
                    if (!rfcommOk) {
                        postBanner(
                            "Android restricted direct HFP profile connect for ${safeDeviceName(device)}. Tap 'Open BT Settings' or connect from your watch/headset.",
                            isError = false
                        )
                    }
                } else {
                    postBanner("Connecting HFP audio to ${safeDeviceName(device)}...")
                }

                delay(1800)
                refreshDevices()
            } catch (e: Exception) {
                postBanner("Connect failed: ${e.message ?: "Device unreachable"}", isError = true)
                refreshDevices()
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun disconnectDevice(address: String) {
        if (!hasScanAndConnectPermissions() || adapter == null) return
        scope.launch {
            try {
                val device = adapter.getRemoteDevice(address)
                val proxy = headsetProxy
                var disconnected = false
                if (proxy != null) {
                    try {
                        val method = proxy.javaClass.getMethod("disconnect", BluetoothDevice::class.java)
                        disconnected = method.invoke(proxy, device) as? Boolean ?: false
                    } catch (_: Exception) {
                        disconnected = false
                    }
                }
                connectedAddresses.remove(address)
                hfpConnectedAddresses.remove(address)
                if (!disconnected) {
                    postBanner("Requested disconnect for ${safeDeviceName(device)}. If OS holds HFP lock, toggle in System Bluetooth settings.")
                } else {
                    postBanner("Disconnected ${safeDeviceName(device)}")
                }
                refreshDevices()
            } catch (e: Exception) {
                postBanner("Disconnect error: ${e.message}", isError = true)
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun forgetDevice(address: String) {
        scope.launch {
            try {
                if (hasScanAndConnectPermissions() && adapter != null) {
                    val device = adapter.getRemoteDevice(address)
                    if (device.bondState == BluetoothDevice.BOND_BONDED) {
                        try {
                            val removeBond = device.javaClass.getMethod("removeBond")
                            removeBond.invoke(device)
                        } catch (_: Exception) {
                            postBanner("Removed from VIVA list. Unpair in Android Bluetooth Settings if system retains bond.")
                        }
                    }
                }
                connectedAddresses.remove(address)
                hfpConnectedAddresses.remove(address)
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
                    "QR verified (${payload.verifyCode}) for ${payload.deviceName}, but device did not advertise its MAC address (restricted on newer Android). Scan Nearby Devices to pair.",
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
                // Attempt VIVA RFCOMM token handshake if peer is running VIVA server, then bond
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
                while (true) {
                    val socket = serverSocket?.accept() ?: break
                    handleIncomingVivaSocket(socket)
                }
            } catch (_: IOException) {
                // Server closed or BT disabled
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

    @SuppressLint("MissingPermission")
    private fun tryRfcommConnect(device: BluetoothDevice): Boolean {
        return try {
            val socket = device.createRfcommSocketToServiceRecord(VIVA_RFCOMM_UUID)
            socket.connect()
            socket.close()
            true
        } catch (_: Exception) {
            false
        }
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
                        isBonded = true,
                        isConnected = false,
                        isHfpConnected = false,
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
                        activeDevice = null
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
            val proxyConnected = try {
                headsetProxy?.connectedDevices.orEmpty().map { it.address }.toSet()
            } catch (_: Exception) {
                emptySet()
            }
            hfpConnectedAddresses.addAll(proxyConnected)

            val pairedUis = bondedSet.map { device ->
                val saved = savedMap[device.address]
                buildDeviceUi(device, savedEntity = saved)
            }.sortedWith(
                compareByDescending<BluetoothDeviceUi> { it.isConnected }
                    .thenByDescending { it.lastConnectedAt ?: 0L }
                    .thenBy { it.displayName.lowercase() }
            )

            val active = pairedUis.firstOrNull { it.isConnected }
            val status = when {
                active != null && active.isHfpConnected -> BluetoothConnectionStatus.CONNECTED
                active != null -> BluetoothConnectionStatus.CONNECTED
                pairedUis.isNotEmpty() -> BluetoothConnectionStatus.BONDED_IDLE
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
                    connectionStatus = status
                )
            }

            updateForegroundServiceStatus(active)
        }
    }

    @SuppressLint("MissingPermission")
    private fun handleConnectionChange(
        device: BluetoothDevice,
        isConnected: Boolean,
        isHfp: Boolean,
        wasConnected: Boolean
    ) {
        val address = device.address
        val name = safeDeviceName(device)
        if (isConnected) {
            val alreadyConnected = connectedAddresses.contains(address)
            connectedAddresses.add(address)
            if (isHfp) hfpConnectedAddresses.add(address)
            val battery = readBatteryLevel(device)
            if (battery != null) liveBatteryMap[address] = battery
            scope.launch {
                persistDevice(device, qrVerified = false, connectedNow = true)
                val settings = repository.settings.first()
                if (!alreadyConnected && settings.notifyOnReconnect) {
                    NotificationHelper.postConnectionAlert(
                        context,
                        "Bluetooth Connected",
                        "$name is connected${if (isHfp) " via HFP calling" else ""}"
                    )
                }
                refreshDevices()
            }
        } else {
            if (isHfp) hfpConnectedAddresses.remove(address)
            if (!isHfp || !hfpConnectedAddresses.contains(address)) {
                connectedAddresses.remove(address)
            }
            scope.launch {
                val settings = repository.settings.first()
                if (wasConnected && settings.notifyOnDisconnect) {
                    NotificationHelper.postConnectionAlert(
                        context,
                        "Bluetooth Disconnected",
                        "$name lost connection"
                    )
                }
                refreshDevices()
                if (settings.autoReconnectEnabled) {
                    scheduleAutoReconnect()
                }
            }
        }
    }

    private fun scheduleAutoReconnect() {
        autoReconnectJob?.cancel()
        autoReconnectJob = scope.launch {
            delay(4000)
            val settings = repository.settings.first()
            if (!settings.autoReconnectEnabled) return@launch
            if (!hasScanAndConnectPermissions() || adapter == null || !adapter.isEnabled) return@launch
            if (connectedAddresses.isNotEmpty() || hfpConnectedAddresses.isNotEmpty()) return@launch

            val trusted = repository.rememberedDevices.first()
                .firstOrNull { it.isTrustedAutoReconnect && it.supportsHfp }
                ?: return@launch

            connectDevice(trusted.address)
        }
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
        val battery = readBatteryLevel(device) ?: existing?.lastBatteryLevel
        val rssi = liveRssiMap[device.address] ?: existing?.lastRssi
        repository.upsertDevice(
            DeviceEntity(
                address = device.address,
                originalName = name,
                customAlias = existing?.customAlias,
                deviceType = classifyDeviceType(device),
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
        val isConn = isHfp || connectedAddresses.contains(address)
        val battery = if (isConn) readBatteryLevel(device) ?: liveBatteryMap[address] else savedEntity?.lastBatteryLevel
        val rssi = rssiOverride ?: liveRssiMap[address] ?: savedEntity?.lastRssi

        return BluetoothDeviceUi(
            address = address,
            originalName = safeDeviceName(device),
            customAlias = savedEntity?.customAlias,
            deviceType = savedEntity?.deviceType ?: classifyDeviceType(device),
            isBonded = device.bondState == BluetoothDevice.BOND_BONDED,
            isBonding = device.bondState == BluetoothDevice.BOND_BONDING,
            isConnected = isConn,
            isHfpConnected = isHfp,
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
            else -> "Bluetooth Device"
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

    private fun bindHeadsetProxy() {
        if (headsetProxy != null || adapter == null || !adapter.isEnabled || !hasScanAndConnectPermissions()) return
        try {
            adapter.getProfileProxy(context, profileListener, BluetoothProfile.HEADSET)
        } catch (_: Exception) {
        }
    }

    private fun updateForegroundServiceStatus(active: BluetoothDeviceUi?) {
        val serviceIntent = Intent(context, VivaBluetoothService::class.java)
        if (active != null && hasScanAndConnectPermissions()) {
            serviceIntent.putExtra(
                VivaBluetoothService.EXTRA_STATUS_TEXT,
                "Connected to ${active.displayName}${if (active.isHfpConnected) " (HFP)" else ""}"
            )
            try {
                ContextCompat.startForegroundService(context, serviceIntent)
            } catch (_: Exception) {
            }
        } else {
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
        if (receiverRegistered) {
            try {
                context.unregisterReceiver(btReceiver)
            } catch (_: Exception) {
            }
            receiverRegistered = false
        }
        headsetProxy?.let { proxy ->
            adapter?.closeProfileProxy(BluetoothProfile.HEADSET, proxy)
        }
    }

    companion object {
        val VIVA_RFCOMM_UUID: UUID = UUID.fromString("8a2b1c40-9c74-4e3f-9d1a-5c78f2e109b4")
    }
}
