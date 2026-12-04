package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SettingsBluetooth
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.bluetooth.BluetoothDeviceUi
import com.example.bluetooth.BluetoothManagerState
import com.example.bluetooth.QrPairingPayload
import com.example.bluetooth.QrPairingSecurityManager
import com.example.data.local.DeviceEntity
import com.example.ui.QrPairingUiState
import com.example.ui.components.PermissionActionCard
import com.example.ui.components.RssiBarsIndicator
import com.example.ui.components.WatchGradientCard
import com.example.ui.components.formatCallDuration
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.LocalVivaColors
import java.util.concurrent.Executors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PairingScreen(
    bluetoothState: BluetoothManagerState,
    qrState: QrPairingUiState,
    rememberedDevices: List<DeviceEntity>,
    qrSecurityManager: QrPairingSecurityManager,
    onBack: () -> Unit,
    onRequestBluetoothPermissions: () -> Unit,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onPairDevice: (String) -> Unit,
    onConnectDevice: (String) -> Unit,
    onDisconnectDevice: (String) -> Unit,
    onManualReconnect: () -> Unit,
    onForgetDevice: (String) -> Unit,
    onRenameDevice: (String, String) -> Unit,
    onToggleAutoReconnectDevice: (String, Boolean) -> Unit,
    onOpenSystemBtSettings: () -> Unit,
    onGenerateMyQr: () -> Unit,
    onQrCodeScanned: (String) -> Unit,
    onConfirmQrPairing: () -> Unit,
    onDismissQrConfirmation: () -> Unit,
    onClearQrMessages: () -> Unit,
    onClearBtBanner: () -> Unit
) {
    val vivaColors = LocalVivaColors.current
    var selectedTab by rememberSaveable { mutableIntStateOf(2) } // Default Nearby or choose via tabs
    val tabs = listOf("Scan QR", "My QR", "Nearby", "My Devices")

    LaunchedEffect(selectedTab) {
        if (selectedTab == 1 && qrState.activeSession == null) {
            onGenerateMyQr()
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
        ) {
            // Header with back button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("pairing_back_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back"
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "BLUETOOTH & QR PAIRING",
                        style = MaterialTheme.typography.labelSmall,
                        color = vivaColors.signalAccent
                    )
                    Text(
                        text = "Connect & Devices",
                        style = MaterialTheme.typography.titleLarge
                    )
                }
                IconButton(onClick = onOpenSystemBtSettings) {
                    Icon(
                        imageVector = Icons.Rounded.SettingsBluetooth,
                        contentDescription = "Android Bluetooth Settings"
                    )
                }
            }

            // Status / Error Banner
            AnimatedVisibility(visible = bluetoothState.statusBanner != null) {
                bluetoothState.statusBanner?.let { banner ->
                    Surface(
                        color = if (banner.isError) vivaColors.danger.copy(alpha = 0.16f)
                        else vivaColors.connected.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (banner.isError) Icons.Rounded.ErrorOutline
                                else Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = if (banner.isError) vivaColors.danger else vivaColors.connected
                            )
                            Text(
                                text = banner.message,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onClearBtBanner) {
                                Text("OK")
                            }
                        }
                    }
                }
            }

            SecondaryTabRow(selectedTabIndex = selectedTab) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = {
                            Text(
                                text = title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier.testTag("pairing_tab_$index")
                    )
                }
            }

            when (selectedTab) {
                0 -> ScanQrTab(
                    qrState = qrState,
                    qrSecurityManager = qrSecurityManager,
                    onQrScanned = onQrCodeScanned,
                    onConfirmPairing = onConfirmQrPairing,
                    onDismissConfirmation = onDismissQrConfirmation,
                    onClearMessages = onClearQrMessages
                )
                1 -> MyQrTab(
                    qrState = qrState,
                    rfcommListening = bluetoothState.qrConnectionSessionActive,
                    onRegenerateQr = onGenerateMyQr
                )
                2 -> NearbyDevicesTab(
                    bluetoothState = bluetoothState,
                    onRequestBluetoothPermissions = onRequestBluetoothPermissions,
                    onStartScan = onStartScan,
                    onStopScan = onStopScan,
                    onPairDevice = onPairDevice,
                    onConnectDevice = onConnectDevice,
                    onDisconnectDevice = onDisconnectDevice,
                    onManualReconnect = onManualReconnect,
                    onOpenSystemBtSettings = onOpenSystemBtSettings
                )
                3 -> MyDevicesTab(
                    rememberedDevices = rememberedDevices,
                    livePaired = bluetoothState.pairedDevices,
                    onConnectDevice = onConnectDevice,
                    onDisconnectDevice = onDisconnectDevice,
                    onRenameDevice = onRenameDevice,
                    onToggleAutoReconnect = onToggleAutoReconnectDevice,
                    onForgetDevice = onForgetDevice
                )
            }
        }
    }
}

@Composable
private fun ScanQrTab(
    qrState: QrPairingUiState,
    qrSecurityManager: QrPairingSecurityManager,
    onQrScanned: (String) -> Unit,
    onConfirmPairing: () -> Unit,
    onDismissConfirmation: () -> Unit,
    onClearMessages: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val vivaColors = LocalVivaColors.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            if (!hasCameraPermission) {
                PermissionActionCard(
                    icon = Icons.Rounded.QrCodeScanner,
                    title = "Camera Permission Needed",
                    description = "Allow camera access to scan another VIVA-compatible device's pairing QR code.",
                    buttonLabel = "Allow Camera",
                    testTag = "grant_camera_permission_btn",
                    onActionClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) }
                )
            } else {
                WatchGradientCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(22.dp))
                                .background(Color.Black),
                            contentAlignment = Alignment.Center
                        ) {
                            CameraQrPreview(
                                onCodeDetected = { code ->
                                    if (qrState.pendingConfirmation == null) {
                                        onQrScanned(code)
                                    }
                                },
                                qrSecurityManager = qrSecurityManager,
                                lifecycleOwner = lifecycleOwner
                            )

                            // Scanner corner frame overlay
                            Canvas(modifier = Modifier.fillMaxSize().padding(34.dp)) {
                                val len = 28.dp.toPx()
                                val stroke = 4.dp.toPx()
                                val c = vivaColors.signalAccent
                                // Top-Left
                                drawLine(c, Offset(0f, 0f), Offset(len, 0f), stroke)
                                drawLine(c, Offset(0f, 0f), Offset(0f, len), stroke)
                                // Top-Right
                                drawLine(c, Offset(size.width, 0f), Offset(size.width - len, 0f), stroke)
                                drawLine(c, Offset(size.width, 0f), Offset(size.width, len), stroke)
                                // Bottom-Left
                                drawLine(c, Offset(0f, size.height), Offset(len, size.height), stroke)
                                drawLine(c, Offset(0f, size.height), Offset(0f, size.height - len), stroke)
                                // Bottom-Right
                                drawLine(c, Offset(size.width, size.height), Offset(size.width - len, size.height), stroke)
                                drawLine(c, Offset(size.width, size.height), Offset(size.width, size.height - len), stroke)
                            }
                        }

                        Text(
                            text = "Point camera at the VIVA QR code on your other device. QR verification confirms device identity before Android Bluetooth bonding begins.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        if (qrState.scanError != null) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = vivaColors.danger.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, vivaColors.danger.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = vivaColors.danger)
                        Text(qrState.scanError, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = onClearMessages) { Text("Dismiss") }
                    }
                }
            }
        }

        if (qrState.scanSuccessMessage != null) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = vivaColors.connected.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, vivaColors.connected.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = vivaColors.connected)
                        Text(qrState.scanSuccessMessage, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = onClearMessages) { Text("OK") }
                    }
                }
            }
        }
    }

    if (qrState.pendingConfirmation != null) {
        QrConfirmationDialog(
            payload = qrState.pendingConfirmation,
            onConfirm = onConfirmPairing,
            onDismiss = onDismissConfirmation
        )
    }
}

@Composable
private fun CameraQrPreview(
    qrSecurityManager: QrPairingSecurityManager,
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    onCodeDetected: (String) -> Unit
) {
    val context = LocalContext.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    val previewView = remember { PreviewView(context) }

    DisposableEffect(lifecycleOwner) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        val listener = Runnable {
            try {
                val cameraProvider = cameraProviderFuture.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also { imageAnalysis ->
                        imageAnalysis.setAnalyzer(executor) { imageProxy ->
                            val decoded = qrSecurityManager.decodeImageProxy(imageProxy)
                            imageProxy.close()
                            if (!decoded.isNullOrBlank()) {
                                ContextCompat.getMainExecutor(context).execute {
                                    onCodeDetected(decoded)
                                }
                            }
                        }
                    }

                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    analysis
                )
            } catch (_: Exception) {
            }
        }
        cameraProviderFuture.addListener(listener, ContextCompat.getMainExecutor(context))

        onDispose {
            try {
                cameraProviderFuture.get().unbindAll()
            } catch (_: Exception) {
            }
            executor.shutdown()
        }
    }

    AndroidView(
        factory = { previewView },
        modifier = Modifier.fillMaxSize()
    )
}

@Composable
private fun QrConfirmationDialog(
    payload: QrPairingPayload,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(Icons.Rounded.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        },
        title = { Text("Confirm VIVA Device Pairing") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Device: ${payload.deviceName}", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Verification Code: ${payload.verifyCode}",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Verify this 6-digit code matches the other VIVA device before starting Bluetooth pairing.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                modifier = Modifier.testTag("qr_confirm_pair_btn")
            ) {
                Text("Confirm & Pair")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun MyQrTab(
    qrState: QrPairingUiState,
    rfcommListening: Boolean,
    onRegenerateQr: () -> Unit
) {
    val vivaColors = LocalVivaColors.current
    val session = qrState.activeSession

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            WatchGradientCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.QrCode2,
                            contentDescription = null,
                            tint = vivaColors.signalAccent
                        )
                        Text(
                            text = session?.payload?.deviceName ?: "VIVA Companion",
                            style = MaterialTheme.typography.titleLarge
                        )
                    }

                    if (session != null) {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = Color.White,
                            modifier = Modifier.size(240.dp)
                        ) {
                            Image(
                                bitmap = session.bitmap.asImageBitmap(),
                                contentDescription = "VIVA Pairing QR Code",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(12.dp)
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = "CODE ${session.payload.verifyCode}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (qrState.remainingSeconds > 0) vivaColors.connected.copy(alpha = 0.16f)
                                else vivaColors.danger.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = if (qrState.remainingSeconds > 0) {
                                        "Expires ${formatCallDuration(qrState.remainingSeconds)}"
                                    } else {
                                        "Expired"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (qrState.remainingSeconds > 0) vivaColors.connected else vivaColors.danger,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }

                    FilledTonalButton(
                        onClick = onRegenerateQr,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("regenerate_qr_btn")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Generate Fresh Pairing QR")
                    }

                    Text(
                        text = buildString {
                            append("Encrypted random 256-bit ephemeral token. Contains no phone numbers, contacts, or passwords. ")
                            if (rfcommListening) append("RFCOMM verification listener active.")
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun NearbyDevicesTab(
    bluetoothState: BluetoothManagerState,
    onRequestBluetoothPermissions: () -> Unit,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onPairDevice: (String) -> Unit,
    onConnectDevice: (String) -> Unit,
    onDisconnectDevice: (String) -> Unit,
    onManualReconnect: () -> Unit,
    onOpenSystemBtSettings: () -> Unit
) {
    val vivaColors = LocalVivaColors.current
    val infiniteTransition = rememberInfiniteTransition(label = "bt_radar")
    val radarSweep by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "bt_sweep"
    )

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!bluetoothState.hasBluetoothPermissions) {
            item {
                PermissionActionCard(
                    icon = Icons.Rounded.BluetoothSearching,
                    title = "Bluetooth Scan Permission Required",
                    description = "Grant Nearby Devices permission to discover and pair Bluetooth watches and headsets.",
                    buttonLabel = "Allow Bluetooth",
                    testTag = "nearby_grant_bt_btn",
                    onActionClick = onRequestBluetoothPermissions
                )
            }
        } else {
            item {
                WatchGradientCard {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(60.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val r = size.minDimension / 2f
                                if (bluetoothState.isScanning) {
                                    drawCircle(
                                        color = vivaColors.signalAccent.copy(alpha = 1f - radarSweep),
                                        radius = r * radarSweep,
                                        style = Stroke(width = 2.5.dp.toPx())
                                    )
                                }
                                drawCircle(
                                    color = vivaColors.signalAccent.copy(alpha = 0.25f),
                                    radius = r * 0.8f,
                                    style = Stroke(width = 1.5.dp.toPx())
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.BluetoothSearching,
                                contentDescription = null,
                                tint = vivaColors.signalAccent
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (bluetoothState.isScanning) "Scanning Nearby..." else "Bluetooth Discovery",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Discover smartwatches & HFP calling accessories",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Button(
                            onClick = if (bluetoothState.isScanning) onStopScan else onStartScan,
                            modifier = Modifier.testTag("nearby_scan_toggle_btn")
                        ) {
                            Text(if (bluetoothState.isScanning) "Stop" else "Scan")
                        }
                    }
                }
            }
        }

        // Paired Devices Section
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Paired Devices (${bluetoothState.pairedDevices.size})",
                    style = MaterialTheme.typography.titleMedium
                )
                if (bluetoothState.pairedDevices.isNotEmpty()) {
                    TextButton(
                        onClick = onManualReconnect,
                        modifier = Modifier.testTag("nearby_manual_reconnect_btn")
                    ) {
                        Text("Reconnect Last")
                    }
                }
            }
        }

        if (bluetoothState.pairedDevices.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No paired Bluetooth devices found yet. Tap Scan above or pair in Android Bluetooth settings.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(bluetoothState.pairedDevices, key = { "paired_${it.address}" }) { device ->
                BluetoothDeviceCard(
                    device = device,
                    actionLabel = if (device.isConnected) "Disconnect" else "Connect",
                    isPrimaryAction = !device.isConnected,
                    onActionClick = {
                        if (device.isConnected) onDisconnectDevice(device.address)
                        else onConnectDevice(device.address)
                    }
                )
            }
        }

        // Available Unpaired Devices Section
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Available Devices (${bluetoothState.discoveredDevices.size})",
                    style = MaterialTheme.typography.titleMedium
                )
                if (bluetoothState.isScanning) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                }
            }
        }

        if (bluetoothState.discoveredDevices.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (bluetoothState.isScanning) "Listening for nearby Bluetooth Classic advertisements..."
                            else "Tap Scan to discover nearby unpaired smartwatches, headsets, or phones.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(onClick = onOpenSystemBtSettings) {
                            Text("Open System Bluetooth Settings")
                        }
                    }
                }
            }
        } else {
            items(bluetoothState.discoveredDevices, key = { "disc_${it.address}" }) { device ->
                BluetoothDeviceCard(
                    device = device,
                    actionLabel = if (device.isBonding) "Pairing..." else "Pair",
                    isPrimaryAction = true,
                    onActionClick = { onPairDevice(device.address) }
                )
            }
        }
    }
}

@Composable
private fun BluetoothDeviceCard(
    device: BluetoothDeviceUi,
    actionLabel: String,
    isPrimaryAction: Boolean,
    onActionClick: () -> Unit
) {
    val vivaColors = LocalVivaColors.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(
            1.dp,
            if (device.isConnected) vivaColors.connected.copy(alpha = 0.65f)
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = (if (device.isConnected) vivaColors.connected else MaterialTheme.colorScheme.primary)
                    .copy(alpha = 0.16f),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = iconForDeviceType(device.deviceType, device.isConnected),
                        contentDescription = null,
                        tint = if (device.isConnected) vivaColors.connected else MaterialTheme.colorScheme.primary
                    )
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = device.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${device.deviceType} • ${device.transportType} • ${device.address}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                RssiBarsIndicator(rssiDbm = device.rssiDbm, isConnected = device.isConnected)
            }

            if (isPrimaryAction) {
                Button(
                    onClick = onActionClick,
                    enabled = !device.isBonding,
                    modifier = Modifier.testTag("device_action_${device.address}")
                ) {
                    Text(actionLabel)
                }
            } else {
                OutlinedButton(
                    onClick = onActionClick,
                    modifier = Modifier.testTag("device_action_${device.address}")
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
private fun MyDevicesTab(
    rememberedDevices: List<DeviceEntity>,
    livePaired: List<BluetoothDeviceUi>,
    onConnectDevice: (String) -> Unit,
    onDisconnectDevice: (String) -> Unit,
    onRenameDevice: (String, String) -> Unit,
    onToggleAutoReconnect: (String, Boolean) -> Unit,
    onForgetDevice: (String) -> Unit
) {
    val vivaColors = LocalVivaColors.current
    var renameTarget by remember { mutableStateOf<DeviceEntity?>(null) }

    val mergedDevices = remember(rememberedDevices, livePaired) {
        val map = LinkedHashMap<String, DeviceEntity>()
        rememberedDevices.forEach { map[it.address] = it }
        livePaired.forEach { live ->
            if (!map.containsKey(live.address)) {
                map[live.address] = DeviceEntity(
                    address = live.address,
                    originalName = live.originalName,
                    customAlias = live.customAlias,
                    deviceType = live.deviceType,
                    isTrustedAutoReconnect = live.isTrustedAutoReconnect,
                    supportsHfp = live.supportsHfp,
                    lastConnectedAt = live.lastConnectedAt,
                    lastRssi = live.rssiDbm,
                    lastBatteryLevel = live.batteryLevel,
                    isQrVerified = live.isQrVerified
                )
            }
        }
        map.values.toList()
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (mergedDevices.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Watch,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(42.dp)
                        )
                        Text("No Saved Devices", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Pair a smartwatch or Bluetooth calling device via Nearby or QR Connect.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(mergedDevices, key = { it.address }) { device ->
                val live = livePaired.firstOrNull { it.address == device.address }
                val isConnected = live?.isConnected == true

                WatchGradientCard(
                    accentBorder = if (isConnected) vivaColors.connected.copy(alpha = 0.65f) else null
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = iconForDeviceType(device.deviceType, isConnected),
                                contentDescription = null,
                                tint = if (isConnected) vivaColors.connected else MaterialTheme.colorScheme.primary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = device.displayName,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "${device.deviceType} • ${if (isConnected) "Connected" else "Disconnected"}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (isConnected) vivaColors.connected
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Last connected: ${formatTimestamp(device.lastConnectedAt)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { renameTarget = device }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Rename device")
                            }
                            IconButton(onClick = { onForgetDevice(device.address) }) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Forget and unpair device",
                                    tint = vivaColors.danger
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Trusted auto-reconnect",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Switch(
                                checked = device.isTrustedAutoReconnect,
                                onCheckedChange = { onToggleAutoReconnect(device.address, it) }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (isConnected) {
                                OutlinedButton(
                                    onClick = { onDisconnectDevice(device.address) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Disconnect")
                                }
                            } else {
                                Button(
                                    onClick = { onConnectDevice(device.address) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Connect")
                                }
                            }
                            OutlinedButton(
                                onClick = { onForgetDevice(device.address) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Forget")
                            }
                        }
                    }
                }
            }
        }
    }

    renameTarget?.let { target ->
        var aliasText by remember(target.address) { mutableStateOf(target.displayName) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Device") },
            text = {
                OutlinedTextField(
                    value = aliasText,
                    onValueChange = { aliasText = it },
                    label = { Text("Device nickname") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onRenameDevice(target.address, aliasText)
                    renameTarget = null
                }) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

private fun iconForDeviceType(deviceType: String, isConnected: Boolean): ImageVector {
    if (isConnected) return Icons.Rounded.BluetoothConnected
    return when {
        deviceType.contains("Watch", ignoreCase = true) -> Icons.Rounded.Watch
        deviceType.contains("Car", ignoreCase = true) -> Icons.Rounded.DirectionsCar
        deviceType.contains("Audio", ignoreCase = true) ||
            deviceType.contains("Headset", ignoreCase = true) -> Icons.Rounded.Headphones
        deviceType.contains("Phone", ignoreCase = true) -> Icons.Rounded.Smartphone
        else -> Icons.Rounded.Bluetooth
    }
}
