package com.connect.chat.ui.call

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.connect.chat.ConnectApp
import com.connect.chat.MainActivity
import com.connect.chat.data.local.models.CallType
import com.connect.chat.service.ConnectNotificationManager
import com.connect.chat.ui.common.AvatarView
import com.connect.chat.ui.common.PermissionUtils
import com.connect.chat.ui.theme.ConnectAmbientBackground
import com.connect.chat.ui.theme.ConnectMissedRed
import com.connect.chat.ui.theme.ConnectTeal
import com.connect.chat.ui.theme.ConnectTheme
import com.connect.chat.ui.theme.GlassCard
import kotlinx.coroutines.launch

class IncomingCallActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureLockscreenWindow()
        enableEdgeToEdge()

        val initialCallId = intent.getStringExtra(ConnectNotificationManager.EXTRA_CALL_ID).orEmpty()
        val initialCallerId = intent.getStringExtra(ConnectNotificationManager.EXTRA_CALLER_ID).orEmpty()
        val initialCallerName = intent.getStringExtra(ConnectNotificationManager.EXTRA_CALLER_NAME).orEmpty()
            .ifBlank { "Connect Caller" }
        val initialCallerHandle = intent.getStringExtra(ConnectNotificationManager.EXTRA_CALLER_HANDLE).orEmpty()
        val initialCallType = if (intent.getStringExtra(ConnectNotificationManager.EXTRA_CALL_TYPE) == CallType.VIDEO.name) {
            CallType.VIDEO
        } else {
            CallType.AUDIO
        }

        setContent {
            val app = ConnectApp.instance
            val liveIncoming by app.firebaseRelay.incomingCall.collectAsStateWithLifecycle()
            val scope = rememberCoroutineScope()
            var isClosing by remember { mutableStateOf(false) }

            val callId = liveIncoming?.callId ?: initialCallId
            val callerId = liveIncoming?.callerId ?: initialCallerId
            val callerName = liveIncoming?.callerName ?: initialCallerName
            val callerHandle = liveIncoming?.callerHandle ?: initialCallerHandle
            val callType = liveIncoming?.callType ?: initialCallType

            // If caller cancelled or another surface handled the call, close automatically
            LaunchedEffect(liveIncoming) {
                if (liveIncoming == null && !isClosing && app.callManager.currentCall.value == null) {
                    isClosing = true
                    finish()
                }
            }

            fun acceptAndLaunchCall() {
                if (isClosing) return
                isClosing = true
                app.notificationManager.dismissIncomingCallAlert()
                scope.launch {
                    app.repository.ensureIncomingCallerContact(
                        callerId = callerId,
                        callerName = callerName,
                        callerHandle = callerHandle,
                        markSaved = true
                    )
                }
                app.callManager.acceptIncomingCall(callId, callerId, callerName, callType)
                val mainIntent = Intent(this@IncomingCallActivity, MainActivity::class.java).apply {
                    action = ConnectNotificationManager.ACTION_OPEN_ACTIVE_CALL
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(ConnectNotificationManager.EXTRA_CALLER_ID, callerId)
                    putExtra(ConnectNotificationManager.EXTRA_CALLER_NAME, callerName)
                    putExtra(ConnectNotificationManager.EXTRA_CALL_TYPE, callType.name)
                }
                startActivity(mainIntent)
                finish()
            }

            val permissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions()
            ) { results ->
                if (results.values.all { it }) {
                    acceptAndLaunchCall()
                }
            }

            ConnectTheme(darkTheme = true) {
                ConnectAmbientBackground(modifier = Modifier.fillMaxSize()) {
                    val infiniteTransition = rememberInfiniteTransition(label = "incomingRing")
                    val pulseScale by infiniteTransition.animateFloat(
                        initialValue = 1f,
                        targetValue = 1.25f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(1100, easing = FastOutSlowInEasing),
                            repeatMode = RepeatMode.Reverse
                        ),
                        label = "pulse"
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .safeDrawingPadding()
                            .padding(horizontal = 24.dp, vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Surface(
                            color = ConnectTeal.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = ConnectTeal,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Connect Encrypted ${if (callType == CallType.VIDEO) "Video" else "Audio"} Call",
                                    color = ConnectTeal,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        GlassCard(
                            shape = RoundedCornerShape(28.dp),
                            elevated = true,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 32.dp, horizontal = 20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Box(
                                        modifier = Modifier
                                            .size(118.dp)
                                            .scale(pulseScale)
                                            .clip(CircleShape)
                                            .background(ConnectTeal.copy(alpha = 0.16f))
                                    )
                                    AvatarView(
                                        name = callerName,
                                        seed = callerId,
                                        size = 96.dp,
                                        isOnline = true
                                    )
                                }

                                Spacer(modifier = Modifier.height(22.dp))

                                Text(
                                    text = callerName,
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )

                                if (callerHandle.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = callerHandle,
                                        fontSize = 14.sp,
                                        color = ConnectTeal,
                                        fontWeight = FontWeight.Medium
                                    )
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (callType == CallType.VIDEO) Icons.Default.Videocam else Icons.Default.Call,
                                        contentDescription = null,
                                        tint = ConnectTeal,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Incoming ${if (callType == CallType.VIDEO) "video" else "voice"} call...",
                                        fontSize = 15.sp,
                                        color = Color.White.copy(alpha = 0.78f)
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 16.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                IconButton(
                                    onClick = {
                                        isClosing = true
                                        app.notificationManager.dismissIncomingCallAlert()
                                        if (callId.isNotBlank()) {
                                            app.callManager.declineIncomingCall(callId)
                                        }
                                        finish()
                                    },
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(CircleShape)
                                        .background(ConnectMissedRed)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CallEnd,
                                        contentDescription = "Decline Call",
                                        tint = Color.White,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Text("Decline", color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp)
                            }

                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                IconButton(
                                    onClick = {
                                        val granted = if (callType == CallType.VIDEO) {
                                            PermissionUtils.hasVideoCallPermissions(this@IncomingCallActivity)
                                        } else {
                                            PermissionUtils.hasMicPermission(this@IncomingCallActivity)
                                        }
                                        if (granted) {
                                            acceptAndLaunchCall()
                                        } else {
                                            val perms = if (callType == CallType.VIDEO) {
                                                PermissionUtils.videoCallPermissions()
                                            } else {
                                                PermissionUtils.audioCallPermissions()
                                            }
                                            permissionLauncher.launch(perms)
                                        }
                                    },
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(CircleShape)
                                        .background(ConnectTeal)
                                ) {
                                    Icon(
                                        imageVector = if (callType == CallType.VIDEO) Icons.Default.Videocam else Icons.Default.Call,
                                        contentDescription = "Accept Call",
                                        tint = Color.White,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Text("Accept", color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp)
                            }
                        }
                    }
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun configureLockscreenWindow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            km?.requestDismissKeyguard(this, null)
        } else {
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
}
