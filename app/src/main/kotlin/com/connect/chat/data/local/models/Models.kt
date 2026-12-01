package com.connect.chat.data.local.models

import kotlinx.serialization.Serializable

@Serializable
enum class MessageType {
    TEXT,
    AUDIO,
    IMAGE,
    VIDEO,
    FILE,
    CALL_LOG,
    SYSTEM
}

@Serializable
enum class MessageStatus {
    SENDING,
    SENT,
    DELIVERED,
    READ
}

@Serializable
enum class CallType {
    AUDIO,
    VIDEO
}

@Serializable
enum class CallDirection {
    INCOMING,
    OUTGOING,
    MISSED
}

@Serializable
enum class StatusMediaType {
    TEXT,
    IMAGE,
    VIDEO
}

@Serializable
data class StatusItem(
    val id: String,
    val ownerId: String,
    val ownerName: String,
    val ownerHandle: String = "",
    val ownerAvatarSeed: String = ownerId,
    val mediaType: StatusMediaType = StatusMediaType.TEXT,
    val textContent: String = "",
    val caption: String = "",
    val backgroundColorHex: String = "#00897B",
    val mediaLocalPath: String? = null,
    val mediaMimeType: String? = null,
    val mediaSizeBytes: Long? = null,
    val mediaDurationSeconds: Int? = null,
    val timestamp: Long = System.currentTimeMillis(),
    val expiresAt: Long = timestamp + 24L * 60L * 60L * 1000L,
    val isViewed: Boolean = false
)

@Serializable
data class User(
    val id: String,
    val name: String,
    val phoneOrHandle: String,
    val email: String? = null,
    val phoneNumber: String? = null,
    val statusMessage: String = "Hey there! I am using Connect (Device-Only Storage).",
    val avatarSeed: String = "me",
    val isOnline: Boolean = true
)

@Serializable
data class Contact(
    val id: String,
    val name: String,
    val phoneOrHandle: String,
    val email: String = "",
    val phoneNumber: String = "",
    val statusMessage: String = "Available",
    val avatarSeed: String = "",
    val lastSeen: Long = System.currentTimeMillis(),
    val isOnline: Boolean = false,
    val isSaved: Boolean = true
)

@Serializable
data class Conversation(
    val id: String,
    val contactId: String,
    val contactName: String,
    val contactPhoneOrHandle: String,
    val contactAvatarSeed: String,
    val lastMessage: String,
    val lastMessageTimestamp: Long,
    val unreadCount: Int = 0,
    val isPinned: Boolean = false,
    val isArchived: Boolean = false,
    val isLocked: Boolean = false,
    val isOnline: Boolean = false,
    val lastMessageStatus: MessageStatus = MessageStatus.READ
)

@Serializable
data class Message(
    val id: String,
    val conversationId: String,
    val senderId: String,
    val receiverId: String,
    val content: String,
    val type: MessageType = MessageType.TEXT,
    val status: MessageStatus = MessageStatus.SENT,
    val timestamp: Long = System.currentTimeMillis(),
    val mediaDurationSeconds: Int? = null,
    val mediaLocalPath: String? = null,
    val mediaFileName: String? = null,
    val mediaMimeType: String? = null,
    val mediaSizeBytes: Long? = null,
    val isDeviceOnly: Boolean = true
)

@Serializable
data class CallRecord(
    val id: String,
    val contactId: String,
    val contactName: String,
    val contactAvatarSeed: String,
    val callType: CallType,
    val direction: CallDirection,
    val timestamp: Long = System.currentTimeMillis(),
    val durationSeconds: Int = 0
)

data class StorageStats(
    val totalMessagesOnDevice: Int,
    val totalConversations: Int,
    val totalCallRecords: Int,
    val databaseSizeBytes: Long,
    val cloudRetentionBytes: Long = 0L // Guaranteed 0 Bytes cloud retention!
)
