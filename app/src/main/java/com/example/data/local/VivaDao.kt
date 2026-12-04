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

    @Query("SELECT * FROM favorite_contacts ORDER BY displayName ASC")
    fun observeFavorites(): Flow<List<FavoriteContactEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addFavorite(favorite: FavoriteContactEntity)

    @Query("DELETE FROM favorite_contacts WHERE contactKey = :contactKey")
    suspend fun removeFavorite(contactKey: String)
}
