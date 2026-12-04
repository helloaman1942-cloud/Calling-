package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.phone.CallLogEntry
import com.example.data.phone.CallRecordType
import com.example.ui.RecentsFilter
import com.example.ui.RecentsUiState
import com.example.ui.components.PermissionActionCard
import com.example.ui.components.formatCallDuration
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.LocalVivaColors

@Composable
fun RecentsScreen(
    state: RecentsUiState,
    onRequestCallLogPermission: () -> Unit,
    onFilterChange: (RecentsFilter) -> Unit,
    onRedial: (String) -> Unit
) {
    val vivaColors = LocalVivaColors.current

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Text(
                text = "CALL LOG HISTORY",
                style = MaterialTheme.typography.labelMedium,
                color = vivaColors.signalAccent
            )
            Text(
                text = "Recent Calls",
                style = MaterialTheme.typography.headlineLarge
            )
            Spacer(modifier = Modifier.height(12.dp))

            if (!state.hasPermission) {
                PermissionActionCard(
                    icon = Icons.Rounded.History,
                    title = "Call Log Permission Required",
                    description = "Allow Call Log access to view incoming, outgoing, and missed calls with one-tap redial.",
                    buttonLabel = "Allow Call History",
                    testTag = "grant_call_log_permission_btn",
                    onActionClick = onRequestCallLogPermission
                )
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(RecentsFilter.entries) { filter ->
                        FilterChip(
                            selected = state.filter == filter,
                            onClick = { onFilterChange(filter) },
                            label = { Text(filter.label) },
                            modifier = Modifier.testTag("recents_filter_${filter.name.lowercase()}")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                when {
                    state.isLoading -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }

                    state.filteredEntries.isEmpty() -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.History,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(44.dp)
                                )
                                Text(
                                    text = "No recent calls",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "Your phone's incoming, outgoing, and missed calls will appear here.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    else -> {
                        LazyColumn(
                            contentPadding = PaddingValues(vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(state.filteredEntries, key = { it.id }) { entry ->
                                RecentCallCard(
                                    entry = entry,
                                    onRedial = { onRedial(entry.number) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentCallCard(
    entry: CallLogEntry,
    onRedial: () -> Unit
) {
    val vivaColors = LocalVivaColors.current
    val (typeIcon, typeColor) = when (entry.type) {
        CallRecordType.INCOMING -> Icons.AutoMirrored.Rounded.CallReceived to vivaColors.connected
        CallRecordType.OUTGOING -> Icons.AutoMirrored.Rounded.CallMade to vivaColors.signalAccent
        CallRecordType.MISSED, CallRecordType.REJECTED -> Icons.AutoMirrored.Rounded.CallMissed to vivaColors.danger
        CallRecordType.OTHER -> Icons.Rounded.Call to MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(typeColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = typeIcon,
                    contentDescription = entry.type.label,
                    tint = typeColor
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (entry.type == CallRecordType.MISSED) vivaColors.danger
                    else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        if (entry.number.isNotBlank() && entry.displayName != entry.number) {
                            append(entry.number)
                            append(" • ")
                        }
                        append(formatTimestamp(entry.timestampMillis))
                        if (entry.durationSeconds > 0) {
                            append(" • ")
                            append(formatCallDuration(entry.durationSeconds))
                        } else {
                            append(" • ")
                            append(entry.type.label)
                        }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = onRedial,
                enabled = entry.number.isNotBlank(),
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(vivaColors.connected.copy(alpha = 0.16f))
                    .testTag("redial_btn_${entry.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Call,
                    contentDescription = "Redial ${entry.displayName}",
                    tint = vivaColors.connected
                )
            }
        }
    }
}
