package com.connect.chat.ui.common

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.connect.chat.data.local.LocalMediaManager
import com.connect.chat.ui.theme.ConnectOnlineGreen

val avatarColors = listOf(
    Color(0xFF00B894),
    Color(0xFF0284C7),
    Color(0xFF8E24AA),
    Color(0xFFD81B60),
    Color(0xFFE65100),
    Color(0xFF00897B),
    Color(0xFF4F46E5)
)

fun getAvatarColor(seed: String): Color {
    val hash = kotlin.math.abs(seed.hashCode())
    return avatarColors[hash % avatarColors.size]
}

@Composable
fun AvatarView(
    name: String,
    seed: String,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    isOnline: Boolean = false,
    showOnlineBadge: Boolean = true,
    photoPath: String? = null
) {
    val context = LocalContext.current
    val initial = name.trim().take(1).uppercase().ifEmpty { "?" }
    val bgColor = getAvatarColor(seed.ifEmpty { name })
    val bitmap by produceState<Bitmap?>(initialValue = null, key1 = photoPath) {
        value = if (!photoPath.isNullOrBlank()) {
            LocalMediaManager.loadPreviewBitmap(context, photoPath, isVideo = false)
        } else {
            null
        }
    }

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        colors = listOf(bgColor, bgColor.copy(alpha = 0.72f))
                    )
                )
                .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap!!.asImageBitmap(),
                    contentDescription = name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    text = initial,
                    color = Color.White,
                    fontSize = (size.value * 0.42f).sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (showOnlineBadge && isOnline) {
            val badgeSize = (size.value * 0.28f).dp
            Box(
                modifier = Modifier
                    .size(badgeSize)
                    .align(Alignment.BottomEnd)
                    .clip(CircleShape)
                    .background(ConnectOnlineGreen)
                    .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
            )
        }
    }
}
