package com.example

import android.app.Application
import android.content.Context
import com.example.bluetooth.NotificationHelper
import com.example.bluetooth.QrPairingSecurityManager
import com.example.bluetooth.VivaBluetoothManager
import com.example.data.local.AppPreferences
import com.example.data.local.VivaDatabase
import com.example.data.local.VivaRepository
import com.example.data.phone.ContactsCallLogRepository
import com.example.telecom.FindPhoneController
import com.example.telecom.VivaCallManager

class AppContainer(context: Context) {
    private val database = VivaDatabase.getInstance(context)
    private val appPreferences = AppPreferences(context)
    private val contactsCallLogRepository = ContactsCallLogRepository(context)

    val repository = VivaRepository(
        vivaDao = database.vivaDao(),
        appPreferences = appPreferences,
        contactsCallLogRepo = contactsCallLogRepository
    )

    val qrSecurityManager = QrPairingSecurityManager()

    val bluetoothManager = VivaBluetoothManager(
        context = context,
        repository = repository,
        qrSecurityManager = qrSecurityManager
    )

    val callManager = VivaCallManager(
        context = context,
        contactsRepo = contactsCallLogRepository
    )

    val findPhoneController = FindPhoneController(context)
}

class VivaApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.ensureChannels(this)
        container = AppContainer(this)
        container.bluetoothManager.initialize()
    }
}
