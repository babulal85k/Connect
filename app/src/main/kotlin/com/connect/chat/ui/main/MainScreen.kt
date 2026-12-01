package com.connect.chat.ui.main

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallMade
import androidx.compose.material.icons.filled.CallMissed
import androidx.compose.material.icons.filled.CallReceived
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.DonutLarge
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import com.connect.chat.AudioCall
import com.connect.chat.ChatDetail
import com.connect.chat.ConnectApp
import com.connect.chat.VideoCall
import com.connect.chat.data.firebase.AuthState
import com.connect.chat.data.firebase.FirebaseConnectionStatus
import com.connect.chat.data.firebase.LiveTextDraft
import com.connect.chat.data.local.AppLockManager
import com.connect.chat.data.local.ChatPreferences
import com.connect.chat.data.local.models.CallDirection
import com.connect.chat.data.local.models.CallRecord
import com.connect.chat.data.local.models.CallType
import com.connect.chat.data.local.models.Conversation
import com.connect.chat.data.local.models.MessageStatus
import com.connect.chat.data.local.models.MessageType
import com.connect.chat.data.local.models.StatusMediaType
import com.connect.chat.data.local.models.StorageStats
import com.connect.chat.service.ConnectBackgroundService
import com.connect.chat.ui.common.AvatarView
import com.connect.chat.ui.common.NewChatDialog
import com.connect.chat.ui.common.PermissionUtils
import com.connect.chat.ui.common.PinEntryDialog
import com.connect.chat.ui.common.getAvatarColor
import com.connect.chat.ui.status.StatusTabContent
import com.connect.chat.ui.theme.ConnectAmbientBackground
import com.connect.chat.ui.theme.ConnectCheckmarkBlue
import com.connect.chat.ui.theme.ConnectCheckmarkGray
import com.connect.chat.ui.theme.ConnectMissedRed
import com.connect.chat.ui.theme.ConnectOnlineGreen
import com.connect.chat.ui.theme.ConnectPrimaryGreen
import com.connect.chat.ui.theme.ConnectTeal
import com.connect.chat.ui.theme.ConnectVaultGold
import com.connect.chat.ui.theme.GlassCard
import com.connect.chat.ui.theme.glassBorderBrush
import com.connect.chat.ui.theme.glassHeaderColor
import com.connect.chat.ui.theme.glassSurfaceColor
import com.connect.chat.ui.theme.isConnectDarkTheme
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    onNavigate: (NavKey) -> Unit
) {
    val context = LocalContext.current
    val app = ConnectApp.instance
    val repository = app.repository
    val relayManager = app.firebaseRelay
    val authManager = app.authManager
    val callManager = app.callManager
    val appLockManager = app.appLockManager
    val chatPreferences = app.chatPreferences

    val conversations by repository.getConversationsFlow().collectAsStateWithLifecycle(initialValue = emptyList())
    val callRecords by repository.getCallRecordsFlow().collectAsStateWithLifecycle(initialValue = emptyList())
    val contacts by repository.getContactsFlow().collectAsStateWithLifecycle(initialValue = emptyList())
    val statuses by repository.getStatusesFlow().collectAsStateWithLifecycle(initialValue = emptyList())
    val incomingLiveDrafts by relayManager.incomingLiveDrafts.collectAsStateWithLifecycle()
    val authState by authManager.authState.collectAsStateWithLifecycle()
    val hasPinSet by appLockManager.hasPinSet.collectAsStateWithLifecycle()
    val isAppLockEnabled by appLockManager.isAppLockEnabled.collectAsStateWithLifecycle()
    val defaultRealtimeText by chatPreferences.defaultRealtimeText.collectAsStateWithLifecycle()
    val storageStats by repository.getStorageStatsFlow().collectAsStateWithLifecycle(
        initialValue = StorageStats(0, 0, 0, 0L, 0L)
    )
    val firebaseStatus by relayManager.connectionStatus.collectAsStateWithLifecycle()

    var selectedTabIndex by remember { mutableIntStateOf(0) }
    var openStatusCreatorTrigger by remember { mutableIntStateOf(0) }
    var showNewChatDialog by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
    var selectedChatForMenu by remember { mutableStateOf<Conversation?>(null) }
    var chatPendingDelete by remember { mutableStateOf<Conversation?>(null) }
    var contactPendingDelete by remember { mutableStateOf<Conversation?>(null) }
    var chatPendingUnlockOpen by remember { mutableStateOf<Conversation?>(null) }
    var chatPendingToggleLock by remember { mutableStateOf<Conversation?>(null) }
    var showArchivedChats by remember { mutableStateOf(false) }
    var pendingCallAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var permissionMissingMessage by remember { mutableStateOf<String?>(null) }
    var deleteAccountError by remember { mutableStateOf<String?>(null) }

    val scope = rememberCoroutineScope()
    val isDark = isConnectDarkTheme()
    val authedUser = authState as? AuthState.Authenticated

    val callPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val action = pendingCallAction
        pendingCallAction = null
        if (results.values.all { it }) {
            action?.invoke()
        } else {
            permissionMissingMessage = "Microphone and Camera permissions are required for audio/video calls."
        }
    }

    fun runWithCallPermissions(callType: CallType, action: () -> Unit) {
        val granted = if (callType == CallType.VIDEO) {
            PermissionUtils.hasVideoCallPermissions(context)
        } else {
            PermissionUtils.hasMicPermission(context)
        }
        if (granted) {
            action()
        } else {
            pendingCallAction = action
            val perms = if (callType == CallType.VIDEO) {
                PermissionUtils.videoCallPermissions()
            } else {
                PermissionUtils.audioCallPermissions()
            }
            callPermissionLauncher.launch(perms)
        }
    }

    if (permissionMissingMessage != null) {
        AlertDialog(
            onDismissRequest = { permissionMissingMessage = null },
            title = { Text("Permission Required") },
            text = { Text(permissionMissingMessage!!) },
            confirmButton = {
                Button(
                    onClick = {
                        permissionMissingMessage = null
                        PermissionUtils.openAppSettings(context)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ConnectTeal)
                ) {
                    Text("Open Settings")
                }
            },
            dismissButton = {
                TextButton(onClick = { permissionMissingMessage = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (deleteAccountError != null) {
        AlertDialog(
            onDismissRequest = { deleteAccountError = null },
            title = { Text("Account Deletion") },
            text = { Text(deleteAccountError!!) },
            confirmButton = {
                TextButton(onClick = { deleteAccountError = null }) {
                    Text("OK")
                }
            }
        )
    }

    chatPendingUnlockOpen?.let { lockedConv ->
        PinEntryDialog(
            title = "Unlock ${lockedConv.contactName}",
            subtitle = "This chat is locked. Enter your PIN or use device lock to open.",
            isSettingNewPin = false,
            appLockManager = appLockManager,
            onDismiss = { chatPendingUnlockOpen = null },
            onSuccess = {
                val target = lockedConv
                chatPendingUnlockOpen = null
                onNavigate(ChatDetail(target.id, target.contactId, target.contactName))
            }
        )
    }

    chatPendingToggleLock?.let { targetConv ->
        PinEntryDialog(
            title = if (!hasPinSet) "Set Chat Lock PIN" else if (targetConv.isLocked) "Unlock Chat" else "Lock Chat",
            subtitle = if (!hasPinSet) {
                "Create a 4-6 digit PIN to lock chats on this device."
            } else if (targetConv.isLocked) {
                "Enter your PIN to unlock ${targetConv.contactName}'s chat."
            } else {
                "Enter your PIN to lock ${targetConv.contactName}'s chat."
            },
            isSettingNewPin = !hasPinSet,
            appLockManager = appLockManager,
            onDismiss = { chatPendingToggleLock = null },
            onSuccess = {
                val conv = targetConv
                chatPendingToggleLock = null
                scope.launch {
                    repository.setConversationLocked(conv.id, !conv.isLocked)
                }
            }
        )
    }

    selectedChatForMenu?.let { conv ->
        AlertDialog(
            onDismissRequest = { selectedChatForMenu = null },
            title = { Text(conv.contactName, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    TextButton(
                        onClick = {
                            selectedChatForMenu = null
                            scope.launch { repository.setConversationPinned(conv.id, !conv.isPinned) }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.PushPin, contentDescription = null, tint = ConnectTeal)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(if (conv.isPinned) "Unpin Chat" else "Pin Chat", modifier = Modifier.weight(1f))
                    }
                    TextButton(
                        onClick = {
                            selectedChatForMenu = null
                            scope.launch { repository.setConversationArchived(conv.id, !conv.isArchived) }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            if (conv.isArchived) Icons.Default.Unarchive else Icons.Default.Archive,
                            contentDescription = null,
                            tint = ConnectTeal
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(if (conv.isArchived) "Unarchive Chat" else "Archive Chat", modifier = Modifier.weight(1f))
                    }
                    TextButton(
                        onClick = {
                            selectedChatForMenu = null
                            chatPendingToggleLock = conv
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            if (conv.isLocked) Icons.Default.LockOpen else Icons.Default.Lock,
                            contentDescription = null,
                            tint = ConnectVaultGold
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(if (conv.isLocked) "Unlock Chat" else "Lock Chat", modifier = Modifier.weight(1f))
                    }
                    TextButton(
                        onClick = {
                            selectedChatForMenu = null
                            chatPendingDelete = conv
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = ConnectMissedRed)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Delete Chat", color = ConnectMissedRed, modifier = Modifier.weight(1f))
                    }
                    TextButton(
                        onClick = {
                            selectedChatForMenu = null
                            contactPendingDelete = conv
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.PersonRemove, contentDescription = null, tint = ConnectMissedRed)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Delete Contact ID & Chat", color = ConnectMissedRed, modifier = Modifier.weight(1f))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedChatForMenu = null }) {
                    Text("Close")
                }
            }
        )
    }

    chatPendingDelete?.let { conv ->
        AlertDialog(
            onDismissRequest = { chatPendingDelete = null },
            title = { Text("Delete Chat?") },
            text = { Text("Delete all messages with ${conv.contactName} from your device?") },
            confirmButton = {
                Button(
                    onClick = {
                        chatPendingDelete = null
                        scope.launch { repository.deleteConversation(conv.id) }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ConnectMissedRed)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { chatPendingDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    contactPendingDelete?.let { conv ->
        AlertDialog(
            onDismissRequest = { contactPendingDelete = null },
            title = { Text("Delete Saved Contact ID?") },
            text = {
                Text("Remove ${conv.contactName} (${conv.contactPhoneOrHandle}) and delete all local messages from this device?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        contactPendingDelete = null
                        scope.launch { repository.deleteContact(conv.contactId) }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ConnectMissedRed)
                ) {
                    Text("Delete ID")
                }
            },
            dismissButton = {
                TextButton(onClick = { contactPendingDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showNewChatDialog) {
        NewChatDialog(
            contacts = contacts,
            onSearchRemoteUsers = { query -> relayManager.searchUsersByEmailOrPhone(query) },
            onDismiss = { showNewChatDialog = false },
            onSaveContact = { contact ->
                scope.launch {
                    val savedContact = contact.copy(isSaved = true)
                    val convId = repository.startOrGetConversation(savedContact)
                    val isDemo = savedContact.id in setOf("c_sarah", "c_alex", "c_connect_team")
                    if (!isDemo) {
                        val me = repository.getCurrentUser()
                        val myId = me.email ?: me.phoneNumber ?: me.phoneOrHandle
                        val inviteMsg = repository.sendMessage(
                            conversationId = convId,
                            recipientId = savedContact.id,
                            content = "👋 ${me.name} ($myId) saved your Connect ID. Save theirs to chat & video call!",
                            type = MessageType.SYSTEM
                        )
                        relayManager.sendTransitMessage(inviteMsg, savedContact.id)
                    }
                }
            },
            onDeleteContact = { contact ->
                scope.launch {
                    repository.deleteContact(contact.id)
                }
            },
            onSelectContact = { contact ->
                showNewChatDialog = false
                scope.launch {
                    val convId = repository.startOrGetConversation(contact.copy(isSaved = true))
                    onNavigate(ChatDetail(convId, contact.id, contact.name))
                }
            },
            onStartAudioCall = { contact ->
                showNewChatDialog = false
                runWithCallPermissions(CallType.AUDIO) {
                    scope.launch {
                        repository.startOrGetConversation(contact.copy(isSaved = true))
                        callManager.startCall(contact.id, contact.name, contact.id, CallType.AUDIO)
                        onNavigate(AudioCall(contact.id, contact.name))
                    }
                }
            },
            onStartVideoCall = { contact ->
                showNewChatDialog = false
                runWithCallPermissions(CallType.VIDEO) {
                    scope.launch {
                        repository.startOrGetConversation(contact.copy(isSaved = true))
                        callManager.startCall(contact.id, contact.name, contact.id, CallType.VIDEO)
                        onNavigate(VideoCall(contact.id, contact.name))
                    }
                }
            }
        )
    }

    ConnectAmbientBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = {
                        if (isSearching) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("Search chats...", fontSize = 14.sp) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = Color.Transparent,
                                    unfocusedBorderColor = Color.Transparent
                                )
                            )
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "Connect",
                                    fontSize = 23.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isDark) Color.White else ConnectPrimaryGreen
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Surface(
                                    color = ConnectTeal.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(0.5.dp, ConnectTeal.copy(alpha = 0.45f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Default.Lock,
                                            contentDescription = null,
                                            tint = ConnectTeal,
                                            modifier = Modifier.size(11.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Device-Only",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = ConnectTeal
                                        )
                                    }
                                }
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            isSearching = !isSearching
                            if (!isSearching) searchQuery = ""
                        }) {
                            Icon(
                                Icons.Default.Search,
                                contentDescription = "Search",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (authedUser != null && !isSearching) {
                            Box(
                                modifier = Modifier
                                    .padding(end = 12.dp)
                                    .clip(CircleShape)
                                    .clickable { selectedTabIndex = 4 }
                            ) {
                                AvatarView(
                                    name = authedUser.displayName,
                                    seed = authedUser.avatarSeed,
                                    size = 34.dp,
                                    isOnline = true,
                                    photoPath = authedUser.avatarPhotoPath
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = glassHeaderColor(isDark)
                    )
                )
            },
            bottomBar = {
                Surface(
                    color = glassHeaderColor(isDark),
                    border = BorderStroke(0.5.dp, glassBorderBrush(isDark))
                ) {
                    NavigationBar(
                        containerColor = Color.Transparent,
                        tonalElevation = 0.dp
                    ) {
                        val totalUnread = conversations.sumOf { it.unreadCount }
                        val myId = authedUser?.uid ?: ""
                        val unviewedStatuses = statuses.count { it.ownerId != myId && !it.isViewed }

                        NavigationBarItem(
                            selected = selectedTabIndex == 0,
                            onClick = { selectedTabIndex = 0 },
                            icon = {
                                if (totalUnread > 0) {
                                    BadgedBox(badge = { Badge { Text("$totalUnread") } }) {
                                        Icon(Icons.Default.Chat, contentDescription = "Chats")
                                    }
                                } else {
                                    Icon(Icons.Default.Chat, contentDescription = "Chats")
                                }
                            },
                            label = { Text("Chats") },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = ConnectTeal,
                                selectedTextColor = ConnectTeal,
                                indicatorColor = ConnectTeal.copy(alpha = 0.18f)
                            )
                        )

                        NavigationBarItem(
                            selected = selectedTabIndex == 1,
                            onClick = { selectedTabIndex = 1 },
                            icon = {
                                if (unviewedStatuses > 0) {
                                    BadgedBox(badge = { Badge { Text("$unviewedStatuses") } }) {
                                        Icon(Icons.Default.DonutLarge, contentDescription = "Status")
                                    }
                                } else {
                                    Icon(Icons.Default.DonutLarge, contentDescription = "Status")
                                }
                            },
                            label = { Text("Status") },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = ConnectTeal,
                                selectedTextColor = ConnectTeal,
                                indicatorColor = ConnectTeal.copy(alpha = 0.18f)
                            )
                        )

                        NavigationBarItem(
                            selected = selectedTabIndex == 2,
                            onClick = { selectedTabIndex = 2 },
                            icon = { Icon(Icons.Default.Call, contentDescription = "Calls") },
                            label = { Text("Calls") },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = ConnectTeal,
                                selectedTextColor = ConnectTeal,
                                indicatorColor = ConnectTeal.copy(alpha = 0.18f)
                            )
                        )

                        NavigationBarItem(
                            selected = selectedTabIndex == 3,
                            onClick = { selectedTabIndex = 3 },
                            icon = { Icon(Icons.Default.Shield, contentDescription = "Vault") },
                            label = { Text("Vault") },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = ConnectVaultGold,
                                selectedTextColor = ConnectVaultGold,
                                indicatorColor = ConnectVaultGold.copy(alpha = 0.18f)
                            )
                        )

                        NavigationBarItem(
                            selected = selectedTabIndex == 4,
                            onClick = { selectedTabIndex = 4 },
                            icon = { Icon(Icons.Default.Settings, contentDescription = "Settings") },
                            label = { Text("Settings") },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = ConnectTeal,
                                selectedTextColor = ConnectTeal,
                                indicatorColor = ConnectTeal.copy(alpha = 0.18f)
                            )
                        )
                    }
                }
            },
            floatingActionButton = {
                when (selectedTabIndex) {
                    0 -> {
                        FloatingActionButton(
                            onClick = { showNewChatDialog = true },
                            containerColor = ConnectTeal,
                            contentColor = Color.White,
                            shape = RoundedCornerShape(18.dp)
                        ) {
                            Icon(Icons.Default.Chat, contentDescription = "New Chat")
                        }
                    }
                    1 -> {
                        FloatingActionButton(
                            onClick = { openStatusCreatorTrigger++ },
                            containerColor = ConnectTeal,
                            contentColor = Color.White,
                            shape = RoundedCornerShape(18.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Add Status")
                        }
                    }
                    2 -> {
                        FloatingActionButton(
                            onClick = { showNewChatDialog = true },
                            containerColor = ConnectTeal,
                            contentColor = Color.White,
                            shape = RoundedCornerShape(18.dp)
                        ) {
                            Icon(Icons.Default.Call, contentDescription = "New Call")
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (selectedTabIndex) {
                    0 -> ChatsTabContent(
                        conversations = conversations.filter {
                            searchQuery.isEmpty() ||
                                it.contactName.contains(searchQuery, ignoreCase = true) ||
                                it.contactPhoneOrHandle.contains(searchQuery, ignoreCase = true)
                        },
                        incomingLiveDrafts = incomingLiveDrafts,
                        showArchived = showArchivedChats,
                        onToggleArchived = { showArchivedChats = !showArchivedChats },
                        onConversationClick = { conv ->
                            if (conv.isLocked) {
                                chatPendingUnlockOpen = conv
                            } else {
                                onNavigate(ChatDetail(conv.id, conv.contactId, conv.contactName))
                            }
                        },
                        onConversationLongClick = { conv ->
                            selectedChatForMenu = conv
                        }
                    )
                    1 -> {
                        val myId = authedUser?.uid ?: ""
                        val savedContactsCount = remember(contacts, myId) {
                            contacts.count {
                                it.isSaved && it.id != myId &&
                                    it.id !in setOf("c_sarah", "c_connect_team", "c_alex")
                            }
                        }
                        StatusTabContent(
                            myUserId = myId,
                            myName = authedUser?.displayName ?: "You",
                            myAvatarSeed = authedUser?.avatarSeed ?: myId,
                            myAvatarPhotoPath = authedUser?.avatarPhotoPath,
                            savedContactsCount = savedContactsCount,
                            statuses = statuses,
                            openCreatorTrigger = openStatusCreatorTrigger,
                            onCreateTextStatus = { text, bgHex ->
                                val item = repository.createMyStatus(
                                    mediaType = StatusMediaType.TEXT,
                                    textContent = text,
                                    backgroundColorHex = bgHex
                                )
                                relayManager.publishStatusToSavedContacts(item)
                            },
                            onCreateMediaStatus = { info, caption ->
                                val mediaType = if (info.messageType == MessageType.VIDEO) {
                                    StatusMediaType.VIDEO
                                } else {
                                    StatusMediaType.IMAGE
                                }
                                val item = repository.createMyStatus(
                                    mediaType = mediaType,
                                    caption = caption,
                                    mediaLocalPath = info.localPath,
                                    mediaMimeType = info.mimeType,
                                    mediaSizeBytes = info.sizeBytes,
                                    mediaDurationSeconds = info.durationSeconds
                                )
                                relayManager.publishStatusToSavedContacts(item)
                            },
                            onMarkStatusViewed = { statusId ->
                                scope.launch { repository.markStatusViewed(statusId) }
                            },
                            onDeleteMyStatus = { statusId ->
                                scope.launch {
                                    repository.deleteMyStatus(statusId)
                                    relayManager.revokeStatusFromSavedContacts(statusId)
                                }
                            },
                            onReplyToStatus = { ownerId, ownerName, replyText ->
                                scope.launch {
                                    val contact = repository.getContact(ownerId)
                                    val convId = if (contact != null) {
                                        repository.startOrGetConversation(contact)
                                    } else {
                                        "conv_$ownerId"
                                    }
                                    val msg = repository.sendMessage(
                                        conversationId = convId,
                                        recipientId = ownerId,
                                        content = "Replied to $ownerName's status: $replyText",
                                        type = MessageType.TEXT
                                    )
                                    relayManager.sendTransitMessage(msg, ownerId)
                                }
                            }
                        )
                    }
                    2 -> CallsTabContent(
                        calls = callRecords,
                        onCallClick = { record ->
                            runWithCallPermissions(record.callType) {
                                callManager.startCall(record.contactId, record.contactName, record.contactAvatarSeed, record.callType)
                                if (record.callType == CallType.VIDEO) {
                                    onNavigate(VideoCall(record.contactId, record.contactName))
                                } else {
                                    onNavigate(AudioCall(record.contactId, record.contactName))
                                }
                            }
                        }
                    )
                    3 -> VaultTabContent(
                        storageStats = storageStats,
                        onClearCache = {
                            scope.launch { repository.clearDeviceData() }
                        },
                        onReseedSampleData = {
                            scope.launch { repository.seedSampleData() }
                        }
                    )
                    4 -> SettingsTabContent(
                        firebaseStatus = firebaseStatus,
                        authState = authState,
                        appLockManager = appLockManager,
                        chatPreferences = chatPreferences,
                        isAppLockEnabled = isAppLockEnabled,
                        hasPinSet = hasPinSet,
                        defaultRealtimeText = defaultRealtimeText,
                        onUpdateProfile = { name, status, email, phone, seed ->
                            authManager.updateProfile(name, status, email, phone, seed)
                        },
                        onUpdateProfilePhoto = { uri ->
                            authManager.updateProfilePhoto(uri)
                        },
                        onUpdateName = { newName -> authManager.updateDisplayName(newName) },
                        onUpdateContactIds = { newEmail, newPhone ->
                            authManager.updateSecondaryContactInfo(newEmail, newPhone)
                        },
                        onSignOut = {
                            relayManager.onUserSignedOut()
                            authManager.signOut()
                        },
                        onDeleteAccount = {
                            authManager.deleteAccount(
                                onDeleteFirebaseData = { uid ->
                                    relayManager.deleteCurrentUserFromFirebase(uid)
                                },
                                onClearLocalLock = {
                                    appLockManager.clearLockData()
                                    chatPreferences.clearAll()
                                },
                                onResult = { success, errorMsg ->
                                    if (!success && !errorMsg.isNullOrBlank()) {
                                        deleteAccountError = errorMsg
                                    }
                                }
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun ChatsTabContent(
    conversations: List<Conversation>,
    incomingLiveDrafts: Map<String, LiveTextDraft> = emptyMap(),
    showArchived: Boolean = false,
    onToggleArchived: () -> Unit = {},
    onConversationClick: (Conversation) -> Unit,
    onConversationLongClick: (Conversation) -> Unit = {}
) {
    val archivedConvs = remember(conversations) { conversations.filter { it.isArchived } }
    val activeConvs = remember(conversations) { conversations.filter { !it.isArchived } }

    if (conversations.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    Icons.Default.Chat,
                    contentDescription = null,
                    modifier = Modifier.size(64.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "No conversations yet",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Tap the + button to find friends by Email or Mobile",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 4.dp)
        ) {
            if (archivedConvs.isNotEmpty()) {
                item(key = "archived_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onToggleArchived)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(ConnectTeal.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Archive,
                                contentDescription = "Archived",
                                tint = ConnectTeal,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Text(
                            text = "Archived (${archivedConvs.size})",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = if (showArchived) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                }

                if (showArchived) {
                    items(archivedConvs, key = { "arch_${it.id}" }) { conv ->
                        ConversationRowItem(
                            conv = conv,
                            liveDraft = incomingLiveDrafts[conv.contactId],
                            onClick = { onConversationClick(conv) },
                            onLongClick = { onConversationLongClick(conv) }
                        )
                    }
                    item(key = "archived_footer") {
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    }
                }
            }

            items(activeConvs, key = { it.id }) { conv ->
                ConversationRowItem(
                    conv = conv,
                    liveDraft = incomingLiveDrafts[conv.contactId],
                    onClick = { onConversationClick(conv) },
                    onLongClick = { onConversationLongClick(conv) }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ConversationRowItem(
    conv: Conversation,
    liveDraft: LiveTextDraft? = null,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {}
) {
    val timeFormatter = remember { SimpleDateFormat("hh:mm a", Locale.getDefault()) }
    val formattedTime = timeFormatter.format(Date(conv.lastMessageTimestamp))

    GlassCard(
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(18.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AvatarView(
                name = conv.contactName,
                seed = conv.contactId,
                size = 52.dp,
                isOnline = conv.isOnline
            )

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = conv.contactName,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = formattedTime,
                        fontSize = 12.sp,
                        color = if (conv.unreadCount > 0) ConnectTeal else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!conv.isLocked && liveDraft != null) {
                        Icon(
                            Icons.Default.Bolt,
                            contentDescription = "Live",
                            tint = ConnectTeal,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                    } else if (!conv.isLocked) {
                        when (conv.lastMessageStatus) {
                            MessageStatus.SENT, MessageStatus.SENDING -> {
                                Icon(
                                    Icons.Default.Done,
                                    contentDescription = null,
                                    tint = ConnectCheckmarkGray,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            MessageStatus.DELIVERED -> {
                                Icon(
                                    Icons.Default.DoneAll,
                                    contentDescription = null,
                                    tint = ConnectCheckmarkGray,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            MessageStatus.READ -> {
                                Icon(
                                    Icons.Default.DoneAll,
                                    contentDescription = null,
                                    tint = ConnectCheckmarkBlue,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                        }
                    } else {
                        Icon(
                            Icons.Default.Lock,
                            contentDescription = "Locked",
                            tint = ConnectVaultGold,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                    }

                    Text(
                        text = when {
                            conv.isLocked -> "Locked chat • Tap to unlock"
                            liveDraft != null -> "Live: ${liveDraft.text}"
                            else -> conv.lastMessage
                        },
                        fontSize = 14.sp,
                        color = if (!conv.isLocked && liveDraft != null) ConnectTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    if (conv.isPinned) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            Icons.Default.PushPin,
                            contentDescription = "Pinned",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    if (conv.unreadCount > 0) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(ConnectTeal),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = conv.unreadCount.toString(),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }

                    IconButton(
                        onClick = onLongClick,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            Icons.Default.MoreVert,
                            contentDescription = "Chat Options",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CallsTabContent(
    calls: List<CallRecord>,
    onCallClick: (CallRecord) -> Unit
) {
    if (calls.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "No call logs yet",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    } else {
        val dateFormatter = remember { SimpleDateFormat("MMM dd, hh:mm a", Locale.getDefault()) }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 8.dp)
        ) {
            items(calls, key = { it.id }) { call ->
                GlassCard(
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { onCallClick(call) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AvatarView(
                            name = call.contactName,
                            seed = call.contactAvatarSeed,
                            size = 48.dp,
                            showOnlineBadge = false
                        )

                        Spacer(modifier = Modifier.width(14.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = call.contactName,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (call.direction == CallDirection.MISSED) ConnectMissedRed else MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val (dirIcon, dirTint) = when (call.direction) {
                                    CallDirection.INCOMING -> Icons.Default.CallReceived to ConnectOnlineGreen
                                    CallDirection.OUTGOING -> Icons.Default.CallMade to ConnectOnlineGreen
                                    CallDirection.MISSED -> Icons.Default.CallMissed to ConnectMissedRed
                                }
                                Icon(dirIcon, contentDescription = null, tint = dirTint, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = dateFormatter.format(Date(call.timestamp)),
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        IconButton(onClick = { onCallClick(call) }) {
                            Icon(
                                imageVector = if (call.callType == CallType.VIDEO) Icons.Default.Videocam else Icons.Default.Call,
                                contentDescription = "Call",
                                tint = ConnectTeal
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun VaultTabContent(
    storageStats: StorageStats,
    onClearCache: () -> Unit,
    onReseedSampleData: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            // Hero Zero-Knowledge Card
            GlassCard(
                shape = RoundedCornerShape(22.dp),
                elevated = true
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(ConnectVaultGold.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Shield,
                                contentDescription = null,
                                tint = ConnectVaultGold,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Zero-Cloud Local Storage",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Strict On-Device Privacy Architecture",
                                fontSize = 12.sp,
                                color = ConnectTeal
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = "Connect guarantees that your chat histories, attachments, contacts, and logs reside solely inside your smartphone's SQLite vault. Firebase is operated strictly as an ephemeral transit bus that deletes payloads the moment they reach your device.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 18.sp
                    )
                }
            }
        }

        item {
            Text(
                text = "Live Storage Verification",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                VaultMetricTile(
                    title = "Messages on Device",
                    value = "${storageStats.totalMessagesOnDevice}",
                    icon = Icons.Default.Chat,
                    accent = ConnectTeal,
                    modifier = Modifier.weight(1f)
                )
                VaultMetricTile(
                    title = "Conversations",
                    value = "${storageStats.totalConversations}",
                    icon = Icons.Outlined.ChatBubbleOutline,
                    accent = Color(0xFF027EB5),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val dbSizeKb = (storageStats.databaseSizeBytes / 1024.0)
                VaultMetricTile(
                    title = "Database On Disk",
                    value = String.format("%.1f KB", dbSizeKb),
                    icon = Icons.Default.Storage,
                    accent = Color(0xFF8E24AA),
                    modifier = Modifier.weight(1f)
                )
                VaultMetricTile(
                    title = "Cloud Retention",
                    value = "0 Bytes",
                    icon = Icons.Default.CloudOff,
                    accent = ConnectOnlineGreen,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Storage & Privacy Controls",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        }

        item {
            GlassCard(
                shape = RoundedCornerShape(20.dp)
            ) {
                Column {
                    VaultActionRow(
                        title = "Reseed Sample Test Data",
                        subtitle = "Restore initial encrypted conversations and contacts",
                        icon = Icons.Default.Refresh,
                        tint = ConnectTeal,
                        onClick = onReseedSampleData
                    )
                    HorizontalDivider()
                    VaultActionRow(
                        title = "Shred & Purge Local Data",
                        subtitle = "Permanently wipe all messages, calls, and vacuum database",
                        icon = Icons.Default.DeleteSweep,
                        tint = ConnectMissedRed,
                        onClick = onClearCache
                    )
                }
            }
        }
    }
}

@Composable
fun VaultMetricTile(
    title: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    modifier: Modifier = Modifier
) {
    GlassCard(
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(text = value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text(text = title, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun VaultActionRow(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(text = subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun SettingsTabContent(
    firebaseStatus: FirebaseConnectionStatus,
    authState: AuthState = AuthState.Unauthenticated,
    appLockManager: AppLockManager? = null,
    chatPreferences: ChatPreferences? = null,
    isAppLockEnabled: Boolean = false,
    hasPinSet: Boolean = false,
    defaultRealtimeText: Boolean = false,
    onUpdateProfile: (name: String, status: String, email: String?, phone: String?, avatarSeed: String) -> Unit = { _, _, _, _, _ -> },
    onUpdateProfilePhoto: (Uri?) -> Unit = {},
    onUpdateName: (String) -> Unit = {},
    onUpdateContactIds: (email: String?, phone: String?) -> Unit = { _, _ -> },
    onSignOut: () -> Unit = {},
    onDeleteAccount: () -> Unit = {}
) {
    val authed = authState as? AuthState.Authenticated
    val displayName = authed?.displayName ?: "Connect User"
    val statusMessage = authed?.statusMessage ?: "🔒 Storing chats strictly on this device"
    val userEmail = authed?.email.orEmpty()
    val userPhone = authed?.phoneNumber.orEmpty()
    val handle = userEmail.ifBlank { userPhone }.ifBlank { "Local Account" }
    val uid = authed?.uid ?: "Not signed in"
    val currentAvatarSeed = authed?.avatarSeed ?: uid
    val avatarPhotoPath = authed?.avatarPhotoPath

    var showEditProfileDialog by remember { mutableStateOf(false) }
    var showEditNameDialog by remember { mutableStateOf(false) }
    var showEditIdsDialog by remember { mutableStateOf(false) }
    var showSetPinDialog by remember { mutableStateOf(false) }
    var enableLockAfterPin by remember { mutableStateOf(false) }
    var showDeleteAccountConfirm by remember { mutableStateOf(false) }
    var showPrivacyPolicyDialog by remember { mutableStateOf(false) }
    var nameDraft by remember(displayName) { mutableStateOf(displayName) }
    var statusDraft by remember(statusMessage) { mutableStateOf(statusMessage) }
    var emailDraft by remember(userEmail) { mutableStateOf(userEmail) }
    var phoneDraft by remember(userPhone) { mutableStateOf(userPhone) }
    var avatarSeedDraft by remember(currentAvatarSeed) { mutableStateOf(currentAvatarSeed) }
    var copiedLabel by remember { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val isBgServiceRunning by ConnectBackgroundService.isRunning.collectAsStateWithLifecycle()
    val wakeOnMessage by (chatPreferences?.wakeScreenOnMessage?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf(true) })
    val showLockscreenPreview by (chatPreferences?.showLockscreenPreview?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf(true) })

    var hasNotifPerm by remember { mutableStateOf(PermissionUtils.hasNotificationPermission(context)) }
    var hasFullScreenPerm by remember { mutableStateOf(PermissionUtils.canUseFullScreenIntent(context)) }
    var isBatteryUnrestricted by remember { mutableStateOf(PermissionUtils.isIgnoringBatteryOptimizations(context)) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotifPerm = PermissionUtils.hasNotificationPermission(context)
                hasFullScreenPerm = PermissionUtils.canUseFullScreenIntent(context)
                isBatteryUnrestricted = PermissionUtils.isIgnoringBatteryOptimizations(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPerm = granted || PermissionUtils.hasNotificationPermission(context)
    }

    val profilePhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            onUpdateProfilePhoto(uri)
        }
    }

    val presetAvatarSeeds = remember(uid) {
        listOf(uid, "emerald_0", "ocean_1", "violet_2", "rose_3", "amber_4", "indigo_6")
    }

    if (showEditProfileDialog) {
        AlertDialog(
            onDismissRequest = { showEditProfileDialog = false },
            title = { Text("Edit Profile", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        AvatarView(
                            name = nameDraft.ifBlank { displayName },
                            seed = avatarSeedDraft,
                            size = 64.dp,
                            isOnline = true,
                            photoPath = avatarPhotoPath
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = {
                                    profilePhotoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.CameraAlt, contentDescription = null, tint = ConnectTeal, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Change Photo", fontSize = 12.sp, color = ConnectTeal)
                            }
                            if (!avatarPhotoPath.isNullOrBlank()) {
                                TextButton(
                                    onClick = { onUpdateProfilePhoto(null) },
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                                ) {
                                    Text("Remove Photo", fontSize = 11.sp, color = ConnectMissedRed)
                                }
                            }
                        }
                    }

                    Text(
                        text = "Avatar Theme Color",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        presetAvatarSeeds.forEach { seedOption ->
                            val swatchColor = getAvatarColor(seedOption)
                            val isSelected = avatarSeedDraft == seedOption
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(swatchColor)
                                    .border(
                                        width = if (isSelected) 2.5.dp else 1.dp,
                                        color = if (isSelected) Color.White else Color.White.copy(alpha = 0.25f),
                                        shape = CircleShape
                                    )
                                    .clickable { avatarSeedDraft = seedOption },
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Icon(
                                        Icons.Default.Check,
                                        contentDescription = "Selected",
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = nameDraft,
                        onValueChange = { nameDraft = it },
                        label = { Text("Display Name") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ConnectTeal),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = statusDraft,
                        onValueChange = { if (it.length <= 200) statusDraft = it },
                        label = { Text("About / Status Bio") },
                        maxLines = 2,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ConnectTeal),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = emailDraft,
                        onValueChange = { emailDraft = it },
                        label = { Text("Searchable Email ID") },
                        placeholder = { Text("name@gmail.com") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ConnectTeal),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = phoneDraft,
                        onValueChange = { phoneDraft = it },
                        label = { Text("Searchable Mobile Number") },
                        placeholder = { Text("+919876543210") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ConnectTeal),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateProfile(nameDraft, statusDraft, emailDraft, phoneDraft, avatarSeedDraft)
                        showEditProfileDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ConnectTeal)
                ) {
                    Text("Save Profile", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditProfileDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showPrivacyPolicyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyPolicyDialog = false },
            title = { Text("Connect Privacy Policy", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "• Zero Cloud Retention: All chats, contacts, and call logs live strictly in your device's SQLite vault.",
                        fontSize = 13.sp
                    )
                    Text(
                        text = "• Ephemeral Relay: Firebase is used only for Auth, searchable User IDs, live typing streams, WebRTC signaling, and transient delivery (deleted right after delivery).",
                        fontSize = 13.sp
                    )
                    Text(
                        text = "• Full Control: Delete any chat, saved contact ID, local vault, or your Connect User ID anytime.",
                        fontSize = 13.sp
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPrivacyPolicyDialog = false
                        runCatching {
                            uriHandler.openUri("https://github.com/babulal85k/Connect/blob/main/PRIVACY_POLICY.md")
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ConnectTeal)
                ) {
                    Text("View Full Policy")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPrivacyPolicyDialog = false }) {
                    Text("Close")
                }
            }
        )
    }

    if (showEditNameDialog) {
        AlertDialog(
            onDismissRequest = { showEditNameDialog = false },
            title = { Text("Display Name") },
            text = {
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it },
                    label = { Text("Your Name") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ConnectTeal)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateName(nameDraft)
                        showEditNameDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ConnectTeal)
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditNameDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showEditIdsDialog) {
        AlertDialog(
            onDismissRequest = { showEditIdsDialog = false },
            title = { Text("Your Searchable Connect IDs") },
            text = {
                Column {
                    Text(
                        text = "Others can find and save your ID by searching your Email ID or Mobile Number. Clear a field to remove a secondary ID.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = emailDraft,
                        onValueChange = { emailDraft = it },
                        label = { Text("Email ID") },
                        placeholder = { Text("name@gmail.com") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ConnectTeal)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = phoneDraft,
                        onValueChange = { phoneDraft = it },
                        label = { Text("Mobile Number") },
                        placeholder = { Text("+919876543210") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ConnectTeal)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateContactIds(emailDraft, phoneDraft)
                        showEditIdsDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ConnectTeal)
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditIdsDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showSetPinDialog && appLockManager != null) {
        PinEntryDialog(
            title = if (hasPinSet) "Change Lock PIN" else "Set Lock PIN",
            subtitle = "Use this 4-6 digit PIN to lock individual chats and the Connect app.",
            isSettingNewPin = true,
            appLockManager = appLockManager,
            onDismiss = {
                showSetPinDialog = false
                enableLockAfterPin = false
            },
            onSuccess = {
                showSetPinDialog = false
                if (enableLockAfterPin) {
                    appLockManager.setAppLockEnabled(true)
                    enableLockAfterPin = false
                }
            }
        )
    }

    if (showDeleteAccountConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteAccountConfirm = false },
            title = { Text("Delete Your Connect User ID?") },
            text = {
                Text("This permanently deletes your Firebase User ID, directory listing, and all local chats and call logs on this device.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteAccountConfirm = false
                        onDeleteAccount()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ConnectMissedRed)
                ) {
                    Text("Delete Permanently")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAccountConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            // User Profile Card (Translucent Glass)
            GlassCard(
                shape = RoundedCornerShape(22.dp),
                elevated = true
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { showEditProfileDialog = true }
                        ) {
                            AvatarView(
                                name = displayName,
                                seed = currentAvatarSeed,
                                size = 66.dp,
                                isOnline = true,
                                photoPath = avatarPhotoPath
                            )
                        }
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = displayName, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = statusMessage,
                                fontSize = 12.sp,
                                color = ConnectTeal,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(text = handle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { showEditProfileDialog = true }) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit Profile", tint = ConnectTeal)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedButton(
                        onClick = { showEditProfileDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ConnectTeal.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, tint = ConnectTeal, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Update Profile (Name, Bio, Photo & IDs)", color = ConnectTeal, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Connect User IDs (Searchable)",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { showEditIdsDialog = true }) {
                            Text("Edit / Add", fontSize = 12.sp, color = ConnectTeal)
                        }
                    }

                    // Email ID Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = "Email ID", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = userEmail.ifBlank { "Tap Edit / Add to link email" },
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (userEmail.isNotBlank()) {
                            IconButton(onClick = {
                                clipboard.setText(AnnotatedString(userEmail))
                                copiedLabel = "email"
                            }) {
                                Icon(
                                    imageVector = if (copiedLabel == "email") Icons.Default.CheckCircle else Icons.Default.ContentCopy,
                                    contentDescription = "Copy Email ID",
                                    tint = ConnectTeal,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Mobile Number Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = "Mobile Number", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = userPhone.ifBlank { "Tap Edit / Add to link mobile no." },
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (userPhone.isNotBlank()) {
                            IconButton(onClick = {
                                clipboard.setText(AnnotatedString(userPhone))
                                copiedLabel = "phone"
                            }) {
                                Icon(
                                    imageVector = if (copiedLabel == "phone") Icons.Default.CheckCircle else Icons.Default.ContentCopy,
                                    contentDescription = "Copy Mobile Number",
                                    tint = ConnectTeal,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (appLockManager != null) {
            item {
                // App & Chat Lock Security Card
                GlassCard(shape = RoundedCornerShape(20.dp)) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = ConnectTeal)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = "App & Chat Lock", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    text = if (isAppLockEnabled) "App locked with PIN / Device Lock" else "Protect app & individual chats",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = isAppLockEnabled,
                                onCheckedChange = { checked ->
                                    if (checked) {
                                        if (hasPinSet) {
                                            appLockManager.setAppLockEnabled(true)
                                        } else {
                                            enableLockAfterPin = true
                                            showSetPinDialog = true
                                        }
                                    } else {
                                        appLockManager.setAppLockEnabled(false)
                                    }
                                },
                                colors = SwitchDefaults.colors(checkedTrackColor = ConnectTeal)
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        HorizontalDivider()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            TextButton(onClick = {
                                enableLockAfterPin = false
                                showSetPinDialog = true
                            }) {
                                Text(
                                    text = if (hasPinSet) "Change Lock PIN" else "Set Lock PIN",
                                    color = ConnectTeal
                                )
                            }
                            if (isAppLockEnabled) {
                                TextButton(onClick = { appLockManager.lockApp() }) {
                                    Text("Lock App Now", color = ConnectVaultGold)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (chatPreferences != null) {
            item {
                GlassCard(shape = RoundedCornerShape(20.dp)) {
                    Row(
                        modifier = Modifier.padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Bolt, contentDescription = null, tint = ConnectTeal)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = "Real-Time Live Text (Default)", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = "Stream typed text live & auto-send without tapping Send",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = defaultRealtimeText,
                            onCheckedChange = { chatPreferences.setDefaultRealtimeText(it) },
                            colors = SwitchDefaults.colors(checkedTrackColor = ConnectTeal)
                        )
                    }
                }
            }

            item {
                GlassCard(shape = RoundedCornerShape(20.dp)) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = ConnectTeal)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = "Background, Alerts & Lockscreen", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "Calls, message sound, wake screen & lockscreen display",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider()
                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Wake Screen on New Message", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                Text(
                                    "Turn screen on when a new chat message arrives",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = wakeOnMessage,
                                onCheckedChange = { chatPreferences.setWakeScreenOnMessage(it) },
                                colors = SwitchDefaults.colors(checkedTrackColor = ConnectTeal)
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Show Chat on Lockscreen", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                Text(
                                    "Display sender & message text on lockscreen",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = showLockscreenPreview,
                                onCheckedChange = { chatPreferences.setShowLockscreenPreview(it) },
                                colors = SwitchDefaults.colors(checkedTrackColor = ConnectTeal)
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        HorizontalDivider()
                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Background Relay Service", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                Text(
                                    if (isBgServiceRunning) "Running for background calls & chats" else "Tap Start to keep active in background",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isBgServiceRunning) {
                                Text("ACTIVE", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ConnectOnlineGreen)
                            } else {
                                TextButton(onClick = { ConnectBackgroundService.start(context) }) {
                                    Text("Start", color = ConnectTeal)
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Notification & Sound Permission", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                Text(
                                    if (hasNotifPerm) "Granted • Tap to manage sounds" else "Required for message & call alerts",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(onClick = {
                                if (!hasNotifPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    PermissionUtils.openNotificationSettings(context)
                                }
                            }) {
                                Text(if (hasNotifPerm) "Sound Settings" else "Allow", color = ConnectTeal)
                            }
                        }

                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Lockscreen Full-Screen Calls", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                    Text(
                                        if (hasFullScreenPerm) "Allowed over lockscreen" else "Allow full-screen incoming calls",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (hasFullScreenPerm) {
                                    Text("ALLOWED", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ConnectOnlineGreen)
                                } else {
                                    TextButton(onClick = { PermissionUtils.openFullScreenIntentSettings(context) }) {
                                        Text("Enable", color = ConnectTeal)
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Unrestricted Background Battery", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                Text(
                                    if (isBatteryUnrestricted) "Unrestricted • Won't sleep" else "Allow so OS won't kill background calls",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isBatteryUnrestricted) {
                                Text("UNRESTRICTED", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ConnectOnlineGreen)
                            } else {
                                TextButton(onClick = { PermissionUtils.requestIgnoreBatteryOptimizations(context) }) {
                                    Text("Allow", color = ConnectTeal)
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            // Firebase Transit Relay Status Card
            GlassCard(shape = RoundedCornerShape(20.dp)) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = "Firebase Server Relay", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.weight(1f))
                        val (statusBadgeColor, statusText) = when (firebaseStatus) {
                            FirebaseConnectionStatus.CONNECTED -> ConnectOnlineGreen to "CONNECTED"
                            FirebaseConnectionStatus.CONNECTING -> ConnectVaultGold to "CONNECTING"
                            FirebaseConnectionStatus.OFFLINE_STANDBY -> ConnectTeal to "LOCAL STANDBY"
                            FirebaseConnectionStatus.DISCONNECTED -> Color.Gray to "OFFLINE"
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(statusBadgeColor.copy(alpha = 0.15f))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(text = statusText, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = statusBadgeColor)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Role: Realtime WebRTC Call Signaling & Ephemeral Message Transit. Payload auto-pruned on client delivery.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            // App Information
            GlassCard(shape = RoundedCornerShape(20.dp)) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(text = "Architecture Details", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(10.dp))
                    ArchitectureDetailRow("Storage Engine", "Local SQLite (connect_device_vault.db)")
                    ArchitectureDetailRow("Audio & Video", "WebRTC 1.3 Unified Plan + STUN")
                    ArchitectureDetailRow("Signaling & Relay", "Firebase Realtime Database (Transit)")
                    ArchitectureDetailRow("Cloud Retention", "0% (Zero server storage)")
                }
            }
        }

        item {
            // About & Developer Details
            GlassCard(shape = RoundedCornerShape(20.dp)) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Info, contentDescription = null, tint = ConnectTeal)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(text = "About & Developer", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    ArchitectureDetailRow("App Name", "Connect (Device-Only Messenger)")
                    ArchitectureDetailRow("Version", "1.12")
                    ArchitectureDetailRow("Package", "com.connect.messenger")
                    ArchitectureDetailRow("Developer", "Babu Lal Mandal")

                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider()

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                runCatching { uriHandler.openUri("mailto:madhukarbabulal5@gmail.com") }
                            }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Email, contentDescription = null, tint = ConnectTeal, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = "Contact Developer", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text(text = "madhukarbabulal5@gmail.com", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                runCatching { uriHandler.openUri("https://github.com/babulal85k/Connect") }
                            }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Code, contentDescription = null, tint = ConnectTeal, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = "Source Repository (GitHub)", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text(text = "github.com/babulal85k/Connect", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showPrivacyPolicyDialog = true }
                            .padding(top = 10.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.PrivacyTip, contentDescription = null, tint = ConnectTeal, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = "Privacy Policy", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text(text = "Zero cloud retention & data controls", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        item {
            OutlinedButton(
                onClick = onSignOut,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Logout,
                    contentDescription = null,
                    tint = ConnectMissedRed,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Sign Out",
                    color = ConnectMissedRed,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        item {
            Button(
                onClick = { showDeleteAccountConfirm = true },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ConnectMissedRed.copy(alpha = 0.14f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Icon(
                    Icons.Default.DeleteForever,
                    contentDescription = null,
                    tint = ConnectMissedRed,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Delete My Connect User ID",
                    color = ConnectMissedRed,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
fun ArchitectureDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text = value, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
    }
}
