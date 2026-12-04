package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.bluetooth.BluetoothConnectionStatus
import com.example.bluetooth.BluetoothManagerState
import com.example.data.local.DeviceEntity
import com.example.data.local.VivaSettings
import com.example.telecom.FindPhoneState
import com.example.ui.components.PermissionActionCard
import com.example.ui.components.RssiBarsIndicator
import com.example.ui.components.WatchGradientCard
import com.example.ui.components.WatchSignalBezel
import com.example.ui.components.bluetoothStatusIcon
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.LocalVivaColors

@Composable
fun HomeScreen(
    bluetoothState: BluetoothManagerState,
    settings: VivaSettings,
    rememberedDevices: List<DeviceEntity>,
    findPhoneState: FindPhoneState,
    isDefaultDialer: Boolean,
    onRequestBluetoothPermissions: () -> Unit,
    onEnableBluetooth: () -> Unit,
    onOpenPairing: () -> Unit,
    onNavigateDialer: () -> Unit,
    onNavigateContacts: () -> Unit,
    onNavigateRecents: () -> Unit,
    onNavigateFindPhone: () -> Unit,
    onConnectDevice: (String) -> Unit,
    onDisconnectDevice: (String) -> Unit,
    onRequestDefaultDialer: () -> Unit,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onAutoReconnectChange: (Boolean) -> Unit,
    onNotifyDisconnectChange: (Boolean) -> Unit,
    onNotifyReconnectChange: (Boolean) -> Unit
) {
    val vivaColors = LocalVivaColors.current
    val activeDevice = bluetoothState.activeDevice
    val isConnected = activeDevice != null && activeDevice.isConnected
    val isConnecting = bluetoothState.connectionStatus == BluetoothConnectionStatus.CONNECTING

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top Brand Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "VIVA BLUETOOTH",
                            style = MaterialTheme.typography.labelMedium,
                            color = vivaColors.signalAccent
                        )
                        Text(
                            text = "Watch Companion",
                            style = MaterialTheme.typography.headlineLarge
                        )
                    }
                    FilledTonalButton(
                        onClick = onOpenPairing,
                        modifier = Modifier.testTag("home_pair_qr_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.QrCodeScanner,
                            contentDescription = "Pair or Scan QR",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Pair / QR")
                    }
                }
            }

            // Bluetooth Permission / Enable Banner if needed
            if (!bluetoothState.hasBluetoothPermissions) {
                item {
                    PermissionActionCard(
                        icon = Icons.Rounded.BluetoothSearching,
                        title = "Enable Nearby Bluetooth Access",
                        description = "Allow Bluetooth permissions to scan nearby smartwatches, monitor HFP calling status, and pair via QR.",
                        buttonLabel = "Allow Bluetooth",
                        testTag = "grant_bluetooth_permission_btn",
                        onActionClick = onRequestBluetoothPermissions
                    )
                }
            } else if (!bluetoothState.isBluetoothEnabled && bluetoothState.isBluetoothSupported) {
                item {
                    PermissionActionCard(
                        icon = Icons.Rounded.Bluetooth,
                        title = "Bluetooth Is Off",
                        description = "Turn on Bluetooth to connect your smartwatch or calling headset.",
                        buttonLabel = "Turn On Bluetooth",
                        testTag = "enable_bluetooth_btn",
                        onActionClick = onEnableBluetooth
                    )
                }
            }

            // Hero Smartwatch Bezel Card
            item {
                WatchGradientCard(
                    accentBorder = if (isConnected) vivaColors.connected.copy(alpha = 0.6f) else null
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Image(
                            painter = painterResource(id = R.drawable.img_smartwatch_emblem_1796353405424),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .matchParentSize()
                                .alpha(if (vivaColors.isDark) 0.14f else 0.06f)
                        )
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                WatchSignalBezel(
                                    isConnected = isConnected,
                                    isConnecting = isConnecting,
                                    rssiDbm = activeDevice?.rssiDbm,
                                    size = 96.dp
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                                        modifier = Modifier.size(64.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = bluetoothStatusIcon(
                                                    isEnabled = bluetoothState.isBluetoothEnabled,
                                                    isConnected = isConnected
                                                ),
                                                contentDescription = "Bluetooth Status",
                                                tint = if (isConnected) vivaColors.connected
                                                else MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(30.dp)
                                            )
                                        }
                                    }
                                }

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = (if (isConnected) vivaColors.connected
                                        else MaterialTheme.colorScheme.primary).copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = if (activeDevice?.isHfpConnected == true) {
                                                "HFP Calling Ready"
                                            } else {
                                                bluetoothState.connectionStatus.label
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isConnected) vivaColors.connected
                                            else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                    Text(
                                        text = activeDevice?.displayName
                                            ?: bluetoothState.pairedDevices.firstOrNull()?.displayName
                                            ?: "No Watch Paired",
                                        style = MaterialTheme.typography.headlineMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = activeDevice?.deviceType
                                            ?: if (bluetoothState.pairedDevices.isNotEmpty()) "Tap Connect or Pair a new device"
                                            else "Pair a smartwatch or HFP headset",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            // Telemetry row: Signal + Battery + Last Connected
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "SIGNAL",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        RssiBarsIndicator(
                                            rssiDbm = activeDevice?.rssiDbm,
                                            isConnected = isConnected
                                        )
                                    }
                                }

                                Surface(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "BATTERY",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Rounded.BatteryChargingFull,
                                                contentDescription = null,
                                                tint = if (activeDevice?.batteryLevel != null) vivaColors.connected
                                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = activeDevice?.batteryLevel?.let { "$it%" }
                                                    ?: "Not reported",
                                                style = MaterialTheme.typography.labelMedium,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }

                            // Primary connection action row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (activeDevice != null) {
                                    OutlinedButton(
                                        onClick = { onDisconnectDevice(activeDevice.address) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("home_disconnect_btn")
                                    ) {
                                        Text("Disconnect")
                                    }
                                } else if (bluetoothState.pairedDevices.isNotEmpty()) {
                                    val candidate = bluetoothState.pairedDevices.first()
                                    Button(
                                        onClick = { onConnectDevice(candidate.address) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("home_reconnect_btn")
                                    ) {
                                        Text("Connect ${candidate.displayName.take(14)}")
                                    }
                                }
                                FilledTonalButton(
                                    onClick = onOpenPairing,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("home_manage_devices_btn")
                                ) {
                                    Text("Devices & QR")
                                }
                            }
                        }
                    }
                }
            }

            // 2x2 Smartwatch Quick Calling & Locate Grid
            item {
                Text(
                    text = "Quick Watch Actions",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuickDashboardTile(
                            title = "Quick Dial",
                            subtitle = "Smart keypad",
                            icon = Icons.Rounded.Dialpad,
                            accent = vivaColors.signalAccent,
                            testTag = "shortcut_dialer",
                            onClick = onNavigateDialer,
                            modifier = Modifier.weight(1f)
                        )
                        QuickDashboardTile(
                            title = "Contacts",
                            subtitle = "One-tap call",
                            icon = Icons.Rounded.Contacts,
                            accent = vivaColors.connected,
                            testTag = "shortcut_contacts",
                            onClick = onNavigateContacts,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuickDashboardTile(
                            title = "Recent Calls",
                            subtitle = "History & redial",
                            icon = Icons.Rounded.History,
                            accent = vivaColors.warning,
                            testTag = "shortcut_recents",
                            onClick = onNavigateRecents,
                            modifier = Modifier.weight(1f)
                        )
                        QuickDashboardTile(
                            title = "Find Phone",
                            subtitle = if (findPhoneState.isRinging) "ALARM ACTIVE" else "Ring & flash",
                            icon = Icons.Rounded.Radar,
                            accent = if (findPhoneState.isRinging) vivaColors.danger else MaterialTheme.colorScheme.primary,
                            testTag = "shortcut_find_phone",
                            onClick = onNavigateFindPhone,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Calling Architecture & Default Dialer Card
            item {
                WatchGradientCard {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PhoneInTalk,
                                contentDescription = null,
                                tint = vivaColors.signalAccent
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Smartphone SIM & Telecom Calling",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = if (isDefaultDialer) {
                                        "Active as Default Phone Handler • Full Answer, Reject, Mute & HFP Routing enabled"
                                    } else {
                                        "Uses your phone's SIM & mobile network. Set VIVA as Phone handler to unlock in-app Answer/Reject/Mute screen."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (!isDefaultDialer) {
                            OutlinedButton(
                                onClick = onRequestDefaultDialer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("enable_default_dialer_btn")
                            ) {
                                Text("Enable Full In-Call Controls")
                            }
                        }
                    }
                }
            }

            // Remembered Devices Preview
            if (rememberedDevices.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "My Trusted Devices",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Manage all",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onOpenPairing)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        rememberedDevices.take(3).forEach { saved ->
                            val live = bluetoothState.pairedDevices.firstOrNull { it.address == saved.address }
                            val connected = live?.isConnected == true
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                border = BorderStroke(
                                    1.dp,
                                    if (connected) vivaColors.connected.copy(alpha = 0.6f)
                                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = onOpenPairing)
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Watch,
                                        contentDescription = null,
                                        tint = if (connected) vivaColors.connected else MaterialTheme.colorScheme.primary
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = saved.displayName,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (connected) "Connected • ${saved.deviceType}"
                                            else "Last seen ${formatTimestamp(saved.lastConnectedAt)}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = "Manage Device",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Companion Preferences (Theme & Notifications)
            item {
                WatchGradientCard {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Palette,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text("Appearance & Alerts", style = MaterialTheme.typography.titleMedium)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AppThemeMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = settings.themeMode == mode,
                                    onClick = { onThemeModeChange(mode) },
                                    label = {
                                        Text(
                                            text = when (mode) {
                                                AppThemeMode.SYSTEM -> "Auto"
                                                AppThemeMode.DARK -> "Dark"
                                                AppThemeMode.LIGHT -> "Light"
                                            }
                                        )
                                    },
                                    modifier = Modifier.testTag("theme_chip_${mode.name.lowercase()}")
                                )
                            }
                        }

                        PreferenceSwitchRow(
                            title = "Auto-reconnect trusted devices",
                            subtitle = "Automatically restore HFP link when in range",
                            checked = settings.autoReconnectEnabled,
                            onCheckedChange = onAutoReconnectChange
                        )
                        PreferenceSwitchRow(
                            title = "Notify on disconnect",
                            subtitle = "Alert immediately if watch drops Bluetooth link",
                            checked = settings.notifyOnDisconnect,
                            onCheckedChange = onNotifyDisconnectChange
                        )
                        PreferenceSwitchRow(
                            title = "Notify on reconnect",
                            subtitle = "Confirm when companion connection resumes",
                            checked = settings.notifyOnReconnect,
                            onCheckedChange = onNotifyReconnectChange
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun QuickDashboardTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.3f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = accent.copy(alpha = 0.16f),
                modifier = Modifier.size(42.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accent
                    )
                }
            }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun PreferenceSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
