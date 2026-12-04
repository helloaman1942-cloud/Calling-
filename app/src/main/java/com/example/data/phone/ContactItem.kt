package com.example.data.phone

data class ContactItem(
    val id: String,
    val name: String,
    val phoneNumber: String,
    val normalizedNumber: String,
    val photoUri: String? = null,
    val initials: String,
    val isFavorite: Boolean,
    val systemStarred: Boolean
)
