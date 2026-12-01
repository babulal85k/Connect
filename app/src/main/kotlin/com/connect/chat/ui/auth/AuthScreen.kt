package com.connect.chat.ui.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.connect.chat.ConnectApp
import com.connect.chat.data.firebase.GoogleAuthState
import com.connect.chat.data.firebase.PhoneOtpState
import com.connect.chat.ui.theme.ConnectDarkBackground
import com.connect.chat.ui.theme.ConnectDarkHeader
import com.connect.chat.ui.theme.ConnectMissedRed
import com.connect.chat.ui.theme.ConnectPrimaryGreen
import com.connect.chat.ui.theme.ConnectTeal

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun AuthScreen() {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val authManager = ConnectApp.instance.authManager

    val phoneState by authManager.phoneOtpState.collectAsStateWithLifecycle()
    val googleState by authManager.googleAuthState.collectAsStateWithLifecycle()

    var countryCode by remember { mutableStateOf("+91") }
    var phoneNumber by remember { mutableStateOf("") }
    var otpCode by remember { mutableStateOf("") }

    val isDark = MaterialTheme.colorScheme.background.red < 0.5f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = if (isDark) {
                        listOf(Color(0xFF0A1F24), ConnectDarkBackground)
                    } else {
                        listOf(Color(0xFFE6F7F3), Color(0xFFF5F7F9))
                    }
                )
            )
            .safeDrawingPadding()
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // App Hero Icon
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(ConnectTeal),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Shield,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(40.dp)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Welcome to Connect",
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )

            Spacer(modifier = Modifier.height(6.dp))

            Surface(
                color = ConnectTeal.copy(alpha = 0.14f),
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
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
                        text = "Device-Only Chat Storage • Realtime Firebase",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = ConnectTeal
                    )
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            // Main Sign-In Card
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isDark) ConnectDarkHeader else Color.White
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp)
                ) {
                    Text(
                        text = "Sign in with Phone OTP",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Verify your mobile number via SMS to start chatting and calling.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    AnimatedContent(
                        targetState = phoneState is PhoneOtpState.CodeSent || phoneState is PhoneOtpState.Verifying,
                        label = "otpStep"
                    ) { isOtpStep ->
                        if (!isOtpStep) {
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedTextField(
                                        value = countryCode,
                                        onValueChange = { if (it.length <= 5) countryCode = it },
                                        label = { Text("Code") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = ConnectTeal,
                                            focusedLabelColor = ConnectTeal
                                        ),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.width(92.dp)
                                    )

                                    OutlinedTextField(
                                        value = phoneNumber,
                                        onValueChange = { input ->
                                            phoneNumber = input.filter { it.isDigit() }
                                        },
                                        label = { Text("Phone number") },
                                        placeholder = { Text("9876543210") },
                                        leadingIcon = {
                                            Icon(Icons.Default.Phone, contentDescription = null, tint = ConnectTeal)
                                        },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = ConnectTeal,
                                            focusedLabelColor = ConnectTeal
                                        ),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                Spacer(modifier = Modifier.height(16.dp))

                                val isSending = phoneState is PhoneOtpState.SendingCode
                                Button(
                                    onClick = {
                                        authManager.clearGoogleAuthError()
                                        val act = activity ?: return@Button
                                        val cleanCode = if (countryCode.startsWith("+")) countryCode.trim() else "+${countryCode.trim()}"
                                        authManager.sendOtp(act, "$cleanCode${phoneNumber.trim()}")
                                    },
                                    enabled = !isSending && phoneNumber.isNotBlank() && activity != null,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ConnectTeal,
                                        contentColor = Color.White
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                ) {
                                    if (isSending) {
                                        CircularProgressIndicator(
                                            color = Color.White,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text("Sending OTP...", fontWeight = FontWeight.SemiBold)
                                    } else {
                                        Icon(Icons.Default.Sms, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Send OTP", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                    }
                                }
                            }
                        } else {
                            val sentTo = (phoneState as? PhoneOtpState.CodeSent)?.phoneNumber
                                ?: "$countryCode$phoneNumber"
                            val isVerifying = phoneState is PhoneOtpState.Verifying

                            Column {
                                Text(
                                    text = "Enter the 6-digit code sent to $sentTo",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = ConnectTeal
                                )
                                Spacer(modifier = Modifier.height(12.dp))

                                OutlinedTextField(
                                    value = otpCode,
                                    onValueChange = { input ->
                                        val digits = input.filter { it.isDigit() }
                                        if (digits.length <= 6) otpCode = digits
                                    },
                                    label = { Text("6-digit OTP") },
                                    placeholder = { Text("123456") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = ConnectTeal,
                                        focusedLabelColor = ConnectTeal
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Spacer(modifier = Modifier.height(14.dp))

                                Button(
                                    onClick = { authManager.verifyOtpCode(otpCode) },
                                    enabled = !isVerifying && otpCode.length == 6,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ConnectTeal,
                                        contentColor = Color.White
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                ) {
                                    if (isVerifying) {
                                        CircularProgressIndicator(
                                            color = Color.White,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text("Verifying...", fontWeight = FontWeight.SemiBold)
                                    } else {
                                        Text("Verify & Continue", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    TextButton(
                                        onClick = {
                                            otpCode = ""
                                            authManager.resetPhoneOtpState()
                                        }
                                    ) {
                                        Text("Change Number", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    TextButton(
                                        onClick = {
                                            activity?.let { authManager.sendOtp(it, sentTo, isResend = true) }
                                        }
                                    ) {
                                        Text("Resend OTP", color = ConnectTeal)
                                    }
                                }
                            }
                        }
                    }

                    if (phoneState is PhoneOtpState.Error) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            color = ConnectMissedRed.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = (phoneState as PhoneOtpState.Error).message,
                                color = ConnectMissedRed,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HorizontalDivider(modifier = Modifier.weight(1f))
                        Text(
                            text = "  OR  ",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        HorizontalDivider(modifier = Modifier.weight(1f))
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    // Google Sign-In Button
                    val isGoogleLoading = googleState is GoogleAuthState.Loading
                    OutlinedButton(
                        onClick = {
                            activity?.let { authManager.signInWithGoogle(it) }
                        },
                        enabled = !isGoogleLoading && activity != null,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        if (isGoogleLoading) {
                            CircularProgressIndicator(
                                color = ConnectPrimaryGreen,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Signing in with Google...")
                        } else {
                            Icon(
                                imageVector = Icons.Default.AccountCircle,
                                contentDescription = null,
                                tint = Color(0xFF4285F4),
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Continue with Google",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    if (googleState is GoogleAuthState.Error) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            color = ConnectMissedRed.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = (googleState as GoogleAuthState.Error).message,
                                color = ConnectMissedRed,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "Your messages and call logs remain stored locally in your phone's SQLite vault.\nFirebase handles authentication, transit relay, and WebRTC signaling only.",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                lineHeight = 16.sp
            )
        }
    }
}
