package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.bluetooth.PairingPromptState
import com.example.telecom.ActiveCallState
import com.example.telecom.CallPhase
import com.example.ui.theme.LocalVivaColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun WatchSignalBezel(
    isConnected: Boolean,
    isConnecting: Boolean,
    rssiDbm: Int?,
    size: Dp = 112.dp,
    content: @Composable () -> Unit
) {
    val vivaColors = LocalVivaColors.current
    val infiniteTransition = rememberInfiniteTransition(label = "watch_bezel")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bezel_pulse"
    )
    val sweep by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = LinearEasing)
        ),
        label = "bezel_sweep"
    )

    val ringColor = when {
        isConnected -> vivaColors.connected
        isConnecting -> vivaColors.signalAccent
        else -> MaterialTheme.colorScheme.outline
    }

    val signalRatio = when {
        rssiDbm == null -> if (isConnected) 0.78f else 0.18f
        else -> ((rssiDbm + 100f) / 60f).coerceIn(0.15f, 1f)
    }

    Box(
        modifier = Modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 4.dp.toPx()
            val inset = strokePx * 1.5f
            val arcSize = Size(this.size.width - inset * 2, this.size.height - inset * 2)
            val topLeft = Offset(inset, inset)

            // Outer tick bezel
            drawCircle(
                color = ringColor.copy(alpha = 0.16f),
                radius = (this.size.minDimension / 2f) - 2.dp.toPx(),
                style = Stroke(width = 1.5.dp.toPx())
            )

            // Track arc
            drawArc(
                color = ringColor.copy(alpha = 0.22f),
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            if (isConnecting) {
                drawArc(
                    color = ringColor,
                    startAngle = sweep,
                    sweepAngle = 90f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            } else {
                drawArc(
                    color = ringColor.copy(alpha = if (isConnected) pulse else 0.65f),
                    startAngle = 135f,
                    sweepAngle = 270f * signalRatio,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }
        content()
    }
}

@Composable
fun RssiBarsIndicator(
    rssiDbm: Int?,
    isConnected: Boolean,
    modifier: Modifier = Modifier
) {
    val vivaColors = LocalVivaColors.current
    val bars = when {
        rssiDbm == null -> if (isConnected) 3 else 0
        rssiDbm >= -55 -> 4
        rssiDbm >= -67 -> 3
        rssiDbm >= -80 -> 2
        else -> 1
    }
    val activeColor = when {
        bars >= 3 -> vivaColors.connected
        bars == 2 -> vivaColors.warning
        bars == 1 -> vivaColors.danger
        else -> MaterialTheme.colorScheme.outline
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        for (i in 1..4) {
            val h = (6 + i * 3).dp
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(h)
                    .clip(RoundedCornerShape(2.dp))
                    .background(
                        if (i <= bars) activeColor
                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                    )
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = rssiDbm?.let { "$it dBm" } ?: if (isConnected) "Active" else "No RSSI",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun PermissionActionCard(
    icon: ImageVector,
    title: String,
    description: String,
    buttonLabel: String,
    testTag: String,
    onActionClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(46.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = onActionClick,
                    modifier = Modifier.testTag(testTag)
                ) {
                    Text(buttonLabel)
                }
            }
        }
    }
}

@Composable
fun ActiveCallBanner(
    callState: ActiveCallState?,
    onOpenCallUi: () -> Unit,
    onAnswer: () -> Unit,
    onHangupOrReject: () -> Unit,
    modifier: Modifier = Modifier
) {
    val vivaColors = LocalVivaColors.current
    AnimatedVisibility(visible = callState != null, modifier = modifier) {
        if (callState != null) {
            val isRinging = callState.phase == CallPhase.RINGING
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .clickable(onClick = onOpenCallUi),
                shape = RoundedCornerShape(22.dp),
                color = if (isRinging) vivaColors.connected.copy(alpha = 0.18f)
                else MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(
                    1.dp,
                    if (isRinging) vivaColors.connected else MaterialTheme.colorScheme.primary
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhoneInTalk,
                        contentDescription = "Active Call",
                        tint = if (isRinging) vivaColors.connected else MaterialTheme.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = callState.callerName,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (callState.phase == CallPhase.ACTIVE) {
                                "${callState.phase.label} • ${formatCallDuration(callState.durationSeconds)}"
                            } else {
                                callState.phase.label
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (isRinging) {
                        IconButton(
                            onClick = onAnswer,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(vivaColors.connected)
                                .testTag("banner_answer_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Call,
                                contentDescription = "Answer Call",
                                tint = Color.Black
                            )
                        }
                    }
                    IconButton(
                        onClick = onHangupOrReject,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(vivaColors.danger)
                            .testTag("banner_end_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CallEnd,
                            contentDescription = if (isRinging) "Reject Call" else "End Call",
                            tint = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BluetoothPairingPromptDialog(
    prompt: PairingPromptState,
    onConfirm: (String?) -> Unit,
    onCancel: () -> Unit
) {
    var pinInput by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onCancel,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Security,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text("Bluetooth Pairing Request") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Confirm pairing with ${prompt.deviceName} (${prompt.address}).",
                    style = MaterialTheme.typography.bodyLarge
                )
                if (prompt.passkey != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = "Passkey: ${prompt.passkey.toString().padStart(6, '0')}",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }
                } else {
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { pinInput = it },
                        label = { Text("PIN (if required by accessory)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(pinInput.ifBlank { null }) },
                modifier = Modifier.testTag("confirm_pairing_dialog_btn")
            ) {
                Text("Pair")
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun WatchGradientCard(
    modifier: Modifier = Modifier,
    accentBorder: Color? = null,
    content: @Composable () -> Unit
) {
    val vivaColors = LocalVivaColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        border = BorderStroke(
            width = 1.dp,
            color = accentBorder ?: vivaColors.bezelBorder.copy(alpha = 0.7f)
        ),
        color = Color.Transparent
    ) {
        Box(
            modifier = Modifier.background(
                Brush.linearGradient(
                    colors = listOf(
                        vivaColors.cardGradientStart,
                        vivaColors.cardGradientEnd
                    )
                )
            )
        ) {
            content()
        }
    }
}

fun formatCallDuration(seconds: Long): String {
    val hrs = seconds / 3600
    val mins = (seconds % 3600) / 60
    val secs = seconds % 60
    return if (hrs > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
    } else {
        String.format(Locale.US, "%02d:%02d", mins, secs)
    }
}

fun formatTimestamp(millis: Long?): String {
    if (millis == null || millis <= 0L) return "Never"
    val formatter = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault())
    return formatter.format(Date(millis))
}

@Composable
fun bluetoothStatusIcon(isEnabled: Boolean, isConnected: Boolean): ImageVector {
    return when {
        !isEnabled -> Icons.Rounded.BluetoothDisabled
        isConnected -> Icons.Rounded.BluetoothConnected
        else -> Icons.Rounded.Bluetooth
    }
}
