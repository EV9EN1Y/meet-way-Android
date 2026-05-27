package com.evgeniy.meetway.data.local

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.evgeniy.meetway.util.AppConfig
import java.security.SecureRandom

/**
 * Аналог KeychainManager + KeychainHelper из iOS.
 * Хранит JWT, ключи шифрования и другие секреты.
 * Использует EncryptedSharedPreferences (аналог iOS Keychain на Android).
 */
object SecureStorage {

    private const val TAG = "SecureStorage"
    private const val PREFS_NAME = "meetway_secure_prefs"

    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        if (prefs != null) return
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()

        prefs = EncryptedSharedPreferences.create(
            context,
            PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
        Log.d(TAG, "✅ SecureStorage инициализирован")
    }

    private fun getPrefs(): SharedPreferences {
        return prefs ?: throw IllegalStateException(
            "SecureStorage не инициализирован — вызови init(context) в Application.onCreate()"
        )
    }

    // ─── JWT ───────────────────────────────────────────────────
    fun saveJwt(jwt: String) {
        Log.d(TAG, "💾 Сохранение JWT, длина: ${jwt.length} символов")
        getPrefs().edit().putString(AppConfig.KEYCHAIN_JWT_KEY, jwt).apply()
        Log.d(TAG, "✅ JWT сохранен")
    }

    fun getJwt(): String? {
        val jwt = getPrefs().getString(AppConfig.KEYCHAIN_JWT_KEY, null)
        Log.d(TAG, "📥 JWT загружен: ${if (jwt != null) "найден, длина=${jwt.length}" else "не найден"}")
        return jwt
    }

    fun clearJwt() {
        Log.d(TAG, "🗑️ Удаление JWT")
        getPrefs().edit().remove(AppConfig.KEYCHAIN_JWT_KEY).apply()
    }

    fun hasJwt(): Boolean = getJwt() != null

    // ─── Encryption key ────────────────────────────────────────
    fun saveEncryptionKey(key: String) {
        Log.d(TAG, "💾 Сохранение ключа шифрования, длина: ${key.length} символов")
        getPrefs().edit().putString(AppConfig.KEYCHAIN_ENC_KEY, key).apply()
        Log.d(TAG, "✅ Ключ шифрования сохранен")
    }

    fun getEncryptionKey(): String? {
        val key = getPrefs().getString(AppConfig.KEYCHAIN_ENC_KEY, null)
        Log.d(TAG, "📥 Ключ шифрования: ${if (key != null) "найден" else "не найден"}")
        return key
    }

    fun hasEncryptionKey(): Boolean = getEncryptionKey() != null

    /**
     * Генерация случайного 32-байтного ключа — аналог KeychainManager.generateRandomKey() из iOS.
     * Использует SecureRandom (аналог SecRandomCopyBytes).
     */
    fun generateRandomKey(): String {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        val key = Base64.encodeToString(bytes, Base64.NO_WRAP)
        Log.d(TAG, "🔑 Сгенерирован новый случайный ключ, длина: ${key.length} символов")
        return key
    }

    // ─── Passphrase (из UserDefaults в iOS — ключ "kkr15") ────
    fun savePassphrase(passphrase: String) {
        Log.d(TAG, "💾 Сохранение passphrase (kkr15)")
        getPrefs().edit().putString(AppConfig.ENCRYPTION_PASSPHRASE_KEY, passphrase).apply()
    }

    fun getPassphrase(): String? {
        return getPrefs().getString(AppConfig.ENCRYPTION_PASSPHRASE_KEY, null)
    }

    // ─── User credentials ──────────────────────────────────────
    fun saveCredentials(email: String, password: String) {
        Log.d(TAG, "💾 Сохранение учетных данных")
        getPrefs().edit()
            .putString("EnterEmail", email)
            .putString("EnterPassword", password)
            .apply()
    }

    fun getEmail(): String? = getPrefs().getString("EnterEmail", null)
    fun getPassword(): String? = getPrefs().getString("EnterPassword", null)

    fun clearCredentials() {
        Log.d(TAG, "🗑️ Удаление учетных данных")
        getPrefs().edit()
            .remove("EnterEmail")
            .remove("EnterPassword")
            .apply()
    }

    // ─── Push endpoint ARN (CNS) ───────────────────────────────
    fun saveCnsEndpointArn(arn: String) {
        Log.d(TAG, "💾 Сохранение CNS Endpoint ARN")
        getPrefs().edit().putString("cnsEndpointArn", arn).apply()
    }

    fun getCnsEndpointArn(): String? {
        return getPrefs().getString("cnsEndpointArn", null)
    }

    // ─── Generic методы (аналог iOS KeychainHelper) ──────────

    /**
     * Сохранить произвольное значение по ключу — аналог KeychainHelper.save(_:for:).
     * Если значение уже существует, автоматически обновляет (аналог iOS SecItemUpdate fallback).
     */
    fun saveValue(key: String, value: String): Boolean {
        Log.d(TAG, "🔐 Сохранение для ключа '$key', длина данных: ${value.length}")
        return try {
            val editor = getPrefs().edit().putString(key, value)
            editor.apply() // async commit — аналог iOS SecItemAdd
            Log.d(TAG, "✅ УСПЕХ для ключа '$key'")
            true
        } catch (e: Exception) {
            Log.e(TAG, "❌ ОШИБКА сохранения для ключа '$key': ${e.message}")
            false
        }
    }

    /**
     * Получить значение по ключу — аналог KeychainHelper.get(for:).
     */
    fun getValue(key: String): String? {
        Log.d(TAG, "🔐 Чтение для ключа '$key'")
        val value = getPrefs().getString(key, null)
        if (value != null) {
            Log.d(TAG, "✅ УСПЕХ, длина = ${value.length}")
        } else {
            Log.d(TAG, "❌ Не найдено для ключа '$key'")
        }
        return value
    }

    /**
     * Удалить значение по ключу — аналог KeychainHelper.delete(for:).
     */
    fun deleteValue(key: String): Boolean {
        Log.d(TAG, "🔐 Удаление для ключа '$key'")
        return try {
            val editor = getPrefs().edit().remove(key)
            editor.apply()
            Log.d(TAG, "✅ УСПЕХ для ключа '$key'")
            true
        } catch (e: Exception) {
            Log.e(TAG, "❌ ОШИБКА удаления для ключа '$key': ${e.message}")
            false
        }
    }

    /**
     * Проверить существование значения — аналог KeychainHelper.hasToken(for:).
     */
    fun hasValue(key: String): Boolean {
        val exists = getPrefs().contains(key)
        Log.d(TAG, "🔐 Проверка ключа '$key': ${if (exists) "существует" else "не найден"}")
        return exists
    }

    // ─── Текущий пользователь (iOS: UserDefaults myID) ───────
    fun saveMyId(myId: String) {
        Log.d(TAG, "💾 Сохранение myID: $myId")
        getPrefs().edit().putString("myID", myId).apply()
    }

    fun getMyId(): String? {
        return getPrefs().getString("myID", null)
    }

    // ─── Clean all ────────────────────────────────────────────
    fun clearAll() {
        Log.d(TAG, "🗑️ Полная очистка SecureStorage")
        getPrefs().edit().clear().apply()
    }
}
