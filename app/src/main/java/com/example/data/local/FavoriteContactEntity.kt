package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "favorite_contacts")
data class FavoriteContactEntity(
    @PrimaryKey val contactKey: String,
    val displayName: String,
    val phoneNumber: String,
    val addedAt: Long = System.currentTimeMillis()
)
