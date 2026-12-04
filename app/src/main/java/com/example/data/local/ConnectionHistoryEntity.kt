package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "connection_history")
data class ConnectionHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val deviceAddress: String,
    val deviceName: String,
    val eventType: String,
    val detail: String,
    val rssiDbm: Int? = null,
    val timestamp: Long = System.currentTimeMillis()
)
