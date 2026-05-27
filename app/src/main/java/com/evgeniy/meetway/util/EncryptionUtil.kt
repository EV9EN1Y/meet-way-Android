package com.evgeniy.meetway.util

import android.util.Base64
import android.util.Log
import com.evgeniy.meetway.data.local.SecureStorage
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Шифрование сообщений — точная копия MessageCryptoManager из iOS.
 * Использует AES-256 GCM, как CryptoKit на iOS.
 * Ключ выводится из ENCRYPTION_SALT + passphrase (kkr15) + участники чата.
 *
 * iOS getChatKey:
 *   let t2t = jkg().uu + jkg().x
 *   let chatKeyString = "\(t2t)_\(participants[0])_\(participants[1])"
 *   keyData = SHA256^100000(chatKeyString.utf8)
 */
object EncryptionUtil {

    private const val TAG = "EncryptionUtil"

    // Кэш ключей шифрования чатов: "minUid_maxUid" -> SecretKeySpec
    // Позволяет избежать 100 000 итераций SHA-256 для каждого сообщения
    private val chatKeyCache = ConcurrentHashMap<String, SecretKeySpec>()

    private const val AES_MODE = "AES/GCM/NoPadding"
    private const val GCM_TAG_LENGTH = 128 // bits
    private const val GCM_IV_LENGTH = 12  // bytes (96 bits, стандарт для GCM)
    private const val ITERATIONS = 100_000

    /**
     * Генерация ключа шифрования для чата между двумя пользователями.
     * Точная копия iOS getChatKey():
     *   raw = "${ENCRYPTION_SALT}${passphrase}_${sortedUser1}_${sortedUser2}"
     *   100000 × SHA-256(raw)
     *   первые 32 байта → AES-256 ключ
     *
     * iOS: let t2t = jkg().uu + jkg().x
     *      jkg().uu = ENCRYPTION_SALT (хардкод)
     *      jkg().x = UserDefaults.standard.string(forKey: "kkr15") ?? ""
     */
    private fun generateChatKey(user1: String, user2: String): SecretKeySpec {
        val participants = listOf(user1, user2).sorted()
        val cacheKey = "${participants[0]}_${participants[1]}"

        // Проверяем кэш — ключ считается из ENCRYPTION_SALT + passphrase,
        // которые не меняются в рамках сессии
        chatKeyCache[cacheKey]?.let {
            Log.d(TAG, "🔑 Ключ из кэша: ${participants[0]} <-> ${participants[1]}")
            return it
        }

        val passphrase = SecureStorage.getPassphrase() ?: ""
        val hasPassphrase = passphrase.isNotEmpty()

        // iOS: let chatKeyString = "\(t2t)_\(participants[0])_\(participants[1])"
        val rawKey = "${AppConfig.ENCRYPTION_SALT}${passphrase}_${participants[0]}_${participants[1]}"
        Log.d(TAG, "🔑 Генерация ключа: ${participants[0]} <-> ${participants[1]} | passphrase=${hasPassphrase} | rawKey.length=${rawKey.length}")

        var keyData = rawKey.toByteArray(Charsets.UTF_8)

        // iOS: for _ in 0..<100000 { keyData = Data(SHA256.hash(data: keyData)) }
        repeat(ITERATIONS) {
            val digest = MessageDigest.getInstance("SHA-256")
            keyData = digest.digest(keyData)
        }

        // Первые 32 байта — ключ AES-256 (как в iOS SymmetricKey(data: keyData))
        val keyBytes = keyData.copyOf(32)
        val key = SecretKeySpec(keyBytes, "AES")

        // Сохраняем в кэш
        chatKeyCache[cacheKey] = key
        Log.d(TAG, "🔑 Ключ сгенерирован и сохранён в кэш: ${participants[0]} <-> ${participants[1]}")
        return key
    }

    /**
     * Зашифровать сообщение — аналог encryptMessage() из iOS.
     *
     * iOS: encryptMessage(_:chatBetween:and:)
     *   - if text.isEmpty → шифруем "__EMPTY_PHOTO_MESSAGE__"
     *   - else → AES.GCM.seal(data, using: key) → combined.base64EncodedString()
     */
    fun encrypt(text: String, user1: String, user2: String): String? {
        Log.d(TAG, "🔒 Шифрование сообщения для чата ${user1} <-> ${user2}")

        if (text.isEmpty()) {
            // iOS: специальный маркер для фото без текста
            Log.d(TAG, "⚠️ Шифрование пустой строки (возможно фото без текста)")
            val emptyMarker = "__EMPTY_PHOTO_MESSAGE__"
            return encryptData(emptyMarker.toByteArray(Charsets.UTF_8), user1, user2)
        }

        return encryptData(text.toByteArray(Charsets.UTF_8), user1, user2)
    }

    /**
     * Внутреннее шифрование данных — аналог iOS encryptData().
     * iOS: AES.GCM.seal(data, using: key) → combined (IV + ciphertext + tag)
     * Android: Cipher.getInstance("AES/GCM/NoPadding") → IV + ciphertext
     */
    private fun encryptData(data: ByteArray, user1: String, user2: String): String? {
        return try {
            val key = generateChatKey(user1, user2)
            val cipher = Cipher.getInstance(AES_MODE)

            // Генерируем случайный IV (12 байт — стандарт GCM)
            val iv = ByteArray(GCM_IV_LENGTH)
            SecureRandom().nextBytes(iv)
            val spec = GCMParameterSpec(GCM_TAG_LENGTH, iv)

            cipher.init(Cipher.ENCRYPT_MODE, key, spec)
            val encrypted = cipher.doFinal(data)

            // iOS sealedBox.combined = IV + ciphertext + GCM tag
            // Android: doFinal уже включает tag, так что combined = IV + encrypted
            val combined = iv + encrypted
            val result = Base64.encodeToString(combined, Base64.NO_WRAP)
            Log.d(TAG, "✅ Сообщение зашифровано, длина Base64: ${result.length}")
            result
        } catch (e: Exception) {
            Log.e(TAG, "❌ Ошибка шифрования: ${e.message}")
            null
        }
    }

    /**
     * Расшифровать сообщение — аналог decryptMessage() из iOS.
     *
     * iOS: decryptMessage(_:chatBetween:and:)
     *   - isEmpty → return ""
     *   - Data(base64Encoded:) → AES.GCM.SealedBox(combined:) → AES.GCM.open
     *   - decrypted == "__EMPTY_PHOTO_MESSAGE__" → return ""
     *   - else → return decryptedText
     */
    fun decrypt(encryptedText: String, user1: String, user2: String): String? {
        Log.d(TAG, "🔓 Дешифрование: u1=[${user1}] u2=[${user2}] msg_len=${encryptedText.length} msg_start=${encryptedText.take(20)}...")

        // iOS: guard !encryptedText.isEmpty → return ""
        if (encryptedText.isEmpty()) {
            Log.d(TAG, "⚠️ Пустой зашифрованный текст")
            return ""
        }

        return try {
            // iOS: Data(base64Encoded: encryptedText)
            val combined = Base64.decode(encryptedText, Base64.NO_WRAP)
            if (combined.size < GCM_IV_LENGTH + 1) {
                Log.e(TAG, "❌ Слишком короткие данные для дешифрования")
                return null
            }

            // Первые 12 байт — IV, остальное — ciphertext + GCM tag
            val iv = combined.copyOfRange(0, GCM_IV_LENGTH)
            val encryptedData = combined.copyOfRange(GCM_IV_LENGTH, combined.size)

            val key = generateChatKey(user1, user2)
            val cipher = Cipher.getInstance(AES_MODE)
            val spec = GCMParameterSpec(GCM_TAG_LENGTH, iv)

            cipher.init(Cipher.DECRYPT_MODE, key, spec)
            val decrypted = cipher.doFinal(encryptedData)

            val decryptedText = String(decrypted, Charsets.UTF_8)

            // iOS: проверка маркера пустого сообщения
            if (decryptedText == "__EMPTY_PHOTO_MESSAGE__") {
                Log.d(TAG, "✅ Дешифрован пустой маркер (фото без текста)")
                return ""
            }

            Log.d(TAG, "✅ Сообщение расшифровано успешно")
            decryptedText
        } catch (e: Exception) {
            Log.e(TAG, "❌ Ошибка дешифрования: ${e.message}")
            null
        }
    }

    /**
     * Генерация случайного 32-байтного ключа — аналог KeychainManager.generateRandomKey() из iOS.
     * (дублируется в SecureStorage для совместимости)
     */
    fun generateRandomEncryptionKey(): String {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }
}
