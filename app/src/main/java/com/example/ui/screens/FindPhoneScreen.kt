package com.example.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.bluetooth.BluetoothManagerState
import com.example.bluetooth.ProximityLevel
import com.example.data.local.DeviceEntity
import com.example.data.local.VivaSettings
import com.example.telecom.FindPhoneState
import com.example.ui.components.RssiBarsIndicator
import com.example.ui.components.WatchGradientCard
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.LocalVivaColors

@Composable
fun FindPhoneScreen(
    findPhoneState: FindPhoneState,
    bluetoothState: BluetoothManagerState,
    settings: VivaSettings,
    rememberedDevices: List<DeviceEntity>,
    onToggleAlarm: () -> Unit,
    onStopAlarm: () -> Unit,
    onToggleFlashlightOption: (Boolean) -> Unit,
    onToggleVibrateOption: (Boolean) -> Unit,
    onToggleDisconnectAlert: (Boolean) -> Unit,
    onToggleReconnectAlert: (Boolean) -> Unit,
    onMeasureSignalScan: () -> Unit
) {
    val vivaColors = LocalVivaColors.current
    val activeDevice = bluetoothState.activeDevice
    val latestDevice = activeDevice ?: bluetoothState.pairedDevices.firstOrNull()
    val rssi = latestDevice?.rssiDbm ?: rememberedDevices.firstOrNull()?.lastRssi
    val proximity = when (rssi) {
        null -> ProximityLevel.UNKNOWN
        in -58..0 -> ProximityLevel.IMMEDIATE
        in -74..-59 -> ProximityLevel.NEAR
        else -> ProximityLevel.FAR
    }
    val lastConnected = latestDevice?.lastConnectedAt ?: rememberedDevices.firstOrNull()?.lastConnectedAt

    val infiniteTransition = rememberInfiniteTransition(label = "find_phone_radar")
    val radarScale by infiniteTransition.animateFloat(
        initialValue = 0.5f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (findPhoneState.isRinging) 750 else 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "radar_scale"
    )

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
            item {
                Column {
                    Text(
                        text = "ACOUSTIC & RSSI LOCATOR",
                        style = MaterialTheme.typography.labelMedium,
                        color = vivaColors.signalAccent
                    )
                    Text(
                        text = "Find My Phone",
                        style = MaterialTheme.typography.headlineLarge
                    )
                }
            }

            // Main Radar & Ring Button Card
            item {
                WatchGradientCard(
                    accentBorder = if (findPhoneState.isRinging) vivaColors.danger else null
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(190.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            val pulseColor = if (findPhoneState.isRinging) vivaColors.danger
                            else vivaColors.signalAccent

                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val maxR = size.minDimension / 2f
                                drawCircle(
                                    color = pulseColor.copy(alpha = (1f - radarScale) * 0.45f),
                                    radius = maxR * radarScale,
                                    style = Stroke(width = 3.dp.toPx())
                                )
                                drawCircle(
                                    color = pulseColor.copy(alpha = 0.22f),
                                    radius = maxR * 0.72f,
                                    style = Stroke(width = 1.5.dp.toPx())
                                )
                            }

                            Surface(
                                shape = CircleShape,
                                color = if (findPhoneState.isRinging) vivaColors.danger else MaterialTheme.colorScheme.primary,
                                shadowElevation = 8.dp,
                                modifier = Modifier
                                    .size(118.dp)
                                    .clip(CircleShape)
                                    .clickable(onClick = onToggleAlarm)
                                    .testTag("find_phone_main_btn")
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = if (findPhoneState.isRinging) Icons.Rounded.Stop
                                        else Icons.Rounded.VolumeUp,
                                        contentDescription = if (findPhoneState.isRinging) "Stop Alarm" else "Find My Phone",
                                        tint = if (findPhoneState.isRinging) Color.White else MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(34.dp)
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = if (findPhoneState.isRinging) "STOP" else "RING",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (findPhoneState.isRinging) Color.White else MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                            }
                        }

                        if (findPhoneState.isRinging) {
                            Button(
                                onClick = onStopAlarm,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = vivaColors.danger,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("find_phone_stop_btn")
                            ) {
                                Icon(Icons.Rounded.Stop, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Stop Alarm")
                            }
                        }

                        Text(
                            text = findPhoneState.statusNote
                                ?: "Triggers loud alarm audio (overrides silent mode when DND permits), vibration, and optional flashlight blink.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            // Bluetooth Link & Approximate Proximity Card
            item {
                WatchGradientCard {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PhoneAndroid,
                                    contentDescription = null,
                                    tint = if (activeDevice != null) vivaColors.connected else MaterialTheme.colorScheme.primary
                                )
                                Column {
                                    Text(
                                        text = activeDevice?.displayName ?: latestDevice?.displayName ?: "No Companion Linked",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = "Status: ${bluetoothState.connectionStatus.label}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (activeDevice != null) vivaColors.connected
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            RssiBarsIndicator(
                                rssiDbm = rssi,
                                isConnected = activeDevice != null
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "APPROXIMATE PROXIMITY (RSSI)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "${proximity.label} • ${proximity.rangeHint}",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = "Last connected: ${formatTimestamp(lastConnected)}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = onMeasureSignalScan,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("find_phone_refresh_rssi_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BluetoothSearching,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                if (bluetoothState.isScanning) "Scanning RSSI..."
                                else "Refresh Bluetooth Signal (RSSI)"
                            )
                        }
                    }
                }
            }

            // Alarm & Notification Options
            item {
                WatchGradientCard {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Alert & Locator Options",
                            style = MaterialTheme.typography.titleMedium
                        )
                        FindOptionRow(
                            icon = Icons.Rounded.FlashlightOn,
                            title = "Blink Flashlight",
                            subtitle = if (findPhoneState.hasFlashlightHardware) "Strobe rear camera LED during alarm"
                            else "No flashlight hardware detected on this device",
                            checked = settings.findPhoneFlashlight && findPhoneState.hasFlashlightHardware,
                            enabled = findPhoneState.hasFlashlightHardware,
                            onCheckedChange = onToggleFlashlightOption
                        )
                        FindOptionRow(
                            icon = Icons.Rounded.Vibration,
                            title = "Phone Vibration",
                            subtitle = "Pulse haptic motor alongside ringtone",
                            checked = settings.findPhoneVibrate,
                            enabled = true,
                            onCheckedChange = onToggleVibrateOption
                        )
                        FindOptionRow(
                            icon = Icons.Rounded.NotificationsActive,
                            title = "Notify on Bluetooth Disconnect",
                            subtitle = "Warn if watch moves out of Bluetooth range",
                            checked = settings.notifyOnDisconnect,
                            enabled = true,
                            onCheckedChange = onToggleDisconnectAlert
                        )
                        FindOptionRow(
                            icon = Icons.Rounded.NotificationsActive,
                            title = "Notify on Bluetooth Reconnect",
                            subtitle = "Notify when companion link is restored",
                            checked = settings.notifyOnReconnect,
                            enabled = true,
                            onCheckedChange = onToggleReconnectAlert
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun FindOptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled
        )
    }
}
