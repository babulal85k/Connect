package com.connect.chat.ui.call

import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.connect.chat.ConnectApp
import com.connect.chat.data.webrtc.CallState
import com.connect.chat.ui.common.AvatarView
import com.connect.chat.ui.common.PermissionUtils
import com.connect.chat.ui.theme.ConnectDarkBackground
import com.connect.chat.ui.theme.ConnectMissedRed
import com.connect.chat.ui.theme.ConnectTeal
import java.util.Locale

@Composable
fun AudioCallScreen(
    contactId: String,
    contactName: String,
    onCallEnded: () -> Unit
) {
    val context = LocalContext.current
    val app = ConnectApp.instance
    val callManager = app.callManager
    val callSession by callManager.currentCall.collectAsStateWithLifecycle()

    var hasMicPermission by remember {
        mutableStateOf(PermissionUtils.hasMicPermission(context))
    }

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasMicPermission = results.values.all { it }
        if (hasMicPermission) {
            callManager.retryMediaTracksIfPermitted()
        }
    }

    LaunchedEffect(Unit) {
        if (!hasMicPermission) {
            micLauncher.launch(PermissionUtils.audioCallPermissions())
        } else {
            callManager.retryMediaTracksIfPermitted()
        }
    }

    var hasEnded by remember { mutableStateOf(false) }

    LaunchedEffect(callSession?.callState) {
        if (!hasEnded && (callSession == null || callSession?.callState == CallState.ENDED)) {
            hasEnded = true
            onCallEnded()
        }
    }

    val session = callSession

    val infiniteTransition = rememberInfiniteTransition(label = "audioPulse")
    val waveScale1 by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "wave1"
    )
    val waveScale2 by infiniteTransition.animateFloat(
        initialValue = 1.1f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "wave2"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF0F262C),
                        ConnectDarkBackground
                    )
                )
            )
    ) {
        // Top Security badge
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 56.dp),
            horizontalArrangement = Arrangement.Center
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.4f),
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Lock,
                        contentDescription = null,
                        tint = ConnectTeal,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Realtime Audio • WebRTC Direct",
                        fontSize = 12.sp,
                        color = Color.White
                    )
                }
            }
        }

        // Center Content: Concentric Pulsing Audio Waves & Avatar
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (session?.callState == CallState.CONNECTED) {
                    // Outer wave
                    Box(
                        modifier = Modifier
                            .size((130 * waveScale2).dp)
                            .clip(CircleShape)
                            .background(ConnectTeal.copy(alpha = 0.08f))
                    )
                    // Inner wave
                    Box(
                        modifier = Modifier
                            .size((130 * waveScale1).dp)
                            .clip(CircleShape)
                            .background(ConnectTeal.copy(alpha = 0.18f))
                    )
                }

                AvatarView(
                    name = contactName,
                    seed = contactId,
                    size = 130.dp,
                    isOnline = true,
                    showOnlineBadge = false
                )
            }

            Spacer(modifier = Modifier.height(28.dp))

            Text(
                text = contactName,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )

            Spacer(modifier = Modifier.height(8.dp))

            val statusText = when (session?.callState) {
                CallState.DIALING -> "Dialing via Firebase transit..."
                CallState.RINGING -> "Ringing..."
                CallState.CONNECTED -> {
                    val duration = session.durationSeconds
                    val mins = duration / 60
                    val secs = duration % 60
                    String.format(Locale.getDefault(), "%02d:%02d", mins, secs)
                }
                CallState.ENDED, null -> "Call Ended"
                CallState.IDLE -> "Connecting..."
            }

            Text(
                text = statusText,
                fontSize = 16.sp,
                color = if (session?.callState == CallState.CONNECTED) ConnectTeal else Color.LightGray
            )
        }

        // Bottom Controls
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 50.dp, start = 32.dp, end = 32.dp),
            color = Color(0xFF1E2A30),
            shape = RoundedCornerShape(36.dp),
            shadowElevation = 8.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(28.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Speakerphone Toggle
                val isSpeakerOn = session?.isSpeakerOn ?: true
                IconButton(
                    onClick = { callManager.toggleSpeaker() },
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(if (isSpeakerOn) Color(0xFF2C3E47) else Color.White)
                ) {
                    Icon(
                        imageVector = Icons.Default.VolumeUp,
                        contentDescription = "Speaker",
                        tint = if (isSpeakerOn) Color.White else Color.Black
                    )
                }

                // End Call (Hang up)
                IconButton(
                    onClick = { callManager.endCall() },
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(ConnectMissedRed)
                ) {
                    Icon(
                        imageVector = Icons.Default.CallEnd,
                        contentDescription = "End Call",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }

                // Mute Mic Toggle
                val isMuted = session?.isMuted ?: false
                IconButton(
                    onClick = { callManager.toggleMute() },
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(if (isMuted) Color.White else Color(0xFF2C3E47))
                ) {
                    Icon(
                        imageVector = if (isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                        contentDescription = "Mute",
                        tint = if (isMuted) Color.Black else Color.White
                    )
                }
            }
        }
    }
}
