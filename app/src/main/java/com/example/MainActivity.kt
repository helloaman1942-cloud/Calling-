package com.example

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Dialpad
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.VivaViewModel
import com.example.ui.components.BluetoothPairingPromptDialog
import com.example.ui.navigation.ContactsRoute
import com.example.ui.navigation.DialerRoute
import com.example.ui.navigation.FindPhoneRoute
import com.example.ui.navigation.HomeRoute
import com.example.ui.navigation.PairingRoute
import com.example.ui.navigation.RecentsRoute
import com.example.ui.screens.ContactsScreen
import com.example.ui.screens.DialerScreen
import com.example.ui.screens.FindPhoneScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.PairingScreen
import com.example.ui.screens.RecentsScreen
import com.example.ui.theme.VivaBluetoothTheme

private data class TopNavItem<T : Any>(
    val route: T,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val topNavItems = listOf(
    TopNavItem(HomeRoute, "Home", Icons.Rounded.Home, Icons.Outlined.Home, "nav_home"),
    TopNavItem(ContactsRoute, "Contacts", Icons.Rounded.Contacts, Icons.Outlined.Contacts, "nav_contacts"),
    TopNavItem(DialerRoute, "Dialer", Icons.Rounded.Dialpad, Icons.Outlined.Dialpad, "nav_dialer"),
    TopNavItem(RecentsRoute, "Recents", Icons.Rounded.History, Icons.Outlined.History, "nav_recents"),
    TopNavItem(FindPhoneRoute, "Find Device", Icons.Rounded.Radar, Icons.Outlined.Radar, "nav_find_phone")
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val viewModel: VivaViewModel = viewModel()
            val settings by viewModel.settings.collectAsStateWithLifecycle()

            VivaBluetoothTheme(themeMode = settings.themeMode) {
                VivaMainShell(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun VivaMainShell(viewModel: VivaViewModel) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    val bluetoothState by viewModel.bluetoothState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val rememberedDevices by viewModel.rememberedDevices.collectAsStateWithLifecycle()
    val savedContacts by viewModel.savedContacts.collectAsStateWithLifecycle()
    val connectionHistory by viewModel.connectionHistory.collectAsStateWithLifecycle()
    val callFeedback by viewModel.callFeedback.collectAsStateWithLifecycle()
    val findPhoneState by viewModel.findPhoneState.collectAsStateWithLifecycle()
    val contactsState by viewModel.contactsState.collectAsStateWithLifecycle()
    val recentsState by viewModel.recentsState.collectAsStateWithLifecycle()
    val dialerNumber by viewModel.dialerNumber.collectAsStateWithLifecycle()
    val dialerMatchedName by viewModel.dialerMatchedName.collectAsStateWithLifecycle()
    val qrState by viewModel.qrState.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    val multiPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshPermissionsAndData()
    }

    val enableBluetoothLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshPermissionsAndData()
    }

    val pickContactLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickContact()
    ) { uri ->
        if (uri != null) {
            viewModel.addPickedContactFromUri(uri)
        }
    }

    fun requestBluetoothAndCorePermissions() {
        val perms = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_SCAN)
                add(Manifest.permission.BLUETOOTH_CONNECT)
                add(Manifest.permission.BLUETOOTH_ADVERTISE)
            } else {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
        multiPermissionLauncher.launch(perms)
    }

    fun requestContactsPermissions() {
        multiPermissionLauncher.launch(
            arrayOf(
                Manifest.permission.READ_CONTACTS,
                Manifest.permission.CALL_PHONE
            )
        )
    }

    fun requestCallLogPermissions() {
        multiPermissionLauncher.launch(
            arrayOf(
                Manifest.permission.READ_CALL_LOG,
                Manifest.permission.READ_CONTACTS,
                Manifest.permission.CALL_PHONE
            )
        )
    }

    LaunchedEffect(callFeedback) {
        callFeedback?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearCallFeedback()
        }
    }

    val isPairingScreen = currentDestination?.hasRoute<PairingRoute>() == true

    fun navigateTopLevel(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useNavigationRail && !isPairingScreen) {
                    NavigationBar {
                        topNavItems.forEach { item ->
                            val selected = currentDestination?.hasRoute(item.route::class) == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label, maxLines = 1) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail && !isPairingScreen) {
                    NavigationRail {
                        topNavItems.forEach { item ->
                            val selected = currentDestination?.hasRoute(item.route::class) == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                Column(modifier = Modifier.fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = HomeRoute,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        composable<HomeRoute> {
                            HomeScreen(
                                bluetoothState = bluetoothState,
                                settings = settings,
                                savedContacts = savedContacts,
                                connectionHistory = connectionHistory,
                                findPhoneState = findPhoneState,
                                onRequestBluetoothPermissions = { requestBluetoothAndCorePermissions() },
                                onEnableBluetooth = {
                                    enableBluetoothLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                                },
                                onManualReconnect = { viewModel.manualReconnect() },
                                onDisconnectDevice = { viewModel.bluetoothManager.disconnectDevice(it) },
                                onClearBtBanner = { viewModel.bluetoothManager.clearBanner() },
                                onOpenPairing = { navController.navigate(PairingRoute) },
                                onNavigateDialer = { navigateTopLevel(DialerRoute) },
                                onNavigateContacts = { navigateTopLevel(ContactsRoute) },
                                onNavigateRecents = { navigateTopLevel(RecentsRoute) },
                                onNavigateFindPhone = { navigateTopLevel(FindPhoneRoute) },
                                onDialSavedContact = { viewModel.dialThroughPhone(it) },
                                onClearHistory = { viewModel.clearConnectionHistory() },
                                onThemeModeChange = { viewModel.setThemeMode(it) },
                                onAutoReconnectChange = { viewModel.setAutoReconnect(it) },
                                onNotifyDisconnectChange = { viewModel.setNotifyOnDisconnect(it) },
                                onNotifyReconnectChange = { viewModel.setNotifyOnReconnect(it) }
                            )
                        }

                        composable<ContactsRoute> {
                            ContactsScreen(
                                state = contactsState,
                                savedContacts = savedContacts,
                                onRequestContactsPermission = { requestContactsPermissions() },
                                onPickContactFromSystem = { pickContactLauncher.launch(null) },
                                onQueryChange = { viewModel.updateContactQuery(it) },
                                onFilterChange = { viewModel.setContactsFilter(it) },
                                onSavePersonalizedContact = { contact, fav ->
                                    viewModel.savePersonalizedContact(contact, fav)
                                },
                                onToggleSavedFavorite = { key, currentFav ->
                                    viewModel.toggleSavedContactFavorite(key, currentFav)
                                },
                                onRemoveSavedContact = { viewModel.removeSavedContact(it) },
                                onDialContact = { viewModel.dialThroughPhone(it) }
                            )
                        }

                        composable<DialerRoute> {
                            DialerScreen(
                                number = dialerNumber,
                                matchedContactName = dialerMatchedName,
                                connectedDeviceName = bluetoothState.activeDevice?.displayName,
                                onDigitPress = { viewModel.appendDialerDigit(it) },
                                onDeleteDigit = { viewModel.deleteLastDialerDigit() },
                                onClearNumber = { viewModel.clearDialerNumber() },
                                onPlaceCall = { viewModel.dialThroughPhone(it) }
                            )
                        }

                        composable<RecentsRoute> {
                            RecentsScreen(
                                state = recentsState,
                                onRequestCallLogPermission = { requestCallLogPermissions() },
                                onFilterChange = { viewModel.setRecentsFilter(it) },
                                onRedial = { viewModel.dialThroughPhone(it) }
                            )
                        }

                        composable<FindPhoneRoute> {
                            FindPhoneScreen(
                                findPhoneState = findPhoneState,
                                bluetoothState = bluetoothState,
                                settings = settings,
                                rememberedDevices = rememberedDevices,
                                onToggleAlarm = { viewModel.toggleFindMyPhone() },
                                onStopAlarm = { viewModel.stopFindMyPhone() },
                                onToggleFlashlightOption = { viewModel.setFindPhoneFlashlight(it) },
                                onToggleVibrateOption = { viewModel.setFindPhoneVibrate(it) },
                                onToggleDisconnectAlert = { viewModel.setNotifyOnDisconnect(it) },
                                onToggleReconnectAlert = { viewModel.setNotifyOnReconnect(it) },
                                onMeasureSignalScan = { viewModel.refreshLiveSignal() }
                            )
                        }

                        composable<PairingRoute> {
                            PairingScreen(
                                bluetoothState = bluetoothState,
                                qrState = qrState,
                                rememberedDevices = rememberedDevices,
                                qrSecurityManager = viewModel.qrSecurityManager,
                                onBack = { navController.popBackStack() },
                                onRequestBluetoothPermissions = { requestBluetoothAndCorePermissions() },
                                onStartScan = { viewModel.bluetoothManager.startDiscovery() },
                                onStopScan = { viewModel.bluetoothManager.stopDiscovery() },
                                onPairDevice = { viewModel.bluetoothManager.pairDevice(it) },
                                onConnectDevice = { viewModel.bluetoothManager.connectDevice(it) },
                                onDisconnectDevice = { viewModel.bluetoothManager.disconnectDevice(it) },
                                onManualReconnect = { viewModel.manualReconnect() },
                                onForgetDevice = { viewModel.bluetoothManager.forgetDevice(it) },
                                onRenameDevice = { addr, alias -> viewModel.bluetoothManager.renameDevice(addr, alias) },
                                onToggleAutoReconnectDevice = { addr, trusted ->
                                    viewModel.bluetoothManager.setTrustedAutoReconnect(addr, trusted)
                                },
                                onOpenSystemBtSettings = { viewModel.bluetoothManager.openSystemBluetoothSettings() },
                                onGenerateMyQr = { viewModel.generateMyQrCode() },
                                onQrCodeScanned = { viewModel.onQrCodeScanned(it) },
                                onConfirmQrPairing = { viewModel.confirmScannedQrPairing() },
                                onDismissQrConfirmation = { viewModel.dismissScannedQrConfirmation() },
                                onClearQrMessages = { viewModel.clearQrMessages() },
                                onClearBtBanner = { viewModel.bluetoothManager.clearBanner() }
                            )
                        }
                    }
                }
            }
        }
    }

    bluetoothState.pairingPrompt?.let { prompt ->
        BluetoothPairingPromptDialog(
            prompt = prompt,
            onConfirm = { pin -> viewModel.bluetoothManager.respondToPairingPrompt(true, pin) },
            onCancel = { viewModel.bluetoothManager.respondToPairingPrompt(false) }
        )
    }
}
