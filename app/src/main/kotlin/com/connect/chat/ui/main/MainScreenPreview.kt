package com.connect.chat.ui.main

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.connect.chat.data.local.models.CallDirection
import com.connect.chat.data.local.models.CallRecord
import com.connect.chat.data.local.models.CallType
import com.connect.chat.data.local.models.Conversation
import com.connect.chat.data.local.models.Message
import com.connect.chat.data.local.models.MessageStatus
import com.connect.chat.data.local.models.MessageType
import com.connect.chat.data.local.models.StorageStats
import com.connect.chat.ui.chat.MessageBubbleItem
import com.connect.chat.ui.theme.ConnectIncomingBubbleLight
import com.connect.chat.ui.theme.ConnectOutgoingBubbleLight
import com.connect.chat.ui.theme.ConnectTheme

@Preview(showBackground = true)
@Composable
fun ChatsTabPreview() {
    val sampleConvs = listOf(
        Conversation(
            id = "conv_1",
            contactId = "c_1",
            contactName = "Sarah Jenkins",
            contactPhoneOrHandle = "+1 555-0142",
            contactAvatarSeed = "sarah",
            lastMessage = "Can we test the video call feature now?",
            lastMessageTimestamp = System.currentTimeMillis() - 1000 * 60 * 5,
            unreadCount = 2,
            isPinned = true,
            isOnline = true,
            lastMessageStatus = MessageStatus.DELIVERED
        ),
        Conversation(
            id = "conv_2",
            contactId = "c_2",
            contactName = "Alex Rivera",
            contactPhoneOrHandle = "+1 555-0178",
            contactAvatarSeed = "alex",
            lastMessage = "All chats saved straight to device SQLite!",
            lastMessageTimestamp = System.currentTimeMillis() - 1000 * 60 * 60,
            unreadCount = 0,
            isPinned = false,
            isOnline = false,
            lastMessageStatus = MessageStatus.READ
        )
    )

    ConnectTheme {
        ChatsTabContent(conversations = sampleConvs, onConversationClick = {})
    }
}

@Preview(showBackground = true)
@Composable
fun MessageBubblePreview() {
    ConnectTheme {
        Box(modifier = Modifier.padding(16.dp)) {
            MessageBubbleItem(
                message = Message(
                    id = "msg_1",
                    conversationId = "conv_1",
                    senderId = "me",
                    receiverId = "c_1",
                    content = "Hey! Notice that Firebase is only an ephemeral transit pipe. This message is strictly on our devices.",
                    type = MessageType.TEXT,
                    status = MessageStatus.READ,
                    timestamp = System.currentTimeMillis()
                ),
                isOutgoing = true,
                outgoingBg = ConnectOutgoingBubbleLight,
                incomingBg = ConnectIncomingBubbleLight
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
fun VaultTabPreview() {
    ConnectTheme {
        VaultTabContent(
            storageStats = StorageStats(
                totalMessagesOnDevice = 142,
                totalConversations = 12,
                totalCallRecords = 8,
                databaseSizeBytes = 94208L,
                cloudRetentionBytes = 0L
            ),
            onClearCache = {},
            onReseedSampleData = {}
        )
    }
}
