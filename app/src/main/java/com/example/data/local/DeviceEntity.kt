package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "remembered_devices")
data class DeviceEntity(
    @PrimaryKey val address: String,
    val originalName: String,
    val customAlias: String? = null,
    val deviceType: String = "Bluetooth Device",
    val transportType: String = "CLASSIC",
    val isTrustedAutoReconnect: Boolean = true,
    val supportsHfp: Boolean = false,
    val lastConnectedAt: Long? = null,
    val lastRssi: Int? = null,
    val lastBatteryLevel: Int? = null,
    val isQrVerified: Boolean = false
) {
    val displayName: String
        get() = customAlias?.takeIf { it.isNotBlank() } ?: originalName
}
