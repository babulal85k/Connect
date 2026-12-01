package com.connect.chat.data.firebase

import android.app.Activity
import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.connect.chat.data.local.LocalChatRepository
import com.connect.chat.data.local.LocalMediaManager
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

sealed interface AuthState {
    data object Loading : AuthState
    data object Unauthenticated : AuthState
    data class Authenticated(
        val uid: String,
        val displayName: String,
        val phoneNumber: String?,
        val email: String?,
        val statusMessage: String = "🔒 Storing chats strictly on this device",
        val avatarSeed: String = uid,
        val avatarPhotoPath: String? = null
    ) : AuthState
}

sealed interface PhoneOtpState {
    data object Idle : PhoneOtpState
    data object SendingCode : PhoneOtpState
    data class CodeSent(val phoneNumber: String, val verificationId: String) : PhoneOtpState
    data object Verifying : PhoneOtpState
    data class Error(val message: String) : PhoneOtpState
}

sealed interface GoogleAuthState {
    data object Idle : GoogleAuthState
    data object Loading : GoogleAuthState
    data class Error(val message: String) : GoogleAuthState
}

class AuthManager(
    private val context: Context,
    private val repository: LocalChatRepository,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.IO)
) {
    private val TAG = "AuthManager"

    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }
    private val credentialManager: CredentialManager by lazy { CredentialManager.create(context) }

    private val _authState = MutableStateFlow<AuthState>(AuthState.Loading)
    val authState = _authState.asStateFlow()

    private val _phoneOtpState = MutableStateFlow<PhoneOtpState>(PhoneOtpState.Idle)
    val phoneOtpState = _phoneOtpState.asStateFlow()

    private val _googleAuthState = MutableStateFlow<GoogleAuthState>(GoogleAuthState.Idle)
    val googleAuthState = _googleAuthState.asStateFlow()

    private var currentVerificationId: String? = null
    private var resendToken: PhoneAuthProvider.ForceResendingToken? = null
    private var lastPhoneNumber: String = ""

    private val prefs by lazy {
        context.getSharedPreferences("connect_profile_prefs", Context.MODE_PRIVATE)
    }

    private var onAuthenticatedCallback: ((uid: String, name: String, phoneOrHandle: String, email: String, phoneNumber: String, statusMessage: String, avatarSeed: String) -> Unit)? = null

    private val authListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        val user = firebaseAuth.currentUser
        if (user != null) {
            handleSignedInUser(user)
        } else {
            _authState.value = AuthState.Unauthenticated
        }
    }

    fun initialize(onAuthenticated: (uid: String, name: String, phoneOrHandle: String, email: String, phoneNumber: String, statusMessage: String, avatarSeed: String) -> Unit) {
        onAuthenticatedCallback = onAuthenticated
        try {
            auth.addAuthStateListener(authListener)
            val currentUser = auth.currentUser
            if (currentUser != null) {
                handleSignedInUser(currentUser)
            } else {
                _authState.value = AuthState.Unauthenticated
            }
        } catch (e: Throwable) {
            Log.e(TAG, "FirebaseAuth initialization error", e)
            _authState.value = AuthState.Unauthenticated
        }
    }

    private fun handleSignedInUser(user: FirebaseUser) {
        val savedName = prefs.getString("name_${user.uid}", null)?.trim().orEmpty()
        val savedSecondaryEmail = prefs.getString("email_${user.uid}", null)?.trim()?.lowercase().orEmpty()
        val savedSecondaryPhone = prefs.getString("phone_${user.uid}", null)?.trim().orEmpty()
        val savedStatus = prefs.getString("status_${user.uid}", null)?.trim().orEmpty()
        val savedAvatarSeed = prefs.getString("avatar_seed_${user.uid}", null)?.trim().orEmpty()
        val savedAvatarPhoto = prefs.getString("avatar_photo_${user.uid}", null)?.takeIf {
            it.isNotBlank() && java.io.File(it).exists()
        }

        val resolvedEmail = user.email?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
            ?: savedSecondaryEmail
        val resolvedPhone = user.phoneNumber?.trim()?.takeIf { it.isNotBlank() }
            ?: savedSecondaryPhone

        val handle = resolvedEmail.ifBlank { resolvedPhone }.ifBlank { user.uid }
        val name = savedName.ifBlank {
            user.displayName?.takeIf { it.isNotBlank() }
                ?: resolvedPhone.takeIf { it.isNotBlank() }
                ?: resolvedEmail.substringBefore("@").takeIf { it.isNotBlank() }
                ?: "Connect User"
        }
        val statusMessage = savedStatus.ifBlank { "🔒 Storing chats strictly on this device" }
        val avatarSeed = savedAvatarSeed.ifBlank { user.uid }

        scope.launch {
            repository.syncSignedInUser(
                uid = user.uid,
                name = name,
                phoneOrHandle = handle,
                email = resolvedEmail,
                phoneNumber = resolvedPhone,
                statusMessage = statusMessage,
                avatarSeed = avatarSeed
            )
            onAuthenticatedCallback?.invoke(user.uid, name, handle, resolvedEmail, resolvedPhone, statusMessage, avatarSeed)
            _authState.value = AuthState.Authenticated(
                uid = user.uid,
                displayName = name,
                phoneNumber = resolvedPhone.takeIf { it.isNotBlank() },
                email = resolvedEmail.takeIf { it.isNotBlank() },
                statusMessage = statusMessage,
                avatarSeed = avatarSeed,
                avatarPhotoPath = savedAvatarPhoto
            )
        }
    }

    // --- Phone OTP Authentication ---

    fun sendOtp(activity: Activity, phoneNumber: String, isResend: Boolean = false) {
        val normalized = phoneNumber.trim()
        if (!normalized.startsWith("+") || normalized.length < 8) {
            _phoneOtpState.value = PhoneOtpState.Error("Enter phone number with country code (e.g. +919876543210)")
            return
        }

        lastPhoneNumber = normalized
        _phoneOtpState.value = PhoneOtpState.SendingCode

        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                Log.d(TAG, "Phone auto-verification completed")
                _phoneOtpState.value = PhoneOtpState.Verifying
                signInWithPhoneCredential(credential)
            }

            override fun onVerificationFailed(e: FirebaseException) {
                Log.w(TAG, "Phone verification failed", e)
                _phoneOtpState.value = PhoneOtpState.Error(
                    e.localizedMessage ?: "Verification failed. Ensure Phone Auth is enabled in Firebase Console."
                )
            }

            override fun onCodeSent(
                verificationId: String,
                token: PhoneAuthProvider.ForceResendingToken
            ) {
                Log.d(TAG, "OTP code sent to $normalized")
                currentVerificationId = verificationId
                resendToken = token
                _phoneOtpState.value = PhoneOtpState.CodeSent(
                    phoneNumber = normalized,
                    verificationId = verificationId
                )
            }
        }

        val builder = PhoneAuthOptions.newBuilder(auth)
            .setPhoneNumber(normalized)
            .setTimeout(60L, TimeUnit.SECONDS)
            .setActivity(activity)
            .setCallbacks(callbacks)

        if (isResend && resendToken != null) {
            builder.setForceResendingToken(resendToken!!)
        }

        PhoneAuthProvider.verifyPhoneNumber(builder.build())
    }

    fun verifyOtpCode(otpCode: String) {
        val verId = currentVerificationId
        val code = otpCode.trim()
        if (verId.isNullOrEmpty()) {
            _phoneOtpState.value = PhoneOtpState.Error("Session expired. Please request a new OTP.")
            return
        }
        if (code.length != 6) {
            _phoneOtpState.value = PhoneOtpState.Error("Please enter the 6-digit OTP code.")
            return
        }

        _phoneOtpState.value = PhoneOtpState.Verifying
        val credential = PhoneAuthProvider.getCredential(verId, code)
        signInWithPhoneCredential(credential)
    }

    private fun signInWithPhoneCredential(credential: PhoneAuthCredential) {
        scope.launch {
            try {
                auth.signInWithCredential(credential).await()
                _phoneOtpState.value = PhoneOtpState.Idle
            } catch (e: Exception) {
                Log.w(TAG, "OTP sign-in failed", e)
                _phoneOtpState.value = PhoneOtpState.Error(
                    e.localizedMessage ?: "Invalid OTP code. Please try again."
                )
            }
        }
    }

    fun resetPhoneOtpState() {
        _phoneOtpState.value = PhoneOtpState.Idle
    }

    // --- Google Sign-In (Credential Manager + Firebase Auth) ---

    fun signInWithGoogle(activity: Activity) {
        val webClientIdResId = activity.resources.getIdentifier(
            "default_web_client_id",
            "string",
            activity.packageName
        )
        val webClientId = if (webClientIdResId != 0) {
            activity.getString(webClientIdResId)
        } else {
            ""
        }

        if (webClientId.isBlank()) {
            _googleAuthState.value = GoogleAuthState.Error(
                "Google Sign-In is not configured in google-services.json yet. " +
                    "Enable Google provider in Firebase Console, add your SHA-1 fingerprint, and re-download app/google-services.json."
            )
            return
        }

        _googleAuthState.value = GoogleAuthState.Loading
        scope.launch {
            try {
                val googleIdOption = GetGoogleIdOption.Builder()
                    .setFilterByAuthorizedAccounts(false)
                    .setServerClientId(webClientId)
                    .setAutoSelectEnabled(false)
                    .build()

                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(googleIdOption)
                    .build()

                val result = credentialManager.getCredential(
                    context = activity,
                    request = request
                )

                val credential = result.credential
                if (credential is CustomCredential &&
                    credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                ) {
                    val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                    val firebaseCred = GoogleAuthProvider.getCredential(googleIdTokenCredential.idToken, null)
                    auth.signInWithCredential(firebaseCred).await()
                    _googleAuthState.value = GoogleAuthState.Idle
                } else {
                    _googleAuthState.value = GoogleAuthState.Error("Unexpected credential type received.")
                }
            } catch (e: GetCredentialCancellationException) {
                _googleAuthState.value = GoogleAuthState.Idle
            } catch (e: NoCredentialException) {
                Log.w(TAG, "No Google credential found", e)
                _googleAuthState.value = GoogleAuthState.Error(
                    "No Google account available on this device or SHA-1/OAuth client not configured in Firebase Console."
                )
            } catch (e: GetCredentialException) {
                Log.w(TAG, "Credential error", e)
                _googleAuthState.value = GoogleAuthState.Error(
                    e.localizedMessage ?: "Google Sign-In failed."
                )
            } catch (e: Exception) {
                Log.w(TAG, "Google Firebase sign-in failed", e)
                _googleAuthState.value = GoogleAuthState.Error(
                    e.localizedMessage ?: "Authentication with Firebase failed."
                )
            }
        }
    }

    fun clearGoogleAuthError() {
        _googleAuthState.value = GoogleAuthState.Idle
    }

    fun updateDisplayName(newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isBlank()) return
        val user = auth.currentUser ?: return

        prefs.edit().putString("name_${user.uid}", trimmed).apply()
        scope.launch {
            try {
                val updates = UserProfileChangeRequest.Builder()
                    .setDisplayName(trimmed)
                    .build()
                user.updateProfile(updates).await()
            } catch (e: Exception) {
                Log.w(TAG, "Failed to update display name", e)
            }
            handleSignedInUser(user)
        }
    }

    fun updateProfile(
        displayName: String,
        statusMessage: String,
        emailInput: String?,
        phoneInput: String?,
        avatarSeed: String
    ) {
        val user = auth.currentUser ?: return
        val cleanName = displayName.trim()
        val cleanStatus = statusMessage.trim()
        val cleanSeed = avatarSeed.trim()

        val editor = prefs.edit()
        if (cleanName.isNotBlank()) {
            editor.putString("name_${user.uid}", cleanName)
        }
        if (cleanStatus.isBlank()) {
            editor.remove("status_${user.uid}")
        } else {
            editor.putString("status_${user.uid}", cleanStatus)
        }
        if (cleanSeed.isBlank()) {
            editor.remove("avatar_seed_${user.uid}")
        } else {
            editor.putString("avatar_seed_${user.uid}", cleanSeed)
        }
        if (emailInput != null) {
            val cleanEmail = emailInput.trim().lowercase()
            if (cleanEmail.isBlank()) editor.remove("email_${user.uid}") else editor.putString("email_${user.uid}", cleanEmail)
        }
        if (phoneInput != null) {
            val cleanPhone = phoneInput.trim().replace(" ", "").replace("-", "")
            if (cleanPhone.isBlank()) editor.remove("phone_${user.uid}") else editor.putString("phone_${user.uid}", cleanPhone)
        }
        editor.apply()

        scope.launch {
            if (cleanName.isNotBlank()) {
                runCatching {
                    val updates = UserProfileChangeRequest.Builder()
                        .setDisplayName(cleanName)
                        .build()
                    user.updateProfile(updates).await()
                }
            }
            handleSignedInUser(user)
        }
    }

    fun updateProfilePhoto(uri: Uri?) {
        val user = auth.currentUser ?: return
        scope.launch {
            if (uri == null) {
                val old = prefs.getString("avatar_photo_${user.uid}", null)
                LocalMediaManager.deleteLocalVaultFile(context, old)
                prefs.edit().remove("avatar_photo_${user.uid}").apply()
            } else {
                val savedPath = LocalMediaManager.saveProfileAvatar(context, user.uid, uri)
                if (savedPath != null) {
                    prefs.edit().putString("avatar_photo_${user.uid}", savedPath).apply()
                }
            }
            handleSignedInUser(user)
        }
    }

    fun updateSecondaryContactInfo(emailInput: String?, phoneInput: String?) {
        val user = auth.currentUser ?: return
        val editor = prefs.edit()
        if (emailInput != null) {
            val cleanEmail = emailInput.trim().lowercase()
            if (cleanEmail.isBlank()) {
                editor.remove("email_${user.uid}")
            } else {
                editor.putString("email_${user.uid}", cleanEmail)
            }
        }
        if (phoneInput != null) {
            val cleanPhone = phoneInput.trim().replace(" ", "").replace("-", "")
            if (cleanPhone.isBlank()) {
                editor.remove("phone_${user.uid}")
            } else {
                editor.putString("phone_${user.uid}", cleanPhone)
            }
        }
        editor.apply()
        handleSignedInUser(user)
    }

    fun signOut() {
        scope.launch {
            try {
                auth.signOut()
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(TAG, "Sign out warning", e)
            }
            _phoneOtpState.value = PhoneOtpState.Idle
            _googleAuthState.value = GoogleAuthState.Idle
            _authState.value = AuthState.Unauthenticated
        }
    }

    fun deleteAccount(
        onDeleteFirebaseData: suspend (String) -> Unit,
        onClearLocalLock: () -> Unit,
        onResult: (success: Boolean, errorMessage: String?) -> Unit
    ) {
        val user = auth.currentUser
        if (user == null) {
            onResult(false, "No signed-in user found.")
            return
        }
        val uid = user.uid
        scope.launch(Dispatchers.IO) {
            try {
                // 1. Delete user directory, presence, and transit entries from Firebase
                onDeleteFirebaseData(uid)

                // 2. Delete Firebase Auth account
                user.delete().await()

                // 3. Clear local device profile, SQLite vault, and lock preferences
                prefs.edit()
                    .remove("name_$uid")
                    .remove("status_$uid")
                    .remove("avatar_seed_$uid")
                    .remove("avatar_photo_$uid")
                    .remove("email_$uid")
                    .remove("phone_$uid")
                    .apply()
                repository.clearDeviceData()
                onClearLocalLock()
                try {
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                } catch (_: Exception) {}

                _phoneOtpState.value = PhoneOtpState.Idle
                _googleAuthState.value = GoogleAuthState.Idle
                _authState.value = AuthState.Unauthenticated
                kotlinx.coroutines.withContext(Dispatchers.Main) {
                    onResult(true, null)
                }
            } catch (e: FirebaseAuthRecentLoginRequiredException) {
                Log.w(TAG, "Recent login required for user deletion", e)
                kotlinx.coroutines.withContext(Dispatchers.Main) {
                    onResult(
                        false,
                        "For security, please Sign Out and Sign In again before deleting your User ID."
                    )
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to delete user account", e)
                kotlinx.coroutines.withContext(Dispatchers.Main) {
                    onResult(false, e.localizedMessage ?: "Failed to delete User ID.")
                }
            }
        }
    }
}
