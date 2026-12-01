package com.connect.chat.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.connect.chat.data.local.models.Contact
import com.connect.chat.ui.theme.ConnectOnlineGreen
import com.connect.chat.ui.theme.ConnectTeal
import com.connect.chat.ui.theme.GlassCard
import com.connect.chat.ui.theme.glassBorderBrush
import com.connect.chat.ui.theme.glassSurfaceColor
import com.connect.chat.ui.theme.isConnectDarkTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun NewChatDialog(
    contacts: List<Contact>,
    onSearchRemoteUsers: suspend (String) -> List<Contact> = { emptyList() },
    onDismiss: () -> Unit,
    onSaveContact: (Contact) -> Unit,
    onDeleteContact: (Contact) -> Unit = {},
    onSelectContact: (Contact) -> Unit,
    onStartAudioCall: (Contact) -> Unit = {},
    onStartVideoCall: (Contact) -> Unit = {}
) {
    var searchQuery by remember { mutableStateOf("") }
    var remoteResults by remember { mutableStateOf<List<Contact>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }
    var hasSearched by remember { mutableStateOf(false) }
    var contactPendingDelete by remember { mutableStateOf<Contact?>(null) }

    val scope = rememberCoroutineScope()
    val savedContactIds = remember(contacts) {
        contacts.filter { it.isSaved }.map { it.id }.toSet()
    }

    fun isEligibleRemoteQuery(raw: String): Boolean {
        val trimmed = raw.trim()
        val digits = trimmed.filter { it.isDigit() }
        val looksLikePhone = digits.length >= 7 &&
            trimmed.all { it.isDigit() || it in setOf('+', '-', ' ', '(', ')') }
        return when {
            trimmed.contains("@") -> {
                val local = trimmed.substringBefore("@")
                val domain = trimmed.substringAfter("@")
                local.isNotBlank() && domain.contains(".")
            }
            looksLikePhone -> true
            else -> trimmed.length >= 3
        }
    }

    LaunchedEffect(searchQuery) {
        val trimmed = searchQuery.trim()
        if (!isEligibleRemoteQuery(trimmed)) {
            remoteResults = emptyList()
            isSearching = false
            hasSearched = false
            return@LaunchedEffect
        }
        delay(320)
        isSearching = true
        remoteResults = onSearchRemoteUsers(trimmed)
        isSearching = false
        hasSearched = true
    }

    val displayedContacts = remember(searchQuery, contacts, remoteResults) {
        val trimmed = searchQuery.trim()
        val savedOnly = contacts.filter { it.isSaved }

        if (trimmed.isBlank()) {
            // Security: Never expose directory or unsaved users when search input is empty
            savedOnly
        } else {
            val digits = trimmed.filter { it.isDigit() }
            val matchingSaved = savedOnly.filter { c ->
                c.name.contains(trimmed, ignoreCase = true) ||
                    c.email.contains(trimmed, ignoreCase = true) ||
                    c.phoneNumber.contains(trimmed, ignoreCase = true) ||
                    c.phoneOrHandle.contains(trimmed, ignoreCase = true) ||
                    (digits.length >= 4 && (
                        c.phoneNumber.filter { it.isDigit() }.contains(digits) ||
                            c.phoneOrHandle.filter { it.isDigit() }.contains(digits)
                        ))
            }

            val combined = LinkedHashMap<String, Contact>()
            matchingSaved.forEach { combined[it.id] = it }

            if (isEligibleRemoteQuery(trimmed)) {
                remoteResults.forEach { remote ->
                    val existing = combined[remote.id]
                    if (existing != null) {
                        combined[remote.id] = existing
                    } else {
                        combined[remote.id] = remote.copy(isSaved = remote.id in savedContactIds)
                    }
                }
            }

            combined.values.toList().sortedByDescending { it.isSaved }
        }
    }

    val isDark = isConnectDarkTheme()

    Dialog(onDismissRequest = onDismiss) {
        GlassCard(
            shape = RoundedCornerShape(24.dp),
            elevated = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp)
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text(
                    text = "Find by Email, Name, or Mobile",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "For security, users are never listed publicly. Enter an exact Email ID, Mobile No., or Name to find someone new.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 16.sp
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Exact Email ID, Name, or Mobile No.", fontSize = 13.sp) },
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = null, tint = ConnectTeal)
                    },
                    trailingIcon = {
                        if (isSearching) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = ConnectTeal
                            )
                        } else if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear")
                            }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            val trimmed = searchQuery.trim()
                            if (isEligibleRemoteQuery(trimmed)) {
                                scope.launch {
                                    isSearching = true
                                    remoteResults = onSearchRemoteUsers(trimmed)
                                    isSearching = false
                                    hasSearched = true
                                }
                            }
                        }
                    ),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ConnectTeal),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))

                if (displayedContacts.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        val trimmed = searchQuery.trim()
                        Text(
                            text = when {
                                trimmed.isBlank() ->
                                    "Enter an exact Email ID, Name, or Mobile No. to search Connect users"
                                !isEligibleRemoteQuery(trimmed) ->
                                    "Keep typing a complete Email ID, Name (3+ chars), or Mobile No. (7+ digits)"
                                hasSearched ->
                                    "No Connect user found matching \"$trimmed\""
                                else ->
                                    "Searching..."
                            },
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(270.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(displayedContacts, key = { it.id }) { contact ->
                            val isSaved = contact.id in savedContactIds
                            val handleLine = listOfNotNull(
                                contact.email.takeIf { it.isNotBlank() },
                                contact.phoneNumber.takeIf { it.isNotBlank() }
                            ).distinct().joinToString(" • ")
                                .ifBlank { contact.phoneOrHandle }

                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = glassSurfaceColor(isDark),
                                border = BorderStroke(1.dp, glassBorderBrush(isDark)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (isSaved) {
                                            onSelectContact(contact)
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AvatarView(
                                        name = contact.name,
                                        seed = contact.avatarSeed.ifBlank { contact.id },
                                        size = 40.dp,
                                        isOnline = contact.isOnline
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = contact.name,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 14.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (isSaved) {
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Icon(
                                                    imageVector = Icons.Default.CheckCircle,
                                                    contentDescription = "Saved ID",
                                                    tint = ConnectOnlineGreen,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = handleLine,
                                            fontSize = 11.sp,
                                            color = ConnectTeal,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(6.dp))

                                    if (!isSaved) {
                                        Button(
                                            onClick = { onSaveContact(contact) },
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = ConnectTeal),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            modifier = Modifier.height(34.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.BookmarkAdd,
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp),
                                                tint = Color.White
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Save ID", fontSize = 12.sp, color = Color.White)
                                        }
                                    } else {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(
                                                onClick = { onSelectContact(contact) },
                                                modifier = Modifier.size(34.dp)
                                            ) {
                                                Icon(
                                                    Icons.AutoMirrored.Filled.Chat,
                                                    contentDescription = "Chat",
                                                    tint = ConnectTeal,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = { onStartAudioCall(contact) },
                                                modifier = Modifier.size(34.dp)
                                            ) {
                                                Icon(
                                                    Icons.Default.Call,
                                                    contentDescription = "Audio Call",
                                                    tint = ConnectOnlineGreen,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = { onStartVideoCall(contact) },
                                                modifier = Modifier.size(34.dp)
                                            ) {
                                                Icon(
                                                    Icons.Default.Videocam,
                                                    contentDescription = "Video Call",
                                                    tint = ConnectTeal,
                                                    modifier = Modifier.size(19.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = { contactPendingDelete = contact },
                                                modifier = Modifier.size(34.dp)
                                            ) {
                                                Icon(
                                                    Icons.Default.DeleteOutline,
                                                    contentDescription = "Delete Contact ID",
                                                    tint = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                contactPendingDelete?.let { target ->
                    AlertDialog(
                        onDismissRequest = { contactPendingDelete = null },
                        title = { Text("Delete Saved User ID?") },
                        text = {
                            Text("Remove ${target.name} (${target.phoneOrHandle}) and delete their local chat history from this device?")
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    onDeleteContact(target)
                                    contactPendingDelete = null
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                            ) {
                                Text("Delete")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { contactPendingDelete = null }) {
                                Text("Cancel")
                            }
                        }
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                Row(modifier = Modifier.fillMaxWidth()) {
                    Spacer(modifier = Modifier.weight(1f))
                    TextButton(onClick = onDismiss) {
                        Text("Close")
                    }
                }
            }
        }
    }
}
