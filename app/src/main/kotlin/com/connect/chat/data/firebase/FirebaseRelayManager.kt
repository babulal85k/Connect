package com.connect.chat.data.firebase

import android.content.Context
import android.util.Log
import com.connect.chat.ConnectApp
import com.connect.chat.data.local.LocalChatRepository
import com.connect.chat.service.ConnectBackgroundService
import com.connect.chat.data.local.LocalMediaManager
import com.connect.chat.data.local.models.CallType
import com.connect.chat.data.local.models.Contact
import com.connect.chat.data.local.models.Message
import com.connect.chat.data.local.models.MessageType
import com.google.firebase.FirebaseApp
import com.google.firebase.database.ChildEventListener
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.Collections
import java.util.UUID

data class IncomingCallEvent(
    val callId: String,
    val callerId: String,
    val callerName: String,
    val callType: CallType,
    val callerHandle: String = ""
)

data class LiveTextDraft(
    val senderId: String,
    val senderName: String,
    val conversationId: String,
    val text: String,
    val timestamp: Long
)

/**
 * FirebaseRelayManager handles real-time transit message delivery, user discovery,
 * presence, and WebRTC call signaling.
 *
 * Privacy Guarantee:
 * Messages are dispatched to Firebase '/transit/{recipientId}/{messageId}'.
 * As soon as the recipient receives the message, it is written to the local SQLite database
 * on the device, and the Firebase record is permanently pruned/deleted immediately.
 */
class FirebaseRelayManager(
    private val context: Context,
    private val repository: LocalChatRepository,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.IO)
) {
    private val TAG = "FirebaseRelay"

    private var database: FirebaseDatabase? = null
    private var usersRef: DatabaseReference? = null
    private var transitRef: DatabaseReference? = null
    private var presenceRef: DatabaseReference? = null
    private var callsRef: DatabaseReference? = null
    private var liveRef: DatabaseReference? = null

    private val _connectionStatus = MutableStateFlow(FirebaseConnectionStatus.CONNECTING)
    val connectionStatus = _connectionStatus.asStateFlow()

    private val _incomingCall = MutableStateFlow<IncomingCallEvent?>(null)
    val incomingCall = _incomingCall.asStateFlow()

    private val _directoryUsers = MutableStateFlow<List<Contact>>(emptyList())
    val directoryUsers = _directoryUsers.asStateFlow()

    private val _incomingLiveDrafts = MutableStateFlow<Map<String, LiveTextDraft>>(emptyMap())
    val incomingLiveDrafts = _incomingLiveDrafts.asStateFlow()

    private var currentUserId: String = ""
    private var currentUserName: String = "Connect User"
    private var currentUserHandle: String = ""
    private var currentUserEmail: String = ""
    private var currentUserPhone: String = ""
    private var currentUserStatus: String = "🔒 Storing chats strictly on this device"
    private var currentUserAvatarSeed: String = ""

    private val revokedMessageIds = Collections.synchronizedSet(mutableSetOf<String>())

    private var transitListener: ChildEventListener? = null
    private var transitInboxRef: DatabaseReference? = null
    private var liveListener: ValueEventListener? = null
    private var liveInboxRef: DatabaseReference? = null
    private var callsListener: ChildEventListener? = null
    private var callsQueryRef: com.google.firebase.database.Query? = null
    private var usersListener: ValueEventListener? = null
    private var connectedListener: ValueEventListener? = null

    fun initialize(customDbUrl: String? = null) {
        scope.launch {
            ensureDatabaseInitialized(customDbUrl)
        }
    }

    @Synchronized
    private fun ensureDatabaseInitialized(customDbUrl: String? = null): Boolean {
        if (database != null && usersRef != null && transitRef != null && presenceRef != null && callsRef != null && liveRef != null) {
            return true
        }
        return try {
            if (FirebaseApp.getApps(context).isEmpty()) {
                FirebaseApp.initializeApp(context)
            }

            val app = FirebaseApp.getInstance()
            val configuredUrl = customDbUrl
                ?: app.options.databaseUrl?.takeIf { it.isNotBlank() }
                ?: "https://connect-cd680-default-rtdb.asia-southeast1.firebasedatabase.app"

            val db = FirebaseDatabase.getInstance(app, configuredUrl)
            database = db
            usersRef = db.getReference("users")
            transitRef = db.getReference("transit")
            presenceRef = db.getReference("presence")
            callsRef = db.getReference("calls")
            liveRef = db.getReference("live")

            if (_connectionStatus.value != FirebaseConnectionStatus.CONNECTED) {
                _connectionStatus.value = FirebaseConnectionStatus.CONNECTING
            }
            true
        } catch (e: Throwable) {
            Log.w(TAG, "Firebase init warning: ${e.message}")
            _connectionStatus.value = FirebaseConnectionStatus.OFFLINE_STANDBY
            false
        }
    }

    fun onUserAuthenticated(
        uid: String,
        name: String,
        phoneOrHandle: String,
        email: String = "",
        phoneNumber: String = "",
        statusMessage: String = "🔒 Storing chats strictly on this device",
        avatarSeed: String = uid
    ) {
        scope.launch {
            if (!ensureDatabaseInitialized()) {
                return@launch
            }
            val cleanEmail = email.trim().lowercase()
            val cleanPhone = phoneNumber.trim().replace(" ", "").replace("-", "")
            val cleanStatus = statusMessage.trim().ifBlank { "🔒 Storing chats strictly on this device" }
            val cleanAvatarSeed = avatarSeed.trim().ifBlank { uid }
            if (currentUserId == uid && transitListener != null) {
                currentUserName = name
                currentUserHandle = phoneOrHandle
                currentUserEmail = cleanEmail
                currentUserPhone = cleanPhone
                currentUserStatus = cleanStatus
                currentUserAvatarSeed = cleanAvatarSeed
                publishUserDirectoryEntry(uid, name, phoneOrHandle, cleanEmail, cleanPhone, cleanStatus, cleanAvatarSeed)
                return@launch
            }

            detachListeners()
            currentUserId = uid
            currentUserName = name
            currentUserHandle = phoneOrHandle
            currentUserEmail = cleanEmail
            currentUserPhone = cleanPhone
            currentUserStatus = cleanStatus
            currentUserAvatarSeed = cleanAvatarSeed

            publishUserDirectoryEntry(uid, name, phoneOrHandle, cleanEmail, cleanPhone, cleanStatus, cleanAvatarSeed)
            setupPresence()
            listenForTransitMessages()
            listenForLiveText()
            listenForIncomingCalls()
            listenForUserDirectory()
        }
    }

    fun onUserSignedOut() {
        if (currentUserId.isNotEmpty()) {
            try {
                presenceRef?.child(currentUserId)?.child("online")?.setValue(false)
                presenceRef?.child(currentUserId)?.child("lastSeen")?.setValue(System.currentTimeMillis())
            } catch (_: Exception) {}
        }
        detachListeners()
        currentUserId = ""
        currentUserEmail = ""
        currentUserPhone = ""
        _directoryUsers.value = emptyList()
        _incomingLiveDrafts.value = emptyMap()
        _incomingCall.value = null
        _connectionStatus.value = FirebaseConnectionStatus.DISCONNECTED
        ConnectBackgroundService.stop(context)
    }

    suspend fun deleteCurrentUserFromFirebase(uid: String) {
        ensureDatabaseInitialized()
        detachListeners()
        try {
            usersRef?.child(uid)?.removeValue()?.await()
        } catch (e: Exception) {
            Log.w(TAG, "Error deleting user directory node: ${e.message}")
        }
        try {
            presenceRef?.child(uid)?.removeValue()?.await()
        } catch (_: Exception) {}
        try {
            transitRef?.child(uid)?.removeValue()?.await()
        } catch (_: Exception) {}
        try {
            liveRef?.child(uid)?.removeValue()?.await()
        } catch (_: Exception) {}
        currentUserId = ""
        currentUserEmail = ""
        currentUserPhone = ""
        _directoryUsers.value = emptyList()
        _incomingLiveDrafts.value = emptyMap()
        _incomingCall.value = null
        _connectionStatus.value = FirebaseConnectionStatus.DISCONNECTED
        ConnectBackgroundService.stop(context)
    }

    private fun detachListeners() {
        try {
            transitListener?.let { listener -> transitInboxRef?.removeEventListener(listener) }
            liveListener?.let { listener -> liveInboxRef?.removeEventListener(listener) }
            callsListener?.let { listener -> callsQueryRef?.removeEventListener(listener) }
            usersListener?.let { listener -> usersRef?.removeEventListener(listener) }
            connectedListener?.let { listener -> database?.getReference(".info/connected")?.removeEventListener(listener) }
        } catch (_: Exception) {}
        transitListener = null
        liveListener = null
        liveInboxRef = null
        callsListener = null
        usersListener = null
        connectedListener = null
    }

    private fun publishUserDirectoryEntry(
        uid: String,
        name: String,
        phoneOrHandle: String,
        email: String,
        phoneNumber: String,
        statusMessage: String,
        avatarSeed: String
    ) {
        try {
            val cleanEmail = email.trim().lowercase()
            val cleanPhone = phoneNumber.trim().replace(" ", "").replace("-", "")
            val digits = cleanPhone.filter { it.isDigit() }
            val connectId = cleanEmail.ifBlank { cleanPhone }.ifBlank { phoneOrHandle }.ifBlank { uid }

            val profileMap = mapOf(
                "uid" to uid,
                "name" to name.ifBlank { "Connect User" },
                "phoneOrHandle" to connectId,
                "connectId" to connectId,
                "email" to cleanEmail,
                "phoneNumber" to cleanPhone,
                "phoneDigits" to digits,
                "statusMessage" to statusMessage.take(200),
                "avatarSeed" to avatarSeed.take(128)
            )
            usersRef?.child(uid)?.setValue(profileMap)
        } catch (e: Exception) {
            Log.w(TAG, "Directory publish error: ${e.message}")
        }
    }

    private fun snapshotToContact(child: DataSnapshot): Contact? {
        val uid = child.child("uid").getValue(String::class.java) ?: child.key ?: return null
        if (uid == currentUserId) return null
        val name = child.child("name").getValue(String::class.java) ?: "Connect User"
        val email = child.child("email").getValue(String::class.java).orEmpty().trim().lowercase()
        val phone = child.child("phoneNumber").getValue(String::class.java).orEmpty().trim()
        val rawHandle = child.child("phoneOrHandle").getValue(String::class.java).orEmpty().trim()
        val statusMsg = child.child("statusMessage").getValue(String::class.java).orEmpty().trim()
        val avatarSeed = child.child("avatarSeed").getValue(String::class.java).orEmpty().trim().ifBlank { uid }
        val primaryHandle = email.ifBlank { phone }.ifBlank { rawHandle }.ifBlank { uid }
        val statusSummary = statusMsg.ifBlank {
            listOfNotNull(
                email.takeIf { it.isNotBlank() },
                phone.takeIf { it.isNotBlank() }
            ).distinct().joinToString(" • ").ifBlank { primaryHandle }
        }

        return Contact(
            id = uid,
            name = name,
            phoneOrHandle = primaryHandle,
            email = email,
            phoneNumber = phone,
            statusMessage = statusSummary,
            avatarSeed = avatarSeed,
            isOnline = true,
            isSaved = false
        )
    }

    private fun listenForUserDirectory() {
        val ref = usersRef ?: return
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val users = mutableListOf<Contact>()
                for (child in snapshot.children) {
                    snapshotToContact(child)?.let { users.add(it) }
                }
                _directoryUsers.value = users
            }

            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "Directory listener cancelled: ${error.message}")
            }
        }
        usersListener = listener
        ref.addValueEventListener(listener)
    }

    suspend fun searchUsersByEmailOrPhone(rawQuery: String): List<Contact> {
        val query = rawQuery.trim()
        if (query.isBlank()) return emptyList()

        ensureDatabaseInitialized()
        val normalizedEmail = query.lowercase()
        val queryDigits = query.filter { it.isDigit() }

        val allUsers = try {
            val snapshot = usersRef?.get()?.await()
            if (snapshot != null) {
                snapshot.children.mapNotNull { snapshotToContact(it) }
            } else {
                _directoryUsers.value
            }
        } catch (e: Exception) {
            Log.w(TAG, "Direct Firebase user search fallback: ${e.message}")
            _directoryUsers.value
        }

        if (allUsers.isNotEmpty()) {
            _directoryUsers.value = allUsers
        }

        return allUsers.filter { user ->
            val userEmail = user.email.lowercase()
            val userPhoneDigits = user.phoneNumber.filter { it.isDigit() }
            val handleDigits = user.phoneOrHandle.filter { it.isDigit() }

            val emailMatches = userEmail.contains(normalizedEmail) ||
                user.phoneOrHandle.lowercase().contains(normalizedEmail)
            val phoneMatches = queryDigits.length >= 4 && (
                userPhoneDigits.contains(queryDigits) ||
                    userPhoneDigits.endsWith(queryDigits) ||
                    handleDigits.contains(queryDigits)
                )
            val nameMatches = user.name.contains(query, ignoreCase = true)

            emailMatches || phoneMatches || nameMatches
        }
    }

    private fun setupPresence() {
        if (currentUserId.isEmpty()) return
        try {
            val userPresence = presenceRef?.child(currentUserId) ?: return
            val connectedRef = database?.getReference(".info/connected") ?: return

            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val connected = snapshot.getValue(Boolean::class.java) ?: false
                    if (connected) {
                        _connectionStatus.value = FirebaseConnectionStatus.CONNECTED
                        userPresence.child("online").setValue(true)
                        userPresence.child("lastSeen").setValue(System.currentTimeMillis())
                        userPresence.child("online").onDisconnect().setValue(false)
                        userPresence.child("lastSeen").onDisconnect().setValue(System.currentTimeMillis())
                    } else {
                        _connectionStatus.value = FirebaseConnectionStatus.CONNECTING
                    }
                }

                override fun onCancelled(error: DatabaseError) {
                    _connectionStatus.value = FirebaseConnectionStatus.OFFLINE_STANDBY
                }
            }
            connectedListener = listener
            connectedRef.addValueEventListener(listener)
        } catch (e: Exception) {
            Log.w(TAG, "Presence setup error: ${e.message}")
        }
    }

    private fun listenForTransitMessages() {
        if (currentUserId.isEmpty()) return
        try {
            val myInboxRef = transitRef?.child(currentUserId) ?: return
            transitInboxRef = myInboxRef
            val listener = object : ChildEventListener {
                override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
                    scope.launch {
                        try {
                            val id = snapshot.child("id").getValue(String::class.java) ?: UUID.randomUUID().toString()
                            val convId = snapshot.child("conversationId").getValue(String::class.java) ?: "conv_unknown"
                            val senderId = snapshot.child("senderId").getValue(String::class.java) ?: "unknown"
                            val senderName = snapshot.child("senderName").getValue(String::class.java)
                            val senderHandle = snapshot.child("senderHandle").getValue(String::class.java)
                            val content = snapshot.child("content").getValue(String::class.java) ?: ""
                            val typeStr = snapshot.child("type").getValue(String::class.java) ?: "TEXT"
                            val timestamp = snapshot.child("timestamp").getValue(Long::class.java) ?: System.currentTimeMillis()

                            if (typeStr == "REVOKE") {
                                if (content.isNotBlank()) {
                                    revokedMessageIds.add(content)
                                    repository.deleteMessageByRemoteRevoke(targetMessageId = content, senderId = senderId)
                                }
                                snapshot.ref.removeValue()
                                return@launch
                            }

                            if (id in revokedMessageIds) {
                                snapshot.ref.removeValue()
                                return@launch
                            }

                            val mediaDuration = snapshot.child("mediaDurationSeconds").getValue(Long::class.java)?.toInt()
                            val mediaFileName = snapshot.child("mediaFileName").getValue(String::class.java)
                            val mediaMimeType = snapshot.child("mediaMimeType").getValue(String::class.java)
                            val mediaSizeBytes = snapshot.child("mediaSizeBytes").getValue(Long::class.java)
                            val mediaBase64 = snapshot.child("mediaBase64").getValue(String::class.java)
                            val mediaGzipped = snapshot.child("mediaGzipped").getValue(Boolean::class.java) ?: false

                            val storedMedia = if (!mediaBase64.isNullOrBlank()) {
                                LocalMediaManager.saveBase64ToLocalVault(
                                    context = context,
                                    messageId = id,
                                    fileName = mediaFileName,
                                    mimeType = mediaMimeType,
                                    base64Payload = mediaBase64,
                                    isGzipped = mediaGzipped
                                )
                            } else {
                                null
                            }

                            val msg = Message(
                                id = id,
                                conversationId = convId,
                                senderId = senderId,
                                receiverId = currentUserId,
                                content = content,
                                type = try { MessageType.valueOf(typeStr) } catch (_: Exception) { MessageType.TEXT },
                                timestamp = timestamp,
                                mediaDurationSeconds = storedMedia?.durationSeconds ?: mediaDuration,
                                mediaLocalPath = storedMedia?.localPath,
                                mediaFileName = storedMedia?.fileName ?: mediaFileName,
                                mediaMimeType = storedMedia?.mimeType ?: mediaMimeType,
                                mediaSizeBytes = storedMedia?.sizeBytes ?: mediaSizeBytes,
                                isDeviceOnly = true
                            )

                            // 1. Write message & sender handle (email/mobile) to on-device local database
                            repository.receiveIncomingMessage(msg, senderName, senderHandle)

                            // Trigger sound, lockscreen alert, and screen wake if not actively reading this chat
                            val resolvedConvId = repository.getConversationIdForContact(senderId) ?: convId
                            if (ConnectApp.isInitialized) {
                                ConnectApp.instance.onIncomingMessageArrived(
                                    message = msg.copy(conversationId = resolvedConvId),
                                    senderName = senderName,
                                    senderHandle = senderHandle
                                )
                            }

                            // Clear any live draft bubble from this sender now that the permanent message arrived
                            if (_incomingLiveDrafts.value.containsKey(senderId)) {
                                _incomingLiveDrafts.value -= senderId
                            }

                            // 2. CRITICAL: Instantly delete message from Firebase to ensure zero cloud retention
                            snapshot.ref.removeValue()
                            Log.d(TAG, "Pruned transient message from Firebase: $id")
                        } catch (e: Exception) {
                            Log.e(TAG, "Error processing incoming transit message", e)
                        }
                    }
                }

                override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) {}
                override fun onChildRemoved(snapshot: DataSnapshot) {}
                override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) {}
                override fun onCancelled(error: DatabaseError) {
                    Log.w(TAG, "Transit listener cancelled: ${error.message}")
                }
            }
            transitListener = listener
            myInboxRef.addChildEventListener(listener)
        } catch (e: Exception) {
            Log.w(TAG, "Transit listener setup failed: ${errorMessage(e)}")
        }
    }

    private fun listenForLiveText() {
        if (currentUserId.isEmpty()) return
        try {
            val myLiveRef = liveRef?.child(currentUserId) ?: return
            liveInboxRef = myLiveRef
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val updated = mutableMapOf<String, LiveTextDraft>()
                    val now = System.currentTimeMillis()
                    for (child in snapshot.children) {
                        val senderId = child.child("senderId").getValue(String::class.java) ?: child.key ?: continue
                        val text = child.child("text").getValue(String::class.java).orEmpty()
                        val ts = child.child("timestamp").getValue(Long::class.java) ?: now
                        // Ignore empty or stale (> 2 min) ephemeral live streams
                        if (text.isNotBlank() && (now - ts) < 120_000L) {
                            updated[senderId] = LiveTextDraft(
                                senderId = senderId,
                                senderName = child.child("senderName").getValue(String::class.java) ?: "Connect User",
                                conversationId = child.child("conversationId").getValue(String::class.java) ?: "conv_$senderId",
                                text = text,
                                timestamp = ts
                            )
                        }
                    }
                    _incomingLiveDrafts.value = updated
                }

                override fun onCancelled(error: DatabaseError) {
                    Log.w(TAG, "Live text listener cancelled: ${error.message}")
                }
            }
            liveListener = listener
            myLiveRef.addValueEventListener(listener)
        } catch (e: Exception) {
            Log.w(TAG, "Live text listener setup failed: ${errorMessage(e)}")
        }
    }

    fun publishLiveText(recipientId: String, conversationId: String, text: String) {
        if (recipientId == "c_sarah" || recipientId == "c_connect_team" || recipientId == "c_alex") {
            return
        }
        scope.launch {
            try {
                if (currentUserId.isBlank()) return@launch
                ensureDatabaseInitialized()
                val slotRef = liveRef?.child(recipientId)?.child(currentUserId) ?: return@launch
                if (text.isBlank()) {
                    slotRef.removeValue()
                } else {
                    val payload = mapOf(
                        "senderId" to currentUserId,
                        "senderName" to currentUserName.ifBlank { "Connect User" },
                        "conversationId" to conversationId,
                        "text" to text.take(4000),
                        "timestamp" to System.currentTimeMillis()
                    )
                    slotRef.onDisconnect().removeValue()
                    slotRef.setValue(payload)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to publish live text: ${e.message}")
            }
        }
    }

    fun clearLiveText(recipientId: String) {
        if (recipientId == "c_sarah" || recipientId == "c_connect_team" || recipientId == "c_alex") {
            return
        }
        scope.launch {
            try {
                if (currentUserId.isBlank()) return@launch
                liveRef?.child(recipientId)?.child(currentUserId)?.removeValue()
            } catch (_: Exception) {}
        }
    }

    private fun errorMessage(e: Exception): String = e.message ?: "unknown"

    fun sendTransitMessage(message: Message, recipientId: String) {
        scope.launch {
            try {
                // For built-in local demo contacts, keep smart local auto-reply
                if (recipientId == "c_sarah" || recipientId == "c_connect_team" || recipientId == "c_alex") {
                    simulateBotResponseIfApplicable(message)
                    return@launch
                }

                ensureDatabaseInitialized()
                val ref = transitRef?.child(recipientId)?.child(message.id)
                if (ref != null) {
                    val sender = repository.getCurrentUser()
                    val senderHandle = currentUserEmail.ifBlank { currentUserPhone }
                        .ifBlank { currentUserHandle }
                        .ifBlank { sender.phoneOrHandle }
                    val map = mutableMapOf<String, Any>(
                        "id" to message.id,
                        "conversationId" to message.conversationId,
                        "senderId" to (currentUserId.ifBlank { sender.id }),
                        "senderName" to sender.name,
                        "senderHandle" to senderHandle,
                        "receiverId" to recipientId,
                        "content" to message.content,
                        "type" to message.type.name,
                        "timestamp" to message.timestamp
                    )
                    message.mediaDurationSeconds?.let { map["mediaDurationSeconds"] = it }
                    message.mediaFileName?.let { map["mediaFileName"] = it.take(255) }
                    message.mediaMimeType?.let { map["mediaMimeType"] = it.take(128) }
                    message.mediaSizeBytes?.let { map["mediaSizeBytes"] = it }
                    if (!message.mediaLocalPath.isNullOrBlank()) {
                        LocalMediaManager.encodeForTransit(message.mediaLocalPath, message.mediaMimeType)
                            ?.let { payload ->
                                map["mediaBase64"] = payload.base64
                                if (payload.isGzipped) {
                                    map["mediaGzipped"] = true
                                }
                            }
                    }
                    ref.setValue(map).await()
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to relay via Firebase: ${e.message}")
            }
        }
    }

    fun sendRevokeMessage(targetMessageId: String, conversationId: String, recipientId: String) {
        if (recipientId == "c_sarah" || recipientId == "c_connect_team" || recipientId == "c_alex") {
            return
        }
        scope.launch {
            try {
                ensureDatabaseInitialized()
                val revokeId = "revoke_$targetMessageId"
                val ref = transitRef?.child(recipientId)?.child(revokeId) ?: return@launch
                val sender = repository.getCurrentUser()
                val senderHandle = currentUserEmail.ifBlank { currentUserPhone }
                    .ifBlank { currentUserHandle }
                    .ifBlank { sender.phoneOrHandle }
                val map = mapOf(
                    "id" to revokeId,
                    "conversationId" to conversationId,
                    "senderId" to (currentUserId.ifBlank { sender.id }),
                    "senderName" to sender.name,
                    "senderHandle" to senderHandle,
                    "receiverId" to recipientId,
                    "content" to targetMessageId,
                    "type" to "REVOKE",
                    "timestamp" to System.currentTimeMillis()
                )
                ref.setValue(map)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to send revoke command: ${e.message}")
            }
        }
    }

    private suspend fun simulateBotResponseIfApplicable(message: Message) {
        if (message.receiverId == "c_sarah" || message.receiverId == "c_connect_team") {
            kotlinx.coroutines.delay(1200)
            val replyText = when {
                message.content.contains("call", ignoreCase = true) ->
                    "I am ready! Tap the phone or camera icon at the top to start an audio or video call."
                message.content.contains("privacy", ignoreCase = true) || message.content.contains("storage", ignoreCase = true) ->
                    "Your messages are 100% saved on your device storage. Check the Vault tab to see database size and cloud retention metrics!"
                else ->
                    "Received! Notice this message was saved straight to your phone's SQLite storage with zero cloud retention."
            }
            val senderName = if (message.receiverId == "c_sarah") "Sarah Jenkins" else "Connect Security Bot"
            val senderHandle = if (message.receiverId == "c_sarah") "+1 555-0142" else "connect.system"
            val reply = Message(
                id = UUID.randomUUID().toString(),
                conversationId = message.conversationId,
                senderId = message.receiverId,
                receiverId = currentUserId,
                content = replyText,
                type = MessageType.TEXT,
                timestamp = System.currentTimeMillis(),
                isDeviceOnly = true
            )
            repository.receiveIncomingMessage(reply, senderName, senderHandle)
        }
    }

    private fun listenForIncomingCalls() {
        if (currentUserId.isEmpty()) return
        try {
            val query = callsRef?.orderByChild("calleeId")?.equalTo(currentUserId) ?: return
            callsQueryRef = query
            val listener = object : ChildEventListener {
                override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
                    val status = snapshot.child("status").getValue(String::class.java)
                    val ts = snapshot.child("timestamp").getValue(Long::class.java) ?: 0L
                    val isFresh = ts == 0L || (System.currentTimeMillis() - ts) < 120_000L
                    if (status == "RINGING" && isFresh) {
                        val callId = snapshot.key ?: return
                        val callerId = snapshot.child("callerId").getValue(String::class.java) ?: "Unknown"
                        val callerName = snapshot.child("callerName").getValue(String::class.java) ?: "Caller"
                        val callerHandle = snapshot.child("callerHandle").getValue(String::class.java) ?: ""
                        val callTypeStr = snapshot.child("callType").getValue(String::class.java) ?: "AUDIO"

                        val incomingEvent = IncomingCallEvent(
                            callId = callId,
                            callerId = callerId,
                            callerName = callerName,
                            callType = if (callTypeStr == "VIDEO") CallType.VIDEO else CallType.AUDIO,
                            callerHandle = callerHandle
                        )
                        _incomingCall.value = incomingEvent
                        if (ConnectApp.isInitialized) {
                            ConnectApp.instance.notificationManager.showIncomingCallAlert(incomingEvent)
                        }
                    }
                }

                override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) {
                    val status = snapshot.child("status").getValue(String::class.java)
                    if (status == "ENDED" || status == "DECLINED") {
                        if (_incomingCall.value?.callId == snapshot.key) {
                            _incomingCall.value = null
                            if (ConnectApp.isInitialized) {
                                ConnectApp.instance.notificationManager.dismissIncomingCallAlert()
                            }
                        }
                    }
                }

                override fun onChildRemoved(snapshot: DataSnapshot) {
                    if (_incomingCall.value?.callId == snapshot.key) {
                        _incomingCall.value = null
                        if (ConnectApp.isInitialized) {
                            ConnectApp.instance.notificationManager.dismissIncomingCallAlert()
                        }
                    }
                }

                override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) {}
                override fun onCancelled(error: DatabaseError) {
                    Log.w(TAG, "Calls listener cancelled: ${error.message}")
                }
            }
            callsListener = listener
            query.addChildEventListener(listener)
        } catch (e: Exception) {
            Log.w(TAG, "Calls listener setup failed: ${e.message}")
        }
    }

    fun dismissIncomingCall() {
        _incomingCall.value = null
    }

    fun ensureCallsReference(): DatabaseReference? {
        ensureDatabaseInitialized()
        return callsRef
    }

    fun getAuthenticatedUserId(): String = currentUserId

    fun getCallsReference(): DatabaseReference? = callsRef
}
