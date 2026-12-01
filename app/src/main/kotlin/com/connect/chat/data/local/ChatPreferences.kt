package com.connect.chat.data.local

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class ChatPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("connect_chat_prefs", Context.MODE_PRIVATE)

    private val _defaultRealtimeText = MutableStateFlow(prefs.getBoolean(KEY_DEFAULT_REALTIME_TEXT, false))
    val defaultRealtimeText = _defaultRealtimeText.asStateFlow()

    private val _wakeScreenOnMessage = MutableStateFlow(prefs.getBoolean(KEY_WAKE_SCREEN_ON_MESSAGE, true))
    val wakeScreenOnMessage = _wakeScreenOnMessage.asStateFlow()

    private val _showLockscreenPreview = MutableStateFlow(prefs.getBoolean(KEY_SHOW_LOCKSCREEN_PREVIEW, true))
    val showLockscreenPreview = _showLockscreenPreview.asStateFlow()

    fun setDefaultRealtimeText(enabled: Boolean) {
        prefs.edit {
            putBoolean(KEY_DEFAULT_REALTIME_TEXT, enabled)
        }
        _defaultRealtimeText.value = enabled
    }

    fun setWakeScreenOnMessage(enabled: Boolean) {
        prefs.edit {
            putBoolean(KEY_WAKE_SCREEN_ON_MESSAGE, enabled)
        }
        _wakeScreenOnMessage.value = enabled
    }

    fun setShowLockscreenPreview(enabled: Boolean) {
        prefs.edit {
            putBoolean(KEY_SHOW_LOCKSCREEN_PREVIEW, enabled)
        }
        _showLockscreenPreview.value = enabled
    }

    fun isRealtimeTextEnabled(conversationId: String): Boolean {
        val chatKey = chatKey(conversationId)
        return if (prefs.contains(chatKey)) {
            prefs.getBoolean(chatKey, _defaultRealtimeText.value)
        } else {
            _defaultRealtimeText.value
        }
    }

    fun setRealtimeTextForChat(conversationId: String, enabled: Boolean) {
        prefs.edit {
            putBoolean(chatKey(conversationId), enabled)
        }
    }

    fun clearAll() {
        prefs.edit { clear() }
        _defaultRealtimeText.value = false
        _wakeScreenOnMessage.value = true
        _showLockscreenPreview.value = true
    }

    private fun chatKey(conversationId: String): String = "realtime_$conversationId"

    companion object {
        private const val KEY_DEFAULT_REALTIME_TEXT = "default_realtime_text"
        private const val KEY_WAKE_SCREEN_ON_MESSAGE = "wake_screen_on_message"
        private const val KEY_SHOW_LOCKSCREEN_PREVIEW = "show_lockscreen_preview"
    }
}
