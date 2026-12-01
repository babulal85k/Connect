package com.connect.chat.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.content.ContextCompat
import com.connect.chat.ConnectApp
import com.connect.chat.data.local.models.CallType
import com.connect.chat.data.webrtc.CallState
import com.connect.chat.ui.common.PermissionUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Foreground service that keeps Connect's Firebase Realtime listener & WebRTC calls active
 * when the app is in the background or the screen is locked.
 *
 * Uses `remoteMessaging` in standby (no 6h Android 15 timeout) and elevates to
 * `microphone` (+ `camera` for video calls) while a call is active and permissions are granted.
 */
class ConnectBackgroundService : Service() {

    private val tag = "ConnectBgService"
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateObserverJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        _isRunning.value = true
        promoteToStandbyForeground()
        observeCallAndRelayState()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_SERVICE) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val app = ConnectApp.instance
        app.firebaseRelay.initialize()

        // Ensure foreground promotion matches current state
        val activeCall = app.callManager.currentCall.value
        val incomingCall = app.firebaseRelay.incomingCall.value
        when {
            activeCall != null && activeCall.callState != CallState.ENDED -> {
                updateForegroundForOngoingCall(activeCall)
            }
            incomingCall != null -> {
                promoteWithNotification(
                    app.notificationManager.buildIncomingCallNotification(incomingCall),
                    remoteMessagingServiceType()
                )
            }
            else -> promoteToStandbyForeground()
        }

        return START_STICKY
    }

    private fun observeCallAndRelayState() {
        val app = ConnectApp.instance
        stateObserverJob?.cancel()
        stateObserverJob = serviceScope.launch {
            combine(
                app.callManager.currentCall,
                app.firebaseRelay.incomingCall
            ) { activeCall, incomingCall ->
                activeCall to incomingCall
            }.collect { (activeCall, incomingCall) ->
                when {
                    activeCall != null && activeCall.callState != CallState.ENDED -> {
                        app.notificationManager.dismissIncomingCallAlert()
                        updateForegroundForOngoingCall(activeCall)
                    }
                    incomingCall != null -> {
                        promoteWithNotification(
                            app.notificationManager.buildIncomingCallNotification(incomingCall),
                            remoteMessagingServiceType()
                        )
                        app.notificationManager.showIncomingCallAlert(incomingCall)
                    }
                    else -> {
                        app.notificationManager.dismissIncomingCallAlert()
                        promoteToStandbyForeground()
                    }
                }
            }
        }
    }

    private fun promoteToStandbyForeground() {
        val notification = ConnectApp.instance.notificationManager.buildStandbyServiceNotification()
        promoteWithNotification(notification, remoteMessagingServiceType())
    }

    private fun updateForegroundForOngoingCall(session: com.connect.chat.data.webrtc.CallSession) {
        val notification = ConnectApp.instance.notificationManager.buildOngoingCallNotification(session)
        var types = remoteMessagingServiceType()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (PermissionUtils.hasMicPermission(this)) {
                types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            }
            if (session.callType == CallType.VIDEO && PermissionUtils.hasCameraPermission(this)) {
                types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            }
        }
        promoteWithNotification(notification, types)
    }

    private fun remoteMessagingServiceType(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING
        } else {
            0
        }
    }

    private fun promoteWithNotification(notification: android.app.Notification, fgsType: Int) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(ConnectNotificationManager.SERVICE_NOTIFICATION_ID, notification, fgsType)
            } else {
                startForeground(ConnectNotificationManager.SERVICE_NOTIFICATION_ID, notification)
            }
        } catch (e: Throwable) {
            Log.w(tag, "startForeground fallback due to: ${e.message}")
            runCatching {
                startForeground(ConnectNotificationManager.SERVICE_NOTIFICATION_ID, notification)
            }
        }
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        Log.w(tag, "Foreground service timeout triggered for type=$fgsType; stopping cleanly.")
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        _isRunning.value = false
        stateObserverJob?.cancel()
        serviceScope.cancel()
        ConnectApp.instance.notificationManager.dismissIncomingCallAlert()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val ACTION_STOP_SERVICE = "com.connect.chat.STOP_BG_SERVICE"

        private val _isRunning = MutableStateFlow(false)
        val isRunning = _isRunning.asStateFlow()

        fun start(context: Context) {
            val intent = Intent(context, ConnectBackgroundService::class.java)
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (e: Throwable) {
                Log.w("ConnectBgService", "Unable to start foreground service right now: ${e.message}")
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, ConnectBackgroundService::class.java))
            } catch (_: Throwable) {}
        }
    }
}
