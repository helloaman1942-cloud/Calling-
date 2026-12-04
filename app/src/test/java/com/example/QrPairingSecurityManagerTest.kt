package com.example

import com.example.bluetooth.QrPairingSecurityManager
import com.example.bluetooth.QrValidationResult
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class QrPairingSecurityManagerTest {

    @Test
    fun `generated QR session validates cleanly and verifies incoming token`() {
        val manager = QrPairingSecurityManager()
        val session = manager.createNewQrSession(
            localDeviceName = "Pixel Watch Pro",
            localBtAddress = "AA:BB:CC:DD:EE:FF"
        )

        val validation = manager.validateScannedQr(session.qrJson)
        assertTrue(validation is QrValidationResult.Valid)
        val payload = (validation as QrValidationResult.Valid).payload
        assertEquals("Pixel Watch Pro", payload.deviceName)
        assertEquals("AA:BB:CC:DD:EE:FF", payload.btAddress)
        assertTrue(manager.verifyIncomingHandshakeToken(payload.token))
        assertFalse(manager.verifyIncomingHandshakeToken("tampered-token"))
    }

    @Test
    fun `expired QR session is rejected`() {
        val manager = QrPairingSecurityManager()
        val session = manager.createNewQrSession(
            localDeviceName = "VIVA Watch",
            localBtAddress = null,
            ttlMillis = -1000L
        )

        val validation = manager.validateScannedQr(session.qrJson)
        assertTrue(validation is QrValidationResult.Expired)
    }

    @Test
    fun `tampered verifyCode is rejected`() {
        val manager = QrPairingSecurityManager()
        val session = manager.createNewQrSession(
            localDeviceName = "VIVA Watch",
            localBtAddress = "11:22:33:44:55:66"
        )
        val tampered = session.payload.copy(verifyCode = "000000")
        val tamperedJson = Json.encodeToString(tampered)

        val validation = manager.validateScannedQr(tamperedJson)
        assertTrue(validation is QrValidationResult.Invalid)
    }
}
