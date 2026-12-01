package com.connect.chat.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun isConnectDarkTheme(): Boolean = MaterialTheme.colorScheme.background.red < 0.5f

fun glassSurfaceColor(isDark: Boolean, elevated: Boolean = false): Color = when {
    isDark && elevated -> ConnectGlassElevatedDark
    isDark -> ConnectGlassSurfaceDark
    elevated -> ConnectGlassElevatedLight
    else -> ConnectGlassSurfaceLight
}

fun glassHeaderColor(isDark: Boolean): Color =
    if (isDark) ConnectDarkHeader else ConnectGlassHeaderLight

fun glassBorderBrush(isDark: Boolean): Brush = Brush.linearGradient(
    colors = if (isDark) {
        listOf(ConnectGlassBorderTopDark, ConnectGlassBorderBottomDark)
    } else {
        listOf(ConnectGlassBorderTopLight, ConnectGlassBorderBottomLight)
    }
)

@Composable
fun ConnectAmbientBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val isDark = isConnectDarkTheme()
    val baseGradient = if (isDark) {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFF051319),
                Color(0xFF07161F),
                Color(0xFF060E14)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFFE1F5F0),
                Color(0xFFF0F6FA),
                Color(0xFFE7EFF5)
            )
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(baseGradient)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            ConnectTeal.copy(alpha = if (isDark) 0.18f else 0.20f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.88f, size.height * 0.12f),
                        radius = size.maxDimension * 0.45f
                    ),
                    radius = size.maxDimension * 0.45f,
                    center = Offset(size.width * 0.88f, size.height * 0.12f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            ConnectCyanGlow.copy(alpha = if (isDark) 0.13f else 0.15f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.12f, size.height * 0.82f),
                        radius = size.maxDimension * 0.48f
                    ),
                    radius = size.maxDimension * 0.48f,
                    center = Offset(size.width * 0.12f, size.height * 0.82f)
                )
            },
        content = content
    )
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    elevated: Boolean = false,
    tintColor: Color? = null,
    borderWidth: Dp = 1.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val isDark = isConnectDarkTheme()
    Surface(
        modifier = modifier,
        shape = shape,
        color = tintColor ?: glassSurfaceColor(isDark, elevated),
        border = BorderStroke(borderWidth, glassBorderBrush(isDark)),
        shadowElevation = 0.dp
    ) {
        Column(content = content)
    }
}
