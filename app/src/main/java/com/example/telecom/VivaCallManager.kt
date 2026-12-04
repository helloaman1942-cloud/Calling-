package com.example.telecom

import android.Manifest
import android.annotation.SuppressLint
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.TelecomManager
import android.telecom.VideoProfile
import androidx.core.content.ContextCompat
import com.example.bluetooth.NotificationHelper
import com.example.data.phone.ContactsCallLogRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class VivaCallManager(
    private val context: Context,
    private val contactsRepo: ContactsCallLogRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val telecomManager: TelecomManager? =
        context.getSystemService(TelecomManager::class.java)

    private var currentCall: Call? = null
    private var inCallService: VivaInCallService? = null
    private var timerJob: Job? = null
    private var connectedTimestampMillis: Long = 0L

    private val _activeCall = MutableStateFlow<ActiveCallState?>(null)
    val activeCall: StateFlow<ActiveCallState?> = _activeCall.asStateFlow()

    private val _callFeedback = MutableStateFlow<String?>(null)
    val callFeedback: StateFlow<String?> = _callFeedback.asStateFlow()

    private val callCallback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            syncCallState(call)
        }

        override fun onDetailsChanged(call: Call, details: Call.Details) {
            syncCallState(call)
        }
    }

    fun isDefaultDialer(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            roleManager?.isRoleHeld(RoleManager.ROLE_DIALER) == true
        } else {
            telecomManager?.defaultDialerPackage == context.packageName
        }
    }

    fun createDefaultDialerIntent(): Intent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_DIALER)) {
                roleManager.createRequestRoleIntent(RoleManager.ROLE_DIALER)
            } else {
                null
            }
        } else {
            Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER).putExtra(
                TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME,
                context.packageName
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun placeCall(rawNumber: String) {
        val cleaned = rawNumber.trim()
        if (cleaned.isBlank()) {
            _callFeedback.value = "Enter a valid phone number."
            return
        }

        val uri = Uri.fromParts("tel", cleaned, null)
        val hasCallPhone = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED

        if (isDefaultDialer() && hasCallPhone && telecomManager != null) {
            try {
                telecomManager.placeCall(uri, Bundle())
                return
            } catch (_: SecurityException) {
            } catch (_: Exception) {
            }
        }

        if (hasCallPhone) {
            try {
                val intent = Intent(Intent.ACTION_CALL, uri).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(intent)
                return
            } catch (_: SecurityException) {
            } catch (e: Exception) {
                _callFeedback.value = "Unable to place call: ${e.message}"
                return
            }
        }

        try {
            val dialIntent = Intent(Intent.ACTION_DIAL, uri).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(dialIntent)
            _callFeedback.value = "Opened phone dialer (grant Call Phone permission for one-tap calling)."
        } catch (e: Exception) {
            _callFeedback.value = "No phone calling handler found on this device."
        }
    }

    fun attachInCallService(service: VivaInCallService) {
        inCallService = service
    }

    fun detachInCallService(service: VivaInCallService) {
        if (inCallService == service) {
            inCallService = null
        }
    }

    fun onCallAdded(call: Call) {
        currentCall?.unregisterCallback(callCallback)
        currentCall = call
        call.registerCallback(callCallback)
        syncCallState(call)

        val state = _activeCall.value
        if (state?.phase == CallPhase.RINGING) {
            NotificationHelper.postIncomingCallNotification(
                context = context,
                callerName = state.callerName,
                callerNumber = state.callerNumber,
                isRinging = true
            )
            val intent = Intent(context, CallActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            try {
                context.startActivity(intent)
            } catch (_: Exception) {
            }
        }
    }

    fun onCallRemoved(call: Call) {
        if (currentCall == call) {
            call.unregisterCallback(callCallback)
            currentCall = null
            timerJob?.cancel()
            connectedTimestampMillis = 0L
            _activeCall.value = null
            NotificationHelper.cancelCallNotification(context)
        }
    }

    @Suppress("DEPRECATION")
    fun onCallAudioStateChanged(audioState: CallAudioState?) {
        if (audioState == null) return
        val route = when (audioState.route) {
            CallAudioState.ROUTE_BLUETOOTH -> CallAudioRoute.BLUETOOTH
            CallAudioState.ROUTE_SPEAKER -> CallAudioRoute.SPEAKER
            else -> CallAudioRoute.EARPIECE
        }
        val btAvailable = (audioState.supportedRouteMask and CallAudioState.ROUTE_BLUETOOTH) != 0
        _activeCall.update { current ->
            current?.copy(
                isMuted = audioState.isMuted,
                audioRoute = route,
                isBluetoothAvailable = btAvailable
            )
        }
    }

    fun answerCall() {
        currentCall?.answer(VideoProfile.STATE_AUDIO_ONLY)
    }

    fun rejectCall() {
        val call = currentCall ?: return
        val state = callStateCompat(call)
        if (state == Call.STATE_RINGING) {
            call.reject(false, null)
        } else {
            call.disconnect()
        }
    }

    fun endCall() {
        currentCall?.disconnect()
    }

    fun toggleMute() {
        val currentMuted = _activeCall.value?.isMuted ?: false
        inCallService?.setMuted(!currentMuted)
        _activeCall.update { it?.copy(isMuted = !currentMuted) }
    }

    @Suppress("DEPRECATION")
    fun setAudioRoute(route: CallAudioRoute) {
        val routeFlag = when (route) {
            CallAudioRoute.BLUETOOTH -> CallAudioState.ROUTE_BLUETOOTH
            CallAudioRoute.SPEAKER -> CallAudioState.ROUTE_SPEAKER
            CallAudioRoute.EARPIECE -> CallAudioState.ROUTE_EARPIECE
        }
        inCallService?.setAudioRoute(routeFlag)
        _activeCall.update { it?.copy(audioRoute = route) }
    }

    fun playDtmf(digit: Char) {
        val call = currentCall ?: return
        call.playDtmfTone(digit)
        scope.launch {
            delay(180)
            try {
                call.stopDtmfTone()
            } catch (_: Exception) {
            }
        }
    }

    fun clearFeedback() {
        _callFeedback.value = null
    }

    private fun syncCallState(call: Call) {
        val details = call.details
        val handle = details?.handle?.schemeSpecificPart.orEmpty()
        val displayFromDetails = details?.callerDisplayName?.takeIf { it.isNotBlank() }
        val contactName = displayFromDetails
            ?: contactsRepo.lookupContactName(handle)
            ?: handle.ifBlank { "Unknown Caller" }
        val numberDisplay = handle.ifBlank { "Private Number" }

        val phase = when (callStateCompat(call)) {
            Call.STATE_RINGING -> CallPhase.RINGING
            Call.STATE_DIALING -> CallPhase.DIALING
            Call.STATE_CONNECTING -> CallPhase.CONNECTING
            Call.STATE_ACTIVE -> CallPhase.ACTIVE
            Call.STATE_HOLDING -> CallPhase.HOLDING
            Call.STATE_DISCONNECTING -> CallPhase.DISCONNECTING
            Call.STATE_DISCONNECTED -> CallPhase.DISCONNECTED
            else -> CallPhase.CONNECTING
        }

        if (phase == CallPhase.ACTIVE) {
            if (connectedTimestampMillis == 0L) {
                connectedTimestampMillis = details?.connectTimeMillis?.takeIf { it > 0L }
                    ?: System.currentTimeMillis()
                startTimer()
            }
            NotificationHelper.postIncomingCallNotification(
                context = context,
                callerName = contactName,
                callerNumber = numberDisplay,
                isRinging = false
            )
        } else if (phase == CallPhase.DISCONNECTED) {
            timerJob?.cancel()
            NotificationHelper.cancelCallNotification(context)
        }

        val elapsed = if (connectedTimestampMillis > 0L && phase == CallPhase.ACTIVE) {
            ((System.currentTimeMillis() - connectedTimestampMillis) / 1000L).coerceAtLeast(0L)
        } else {
            0L
        }

        _activeCall.update { prev ->
            ActiveCallState(
                callerName = contactName,
                callerNumber = numberDisplay,
                phase = phase,
                durationSeconds = elapsed,
                isMuted = prev?.isMuted ?: false,
                audioRoute = prev?.audioRoute ?: CallAudioRoute.EARPIECE,
                isBluetoothAvailable = prev?.isBluetoothAvailable ?: false
            )
        }
    }

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = scope.launch {
            while (true) {
                delay(1000L)
                val start = connectedTimestampMillis
                if (start <= 0L) break
                val secs = ((System.currentTimeMillis() - start) / 1000L).coerceAtLeast(0L)
                _activeCall.update { it?.copy(durationSeconds = secs) }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun callStateCompat(call: Call): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            call.details.state
        } else {
            call.state
        }
    }
}
