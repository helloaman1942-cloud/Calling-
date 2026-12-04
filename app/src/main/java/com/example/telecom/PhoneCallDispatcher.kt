package com.example.telecom

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Hands off dial requests strictly to the connected smartphone's native Phone / Dialer app.
 * This companion app never operates a separate calling service and cannot place calls without the phone.
 */
class PhoneCallDispatcher(private val context: Context) {

    private val _feedback = MutableStateFlow<String?>(null)
    val feedback: StateFlow<String?> = _feedback.asStateFlow()

    @SuppressLint("MissingPermission")
    fun dialThroughPhone(rawNumber: String, isBluetoothConnected: Boolean) {
        val cleaned = rawNumber.trim()
        if (cleaned.isBlank()) {
            _feedback.value = "Enter a valid phone number."
            return
        }

        val uri = Uri.fromParts("tel", cleaned, null)
        val hasCallPhone = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED

        if (!isBluetoothConnected) {
            // Still allow opening the phone's own dialer if the user is on the phone itself,
            // while clearly informing them no Bluetooth companion device is currently linked.
            try {
                val dialIntent = Intent(Intent.ACTION_DIAL, uri).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(dialIntent)
                _feedback.value = "No Bluetooth device connected. Opened phone dialer (Bluetooth cannot make independent calls)."
            } catch (_: Exception) {
                _feedback.value = "No phone dialer available on this device."
            }
            return
        }

        if (hasCallPhone) {
            try {
                val callIntent = Intent(Intent.ACTION_CALL, uri).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(callIntent)
                return
            } catch (_: SecurityException) {
            } catch (e: Exception) {
                _feedback.value = "Could not start phone call: ${e.message}"
                return
            }
        }

        try {
            val dialIntent = Intent(Intent.ACTION_DIAL, uri).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(dialIntent)
            _feedback.value = "Opened phone dialer via connected phone."
        } catch (_: Exception) {
            _feedback.value = "No phone dialer found on this device."
        }
    }

    fun clearFeedback() {
        _feedback.value = null
    }
}
