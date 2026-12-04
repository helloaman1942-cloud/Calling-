package com.example.telecom

import android.app.NotificationManager
import android.content.Context
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.example.bluetooth.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class FindPhoneState(
    val isRinging: Boolean = false,
    val isFlashlightActive: Boolean = false,
    val isVibrating: Boolean = false,
    val hasFlashlightHardware: Boolean = false,
    val dndPolicyRestricted: Boolean = false,
    val statusNote: String? = null
)

class FindPhoneController(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val cameraManager = context.getSystemService(CameraManager::class.java)
    private val notificationManager = context.getSystemService(NotificationManager::class.java)

    private var mediaPlayer: MediaPlayer? = null
    private var previousAlarmVolume: Int? = null
    private var flashJob: Job? = null
    private var backCameraId: String? = findFlashCameraId()

    private val _state = MutableStateFlow(
        FindPhoneState(hasFlashlightHardware = backCameraId != null)
    )
    val state: StateFlow<FindPhoneState> = _state.asStateFlow()

    fun startAlarm(blinkFlashlight: Boolean, vibrate: Boolean) {
        if (_state.value.isRinging) return

        var dndRestricted = false
        val noteBuilder = mutableListOf<String>()

        // Raise STREAM_ALARM so phone rings loudly even if media/ringer is muted
        audioManager?.let { am ->
            try {
                val currentVol = am.getStreamVolume(AudioManager.STREAM_ALARM)
                val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_ALARM)
                previousAlarmVolume = currentVol
                am.setStreamVolume(AudioManager.STREAM_ALARM, maxVol, 0)
            } catch (_: SecurityException) {
                dndRestricted = true
                noteBuilder.add("System Do Not Disturb restricted alarm volume override.")
            } catch (_: Exception) {
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && notificationManager != null) {
            val filter = notificationManager.currentInterruptionFilter
            if (filter == NotificationManager.INTERRUPTION_FILTER_NONE) {
                dndRestricted = true
                noteBuilder.add("Total Silence DND mode may mute alarm audio.")
            }
        }

        startAlarmAudio()

        val vibrating = if (vibrate) startVibration() else false
        val flashing = if (blinkFlashlight && backCameraId != null) {
            startFlashlightBlink()
            true
        } else {
            false
        }

        NotificationHelper.postFindPhoneAlarmNotification(context)

        _state.update {
            it.copy(
                isRinging = true,
                isFlashlightActive = flashing,
                isVibrating = vibrating,
                dndPolicyRestricted = dndRestricted,
                statusNote = noteBuilder.joinToString(" ").ifBlank {
                    "Alarm ringing loudly via Android Alarm audio stream."
                }
            )
        }
    }

    fun stopAlarm() {
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null

        previousAlarmVolume?.let { prev ->
            try {
                audioManager?.setStreamVolume(AudioManager.STREAM_ALARM, prev, 0)
            } catch (_: Exception) {
            }
        }
        previousAlarmVolume = null

        flashJob?.cancel()
        flashJob = null
        setTorchSafe(false)
        stopVibration()
        NotificationHelper.cancelFindPhoneNotification(context)

        _state.update {
            it.copy(
                isRinging = false,
                isFlashlightActive = false,
                isVibrating = false,
                statusNote = null
            )
        }
    }

    private fun startAlarmAudio() {
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: return

        try {
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(context, uri)
                isLooping = true
                prepare()
                start()
            }
        } catch (_: Exception) {
            mediaPlayer = null
        }
    }

    private fun startFlashlightBlink() {
        flashJob?.cancel()
        flashJob = scope.launch {
            var torchOn = false
            while (isActive) {
                torchOn = !torchOn
                setTorchSafe(torchOn)
                delay(320L)
            }
        }
    }

    private fun setTorchSafe(enabled: Boolean) {
        val camId = backCameraId ?: return
        try {
            cameraManager?.setTorchMode(camId, enabled)
        } catch (_: CameraAccessException) {
        } catch (_: Exception) {
        }
    }

    private fun findFlashCameraId(): String? {
        val cm = cameraManager ?: return null
        return try {
            cm.cameraIdList.firstOrNull { id ->
                val chars = cm.getCameraCharacteristics(id)
                chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        } catch (_: Exception) {
            null
        }
    }

    @Suppress("DEPRECATION")
    private fun getVibrator(): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            context.getSystemService(Vibrator::class.java)
        }
    }

    private fun startVibration(): Boolean {
        val vibrator = getVibrator() ?: return false
        if (!vibrator.hasVibrator()) return false
        val pattern = longArrayOf(0L, 500L, 250L, 500L, 250L)
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(pattern, 0)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun stopVibration() {
        try {
            getVibrator()?.cancel()
        } catch (_: Exception) {
        }
    }
}
