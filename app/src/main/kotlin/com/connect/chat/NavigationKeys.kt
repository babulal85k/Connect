package com.connect.chat

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
data object Main : NavKey

@Serializable
data class ChatDetail(
    val conversationId: String,
    val contactId: String,
    val contactName: String
) : NavKey

@Serializable
data class VideoCall(
    val contactId: String,
    val contactName: String
) : NavKey

@Serializable
data class AudioCall(
    val contactId: String,
    val contactName: String
) : NavKey

