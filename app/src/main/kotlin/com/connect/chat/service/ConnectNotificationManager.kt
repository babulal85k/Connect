package com.connect.chat.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import com.connect.chat.MainActivity
import com.connect.chat.R
import com.connect.chat.data.firebase.IncomingCallEvent
import com.connect.chat.data.local.models.CallType
import com.connect.chat.data.local.models.Message
import com.connect.chat.data.local.models.MessageType
import com.connect.chat.data.webrtc.CallSession
import com.connect.chat.ui.call.IncomingCallActivity
import java.util.concurrent.ConcurrentHashMap

class ConnectNotificationManager(private val context: Context) {

    private val tag = "ConnectNotifications"
    private val systemNotificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private val conversationHistory = ConcurrentHashMap<String, MutableList<HistoryEntry>>()
    private val activeRingLock = Any()

    private var ringtonePlayer: MediaPlayer? = null
    private var ringWakeLock: PowerManager.WakeLock? = null
    private var activeRingingCallId: String? = null

    data class HistoryEntry(
        val senderName: String,
        val text: String,
        val timestamp: Long
    )

    init {
        createNotificationChannels()
    }

    fun createNotificationChannels() {
        val serviceChannel = NotificationChannel(
            CHANNEL_SERVICE,
            "Background Connection",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Keeps Connect ready for real-time messages and incoming calls in the background."
            setShowBadge(false)
            enableSound(false)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        }

        val defaultMessageSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val messageAudioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_COMMUNICATION_INSTANT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val messageChannel = NotificationChannel(
            CHANNEL_MESSAGES,
            "Chat Messages",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Incoming chat alerts with sound, lockscreen display, and quick reply."
            setSound(defaultMessageSound, messageAudioAttrs)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 180, 100, 180)
            enableLights(true)
            setShowBadge(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        val callChannel = NotificationChannel(
            CHANNEL_CALLS,
            "Incoming Calls",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Full-screen lockscreen alerts for incoming audio and video calls."
            setSound(null, null) // Ringtone managed via Ringtone/MediaPlayer for continuous looping
            enableVibration(false)
            enableLights(true)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setBypassDnd(true)
        }

        val ongoingCallChannel = NotificationChannel(
            CHANNEL_ONGOING_CALL,
            "Ongoing Calls",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Active audio or video call controls."
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        systemNotificationManager.createNotificationChannels(
            listOf(serviceChannel, messageChannel, callChannel, ongoingCallChannel)
        )
    }

    private fun NotificationChannel.enableSound(enabled: Boolean) {
        if (!enabled) setSound(null, null)
    }

    fun buildStandbyServiceNotification(): Notification {
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            REQ_OPEN_APP,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(context, CHANNEL_SERVICE)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Connect Active")
            .setContentText("Ready for background calls & realtime chats")
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(contentIntent)
            .build()
    }

    fun showIncomingMessageNotification(
        message: Message,
        senderName: String,
        senderHandle: String?,
        wakeScreen: Boolean,
        showLockscreenPreview: Boolean
    ) {
        val displayTitle = senderName.takeIf { it.isNotBlank() }
            ?: senderHandle?.takeIf { it.isNotBlank() }
            ?: "Connect User"

        val formattedContent = formatMessagePreview(message)

        val history = conversationHistory.getOrPut(message.conversationId) { mutableListOf() }
        synchronized(history) {
            history.add(HistoryEntry(displayTitle, formattedContent, message.timestamp))
            if (history.size > 6) {
                history.removeAt(0)
            }
        }

        if (wakeScreen) {
            wakeScreenBriefly(4_500L)
        }

        if (!hasPostNotificationPermission()) return

        val notificationId = messageNotificationId(message.conversationId)
        val openChatIntent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_CHAT
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            putExtra(EXTRA_CONVERSATION_ID, message.conversationId)
            putExtra(EXTRA_CONTACT_ID, message.senderId)
            putExtra(EXTRA_CONTACT_NAME, displayTitle)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openChatIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val selfPerson = Person.Builder().setName("You").build()
        val senderPerson = Person.Builder()
            .setName(displayTitle)
            .setKey(message.senderId)
            .setImportant(true)
            .build()

        val messagingStyle = NotificationCompat.MessagingStyle(selfPerson)
            .setConversationTitle(displayTitle)

        synchronized(history) {
            history.forEach { entry ->
                messagingStyle.addMessage(entry.text, entry.timestamp, senderPerson)
            }
        }

        // Direct Reply action
        val remoteInput = RemoteInput.Builder(KEY_TEXT_REPLY)
            .setLabel("Reply to $displayTitle")
            .build()

        val replyIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = ACTION_DIRECT_REPLY
            putExtra(EXTRA_CONVERSATION_ID, message.conversationId)
            putExtra(EXTRA_CONTACT_ID, message.senderId)
            putExtra(EXTRA_CONTACT_NAME, displayTitle)
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
        }
        val replyPendingIntentFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val replyPendingIntent = PendingIntent.getBroadcast(
            context,
            notificationId + 10_000,
            replyIntent,
            replyPendingIntentFlags
        )

        val replyAction = NotificationCompat.Action.Builder(
            R.drawable.ic_notification,
            "Reply",
            replyPendingIntent
        )
            .addRemoteInput(remoteInput)
            .setAllowGeneratedReplies(true)
            .build()

        // Mark as Read action
        val markReadIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = ACTION_MARK_READ
            putExtra(EXTRA_CONVERSATION_ID, message.conversationId)
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
        }
        val markReadPendingIntent = PendingIntent.getBroadcast(
            context,
            notificationId + 20_000,
            markReadIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val publicFallbackNotification = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Connect")
            .setContentText("New encrypted message received")
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()

        val defaultSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val builder = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(displayTitle)
            .setContentText(formattedContent)
            .setStyle(messagingStyle)
            .addPerson(senderPerson)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setSound(defaultSound)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .setWhen(message.timestamp)
            .setShowWhen(true)
            .setContentIntent(contentPendingIntent)
            .addAction(replyAction)
            .addAction(R.drawable.ic_notification, "Mark Read", markReadPendingIntent)
            .setVisibility(
                if (showLockscreenPreview) NotificationCompat.VISIBILITY_PUBLIC
                else NotificationCompat.VISIBILITY_PRIVATE
            )
            .setPublicVersion(publicFallbackNotification)

        try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        } catch (se: SecurityException) {
            Log.w(tag, "Missing POST_NOTIFICATIONS permission: ${se.message}")
        }
    }

    fun updateNotificationAfterQuickReply(
        conversationId: String,
        contactId: String,
        contactName: String,
        replyText: String
    ) {
        if (!hasPostNotificationPermission()) return
        val notificationId = messageNotificationId(conversationId)
        val selfPerson = Person.Builder().setName("You").build()
        val contactPerson = Person.Builder().setName(contactName).setKey(contactId).build()

        val history = conversationHistory.getOrPut(conversationId) { mutableListOf() }
        synchronized(history) {
            history.add(HistoryEntry("You", replyText, System.currentTimeMillis()))
            if (history.size > 6) history.removeAt(0)
        }

        val style = NotificationCompat.MessagingStyle(selfPerson)
            .setConversationTitle(contactName)
        synchronized(history) {
            history.forEach { entry ->
                val person = if (entry.senderName == "You") selfPerson else contactPerson
                style.addMessage(entry.text, entry.timestamp, person)
            }
        }

        val openChatIntent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_CHAT
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            putExtra(EXTRA_CONVERSATION_ID, conversationId)
            putExtra(EXTRA_CONTACT_ID, contactId)
            putExtra(EXTRA_CONTACT_NAME, contactName)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openChatIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_notification)
            .setStyle(style)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (_: SecurityException) {}
    }

    fun cancelConversationNotification(conversationId: String) {
        conversationHistory.remove(conversationId)
        systemNotificationManager.cancel(messageNotificationId(conversationId))
    }

    fun buildIncomingCallNotification(call: IncomingCallEvent): Notification {
        val fullScreenIntent = Intent(context, IncomingCallActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_CALL_ID, call.callId)
            putExtra(EXTRA_CALLER_ID, call.callerId)
            putExtra(EXTRA_CALLER_NAME, call.callerName)
            putExtra(EXTRA_CALLER_HANDLE, call.callerHandle)
            putExtra(EXTRA_CALL_TYPE, call.callType.name)
        }
        val fullScreenPendingIntent = PendingIntent.getActivity(
            context,
            REQ_INCOMING_CALL_FULLSCREEN,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val answerIntent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_ANSWER_CALL
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_CALL_ID, call.callId)
            putExtra(EXTRA_CALLER_ID, call.callerId)
            putExtra(EXTRA_CALLER_NAME, call.callerName)
            putExtra(EXTRA_CALLER_HANDLE, call.callerHandle)
            putExtra(EXTRA_CALL_TYPE, call.callType.name)
        }
        val answerPendingIntent = PendingIntent.getActivity(
            context,
            REQ_ANSWER_CALL,
            answerIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val declineIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = ACTION_DECLINE_CALL
            putExtra(EXTRA_CALL_ID, call.callId)
        }
        val declinePendingIntent = PendingIntent.getBroadcast(
            context,
            REQ_DECLINE_CALL,
            declineIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val callerPerson = Person.Builder()
            .setName(call.callerName.ifBlank { "Connect Caller" })
            .setKey(call.callerId)
            .setImportant(true)
            .build()

        val callSubtitle = if (call.callType == CallType.VIDEO) {
            "Incoming Connect Video Call"
        } else {
            "Incoming Connect Audio Call"
        }

        val callStyle = NotificationCompat.CallStyle.forIncomingCall(
            callerPerson,
            declinePendingIntent,
            answerPendingIntent
        ).setIsVideo(call.callType == CallType.VIDEO)

        return NotificationCompat.Builder(context, CHANNEL_CALLS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(call.callerName.ifBlank { "Connect Caller" })
            .setContentText(callSubtitle)
            .setStyle(callStyle)
            .addPerson(callerPerson)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(fullScreenPendingIntent)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .build()
    }

    fun buildOngoingCallNotification(session: CallSession): Notification {
        val openCallIntent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_ACTIVE_CALL
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            putExtra(EXTRA_CALLER_ID, session.contactId)
            putExtra(EXTRA_CALLER_NAME, session.contactName)
            putExtra(EXTRA_CALL_TYPE, session.callType.name)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            REQ_ONGOING_CALL,
            openCallIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val hangupIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = ACTION_HANGUP_CALL
        }
        val hangupPendingIntent = PendingIntent.getBroadcast(
            context,
            REQ_HANGUP_CALL,
            hangupIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val remotePerson = Person.Builder()
            .setName(session.contactName.ifBlank { "Connect Call" })
            .setKey(session.contactId)
            .setImportant(true)
            .build()

        val statusLabel = when {
            session.callType == CallType.VIDEO -> "Video call in progress"
            else -> "Audio call in progress"
        }

        val callStyle = NotificationCompat.CallStyle.forOngoingCall(
            remotePerson,
            hangupPendingIntent
        ).setIsVideo(session.callType == CallType.VIDEO)

        return NotificationCompat.Builder(context, CHANNEL_ONGOING_CALL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(session.contactName.ifBlank { "Connect Call" })
            .setContentText(statusLabel)
            .setStyle(callStyle)
            .addPerson(remotePerson)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setSilent(true)
            .setUsesChronometer(true)
            .setContentIntent(contentPendingIntent)
            .build()
    }

    fun showIncomingCallAlert(call: IncomingCallEvent) {
        startCallRingtoneAndVibration(call.callId)
        wakeScreenBriefly(45_000L, keepRingWake = true)

        if (!hasPostNotificationPermission()) return
        try {
            NotificationManagerCompat.from(context)
                .notify(INCOMING_CALL_NOTIFICATION_ID, buildIncomingCallNotification(call))
        } catch (se: SecurityException) {
            Log.w(tag, "Unable to post incoming call notification: ${se.message}")
        }
    }

    fun dismissIncomingCallAlert() {
        stopCallRingtoneAndVibration()
        systemNotificationManager.cancel(INCOMING_CALL_NOTIFICATION_ID)
    }

    fun startCallRingtoneAndVibration(callId: String) {
        synchronized(activeRingLock) {
            if (activeRingingCallId == callId && ringtonePlayer != null) return
            stopCallRingtoneInternal()
            activeRingingCallId = callId

            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            val ringerMode = audioManager?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL

            if (ringerMode == AudioManager.RINGER_MODE_NORMAL) {
                try {
                    val ringtoneUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                        ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                    if (ringtoneUri != null) {
                        val player = MediaPlayer().apply {
                            setAudioAttributes(
                                AudioAttributes.Builder()
                                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                    .build()
                            )
                            setDataSource(context, ringtoneUri)
                            isLooping = true
                            setOnPreparedListener { mp ->
                                runCatching { mp.start() }
                            }
                            setOnErrorListener { _, _, _ -> true }
                            prepareAsync()
                        }
                        ringtonePlayer = player
                    }
                } catch (e: Exception) {
                    Log.w(tag, "Unable to start call ringtone: ${e.message}")
                }
            }

            if (ringerMode != AudioManager.RINGER_MODE_SILENT) {
                try {
                    val vibrator = getVibrator()
                    val pattern = longArrayOf(0, 650, 550)
                    vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
                } catch (e: Exception) {
                    Log.w(tag, "Unable to start call vibration: ${e.message}")
                }
            }
        }
    }

    fun stopCallRingtoneAndVibration() {
        synchronized(activeRingLock) {
            stopCallRingtoneInternal()
            activeRingingCallId = null
        }
    }

    private fun stopCallRingtoneInternal() {
        try {
            ringtonePlayer?.let { player ->
                if (player.isPlaying) {
                    player.stop()
                }
                player.release()
            }
        } catch (_: Exception) {}
        ringtonePlayer = null

        try {
            getVibrator()?.cancel()
        } catch (_: Exception) {}

        try {
            if (ringWakeLock?.isHeld == true) {
                ringWakeLock?.release()
            }
        } catch (_: Exception) {}
        ringWakeLock = null
    }

    @Suppress("DEPRECATION")
    @SuppressLint("WakelockTimeout")
    fun wakeScreenBriefly(timeoutMs: Long = 4_500L, keepRingWake: Boolean = false) {
        try {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            val wakeLock = pm.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                    PowerManager.ACQUIRE_CAUSES_WAKEUP or
                    PowerManager.ON_AFTER_RELEASE,
                "Connect:WakeAlert"
            ).apply {
                setReferenceCounted(false)
            }
            wakeLock.acquire(timeoutMs)
            if (keepRingWake) {
                synchronized(activeRingLock) {
                    if (ringWakeLock?.isHeld == true) {
                        runCatching { ringWakeLock?.release() }
                    }
                    ringWakeLock = wakeLock
                }
            }
        } catch (e: Exception) {
            Log.w(tag, "WakeLock skipped: ${e.message}")
        }
    }

    private fun getVibrator(): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    private fun hasPostNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun formatMessagePreview(message: Message): String {
        return when (message.type) {
            MessageType.IMAGE -> "📷 Photo" + message.content.takeIf { it.isNotBlank() }?.let { ": $it" }.orEmpty()
            MessageType.VIDEO -> "🎬 Video" + message.content.takeIf { it.isNotBlank() }?.let { ": $it" }.orEmpty()
            MessageType.AUDIO -> "🎙️ Voice message" + (message.mediaDurationSeconds?.let { " (${it}s)" } ?: "")
            MessageType.FILE -> "📎 ${message.mediaFileName ?: message.content.ifBlank { "Document" }}"
            else -> message.content.ifBlank { "New message" }
        }
    }

    private fun messageNotificationId(conversationId: String): Int =
        20_000 + (conversationId.hashCode() and 0x7FFF)

    companion object {
        const val CHANNEL_SERVICE = "connect_bg_service"
        const val CHANNEL_MESSAGES = "connect_messages_v2"
        const val CHANNEL_CALLS = "connect_calls_v2"
        const val CHANNEL_ONGOING_CALL = "connect_ongoing_call"

        const val SERVICE_NOTIFICATION_ID = 1001
        const val INCOMING_CALL_NOTIFICATION_ID = 1002

        const val ACTION_OPEN_CHAT = "com.connect.chat.ACTION_OPEN_CHAT"
        const val ACTION_ANSWER_CALL = "com.connect.chat.ACTION_ANSWER_CALL"
        const val ACTION_DECLINE_CALL = "com.connect.chat.ACTION_DECLINE_CALL"
        const val ACTION_HANGUP_CALL = "com.connect.chat.ACTION_HANGUP_CALL"
        const val ACTION_OPEN_ACTIVE_CALL = "com.connect.chat.ACTION_OPEN_ACTIVE_CALL"
        const val ACTION_DIRECT_REPLY = "com.connect.chat.ACTION_DIRECT_REPLY"
        const val ACTION_MARK_READ = "com.connect.chat.ACTION_MARK_READ"

        const val EXTRA_CONVERSATION_ID = "extra_conversation_id"
        const val EXTRA_CONTACT_ID = "extra_contact_id"
        const val EXTRA_CONTACT_NAME = "extra_contact_name"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
        const val EXTRA_CALL_ID = "extra_call_id"
        const val EXTRA_CALLER_ID = "extra_caller_id"
        const val EXTRA_CALLER_NAME = "extra_caller_name"
        const val EXTRA_CALLER_HANDLE = "extra_caller_handle"
        const val EXTRA_CALL_TYPE = "extra_call_type"

        const val KEY_TEXT_REPLY = "key_connect_text_reply"

        private const val REQ_OPEN_APP = 101
        private const val REQ_INCOMING_CALL_FULLSCREEN = 102
        private const val REQ_ANSWER_CALL = 103
        private const val REQ_DECLINE_CALL = 104
        private const val REQ_ONGOING_CALL = 105
        private const val REQ_HANGUP_CALL = 106
    }
}
