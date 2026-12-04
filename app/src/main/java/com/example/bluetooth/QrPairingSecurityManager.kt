package com.example.bluetooth

import android.graphics.Bitmap
import android.graphics.Color
import androidx.camera.core.ImageProxy
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

@Serializable
data class QrPairingPayload(
    val proto: String = PROTOCOL_ID,
    val token: String,
    val verifyCode: String,
    val deviceName: String,
    val btAddress: String? = null,
    val hfpCapable: Boolean = true,
    val issuedAt: Long,
    val expiresAt: Long
) {
    companion object {
        const val PROTOCOL_ID = "VIVA-PAIR-V1"
    }
}

sealed interface QrValidationResult {
    data class Valid(val payload: QrPairingPayload) : QrValidationResult
    data class Expired(val deviceName: String) : QrValidationResult
    data class Invalid(val reason: String) : QrValidationResult
}

data class ActiveQrSession(
    val payload: QrPairingPayload,
    val qrJson: String,
    val bitmap: Bitmap
)

class QrPairingSecurityManager {
    private val secureRandom = SecureRandom()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val reader = MultiFormatReader().apply {
        setHints(
            mapOf(
                DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
                DecodeHintType.TRY_HARDER to true
            )
        )
    }

    @Volatile
    private var currentIssuedSession: ActiveQrSession? = null

    fun createNewQrSession(
        localDeviceName: String,
        localBtAddress: String?,
        ttlMillis: Long = DEFAULT_TTL_MILLIS
    ): ActiveQrSession {
        val tokenBytes = ByteArray(32)
        secureRandom.nextBytes(tokenBytes)
        val token = Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes)

        val verifyCode = computeVerificationCode(token)
        val now = System.currentTimeMillis()
        // Never include phone numbers, contacts, passwords, or private account data
        val safeName = localDeviceName.ifBlank { "VIVA Companion" }.take(32)
        val safeAddress = localBtAddress?.takeIf { isValidMacAddress(it) }

        val payload = QrPairingPayload(
            proto = QrPairingPayload.PROTOCOL_ID,
            token = token,
            verifyCode = verifyCode,
            deviceName = safeName,
            btAddress = safeAddress,
            hfpCapable = true,
            issuedAt = now,
            expiresAt = now + ttlMillis
        )
        val encoded = json.encodeToString(payload)
        val bitmap = generateQrBitmap(encoded, 720)
        val session = ActiveQrSession(payload, encoded, bitmap)
        currentIssuedSession = session
        return session
    }

    fun verifyIncomingHandshakeToken(token: String): Boolean {
        val active = currentIssuedSession ?: return false
        val now = System.currentTimeMillis()
        if (now > active.payload.expiresAt) return false
        return MessageDigest.isEqual(
            active.payload.token.toByteArray(Charsets.UTF_8),
            token.toByteArray(Charsets.UTF_8)
        )
    }

    fun getCurrentSession(): ActiveQrSession? = currentIssuedSession

    fun validateScannedQr(rawContent: String): QrValidationResult {
        val trimmed = rawContent.trim()
        if (!trimmed.startsWith("{")) {
            return QrValidationResult.Invalid("Not a VIVA Bluetooth pairing QR code.")
        }
        return try {
            val payload = json.decodeFromString<QrPairingPayload>(trimmed)
            if (payload.proto != QrPairingPayload.PROTOCOL_ID) {
                return QrValidationResult.Invalid("Unsupported QR pairing protocol version.")
            }
            if (payload.token.length < 32) {
                return QrValidationResult.Invalid("Pairing token failed entropy verification.")
            }
            val expectedCode = computeVerificationCode(payload.token)
            if (payload.verifyCode != expectedCode) {
                return QrValidationResult.Invalid("QR payload integrity check failed.")
            }
            val now = System.currentTimeMillis()
            if (now > payload.expiresAt || payload.expiresAt <= payload.issuedAt) {
                return QrValidationResult.Expired(payload.deviceName)
            }
            if (payload.btAddress != null && !isValidMacAddress(payload.btAddress)) {
                return QrValidationResult.Invalid("Invalid Bluetooth hardware address in QR payload.")
            }
            QrValidationResult.Valid(payload)
        } catch (_: Exception) {
            QrValidationResult.Invalid("Malformed VIVA QR code data.")
        }
    }

    fun decodeImageProxy(image: ImageProxy): String? {
        return try {
            val plane = image.planes.firstOrNull() ?: return null
            val buffer = plane.buffer
            val data = ByteArray(buffer.remaining())
            buffer.get(data)
            val width = image.width
            val height = image.height
            val source = PlanarYUVLuminanceSource(
                data,
                plane.rowStride,
                height,
                0,
                0,
                width,
                height,
                false
            )
            val bitmap = BinaryBitmap(HybridBinarizer(source))
            reader.decodeWithState(bitmap).text
        } catch (_: Exception) {
            null
        } finally {
            reader.reset()
        }
    }

    private fun generateQrBitmap(content: String, sizePx: Int): Bitmap {
        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 2
        )
        val bitMatrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val pixels = IntArray(sizePx * sizePx)
        for (y in 0 until sizePx) {
            val offset = y * sizePx
            for (x in 0 until sizePx) {
                pixels[offset + x] = if (bitMatrix[x, y]) Color.BLACK else Color.WHITE
            }
        }
        return Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
        }
    }

    private fun computeVerificationCode(token: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(token.toByteArray(Charsets.UTF_8))
        val value = ((digest[0].toInt() and 0xFF) shl 16) or
            ((digest[1].toInt() and 0xFF) shl 8) or
            (digest[2].toInt() and 0xFF)
        return (value % 1_000_000).toString().padStart(6, '0')
    }

    private fun isValidMacAddress(address: String): Boolean {
        return Regex("^([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}$").matches(address)
    }

    companion object {
        const val DEFAULT_TTL_MILLIS = 5 * 60 * 1000L // 5 minutes
    }
}
