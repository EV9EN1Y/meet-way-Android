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
import com.evgeniy.meetway.service.CloudFunctionService
import com.evgeniy.meetway.util.EncryptionUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

    // ═══════════════════════════════════════════════════════════
    // ЗАГРУЗКА ЧАТОВ
    // iOS аналог: loadChats() с retry + fallback polling
    // ═══════════════════════════════════════════════════════════

    fun loadChats() {
        _isLoadingChats.value = true
        viewModelScope.launch {
            try {
                val uid = SecureStorage.getMyId() ?: ""
                Log.i(TAG, "=== 🔍 loadChats ===")
                Log.i(TAG, "📱 Загрузка чатов для UID: $uid")

                // 🔥 Сначала пробуем getUserChatsWithPreview
                var result = CloudFunctionService.getUserChatsWithPreview()
                var chatsData = result.getOrNull() ?: emptyList<Map<String, Any>>()
                Log.i(TAG, "📥 getUserChatsWithPreview: ${chatsData.size} чатов")
                
                // Если пусто — пробуем getUserChats (iOS использует этот)
                if (chatsData.isEmpty()) {
                    Log.w(TAG, "⚠️ getUserChatsWithPreview пустой, пробуем getUserChats")
                    result = CloudFunctionService.getUserChats()
                    chatsData = result.getOrNull() ?: emptyList()
                    Log.i(TAG, "📥 getUserChats: ${chatsData.size} чатов")
                }
                
                // 🔥 Если не пусто — логируем первый объект для диагностики
                if (chatsData.isNotEmpty()) {
                    Log.i(TAG, "📦 Первый чат (raw): ${chatsData.first()}")
                    Log.i(TAG, "🔑 Ключи первого чата: ${chatsData.first().keys}")
                } else {
                    Log.e(TAG, "❌ Оба метода вернули пустой список")
                    Log.e(TAG, "❌ result.isFailure=${result.isFailure}, error=${result.exceptionOrNull()?.message}")
                }

                // Парсим ответ
                val chatsList = parseChatsResponse(chatsData)
                _chats.value = chatsList
                Log.i(TAG, "✅ Распарсено чатов: ${chatsList.size}")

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
                    Chat("chat1", listOf("user1", "user2"), "Привет!", 1000, "user2", 2, "user2"),
                    Chat("chat2", listOf("user1", "user3"), "Новое сообщение", 900, "user3", 0, "user3")
                )
            }
            _isLoadingChats.value = false
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun parseChatsResponse(response: List<Map<String, Any>>, myUserId: String = ""): List<Chat> {
        return response.mapNotNull { item ->
            try {
                // iOS инициализатор Chat(fromYandexData:) использует:
                // data["id"] as? String — не chatId!
                // data["timestamp"] as? String — ISO8601, не Number!
                val id = item["id"] as? String ?: return@mapNotNull null
                val participants = (item["participants"] as? List<String>) ?: emptyList()
                val lastMessage = item["lastMessage"] as? String ?: ""
                val timestampStr = item["timestamp"] as? String
                
                // iOS парсит ISO8601 дату, мы конвертируем в Unix timestamp для совместимости
                val timestamp = if (timestampStr != null) {
                    try {
                        // Пробуем ISO8601 парсинг
                        val sdf = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US)
                        sdf.timeZone = java.util.TimeZone.getTimeZone("UTC")
                        sdf.parse(timestampStr.replace(Regex("\\.\\d+"), "").replace("Z", ""))?.time ?: 0L
                    } catch (_: Exception) {
                        (item["timestamp"] as? Number)?.toLong() ?: 0L
                    }
                } else {
                    (item["timestamp"] as? Number)?.toLong() ?: 0L
                }
                
                // iOS: определяем otherUserId
                val uid = if (myUserId.isNotEmpty()) myUserId else SecureStorage.getMyId() ?: ""
                val otherUserId = if (participants.size == 1) {
                    participants[0]
                } else {
                    participants.firstOrNull { it != uid } ?: participants.firstOrNull() ?: ""
                }

                Chat(
                    id = id,
                    participants = participants,
                    lastMessage = lastMessage,
                    lastMessageTime = timestamp,
                    lastMessageSender = otherUserId,
                    unreadCount = 0,
                    otherUserId = otherUserId
                )
            } catch (e: Exception) {
                Log.e("ChatViewModel", "❌ parseChatsResponse error: ${e.message}")
                null
            }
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
                Log.i(TAG, "=== 🔍 loadMessages ===")
                Log.i(TAG, "📱 Загрузка сообщений для chatId: $chatId")

                val result = CloudFunctionService.getMessages(chatId, limit = 50, offset = 0)
                val messagesData = result.getOrNull() ?: emptyList<Map<String, Any>>()
                val messages = parseMessagesResponse(messagesData, chatId)

                // iOS: расшифровка сообщений после получения (как в getEncryptedMessages)
                val myUid = SecureStorage.getMyId() ?: ""
                val otherUserId = _currentOtherUserId.value
                val decryptedMessages = if (myUid.isNotEmpty() && otherUserId.isNotEmpty()) {
                    decryptMessages(messages, myUid, otherUserId)
                } else messages

                _currentMessages.value = decryptedMessages

                val preloaded = _preloadedMessages.value.toMutableMap()
                preloaded[chatId] = decryptedMessages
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

                // iOS: timestamp приходит как ISO8601 String
                val timestampStr = item["timestamp"] as? String
                val timestamp = if (timestampStr != null) {
                    try {
                        val sdf = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US)
                        sdf.timeZone = java.util.TimeZone.getTimeZone("UTC")
                        sdf.parse(timestampStr.replace(Regex("\\.\\d+"), "").replace("Z", ""))?.time ?: 0L
                    } catch (_: Exception) {
                        (item["timestamp"] as? Number)?.toLong() ?: 0L
                    }
                } else {
                    (item["timestamp"] as? Number)?.toLong() ?: 0L
                }

                // iOS: isEncrypted — флаг шифрования
                // Сервер может вернуть Boolean, String ("true"/"false") или Number (0/1)
                val isEncrypted = when (val enc = item["isEncrypted"]) {
                    is Boolean -> enc
                    is String -> enc.toBooleanStrictOrNull() ?: false
                    is Number -> enc.toInt() != 0
                    else -> false
                }

                // iOS: reactions — [String: String]
                val reactions = item["reactions"] as? Map<String, String> ?: emptyMap()

                Chats.Message(
                    id = item["id"] as? String ?: return@mapNotNull null,
                    chatId = chatId,
                    senderId = item["senderId"] as? String ?: "",
                    text = item["text"] as? String ?: "",
                    encryptedText = item["encryptedText"] as? String ?: "",
                    timestamp = timestamp,
                    type = type,
                    // iOS использует photo_url, voice_url, video_url, sticker_url
                    imageUrl = item["photo_url"] as? String ?: item["imageUrl"] as? String ?: "",
                    videoUrl = item["video_url"] as? String ?: item["videoUrl"] as? String ?: "",
                    voiceUrl = item["voice_url"] as? String ?: item["voiceUrl"] as? String ?: "",
                    stickerUrl = item["sticker_url"] as? String ?: item["stickerUrl"] as? String ?: "",
                    audioDuration = (item["audioDuration"] as? Number)?.toDouble() ?: 0.0,
                    videoDuration = (item["videoDuration"] as? Number)?.toDouble() ?: 0.0,
                    isRead = item["isRead"] as? Boolean ?: false,
                    reactions = reactions,
                    isEncrypted = isEncrypted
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
        val myUid = SecureStorage.getMyId() ?: ""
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

                // 3. Отправляем на сервер через CloudFunctionService (iOS: sendEncryptedMessageToChat)
                Log.i(TAG, "📤 CloudFunctionService.sendMessage: chatId=$chatId, receiverId=$otherUserId")
                Log.i(TAG, "📤 text.length=${text.length}, encryptedText.length=${encryptedText.length}, hasImage=${photoUrl != null}")

                val sendResult = CloudFunctionService.sendMessage(
                    chatId = chatId,
                    receiverId = otherUserId,
                    text = text,
                    encryptedText = encryptedText,
                    imageUrl = photoUrl,
                    audioUrl = voiceUrl,
                    videoUrl = videoUrl,
                    stickerUrl = stickerUrl
                )
                if (sendResult.isSuccess) {
                    Log.i(TAG, "✅ Сообщение отправлено через CloudFunctionService")
                } else {
                    Log.e(TAG, "❌ Ошибка отправки: ${sendResult.exceptionOrNull()?.message}")
                }
            } catch (e: Exception) {
                android.util.Log.e("ChatViewModel", "❌ Ошибка отправки: ${e.message}")
                _error.value = "Не удалось отправить: ${e.message}"
            }
        }
    }

    // ═══════════════════════════════════════════════════════════
    // РЕАКЦИИ (iOS: addReactionToEncryptedMessage)
    // ═══════════════════════════════════════════════════════════

    fun reactToMessage(chatId: String, messageId: String, reaction: String) {
        viewModelScope.launch {
            try {
                Log.i(TAG, "=== 🔍 reactToMessage ===")
                Log.i(TAG, "📤 Отправка реакции: chatId=$chatId, messageId=$messageId, reaction=$reaction")

                val result = CloudFunctionService.reactToMessage(
                    chatId = chatId,
                    messageId = messageId,
                    reaction = reaction
                )

                if (result.isSuccess) {
                    Log.i(TAG, "✅ Реакция отправлена")
                    val myUid = SecureStorage.getMyId() ?: ""
                    val updatedMessages = _currentMessages.value.map { msg ->
                        if (msg.id == messageId) {
                            val newReactions = msg.reactions.toMutableMap()
                            newReactions[myUid] = reaction
                            msg.copy(reactions = newReactions)
                        } else msg
                    }
                    _currentMessages.value = updatedMessages

                    val preloaded = _preloadedMessages.value.toMutableMap()
                    preloaded[chatId] = updatedMessages
                    _preloadedMessages.value = preloaded
                } else {
                    Log.e(TAG, "❌ Ошибка отправки реакции: ${result.exceptionOrNull()?.message}")
                }
            } catch (e: Exception) {
                Log.e(TAG, "❌ reactToMessage exception: ${e.message}")
            }
        }
    }

    // ═══════════════════════════════════════════════════════════
    // ПРЕВЬЮ ЧАТОВ + ИНФО ПОЛЬЗОВАТЕЛЕЙ
    // iOS аналог: loadPreviewForAllChats, loadUserInfoForChat
    // ═══════════════════════════════════════════════════════════

    private suspend fun loadChatPreview(chatId: String) {
        try {
            Log.i(TAG, "=== 🔍 loadChatPreview ===")
            Log.i(TAG, "📱 Загрузка превью для чата: $chatId")
            val result = CloudFunctionService.getMessages(chatId, limit = 1, offset = 0)
            val messagesData = result.getOrNull() ?: emptyList<Map<String, Any>>()
            val msgs = parseMessagesResponse(messagesData, chatId)

            // iOS: расшифровка превью сообщений
            val myUid = SecureStorage.getMyId() ?: ""
            val chat = _chats.value.find { it.id == chatId } ?: return
            val decryptedMsgs = if (myUid.isNotEmpty()) {
                decryptMessages(msgs, myUid, chat.otherUserId)
            } else msgs

            val preview = ChatWithPreview(
                chat = chat,
                messages = decryptedMsgs,
                hasMoreMessages = msgs.size >= 10
            )
            val updated = _chatsWithPreview.value.toMutableMap()
            updated[chatId] = preview
            _chatsWithPreview.value = updated
        } catch (_: Exception) { }
    }

    /**
     * Загрузка информации о пользователе — аналог iOS loadUserInfoForChat.
     * iOS: YandexDBManager.shared.getUserInfo(uid:) → name, profession, profileUserData
     * Android: CloudFunctionService.getUserData(yandexId:) → UserProfileData.profile
     *
     * Заполняет ChatUserInfo (name, profession, language, country, avatarURL,
     * rating, nickName, ratingAllInfo).
     */
    fun loadChatUserInfo(userId: String) {
        if (_chatUsersInfo.value.containsKey(userId)) return
        viewModelScope.launch {
            try {
                Log.i(TAG, "=== loadChatUserInfo ===")
                Log.i(TAG, "📱 Загрузка инфы пользователя: $userId")
                val result = CloudFunctionService.getUserData(userId)
                result.onSuccess { userData ->
                    val profile = userData.profile
                    Log.i(TAG, "📦 getUserData для $userId: profile=${profile != null}, name=${profile?.name ?: "NULL"}, avatar=${profile?.avatar?.take(50) ?: "NULL"}")
                    if (profile != null) {
                        val info = ChatUserInfo(
                            name = profile.name.ifEmpty { userId },
                            profession = profile.profession,
                            language = profile.language,
                            country = profile.country,
                            avatarURL = profile.avatar,
                            rating = profile.rating,
                            nickName = profile.nickName,
                            ratingAllInfo = profile.ratingAllInfo
                        )
                        val updated = _chatUsersInfo.value.toMutableMap()
                        updated[userId] = info
                        _chatUsersInfo.value = updated
                        Log.i(TAG, "✅ Загружена инфа для $userId: name=${profile.name}, nick=${profile.nickName}")
                    } else {
                        Log.w(TAG, "⚠️ Профиль для $userId пустой — пропускаем")
                    }
                }.onFailure { error ->
                    Log.e(TAG, "❌ Ошибка загрузки инфы $userId: ${error.message}")
                }
            } catch (e: Exception) {
                Log.e(TAG, "❌ loadChatUserInfo exception: ${e.message}")
            }
        }
    }

    // ═══════════════════════════════════════════════════════════
    // ДЕШИФРОВКА СООБЩЕНИЙ (iOS: decryptMessage в getEncryptedMessages)
    // ═══════════════════════════════════════════════════════════

    /**
     * Расшифровка сообщений — аналог iOS decryptMessage в getEncryptedMessages.
     * Если isEncrypted=true, пытается расшифровать поле text (или encryptedText как fallback).
     */
    private suspend fun decryptMessages(messages: List<Chats.Message>, myUid: String, otherUserId: String): List<Chats.Message> {
        val encrypted = messages.count { it.isEncrypted }
        val plaintext = messages.size - encrypted
        Log.d(TAG, "🔓 decryptMessages: всего=${messages.size}, зашифровано=$encrypted, открытых=$plaintext, my=[$myUid], other=[$otherUserId]")
        if (encrypted > 0) {
            val firstEnc = messages.firstOrNull { it.isEncrypted }
            Log.d(TAG, "📝 Первое зашифрованное: id=${firstEnc?.id}, senderId=${firstEnc?.senderId}, text_start=${firstEnc?.text?.take(40)}...")
        }
        return withContext(Dispatchers.Default) {
            messages.map { msg ->
                if (msg.isEncrypted) {
                    val encryptedPayload = msg.text.ifEmpty { msg.encryptedText }
                    if (encryptedPayload.isNotEmpty()) {
                        val plain = EncryptionUtil.decrypt(encryptedPayload, myUid, otherUserId)
                        if (plain != null) {
                            Log.d(TAG, "✅ Расшифровано: id=${msg.id}, текст=${plain.take(40)}")
                            msg.copy(text = plain)
                        } else {
                            Log.w(TAG, "❌ Не расшифровано: id=${msg.id}, senderId=${msg.senderId}")
                            msg
                        }
                    } else msg
                } else msg
            }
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
            Log.i(TAG, "=== 🔍 performLightweightSync ===")
            val result = CloudFunctionService.getUserChats()
            val chatsData = result.getOrNull() ?: emptyList<Map<String, Any>>()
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
