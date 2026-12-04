package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.VivaApplication
import com.example.bluetooth.ActiveQrSession
import com.example.bluetooth.BluetoothManagerState
import com.example.bluetooth.QrPairingPayload
import com.example.bluetooth.QrValidationResult
import com.example.data.local.ConnectionHistoryEntity
import com.example.data.local.DeviceEntity
import com.example.data.local.SavedContactEntity
import com.example.data.local.VivaSettings
import com.example.data.phone.CallLogEntry
import com.example.data.phone.CallRecordType
import com.example.data.phone.ContactItem
import com.example.telecom.FindPhoneState
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ContactsFilter { ALL, FAVORITES }
enum class RecentsFilter(val label: String) {
    ALL("All"),
    INCOMING("Incoming"),
    OUTGOING("Outgoing"),
    MISSED("Missed")
}

data class ContactsUiState(
    val hasPermission: Boolean = false,
    val isLoading: Boolean = false,
    val query: String = "",
    val filter: ContactsFilter = ContactsFilter.ALL,
    val allPhoneContacts: List<ContactItem> = emptyList(),
    val filteredPhoneContacts: List<ContactItem> = emptyList()
)

data class RecentsUiState(
    val hasPermission: Boolean = false,
    val isLoading: Boolean = false,
    val filter: RecentsFilter = RecentsFilter.ALL,
    val allEntries: List<CallLogEntry> = emptyList(),
    val filteredEntries: List<CallLogEntry> = emptyList()
)

data class QrPairingUiState(
    val activeSession: ActiveQrSession? = null,
    val remainingSeconds: Long = 0L,
    val pendingConfirmation: QrPairingPayload? = null,
    val scanError: String? = null,
    val scanSuccessMessage: String? = null
)

class VivaViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as VivaApplication).container
    private val repository = container.repository
    val bluetoothManager = container.bluetoothManager
    val phoneCallDispatcher = container.phoneCallDispatcher
    val findPhoneController = container.findPhoneController
    val qrSecurityManager = container.qrSecurityManager

    val bluetoothState: StateFlow<BluetoothManagerState> = bluetoothManager.state
    val callFeedback: StateFlow<String?> = phoneCallDispatcher.feedback
    val findPhoneState: StateFlow<FindPhoneState> = findPhoneController.state

    val settings: StateFlow<VivaSettings> = repository.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = VivaSettings()
    )

    val rememberedDevices: StateFlow<List<DeviceEntity>> = repository.rememberedDevices.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val savedContacts: StateFlow<List<SavedContactEntity>> = repository.savedContacts.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val connectionHistory: StateFlow<List<ConnectionHistoryEntity>> = repository.connectionHistory.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _contactsState = MutableStateFlow(ContactsUiState())
    val contactsState: StateFlow<ContactsUiState> = _contactsState.asStateFlow()

    private val _recentsState = MutableStateFlow(RecentsUiState())
    val recentsState: StateFlow<RecentsUiState> = _recentsState.asStateFlow()

    private val _dialerNumber = MutableStateFlow("")
    val dialerNumber: StateFlow<String> = _dialerNumber.asStateFlow()

    private val _dialerMatchedName = MutableStateFlow<String?>(null)
    val dialerMatchedName: StateFlow<String?> = _dialerMatchedName.asStateFlow()

    private val _qrState = MutableStateFlow(QrPairingUiState())
    val qrState: StateFlow<QrPairingUiState> = _qrState.asStateFlow()

    init {
        refreshPermissionsAndData()
        viewModelScope.launch {
            repository.savedContacts.collect {
                if (repository.hasContactsPermission()) {
                    loadContacts()
                }
            }
        }
        viewModelScope.launch {
            while (true) {
                delay(1000L)
                val session = _qrState.value.activeSession
                if (session != null) {
                    val rem = ((session.payload.expiresAt - System.currentTimeMillis()) / 1000L)
                        .coerceAtLeast(0L)
                    _qrState.update { it.copy(remainingSeconds = rem) }
                    if (rem == 0L) {
                        bluetoothManager.stopQrServerSession()
                    }
                }
            }
        }
    }

    fun refreshPermissionsAndData() {
        bluetoothManager.updatePermissionState()
        loadContacts()
        loadCallLogs()
    }

    fun loadContacts() {
        val hasPerm = repository.hasContactsPermission()
        if (!hasPerm) {
            _contactsState.update {
                it.copy(hasPermission = false, allPhoneContacts = emptyList(), filteredPhoneContacts = emptyList())
            }
            return
        }
        viewModelScope.launch {
            _contactsState.update { it.copy(hasPermission = true, isLoading = true) }
            val localFavKeys = repository.savedContacts.first()
                .filter { it.isFavorite }
                .map { it.contactKey }
                .toSet()
            val list = repository.loadContacts(localFavKeys)
            _contactsState.update { state ->
                state.copy(
                    hasPermission = true,
                    isLoading = false,
                    allPhoneContacts = list,
                    filteredPhoneContacts = filterContacts(list, state.query, state.filter)
                )
            }
        }
    }

    fun updateContactQuery(query: String) {
        _contactsState.update { state ->
            state.copy(
                query = query,
                filteredPhoneContacts = filterContacts(state.allPhoneContacts, query, state.filter)
            )
        }
    }

    fun setContactsFilter(filter: ContactsFilter) {
        _contactsState.update { state ->
            state.copy(
                filter = filter,
                filteredPhoneContacts = filterContacts(state.allPhoneContacts, state.query, filter)
            )
        }
    }

    fun savePersonalizedContact(contact: ContactItem, favorite: Boolean = false) {
        viewModelScope.launch {
            repository.savePersonalizedContact(contact, favorite)
        }
    }

    fun addPickedContactFromUri(uri: Uri) {
        viewModelScope.launch {
            val picked = repository.loadPickedContact(uri)
            if (picked != null) {
                repository.savePersonalizedContact(picked, favorite = true)
            }
        }
    }

    fun toggleSavedContactFavorite(contactKey: String, currentlyFavorite: Boolean) {
        viewModelScope.launch {
            repository.setSavedContactFavorite(contactKey, !currentlyFavorite)
        }
    }

    fun removeSavedContact(contactKey: String) {
        viewModelScope.launch {
            repository.removeSavedContact(contactKey)
        }
    }

    private fun filterContacts(
        list: List<ContactItem>,
        query: String,
        filter: ContactsFilter
    ): List<ContactItem> {
        val q = query.trim().lowercase()
        return list.filter { contact ->
            val matchesFilter = filter == ContactsFilter.ALL || contact.isFavorite
            val matchesQuery = q.isEmpty() ||
                contact.name.lowercase().contains(q) ||
                contact.phoneNumber.contains(q)
            matchesFilter && matchesQuery
        }
    }

    fun loadCallLogs() {
        val hasPerm = repository.hasCallLogPermission()
        if (!hasPerm) {
            _recentsState.update { it.copy(hasPermission = false, allEntries = emptyList(), filteredEntries = emptyList()) }
            return
        }
        viewModelScope.launch {
            _recentsState.update { it.copy(hasPermission = true, isLoading = true) }
            val entries = repository.loadCallLogs()
            _recentsState.update { state ->
                state.copy(
                    hasPermission = true,
                    isLoading = false,
                    allEntries = entries,
                    filteredEntries = filterRecents(entries, state.filter)
                )
            }
        }
    }

    fun setRecentsFilter(filter: RecentsFilter) {
        _recentsState.update { state ->
            state.copy(
                filter = filter,
                filteredEntries = filterRecents(state.allEntries, filter)
            )
        }
    }

    private fun filterRecents(list: List<CallLogEntry>, filter: RecentsFilter): List<CallLogEntry> {
        return when (filter) {
            RecentsFilter.ALL -> list
            RecentsFilter.INCOMING -> list.filter { it.type == CallRecordType.INCOMING }
            RecentsFilter.OUTGOING -> list.filter { it.type == CallRecordType.OUTGOING }
            RecentsFilter.MISSED -> list.filter { it.type == CallRecordType.MISSED || it.type == CallRecordType.REJECTED }
        }
    }

    // Dialer actions (always routed through connected phone)
    fun appendDialerDigit(digit: String) {
        val updated = _dialerNumber.value + digit
        _dialerNumber.value = updated
        lookupDialerMatch(updated)
    }

    fun deleteLastDialerDigit() {
        val updated = _dialerNumber.value.dropLast(1)
        _dialerNumber.value = updated
        lookupDialerMatch(updated)
    }

    fun clearDialerNumber() {
        _dialerNumber.value = ""
        _dialerMatchedName.value = null
    }

    private fun lookupDialerMatch(number: String) {
        if (number.length < 3) {
            _dialerMatchedName.value = null
            return
        }
        val clean = number.filter { it.isDigit() }
        val savedMatch = savedContacts.value.firstOrNull {
            it.phoneNumber.filter { ch -> ch.isDigit() }.endsWith(clean)
        }?.displayName
        val phoneMatch = _contactsState.value.allPhoneContacts.firstOrNull { contact ->
            val contactDigits = contact.normalizedNumber.filter { it.isDigit() }
            contactDigits.endsWith(clean) || contactDigits.contains(clean)
        }?.name ?: repository.lookupContactName(number)
        _dialerMatchedName.value = savedMatch ?: phoneMatch
    }

    fun dialThroughPhone(number: String) {
        val isConnected = bluetoothState.value.activeDevice != null
        phoneCallDispatcher.dialThroughPhone(number, isBluetoothConnected = isConnected)
    }

    fun clearCallFeedback() = phoneCallDispatcher.clearFeedback()

    // Bluetooth connection actions
    fun manualReconnect() = bluetoothManager.manualReconnect()
    fun refreshLiveSignal() = bluetoothManager.refreshLiveSignal()
    fun clearConnectionHistory() {
        viewModelScope.launch { repository.clearConnectionHistory() }
    }

    // Find My Device controls
    fun toggleFindMyPhone() {
        if (findPhoneState.value.isRinging) {
            findPhoneController.stopAlarm()
        } else {
            val s = settings.value
            findPhoneController.startAlarm(
                blinkFlashlight = s.findPhoneFlashlight,
                vibrate = s.findPhoneVibrate
            )
        }
    }

    fun stopFindMyPhone() = findPhoneController.stopAlarm()

    // QR Pairing controls
    fun generateMyQrCode() {
        val (localName, localAddr) = bluetoothManager.getLocalDeviceInfo()
        val session = qrSecurityManager.createNewQrSession(localName, localAddr)
        bluetoothManager.startQrServerSession()
        val rem = ((session.payload.expiresAt - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
        _qrState.update {
            it.copy(
                activeSession = session,
                remainingSeconds = rem,
                scanError = null
            )
        }
    }

    fun onQrCodeScanned(rawValue: String) {
        when (val result = qrSecurityManager.validateScannedQr(rawValue)) {
            is QrValidationResult.Valid -> {
                _qrState.update {
                    it.copy(
                        pendingConfirmation = result.payload,
                        scanError = null
                    )
                }
            }
            is QrValidationResult.Expired -> {
                _qrState.update {
                    it.copy(
                        pendingConfirmation = null,
                        scanError = "QR code from ${result.deviceName} has expired. Ask the other device to regenerate."
                    )
                }
            }
            is QrValidationResult.Invalid -> {
                _qrState.update {
                    it.copy(
                        pendingConfirmation = null,
                        scanError = result.reason
                    )
                }
            }
        }
    }

    fun confirmScannedQrPairing() {
        val payload = _qrState.value.pendingConfirmation ?: return
        _qrState.update {
            it.copy(
                pendingConfirmation = null,
                scanSuccessMessage = "Verified ${payload.deviceName} (${payload.verifyCode}). Starting Bluetooth pairing..."
            )
        }
        bluetoothManager.completeQrPairingConfirmation(payload)
    }

    fun dismissScannedQrConfirmation() {
        _qrState.update { it.copy(pendingConfirmation = null) }
    }

    fun clearQrMessages() {
        _qrState.update { it.copy(scanError = null, scanSuccessMessage = null) }
    }

    // Settings updates
    fun setThemeMode(mode: AppThemeMode) = viewModelScope.launch { repository.setThemeMode(mode) }
    fun setAutoReconnect(enabled: Boolean) = viewModelScope.launch { repository.setAutoReconnect(enabled) }
    fun setNotifyOnDisconnect(enabled: Boolean) = viewModelScope.launch { repository.setNotifyOnDisconnect(enabled) }
    fun setNotifyOnReconnect(enabled: Boolean) = viewModelScope.launch { repository.setNotifyOnReconnect(enabled) }
    fun setFindPhoneFlashlight(enabled: Boolean) = viewModelScope.launch { repository.setFindPhoneFlashlight(enabled) }
    fun setFindPhoneVibrate(enabled: Boolean) = viewModelScope.launch { repository.setFindPhoneVibrate(enabled) }

    override fun onCleared() {
        super.onCleared()
        bluetoothManager.stopDiscovery()
        bluetoothManager.stopQrServerSession()
    }
}
