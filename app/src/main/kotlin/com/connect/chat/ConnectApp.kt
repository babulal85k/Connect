package com.connect.chat

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.PowerManager
import com.connect.chat.data.firebase.AuthManager
import com.connect.chat.data.firebase.FirebaseRelayManager
import com.connect.chat.data.local.AppLockManager
import com.connect.chat.data.local.ChatPreferences
import com.connect.chat.data.local.ConnectDatabase
import com.connect.chat.data.local.LocalChatRepository
import com.connect.chat.data.local.models.CallType
import com.connect.chat.data.local.models.Message
import com.connect.chat.data.webrtc.WebRtcCallManager
import com.connect.chat.service.ConnectBackgroundService
import com.connect.chat.service.ConnectNotificationManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicInteger

sealed class NotificationNavTarget {
    data class OpenChat(
        val conversationId: String,
        val contactId: String,
        val contactName: String
    ) : NotificationNavTarget()

    data class AnswerIncomingCall(
        val callId: String,
        val callerId: String,
        val callerName: String,
        val callerHandle: String,
        val callType: CallType
    ) : NotificationNavTarget()

    data class OpenActiveCall(
        val contactId: String,
        val contactName: String,
        val callType: CallType
    ) : NotificationNavTarget()
}

class ConnectApp : Application() {

    lateinit var database: ConnectDatabase
        private set

    lateinit var repository: LocalChatRepository
        private set

    lateinit var appLockManager: AppLockManager
        private set

    lateinit var chatPreferences: ChatPreferences
        private set

    lateinit var notificationManager: ConnectNotificationManager
        private set

    lateinit var firebaseRelay: FirebaseRelayManager
        private set

    lateinit var authManager: AuthManager
        private set

    lateinit var callManager: WebRtcCallManager
        private set

    private val appScope = CoroutineScope(Dispatchers.IO)
    private val startedActivities = AtomicInteger(0)

    @Volatile
    var activeForegroundConversationId: String? = null

    private val _pendingNavTarget = MutableStateFlow<NotificationNavTarget?>(null)
    val pendingNavTarget = _pendingNavTarget.asStateFlow()

    val isAppInForeground: Boolean
        get() = startedActivities.get() > 0

    override fun onCreate() {
        super.onCreate()
        instance = this

        database = ConnectDatabase(this)
        repository = LocalChatRepository(database)
        appLockManager = AppLockManager(this)
        chatPreferences = ChatPreferences(this)
        notificationManager = ConnectNotificationManager(this)
        firebaseRelay = FirebaseRelayManager(this, repository)
        authManager = AuthManager(this, repository)
        callManager = WebRtcCallManager(this, repository, firebaseRelay)

        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
            override fun onActivityStarted(activity: Activity) {
                startedActivities.incrementAndGet()
            }
            override fun onActivityResumed(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivityStopped(activity: Activity) {
                val count = startedActivities.decrementAndGet()
                if (count < 0) startedActivities.set(0)
            }
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })

        // Seed initial device data, init Firebase Relay, and attach Auth listener
        appScope.launch {
            repository.seedSampleData()
        }
        firebaseRelay.initialize()
        authManager.initialize { uid, name, phoneOrHandle, email, phoneNumber, statusMessage, avatarSeed ->
            firebaseRelay.onUserAuthenticated(uid, name, phoneOrHandle, email, phoneNumber, statusMessage, avatarSeed)
            ConnectBackgroundService.start(this)
        }
    }

    fun onIncomingMessageArrived(message: Message, senderName: String?, senderHandle: String?) {
        val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
        val isScreenOn = powerManager?.isInteractive ?: true
        val viewingSameChat = isAppInForeground && isScreenOn &&
            activeForegroundConversationId == message.conversationId

        if (viewingSameChat) {
            return
        }

        val wakeScreen = chatPreferences.wakeScreenOnMessage.value || !isScreenOn
        val showLockscreenPreview = chatPreferences.showLockscreenPreview.value
        notificationManager.showIncomingMessageNotification(
            message = message,
            senderName = senderName.orEmpty(),
            senderHandle = senderHandle,
            wakeScreen = wakeScreen,
            showLockscreenPreview = showLockscreenPreview
        )
    }

    fun handleNotificationIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            ConnectNotificationManager.ACTION_OPEN_CHAT -> {
                val convId = intent.getStringExtra(ConnectNotificationManager.EXTRA_CONVERSATION_ID).orEmpty()
                val contactId = intent.getStringExtra(ConnectNotificationManager.EXTRA_CONTACT_ID).orEmpty()
                val contactName = intent.getStringExtra(ConnectNotificationManager.EXTRA_CONTACT_NAME)
                    .orEmpty()
                    .ifBlank { "Connect User" }
                if (convId.isNotBlank() && contactId.isNotBlank()) {
                    notificationManager.cancelConversationNotification(convId)
                    _pendingNavTarget.value = NotificationNavTarget.OpenChat(convId, contactId, contactName)
                }
            }
            ConnectNotificationManager.ACTION_ANSWER_CALL -> {
                val callId = intent.getStringExtra(ConnectNotificationManager.EXTRA_CALL_ID).orEmpty()
                val callerId = intent.getStringExtra(ConnectNotificationManager.EXTRA_CALLER_ID).orEmpty()
                val callerName = intent.getStringExtra(ConnectNotificationManager.EXTRA_CALLER_NAME)
                    .orEmpty()
                    .ifBlank { "Connect Caller" }
                val callerHandle = intent.getStringExtra(ConnectNotificationManager.EXTRA_CALLER_HANDLE).orEmpty()
                val callType = if (intent.getStringExtra(ConnectNotificationManager.EXTRA_CALL_TYPE) == CallType.VIDEO.name) {
                    CallType.VIDEO
                } else {
                    CallType.AUDIO
                }
                if (callId.isNotBlank() && callerId.isNotBlank()) {
                    notificationManager.dismissIncomingCallAlert()
                    _pendingNavTarget.value = NotificationNavTarget.AnswerIncomingCall(
                        callId = callId,
                        callerId = callerId,
                        callerName = callerName,
                        callerHandle = callerHandle,
                        callType = callType
                    )
                }
            }
            ConnectNotificationManager.ACTION_OPEN_ACTIVE_CALL -> {
                val contactId = intent.getStringExtra(ConnectNotificationManager.EXTRA_CALLER_ID).orEmpty()
                val contactName = intent.getStringExtra(ConnectNotificationManager.EXTRA_CALLER_NAME)
                    .orEmpty()
                    .ifBlank { "Connect Call" }
                val callType = if (intent.getStringExtra(ConnectNotificationManager.EXTRA_CALL_TYPE) == CallType.VIDEO.name) {
                    CallType.VIDEO
                } else {
                    CallType.AUDIO
                }
                if (contactId.isNotBlank()) {
                    _pendingNavTarget.value = NotificationNavTarget.OpenActiveCall(
                        contactId = contactId,
                        contactName = contactName,
                        callType = callType
                    )
                }
            }
        }
    }

    fun consumePendingNavTarget() {
        _pendingNavTarget.value = null
    }

    companion object {
        lateinit var instance: ConnectApp
            private set

        val isInitialized: Boolean
            get() = ::instance.isInitialized
    }
}
