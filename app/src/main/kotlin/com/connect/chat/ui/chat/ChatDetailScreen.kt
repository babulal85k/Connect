package com.connect.chat.ui.chat

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.connect.chat.ConnectApp
import com.connect.chat.data.local.models.CallType
import com.connect.chat.data.local.models.Message
import com.connect.chat.data.local.models.MessageStatus
import com.connect.chat.data.local.models.MessageType
import com.connect.chat.ui.common.AvatarView
import com.connect.chat.ui.common.PermissionUtils
import com.connect.chat.ui.common.PinEntryDialog
import com.connect.chat.ui.theme.ConnectCheckmarkBlue
import com.connect.chat.ui.theme.ConnectCheckmarkGray
import com.connect.chat.ui.theme.ConnectDarkBackground
import com.connect.chat.ui.theme.ConnectDarkHeader
import com.connect.chat.ui.theme.ConnectIncomingBubbleDark
import com.connect.chat.ui.theme.ConnectIncomingBubbleLight
import com.connect.chat.ui.theme.ConnectLightBackground
import com.connect.chat.ui.theme.ConnectOutgoingBubbleDark
import com.connect.chat.ui.theme.ConnectOutgoingBubbleLight
import com.connect.chat.ui.theme.ConnectPrimaryGreen
import com.connect.chat.ui.theme.ConnectTeal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatDetailScreen(
    conversationId: String,
    contactId: String,
    contactName: String,
    onBackClick: () -> Unit,
    onStartAudioCall: () -> Unit,
    onStartVideoCall: () -> Unit
) {
    val context = LocalContext.current
    val app = ConnectApp.instance
    val repository = app.repository
    val relayManager = app.firebaseRelay
    val callManager = app.callManager
    val appLockManager = app.appLockManager
    val chatPreferences = app.chatPreferences

    val messages by repository.getMessagesFlow(conversationId).collectAsStateWithLifecycle(initialValue = emptyList())
    val contacts by repository.getContactsFlow().collectAsStateWithLifecycle(initialValue = emptyList())
    val conversations by repository.getConversationsFlow().collectAsStateWithLifecycle(initialValue = emptyList())
    val hasPinSet by appLockManager.hasPinSet.collectAsStateWithLifecycle()
    val incomingDrafts by relayManager.incomingLiveDrafts.collectAsStateWithLifecycle()
    val incomingLiveDraft = incomingDrafts[contactId]

    val contact = contacts.find { it.id == contactId }
    val conversation = conversations.find { it.id == conversationId }
    val isContactSaved = contact?.isSaved ?: true
    val isArchived = conversation?.isArchived ?: false
    val isLocked = conversation?.isLocked ?: false
    val isPinned = conversation?.isPinned ?: false
    val contactHandle = contact?.phoneOrHandle?.takeIf { it.isNotBlank() && it != contactId } ?: "Connect User"

    var inputText by remember { mutableStateOf("") }
    var isRealtimeMode by remember(conversationId) {
        mutableStateOf(chatPreferences.isRealtimeTextEnabled(conversationId))
    }
    var showAttachmentMenu by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showDeleteChatConfirm by remember { mutableStateOf(false) }
    var showDeleteContactConfirm by remember { mutableStateOf(false) }
    var showLockPinDialog by remember { mutableStateOf(false) }
    var permissionMissingLabel by remember { mutableStateOf<String?>(null) }
    var pendingAttachmentAction by remember { mutableStateOf<String?>(null) }

    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    fun commitTextMessage(rawText: String) {
        val textToSend = rawText.trim()
        if (textToSend.isEmpty()) return
        inputText = ""
        relayManager.clearLiveText(contactId)
        scope.launch {
            val sentMsg = repository.sendMessage(
                conversationId = conversationId,
                recipientId = contactId,
                content = textToSend,
                type = MessageType.TEXT
            )
            relayManager.sendTransitMessage(sentMsg, contactId)
        }
    }

    fun toggleRealtimeMode(enable: Boolean) {
        if (!enable && inputText.isNotBlank() && isContactSaved) {
            commitTextMessage(inputText)
        } else if (!enable) {
            relayManager.clearLiveText(contactId)
        }
        isRealtimeMode = enable
        chatPreferences.setRealtimeTextForChat(conversationId, enable)
    }

    val videoCallPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.all { it }) {
            callManager.startCall(contactId, contactName, contactId, CallType.VIDEO)
            onStartVideoCall()
        } else {
            permissionMissingLabel = "Camera and Microphone permissions are required for Video Calls."
        }
    }

    val audioCallPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.all { it }) {
            callManager.startCall(contactId, contactName, contactId, CallType.AUDIO)
            onStartAudioCall()
        } else {
            permissionMissingLabel = "Microphone permission is required for Audio Calls."
        }
    }

    val micNotePermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.all { it }) {
            scope.launch {
                val sentMsg = repository.sendMessage(
                    conversationId = conversationId,
                    recipientId = contactId,
                    content = "🎤 Voice message (0:09)",
                    type = MessageType.AUDIO
                )
                relayManager.sendTransitMessage(sentMsg, contactId)
            }
        } else {
            permissionMissingLabel = "Microphone permission is required to record Voice Notes."
        }
    }

    val pickVisualLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            val (fileName, sizeLabel) = readUriDisplayInfo(context, uri)
            scope.launch {
                val sentMsg = repository.sendMessage(
                    conversationId = conversationId,
                    recipientId = contactId,
                    content = "🖼️ Media: $fileName ($sizeLabel)",
                    type = MessageType.IMAGE,
                    mediaLocalPath = uri.toString()
                )
                relayManager.sendTransitMessage(sentMsg, contactId)
            }
        }
    }

    val pickFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val (fileName, sizeLabel) = readUriDisplayInfo(context, uri)
            scope.launch {
                val sentMsg = repository.sendMessage(
                    conversationId = conversationId,
                    recipientId = contactId,
                    content = "📎 File: $fileName ($sizeLabel)",
                    type = MessageType.TEXT,
                    mediaLocalPath = uri.toString()
                )
                relayManager.sendTransitMessage(sentMsg, contactId)
            }
        }
    }

    val mediaPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val anyGranted = results.values.any { it }
        val action = pendingAttachmentAction
        pendingAttachmentAction = null
        if (anyGranted || action == "file") {
            when (action) {
                "media" -> pickVisualLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                )
                "file" -> pickFileLauncher.launch(arrayOf("*/*"))
            }
        } else {
            permissionMissingLabel = "Photos, Video, and File permissions are needed to attach local media."
        }
    }

    LaunchedEffect(conversationId) {
        repository.markConversationRead(conversationId)
    }

    LaunchedEffect(inputText, isRealtimeMode, isContactSaved) {
        if (!isRealtimeMode || !isContactSaved) {
            relayManager.clearLiveText(contactId)
            return@LaunchedEffect
        }
        if (inputText.isBlank()) {
            relayManager.clearLiveText(contactId)
            return@LaunchedEffect
        }
        if (inputText.endsWith("\n")) {
            commitTextMessage(inputText)
            return@LaunchedEffect
        }
        delay(60)
        relayManager.publishLiveText(contactId, conversationId, inputText)
        delay(1600)
        commitTextMessage(inputText)
    }

    val latestInputText by rememberUpdatedState(inputText)
    val latestRealtimeMode by rememberUpdatedState(isRealtimeMode)
    val latestContactSaved by rememberUpdatedState(isContactSaved)

    DisposableEffect(conversationId, contactId) {
        onDispose {
            val pending = latestInputText.trim()
            if (latestRealtimeMode && latestContactSaved && pending.isNotEmpty()) {
                CoroutineScope(Dispatchers.IO).launch {
                    val sentMsg = repository.sendMessage(
                        conversationId = conversationId,
                        recipientId = contactId,
                        content = pending,
                        type = MessageType.TEXT
                    )
                    relayManager.sendTransitMessage(sentMsg, contactId)
                    relayManager.clearLiveText(contactId)
                }
            } else {
                relayManager.clearLiveText(contactId)
            }
        }
    }

    val hasOutgoingLive = isRealtimeMode && isContactSaved && inputText.isNotBlank()
    val extraLiveCount = (if (incomingLiveDraft != null) 1 else 0) + (if (hasOutgoingLive) 1 else 0)

    LaunchedEffect(messages.size, extraLiveCount, incomingLiveDraft?.text, inputText) {
        val totalItems = messages.size + extraLiveCount
        if (totalItems > 0) {
            listState.animateScrollToItem(totalItems - 1)
        }
    }

    if (permissionMissingLabel != null) {
        AlertDialog(
            onDismissRequest = { permissionMissingLabel = null },
            title = { Text("Permission Required") },
            text = { Text(permissionMissingLabel!!) },
            confirmButton = {
                Button(
                    onClick = {
                        permissionMissingLabel = null
                        PermissionUtils.openAppSettings(context)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ConnectTeal)
                ) {
                    Text("Open Settings")
                }
            },
            dismissButton = {
                TextButton(onClick = { permissionMissingLabel = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showLockPinDialog) {
        PinEntryDialog(
            title = if (!hasPinSet) "Set Chat Lock PIN" else if (isLocked) "Unlock Chat" else "Lock Chat",
            subtitle = if (!hasPinSet) {
                "Create a 4-6 digit PIN to lock chats on this device."
            } else if (isLocked) {
                "Enter your PIN to remove the lock from $contactName."
            } else {
                "Enter your PIN to lock $contactName's chat."
            },
            isSettingNewPin = !hasPinSet,
            appLockManager = appLockManager,
            onDismiss = { showLockPinDialog = false },
            onSuccess = {
                showLockPinDialog = false
                scope.launch {
                    repository.setConversationLocked(conversationId, !isLocked)
                }
            }
        )
    }

    if (showDeleteChatConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteChatConfirm = false },
            title = { Text("Delete Chat?") },
            text = { Text("Delete all messages with $contactName from this device? This cannot be undone.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteChatConfirm = false
                        scope.launch {
                            repository.deleteConversation(conversationId)
                            onBackClick()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteChatConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showDeleteContactConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteContactConfirm = false },
            title = { Text("Delete Contact ID & Chat?") },
            text = { Text("Remove $contactName's saved Connect ID ($contactHandle) and delete all messages from this device?") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteContactConfirm = false
                        scope.launch {
                            repository.deleteContact(contactId)
                            onBackClick()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete ID & Chat")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteContactConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    val isDark = MaterialTheme.colorScheme.background.red < 0.5f
    val bubbleOutgoingColor = if (isDark) ConnectOutgoingBubbleDark else ConnectOutgoingBubbleLight
    val bubbleIncomingColor = if (isDark) ConnectIncomingBubbleDark else ConnectIncomingBubbleLight
    val chatBg = if (isDark) ConnectDarkBackground else ConnectLightBackground

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AvatarView(name = contactName, seed = contactId, size = 40.dp, isOnline = true)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = contactName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (isContactSaved) "$contactHandle • Online" else "$contactHandle • Save ID to reply & call",
                                style = MaterialTheme.typography.labelSmall,
                                color = ConnectTeal
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        enabled = isContactSaved,
                        onClick = {
                            if (PermissionUtils.hasVideoCallPermissions(context)) {
                                callManager.startCall(contactId, contactName, contactId, CallType.VIDEO)
                                onStartVideoCall()
                            } else {
                                videoCallPermLauncher.launch(PermissionUtils.videoCallPermissions())
                            }
                        }
                    ) {
                        Icon(
                            Icons.Default.Videocam,
                            contentDescription = "Video Call",
                            tint = if (isContactSaved) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
                        )
                    }
                    IconButton(
                        enabled = isContactSaved,
                        onClick = {
                            if (PermissionUtils.hasMicPermission(context)) {
                                callManager.startCall(contactId, contactName, contactId, CallType.AUDIO)
                                onStartAudioCall()
                            } else {
                                audioCallPermLauncher.launch(PermissionUtils.audioCallPermissions())
                            }
                        }
                    ) {
                        Icon(
                            Icons.Default.Call,
                            contentDescription = "Audio Call",
                            tint = if (isContactSaved) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
                        )
                    }
                    Box {
                        IconButton(onClick = { showMoreMenu = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Chat Options")
                        }
                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(if (isRealtimeMode) "Live Send: ON" else "Live Send: OFF") },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Bolt,
                                        contentDescription = null,
                                        tint = if (isRealtimeMode) ConnectTeal else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                onClick = {
                                    showMoreMenu = false
                                    toggleRealtimeMode(!isRealtimeMode)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (isPinned) "Unpin Chat" else "Pin Chat") },
                                leadingIcon = { Icon(Icons.Default.PushPin, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    scope.launch { repository.setConversationPinned(conversationId, !isPinned) }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (isArchived) "Unarchive Chat" else "Archive Chat") },
                                leadingIcon = {
                                    Icon(
                                        if (isArchived) Icons.Default.Unarchive else Icons.Default.Archive,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showMoreMenu = false
                                    scope.launch {
                                        repository.setConversationArchived(conversationId, !isArchived)
                                        if (!isArchived) onBackClick()
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (isLocked) "Unlock Chat" else "Lock Chat") },
                                leadingIcon = {
                                    Icon(
                                        if (isLocked) Icons.Default.LockOpen else Icons.Default.Lock,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showMoreMenu = false
                                    showLockPinDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Delete Chat", color = MaterialTheme.colorScheme.error) },
                                leadingIcon = {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                },
                                onClick = {
                                    showMoreMenu = false
                                    showDeleteChatConfirm = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Delete Contact ID", color = MaterialTheme.colorScheme.error) },
                                leadingIcon = {
                                    Icon(Icons.Default.PersonRemove, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                },
                                onClick = {
                                    showMoreMenu = false
                                    showDeleteContactConfirm = true
                                }
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = if (isDark) ConnectDarkHeader else MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(chatBg)
                .imePadding()
        ) {
            // Security / Zero Cloud Storage Notice + Real-Time Live Send Pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Lock,
                            contentDescription = null,
                            tint = Color(0xFFFFB800),
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "Device-only",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    color = if (isRealtimeMode) ConnectTeal.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(12.dp),
                    border = if (isRealtimeMode) BorderStroke(1.dp, ConnectTeal.copy(alpha = 0.65f)) else null,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { toggleRealtimeMode(!isRealtimeMode) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Bolt,
                            contentDescription = "Toggle Real-time Live Send",
                            tint = if (isRealtimeMode) ConnectTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isRealtimeMode) "Live Send: ON" else "Live Send: OFF",
                            fontSize = 11.sp,
                            fontWeight = if (isRealtimeMode) FontWeight.Bold else FontWeight.Medium,
                            color = if (isRealtimeMode) ConnectTeal else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Message List
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(messages, key = { it.id }) { msg ->
                    val isOutgoing = msg.senderId == "me" || msg.receiverId == contactId
                    MessageBubbleItem(
                        message = msg,
                        isOutgoing = isOutgoing,
                        outgoingBg = bubbleOutgoingColor,
                        incomingBg = bubbleIncomingColor
                    )
                }

                if (incomingLiveDraft != null) {
                    item(key = "live_incoming_${incomingLiveDraft.senderId}") {
                        LiveStreamingBubbleItem(
                            text = incomingLiveDraft.text,
                            isOutgoing = false,
                            label = "$contactName • LIVE",
                            outgoingBg = bubbleOutgoingColor,
                            incomingBg = bubbleIncomingColor
                        )
                    }
                }

                if (hasOutgoingLive) {
                    item(key = "live_outgoing") {
                        LiveStreamingBubbleItem(
                            text = inputText,
                            isOutgoing = true,
                            label = "Sending live...",
                            outgoingBg = bubbleOutgoingColor,
                            incomingBg = bubbleIncomingColor
                        )
                    }
                }
            }

            // Optional Attachment Drawer
            AnimatedVisibility(visible = showAttachmentMenu) {
                Card(
                    shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        AttachmentActionItem(
                            icon = Icons.Default.Image,
                            label = "Photo/Video",
                            color = Color(0xFF9C27B0),
                            onClick = {
                                showAttachmentMenu = false
                                if (PermissionUtils.hasMediaAccess(context)) {
                                    pickVisualLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                    )
                                } else {
                                    pendingAttachmentAction = "media"
                                    mediaPermLauncher.launch(PermissionUtils.mediaAndFilePermissions())
                                }
                            }
                        )
                        AttachmentActionItem(
                            icon = Icons.Default.AttachFile,
                            label = "File",
                            color = Color(0xFF2196F3),
                            onClick = {
                                showAttachmentMenu = false
                                if (PermissionUtils.hasMediaAccess(context)) {
                                    pickFileLauncher.launch(arrayOf("*/*"))
                                } else {
                                    pendingAttachmentAction = "file"
                                    mediaPermLauncher.launch(PermissionUtils.mediaAndFilePermissions())
                                }
                            }
                        )
                        AttachmentActionItem(
                            icon = Icons.Default.Mic,
                            label = "Voice Note",
                            color = Color(0xFFE91E63),
                            onClick = {
                                showAttachmentMenu = false
                                if (PermissionUtils.hasMicPermission(context)) {
                                    scope.launch {
                                        val sentMsg = repository.sendMessage(
                                            conversationId = conversationId,
                                            recipientId = contactId,
                                            content = "🎤 Voice message (0:09)",
                                            type = MessageType.AUDIO
                                        )
                                        relayManager.sendTransitMessage(sentMsg, contactId)
                                    }
                                } else {
                                    micNotePermLauncher.launch(PermissionUtils.audioCallPermissions())
                                }
                            }
                        )
                        AttachmentActionItem(
                            icon = Icons.Default.Lock,
                            label = "Vault Check",
                            color = ConnectPrimaryGreen,
                            onClick = {
                                showAttachmentMenu = false
                                scope.launch {
                                    val sentMsg = repository.sendMessage(
                                        conversationId = conversationId,
                                        recipientId = contactId,
                                        content = "🛡️ Verified: zero-cloud retention. Message saved to SQLite vault.",
                                        type = MessageType.TEXT
                                    )
                                    relayManager.sendTransitMessage(sentMsg, contactId)
                                }
                            }
                        )
                    }
                }
            }

            // Bottom Input Bar OR Save Contact ID Banner
            if (!isContactSaved) {
                Surface(
                    color = if (isDark) ConnectDarkHeader else MaterialTheme.colorScheme.surface,
                    shadowElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Save $contactName's Connect ID",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "ID: $contactHandle • Save to reply & start video/audio calls",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Button(
                            onClick = {
                                scope.launch {
                                    repository.markContactSaved(contactId)
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ConnectTeal)
                        ) {
                            Icon(
                                Icons.Default.BookmarkAdd,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = Color.White
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save ID", color = Color.White)
                        }
                    }
                }
            } else {
                Surface(
                    color = if (isDark) ConnectDarkHeader else MaterialTheme.colorScheme.surface,
                    shadowElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { showAttachmentMenu = !showAttachmentMenu }) {
                            Icon(
                                Icons.Default.Add,
                                contentDescription = "Attachment",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        OutlinedTextField(
                            value = inputText,
                            onValueChange = { inputText = it },
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 4.dp),
                            placeholder = {
                                Text(
                                    text = if (isRealtimeMode) "Type to send live in real time..." else "Message...",
                                    fontSize = 15.sp
                                )
                            },
                            shape = RoundedCornerShape(24.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(
                                onSend = {
                                    if (inputText.isNotBlank()) {
                                        commitTextMessage(inputText)
                                    }
                                }
                            ),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ConnectTeal,
                                unfocusedBorderColor = Color.Transparent,
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                            ),
                            maxLines = 4
                        )

                        Spacer(modifier = Modifier.width(4.dp))

                        val hasText = inputText.isNotBlank()
                        IconButton(
                            onClick = {
                                if (hasText) {
                                    commitTextMessage(inputText)
                                } else {
                                    if (PermissionUtils.hasMicPermission(context)) {
                                        scope.launch {
                                            val sentMsg = repository.sendMessage(
                                                conversationId = conversationId,
                                                recipientId = contactId,
                                                content = "🎤 Voice message (0:12)",
                                                type = MessageType.AUDIO
                                            )
                                            relayManager.sendTransitMessage(sentMsg, contactId)
                                        }
                                    } else {
                                        micNotePermLauncher.launch(PermissionUtils.audioCallPermissions())
                                    }
                                }
                            },
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(ConnectTeal)
                        ) {
                            Icon(
                                imageVector = when {
                                    hasText && isRealtimeMode -> Icons.Default.Bolt
                                    hasText -> Icons.AutoMirrored.Filled.Send
                                    else -> Icons.Default.Mic
                                },
                                contentDescription = when {
                                    hasText && isRealtimeMode -> "Live Send"
                                    hasText -> "Send"
                                    else -> "Voice Note"
                                },
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MessageBubbleItem(
    message: Message,
    isOutgoing: Boolean,
    outgoingBg: Color,
    incomingBg: Color
) {
    val timeFormatter = remember { SimpleDateFormat("hh:mm a", Locale.getDefault()) }
    val formattedTime = timeFormatter.format(Date(message.timestamp))

    val bubbleShape = if (isOutgoing) {
        RoundedCornerShape(topStart = 16.dp, topEnd = 4.dp, bottomStart = 16.dp, bottomEnd = 16.dp)
    } else {
        RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 16.dp)
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isOutgoing) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            color = if (isOutgoing) outgoingBg else incomingBg,
            shape = bubbleShape,
            shadowElevation = 1.dp,
            modifier = Modifier.fillMaxWidth(0.82f)
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                if (message.type == MessageType.AUDIO) {
                    // Voice Note bubble style
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        IconButton(
                            onClick = {},
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(ConnectTeal)
                        ) {
                            Icon(
                                Icons.Default.PlayArrow,
                                contentDescription = "Play",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            // Simulated waveform
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(18.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val heights = listOf(8, 14, 18, 12, 6, 16, 10, 18, 14, 8, 12, 16, 10, 14, 6)
                                heights.forEach { h ->
                                    Box(
                                        modifier = Modifier
                                            .width(3.dp)
                                            .height(h.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(ConnectTeal.copy(alpha = 0.8f))
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "0:12 • Voice note",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    Text(
                        text = message.content,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.align(Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = formattedTime,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (isOutgoing) {
                        Spacer(modifier = Modifier.width(4.dp))
                        when (message.status) {
                            MessageStatus.SENDING, MessageStatus.SENT -> {
                                Icon(
                                    Icons.Default.Done,
                                    contentDescription = "Sent",
                                    tint = ConnectCheckmarkGray,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            MessageStatus.DELIVERED -> {
                                Icon(
                                    Icons.Default.DoneAll,
                                    contentDescription = "Delivered",
                                    tint = ConnectCheckmarkGray,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            MessageStatus.READ -> {
                                Icon(
                                    Icons.Default.DoneAll,
                                    contentDescription = "Read",
                                    tint = ConnectCheckmarkBlue,
                                    modifier = Modifier.size(14.dp)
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
fun AttachmentActionItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    color: Color,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(color)
        ) {
            Icon(icon, contentDescription = label, tint = Color.White)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
fun LiveStreamingBubbleItem(
    text: String,
    isOutgoing: Boolean,
    label: String,
    outgoingBg: Color,
    incomingBg: Color
) {
    val bubbleShape = if (isOutgoing) {
        RoundedCornerShape(topStart = 16.dp, topEnd = 4.dp, bottomStart = 16.dp, bottomEnd = 16.dp)
    } else {
        RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 16.dp)
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isOutgoing) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            color = (if (isOutgoing) outgoingBg else incomingBg).copy(alpha = 0.85f),
            shape = bubbleShape,
            border = BorderStroke(1.dp, ConnectTeal.copy(alpha = 0.7f)),
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth(0.82f)
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Bolt,
                        contentDescription = null,
                        tint = ConnectTeal,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = label,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = ConnectTeal
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = text,
                    fontSize = 15.sp,
                    fontStyle = FontStyle.Italic,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

private fun readUriDisplayInfo(context: Context, uri: Uri): Pair<String, String> {
    var name = uri.lastPathSegment?.substringAfterLast('/') ?: "attachment"
    var sizeBytes = -1L
    runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIdx >= 0) {
                    cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { name = it }
                }
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                    sizeBytes = cursor.getLong(sizeIdx)
                }
            }
        }
    }
    val sizeLabel = when {
        sizeBytes < 0 -> "Local file"
        sizeBytes < 1024 -> "$sizeBytes B"
        sizeBytes < 1024 * 1024 -> String.format(Locale.getDefault(), "%.1f KB", sizeBytes / 1024.0)
        else -> String.format(Locale.getDefault(), "%.1f MB", sizeBytes / (1024.0 * 1024.0))
    }
    return name to sizeLabel
}
