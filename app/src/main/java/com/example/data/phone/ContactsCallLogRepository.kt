package com.example.data.phone

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CallLog
import android.provider.ContactsContract
import android.telephony.PhoneNumberUtils
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ContactsCallLogRepository(private val context: Context) {

    fun hasContactsPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasCallLogPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALL_LOG
        ) == PackageManager.PERMISSION_GRANTED
    }

    suspend fun loadContacts(localFavoriteKeys: Set<String>): List<ContactItem> =
        withContext(Dispatchers.IO) {
            if (!hasContactsPermission()) return@withContext emptyList()

            val contactsMap = LinkedHashMap<String, ContactItem>()
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
                ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI,
                ContactsContract.CommonDataKinds.Phone.STARRED
            )

            try {
                context.contentResolver.query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    projection,
                    null,
                    null,
                    "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} ASC"
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                    val nameCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
                    val numberCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
                    val photoCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI)
                    val starredCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.STARRED)

                    while (cursor.moveToNext()) {
                        val contactId = cursor.getString(idCol) ?: continue
                        val rawName = cursor.getString(nameCol)?.trim().orEmpty()
                        val rawNumber = cursor.getString(numberCol)?.trim().orEmpty()
                        if (rawNumber.isBlank()) continue

                        val normalized = PhoneNumberUtils.normalizeNumber(rawNumber) ?: rawNumber
                        val dedupeKey = "$contactId|$normalized"
                        if (contactsMap.containsKey(dedupeKey)) continue

                        val displayName = rawName.ifBlank { rawNumber }
                        val photoUri = cursor.getString(photoCol)
                        val systemStarred = cursor.getInt(starredCol) == 1
                        val isFav = systemStarred || localFavoriteKeys.contains(dedupeKey)

                        contactsMap[dedupeKey] = ContactItem(
                            id = dedupeKey,
                            name = displayName,
                            phoneNumber = rawNumber,
                            normalizedNumber = normalized,
                            photoUri = photoUri,
                            initials = extractInitials(displayName),
                            isFavorite = isFav,
                            systemStarred = systemStarred
                        )
                    }
                }
            } catch (_: SecurityException) {
                return@withContext emptyList()
            }

            contactsMap.values.toList()
        }

    suspend fun loadPickedContact(contactUri: Uri): ContactItem? =
        withContext(Dispatchers.IO) {
            try {
                var contactId: String? = null
                var displayName = ""
                var photoUri: String? = null

                context.contentResolver.query(
                    contactUri,
                    arrayOf(
                        ContactsContract.Contacts._ID,
                        ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
                        ContactsContract.Contacts.PHOTO_THUMBNAIL_URI
                    ),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        contactId = cursor.getString(0)
                        displayName = cursor.getString(1)?.trim().orEmpty()
                        photoUri = cursor.getString(2)
                    }
                }

                val id = contactId ?: return@withContext null
                var phoneNumber = ""
                context.contentResolver.query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                    "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
                    arrayOf(id),
                    null
                )?.use { phoneCursor ->
                    if (phoneCursor.moveToFirst()) {
                        phoneNumber = phoneCursor.getString(0)?.trim().orEmpty()
                    }
                }

                if (phoneNumber.isBlank()) return@withContext null
                val normalized = PhoneNumberUtils.normalizeNumber(phoneNumber) ?: phoneNumber
                val resolvedName = displayName.ifBlank { phoneNumber }

                ContactItem(
                    id = "$id|$normalized",
                    name = resolvedName,
                    phoneNumber = phoneNumber,
                    normalizedNumber = normalized,
                    photoUri = photoUri,
                    initials = extractInitials(resolvedName),
                    isFavorite = false,
                    systemStarred = false
                )
            } catch (_: SecurityException) {
                null
            } catch (_: Exception) {
                null
            }
        }

    suspend fun loadCallLogs(limit: Int = 120): List<CallLogEntry> =
        withContext(Dispatchers.IO) {
            if (!hasCallLogPermission()) return@withContext emptyList()

            val entries = mutableListOf<CallLogEntry>()
            val projection = arrayOf(
                CallLog.Calls._ID,
                CallLog.Calls.CACHED_NAME,
                CallLog.Calls.NUMBER,
                CallLog.Calls.TYPE,
                CallLog.Calls.DATE,
                CallLog.Calls.DURATION
            )

            try {
                context.contentResolver.query(
                    CallLog.Calls.CONTENT_URI,
                    projection,
                    null,
                    null,
                    "${CallLog.Calls.DATE} DESC"
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(CallLog.Calls._ID)
                    val nameCol = cursor.getColumnIndexOrThrow(CallLog.Calls.CACHED_NAME)
                    val numberCol = cursor.getColumnIndexOrThrow(CallLog.Calls.NUMBER)
                    val typeCol = cursor.getColumnIndexOrThrow(CallLog.Calls.TYPE)
                    val dateCol = cursor.getColumnIndexOrThrow(CallLog.Calls.DATE)
                    val durationCol = cursor.getColumnIndexOrThrow(CallLog.Calls.DURATION)

                    while (cursor.moveToNext() && entries.size < limit) {
                        val id = cursor.getLong(idCol)
                        val cachedName = cursor.getString(nameCol)?.trim()
                        val number = cursor.getString(numberCol)?.trim().orEmpty()
                        val rawType = cursor.getInt(typeCol)
                        val date = cursor.getLong(dateCol)
                        val duration = cursor.getLong(durationCol)

                        val recordType = when (rawType) {
                            CallLog.Calls.INCOMING_TYPE -> CallRecordType.INCOMING
                            CallLog.Calls.OUTGOING_TYPE -> CallRecordType.OUTGOING
                            CallLog.Calls.MISSED_TYPE -> CallRecordType.MISSED
                            CallLog.Calls.REJECTED_TYPE -> CallRecordType.REJECTED
                            else -> CallRecordType.OTHER
                        }

                        val display = cachedName?.takeIf { it.isNotBlank() }
                            ?: number.takeIf { it.isNotBlank() }
                            ?: "Unknown Number"

                        entries.add(
                            CallLogEntry(
                                id = id,
                                displayName = display,
                                number = number,
                                type = recordType,
                                timestampMillis = date,
                                durationSeconds = duration
                            )
                        )
                    }
                }
            } catch (_: SecurityException) {
                return@withContext emptyList()
            }

            entries
        }

    fun lookupContactName(phoneNumber: String): String? {
        if (!hasContactsPermission() || phoneNumber.isBlank()) return null
        return try {
            val uri = ContactsContract.PhoneLookup.CONTENT_FILTER_URI.buildUpon()
                .appendPath(phoneNumber)
                .build()
            context.contentResolver.query(
                uri,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun extractInitials(name: String): String {
        val parts = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        return when {
            parts.isEmpty() -> "?"
            parts.size == 1 -> parts[0].take(2).uppercase()
            else -> "${parts.first().first()}${parts.last().first()}".uppercase()
        }
    }
}
