package com.evgeniy.meetway.service

import android.content.Context
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import com.evgeniy.meetway.data.local.SecureStorage
import com.evgeniy.meetway.util.AppConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

object YandexAuthService {

    // Константы OAuth
    // ClientID из AppConfig (Android приложение в Яндекс OAuth)
    private val CLIENT_ID = AppConfig.YANDEX_CLIENT_ID
    // Redirect URI зарегистрирован в Яндекс OAuth для этого ClientID
    private const val REDIRECT_URI = "yx547697fe6e9d46ea9a7e538922d1425d://auth"
    private const val SCOPE = "login:email login:info login:avatar"
    private const val AUTH_URL = "https://oauth.yandex.ru/authorize"
    private const val YANDEX_INFO_URL = "https://login.yandex.ru/info?format=json"

    private val httpClient = OkHttpClient()

    /**
     * Запуск OAuth через Chrome Custom Tabs (Android аналог ASWebAuthenticationSession из iOS).
     *
     * iOS аналог: YandexLoginSDK.shared.authorize(with: parentViewController)
     *
     * Chrome Custom Tabs открывает реальный браузер Chrome, поэтому Яндекс видит
     * настоящий браузерный User-Agent и не блокирует OAuth (в отличие от WebView).
     *
     * После успешной авторизации Яндекс редиректит на REDIRECT_URI:
     *   yx547697fe6e9d46ea9a7e538922d1425d://auth#access_token=...
     *
     * Этот редирект перехватывает AuthRedirectActivity (зарегистрирована в AndroidManifest).
     */
    fun startLogin(context: Context) {
        val authUrl = Uri.parse(AUTH_URL).buildUpon()
            .appendQueryParameter("response_type", "token")
            .appendQueryParameter("client_id", CLIENT_ID)
            .appendQueryParameter("redirect_uri", REDIRECT_URI)
            .appendQueryParameter("scope", SCOPE)
            .build()

        // ═══════════════════════════════════════════════════════════════
        // 🖨️ ЛОГИРОВАНИЕ — смотри в logcat по тегу YandexAuthService
        // ═══════════════════════════════════════════════════════════════
        android.util.Log.i("YandexAuthService", """
            ╔══════════════════════════════════════════╗
            ║    ЗАПУСК OAuth через Chrome Custom Tabs  ║
            ╠══════════════════════════════════════════╣
            ║  Полный URL: $authUrl
            ║  ──────────────────────────────────────
            ║  Client ID:    $CLIENT_ID
            ║  Redirect URI: $REDIRECT_URI
            ║  Scope:        $SCOPE
            ╚══════════════════════════════════════════╝
        """.trimIndent())

        val customTabsIntent = CustomTabsIntent.Builder()
            .setShowTitle(true)
            .build()

        // iOS аналог: ASWebAuthenticationSession → открывает браузер, слушает редирект
        customTabsIntent.launchUrl(context, authUrl)
    }

    /**
     * Обработка callback URI после OAuth.
     *
     * ПОЛНЫЙ АНАЛОГ iOS YandexDBManager.exchangeYandexTokenForJWTWithAction:
     * 1. Извлекаем access_token из fragment URI (#access_token=...)
     * 2. Запрашиваем данные пользователя с https://login.yandex.ru/info?format=json
     *    (iOS: getYandexUserInfo(with: token))
     * 3. Отправляем токен + userData на Cloud Function через OkHttp (как iOS URLSession)
     *    (iOS: exchangeYandexTokenForJWTWithAction(action: "login"))
     * 4. Парсим JSON ответ, сохраняем JWT
     */
    suspend fun handleCallback(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        try {
            // ── Шаг 1: Извлекаем access_token ──
            val fragment = uri.fragment ?: return@withContext Result.failure(
                Exception("No fragment in redirect URI")
            )

            val params = fragment.split("&").associate {
                val parts = it.split("=", limit = 2)
                parts[0] to (parts.getOrElse(1) { "" })
            }

            val accessToken = params["access_token"]
                ?: return@withContext Result.failure(Exception("No access_token in fragment"))

            android.util.Log.i("YandexAuthService", "🔑 access_token получен, длина: ${accessToken.length}")

            // ── Шаг 2: Получаем данные пользователя из Яндекса ──
            // iOS аналог: getYandexUserInfo(with: token)
            val userInfo = getUserInfoFromYandex(accessToken)
            android.util.Log.i("YandexAuthService", "👤 userInfo от Яндекса: $userInfo")

            // ── Шаг 3: Отправляем на Cloud Function (как iOS — через OkHttp, не Retrofit) ──
            val jsonBody = JSONObject().apply {
                put("action", "login")
                put("yandexToken", accessToken)
                put("userData", JSONObject().apply {
                    put("email", userInfo["email"] ?: "")
                    put("name", userInfo["name"] ?: "")
                    put("name_lowercase", ((userInfo["name"] ?: "") as String).lowercase())
                })
            }

            val requestBody = jsonBody.toString()
                .toRequestBody("application/json".toMediaType())

            val cloudRequest = Request.Builder()
                .url(AppConfig.YANDEX_CLOUD_FUNCTIONS_URL)
                .post(requestBody)
                .addHeader("Content-Type", "application/json")
                .build()

            android.util.Log.i("YandexAuthService", "📤 Cloud Function URL: ${AppConfig.YANDEX_CLOUD_FUNCTIONS_URL}")
            android.util.Log.i("YandexAuthService", "📤 Тело запроса: $jsonBody")

            val cloudResponse = httpClient.newCall(cloudRequest).execute()
            val responseCode = cloudResponse.code
            val responseBody = cloudResponse.body?.string() ?: "<null>"

            android.util.Log.i("YandexAuthService", "📥 HTTP ${cloudResponse.code} ${cloudResponse.message}")
            android.util.Log.i("YandexAuthService", "📥 Сырой ответ сервера: ${responseBody.take(1000)}")

            if (!cloudResponse.isSuccessful) {
                return@withContext Result.failure(
                    Exception("Cloud Function error: HTTP $responseCode - ${responseBody.take(200)}")
                )
            }

            // ── Шаг 4: Парсим JSON (как iOS) ──
            val json = JSONObject(responseBody)
            val keyList = mutableListOf<String>()
            val namesArr = json.names()
            if (namesArr != null) {
                for (i in 0 until namesArr.length()) {
                    keyList.add(namesArr.optString(i))
                }
            }
            android.util.Log.i("YandexAuthService", "✅ JSON распарсен. Ключи: $keyList")

            val success = json.optBoolean("success", false)
            if (!success) {
                val errorMsg = json.optString("error", "Unknown error")
                android.util.Log.e("YandexAuthService", "❌ Сервер вернул ошибку: $errorMsg")
                return@withContext Result.failure(Exception("Server error: $errorMsg"))
            }

            val jwt = json.optString("jwt", null)
            if (jwt == null) {
                android.util.Log.e("YandexAuthService", "❌ Ключ 'jwt' отсутствует в ответе")
                return@withContext Result.failure(Exception("No jwt field in response"))
            }

            android.util.Log.i("YandexAuthService", "🔥 JWT получен! Длина: ${jwt.length}")

            // ── Шаг 5: Сохраняем JWT ──
            SecureStorage.saveJwt(jwt)

            // Также сохраняем Яндекс ID
            if (userInfo.containsKey("id")) {
                SecureStorage.saveValue("yandexId", userInfo["id"] as String)
            }

            Result.success(jwt)
        } catch (e: Exception) {
            android.util.Log.e("YandexAuthService", "❌ Ошибка: ${e.message}", e)
            Result.failure(e)
        }
    }

    /**
     * Запрос данных пользователя Яндекса по OAuth токену.
     *
     * iOS аналог: YandexDBManager.getYandexUserInfo(with: token)
     *   GET https://login.yandex.ru/info?format=json
     *   Authorization: OAuth <token>
     *
     * Возвращает: id, email, name, login, avatar_id и т.д.
     */
    private fun getUserInfoFromYandex(accessToken: String): Map<String, Any> {
        val request = Request.Builder()
            .url(YANDEX_INFO_URL)
            .addHeader("Authorization", "OAuth $accessToken")
            .build()

        val response = httpClient.newCall(request).execute()
        if (!response.isSuccessful) {
            throw Exception("Yandex API error: ${response.code} ${response.message}")
        }

        val body = response.body?.string()
            ?: throw Exception("Empty response from Yandex API")

        val json = JSONObject(body)
        val result = mutableMapOf<String, Any>()

        // Поля, которые использует iOS приложение
        val fields = listOf("id", "email", "name", "login", "avatar_id")
        for (field in fields) {
            if (json.has(field) && !json.isNull(field)) {
                result[field] = json.getString(field)
            }
        }

        return result
    }
}
