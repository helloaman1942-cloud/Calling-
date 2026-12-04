package com.example.data.phone

enum class CallRecordType(val label: String) {
    INCOMING("Incoming"),
    OUTGOING("Outgoing"),
    MISSED("Missed"),
    REJECTED("Rejected"),
    OTHER("Call")
}

data class CallLogEntry(
    val id: Long,
    val displayName: String,
    val number: String,
    val type: CallRecordType,
    val timestampMillis: Long,
    val durationSeconds: Long
)
