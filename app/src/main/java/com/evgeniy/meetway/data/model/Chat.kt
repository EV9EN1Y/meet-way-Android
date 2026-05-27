package com.evgeniy.meetway.data.model

/**
 * Модели чатов и сообщений
 * Из iOS ViewModel.swift / chats.swift (~5472 строк)
 *
 * iOS аналог: Chats.Message со всей поддержкой:
 * - Текстовые сообщения
 * - Фото (photoURL, фото-превью)
 * - Видео (videoURL, видео-кружки)
 * - Аудио (voiceURL, аудио-превью)
 * - Реакции (emoji + текст)
 * - Статусы прочтения
 * - Временные (pending) сообщения
 */
data class Chat(
    val id: String = "",
    val participants: List<String> = emptyList(),
    val lastMessage: String = "",
    val lastMessageTime: Long = 0L,
    val lastMessageSender: String = "",
    val unreadCount: Int = 0,
    /** iOS: otherUserId — ID собеседника (не мой) */
    val otherUserId: String = ""
)

object Chats {
    data class Message(
        val id: String = "",
        val chatId: String = "",
        val senderId: String = "",
        val text: String = "",
        val encryptedText: String = "",
        val timestamp: Long = 0L,
        val type: MessageType = MessageType.TEXT,
        // Медиа
        val imageUrl: String = "",
        val videoUrl: String = "",
        val voiceUrl: String = "",
        val stickerUrl: String = "",
        val audioDuration: Double = 0.0,
        val videoDuration: Double = 0.0,
        // Статус
        val isRead: Boolean = false,
        // Реакции (iOS: [String: String] — userId: reaction)
        val reactions: Map<String, String> = emptyMap(),
        // Временное сообщение (iOS: id.hasPrefix("temp_"))
        val isEncrypted: Boolean = false,
        val isPending: Boolean = false
    ) {
        /** iOS: hasMedia — есть фото или аудио */
        val hasMedia: Boolean get() =
            imageUrl.isNotEmpty() || voiceUrl.isNotEmpty() || videoUrl.isNotEmpty()

        /** iOS: hasPhoto */
        val hasPhoto: Boolean get() = imageUrl.isNotEmpty()

        /** iOS: hasAudio */
        val hasAudio: Boolean get() = voiceUrl.isNotEmpty()

        /** iOS: hasVideo */
        val hasVideo: Boolean get() = videoUrl.isNotEmpty()

        /** iOS: hasCustomText — не технический текст */
        val hasCustomText: Boolean get() {
            val t = text
            return t.isNotEmpty() && t != "📷 Фото" && t != "📷 фото" &&
                    t != "🎤 Аудио" && t != "🎤 аудио" &&
                    t != "📹 Видео" && t != "📹 видео"
        }

        /** iOS: hasOnlyAudio */
        val hasOnlyAudio: Boolean get() = hasAudio && !hasPhoto && !hasCustomText && !hasVideo

        /** iOS: hasOnlyPhoto */
        val hasOnlyPhoto: Boolean get() = hasPhoto && !hasAudio && !hasCustomText && !hasVideo

        /** iOS: hasOnlyVideo */
        val hasOnlyVideo: Boolean get() = hasVideo && !hasPhoto && !hasAudio && !hasCustomText

        /** iOS: hasPhotoAndAudio */
        val hasPhotoAndAudio: Boolean get() = hasPhoto && hasAudio && !hasCustomText && !hasVideo

        /** iOS: hasAllThree — фото + аудио + текст */
        val hasAllThree: Boolean get() = hasPhoto && hasAudio && hasCustomText && !hasVideo

        /** iOS: hasAudioAndText */
        val hasAudioAndText: Boolean get() = hasAudio && hasCustomText && !hasPhoto && !hasVideo

        /** iOS: hasVideoAndText */
        val hasVideoAndText: Boolean get() = hasVideo && hasCustomText

        /** iOS: hasCustomVideoText — у видео есть именно кастомный текст */
        val hasCustomVideoText: Boolean get() {
            val t = text
            return t.isNotEmpty() && t != "📹 Видео" && t != "📹 видео"
        }

        /** iOS: hasVideoAndPhoto */
        val hasVideoAndPhoto: Boolean get() = hasVideo && hasPhoto
    }

    enum class MessageType {
        TEXT, IMAGE, AUDIO, VIDEO, SYSTEM
    }
}

/**
 * ChatWithPreview — для пагинации чатов (из iOS ViewModel)
 */
data class ChatWithPreview(
    val chat: Chat,
    val messages: List<Chats.Message> = emptyList(),
    val hasMoreMessages: Boolean = false,
    val isLoadingMore: Boolean = false,
    val lastOffset: Int = 0
)
