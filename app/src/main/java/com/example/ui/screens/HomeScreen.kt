package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.data.local.ConnectionHistoryEntity
import com.example.data.local.SavedContactEntity
import com.example.data.local.VivaSettings
import com.example.telecom.FindPhoneState
import com.example.ui.components.ContactPhotoAvatar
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
    savedContacts: List<SavedContactEntity>,
    connectionHistory: List<ConnectionHistoryEntity>,
    findPhoneState: FindPhoneState,
    onRequestBluetoothPermissions: () -> Unit,
    onEnableBluetooth: () -> Unit,
    onManualReconnect: () -> Unit,
    onDisconnectDevice: (String) -> Unit,
    onClearBtBanner: () -> Unit,
    onOpenPairing: () -> Unit,
    onNavigateDialer: () -> Unit,
    onNavigateContacts: () -> Unit,
    onNavigateRecents: () -> Unit,
    onNavigateFindPhone: () -> Unit,
    onDialSavedContact: (String) -> Unit,
    onClearHistory: () -> Unit,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onAutoReconnectChange: (Boolean) -> Unit,
    onNotifyDisconnectChange: (Boolean) -> Unit,
    onNotifyReconnectChange: (Boolean) -> Unit
) {
    val vivaColors = LocalVivaColors.current
    val activeDevice = bluetoothState.activeDevice
    val lastDevice = bluetoothState.lastConnectedDevice
    val isConnected = bluetoothState.connectionStatus == BluetoothConnectionStatus.CONNECTED && activeDevice != null
    val isConnectingOrReconnecting =
        bluetoothState.connectionStatus == BluetoothConnectionStatus.CONNECTING ||
            bluetoothState.connectionStatus == BluetoothConnectionStatus.RECONNECTING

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
            // Header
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

            // Status / Error Banner
            item {
                AnimatedVisibility(visible = bluetoothState.statusBanner != null) {
                    bluetoothState.statusBanner?.let { banner ->
                        Surface(
                            color = if (banner.isError) vivaColors.danger.copy(alpha = 0.16f)
                            else vivaColors.connected.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(
                                1.dp,
                                (if (banner.isError) vivaColors.danger else vivaColors.connected).copy(alpha = 0.5f)
                            ),
                            modifier = Modifier.fillMaxWidth()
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
                                    Text("Dismiss")
                                }
                            }
                        }
                    }
                }
            }

            // Bluetooth Permission / Enable Banner
            if (!bluetoothState.hasBluetoothPermissions) {
                item {
                    PermissionActionCard(
                        icon = Icons.Rounded.BluetoothSearching,
                        title = "Enable Nearby Bluetooth Access",
                        description = "Allow Bluetooth permissions to connect to your phone or watch, monitor connection stability, and auto-reconnect.",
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
                        description = "Turn on Bluetooth to connect and automatically restore your companion link.",
                        buttonLabel = "Turn On Bluetooth",
                        testTag = "enable_bluetooth_btn",
                        onActionClick = onEnableBluetooth
                    )
                }
            }

            // Large Bluetooth Connection Status Dashboard Card
            item {
                val statusColor = when (bluetoothState.connectionStatus) {
                    BluetoothConnectionStatus.CONNECTED -> vivaColors.connected
                    BluetoothConnectionStatus.CONNECTING,
                    BluetoothConnectionStatus.RECONNECTING -> vivaColors.signalAccent
                    BluetoothConnectionStatus.DISCONNECTED -> vivaColors.danger
                }
                WatchGradientCard(
                    accentBorder = statusColor.copy(alpha = 0.55f)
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
                                    isConnecting = isConnectingOrReconnecting,
                                    rssiDbm = activeDevice?.rssiDbm ?: lastDevice?.rssiDbm,
                                    size = 98.dp
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                                        modifier = Modifier.size(66.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = bluetoothStatusIcon(
                                                    isEnabled = bluetoothState.isBluetoothEnabled,
                                                    isConnected = isConnected
                                                ),
                                                contentDescription = "Bluetooth Status",
                                                tint = statusColor,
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
                                        color = statusColor.copy(alpha = 0.18f)
                                    ) {
                                        Text(
                                            text = if (bluetoothState.connectionStatus == BluetoothConnectionStatus.RECONNECTING &&
                                                bluetoothState.reconnectAttempt > 0
                                            ) {
                                                "Reconnecting (Attempt ${bluetoothState.reconnectAttempt})"
                                            } else {
                                                bluetoothState.connectionStatus.label.uppercase()
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = statusColor,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }

                                    Text(
                                        text = activeDevice?.displayName
                                            ?: lastDevice?.displayName
                                            ?: "No Device Connected",
                                        style = MaterialTheme.typography.headlineMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )

                                    Text(
                                        text = when {
                                            activeDevice != null -> "${activeDevice.deviceType} • ${activeDevice.transportType}"
                                            lastDevice != null -> "Last connected: ${formatTimestamp(lastDevice.lastConnectedAt)}"
                                            else -> "Pair a Bluetooth phone or watch to begin"
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            // Signal & Battery row (battery only when supported)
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
                                            text = "SIGNAL (RSSI)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        RssiBarsIndicator(
                                            rssiDbm = activeDevice?.rssiDbm ?: lastDevice?.rssiDbm,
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
                                            text = "DEVICE BATTERY",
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
                                                    ?: "Not supported",
                                                style = MaterialTheme.typography.labelMedium,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }

                            // Manual Reconnect + Disconnect / Manage Row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = onManualReconnect,
                                    enabled = !isConnectingOrReconnecting && bluetoothState.hasBluetoothPermissions && bluetoothState.isBluetoothEnabled,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("home_manual_reconnect_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        if (isConnectingOrReconnecting) "Connecting..."
                                        else if (isConnected) "Reconnect"
                                        else "Reconnect"
                                    )
                                }

                                if (activeDevice != null) {
                                    OutlinedButton(
                                        onClick = { onDisconnectDevice(activeDevice.address) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("home_disconnect_btn")
                                    ) {
                                        Text("Disconnect")
                                    }
                                } else {
                                    FilledTonalButton(
                                        onClick = onOpenPairing,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("home_manage_devices_btn")
                                    ) {
                                        Text("Devices")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Personalized Contacts Quick Access Strip
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Personalized Contacts",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = if (savedContacts.isEmpty()) "Add Contacts" else "View All",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onNavigateContacts)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            item {
                if (savedContacts.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onNavigateContacts)
                            .testTag("home_add_personalized_contacts")
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.PersonAdd,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Pin Favorite Contacts Locally",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "Select contacts from your phone list for instant watch-style access.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(savedContacts.take(8), key = { it.contactKey }) { contact ->
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                border = BorderStroke(
                                    1.dp,
                                    if (contact.isFavorite) vivaColors.warning.copy(alpha = 0.45f)
                                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                ),
                                modifier = Modifier
                                    .width(146.dp)
                                    .clip(RoundedCornerShape(22.dp))
                                    .clickable { onDialSavedContact(contact.phoneNumber) }
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(contentAlignment = Alignment.TopEnd) {
                                        ContactPhotoAvatar(
                                            name = contact.displayName,
                                            photoUri = contact.photoUri,
                                            size = 52.dp
                                        )
                                        if (contact.isFavorite) {
                                            Icon(
                                                imageVector = Icons.Rounded.Star,
                                                contentDescription = "Favorite",
                                                tint = vivaColors.warning,
                                                modifier = Modifier
                                                    .size(16.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.surface)
                                            )
                                        }
                                    }
                                    Text(
                                        text = contact.displayName,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = contact.phoneNumber,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = vivaColors.connected.copy(alpha = 0.16f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Call,
                                                contentDescription = null,
                                                tint = vivaColors.connected,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                text = "Phone Dial",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = vivaColors.connected
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Quick Watch Shortcuts
            item {
                Text(
                    text = "Smart Companion Controls",
                    style = MaterialTheme.typography.titleMedium
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuickDashboardTile(
                            title = "Phone Dialer",
                            subtitle = "Requires phone",
                            icon = Icons.Rounded.Dialpad,
                            accent = vivaColors.signalAccent,
                            testTag = "shortcut_dialer",
                            onClick = onNavigateDialer,
                            modifier = Modifier.weight(1f)
                        )
                        QuickDashboardTile(
                            title = "Contacts",
                            subtitle = "${savedContacts.size} saved locally",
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
                            subtitle = "Phone call log",
                            icon = Icons.Rounded.History,
                            accent = vivaColors.warning,
                            testTag = "shortcut_recents",
                            onClick = onNavigateRecents,
                            modifier = Modifier.weight(1f)
                        )
                        QuickDashboardTile(
                            title = "Find Device",
                            subtitle = if (findPhoneState.isRinging) "ALARM ACTIVE" else "RSSI & ring alert",
                            icon = Icons.Rounded.Radar,
                            accent = if (findPhoneState.isRinging) vivaColors.danger else MaterialTheme.colorScheme.primary,
                            testTag = "shortcut_find_phone",
                            onClick = onNavigateFindPhone,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Recent Connection History Card
            item {
                WatchGradientCard {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Recent Connection History",
                                style = MaterialTheme.typography.titleMedium
                            )
                            if (connectionHistory.isNotEmpty()) {
                                TextButton(onClick = onClearHistory) {
                                    Text("Clear")
                                }
                            }
                        }

                        if (connectionHistory.isEmpty()) {
                            Text(
                                text = "No Bluetooth connection events recorded yet. Connect or pair a device to view live history.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            connectionHistory.take(5).forEach { event ->
                                val badgeColor = when (event.eventType) {
                                    "Connected", "Reconnected", "Paired" -> vivaColors.connected
                                    "Timeout" -> vivaColors.warning
                                    else -> vivaColors.danger
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(badgeColor)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${event.eventType} • ${event.deviceName}",
                                            style = MaterialTheme.typography.bodyLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = buildString {
                                                append(event.detail)
                                                append(" • ")
                                                append(formatTimestamp(event.timestamp))
                                                event.rssiDbm?.let { append(" • $it dBm") }
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Companion Scope & Privacy Note
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = vivaColors.signalAccent
                        )
                        Text(
                            text = "VIVA Bluetooth connects strictly via Bluetooth to access supported phone-connected features. It does not place independent calls without a connected phone, and your saved contacts stay private on this device.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Appearance & Stability Settings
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
                            Text("Appearance & Link Stability", style = MaterialTheme.typography.titleMedium)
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
                            title = "Auto-reconnect paired device",
                            subtitle = "Uses bounded backoff when Bluetooth turns on or link drops",
                            checked = settings.autoReconnectEnabled,
                            onCheckedChange = onAutoReconnectChange
                        )
                        PreferenceSwitchRow(
                            title = "Notify on disconnect",
                            subtitle = "Alert if companion Bluetooth link disconnects unexpectedly",
                            checked = settings.notifyOnDisconnect,
                            onCheckedChange = onNotifyDisconnectChange
                        )
                        PreferenceSwitchRow(
                            title = "Notify on reconnect",
                            subtitle = "Confirm when Bluetooth connection is restored",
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
