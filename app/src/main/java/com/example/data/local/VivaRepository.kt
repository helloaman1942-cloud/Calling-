package com.example.data.local

import android.net.Uri
import com.example.data.phone.CallLogEntry
import com.example.data.phone.ContactItem
import com.example.data.phone.ContactsCallLogRepository
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.Flow

class VivaRepository(
    private val vivaDao: VivaDao,
    private val appPreferences: AppPreferences,
    private val contactsCallLogRepo: ContactsCallLogRepository
) {
    val rememberedDevices: Flow<List<DeviceEntity>> = vivaDao.observeDevices()
    val savedContacts: Flow<List<SavedContactEntity>> = vivaDao.observeSavedContacts()
    val connectionHistory: Flow<List<ConnectionHistoryEntity>> = vivaDao.observeConnectionHistory()
    val settings: Flow<VivaSettings> = appPreferences.settingsFlow

    suspend fun getDevice(address: String): DeviceEntity? = vivaDao.getDevice(address)

    suspend fun upsertDevice(device: DeviceEntity) = vivaDao.upsertDevice(device)

    suspend fun renameDevice(address: String, alias: String?) =
        vivaDao.renameDevice(address, alias?.trim()?.ifBlank { null })

    suspend fun setTrustedAutoReconnect(address: String, trusted: Boolean) =
        vivaDao.setTrustedAutoReconnect(address, trusted)

    suspend fun deleteDevice(address: String) = vivaDao.deleteDevice(address)

    suspend fun savePersonalizedContact(contact: ContactItem, favorite: Boolean = false) {
        val existing = vivaDao.getSavedContact(contact.id)
        vivaDao.upsertSavedContact(
            SavedContactEntity(
                contactKey = contact.id,
                displayName = contact.name,
                phoneNumber = contact.phoneNumber,
                photoUri = contact.photoUri ?: existing?.photoUri,
                isFavorite = existing?.isFavorite ?: favorite
            )
        )
    }

    suspend fun setSavedContactFavorite(contactKey: String, isFavorite: Boolean) =
        vivaDao.setSavedContactFavorite(contactKey, isFavorite)

    suspend fun removeSavedContact(contactKey: String) =
        vivaDao.deleteSavedContact(contactKey)

    suspend fun loadPickedContact(uri: Uri): ContactItem? =
        contactsCallLogRepo.loadPickedContact(uri)

    suspend fun recordConnectionEvent(
        deviceAddress: String,
        deviceName: String,
        eventType: String,
        detail: String,
        rssiDbm: Int? = null
    ) {
        vivaDao.insertConnectionEvent(
            ConnectionHistoryEntity(
                deviceAddress = deviceAddress,
                deviceName = deviceName,
                eventType = eventType,
                detail = detail,
                rssiDbm = rssiDbm
            )
        )
    }

    suspend fun clearConnectionHistory() = vivaDao.clearConnectionHistory()

    suspend fun loadContacts(localFavoriteKeys: Set<String>): List<ContactItem> =
        contactsCallLogRepo.loadContacts(localFavoriteKeys)

    suspend fun loadCallLogs(): List<CallLogEntry> =
        contactsCallLogRepo.loadCallLogs()

    fun lookupContactName(phoneNumber: String): String? =
        contactsCallLogRepo.lookupContactName(phoneNumber)

    fun hasContactsPermission(): Boolean = contactsCallLogRepo.hasContactsPermission()
    fun hasCallLogPermission(): Boolean = contactsCallLogRepo.hasCallLogPermission()

    suspend fun setThemeMode(mode: AppThemeMode) = appPreferences.setThemeMode(mode)
    suspend fun setAutoReconnect(enabled: Boolean) = appPreferences.setAutoReconnect(enabled)
    suspend fun setNotifyOnDisconnect(enabled: Boolean) = appPreferences.setNotifyOnDisconnect(enabled)
    suspend fun setNotifyOnReconnect(enabled: Boolean) = appPreferences.setNotifyOnReconnect(enabled)
    suspend fun setFindPhoneFlashlight(enabled: Boolean) = appPreferences.setFindPhoneFlashlight(enabled)
    suspend fun setFindPhoneVibrate(enabled: Boolean) = appPreferences.setFindPhoneVibrate(enabled)
}
