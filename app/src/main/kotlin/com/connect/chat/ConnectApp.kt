package com.connect.chat

import android.app.Application
import com.connect.chat.data.firebase.AuthManager
import com.connect.chat.data.firebase.FirebaseRelayManager
import com.connect.chat.data.local.AppLockManager
import com.connect.chat.data.local.ChatPreferences
import com.connect.chat.data.local.ConnectDatabase
import com.connect.chat.data.local.LocalChatRepository
import com.connect.chat.data.webrtc.WebRtcCallManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ConnectApp : Application() {

    lateinit var database: ConnectDatabase
        private set

    lateinit var repository: LocalChatRepository
        private set

    lateinit var appLockManager: AppLockManager
        private set

    lateinit var chatPreferences: ChatPreferences
        private set

    lateinit var firebaseRelay: FirebaseRelayManager
        private set

    lateinit var authManager: AuthManager
        private set

    lateinit var callManager: WebRtcCallManager
        private set

    private val appScope = CoroutineScope(Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        instance = this

        database = ConnectDatabase(this)
        repository = LocalChatRepository(database)
        appLockManager = AppLockManager(this)
        chatPreferences = ChatPreferences(this)
        firebaseRelay = FirebaseRelayManager(this, repository)
        authManager = AuthManager(this, repository)
        callManager = WebRtcCallManager(this, repository, firebaseRelay)

        // Seed initial device data, init Firebase Relay, and attach Auth listener
        appScope.launch {
            repository.seedSampleData()
        }
        firebaseRelay.initialize()
        authManager.initialize { uid, name, phoneOrHandle, email, phoneNumber ->
            firebaseRelay.onUserAuthenticated(uid, name, phoneOrHandle, email, phoneNumber)
        }
    }

    companion object {
        lateinit var instance: ConnectApp
            private set
    }
}
