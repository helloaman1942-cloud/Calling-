package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.telecom.ActiveCallState
import com.example.telecom.CallAudioRoute
import com.example.telecom.CallPhase
import com.example.ui.components.formatCallDuration
import com.example.ui.theme.LocalVivaColors

@Composable
fun ActiveCallScreen(
    callState: ActiveCallState,
    onAnswer: () -> Unit,
    onReject: () -> Unit,
    onEndCall: () -> Unit,
    onToggleMute: () -> Unit,
    onSelectAudioRoute: (CallAudioRoute) -> Unit,
    onDtmfDigit: (Char) -> Unit,
    onMinimize: (() -> Unit)? = null
) {
    val vivaColors = LocalVivaColors.current
    var showKeypad by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        MaterialTheme.colorScheme.background
                    )
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 520.dp)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "VIVA CALLING • ${callState.audioRoute.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
                if (onMinimize != null) {
                    IconButton(onClick = onMinimize) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Minimize Call UI"
                        )
                    }
                }
            }

            // Caller Info Orb
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = vivaColors.signalAccent.copy(alpha = 0.16f),
                    border = BorderStroke(2.dp, vivaColors.signalAccent.copy(alpha = 0.6f)),
                    modifier = Modifier.size(116.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        val initials = callState.callerName
                            .split(Regex("\\s+"))
                            .filter { it.isNotBlank() }
                            .take(2)
                            .joinToString("") { it.first().uppercase() }
                            .ifBlank { "?" }
                        Text(
                            text = initials,
                            style = MaterialTheme.typography.displayMedium,
                            fontWeight = FontWeight.Bold,
                            color = vivaColors.signalAccent
                        )
                    }
                }

                Text(
                    text = callState.callerName,
                    style = MaterialTheme.typography.headlineLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = callState.callerNumber,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = if (callState.phase == CallPhase.ACTIVE) {
                        formatCallDuration(callState.durationSeconds)
                    } else {
                        callState.phase.label
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    color = if (callState.phase == CallPhase.ACTIVE) vivaColors.connected
                    else vivaColors.signalAccent
                )
            }

            // In-call DTMF Keypad Drawer
            AnimatedVisibility(visible = showKeypad && callState.phase != CallPhase.RINGING) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val rows = listOf(
                        listOf('1', '2', '3'),
                        listOf('4', '5', '6'),
                        listOf('7', '8', '9'),
                        listOf('*', '0', '#')
                    )
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        rows.forEach { r ->
                            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                                r.forEach { ch ->
                                    IconButton(
                                        onClick = { onDtmfDigit(ch) },
                                        modifier = Modifier
                                            .size(52.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                    ) {
                                        Text(
                                            text = ch.toString(),
                                            style = MaterialTheme.typography.titleLarge
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Call Controls
            if (callState.phase == CallPhase.RINGING) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CallRoundControlButton(
                        icon = Icons.Rounded.CallEnd,
                        label = "Reject",
                        containerColor = vivaColors.danger,
                        contentColor = Color.White,
                        testTag = "call_reject_btn",
                        onClick = onReject
                    )
                    CallRoundControlButton(
                        icon = Icons.Rounded.Call,
                        label = "Answer",
                        containerColor = vivaColors.connected,
                        contentColor = Color.Black,
                        testTag = "call_answer_btn",
                        onClick = onAnswer
                    )
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        CallToggleControl(
                            icon = if (callState.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                            label = if (callState.isMuted) "Unmute" else "Mute",
                            active = callState.isMuted,
                            onClick = onToggleMute,
                            testTag = "call_mute_btn"
                        )
                        CallToggleControl(
                            icon = Icons.Rounded.Dialpad,
                            label = "Keypad",
                            active = showKeypad,
                            onClick = { showKeypad = !showKeypad },
                            testTag = "call_keypad_btn"
                        )
                        CallToggleControl(
                            icon = Icons.Rounded.VolumeUp,
                            label = "Speaker",
                            active = callState.audioRoute == CallAudioRoute.SPEAKER,
                            onClick = {
                                val next = if (callState.audioRoute == CallAudioRoute.SPEAKER) {
                                    CallAudioRoute.EARPIECE
                                } else {
                                    CallAudioRoute.SPEAKER
                                }
                                onSelectAudioRoute(next)
                            },
                            testTag = "call_speaker_btn"
                        )
                        if (callState.isBluetoothAvailable) {
                            CallToggleControl(
                                icon = Icons.Rounded.BluetoothAudio,
                                label = "Bluetooth",
                                active = callState.audioRoute == CallAudioRoute.BLUETOOTH,
                                onClick = {
                                    val next = if (callState.audioRoute == CallAudioRoute.BLUETOOTH) {
                                        CallAudioRoute.EARPIECE
                                    } else {
                                        CallAudioRoute.BLUETOOTH
                                    }
                                    onSelectAudioRoute(next)
                                },
                                testTag = "call_bt_route_btn"
                            )
                        } else {
                            CallToggleControl(
                                icon = Icons.Rounded.PhoneInTalk,
                                label = "Phone",
                                active = callState.audioRoute == CallAudioRoute.EARPIECE,
                                onClick = { onSelectAudioRoute(CallAudioRoute.EARPIECE) },
                                testTag = "call_phone_route_btn"
                            )
                        }
                    }

                    CallRoundControlButton(
                        icon = Icons.Rounded.CallEnd,
                        label = "End Call",
                        containerColor = vivaColors.danger,
                        contentColor = Color.White,
                        testTag = "call_end_btn",
                        onClick = onEndCall
                    )
                }
            }
        }
    }
}

@Composable
private fun CallRoundControlButton(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(containerColor)
                .testTag(testTag)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(32.dp)
            )
        }
        Text(text = label, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun CallToggleControl(
    icon: ImageVector,
    label: String,
    active: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = if (active) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.size(58.dp)
        ) {
            IconButton(
                onClick = onClick,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag(testTag)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (active) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurface
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
