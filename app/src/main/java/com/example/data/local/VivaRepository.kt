package com.example.data.local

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
    val favorites: Flow<List<FavoriteContactEntity>> = vivaDao.observeFavorites()
    val settings: Flow<VivaSettings> = appPreferences.settingsFlow

    suspend fun getDevice(address: String): DeviceEntity? = vivaDao.getDevice(address)

    suspend fun upsertDevice(device: DeviceEntity) = vivaDao.upsertDevice(device)

    suspend fun renameDevice(address: String, alias: String?) =
        vivaDao.renameDevice(address, alias?.trim()?.ifBlank { null })

    suspend fun setTrustedAutoReconnect(address: String, trusted: Boolean) =
        vivaDao.setTrustedAutoReconnect(address, trusted)

    suspend fun deleteDevice(address: String) = vivaDao.deleteDevice(address)

    suspend fun toggleFavorite(contact: ContactItem) {
        if (contact.isFavorite && !contact.systemStarred) {
            vivaDao.removeFavorite(contact.id)
        } else if (!contact.isFavorite) {
            vivaDao.addFavorite(
                FavoriteContactEntity(
                    contactKey = contact.id,
                    displayName = contact.name,
                    phoneNumber = contact.phoneNumber
                )
            )
        }
    }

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
