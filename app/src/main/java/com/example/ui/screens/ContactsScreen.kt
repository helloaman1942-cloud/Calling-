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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.phone.ContactItem
import com.example.ui.ContactsFilter
import com.example.ui.ContactsUiState
import com.example.ui.components.PermissionActionCard
import com.example.ui.theme.LocalVivaColors
import kotlin.math.abs

@Composable
fun ContactsScreen(
    state: ContactsUiState,
    onRequestContactsPermission: () -> Unit,
    onQueryChange: (String) -> Unit,
    onFilterChange: (ContactsFilter) -> Unit,
    onToggleFavorite: (ContactItem) -> Unit,
    onCallContact: (String) -> Unit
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
                text = "SMARTWATCH CONTACTS",
                style = MaterialTheme.typography.labelMedium,
                color = vivaColors.signalAccent
            )
            Text(
                text = "Contacts",
                style = MaterialTheme.typography.headlineLarge
            )
            Spacer(modifier = Modifier.height(12.dp))

            if (!state.hasPermission) {
                PermissionActionCard(
                    icon = Icons.Rounded.Contacts,
                    title = "Contacts Permission Required",
                    description = "Grant access to your phone contacts to search, star favorites, and place one-tap calls.",
                    buttonLabel = "Allow Contacts",
                    testTag = "grant_contacts_permission_btn",
                    onActionClick = onRequestContactsPermission
                )
            } else {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = onQueryChange,
                    placeholder = { Text("Search name or phone number") },
                    leadingIcon = {
                        Icon(imageVector = Icons.Rounded.Search, contentDescription = null)
                    },
                    trailingIcon = {
                        if (state.query.isNotEmpty()) {
                            IconButton(onClick = { onQueryChange("") }) {
                                Icon(imageVector = Icons.Rounded.Clear, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("contacts_search_input")
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = state.filter == ContactsFilter.ALL,
                        onClick = { onFilterChange(ContactsFilter.ALL) },
                        label = { Text("All (${state.allContacts.size})") },
                        modifier = Modifier.testTag("contacts_filter_all")
                    )
                    FilterChip(
                        selected = state.filter == ContactsFilter.FAVORITES,
                        onClick = { onFilterChange(ContactsFilter.FAVORITES) },
                        label = {
                            val favCount = state.allContacts.count { it.isFavorite }
                            Text("Favorites ($favCount)")
                        },
                        modifier = Modifier.testTag("contacts_filter_favorites")
                    )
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

                    state.filteredContacts.isEmpty() -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Contacts,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(44.dp)
                                )
                                Text(
                                    text = if (state.filter == ContactsFilter.FAVORITES) {
                                        "No favorite contacts yet"
                                    } else {
                                        "No matching contacts found"
                                    },
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "Tap the star on any contact for smartwatch quick calling.",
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
                            items(state.filteredContacts, key = { it.id }) { contact ->
                                ContactRowCard(
                                    contact = contact,
                                    onToggleFavorite = { onToggleFavorite(contact) },
                                    onCall = { onCallContact(contact.phoneNumber) }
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
private fun ContactRowCard(
    contact: ContactItem,
    onToggleFavorite: () -> Unit,
    onCall: () -> Unit
) {
    val vivaColors = LocalVivaColors.current
    val avatarColor = rememberAvatarColor(contact.name)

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
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(avatarColor.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = contact.initials,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = avatarColor
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = contact.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = contact.phoneNumber,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = if (contact.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                    contentDescription = if (contact.isFavorite) "Remove Favorite" else "Add Favorite",
                    tint = if (contact.isFavorite) vivaColors.warning else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            IconButton(
                onClick = onCall,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(vivaColors.connected.copy(alpha = 0.18f))
                    .testTag("call_contact_${contact.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Call,
                    contentDescription = "Call ${contact.name}",
                    tint = vivaColors.connected
                )
            }
        }
    }
}

private fun rememberAvatarColor(name: String): Color {
    val palette = listOf(
        Color(0xFF00C2FF),
        Color(0xFF2DF5A4),
        Color(0xFFFFB74D),
        Color(0xFF7C8CFF),
        Color(0xFFFF6B8B)
    )
    return palette[abs(name.hashCode()) % palette.size]
}
