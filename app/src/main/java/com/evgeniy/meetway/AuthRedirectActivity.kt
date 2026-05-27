package com.evgeniy.meetway

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import com.evgeniy.meetway.service.YandexAuthService
import com.evgeniy.meetway.data.local.SecureStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Activity для обработки OAuth редиректа от Яндекса.
 *
 * iOS аналог: YandexLoginSDK.shared.add(observer:) + AppDelegate.application(_:open:url:options:)
 * в AAIVAApp.swift (AppDelegate).
 *
 * Регистрируется в AndroidManifest с intent-filter на кастомную схему:
 *   yx547697fe6e9d46ea9a7e538922d1425d://auth
 *
 * Flow (iOS аналог):
 * 1. Пользователь логинится в Яндексе через Chrome Custom Tabs
 * 2. Редирект на yx547697fe6e9d46ea9a7e538922d1425d://auth#access_token=...
 * 3. Извлекаем access_token из fragment (iOS: YandexLoginSDK обрабатывает автоматически)
 * 4. Отправляем токен в Cloud Function для обмена на JWT (iOS: YandexDBManager.exchangeYandexToken)
 * 5. Сохраняем JWT и перенаправляем в MainActivity
 */
class AuthRedirectActivity : ComponentActivity() {

    companion object {
        private const val TAG = "AuthRedirectActivity"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.i(TAG, "🔄 AuthRedirectActivity: onCreate")

        val uri = intent?.data
        if (uri != null) {
            Log.i(TAG, "🔗 Получен OAuth callback URI: $uri")
            processCallback(uri)
        } else {
            Log.w(TAG, "⚠️ Нет URI в intent")
            navigateToMainActivity(null)
        }
    }

    /**
     * Обработка callback URI после авторизации Яндекса.
     *
     * iOS аналог: YandexLoginSDK.shared.tryHandleOpenURL(url) →
     *   автоматически извлекает access_token и вызывает делегат.
     *   Делегат (YandexDBManager) отправляет токен в Cloud Function.
     */
    private fun processCallback(uri: Uri) {
        CoroutineScope(Dispatchers.Main).launch {
            val result = YandexAuthService.handleCallback(uri)

            result.onSuccess { jwt ->
                Log.i(TAG, "✅ JWT успешно получен! Длина: ${jwt.length}")

                // Сохраняем JWT (iOS: KeychainHelper.shared.save(internalJWT))
                SecureStorage.saveJwt(jwt)

                // Сохраняем JWT в UserDefaults для ViewModel (iOS эквивалент)
                getSharedPreferences("meetway_prefs", MODE_PRIVATE).edit()
                    .putString("internalJWT", jwt).apply()

                // Извлекаем yandex_id из JWT и сохраняем (iOS: UserDefaults myID)
                try {
                    val parts = jwt.split(".")
                    if (parts.size == 3) {
                        val payload = String(
                            android.util.Base64.decode(parts[1], android.util.Base64.URL_SAFE)
                        )
                        val json = org.json.JSONObject(payload)
                        val yandexId = json.optString("yandex_id", "")
                        if (yandexId.isNotEmpty()) {
                            SecureStorage.saveMyId(yandexId)
                            Log.i(TAG, "✅ yandex_id сохранён: $yandexId")
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "❌ Ошибка извлечения yandex_id из JWT: ${e.message}")
                }

                // → MainActivity (iOS: переход на FirstScrin)
                navigateToMainActivity(true)
                Log.i(TAG, "✅ OAuth успешно завершен")
            }.onFailure { error ->
                Log.e(TAG, "❌ Ошибка OAuth: ${error.message}")

                // → MainActivity с ошибкой (iOS: router.navigateTo(.Welcome))
                navigateToMainActivity(false, error.message)
            }
        }
    }

    /**
     * Навигация в MainActivity.
     *
     * iOS аналог:
     * - Успех: Intent + загрузка данных пользователя (viewModel.seett) → FirstScrin
     * - Ошибка: Intent → Welcome
     */
    private fun navigateToMainActivity(success: Boolean?, errorMessage: String? = null) {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK

            when (success) {
                true -> {
                    putExtra("auth_success", true)
                    // iOS: после успешного JWT → загрузка userData → FirstScrin
                }
                false -> {
                    putExtra("auth_error", errorMessage ?: "Неизвестная ошибка авторизации")
                    // iOS: router.navigateTo(.Welcome)
                }
                null -> {
                    // Нет URI
                    putExtra("auth_error", "Нет callback URI")
                }
            }
        }
        startActivity(intent)
        finish()
    }
}
