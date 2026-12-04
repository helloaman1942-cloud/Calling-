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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.SavedContactEntity
import com.example.data.phone.ContactItem
import com.example.ui.ContactsFilter
import com.example.ui.ContactsUiState
import com.example.ui.components.ContactPhotoAvatar
import com.example.ui.components.PermissionActionCard
import com.example.ui.components.WatchGradientCard
import com.example.ui.theme.LocalVivaColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactsScreen(
    state: ContactsUiState,
    savedContacts: List<SavedContactEntity>,
    onRequestContactsPermission: () -> Unit,
    onPickContactFromSystem: () -> Unit,
    onQueryChange: (String) -> Unit,
    onFilterChange: (ContactsFilter) -> Unit,
    onSavePersonalizedContact: (ContactItem, Boolean) -> Unit,
    onToggleSavedFavorite: (String, Boolean) -> Unit,
    onRemoveSavedContact: (String) -> Unit,
    onDialContact: (String) -> Unit
) {
    val vivaColors = LocalVivaColors.current
    var showPhonePickerSheet by rememberSaveable { mutableStateOf(false) }

    val savedKeys = remember(savedContacts) { savedContacts.map { it.contactKey }.toSet() }
    val displayedSaved = remember(savedContacts, state.filter, state.query) {
        val q = state.query.trim().lowercase()
        savedContacts.filter { saved ->
            val matchFilter = state.filter == ContactsFilter.ALL || saved.isFavorite
            val matchQuery = q.isEmpty() ||
                saved.displayName.lowercase().contains(q) ||
                saved.phoneNumber.contains(q)
            matchFilter && matchQuery
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "PRIVATE LOCAL DIRECTORY",
                            style = MaterialTheme.typography.labelMedium,
                            color = vivaColors.signalAccent
                        )
                        Text(
                            text = "Personalized Contacts",
                            style = MaterialTheme.typography.headlineLarge
                        )
                    }
                }
            }

            // Local privacy badge + Add Contact buttons
            item {
                WatchGradientCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = vivaColors.connected,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Stored locally on this device only. Contacts are never uploaded to any server.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (state.hasPermission) {
                                        showPhonePickerSheet = true
                                    } else {
                                        onRequestContactsPermission()
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("add_from_phone_list_btn")
                            ) {
                                Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Add Contacts")
                            }

                            OutlinedButton(
                                onClick = onPickContactFromSystem,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("system_pick_contact_btn")
                            ) {
                                Text("Pick Contact")
                            }
                        }
                    }
                }
            }

            // Search & Filter Controls
            item {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = onQueryChange,
                    placeholder = { Text("Search saved or phone contacts") },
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
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = state.filter == ContactsFilter.ALL,
                        onClick = { onFilterChange(ContactsFilter.ALL) },
                        label = { Text("All (${savedContacts.size})") },
                        modifier = Modifier.testTag("contacts_filter_all")
                    )
                    FilterChip(
                        selected = state.filter == ContactsFilter.FAVORITES,
                        onClick = { onFilterChange(ContactsFilter.FAVORITES) },
                        label = {
                            val favCount = savedContacts.count { it.isFavorite }
                            Text("Favorites ($favCount)")
                        },
                        modifier = Modifier.testTag("contacts_filter_favorites")
                    )
                }
            }

            // Saved Personalized Contacts Cards
            if (displayedSaved.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Contacts,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(40.dp)
                            )
                            Text(
                                text = if (state.filter == ContactsFilter.FAVORITES) {
                                    "No favorite contacts yet"
                                } else {
                                    "No personalized contacts saved"
                                },
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Tap 'Add Contacts' or 'Pick Contact' above to pin people from your phone contact list.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(displayedSaved, key = { "saved_${it.contactKey}" }) { saved ->
                    PersonalizedContactCard(
                        contact = saved,
                        onToggleFavorite = { onToggleSavedFavorite(saved.contactKey, saved.isFavorite) },
                        onRemove = { onRemoveSavedContact(saved.contactKey) },
                        onDial = { onDialContact(saved.phoneNumber) }
                    )
                }
            }

            // Phone Directory Preview / Permission Request
            item {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Phone Contact List",
                    style = MaterialTheme.typography.titleMedium
                )
            }

            if (!state.hasPermission) {
                item {
                    PermissionActionCard(
                        icon = Icons.Rounded.Contacts,
                        title = "Phone Contacts Access",
                        description = "Allow Contacts permission to browse your phone contact list and add personalized favorites, or use 'Pick Contact' above without full permission.",
                        buttonLabel = "Allow Contacts",
                        testTag = "grant_contacts_permission_btn",
                        onActionClick = onRequestContactsPermission
                    )
                }
            } else if (state.isLoading) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
            } else {
                items(state.filteredPhoneContacts, key = { "phone_${it.id}" }) { contact ->
                    val isSaved = savedKeys.contains(contact.id)
                    PhoneDirectoryContactRow(
                        contact = contact,
                        isSaved = isSaved,
                        onAddOrPin = { onSavePersonalizedContact(contact, false) },
                        onDial = { onDialContact(contact.phoneNumber) }
                    )
                }
            }
        }
    }

    if (showPhonePickerSheet) {
        ModalBottomSheet(onDismissRequest = { showPhonePickerSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Select Contacts to Personalize",
                    style = MaterialTheme.typography.titleLarge
                )
                OutlinedTextField(
                    value = state.query,
                    onValueChange = onQueryChange,
                    placeholder = { Text("Search phone contacts...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(
                    modifier = Modifier.height(380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(state.filteredPhoneContacts, key = { "sheet_${it.id}" }) { contact ->
                        val isSaved = savedKeys.contains(contact.id)
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                ContactPhotoAvatar(
                                    name = contact.name,
                                    photoUri = contact.photoUri,
                                    size = 44.dp
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(contact.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(contact.phoneNumber, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                FilledTonalButton(
                                    onClick = {
                                        if (isSaved) onRemoveSavedContact(contact.id)
                                        else onSavePersonalizedContact(contact, true)
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (isSaved) Icons.Rounded.Check else Icons.Rounded.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (isSaved) "Saved" else "Add")
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun PersonalizedContactCard(
    contact: SavedContactEntity,
    onToggleFavorite: () -> Unit,
    onRemove: () -> Unit,
    onDial: () -> Unit
) {
    val vivaColors = LocalVivaColors.current
    WatchGradientCard(
        accentBorder = if (contact.isFavorite) vivaColors.warning.copy(alpha = 0.55f) else null
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ContactPhotoAvatar(
                name = contact.displayName,
                photoUri = contact.photoUri,
                size = 52.dp
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = contact.displayName,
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
            IconButton(onClick = onToggleFavorite, modifier = Modifier.size(44.dp)) {
                Icon(
                    imageVector = if (contact.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                    contentDescription = if (contact.isFavorite) "Remove favorite" else "Favorite contact",
                    tint = if (contact.isFavorite) vivaColors.warning else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onRemove, modifier = Modifier.size(44.dp)) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Remove from personalized contacts",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onDial,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(vivaColors.connected.copy(alpha = 0.18f))
            ) {
                Icon(
                    imageVector = Icons.Rounded.Call,
                    contentDescription = "Dial ${contact.displayName} on phone",
                    tint = vivaColors.connected
                )
            }
        }
    }
}

@Composable
private fun PhoneDirectoryContactRow(
    contact: ContactItem,
    isSaved: Boolean,
    onAddOrPin: () -> Unit,
    onDial: () -> Unit
) {
    val vivaColors = LocalVivaColors.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.52f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ContactPhotoAvatar(
                name = contact.name,
                photoUri = contact.photoUri,
                size = 44.dp
            )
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
                onClick = onAddOrPin,
                enabled = !isSaved,
                modifier = Modifier.size(44.dp)
            ) {
                Icon(
                    imageVector = if (isSaved) Icons.Rounded.Check else Icons.Rounded.PersonAdd,
                    contentDescription = if (isSaved) "Saved locally" else "Save to Personalized Contacts",
                    tint = if (isSaved) vivaColors.connected else MaterialTheme.colorScheme.primary
                )
            }
            IconButton(
                onClick = onDial,
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(vivaColors.connected.copy(alpha = 0.16f))
            ) {
                Icon(
                    imageVector = Icons.Rounded.Call,
                    contentDescription = "Dial on phone",
                    tint = vivaColors.connected
                )
            }
        }
    }
}
