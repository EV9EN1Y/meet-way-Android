package com.evgeniy.meetway.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.evgeniy.meetway.data.local.SecureStorage
import com.evgeniy.meetway.data.model.Chat
import com.evgeniy.meetway.data.model.ChatWithPreview
import com.evgeniy.meetway.data.model.Chats
import com.evgeniy.meetway.data.remote.ApiService
import com.evgeniy.meetway.service.FirebaseService
import com.evgeniy.meetway.util.EncryptionUtil
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class ChatViewModel(application: Application) : AndroidViewModel(application) {

    private val TAG = "ChatViewModel"

    // ─── Чаты ────────────────────────────────────────────────────
    private val _chats = MutableStateFlow<List<Chat>>(emptyList())
    val chats: StateFlow<List<Chat>> = _chats.asStateFlow()

    private val _isLoadingChats = MutableStateFlow(false)
    val isLoadingChats: StateFlow<Boolean> = _isLoadingChats.asStateFlow()

    private val _chatsWithPreview = MutableStateFlow<Map<String, ChatWithPreview>>(emptyMap())
    val chatsWithPreview: StateFlow<Map<String, ChatWithPreview>> = _chatsWithPreview.asStateFlow()

    // ─── Сообщения ───────────────────────────────────────────────
    private val _currentMessages = MutableStateFlow<List<Chats.Message>>(emptyList())
    val currentMessages: StateFlow<List<Chats.Message>> = _currentMessages.asStateFlow()

    private val _isLoadingMessages = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val isLoadingMessages: StateFlow<Map<String, Boolean>> = _isLoadingMessages.asStateFlow()

    private val _preloadedMessages = MutableStateFlow<Map<String, List<Chats.Message>>>(emptyMap())
    val preloadedMessages: StateFlow<Map<String, List<Chats.Message>>> = _preloadedMessages.asStateFlow()

    data class ChatUserInfo(
        val name: String = "", val profession: String = "", val language: String = "",
        val country: String = "", val avatarURL: String = "", val rating: String = "",
        val nickName: String = "", val ratingAllInfo: Map<String, String> = emptyMap()
    )

    private val _chatUsersInfo = MutableStateFlow<Map<String, ChatUserInfo>>(emptyMap())
    val chatUsersInfo: StateFlow<Map<String, ChatUserInfo>> = _chatUsersInfo.asStateFlow()

    // ─── Текущий чат ─────────────────────────────────────────────
    private val _currentChatId = MutableStateFlow("")
    val currentChatId: StateFlow<String> = _currentChatId.asStateFlow()
    private val _currentOtherUserId = MutableStateFlow("")
    val currentOtherUserId: StateFlow<String> = _currentOtherUserId.asStateFlow()

    // ─── Состояния ───────────────────────────────────────────────
    private val _newMessageForScroll = MutableStateFlow(false)
    val newMessageForScroll: StateFlow<Boolean> = _newMessageForScroll.asStateFlow()
    private val _newMessageId = MutableStateFlow("")
    val newMessageId: StateFlow<String> = _newMessageId.asStateFlow()
    private val _cachedImages = MutableStateFlow<Map<String, Bitmap>>(emptyMap())
    val cachedImages: StateFlow<Map<String, Bitmap>> = _cachedImages.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val api = ApiService.create()
    private val gson = Gson()

    // ═══════════════════════════════════════════════════════════
    // ЗАГРУЗКА ЧАТОВ
    // iOS аналог: loadChats() с retry + fallback polling
    // ═══════════════════════════════════════════════════════════

    fun loadChats() {
        _isLoadingChats.value = true
        viewModelScope.launch {
            try {
                val jwt = SecureStorage.getJwt()
                val uid = SecureStorage.getValue("yandexId") ?: ""
                if (uid.isEmpty()) {
                    Log.w("ChatViewModel", "⚠️ Нет yandexId для загрузки чатов")
                    _chats.value = emptyList()
                    _isLoadingChats.value = false
                    return@launch
                }

                Log.i("ChatViewModel", "=== 🔍 loadChats ===")
                Log.i("ChatViewModel", "📱 Загрузка чатов для UID: $uid")

                val response = api.loadChats(mutableMapOf<String, Any>(
                    "action" to "getUserChats",
                    "yandexId" to uid,
                    "jwt" to (jwt ?: "")
                ))

                val chatsData = (response["chats"] as? List<Map<String, @JvmSuppressWildcards Any>>) ?: emptyList()
                Log.i("ChatViewModel", "📥 Ответ: ${chatsData.size} чатов")

                // Парсим ответ
                val chatsList = parseChatsResponse(chatsData)
                _chats.value = chatsList

                // Загружаем превью сообщений и инфу пользователей
                chatsList.forEach { chat ->
                    loadChatPreview(chat.id)
                    chat.participants.forEach { userId ->
                        loadChatUserInfo(userId)
                    }
                }
            } catch (e: Exception) {
                Log.e("ChatViewModel", "❌ Ошибка загрузки чатов: ${e.message}")
                _error.value = "Ошибка загрузки чатов: ${e.message}"
                // Fallback демо-данные
                _chats.value = listOf(
                    Chat("chat1", listOf("user1", "user2"), "Привет!", 1000, "user2", 2),
                    Chat("chat2", listOf("user1", "user3"), "Новое сообщение", 900, "user3", 0)
                )
            }
            _isLoadingChats.value = false
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun parseChatsResponse(response: List<Map<String, Any>>): List<Chat> {
        return response.mapNotNull { item ->
            try {
                Chat(
                    id = item["chatId"] as? String ?: return@mapNotNull null,
                    participants = (item["participants"] as? List<String>) ?: emptyList(),
                    lastMessage = item["lastMessage"] as? String ?: "",
                    lastMessageTime = (item["lastMessageTime"] as? Number)?.toLong() ?: 0L,
                    lastMessageSender = item["lastMessageSender"] as? String ?: "",
                    unreadCount = (item["unreadCount"] as? Number)?.toInt() ?: 0
                )
            } catch (_: Exception) { null }
        }
    }

    // ═══════════════════════════════════════════════════════════
    // СООБЩЕНИЯ
    // ═══════════════════════════════════════════════════════════

    fun selectChat(chatId: String, otherUserId: String) {
        _currentChatId.value = chatId
        _currentOtherUserId.value = otherUserId
        if (_preloadedMessages.value.containsKey(chatId)) {
            _currentMessages.value = _preloadedMessages.value[chatId] ?: emptyList()
        } else {
            loadMessages(chatId)
        }
    }

    fun loadMessages(chatId: String) {
        val loading = _isLoadingMessages.value.toMutableMap()
        loading[chatId] = true
        _isLoadingMessages.value = loading

        viewModelScope.launch {
            try {
                val jwt = SecureStorage.getJwt()
                val response = api.loadMessages(mutableMapOf<String, Any>(
                    "action" to "loadMessages",
                    "chatId" to chatId,
                    "jwt" to (jwt ?: "")
                ))

                val messagesData = (response["messages"] as? List<Map<String, @JvmSuppressWildcards Any>>) ?: emptyList()
                val messages = parseMessagesResponse(messagesData, chatId)
                _currentMessages.value = messages

                val preloaded = _preloadedMessages.value.toMutableMap()
                preloaded[chatId] = messages
                _preloadedMessages.value = preloaded
            } catch (e: Exception) {
                _error.value = "Ошибка загрузки сообщений: ${e.message}"
                _currentMessages.value = listOf(
                    Chats.Message(id = "m1", chatId = chatId, senderId = "user1", text = "Привет!" , timestamp = 1000),
                    Chats.Message(id = "m2", chatId = chatId, senderId = "user2", text = "Здравствуй!", timestamp = 900)
                )
            }
            val loading2 = _isLoadingMessages.value.toMutableMap()
            loading2[chatId] = false
            _isLoadingMessages.value = loading2
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun parseMessagesResponse(response: List<Map<String, Any>>, chatId: String): List<Chats.Message> {
        return response.mapNotNull { item ->
            try {
                val type = when (item["type"] as? String) {
                    "text" -> Chats.MessageType.TEXT
                    "image" -> Chats.MessageType.IMAGE
                    "audio" -> Chats.MessageType.AUDIO
                    else -> Chats.MessageType.TEXT
                }
                Chats.Message(
                    id = item["id"] as? String ?: return@mapNotNull null,
                    chatId = chatId,
                    senderId = item["senderId"] as? String ?: "",
                    text = item["text"] as? String ?: "",
                    encryptedText = item["encryptedText"] as? String ?: "",
                    timestamp = (item["timestamp"] as? Number)?.toLong() ?: 0L,
                    type = type,
                    imageUrl = item["imageUrl"] as? String ?: "",
                    videoUrl = item["videoUrl"] as? String ?: "",
                    voiceUrl = item["voiceUrl"] as? String ?: "",
                    audioDuration = (item["audioDuration"] as? Number)?.toDouble() ?: 0.0,
                    videoDuration = (item["videoDuration"] as? Number)?.toDouble() ?: 0.0,
                    isRead = item["isRead"] as? Boolean ?: false,
                    reactions = emptyMap()
                )
            } catch (_: Exception) { null }
        }
    }

    // ═══════════════════════════════════════════════════════════
    // ОТПРАВКА СООБЩЕНИЯ (с шифрованием)
    // iOS аналог: sendMessage через YandexDBManager
    // ═══════════════════════════════════════════════════════════

    fun sendMessage(text: String, type: Chats.MessageType = Chats.MessageType.TEXT,
                    photoUrl: String? = null, videoUrl: String? = null,
                    voiceUrl: String? = null, stickerUrl: String? = null) {
        val chatId = _currentChatId.value
        val otherUserId = _currentOtherUserId.value
        val myUid = "user1" // TODO: реальный UID из SecureStorage
        if (chatId.isEmpty()) return

        viewModelScope.launch {
            try {
                android.util.Log.i("ChatViewModel", "=== 🔍 sendMessage ===")
                android.util.Log.i("ChatViewModel", "📤 Отправка в чат $chatId: $text")

                // 1. Шифруем сообщение (iOS: MessageCryptoManager.encryptMessage)
                val encryptedText = if (type == Chats.MessageType.TEXT && text.isNotEmpty()) {
                    EncryptionUtil.encrypt(text, myUid, otherUserId) ?: ""
                } else ""

                // 2. Создаём сообщение локально
                val msgId = "m${System.currentTimeMillis()}"
                val newMessage = Chats.Message(
                    id = msgId,
                    chatId = chatId,
                    senderId = myUid,
                    text = text,
                    encryptedText = encryptedText,
                    timestamp = System.currentTimeMillis(),
                    type = type
                )
                val updated = _currentMessages.value.toMutableList()
                updated.add(newMessage)
                _currentMessages.value = updated
                _newMessageForScroll.value = true
                _newMessageId.value = msgId

                // 3. Отправляем на сервер (iOS формат: text=encrypted, pushText=plain, isEncrypted=true)
                val jwt = SecureStorage.getJwt()
                val requestBody = mutableMapOf<String, Any>(
                    "action" to "sendMessage",
                    "receiverId" to otherUserId,
                    "text" to encryptedText,
                    "pushText" to text,
                    "isEncrypted" to (encryptedText.isNotEmpty()),
                    "jwt" to (jwt ?: "")
                )
                // Добавляем медиа URL если есть (iOS: photo_url, video_url, voice_url, sticker_url)
                if (photoUrl != null) requestBody["photo_url"] = photoUrl
                if (videoUrl != null) requestBody["video_url"] = videoUrl
                if (voiceUrl != null) requestBody["voice_url"] = voiceUrl
                if (stickerUrl != null) requestBody["sticker_url"] = stickerUrl

                android.util.Log.i("ChatViewModel", "📤 body: action=sendMessage, receiverId=$otherUserId, isEncrypted=${encryptedText.isNotEmpty()}")

                api.sendMessage(requestBody)
                android.util.Log.i("ChatViewModel", "✅ Сообщение отправлено")
            } catch (e: Exception) {
                android.util.Log.e("ChatViewModel", "❌ Ошибка отправки: ${e.message}")
                _error.value = "Не удалось отправить: ${e.message}"
            }
        }
    }

    // ═══════════════════════════════════════════════════════════
    // ПРЕВЬЮ ЧАТОВ + ИНФО ПОЛЬЗОВАТЕЛЕЙ
    // iOS аналог: loadPreviewForAllChats, loadUserInfoForChat
    // ═══════════════════════════════════════════════════════════

    private suspend fun loadChatPreview(chatId: String) {
        try {
            val jwt = SecureStorage.getJwt()
            val response = api.loadMessages(mutableMapOf<String, Any>(
                "action" to "loadMessages",
                "chatId" to chatId,
                "jwt" to (jwt ?: ""),
                "limit" to 10
            ))
            val messagesData = (response["messages"] as? List<Map<String, @JvmSuppressWildcards Any>>) ?: emptyList()
            val msgs = parseMessagesResponse(messagesData, chatId)
            val preview = ChatWithPreview(
                chat = _chats.value.find { it.id == chatId } ?: return,
                messages = msgs,
                hasMoreMessages = msgs.size >= 10
            )
            val updated = _chatsWithPreview.value.toMutableMap()
            updated[chatId] = preview
            _chatsWithPreview.value = updated
        } catch (_: Exception) { }
    }

    fun loadChatUserInfo(userId: String) {
        if (_chatUsersInfo.value.containsKey(userId)) return
        viewModelScope.launch {
            try {
                val result = FirebaseService.getUserData(userId)
                result.onSuccess { data ->
                    val info = ChatUserInfo(
                        name = data["name"] as? String ?: userId,
                        profession = data["profession"] as? String ?: "",
                        avatarURL = data["avatar"] as? String ?: ""
                    )
                    val updated = _chatUsersInfo.value.toMutableMap()
                    updated[userId] = info
                    _chatUsersInfo.value = updated
                }
            } catch (_: Exception) { }
        }
    }

    // ═══════════════════════════════════════════════════════════
    // POLLING (iOS: startFallbackPolling, performLightweightSync)
    // ═══════════════════════════════════════════════════════════

    private var pollingJob: kotlinx.coroutines.Job? = null

    fun startPolling(intervalMs: Long = 120_000) {
        stopPolling()
        pollingJob = viewModelScope.launch {
            while (true) {
                delay(intervalMs)
                performLightweightSync()
            }
        }
    }

    fun stopPolling() { pollingJob?.cancel(); pollingJob = null }

    private suspend fun performLightweightSync() {
        try {
            val jwt = SecureStorage.getJwt()
            val response = api.loadChats(mutableMapOf<String, Any>(
                "action" to "loadChats",
                "yandexId" to "user1",
                "jwt" to (jwt ?: ""),
                "lightweight" to true
            ))
            val chatsData = (response["chats"] as? List<Map<String, @JvmSuppressWildcards Any>>) ?: emptyList()
            val chats = parseChatsResponse(chatsData)
            _chats.value = chats
        } catch (_: Exception) { }
    }

    fun refreshFromPush(chatId: String) {
        viewModelScope.launch {
            loadChats()
            loadMessages(chatId)
        }
    }
}
