package com.connect.chat.ui.status

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.view.LayoutInflater
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.toColorInt
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.connect.chat.R
import com.connect.chat.data.local.LocalMediaManager
import com.connect.chat.data.local.StoredMediaInfo
import com.connect.chat.data.local.models.MessageType
import com.connect.chat.data.local.models.StatusItem
import com.connect.chat.data.local.models.StatusMediaType
import com.connect.chat.ui.common.AvatarView
import com.connect.chat.ui.common.PermissionUtils
import com.connect.chat.ui.theme.ConnectMissedRed
import com.connect.chat.ui.theme.ConnectTeal
import com.connect.chat.ui.theme.GlassCard
import com.connect.chat.ui.theme.glassSurfaceColor
import com.connect.chat.ui.theme.isConnectDarkTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

private data class StatusGroup(
    val ownerId: String,
    val ownerName: String,
    val ownerAvatarSeed: String,
    val items: List<StatusItem>,
    val hasUnviewed: Boolean,
    val latestTimestamp: Long
)

private val STATUS_BG_PALETTE = listOf(
    "#00897B",
    "#0F4C5C",
    "#3949AB",
    "#6A1B9A",
    "#AD1457",
    "#2E7D32",
    "#263238"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatusTabContent(
    myUserId: String,
    myName: String,
    myAvatarSeed: String,
    myAvatarPhotoPath: String?,
    savedContactsCount: Int,
    statuses: List<StatusItem>,
    openCreatorTrigger: Int = 0,
    onCreateTextStatus: suspend (text: String, bgHex: String) -> Unit,
    onCreateMediaStatus: suspend (info: StoredMediaInfo, caption: String) -> Unit,
    onMarkStatusViewed: (statusId: String) -> Unit,
    onDeleteMyStatus: (statusId: String) -> Unit,
    onReplyToStatus: (ownerId: String, ownerName: String, replyText: String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDark = isConnectDarkTheme()

    var showCreatorSheet by remember { mutableStateOf(false) }
    var showTextComposer by remember { mutableStateOf(false) }
    var pendingMediaDraft by remember { mutableStateOf<StoredMediaInfo?>(null) }
    var activeViewerGroup by remember { mutableStateOf<StatusGroup?>(null) }
    var isOptimizingMedia by remember { mutableStateOf(false) }
    var permissionMissingLabel by remember { mutableStateOf<String?>(null) }
    var pendingVisualAction by remember { mutableStateOf<String?>(null) }
    var pendingCameraFilePath by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingCameraAction by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(openCreatorTrigger) {
        if (openCreatorTrigger > 0) {
            showCreatorSheet = true
        }
    }

    val myStatuses = remember(statuses, myUserId) {
        statuses.filter { it.ownerId == myUserId }.sortedBy { it.timestamp }
    }

    val contactGroups = remember(statuses, myUserId) {
        statuses
            .filter { it.ownerId != myUserId }
            .groupBy { it.ownerId }
            .map { (ownerId, items) ->
                val sorted = items.sortedBy { it.timestamp }
                val latest = sorted.last()
                StatusGroup(
                    ownerId = ownerId,
                    ownerName = latest.ownerName,
                    ownerAvatarSeed = latest.ownerAvatarSeed,
                    items = sorted,
                    hasUnviewed = sorted.any { !it.isViewed },
                    latestTimestamp = latest.timestamp
                )
            }
            .sortedByDescending { it.latestTimestamp }
    }

    val recentGroups = remember(contactGroups) { contactGroups.filter { it.hasUnviewed } }
    val viewedGroups = remember(contactGroups) { contactGroups.filter { !it.hasUnviewed } }

    fun handlePickedMediaUri(uri: Uri) {
        scope.launch {
            isOptimizingMedia = true
            try {
                val stored = LocalMediaManager.copyUriToLocalVault(context, uri)
                if (stored != null && (stored.messageType == MessageType.IMAGE || stored.messageType == MessageType.VIDEO)) {
                    pendingMediaDraft = stored
                } else {
                    Toast.makeText(context, "Please select an image or video.", Toast.LENGTH_SHORT).show()
                }
            } finally {
                isOptimizingMedia = false
            }
        }
    }

    fun handleCapturedMediaFile(filePath: String?, isVideo: Boolean) {
        if (filePath.isNullOrBlank()) return
        val file = File(filePath)
        scope.launch {
            isOptimizingMedia = true
            try {
                val stored = LocalMediaManager.ingestCapturedFileToVault(context, file, isVideo)
                if (stored != null) {
                    pendingMediaDraft = stored
                } else {
                    Toast.makeText(context, "Unable to process captured media.", Toast.LENGTH_SHORT).show()
                }
            } finally {
                isOptimizingMedia = false
            }
        }
    }

    val pickPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) handlePickedMediaUri(uri)
    }

    val pickVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) handlePickedMediaUri(uri)
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val path = pendingCameraFilePath
        pendingCameraFilePath = null
        if (success && !path.isNullOrBlank()) {
            handleCapturedMediaFile(path, isVideo = false)
        } else if (!path.isNullOrBlank()) {
            runCatching { File(path).delete() }
        }
    }

    val captureVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CaptureVideo()
    ) { success ->
        val path = pendingCameraFilePath
        pendingCameraFilePath = null
        if (success && !path.isNullOrBlank()) {
            handleCapturedMediaFile(path, isVideo = true)
        } else if (!path.isNullOrBlank()) {
            runCatching { File(path).delete() }
        }
    }

    fun startCameraCapture(isVideo: Boolean) {
        val (tempFile, uri) = runCatching {
            LocalMediaManager.createCameraCaptureTarget(context, isVideo)
        }.getOrElse {
            Toast.makeText(context, "Unable to prepare camera capture.", Toast.LENGTH_SHORT).show()
            return
        }
        pendingCameraFilePath = tempFile.absolutePath
        runCatching {
            if (isVideo) captureVideoLauncher.launch(uri) else takePictureLauncher.launch(uri)
        }.onFailure {
            pendingCameraFilePath = null
            runCatching { tempFile.delete() }
            Toast.makeText(context, "No camera app available.", Toast.LENGTH_SHORT).show()
        }
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val action = pendingCameraAction
        pendingCameraAction = null
        if (results.values.all { it }) {
            when (action) {
                "photo" -> startCameraCapture(isVideo = false)
                "video" -> startCameraCapture(isVideo = true)
            }
        } else {
            permissionMissingLabel = "Camera permission is required to capture status photos and videos."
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
            permissionMissingLabel = "Media permission is required to pick photos and videos."
        }
    }

    fun launchCamera(isVideo: Boolean) {
        showCreatorSheet = false
        if (PermissionUtils.hasCameraPermission(context)) {
            startCameraCapture(isVideo)
        } else {
            pendingCameraAction = if (isVideo) "video" else "photo"
            cameraPermLauncher.launch(PermissionUtils.cameraPermissions())
        }
    }

    fun launchGallery(isVideo: Boolean) {
        showCreatorSheet = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU || PermissionUtils.hasMediaAccess(context)) {
            if (isVideo) {
                pickVideoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
            } else {
                pickPhotoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
        } else {
            pendingVisualAction = if (isVideo) "video" else "photo"
            legacyMediaPermLauncher.launch(PermissionUtils.mediaAndFilePermissions())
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

    if (showCreatorSheet) {
        ModalBottomSheet(
            onDismissRequest = { showCreatorSheet = false },
            containerColor = glassSurfaceColor(isDark, elevated = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "New Status Update",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Visible to your $savedContactsCount saved contacts only • Expires in 24h",
                    fontSize = 12.sp,
                    color = ConnectTeal
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                StatusCreatorOptionRow(
                    icon = Icons.Default.Edit,
                    title = "Text Status",
                    subtitle = "Write a colorful text update",
                    accent = ConnectTeal,
                    onClick = {
                        showCreatorSheet = false
                        showTextComposer = true
                    }
                )
                StatusCreatorOptionRow(
                    icon = Icons.Default.PhotoCamera,
                    title = "Take Photo",
                    subtitle = "Capture a photo with your camera",
                    accent = Color(0xFF00BFA5),
                    onClick = { launchCamera(isVideo = false) }
                )
                StatusCreatorOptionRow(
                    icon = Icons.Default.Videocam,
                    title = "Record Video",
                    subtitle = "Record a short video (auto-compressed)",
                    accent = Color(0xFFE64A19),
                    onClick = { launchCamera(isVideo = true) }
                )
                StatusCreatorOptionRow(
                    icon = Icons.Default.Image,
                    title = "Choose Photo",
                    subtitle = "Pick a photo from your device",
                    accent = Color(0xFF9C27B0),
                    onClick = { launchGallery(isVideo = false) }
                )
                StatusCreatorOptionRow(
                    icon = Icons.Default.VideoLibrary,
                    title = "Choose Video",
                    subtitle = "Pick a video from your device",
                    accent = Color(0xFFFF5722),
                    onClick = { launchGallery(isVideo = true) }
                )
            }
        }
    }

    if (showTextComposer) {
        TextStatusComposerDialog(
            savedContactsCount = savedContactsCount,
            onDismiss = { showTextComposer = false },
            onPost = { text, bgHex ->
                showTextComposer = false
                scope.launch {
                    onCreateTextStatus(text, bgHex)
                    Toast.makeText(
                        context,
                        if (savedContactsCount > 0) "Status shared with $savedContactsCount saved contacts"
                        else "Status saved locally (add saved contacts to share)",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        )
    }

    pendingMediaDraft?.let { draft ->
        MediaStatusCaptionDialog(
            media = draft,
            savedContactsCount = savedContactsCount,
            onDismiss = { pendingMediaDraft = null },
            onPost = { caption ->
                pendingMediaDraft = null
                scope.launch {
                    onCreateMediaStatus(draft, caption)
                    Toast.makeText(
                        context,
                        if (savedContactsCount > 0) "Status shared with $savedContactsCount saved contacts"
                        else "Status saved locally (add saved contacts to share)",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        )
    }

    activeViewerGroup?.let { group ->
        val latestGroup = remember(statuses, group.ownerId) {
            val freshItems = statuses.filter { it.ownerId == group.ownerId }.sortedBy { it.timestamp }
            if (freshItems.isEmpty()) null else group.copy(items = freshItems)
        }
        if (latestGroup == null) {
            activeViewerGroup = null
        } else {
            StatusViewerDialog(
                group = latestGroup,
                isOwnStatus = latestGroup.ownerId == myUserId,
                context = context,
                onDismiss = { activeViewerGroup = null },
                onMarkViewed = onMarkStatusViewed,
                onDeleteStatus = onDeleteMyStatus,
                onReply = { replyText ->
                    onReplyToStatus(latestGroup.ownerId, latestGroup.ownerName, replyText)
                    Toast.makeText(context, "Reply sent to ${latestGroup.ownerName}", Toast.LENGTH_SHORT).show()
                }
            )
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Privacy Pill
        item(key = "status_privacy_banner") {
            GlassCard(shape = RoundedCornerShape(16.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.People,
                        contentDescription = null,
                        tint = ConnectTeal,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Saved Contacts Only • 24h",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Only your $savedContactsCount saved contacts receive & see your status updates. Zero cloud retention.",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        Icons.Default.Lock,
                        contentDescription = null,
                        tint = ConnectTeal,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        // Optimization banner
        item(key = "status_optimizing_banner") {
            AnimatedVisibility(visible = isOptimizingMedia) {
                GlassCard(shape = RoundedCornerShape(14.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = ConnectTeal
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Optimizing & compressing status media...",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // My Status Card
        item(key = "my_status_card") {
            GlassCard(
                shape = RoundedCornerShape(20.dp),
                elevated = true
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                if (myStatuses.isNotEmpty()) {
                                    activeViewerGroup = StatusGroup(
                                        ownerId = myUserId,
                                        ownerName = myName,
                                        ownerAvatarSeed = myAvatarSeed,
                                        items = myStatuses,
                                        hasUnviewed = false,
                                        latestTimestamp = myStatuses.last().timestamp
                                    )
                                } else {
                                    showCreatorSheet = true
                                }
                            }
                            .padding(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(contentAlignment = Alignment.BottomEnd) {
                            Box(
                                modifier = Modifier
                                    .size(58.dp)
                                    .clip(CircleShape)
                                    .then(
                                        if (myStatuses.isNotEmpty()) {
                                            Modifier.border(2.5.dp, ConnectTeal, CircleShape)
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .padding(3.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                AvatarView(
                                    name = myName,
                                    seed = myAvatarSeed,
                                    size = 50.dp,
                                    showOnlineBadge = false,
                                    photoPath = myAvatarPhotoPath
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(ConnectTeal)
                                    .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
                                    .clickable { showCreatorSheet = true },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.Add,
                                    contentDescription = "Add Status",
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(14.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "My Status",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (myStatuses.isEmpty()) {
                                    "Tap to add text, photo, or video status"
                                } else {
                                    "${myStatuses.size} active • ${formatRelativeTime(myStatuses.last().timestamp)}"
                                },
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        IconButton(onClick = { showTextComposer = true }) {
                            Icon(Icons.Default.Edit, contentDescription = "Text Status", tint = ConnectTeal)
                        }
                        IconButton(onClick = { launchCamera(isVideo = false) }) {
                            Icon(Icons.Default.PhotoCamera, contentDescription = "Camera Status", tint = ConnectTeal)
                        }
                    }

                    if (myStatuses.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        HorizontalDivider()
                        Spacer(modifier = Modifier.height(6.dp))
                        myStatuses.forEach { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        activeViewerGroup = StatusGroup(
                                            ownerId = myUserId,
                                            ownerName = myName,
                                            ownerAvatarSeed = myAvatarSeed,
                                            items = myStatuses,
                                            hasUnviewed = false,
                                            latestTimestamp = myStatuses.last().timestamp
                                        )
                                    }
                                    .padding(horizontal = 6.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = when (item.mediaType) {
                                        StatusMediaType.TEXT -> Icons.Default.Edit
                                        StatusMediaType.IMAGE -> Icons.Default.Image
                                        StatusMediaType.VIDEO -> Icons.Default.Videocam
                                    },
                                    contentDescription = null,
                                    tint = ConnectTeal,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = when (item.mediaType) {
                                            StatusMediaType.TEXT -> item.textContent
                                            StatusMediaType.IMAGE -> item.caption.ifBlank { "Photo status" }
                                            StatusMediaType.VIDEO -> item.caption.ifBlank { "Video status" }
                                        },
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${formatRelativeTime(item.timestamp)} • ${formatRemainingExpiry(item.expiresAt)}",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteMyStatus(item.id) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        Icons.Default.DeleteOutline,
                                        contentDescription = "Delete Status",
                                        tint = ConnectMissedRed,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (recentGroups.isNotEmpty()) {
            item(key = "recent_header") {
                Text(
                    text = "Recent Updates",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = ConnectTeal,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            items(recentGroups, key = { "recent_${it.ownerId}" }) { group ->
                StatusGroupRow(
                    group = group,
                    onClick = { activeViewerGroup = group }
                )
            }
        }

        if (viewedGroups.isNotEmpty()) {
            item(key = "viewed_header") {
                Text(
                    text = "Viewed Updates",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            items(viewedGroups, key = { "viewed_${it.ownerId}" }) { group ->
                StatusGroupRow(
                    group = group,
                    onClick = { activeViewerGroup = group }
                )
            }
        }

        if (recentGroups.isEmpty() && viewedGroups.isEmpty()) {
            item(key = "empty_contact_statuses") {
                GlassCard(shape = RoundedCornerShape(18.dp)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.People,
                            contentDescription = null,
                            tint = ConnectTeal.copy(alpha = 0.7f),
                            modifier = Modifier.size(40.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "No status updates from saved contacts",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "When friends in your saved contacts share a 24h status, it appears here automatically.",
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusGroupRow(
    group: StatusGroup,
    onClick: () -> Unit
) {
    val ringColor = if (group.hasUnviewed) ConnectTeal else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
    val latest = group.items.last()
    val summary = when (latest.mediaType) {
        StatusMediaType.TEXT -> latest.textContent
        StatusMediaType.IMAGE -> latest.caption.ifBlank { "Photo" }
        StatusMediaType.VIDEO -> latest.caption.ifBlank { "Video" }
    }

    GlassCard(
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .border(2.5.dp, ringColor, CircleShape)
                    .padding(3.dp),
                contentAlignment = Alignment.Center
            ) {
                AvatarView(
                    name = group.ownerName,
                    seed = group.ownerAvatarSeed,
                    size = 48.dp,
                    showOnlineBadge = false
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = group.ownerName,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = formatRelativeTime(group.latestTimestamp),
                        fontSize = 11.sp,
                        color = if (group.hasUnviewed) ConnectTeal else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "${group.items.size} update${if (group.items.size > 1) "s" else ""} • $summary",
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun StatusCreatorOptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.09f),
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
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(accent),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(text = subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun TextStatusComposerDialog(
    savedContactsCount: Int,
    onDismiss: () -> Unit,
    onPost: (text: String, bgHex: String) -> Unit
) {
    var text by remember { mutableStateOf("") }
    var selectedBgHex by remember { mutableStateOf(STATUS_BG_PALETTE.first()) }
    val bgColor = remember(selectedBgHex) { parseHexColor(selectedBgHex) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = bgColor,
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "New Text Status",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                        Text(
                            text = "Saved contacts only ($savedContactsCount)",
                            color = Color.White.copy(alpha = 0.8f),
                            fontSize = 11.sp
                        )
                    }
                    Button(
                        enabled = text.isNotBlank(),
                        onClick = { onPost(text.trim(), selectedBgHex) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = bgColor
                        ),
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Text("Post", fontWeight = FontWeight.Bold)
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { if (it.length <= 500) text = it },
                        placeholder = {
                            Text(
                                text = "Type a status update for saved contacts...",
                                color = Color.White.copy(alpha = 0.65f),
                                fontSize = 22.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        },
                        textStyle = TextStyle(
                            color = Color.White,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent,
                            cursorColor = Color.White
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 18.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    STATUS_BG_PALETTE.forEach { hex ->
                        val swatch = parseHexColor(hex)
                        val selected = selectedBgHex == hex
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(swatch)
                                .border(
                                    width = if (selected) 3.dp else 1.5.dp,
                                    color = Color.White,
                                    shape = CircleShape
                                )
                                .clickable { selectedBgHex = hex },
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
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
            }
        }
    }
}

@Composable
private fun MediaStatusCaptionDialog(
    media: StoredMediaInfo,
    savedContactsCount: Int,
    onDismiss: () -> Unit,
    onPost: (caption: String) -> Unit
) {
    val context = LocalContext.current
    var caption by remember { mutableStateOf("") }
    val isVideo = media.messageType == MessageType.VIDEO
    val previewBitmap by produceState<Bitmap?>(initialValue = null, key1 = media.localPath) {
        value = LocalMediaManager.loadPreviewBitmap(context, media.localPath, isVideo = isVideo)
    }
    val exceedsRelayLimit = media.sizeBytes > LocalMediaManager.MAX_TRANSIT_RAW_BYTES

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = Color.Black,
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Cancel", tint = Color.White)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isVideo) "Video Status" else "Photo Status",
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${LocalMediaManager.formatFileSize(media.sizeBytes)} • Saved contacts only ($savedContactsCount)",
                            color = Color.White.copy(alpha = 0.75f),
                            fontSize = 11.sp
                        )
                    }
                    Button(
                        onClick = { onPost(caption.trim()) },
                        colors = ButtonDefaults.buttonColors(containerColor = ConnectTeal),
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Text("Post", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }

                if (exceedsRelayLimit) {
                    Surface(
                        color = ConnectMissedRed.copy(alpha = 0.25f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp)
                    ) {
                        Text(
                            text = "Note: File exceeds 5.2 MB relay limit even after compression; it will stay on your device only.",
                            color = Color.White,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (previewBitmap != null) {
                        Image(
                            bitmap = previewBitmap!!.asImageBitmap(),
                            contentDescription = "Status Preview",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    if (isVideo) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.6f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(34.dp))
                        }
                    }
                }

                OutlinedTextField(
                    value = caption,
                    onValueChange = { if (it.length <= 240) caption = it },
                    placeholder = { Text("Add a caption for saved contacts...", color = Color.White.copy(alpha = 0.6f)) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ConnectTeal,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.35f),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                )
            }
        }
    }
}

@Composable
private fun StatusViewerDialog(
    group: StatusGroup,
    isOwnStatus: Boolean,
    context: Context,
    onDismiss: () -> Unit,
    onMarkViewed: (String) -> Unit,
    onDeleteStatus: (String) -> Unit,
    onReply: (String) -> Unit
) {
    var currentIndex by remember(group.ownerId) { mutableIntStateOf(0) }
    val items = group.items
    val safeIndex = currentIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
    val currentItem = items.getOrNull(safeIndex)
    var storyProgress by remember(currentItem?.id) { mutableFloatStateOf(0f) }
    var isPaused by remember { mutableStateOf(false) }
    var replyText by remember { mutableStateOf("") }

    if (currentItem == null) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }

    LaunchedEffect(currentItem.id) {
        if (!isOwnStatus && !currentItem.isViewed) {
            onMarkViewed(currentItem.id)
        }
    }

    fun goNext() {
        if (safeIndex + 1 < items.size) {
            currentIndex = safeIndex + 1
        } else {
            onDismiss()
        }
    }

    fun goPrev() {
        if (safeIndex > 0) {
            currentIndex = safeIndex - 1
        } else {
            storyProgress = 0f
        }
    }

    if (currentItem.mediaType != StatusMediaType.VIDEO) {
        LaunchedEffect(currentItem.id, isPaused, replyText.isNotEmpty()) {
            val totalMs = 6000L
            val stepMs = 50L
            var elapsed = (storyProgress * totalMs).toLong()
            while (elapsed < totalMs) {
                delay(stepMs)
                if (!isPaused && replyText.isEmpty()) {
                    elapsed += stepMs
                    storyProgress = (elapsed.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
                }
            }
            goNext()
        }
    }

    val containerBg = if (currentItem.mediaType == StatusMediaType.TEXT) {
        parseHexColor(currentItem.backgroundColorHex)
    } else {
        Color.Black
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = containerBg,
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Media / Content Layer
                when (currentItem.mediaType) {
                    StatusMediaType.TEXT -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 28.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = currentItem.textContent,
                                color = Color.White,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                lineHeight = 34.sp
                            )
                        }
                    }

                    StatusMediaType.IMAGE -> {
                        val imgBitmap by produceState<Bitmap?>(initialValue = null, key1 = currentItem.mediaLocalPath) {
                            value = LocalMediaManager.loadPreviewBitmap(context, currentItem.mediaLocalPath, isVideo = false)
                        }
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            if (imgBitmap != null) {
                                Image(
                                    bitmap = imgBitmap!!.asImageBitmap(),
                                    contentDescription = "Status Photo",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text("Photo unavailable locally", color = Color.White)
                            }
                        }
                    }

                    StatusMediaType.VIDEO -> {
                        val videoUri = remember(currentItem.mediaLocalPath) {
                            currentItem.mediaLocalPath?.let { LocalMediaManager.resolvePlayableUri(context, it) }
                        }
                        if (videoUri != null) {
                            var videoError by remember(videoUri) { mutableStateOf<String?>(null) }
                            val exoPlayer = remember(videoUri) {
                                ExoPlayer.Builder(context).build().apply {
                                    setMediaItem(MediaItem.fromUri(videoUri))
                                    prepare()
                                    playWhenReady = true
                                }
                            }
                            DisposableEffect(exoPlayer) {
                                val listener = object : Player.Listener {
                                    override fun onPlaybackStateChanged(playbackState: Int) {
                                        if (playbackState == Player.STATE_ENDED) {
                                            goNext()
                                        }
                                    }

                                    override fun onPlayerError(error: PlaybackException) {
                                        videoError = error.localizedMessage ?: "Unable to play status video."
                                    }
                                }
                                exoPlayer.addListener(listener)
                                onDispose {
                                    exoPlayer.removeListener(listener)
                                    exoPlayer.release()
                                }
                            }
                            LaunchedEffect(exoPlayer, isPaused) {
                                exoPlayer.playWhenReady = !isPaused
                                while (videoError == null) {
                                    val dur = exoPlayer.duration.takeIf { it > 0L } ?: 0L
                                    val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                                    if (dur > 0L) {
                                        storyProgress = (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                                    }
                                    delay(100)
                                }
                            }

                            if (videoError != null) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(videoError!!, color = Color.White)
                                }
                            } else {
                                AndroidView(
                                    factory = { ctx ->
                                        (LayoutInflater.from(ctx).inflate(R.layout.view_exo_texture_player, null) as PlayerView).apply {
                                            player = exoPlayer
                                            useController = false
                                            keepScreenOn = true
                                        }
                                    },
                                    update = { pv ->
                                        if (pv.player !== exoPlayer) pv.player = exoPlayer
                                    },
                                    onRelease = { pv -> pv.player = null },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        } else {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text("Video unavailable locally", color = Color.White)
                            }
                        }
                    }
                }

                // Tap Left / Right Navigation Overlay (below top & bottom interactive controls)
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 80.dp, bottom = 92.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(0.35f)
                            .fillMaxHeight()
                            .pointerInput(currentItem.id) {
                                detectTapGestures(
                                    onPress = {
                                        isPaused = true
                                        tryAwaitRelease()
                                        isPaused = false
                                    },
                                    onTap = { goPrev() }
                                )
                            }
                    )
                    Box(
                        modifier = Modifier
                            .weight(0.65f)
                            .fillMaxHeight()
                            .pointerInput(currentItem.id) {
                                detectTapGestures(
                                    onPress = {
                                        isPaused = true
                                        tryAwaitRelease()
                                        isPaused = false
                                    },
                                    onTap = { goNext() }
                                )
                            }
                    )
                }

                // Top Header + Progress Bars
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.28f))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items.forEachIndexed { idx, _ ->
                            val frac = when {
                                idx < safeIndex -> 1f
                                idx == safeIndex -> storyProgress
                                else -> 0f
                            }
                            LinearProgressIndicator(
                                progress = { frac },
                                color = Color.White,
                                trackColor = Color.White.copy(alpha = 0.35f),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(2.dp))
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AvatarView(
                            name = group.ownerName,
                            seed = group.ownerAvatarSeed,
                            size = 36.dp,
                            showOnlineBadge = false
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isOwnStatus) "My Status" else group.ownerName,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                            Text(
                                text = "${formatRelativeTime(currentItem.timestamp)} • Saved contacts only",
                                color = Color.White.copy(alpha = 0.8f),
                                fontSize = 11.sp
                            )
                        }
                        if (isOwnStatus) {
                            IconButton(onClick = { onDeleteStatus(currentItem.id) }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", tint = Color.White)
                            }
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                        }
                    }
                }

                // Bottom Caption + Quick Reply
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.42f))
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    if (currentItem.mediaType != StatusMediaType.TEXT && currentItem.caption.isNotBlank()) {
                        Text(
                            text = currentItem.caption,
                            color = Color.White,
                            fontSize = 15.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp)
                        )
                    }
                    if (!isOwnStatus) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = replyText,
                                onValueChange = { replyText = it },
                                placeholder = {
                                    Text(
                                        text = "Reply to ${group.ownerName}'s status...",
                                        color = Color.White.copy(alpha = 0.7f),
                                        fontSize = 13.sp
                                    )
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(24.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = ConnectTeal,
                                    unfocusedBorderColor = Color.White.copy(alpha = 0.45f),
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            IconButton(
                                enabled = replyText.isNotBlank(),
                                onClick = {
                                    val msg = replyText.trim()
                                    if (msg.isNotEmpty()) {
                                        replyText = ""
                                        onReply(msg)
                                    }
                                },
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(if (replyText.isNotBlank()) ConnectTeal else Color.White.copy(alpha = 0.25f))
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Send,
                                    contentDescription = "Reply",
                                    tint = Color.White,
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

private fun parseHexColor(hex: String): Color =
    runCatching { Color(hex.toColorInt()) }.getOrElse { ConnectTeal }

private fun formatRelativeTime(timestamp: Long): String {
    val diffSec = ((System.currentTimeMillis() - timestamp) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60L -> "Just now"
        diffSec < 3600L -> "${diffSec / 60L}m ago"
        else -> "${diffSec / 3600L}h ago"
    }
}

private fun formatRemainingExpiry(expiresAt: Long): String {
    val remainingSec = ((expiresAt - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
    val hours = remainingSec / 3600L
    val mins = (remainingSec % 3600L) / 60L
    return if (hours > 0L) "${hours}h left" else "${mins.coerceAtLeast(1L)}m left"
}
