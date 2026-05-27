package com.evgeniy.meetway

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.webkit.*
import android.content.Intent
import androidx.activity.ComponentActivity
import com.evgeniy.meetway.data.local.SecureStorage
import com.evgeniy.meetway.service.YandexAuthService
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

/**
 * Yandex OAuth через WebView — перехват токена без redirect_uri.
 *
 * Яндекс для мобильных приложений без redirect_uri:
 * 1. Показывает страницу авторизации
 * 2. После логина — редиректит на yx547697fe6e9d46ea9a7e538922d1425d://auth
 * 3. WebView НЕ может перехватить кастомную схему (Android перехватывает до WebView)
 * 4. Поэтому ловим в onPageStarted любой не-yandex URL и извлекаем токен
 */
class YandexAuthWebViewActivity : ComponentActivity() {

    companion object {
        private const val TAG = "YandexAuthWebView"
        private const val CLIENT_ID = "547697fe6e9d46ea9a7e538922d1425d"
        private const val SCOPE = "login:email login:info login:avatar"
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val webView = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true

            webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    super.onPageStarted(view, url, favicon)
                    if (url != null) {
                        Log.d(TAG, "🌐 onPageStarted: ${url.take(120)}")

                        // Ловим редирект на нашу кастомную схему (Яндекс редиректит сюда)
                        if (url.startsWith("yx547697fe6e9d46ea9a7e538922d1425d")) {
                            Log.d(TAG, "🎯 ПЕРЕХВАТ custom scheme redirect!")
                            handleTokenFromUrl(url)
                            view?.stopLoading()
                            return
                        }

                        // Ловим любую страницу oauth.yandex.ru после логина
                        if (url.contains("oauth.yandex.ru") && url.contains("access_token")) {
                            Log.d(TAG, "🎯 ПЕРЕХВАТ oauth страницы с access_token!")
                            handleTokenFromUrl(url)
                            view?.stopLoading()
                            return
                        }
                    }
                }

                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val url = request?.url?.toString() ?: return false
                    Log.d(TAG, "🌐 shouldOverride: ${url.take(120)}")

                    // Если Яндекс редиректит на кастомную схему — перехватываем
                    if (url.startsWith("yx547697fe6e9d46ea9a7e538922d1425d")) {
                        Log.d(TAG, "🎯 ПЕРЕХВАТ custom scheme!")
                        handleTokenFromUrl(url)
                        view?.stopLoading()
                        return true
                    }
                    return false
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    if (url != null) {
                        Log.d(TAG, "✅ Страница загружена: ${url.take(80)}")
                    }
                }
            }

            // Без redirect_uri — Яндекс сам решает куда редиректить
            val authUrl = Uri.parse("https://oauth.yandex.ru/authorize").buildUpon()
                .appendQueryParameter("response_type", "token")
                .appendQueryParameter("client_id", CLIENT_ID)
                .appendQueryParameter("scope", SCOPE)
                .build()

            Log.d(TAG, "🚀 Загружаем: ${authUrl.toString().take(100)}")
            loadUrl(authUrl.toString())
        }

        setContentView(webView)
    }

    private fun handleTokenFromUrl(url: String) {
        Log.d(TAG, "🔄 Анализ URL: ${url.take(120)}")

        var accessToken: String? = null

        // 1. Ищем access_token во fragment (#access_token=...)
        val fragment = url.substringAfter("#")
        if (fragment.isNotEmpty()) {
            val params = fragment.split("&").associate {
                val parts = it.split("=", limit = 2)
                parts[0] to (parts.getOrElse(1) { "" })
            }
            accessToken = params["access_token"]
            if (accessToken != null) {
                Log.d(TAG, "✅ Токен из fragment! длина: ${accessToken.length}")
            }
        }

        // 2. Ищем access_token в query (?access_token=...)
        if (accessToken == null) {
            val query = url.substringAfter("?")
            if (query.isNotEmpty()) {
                val params = query.split("&").associate {
                    val parts = it.split("=", limit = 2)
                    parts[0] to (parts.getOrElse(1) { "" })
                }
                accessToken = params["access_token"]
                if (accessToken != null) {
                    Log.d(TAG, "✅ Токен из query! длина: ${accessToken.length}")
                }
            }
        }

        if (accessToken == null) {
            Log.e(TAG, "❌ Не найден access_token в URL: ${url.take(80)}")
            finishWithError("Не удалось получить токен авторизации")
            return
        }

        // Отправляем в Cloud Function
        MainScope().launch {
            try {
                val tokenUri = Uri.parse("yx547697fe6e9d46ea9a7e538922d1425d://auth#access_token=$accessToken")
                val result = YandexAuthService.handleCallback(tokenUri)

                result.onSuccess { jwt ->
                    Log.i(TAG, "✅ JWT получен! Длина: ${jwt.length}")
                    SecureStorage.saveJwt(jwt)
                    getSharedPreferences("meetway_prefs", MODE_PRIVATE).edit()
                        .putString("internalJWT", jwt).apply()

                    val intent = Intent(this@YandexAuthWebViewActivity, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                        putExtra("auth_success", true)
                    }
                    startActivity(intent)
                    finish()
                }.onFailure { error ->
                    Log.e(TAG, "❌ JWT error: ${error.message}")
                    finishWithError("Ошибка авторизации: ${error.message}")
                }
            } catch (e: Exception) {
                Log.e(TAG, "❌ Error: ${e.message}")
                finishWithError("Ошибка: ${e.message}")
            }
        }
    }

    private fun finishWithError(errorMessage: String) {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra("auth_error", errorMessage)
        }
        startActivity(intent)
        finish()
    }
}
