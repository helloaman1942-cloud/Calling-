package com.example.ui.screens

import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalVivaColors

private data class DialKeySpec(
    val digit: String,
    val letters: String,
    val dtmfTone: Int
)

private val dialPadRows = listOf(
    listOf(
        DialKeySpec("1", "", ToneGenerator.TONE_DTMF_1),
        DialKeySpec("2", "ABC", ToneGenerator.TONE_DTMF_2),
        DialKeySpec("3", "DEF", ToneGenerator.TONE_DTMF_3)
    ),
    listOf(
        DialKeySpec("4", "GHI", ToneGenerator.TONE_DTMF_4),
        DialKeySpec("5", "JKL", ToneGenerator.TONE_DTMF_5),
        DialKeySpec("6", "MNO", ToneGenerator.TONE_DTMF_6)
    ),
    listOf(
        DialKeySpec("7", "PQRS", ToneGenerator.TONE_DTMF_7),
        DialKeySpec("8", "TUV", ToneGenerator.TONE_DTMF_8),
        DialKeySpec("9", "WXYZ", ToneGenerator.TONE_DTMF_9)
    ),
    listOf(
        DialKeySpec("*", "", ToneGenerator.TONE_DTMF_S),
        DialKeySpec("0", "+", ToneGenerator.TONE_DTMF_0),
        DialKeySpec("#", "", ToneGenerator.TONE_DTMF_P)
    )
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DialerScreen(
    number: String,
    matchedContactName: String?,
    connectedDeviceName: String?,
    onDigitPress: (String) -> Unit,
    onDeleteDigit: () -> Unit,
    onClearNumber: () -> Unit,
    onPlaceCall: (String) -> Unit
) {
    val vivaColors = LocalVivaColors.current
    val haptic = LocalHapticFeedback.current

    val toneGenerator = remember {
        try {
            ToneGenerator(AudioManager.STREAM_DTMF, 65)
        } catch (_: Exception) {
            null
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            try {
                toneGenerator?.release()
            } catch (_: Exception) {
            }
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 520.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top route badge & number display
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                ) {
                    Text(
                        text = connectedDeviceName?.let { "Connected: $it • Dials via Phone" }
                            ?: "No Bluetooth device • Opens Phone Dialer",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (connectedDeviceName != null) vivaColors.connected
                        else vivaColors.signalAccent,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = number.ifBlank { "Enter number" },
                            style = MaterialTheme.typography.displayMedium,
                            color = if (number.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                            else MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("dialer_number_display")
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = matchedContactName ?: if (number.isNotBlank()) "Direct SIM Call" else "Long-press 0 for +",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (matchedContactName != null) vivaColors.connected
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Smartwatch Numeric Keypad
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                dialPadRows.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)
                    ) {
                        row.forEach { key ->
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                                border = BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                                ),
                                modifier = Modifier
                                    .size(76.dp)
                                    .clip(CircleShape)
                                    .combinedClickable(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            try {
                                                toneGenerator?.startTone(key.dtmfTone, 110)
                                            } catch (_: Exception) {
                                            }
                                            onDigitPress(key.digit)
                                        },
                                        onLongClick = {
                                            if (key.digit == "0") {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                onDigitPress("+")
                                            }
                                        }
                                    )
                                    .testTag("dial_key_${key.digit}")
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = key.digit,
                                        style = MaterialTheme.typography.headlineMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (key.letters.isNotEmpty()) {
                                        Text(
                                            text = key.letters,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Bottom Action Row: Clear / Call / Backspace
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onClearNumber,
                    enabled = number.isNotEmpty(),
                    modifier = Modifier
                        .size(width = 72.dp, height = 52.dp)
                        .testTag("dialer_clear_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ClearAll,
                        contentDescription = "Clear number",
                        modifier = Modifier.size(22.dp)
                    )
                }

                Button(
                    onClick = { onPlaceCall(number) },
                    enabled = number.isNotBlank(),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = vivaColors.connected,
                        contentColor = Color.Black
                    ),
                    modifier = Modifier
                        .size(72.dp)
                        .testTag("dialer_call_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Call,
                        contentDescription = "Place Call",
                        modifier = Modifier.size(30.dp)
                    )
                }

                IconButton(
                    onClick = onDeleteDigit,
                    enabled = number.isNotEmpty(),
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(
                            if (number.isNotEmpty()) MaterialTheme.colorScheme.surfaceVariant
                            else Color.Transparent
                        )
                        .testTag("dialer_backspace_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Backspace,
                        contentDescription = "Delete last digit"
                    )
                }
            }
        }
    }
}
