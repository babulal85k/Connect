package com.connect.chat.data.local

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class ChatPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("connect_chat_prefs", Context.MODE_PRIVATE)

    private val _defaultRealtimeText = MutableStateFlow(prefs.getBoolean(KEY_DEFAULT_REALTIME_TEXT, false))
    val defaultRealtimeText = _defaultRealtimeText.asStateFlow()

    fun setDefaultRealtimeText(enabled: Boolean) {
        prefs.edit {
            putBoolean(KEY_DEFAULT_REALTIME_TEXT, enabled)
        }
        _defaultRealtimeText.value = enabled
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
    }

    private fun chatKey(conversationId: String): String = "realtime_$conversationId"

    companion object {
        private const val KEY_DEFAULT_REALTIME_TEXT = "default_realtime_text"
    }
}
