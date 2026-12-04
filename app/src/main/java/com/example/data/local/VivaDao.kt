package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface VivaDao {
    @Query("SELECT * FROM remembered_devices ORDER BY COALESCE(lastConnectedAt, 0) DESC, originalName ASC")
    fun observeDevices(): Flow<List<DeviceEntity>>

    @Query("SELECT * FROM remembered_devices WHERE address = :address LIMIT 1")
    suspend fun getDevice(address: String): DeviceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDevice(device: DeviceEntity)

    @Query("UPDATE remembered_devices SET customAlias = :alias WHERE address = :address")
    suspend fun renameDevice(address: String, alias: String?)

    @Query("UPDATE remembered_devices SET isTrustedAutoReconnect = :trusted WHERE address = :address")
    suspend fun setTrustedAutoReconnect(address: String, trusted: Boolean)

    @Query("DELETE FROM remembered_devices WHERE address = :address")
    suspend fun deleteDevice(address: String)

    @Query("SELECT * FROM saved_contacts ORDER BY isFavorite DESC, displayName ASC")
    fun observeSavedContacts(): Flow<List<SavedContactEntity>>

    @Query("SELECT * FROM saved_contacts WHERE contactKey = :contactKey LIMIT 1")
    suspend fun getSavedContact(contactKey: String): SavedContactEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSavedContact(contact: SavedContactEntity)

    @Query("UPDATE saved_contacts SET isFavorite = :isFavorite WHERE contactKey = :contactKey")
    suspend fun setSavedContactFavorite(contactKey: String, isFavorite: Boolean)

    @Query("DELETE FROM saved_contacts WHERE contactKey = :contactKey")
    suspend fun deleteSavedContact(contactKey: String)

    @Query("SELECT * FROM connection_history ORDER BY timestamp DESC LIMIT :limit")
    fun observeConnectionHistory(limit: Int = 25): Flow<List<ConnectionHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertConnectionEvent(event: ConnectionHistoryEntity)

    @Query("DELETE FROM connection_history")
    suspend fun clearConnectionHistory()
}
