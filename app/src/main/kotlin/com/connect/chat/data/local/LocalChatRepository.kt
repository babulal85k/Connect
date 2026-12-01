package com.connect.chat.data.local

import com.connect.chat.data.local.models.CallDirection
import com.connect.chat.data.local.models.CallRecord
import com.connect.chat.data.local.models.CallType
import com.connect.chat.data.local.models.Contact
import com.connect.chat.data.local.models.Conversation
import com.connect.chat.data.local.models.Message
import com.connect.chat.data.local.models.MessageStatus
import com.connect.chat.data.local.models.MessageType
import com.connect.chat.data.local.models.StatusItem
import com.connect.chat.data.local.models.StatusMediaType
import com.connect.chat.data.local.models.StorageStats
import com.connect.chat.data.local.models.User
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import java.util.UUID

interface ChatRepository {
    fun getConversationsFlow(): Flow<List<Conversation>>
    fun getMessagesFlow(conversationId: String): Flow<List<Message>>
    fun getCallRecordsFlow(): Flow<List<CallRecord>>
    fun getContactsFlow(): Flow<List<Contact>>
    fun getStatusesFlow(): Flow<List<StatusItem>>
    fun getStorageStatsFlow(): Flow<StorageStats>

    suspend fun getCurrentUser(): User
    suspend fun updateUser(user: User)
    suspend fun syncSignedInUser(
        uid: String,
        name: String,
        phoneOrHandle: String,
        email: String = "",
        phoneNumber: String = "",
        statusMessage: String = "🔒 Storing chats strictly on this device",
        avatarSeed: String = uid
    ): User
    suspend fun getContact(contactId: String): Contact?
    suspend fun saveContact(contact: Contact)
    suspend fun markContactSaved(contactId: String)
    suspend fun deleteContact(contactId: String)
    suspend fun addContact(
        name: String,
        phoneOrHandle: String,
        customUid: String? = null,
        email: String = "",
        phoneNumber: String = "",
        isSaved: Boolean = true
    ): Contact

    suspend fun sendMessage(
        conversationId: String,
        recipientId: String,
        content: String,
        type: MessageType = MessageType.TEXT,
        mediaDurationSeconds: Int? = null,
        mediaLocalPath: String? = null,
        mediaFileName: String? = null,
        mediaMimeType: String? = null,
        mediaSizeBytes: Long? = null
    ): Message
    suspend fun receiveIncomingMessage(message: Message, senderName: String? = null, senderHandle: String? = null)
    suspend fun deleteMessageForMe(messageId: String, conversationId: String)
    suspend fun deleteMessageByRemoteRevoke(targetMessageId: String, senderId: String)
    suspend fun ensureIncomingCallerContact(callerId: String, callerName: String, callerHandle: String, markSaved: Boolean)
    suspend fun markConversationRead(conversationId: String)
    suspend fun setConversationArchived(conversationId: String, archived: Boolean)
    suspend fun setConversationLocked(conversationId: String, locked: Boolean)
    suspend fun setConversationPinned(conversationId: String, pinned: Boolean)
    suspend fun deleteConversation(conversationId: String)
    suspend fun startOrGetConversation(contact: Contact): String

    suspend fun recordCall(
        contactId: String,
        contactName: String,
        contactAvatarSeed: String,
        callType: CallType,
        direction: CallDirection,
        durationSeconds: Int
    )

    suspend fun getSavedContacts(): List<Contact>
    suspend fun createMyStatus(
        mediaType: StatusMediaType,
        textContent: String = "",
        caption: String = "",
        backgroundColorHex: String = "#00897B",
        mediaLocalPath: String? = null,
        mediaMimeType: String? = null,
        mediaSizeBytes: Long? = null,
        mediaDurationSeconds: Int? = null
    ): StatusItem
    suspend fun receiveIncomingStatus(status: StatusItem, senderName: String?, senderHandle: String?): Boolean
    suspend fun markStatusViewed(statusId: String)
    suspend fun deleteMyStatus(statusId: String)
    suspend fun deleteRemoteStatus(statusId: String, ownerId: String)

    suspend fun clearDeviceData()
    suspend fun seedSampleData()
}

class LocalChatRepository(
    private val database: ConnectDatabase
) : ChatRepository {

    override fun getConversationsFlow(): Flow<List<Conversation>> = flow {
        emit(database.getAllConversations())
        database.dbChangeTrigger.collect {
            emit(database.getAllConversations())
        }
    }

    override fun getMessagesFlow(conversationId: String): Flow<List<Message>> = flow {
        emit(database.getMessagesForConversation(conversationId))
        database.dbChangeTrigger.collect {
            emit(database.getMessagesForConversation(conversationId))
        }
    }

    override fun getCallRecordsFlow(): Flow<List<CallRecord>> = flow {
        emit(database.getAllCallRecords())
        database.dbChangeTrigger.collect {
            emit(database.getAllCallRecords())
        }
    }

    override fun getContactsFlow(): Flow<List<Contact>> = flow {
        emit(database.getAllContacts())
        database.dbChangeTrigger.collect {
            emit(database.getAllContacts())
        }
    }

    override fun getStatusesFlow(): Flow<List<StatusItem>> = flow {
        suspend fun loadSavedOnlyStatuses(): List<StatusItem> {
            val me = database.getCurrentUser()
            val savedContacts = database.getAllContacts().filter { it.isSaved }.associateBy { it.id }
            return database.getActiveStatuses().mapNotNull { item ->
                when {
                    item.ownerId == me.id -> item.copy(
                        ownerName = me.name,
                        ownerAvatarSeed = me.avatarSeed
                    )
                    savedContacts.containsKey(item.ownerId) -> {
                        val c = savedContacts.getValue(item.ownerId)
                        item.copy(
                            ownerName = c.name.ifBlank { item.ownerName },
                            ownerAvatarSeed = c.avatarSeed.ifBlank { item.ownerId }
                        )
                    }
                    else -> null // Strictly hide statuses from non-saved contacts!
                }
            }
        }

        emit(loadSavedOnlyStatuses())
        database.dbChangeTrigger.collect {
            emit(loadSavedOnlyStatuses())
        }
    }

    override fun getStorageStatsFlow(): Flow<StorageStats> = flow {
        emit(database.getStorageStats())
        database.dbChangeTrigger.collect {
            emit(database.getStorageStats())
        }
    }

    override suspend fun getCurrentUser(): User = database.getCurrentUser()

    override suspend fun updateUser(user: User) {
        database.saveUser(user)
    }

    override suspend fun syncSignedInUser(
        uid: String,
        name: String,
        phoneOrHandle: String,
        email: String,
        phoneNumber: String,
        statusMessage: String,
        avatarSeed: String
    ): User {
        val user = User(
            id = uid,
            name = name.ifBlank { "Connect User" },
            phoneOrHandle = phoneOrHandle.ifBlank { email.ifBlank { phoneNumber.ifBlank { uid } } },
            email = email.takeIf { it.isNotBlank() },
            phoneNumber = phoneNumber.takeIf { it.isNotBlank() },
            statusMessage = statusMessage.ifBlank { "🔒 Storing chats strictly on this device" },
            avatarSeed = avatarSeed.ifBlank { uid },
            isOnline = true
        )
        database.replaceCurrentUser(user)
        return user
    }

    override suspend fun getContact(contactId: String): Contact? = database.getContact(contactId)

    override suspend fun saveContact(contact: Contact) {
        database.saveContact(contact)
    }

    override suspend fun markContactSaved(contactId: String) {
        database.markContactSaved(contactId)
    }

    override suspend fun deleteContact(contactId: String) {
        database.deleteContact(contactId)
    }

    override suspend fun addContact(
        name: String,
        phoneOrHandle: String,
        customUid: String?,
        email: String,
        phoneNumber: String,
        isSaved: Boolean
    ): Contact {
        val contactId = customUid?.takeIf { it.isNotBlank() }
            ?: ("c_" + UUID.randomUUID().toString().substring(0, 8))
        val resolvedEmail = email.ifBlank { if (phoneOrHandle.contains("@")) phoneOrHandle.trim().lowercase() else "" }
        val resolvedPhone = phoneNumber.ifBlank { if (!phoneOrHandle.contains("@")) phoneOrHandle.trim() else "" }
        val contact = Contact(
            id = contactId,
            name = name,
            phoneOrHandle = phoneOrHandle.ifBlank { resolvedEmail.ifBlank { resolvedPhone } },
            email = resolvedEmail,
            phoneNumber = resolvedPhone,
            statusMessage = "Connect User • Device-Only",
            avatarSeed = contactId,
            lastSeen = System.currentTimeMillis(),
            isOnline = true,
            isSaved = isSaved
        )
        database.saveContact(contact)
        return contact
    }

    override suspend fun sendMessage(
        conversationId: String,
        recipientId: String,
        content: String,
        type: MessageType,
        mediaDurationSeconds: Int?,
        mediaLocalPath: String?,
        mediaFileName: String?,
        mediaMimeType: String?,
        mediaSizeBytes: Long?
    ): Message {
        val currentUser = database.getCurrentUser()
        val message = Message(
            id = UUID.randomUUID().toString(),
            conversationId = conversationId,
            senderId = currentUser.id,
            receiverId = recipientId,
            content = content,
            type = type,
            status = MessageStatus.SENT,
            timestamp = System.currentTimeMillis(),
            mediaDurationSeconds = mediaDurationSeconds,
            mediaLocalPath = mediaLocalPath,
            mediaFileName = mediaFileName,
            mediaMimeType = mediaMimeType,
            mediaSizeBytes = mediaSizeBytes,
            isDeviceOnly = true
        )
        database.saveMessage(message)
        return message
    }

    override suspend fun receiveIncomingMessage(message: Message, senderName: String?, senderHandle: String?) {
        val senderId = message.senderId
        val existingContact = database.getContact(senderId)
        val cleanHandle = senderHandle?.takeIf { it.isNotBlank() }
        val parsedEmail = cleanHandle?.takeIf { it.contains("@") }?.lowercase() ?: ""
        val parsedPhone = cleanHandle?.takeIf { !it.contains("@") } ?: ""

        if (existingContact == null) {
            database.saveContact(
                Contact(
                    id = senderId,
                    name = senderName?.takeIf { it.isNotBlank() } ?: cleanHandle ?: "Connect User",
                    phoneOrHandle = cleanHandle ?: senderId,
                    email = parsedEmail,
                    phoneNumber = parsedPhone,
                    statusMessage = "Save ID to chat & call",
                    avatarSeed = senderId,
                    lastSeen = System.currentTimeMillis(),
                    isOnline = true,
                    isSaved = false
                )
            )
        } else {
            val updatedName = if (!senderName.isNullOrBlank() && (existingContact.name == "Connect User" || existingContact.name == existingContact.id)) {
                senderName
            } else {
                existingContact.name
            }
            val updatedHandle = if (cleanHandle != null && (existingContact.phoneOrHandle == existingContact.id || existingContact.phoneOrHandle.isBlank())) {
                cleanHandle
            } else {
                existingContact.phoneOrHandle
            }
            database.saveContact(
                existingContact.copy(
                    name = updatedName,
                    phoneOrHandle = updatedHandle,
                    email = existingContact.email.ifBlank { parsedEmail },
                    phoneNumber = existingContact.phoneNumber.ifBlank { parsedPhone },
                    isOnline = true,
                    lastSeen = System.currentTimeMillis()
                )
            )
        }

        val existingConvId = database.getConversationIdByContact(senderId)
        val resolvedConvId = existingConvId ?: "conv_$senderId"

        if (existingConvId == null) {
            database.saveConversation(
                conversationId = resolvedConvId,
                contactId = senderId,
                lastMessage = message.content,
                timestamp = message.timestamp,
                unreadCount = 0,
                isPinned = false,
                lastMessageStatus = MessageStatus.DELIVERED
            )
        }

        database.saveMessage(
            message.copy(
                conversationId = resolvedConvId,
                status = MessageStatus.DELIVERED,
                isDeviceOnly = true
            )
        )
        database.incrementUnreadCount(resolvedConvId)
    }

    override suspend fun deleteMessageForMe(messageId: String, conversationId: String) {
        database.deleteMessage(messageId, conversationId)
    }

    override suspend fun deleteMessageByRemoteRevoke(targetMessageId: String, senderId: String) {
        database.deleteMessageByRemoteRevoke(targetMessageId, senderId)
    }

    override suspend fun ensureIncomingCallerContact(
        callerId: String,
        callerName: String,
        callerHandle: String,
        markSaved: Boolean
    ) {
        val existing = database.getContact(callerId)
        val cleanHandle = callerHandle.takeIf { it.isNotBlank() }
        val parsedEmail = cleanHandle?.takeIf { it.contains("@") }?.lowercase() ?: ""
        val parsedPhone = cleanHandle?.takeIf { !it.contains("@") } ?: ""

        if (existing == null) {
            database.saveContact(
                Contact(
                    id = callerId,
                    name = callerName.ifBlank { cleanHandle ?: "Connect User" },
                    phoneOrHandle = cleanHandle ?: callerId,
                    email = parsedEmail,
                    phoneNumber = parsedPhone,
                    statusMessage = "Connect User • Device-Only",
                    avatarSeed = callerId,
                    lastSeen = System.currentTimeMillis(),
                    isOnline = true,
                    isSaved = markSaved
                )
            )
        } else {
            database.saveContact(
                existing.copy(
                    name = callerName.ifBlank { existing.name },
                    phoneOrHandle = cleanHandle ?: existing.phoneOrHandle,
                    email = existing.email.ifBlank { parsedEmail },
                    phoneNumber = existing.phoneNumber.ifBlank { parsedPhone },
                    isOnline = true,
                    lastSeen = System.currentTimeMillis(),
                    isSaved = existing.isSaved || markSaved
                )
            )
        }
    }

    suspend fun getConversationIdForContact(contactId: String): String? =
        database.getConversationIdByContact(contactId)

    override suspend fun markConversationRead(conversationId: String) {
        database.markConversationRead(conversationId)
        if (com.connect.chat.ConnectApp.isInitialized) {
            com.connect.chat.ConnectApp.instance.notificationManager.cancelConversationNotification(conversationId)
        }
    }

    override suspend fun setConversationArchived(conversationId: String, archived: Boolean) {
        database.setConversationArchived(conversationId, archived)
    }

    override suspend fun setConversationLocked(conversationId: String, locked: Boolean) {
        database.setConversationLocked(conversationId, locked)
    }

    override suspend fun setConversationPinned(conversationId: String, pinned: Boolean) {
        database.setConversationPinned(conversationId, pinned)
    }

    override suspend fun deleteConversation(conversationId: String) {
        database.deleteConversation(conversationId)
    }

    override suspend fun startOrGetConversation(contact: Contact): String {
        val existing = database.getContact(contact.id)
        val merged = if (existing != null) {
            contact.copy(isSaved = existing.isSaved || contact.isSaved)
        } else {
            contact
        }
        database.saveContact(merged)
        val existingConvs = database.getAllConversations()
        val match = existingConvs.find { it.contactId == contact.id }
        if (match != null) {
            return match.id
        }

        val newConvId = "conv_" + contact.id
        database.saveConversation(
            conversationId = newConvId,
            contactId = contact.id,
            lastMessage = "Saved Connect ID • Ready to chat & call",
            timestamp = System.currentTimeMillis(),
            unreadCount = 0,
            isPinned = false,
            lastMessageStatus = MessageStatus.READ
        )
        return newConvId
    }

    override suspend fun recordCall(
        contactId: String,
        contactName: String,
        contactAvatarSeed: String,
        callType: CallType,
        direction: CallDirection,
        durationSeconds: Int
    ) {
        val record = CallRecord(
            id = UUID.randomUUID().toString(),
            contactId = contactId,
            contactName = contactName,
            contactAvatarSeed = contactAvatarSeed,
            callType = callType,
            direction = direction,
            timestamp = System.currentTimeMillis(),
            durationSeconds = durationSeconds
        )
        database.saveCallRecord(record)
    }

    override suspend fun getSavedContacts(): List<Contact> =
        database.getAllContacts().filter { it.isSaved }

    override suspend fun createMyStatus(
        mediaType: StatusMediaType,
        textContent: String,
        caption: String,
        backgroundColorHex: String,
        mediaLocalPath: String?,
        mediaMimeType: String?,
        mediaSizeBytes: Long?,
        mediaDurationSeconds: Int?
    ): StatusItem {
        val currentUser = database.getCurrentUser()
        val now = System.currentTimeMillis()
        val handle = currentUser.email ?: currentUser.phoneNumber ?: currentUser.phoneOrHandle
        val item = StatusItem(
            id = UUID.randomUUID().toString(),
            ownerId = currentUser.id,
            ownerName = currentUser.name,
            ownerHandle = handle,
            ownerAvatarSeed = currentUser.avatarSeed,
            mediaType = mediaType,
            textContent = textContent,
            caption = caption,
            backgroundColorHex = backgroundColorHex,
            mediaLocalPath = mediaLocalPath,
            mediaMimeType = mediaMimeType,
            mediaSizeBytes = mediaSizeBytes,
            mediaDurationSeconds = mediaDurationSeconds,
            timestamp = now,
            expiresAt = now + 24L * 60L * 60L * 1000L,
            isViewed = true
        )
        database.saveStatus(item)
        return item
    }

    override suspend fun receiveIncomingStatus(
        status: StatusItem,
        senderName: String?,
        senderHandle: String?
    ): Boolean {
        val now = System.currentTimeMillis()
        if (status.expiresAt <= now) {
            status.mediaLocalPath?.let { path -> runCatching { java.io.File(path).delete() } }
            return false
        }

        // Saved Contacts Only check: reject & discard statuses from anyone not in saved contacts
        val savedContact = database.getContact(status.ownerId)
        if (savedContact == null || !savedContact.isSaved) {
            status.mediaLocalPath?.let { path -> runCatching { java.io.File(path).delete() } }
            return false
        }

        val resolved = status.copy(
            ownerName = savedContact.name.ifBlank { senderName ?: status.ownerName },
            ownerHandle = senderHandle?.takeIf { it.isNotBlank() } ?: savedContact.phoneOrHandle,
            ownerAvatarSeed = savedContact.avatarSeed.ifBlank { status.ownerId },
            isViewed = false
        )
        database.saveStatus(resolved)
        return true
    }

    override suspend fun markStatusViewed(statusId: String) {
        database.markStatusViewed(statusId)
    }

    override suspend fun deleteMyStatus(statusId: String) {
        database.deleteStatus(statusId)
    }

    override suspend fun deleteRemoteStatus(statusId: String, ownerId: String) {
        database.deleteStatusByOwner(statusId, ownerId)
    }

    override suspend fun clearDeviceData() {
        database.clearAllDeviceData()
    }

    override suspend fun seedSampleData() {
        database.seedSampleDataIfEmpty()
    }
}
