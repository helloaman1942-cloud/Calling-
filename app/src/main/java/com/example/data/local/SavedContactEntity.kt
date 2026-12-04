package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "saved_contacts")
data class SavedContactEntity(
    @PrimaryKey val contactKey: String,
    val displayName: String,
    val phoneNumber: String,
    val photoUri: String? = null,
    val isFavorite: Boolean = false,
    val addedAt: Long = System.currentTimeMillis()
)
