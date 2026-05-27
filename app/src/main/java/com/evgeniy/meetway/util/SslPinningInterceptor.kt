package com.evgeniy.meetway.util

import android.util.Log
import com.evgeniy.meetway.util.AppConfig
import okhttp3.CertificatePinner
import okhttp3.Interceptor
import okhttp3.Response
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.SSLPeerUnverifiedException
import javax.net.ssl.SSLSession

/**
 * SSL Pinning для gRPC и HTTPS — аналог iOS GRPCInterceptor.swift + GRPCURLProtocol.swift.
 *
 * На iOS TrustKit перехватывает gRPC вызовы Yandex SDK через swizzling + URLProtocol.
 * На Android OkHttp CertificatePinner + кастомный Interceptor применяется ко всем запросам,
 * включая gRPC при использовании OkHttp транспорта Yandex SDK.
 */
object SslPinningInterceptor {

    private const val TAG = "SslPinning"

    // SHA256 хеши публичных ключей из iOS (TrustKit → AppConfig.SslPins)
    // Резервный хеш — общий для всех доменов (как в iOS GRPCURLProtocol)
    private val DOMAIN_PINS = mapOf(
        "functions.yandexcloud.net" to listOf(
            AppConfig.SslPins.FUNCTIONS_PIN,
            AppConfig.SslPins.BACKUP_PIN
        ),
        "storage.yandexcloud.net" to listOf(
            AppConfig.SslPins.STORAGE_PIN,
            AppConfig.SslPins.BACKUP_PIN
        ),
        "api.yandex.ru" to listOf(
            AppConfig.SslPins.YANDEX_API_PIN,
            AppConfig.SslPins.BACKUP_PIN
        ),
        "login.yandex.ru" to listOf(
            AppConfig.SslPins.LOGIN_PIN1,
            AppConfig.SslPins.LOGIN_PIN2
        ),
        "firestore.googleapis.com" to listOf(
            AppConfig.SslPins.FIRESTORE_PIN,
            AppConfig.SslPins.BACKUP_PIN
        )
    )

    /**
     * Создать CertificatePinner с хешами из iOS TrustKit.
     * Используется при построении OkHttpClient.
     */
    fun createCertificatePinner(): CertificatePinner {
        val builder = CertificatePinner.Builder()
        for ((domain, pins) in DOMAIN_PINS) {
            for (pin in pins) {
                builder.add(domain, "sha256/$pin")
            }
        }
        return builder.build()
    }

    /**
     * OkHttp Interceptor для логирования и проверки SSL Pinning на каждый запрос.
     * Аналог GRPCURLProtocol.urlSession(_:didReceive:completionHandler:) на iOS.
     */
    fun createInterceptor(): Interceptor {
        return Interceptor { chain ->
            val request = chain.request()
            val host = request.url.host

            Log.d(TAG, "🎯 Перехвачен запрос к: $host")

            try {
                val response = chain.proceed(request)

                // Проверяем только если домен в списке пинов
                if (DOMAIN_PINS.containsKey(host)) {
                    val sslSession = response.handshake?.peerPrincipal
                    if (sslSession != null) {
                        val valid = verifyPinningForResponse(response)
                        if (!valid) {
                            Log.e(TAG, "❌ SSL Pinning failed для $host - ответ получен, но сертификат не совпал")
                        } else {
                            Log.d(TAG, "✅ SSL Pinning успешно пройден для $host")
                        }
                    }
                } else {
                    Log.d(TAG, "ℹ️ Домен $host не в списке пинов — пропускаем проверку")
                }

                response
            } catch (e: SSLPeerUnverifiedException) {
                Log.e(TAG, "❌ SSL Pinning failed для $host: ${e.message}")
                // Аналог iOS алерта showSSLPinningAlert
                Log.w(TAG, "⚠️ SSL сертификат $host не соответствует ожидаемому — запрос БЛОКИРУЕТСЯ")
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "⚠️ Ошибка соединения с $host: ${e.message}")
                throw e
            }
        }
    }

    /**
     * Проверка pinning'а для ответа (рукопожатия) — аналог verifyPinning(for:) из iOS GRPCInterceptor.
     */
    private fun verifyPinningForResponse(response: Response): Boolean {
        val host = response.request.url.host
        val expectedHashes = DOMAIN_PINS[host] ?: return true

        val handshake = response.handshake ?: return true

        try {
            // Получаем сертификат из handshake
            val certificates = handshake.peerCertificates
            if (certificates.isEmpty()) return false

            val cert = certificates[0] as? X509Certificate ?: return false

            // Получаем публичный ключ
            val publicKey = cert.publicKey
            val encoded = publicKey.encoded

            // SHA256 хеш публичного ключа (как в iOS getCertificateHashSync / getHashFromTrust)
            val digest = MessageDigest.getInstance("SHA-256")
            val hashBytes = digest.digest(encoded)
            val actualHash = android.util.Base64.encodeToString(hashBytes, android.util.Base64.NO_WRAP)

            val isValid = expectedHashes.contains(actualHash)
            if (!isValid) {
                Log.e(TAG, "❌ Хеш не совпадает для $host")
                Log.e(TAG, "   Ожидался: ${expectedHashes.joinToString(" или ")}")
                Log.e(TAG, "   Получен: $actualHash")
            }

            return isValid
        } catch (e: Exception) {
            Log.e(TAG, "⚠️ Ошибка проверки pinning для $host: ${e.message}")
            return false
        }
    }

    /**
     * Провалидировать, что все конфигурации пинов валидны.
     */
    fun validate(): Boolean {
        return try {
            createCertificatePinner()
            Log.d(TAG, "✅ SSL Pinning конфигурация валидна")
            true
        } catch (e: Exception) {
            Log.e(TAG, "❌ SSL Pinning конфигурация невалидна: ${e.message}")
            false
        }
    }

    /**
     * Получить домены, для которых настроен pinning.
     */
    fun getPinnedDomains(): Set<String> = DOMAIN_PINS.keys
}
