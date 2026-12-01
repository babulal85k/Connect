package com.connect.chat.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import com.connect.chat.ConnectApp
import com.connect.chat.data.local.models.MessageType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? ConnectApp ?: return

        when (intent.action) {
            ConnectNotificationManager.ACTION_DECLINE_CALL -> {
                val callId = intent.getStringExtra(ConnectNotificationManager.EXTRA_CALL_ID).orEmpty()
                app.notificationManager.dismissIncomingCallAlert()
                if (callId.isNotBlank()) {
                    app.callManager.declineIncomingCall(callId)
                } else {
                    app.firebaseRelay.dismissIncomingCall()
                }
            }

            ConnectNotificationManager.ACTION_HANGUP_CALL -> {
                app.notificationManager.dismissIncomingCallAlert()
                app.callManager.endCall()
            }

            ConnectNotificationManager.ACTION_MARK_READ -> {
                val conversationId = intent.getStringExtra(ConnectNotificationManager.EXTRA_CONVERSATION_ID).orEmpty()
                if (conversationId.isNotBlank()) {
                    app.notificationManager.cancelConversationNotification(conversationId)
                    val pendingResult = goAsync()
                    CoroutineScope(Dispatchers.IO).launch {
                        try {
                            app.repository.markConversationRead(conversationId)
                        } finally {
                            pendingResult.finish()
                        }
                    }
                }
            }

            ConnectNotificationManager.ACTION_DIRECT_REPLY -> {
                val replyText = RemoteInput.getResultsFromIntent(intent)
                    ?.getCharSequence(ConnectNotificationManager.KEY_TEXT_REPLY)
                    ?.toString()
                    ?.trim()
                    .orEmpty()
                val conversationId = intent.getStringExtra(ConnectNotificationManager.EXTRA_CONVERSATION_ID).orEmpty()
                val contactId = intent.getStringExtra(ConnectNotificationManager.EXTRA_CONTACT_ID).orEmpty()
                val contactName = intent.getStringExtra(ConnectNotificationManager.EXTRA_CONTACT_NAME)
                    .orEmpty()
                    .ifBlank { "Connect User" }

                if (replyText.isNotBlank() && conversationId.isNotBlank() && contactId.isNotBlank()) {
                    val pendingResult = goAsync()
                    CoroutineScope(Dispatchers.IO).launch {
                        try {
                            val sentMsg = app.repository.sendMessage(
                                conversationId = conversationId,
                                recipientId = contactId,
                                content = replyText,
                                type = MessageType.TEXT
                            )
                            app.firebaseRelay.sendTransitMessage(sentMsg, contactId)
                            app.repository.markConversationRead(conversationId)
                            app.notificationManager.updateNotificationAfterQuickReply(
                                conversationId = conversationId,
                                contactId = contactId,
                                contactName = contactName,
                                replyText = replyText
                            )
                        } finally {
                            pendingResult.finish()
                        }
                    }
                }
            }
        }
    }
}
