package com.connect.chat.ui.chat

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.view.LayoutInflater
import android.view.TextureView
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.connect.chat.ConnectApp
import com.connect.chat.R
import com.connect.chat.data.local.LocalMediaManager
import com.connect.chat.data.local.StoredMediaInfo
import com.connect.chat.data.local.VoiceNotePlayer
import com.connect.chat.data.local.VoiceNoteRecorder
import com.connect.chat.data.local.models.CallType
import com.connect.chat.data.local.models.Message
import com.connect.chat.data.local.models.MessageStatus
import com.connect.chat.data.local.models.MessageType
import com.connect.chat.ui.common.AvatarView
import com.connect.chat.ui.common.PermissionUtils
import com.connect.chat.ui.common.PinEntryDialog
import com.connect.chat.ui.theme.ConnectAmbientBackground
import com.connect.chat.ui.theme.ConnectCheckmarkBlue
import com.connect.chat.ui.theme.ConnectCheckmarkGray
import com.connect.chat.ui.theme.ConnectIncomingBubbleDark
import com.connect.chat.ui.theme.ConnectIncomingBubbleLight
import com.connect.chat.ui.theme.ConnectMissedRed
import com.connect.chat.ui.theme.ConnectOutgoingBubbleDark
import com.connect.chat.ui.theme.ConnectOutgoingBubbleLight
import com.connect.chat.ui.theme.ConnectTeal
import com.connect.chat.ui.theme.glassBorderBrush
import com.connect.chat.ui.theme.glassHeaderColor
import com.connect.chat.ui.theme.glassSurfaceColor
import com.connect.chat.ui.theme.isConnectDarkTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class ChatContentFilter(val label: String) {
    ALL("All"),
    MEDIA("Media"),
    VOICE("Voice"),
    FILES("Files")
}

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

    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val voiceRecorder = remember(context) { VoiceNoteRecorder(context.applicationContext, scope) }
    val voicePlayer = remember(context) { VoiceNotePlayer(context.applicationContext, scope) }
    val isRecording by voiceRecorder.isRecording.collectAsStateWithLifecycle()
    val recordingSeconds by voiceRecorder.elapsedSeconds.collectAsStateWithLifecycle()
    val playingMessageId by voicePlayer.playingMessageId.collectAsStateWithLifecycle()
    val playbackProgress by voicePlayer.progress.collectAsStateWithLifecycle()

    var inputText by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(ChatContentFilter.ALL) }
    var isRealtimeMode by remember(conversationId) {
        mutableStateOf(chatPreferences.isRealtimeTextEnabled(conversationId))
    }
    var showAttachmentMenu by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showDeleteChatConfirm by remember { mutableStateOf(false) }
    var showDeleteContactConfirm by remember { mutableStateOf(false) }
    var showLockPinDialog by remember { mutableStateOf(false) }
    var permissionMissingLabel by remember { mutableStateOf<String?>(null) }
    var pendingVisualAction by remember { mutableStateOf<String?>(null) }
    var pendingCameraFilePath by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingCameraAction by rememberSaveable { mutableStateOf<String?>(null) }
    var showQuickCameraMenu by remember { mutableStateOf(false) }
    var previewMediaMessage by remember { mutableStateOf<Message?>(null) }
    var selectedMessageForOptions by remember { mutableStateOf<Message?>(null) }
    var isOptimizingMedia by remember { mutableStateOf(false) }
    var playingVideoMessageId by remember { mutableStateOf<String?>(null) }
    val clipboardManager = LocalClipboardManager.current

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

    fun sendStoredMedia(info: StoredMediaInfo, isVoiceRecording: Boolean = false) {
        val snippet = when (info.messageType) {
            MessageType.IMAGE -> "🖼️ Photo: ${info.fileName} (${LocalMediaManager.formatFileSize(info.sizeBytes)})"
            MessageType.VIDEO -> "🎬 Video: ${info.fileName} (${LocalMediaManager.formatDuration(info.durationSeconds)})"
            MessageType.AUDIO -> if (isVoiceRecording) {
                "🎤 Voice note (${LocalMediaManager.formatDuration(info.durationSeconds)})"
            } else {
                "🎵 Audio: ${info.fileName} (${LocalMediaManager.formatDuration(info.durationSeconds)})"
            }
            MessageType.FILE -> "📎 File: ${info.fileName} (${LocalMediaManager.formatFileSize(info.sizeBytes)})"
            else -> info.fileName
        }
        scope.launch {
            val sentMsg = repository.sendMessage(
                conversationId = conversationId,
                recipientId = contactId,
                content = snippet,
                type = info.messageType,
                mediaDurationSeconds = info.durationSeconds,
                mediaLocalPath = info.localPath,
                mediaFileName = info.fileName,
                mediaMimeType = info.mimeType,
                mediaSizeBytes = info.sizeBytes
            )
            relayManager.sendTransitMessage(sentMsg, contactId)
        }
    }

    fun handlePickedUri(uri: Uri) {
        scope.launch {
            isOptimizingMedia = true
            try {
                val stored = LocalMediaManager.copyUriToLocalVault(context, uri)
                if (stored != null) {
                    if (stored.sizeBytes > LocalMediaManager.MAX_TRANSIT_RAW_BYTES) {
                        Toast.makeText(
                            context,
                            "File (${LocalMediaManager.formatFileSize(stored.sizeBytes)}) exceeds 5.2 MB relay limit even after compression; saved locally only.",
                            Toast.LENGTH_LONG
                        ).show()
                    } else if (stored.originalSizeBytes > stored.sizeBytes + 50_000L) {
                        Toast.makeText(
                            context,
                            "Optimized ${LocalMediaManager.formatFileSize(stored.originalSizeBytes)} → ${LocalMediaManager.formatFileSize(stored.sizeBytes)}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    sendStoredMedia(stored, isVoiceRecording = false)
                } else {
                    Toast.makeText(context, "Unable to read selected file.", Toast.LENGTH_SHORT).show()
                }
            } finally {
                isOptimizingMedia = false
            }
        }
    }

    fun handleCapturedCameraFile(filePath: String?, isVideo: Boolean) {
        if (filePath.isNullOrBlank()) return
        val capturedFile = File(filePath)
        scope.launch {
            isOptimizingMedia = true
            try {
                val stored = LocalMediaManager.ingestCapturedFileToVault(
                    context = context,
                    tempFile = capturedFile,
                    isVideo = isVideo
                )
                if (stored != null) {
                    if (stored.sizeBytes > LocalMediaManager.MAX_TRANSIT_RAW_BYTES) {
                        Toast.makeText(
                            context,
                            "Captured ${if (isVideo) "video" else "photo"} (${LocalMediaManager.formatFileSize(stored.sizeBytes)}) exceeds 5.2 MB relay limit; saved locally only.",
                            Toast.LENGTH_LONG
                        ).show()
                    } else if (stored.originalSizeBytes > stored.sizeBytes + 50_000L) {
                        Toast.makeText(
                            context,
                            "Optimized ${LocalMediaManager.formatFileSize(stored.originalSizeBytes)} → ${LocalMediaManager.formatFileSize(stored.sizeBytes)}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    sendStoredMedia(stored, isVoiceRecording = false)
                } else {
                    Toast.makeText(
                        context,
                        "Unable to save captured ${if (isVideo) "video" else "photo"}.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } finally {
                isOptimizingMedia = false
            }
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
            if (!voiceRecorder.startRecording()) {
                Toast.makeText(context, "Unable to start microphone recording.", Toast.LENGTH_SHORT).show()
            }
        } else {
            permissionMissingLabel = "Microphone permission is required to record Voice Notes."
        }
    }

    val pickPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) handlePickedUri(uri)
    }

    val pickVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) handlePickedUri(uri)
    }

    val pickDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) handlePickedUri(uri)
    }

    val pickAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) handlePickedUri(uri)
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val filePath = pendingCameraFilePath
        pendingCameraFilePath = null
        if (success && !filePath.isNullOrBlank()) {
            handleCapturedCameraFile(filePath, isVideo = false)
        } else if (!filePath.isNullOrBlank()) {
            runCatching { File(filePath).delete() }
        }
    }

    val captureVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CaptureVideo()
    ) { success ->
        val filePath = pendingCameraFilePath
        pendingCameraFilePath = null
        if (success && !filePath.isNullOrBlank()) {
            handleCapturedCameraFile(filePath, isVideo = true)
        } else if (!filePath.isNullOrBlank()) {
            runCatching { File(filePath).delete() }
        }
    }

    fun startCameraCaptureNow(isVideo: Boolean) {
        val (tempFile, uri) = runCatching {
            LocalMediaManager.createCameraCaptureTarget(context, isVideo)
        }.getOrElse {
            Toast.makeText(context, "Unable to prepare camera capture file.", Toast.LENGTH_SHORT).show()
            return
        }
        pendingCameraFilePath = tempFile.absolutePath
        runCatching {
            if (isVideo) {
                captureVideoLauncher.launch(uri)
            } else {
                takePictureLauncher.launch(uri)
            }
        }.onFailure {
            pendingCameraFilePath = null
            runCatching { tempFile.delete() }
            Toast.makeText(context, "No camera app available on this device.", Toast.LENGTH_SHORT).show()
        }
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val action = pendingCameraAction
        pendingCameraAction = null
        if (results.values.all { it }) {
            when (action) {
                "photo" -> startCameraCaptureNow(isVideo = false)
                "video" -> startCameraCaptureNow(isVideo = true)
            }
        } else {
            permissionMissingLabel = "Camera permission is required to capture photos and videos."
        }
    }

    fun launchCameraCapture(isVideo: Boolean) {
        showAttachmentMenu = false
        showQuickCameraMenu = false
        if (PermissionUtils.hasCameraPermission(context)) {
            startCameraCaptureNow(isVideo = isVideo)
        } else {
            pendingCameraAction = if (isVideo) "video" else "photo"
            cameraPermLauncher.launch(PermissionUtils.cameraPermissions())
        }
    }

    val legacyMediaPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val action = pendingVisualAction
        pendingVisualAction = null
        if (results.values.any { it } || Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            when (action) {
                "photo" -> pickPhotoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                "video" -> pickVideoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
            }
        } else {
            permissionMissingLabel = "Storage permission is needed to attach photos and videos."
        }
    }

    fun launchPhotoPicker() {
        showAttachmentMenu = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU || PermissionUtils.hasMediaAccess(context)) {
            pickPhotoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        } else {
            pendingVisualAction = "photo"
            legacyMediaPermLauncher.launch(PermissionUtils.mediaAndFilePermissions())
        }
    }

    fun launchVideoPicker() {
        showAttachmentMenu = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU || PermissionUtils.hasMediaAccess(context)) {
            pickVideoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
        } else {
            pendingVisualAction = "video"
            legacyMediaPermLauncher.launch(PermissionUtils.mediaAndFilePermissions())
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
        app.activeForegroundConversationId = conversationId
        app.notificationManager.cancelConversationNotification(conversationId)
        onDispose {
            if (app.activeForegroundConversationId == conversationId) {
                app.activeForegroundConversationId = null
            }
            voiceRecorder.stopAndDiscard()
            voicePlayer.stop()
            playingVideoMessageId = null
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

    val mediaCount = remember(messages) {
        messages.count { it.type == MessageType.IMAGE || it.type == MessageType.VIDEO }
    }
    val voiceCount = remember(messages) {
        messages.count { it.type == MessageType.AUDIO }
    }
    val fileCount = remember(messages) {
        messages.count { it.type == MessageType.FILE }
    }

    val filteredMessages = remember(messages, activeFilter) {
        when (activeFilter) {
            ChatContentFilter.ALL -> messages
            ChatContentFilter.MEDIA -> messages.filter { it.type == MessageType.IMAGE || it.type == MessageType.VIDEO }
            ChatContentFilter.VOICE -> messages.filter { it.type == MessageType.AUDIO }
            ChatContentFilter.FILES -> messages.filter { it.type == MessageType.FILE }
        }
    }

    val hasOutgoingLive = activeFilter == ChatContentFilter.ALL && isRealtimeMode && isContactSaved && inputText.isNotBlank()
    val hasIncomingLive = activeFilter == ChatContentFilter.ALL && incomingLiveDraft != null
    val extraLiveCount = (if (hasIncomingLive) 1 else 0) + (if (hasOutgoingLive) 1 else 0)

    LaunchedEffect(filteredMessages.size, extraLiveCount, incomingLiveDraft?.text, inputText, activeFilter) {
        val totalItems = filteredMessages.size + extraLiveCount
        if (totalItems > 0) {
            listState.animateScrollToItem(totalItems - 1)
        }
    }

    if (previewMediaMessage != null) {
        MediaViewerDialog(
            message = previewMediaMessage!!,
            context = context,
            onDismiss = { previewMediaMessage = null }
        )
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

    if (selectedMessageForOptions != null) {
        val targetMsg = selectedMessageForOptions!!
        val isOutgoingTarget = targetMsg.senderId != contactId
        val isDarkSheet = isConnectDarkTheme()
        ModalBottomSheet(
            onDismissRequest = { selectedMessageForOptions = null },
            containerColor = glassSurfaceColor(isDarkSheet, elevated = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = when (targetMsg.type) {
                        MessageType.IMAGE -> targetMsg.mediaFileName ?: "Photo"
                        MessageType.VIDEO -> targetMsg.mediaFileName ?: "Video"
                        MessageType.AUDIO -> targetMsg.mediaFileName ?: "Voice Note"
                        MessageType.FILE -> targetMsg.mediaFileName ?: "File"
                        else -> targetMsg.content.take(80)
                    },
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                // Copy text
                if (targetMsg.content.isNotBlank()) {
                    MessageOptionRow(
                        icon = Icons.Default.ContentCopy,
                        label = "Copy Text",
                        subtitle = "Copy message content to clipboard",
                        tint = ConnectTeal,
                        onClick = {
                            clipboardManager.setText(AnnotatedString(targetMsg.content))
                            Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                            selectedMessageForOptions = null
                        }
                    )
                }

                // Save to device (media, voice, files, or text export)
                if (!targetMsg.mediaLocalPath.isNullOrBlank()) {
                    MessageOptionRow(
                        icon = Icons.Default.Download,
                        label = "Save to Device",
                        subtitle = when (targetMsg.type) {
                            MessageType.IMAGE -> "Export photo to Pictures/Connect"
                            MessageType.VIDEO -> "Export video to Movies/Connect"
                            MessageType.AUDIO -> "Export audio to Music/Connect"
                            else -> "Save file to Downloads/Connect"
                        },
                        tint = ConnectTeal,
                        onClick = {
                            selectedMessageForOptions = null
                            scope.launch {
                                val res = LocalMediaManager.saveMediaToPublicDevice(
                                    context = context,
                                    pathOrUri = targetMsg.mediaLocalPath,
                                    fileName = targetMsg.mediaFileName,
                                    mimeType = targetMsg.mediaMimeType,
                                    messageType = targetMsg.type
                                )
                                Toast.makeText(
                                    context,
                                    res.getOrElse { it.message ?: "Failed to save file" },
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    )

                    MessageOptionRow(
                        icon = Icons.AutoMirrored.Filled.OpenInNew,
                        label = "Open Externally",
                        subtitle = "Open with another app on your device",
                        tint = MaterialTheme.colorScheme.onSurface,
                        onClick = {
                            selectedMessageForOptions = null
                            val opened = LocalMediaManager.openWithSystemViewer(
                                context = context,
                                pathOrUri = targetMsg.mediaLocalPath,
                                mimeType = targetMsg.mediaMimeType
                            )
                            if (!opened) {
                                Toast.makeText(context, "No compatible viewer found.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                } else if (targetMsg.type == MessageType.TEXT && targetMsg.content.isNotBlank()) {
                    MessageOptionRow(
                        icon = Icons.Default.Download,
                        label = "Save Text (.txt)",
                        subtitle = "Save message note to Downloads/Connect",
                        tint = ConnectTeal,
                        onClick = {
                            selectedMessageForOptions = null
                            scope.launch {
                                val senderLabel = if (isOutgoingTarget) "You" else contactName
                                val res = LocalMediaManager.saveTextToPublicDevice(
                                    context = context,
                                    senderName = senderLabel,
                                    timestamp = targetMsg.timestamp,
                                    text = targetMsg.content
                                )
                                Toast.makeText(
                                    context,
                                    res.getOrElse { it.message ?: "Failed to save text" },
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    )
                }

                // Delete for me
                MessageOptionRow(
                    icon = Icons.Default.DeleteOutline,
                    label = "Delete for me",
                    subtitle = "Remove this message from your device only",
                    tint = ConnectMissedRed,
                    onClick = {
                        selectedMessageForOptions = null
                        if (playingMessageId == targetMsg.id) {
                            voicePlayer.stop()
                        }
                        scope.launch {
                            repository.deleteMessageForMe(targetMsg.id, conversationId)
                            Toast.makeText(context, "Deleted for you", Toast.LENGTH_SHORT).show()
                        }
                    }
                )

                // Delete for everyone (all)
                if (isOutgoingTarget && targetMsg.type != MessageType.SYSTEM) {
                    MessageOptionRow(
                        icon = Icons.Default.DeleteForever,
                        label = "Delete for everyone",
                        subtitle = "Delete from your device and remove from $contactName's device",
                        tint = ConnectMissedRed,
                        onClick = {
                            selectedMessageForOptions = null
                            if (playingMessageId == targetMsg.id) {
                                voicePlayer.stop()
                            }
                            scope.launch {
                                repository.deleteMessageForMe(targetMsg.id, conversationId)
                                relayManager.sendRevokeMessage(targetMsg.id, conversationId, contactId)
                                Toast.makeText(context, "Deleted for everyone", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                }
            }
        }
    }

    val isDark = isConnectDarkTheme()
    val bubbleOutgoingColor = if (isDark) ConnectOutgoingBubbleDark else ConnectOutgoingBubbleLight
    val bubbleIncomingColor = if (isDark) ConnectIncomingBubbleDark else ConnectIncomingBubbleLight

    ConnectAmbientBackground {
        Scaffold(
            containerColor = Color.Transparent,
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
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (isContactSaved) "$contactHandle • Online" else "$contactHandle • Save ID to reply & call",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ConnectTeal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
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
                        containerColor = glassHeaderColor(isDark)
                    )
                )
            }
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .imePadding()
            ) {
                // Top Status Strip: Device-Only + Live Send + Content Filter Tabs
                Surface(
                    color = glassSurfaceColor(isDark).copy(alpha = 0.78f),
                    border = BorderStroke(0.5.dp, glassBorderBrush(isDark)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, bottom = 6.dp)
                    ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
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
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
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

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ChatContentFilter.entries.forEach { filter ->
                        val count = when (filter) {
                            ChatContentFilter.ALL -> messages.size
                            ChatContentFilter.MEDIA -> mediaCount
                            ChatContentFilter.VOICE -> voiceCount
                            ChatContentFilter.FILES -> fileCount
                        }
                        val label = if (filter == ChatContentFilter.ALL || count == 0) {
                            filter.label
                        } else {
                            "${filter.label} ($count)"
                        }
                        FilterChip(
                            selected = activeFilter == filter,
                            onClick = { activeFilter = filter },
                            label = {
                                Text(
                                    text = label,
                                    fontSize = 12.sp,
                                    fontWeight = if (activeFilter == filter) FontWeight.SemiBold else FontWeight.Normal
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ConnectTeal.copy(alpha = 0.2f),
                                selectedLabelColor = ConnectTeal
                            ),
                            modifier = Modifier.height(30.dp)
                        )
                    }
                }
            }
            }

            // Message List
            if (filteredMessages.isEmpty() && !hasIncomingLive && !hasOutgoingLive) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(32.dp)
                    ) {
                        Icon(
                            imageVector = when (activeFilter) {
                                ChatContentFilter.MEDIA -> Icons.Default.Image
                                ChatContentFilter.VOICE -> Icons.Default.Mic
                                ChatContentFilter.FILES -> Icons.Default.Description
                                ChatContentFilter.ALL -> Icons.Default.Lock
                            },
                            contentDescription = null,
                            tint = ConnectTeal.copy(alpha = 0.65f),
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = when (activeFilter) {
                                ChatContentFilter.MEDIA -> "No photos or videos yet"
                                ChatContentFilter.VOICE -> "No voice notes or audio yet"
                                ChatContentFilter.FILES -> "No documents or files yet"
                                ChatContentFilter.ALL -> "No messages yet"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Tap + to share photos, videos, documents, or audio files directly from your device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filteredMessages, key = { it.id }) { msg ->
                        val isOutgoing = msg.senderId != contactId
                        val isPlayingThisAudio = playingMessageId == msg.id
                        val isPlayingThisVideo = playingVideoMessageId == msg.id
                        MessageBubbleItem(
                            message = msg,
                            isOutgoing = isOutgoing,
                            outgoingBg = bubbleOutgoingColor,
                            incomingBg = bubbleIncomingColor,
                            isAudioPlaying = isPlayingThisAudio,
                            audioProgress = if (isPlayingThisAudio) playbackProgress else 0f,
                            isVideoPlaying = isPlayingThisVideo,
                            onPlayPauseAudio = {
                                if (msg.mediaLocalPath.isNullOrBlank()) {
                                    Toast.makeText(context, "Audio file is not stored on this device.", Toast.LENGTH_SHORT).show()
                                } else {
                                    playingVideoMessageId = null
                                    voicePlayer.togglePlay(msg.id, msg.mediaLocalPath)
                                }
                            },
                            onToggleInlineVideo = {
                                if (msg.mediaLocalPath.isNullOrBlank()) {
                                    Toast.makeText(context, "Video file is not available on this device.", Toast.LENGTH_SHORT).show()
                                } else if (playingVideoMessageId == msg.id) {
                                    playingVideoMessageId = null
                                } else {
                                    voicePlayer.stop()
                                    playingVideoMessageId = msg.id
                                }
                            },
                            onStopInlineVideo = {
                                if (playingVideoMessageId == msg.id) {
                                    playingVideoMessageId = null
                                }
                            },
                            onOpenMediaViewer = {
                                playingVideoMessageId = null
                                previewMediaMessage = msg
                            },
                            onOpenFileExternally = {
                                val opened = LocalMediaManager.openWithSystemViewer(
                                    context = context,
                                    pathOrUri = msg.mediaLocalPath,
                                    mimeType = msg.mediaMimeType
                                )
                                if (!opened) {
                                    Toast.makeText(
                                        context,
                                        "File not available locally or no compatible viewer installed.",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            onShowOptions = {
                                selectedMessageForOptions = msg
                            }
                        )
                    }

                    val draft = incomingLiveDraft
                    if (activeFilter == ChatContentFilter.ALL && draft != null) {
                        item(key = "live_incoming_${draft.senderId}") {
                            LiveStreamingBubbleItem(
                                text = draft.text,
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
            }

            // Media optimization progress banner
            AnimatedVisibility(visible = isOptimizingMedia) {
                Surface(
                    color = glassSurfaceColor(isDark, elevated = true),
                    border = BorderStroke(0.5.dp, ConnectTeal.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = ConnectTeal
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Optimizing & compressing media before sending...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Attachment Drawer: Camera Photo, Camera Video, Photo, Video, File/Docs, Audio
            AnimatedVisibility(visible = showAttachmentMenu && !isRecording) {
                Surface(
                    shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                    color = glassSurfaceColor(isDark, elevated = true),
                    border = BorderStroke(1.dp, glassBorderBrush(isDark)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 14.dp, horizontal = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            AttachmentActionItem(
                                icon = Icons.Default.PhotoCamera,
                                label = "Take Photo",
                                color = Color(0xFF00BFA5),
                                onClick = { launchCameraCapture(isVideo = false) }
                            )
                            AttachmentActionItem(
                                icon = Icons.Default.Videocam,
                                label = "Record Video",
                                color = Color(0xFFE64A19),
                                onClick = { launchCameraCapture(isVideo = true) }
                            )
                            AttachmentActionItem(
                                icon = Icons.Default.Image,
                                label = "Photo",
                                color = Color(0xFF9C27B0),
                                onClick = { launchPhotoPicker() }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            AttachmentActionItem(
                                icon = Icons.Default.VideoLibrary,
                                label = "Video",
                                color = Color(0xFFFF5722),
                                onClick = { launchVideoPicker() }
                            )
                            AttachmentActionItem(
                                icon = Icons.Default.Description,
                                label = "File / Docs",
                                color = Color(0xFF2196F3),
                                onClick = {
                                    showAttachmentMenu = false
                                    pickDocumentLauncher.launch(arrayOf("*/*"))
                                }
                            )
                            AttachmentActionItem(
                                icon = Icons.Default.AudioFile,
                                label = "Audio",
                                color = Color(0xFFE91E63),
                                onClick = {
                                    showAttachmentMenu = false
                                    pickAudioLauncher.launch(arrayOf("audio/*"))
                                }
                            )
                        }
                    }
                }
            }

            // Bottom Input Bar / Recording Bar / Save ID Banner
            if (!isContactSaved) {
                Surface(
                    color = glassHeaderColor(isDark),
                    border = BorderStroke(0.5.dp, glassBorderBrush(isDark)),
                    shadowElevation = 0.dp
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
            } else if (isRecording) {
                Surface(
                    color = glassHeaderColor(isDark),
                    border = BorderStroke(0.5.dp, glassBorderBrush(isDark)),
                    shadowElevation = 0.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.FiberManualRecord,
                            contentDescription = "Recording",
                            tint = Color(0xFFE53935),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Recording ${LocalMediaManager.formatDuration(recordingSeconds)}",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = { voiceRecorder.stopAndDiscard() }
                        ) {
                            Icon(
                                Icons.Default.DeleteOutline,
                                contentDescription = "Cancel",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Cancel", color = MaterialTheme.colorScheme.error)
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        IconButton(
                            onClick = {
                                val saved = voiceRecorder.stopAndSave()
                                if (saved != null) {
                                    sendStoredMedia(saved, isVoiceRecording = true)
                                } else {
                                    Toast.makeText(context, "Voice note was too short.", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(ConnectTeal)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send Voice Note",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            } else {
                Surface(
                    color = glassHeaderColor(isDark),
                    border = BorderStroke(0.5.dp, glassBorderBrush(isDark)),
                    shadowElevation = 0.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { showAttachmentMenu = !showAttachmentMenu }) {
                            Icon(
                                if (showAttachmentMenu) Icons.Default.Close else Icons.Default.Add,
                                contentDescription = "Attachments",
                                tint = if (showAttachmentMenu) ConnectTeal else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (inputText.isBlank()) {
                            Box {
                                IconButton(
                                    onClick = { showQuickCameraMenu = true }
                                ) {
                                    Icon(
                                        Icons.Default.PhotoCamera,
                                        contentDescription = "Camera Capture",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                DropdownMenu(
                                    expanded = showQuickCameraMenu,
                                    onDismissRequest = { showQuickCameraMenu = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Take Photo") },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Default.PhotoCamera,
                                                contentDescription = null,
                                                tint = ConnectTeal
                                            )
                                        },
                                        onClick = { launchCameraCapture(isVideo = false) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Record Video") },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Default.Videocam,
                                                contentDescription = null,
                                                tint = Color(0xFFE64A19)
                                            )
                                        },
                                        onClick = { launchCameraCapture(isVideo = true) }
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = inputText,
                            onValueChange = { inputText = it },
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 4.dp),
                            placeholder = {
                                Text(
                                    text = if (isRealtimeMode) "Type to send live in real time..." else "Message, media, or file...",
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
                                focusedContainerColor = glassSurfaceColor(isDark),
                                unfocusedContainerColor = glassSurfaceColor(isDark)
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
                                    showAttachmentMenu = false
                                    if (PermissionUtils.hasMicPermission(context)) {
                                        if (!voiceRecorder.startRecording()) {
                                            Toast.makeText(context, "Unable to start microphone recording.", Toast.LENGTH_SHORT).show()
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
                                    else -> "Record Voice Note"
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
}

@Composable
private fun MessageOptionRow(
    icon: ImageVector,
    label: String,
    subtitle: String,
    tint: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = tint.copy(alpha = 0.08f),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = tint
                )
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessageBubbleItem(
    message: Message,
    isOutgoing: Boolean,
    outgoingBg: Color,
    incomingBg: Color,
    isAudioPlaying: Boolean = false,
    audioProgress: Float = 0f,
    isVideoPlaying: Boolean = false,
    onPlayPauseAudio: () -> Unit = {},
    onToggleInlineVideo: () -> Unit = {},
    onStopInlineVideo: () -> Unit = {},
    onOpenMediaViewer: () -> Unit = {},
    onOpenFileExternally: () -> Unit = {},
    onShowOptions: () -> Unit = {}
) {
    val context = LocalContext.current
    val isDark = isConnectDarkTheme()
    val timeFormatter = remember { SimpleDateFormat("hh:mm a", Locale.getDefault()) }
    val formattedTime = timeFormatter.format(Date(message.timestamp))

    val bubbleShape = if (isOutgoing) {
        RoundedCornerShape(topStart = 18.dp, topEnd = 4.dp, bottomStart = 18.dp, bottomEnd = 18.dp)
    } else {
        RoundedCornerShape(topStart = 4.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 18.dp)
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isOutgoing) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            color = if (isOutgoing) outgoingBg else incomingBg,
            shape = bubbleShape,
            border = BorderStroke(
                width = 1.dp,
                color = if (isOutgoing) {
                    ConnectTeal.copy(alpha = if (isDark) 0.28f else 0.35f)
                } else {
                    Color.White.copy(alpha = if (isDark) 0.14f else 0.7f)
                }
            ),
            shadowElevation = 0.dp,
            modifier = Modifier
                .fillMaxWidth(0.84f)
                .clip(bubbleShape)
                .combinedClickable(
                    onClick = {},
                    onLongClick = onShowOptions
                )
        ) {
            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                when (message.type) {
                    MessageType.IMAGE -> {
                        val previewBitmap by produceState<Bitmap?>(initialValue = null, key1 = message.mediaLocalPath) {
                            value = LocalMediaManager.loadPreviewBitmap(context, message.mediaLocalPath, isVideo = false)
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 140.dp, max = 230.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                .combinedClickable(
                                    onClick = { onOpenMediaViewer() },
                                    onLongClick = onShowOptions
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (previewBitmap != null) {
                                Image(
                                    bitmap = previewBitmap!!.asImageBitmap(),
                                    contentDescription = message.mediaFileName ?: "Photo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        Icons.Default.Image,
                                        contentDescription = null,
                                        tint = ConnectTeal,
                                        modifier = Modifier.size(36.dp)
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Tap to view photo",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = message.mediaFileName ?: message.content,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (message.mediaSizeBytes != null) {
                            Text(
                                text = "Photo • ${LocalMediaManager.formatFileSize(message.mediaSizeBytes)}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    MessageType.VIDEO -> {
                        val videoPath = message.mediaLocalPath
                        if (videoPath.isNullOrBlank()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(140.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF10181D))
                                    .combinedClickable(
                                        onClick = {},
                                        onLongClick = onShowOptions
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(16.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Videocam,
                                        contentDescription = null,
                                        tint = ConnectTeal,
                                        modifier = Modifier.size(34.dp)
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "Video unavailable on this device",
                                        fontSize = 12.sp,
                                        color = Color.White.copy(alpha = 0.85f)
                                    )
                                }
                            }
                        } else if (isVideoPlaying) {
                            InlineExoVideoPlayer(
                                path = videoPath,
                                mimeType = message.mediaMimeType,
                                context = context,
                                onPlaybackFinished = onStopInlineVideo,
                                onOpenFullscreen = {
                                    onStopInlineVideo()
                                    onOpenMediaViewer()
                                }
                            )
                        } else {
                            val thumbBitmap by produceState<Bitmap?>(initialValue = null, key1 = videoPath) {
                                value = LocalMediaManager.loadPreviewBitmap(context, videoPath, isVideo = true)
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(190.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF10181D))
                                    .combinedClickable(
                                        onClick = onToggleInlineVideo,
                                        onLongClick = onShowOptions
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (thumbBitmap != null) {
                                    Image(
                                        bitmap = thumbBitmap!!.asImageBitmap(),
                                        contentDescription = message.mediaFileName ?: "Video",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.62f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.PlayArrow,
                                        contentDescription = "Play Video",
                                        tint = Color.White,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                                IconButton(
                                    onClick = onOpenMediaViewer,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.55f))
                                ) {
                                    Icon(
                                        Icons.Default.Fullscreen,
                                        contentDescription = "Fullscreen",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                if (message.mediaDurationSeconds != null) {
                                    Surface(
                                        color = Color.Black.copy(alpha = 0.65f),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(8.dp)
                                    ) {
                                        Text(
                                            text = "🎬 ${LocalMediaManager.formatDuration(message.mediaDurationSeconds)}",
                                            color = Color.White,
                                            fontSize = 11.sp,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = message.mediaFileName ?: message.content,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (message.mediaSizeBytes != null) {
                            Text(
                                text = "Video • ${LocalMediaManager.formatFileSize(message.mediaSizeBytes)}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    MessageType.AUDIO -> {
                        val heights = remember {
                            listOf(8, 14, 18, 12, 6, 16, 10, 18, 14, 8, 12, 16, 10, 14, 6, 15, 11, 9)
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            IconButton(
                                onClick = onPlayPauseAudio,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(ConnectTeal)
                            ) {
                                Icon(
                                    imageVector = if (isAudioPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (isAudioPlaying) "Pause" else "Play",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    heights.forEachIndexed { idx, h ->
                                        val barFraction = idx.toFloat() / heights.size.toFloat()
                                        val isActiveBar = isAudioPlaying && audioProgress >= barFraction
                                        Box(
                                            modifier = Modifier
                                                .width(3.dp)
                                                .height(h.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(
                                                    if (isActiveBar) ConnectTeal
                                                    else ConnectTeal.copy(alpha = 0.38f)
                                                )
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                val durationLabel = message.mediaDurationSeconds?.let {
                                    LocalMediaManager.formatDuration(it)
                                } ?: "Audio"
                                val sizeLabel = message.mediaSizeBytes?.let {
                                    " • ${LocalMediaManager.formatFileSize(it)}"
                                }.orEmpty()
                                val titleLabel = message.mediaFileName?.takeIf { !it.startsWith("voice_") } ?: "Voice note"
                                Text(
                                    text = "$durationLabel • $titleLabel$sizeLabel",
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (!message.mediaLocalPath.isNullOrBlank()) {
                                IconButton(
                                    onClick = onOpenFileExternally,
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.OpenInNew,
                                        contentDescription = "Open externally",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    MessageType.FILE -> {
                        val fileName = message.mediaFileName ?: message.content.removePrefix("📎 File: ").substringBefore(" (")
                        val ext = fileName.substringAfterLast('.', "FILE").uppercase().take(5)
                        val badgeColor = fileBadgeColor(ext)
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .combinedClickable(
                                    onClick = { onOpenFileExternally() },
                                    onLongClick = onShowOptions
                                )
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = badgeColor,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = ext,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = fileName,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    val sizeLabel = LocalMediaManager.formatFileSize(message.mediaSizeBytes)
                                    val mimeShort = message.mediaMimeType?.substringAfter('/')?.uppercase() ?: ext
                                    Text(
                                        text = "$sizeLabel • $mimeShort • Tap to open",
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = "Open File",
                                    tint = ConnectTeal,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    else -> {
                        Text(
                            text = message.content,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = if (!message.mediaLocalPath.isNullOrBlank()) {
                                Modifier.combinedClickable(
                                    onClick = { onOpenFileExternally() },
                                    onLongClick = onShowOptions
                                )
                            } else {
                                Modifier
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.align(Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreHoriz,
                        contentDescription = "Message Options",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onShowOptions)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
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
private fun InlineExoVideoPlayer(
    path: String,
    mimeType: String?,
    context: Context,
    onPlaybackFinished: () -> Unit,
    onOpenFullscreen: () -> Unit
) {
    val videoUri = remember(path) {
        LocalMediaManager.resolvePlayableUri(context, path)
    }

    if (videoUri == null) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF10181D)),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Video file not found locally.", color = Color.White, fontSize = 12.sp)
                Spacer(modifier = Modifier.height(6.dp))
                TextButton(onClick = onPlaybackFinished) {
                    Text("Close", color = ConnectTeal)
                }
            }
        }
        return
    }

    var isPlaying by remember(videoUri) { mutableStateOf(true) }
    var isMuted by remember(videoUri) { mutableStateOf(false) }
    var progress by remember(videoUri) { mutableFloatStateOf(0f) }
    var positionMs by remember(videoUri) { mutableLongStateOf(0L) }
    var durationMs by remember(videoUri) { mutableLongStateOf(0L) }
    var errorMessage by remember(videoUri) { mutableStateOf<String?>(null) }

    val exoPlayer = remember(videoUri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(videoUri))
            repeatMode = Player.REPEAT_MODE_OFF
            prepare()
            playWhenReady = true
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    onPlaybackFinished()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                errorMessage = error.localizedMessage ?: "Unable to play video."
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.setVideoTextureView(null)
            exoPlayer.release()
        }
    }

    LaunchedEffect(exoPlayer, errorMessage) {
        while (errorMessage == null) {
            val dur = exoPlayer.duration.takeIf { it > 0L } ?: 0L
            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
            durationMs = dur
            positionMs = pos
            progress = if (dur > 0L) (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f) else 0f
            delay(250)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(210.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black)
            .clickable {
                if (errorMessage == null) {
                    val nextPlay = !exoPlayer.playWhenReady
                    exoPlayer.playWhenReady = nextPlay
                    isPlaying = nextPlay
                }
            }
    ) {
        if (errorMessage != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = errorMessage ?: "Unable to play video.",
                    color = Color.White,
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = {
                            LocalMediaManager.openWithSystemViewer(
                                context = context,
                                pathOrUri = path,
                                mimeType = mimeType
                            )
                        }
                    ) {
                        Text("Open", color = ConnectTeal)
                    }
                    TextButton(onClick = onPlaybackFinished) {
                        Text("Close", color = Color.White.copy(alpha = 0.8f))
                    }
                }
            }
        } else {
            AndroidView(
                factory = { ctx ->
                    TextureView(ctx).also { tv ->
                        exoPlayer.setVideoTextureView(tv)
                    }
                },
                update = { tv ->
                    exoPlayer.setVideoTextureView(tv)
                },
                onRelease = {
                    exoPlayer.setVideoTextureView(null)
                },
                modifier = Modifier.fillMaxSize()
            )

            // Top-right fullscreen & close controls
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = {
                        isMuted = !isMuted
                        exoPlayer.volume = if (isMuted) 0f else 1f
                    },
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                ) {
                    Icon(
                        imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = if (isMuted) "Unmute" else "Mute",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
                IconButton(
                    onClick = onOpenFullscreen,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                ) {
                    Icon(
                        Icons.Default.Fullscreen,
                        contentDescription = "Fullscreen",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onPlaybackFinished,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Stop Video",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            if (!isPlaying) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(50.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.62f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.PlayArrow,
                        contentDescription = "Resume Video",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.52f))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = LocalMediaManager.formatDuration((positionMs / 1000L).toInt()),
                        color = Color.White,
                        fontSize = 10.sp
                    )
                    Text(
                        text = LocalMediaManager.formatDuration((durationMs / 1000L).toInt()),
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 10.sp
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    color = ConnectTeal,
                    trackColor = Color.White.copy(alpha = 0.25f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                )
            }
        }
    }
}

@Composable
private fun MediaViewerDialog(
    message: Message,
    context: Context,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = Color.Black,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = message.mediaFileName ?: "Media",
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = LocalMediaManager.formatFileSize(message.mediaSizeBytes),
                            color = Color.White.copy(alpha = 0.7f),
                            fontSize = 12.sp
                        )
                    }
                    TextButton(
                        onClick = {
                            val opened = LocalMediaManager.openWithSystemViewer(
                                context = context,
                                pathOrUri = message.mediaLocalPath,
                                mimeType = message.mediaMimeType
                            )
                            if (!opened) {
                                Toast.makeText(context, "Unable to open externally.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            tint = ConnectTeal,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Open", color = ConnectTeal)
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    val path = message.mediaLocalPath
                    if (path.isNullOrBlank()) {
                        Text("Media file is not available locally.", color = Color.White)
                    } else if (message.type == MessageType.VIDEO) {
                        val videoUri = remember(path) {
                            LocalMediaManager.resolvePlayableUri(context, path)
                        }
                        if (videoUri != null) {
                            var playbackError by remember(videoUri) { mutableStateOf<String?>(null) }
                            val exoPlayer = remember(videoUri) {
                                ExoPlayer.Builder(context).build().apply {
                                    setMediaItem(MediaItem.fromUri(videoUri))
                                    prepare()
                                    playWhenReady = true
                                }
                            }
                            DisposableEffect(exoPlayer) {
                                val listener = object : Player.Listener {
                                    override fun onPlayerError(error: PlaybackException) {
                                        playbackError = error.localizedMessage ?: "Unable to play video."
                                    }
                                }
                                exoPlayer.addListener(listener)
                                onDispose {
                                    exoPlayer.removeListener(listener)
                                    exoPlayer.release()
                                }
                            }
                            if (playbackError != null) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(24.dp)
                                ) {
                                    Text(playbackError!!, color = Color.White)
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Button(
                                        onClick = {
                                            LocalMediaManager.openWithSystemViewer(
                                                context = context,
                                                pathOrUri = path,
                                                mimeType = message.mediaMimeType
                                            )
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = ConnectTeal)
                                    ) {
                                        Text("Open in External Player", color = Color.White)
                                    }
                                }
                            } else {
                                AndroidView(
                                    factory = { ctx ->
                                        (LayoutInflater.from(ctx).inflate(R.layout.view_exo_texture_player, null) as PlayerView).apply {
                                            player = exoPlayer
                                            keepScreenOn = true
                                        }
                                    },
                                    update = { playerView ->
                                        if (playerView.player !== exoPlayer) {
                                            playerView.player = exoPlayer
                                        }
                                    },
                                    onRelease = { playerView ->
                                        playerView.player = null
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        } else {
                            Text("Unable to play video.", color = Color.White)
                        }
                    } else {
                        val fullBitmap by produceState<Bitmap?>(initialValue = null, key1 = path) {
                            value = LocalMediaManager.loadPreviewBitmap(context, path, isVideo = false)
                        }
                        if (fullBitmap != null) {
                            Image(
                                bitmap = fullBitmap!!.asImageBitmap(),
                                contentDescription = message.mediaFileName ?: "Photo",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Text("Unable to render image.", color = Color.White)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AttachmentActionItem(
    icon: ImageVector,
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
            modifier = Modifier.fillMaxWidth(0.84f)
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

private fun fileBadgeColor(ext: String): Color = when (ext.uppercase()) {
    "PDF" -> Color(0xFFD32F2F)
    "DOC", "DOCX", "TXT", "RTF" -> Color(0xFF1976D2)
    "XLS", "XLSX", "CSV" -> Color(0xFF2E7D32)
    "PPT", "PPTX" -> Color(0xFFE65100)
    "ZIP", "RAR", "7Z", "TAR" -> Color(0xFF6D4C41)
    "APK" -> Color(0xFF00897B)
    else -> Color(0xFF546E7A)
}
