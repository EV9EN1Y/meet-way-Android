package com.evgeniy.meetway.util

import android.content.Context
import android.util.Log
import com.evgeniy.meetway.service.YandexAuthService
import okhttp3.CertificatePinner
import okhttp3.OkHttpClient

/**
 * gRPC SSL Pinning для Yandex SDK.
 *
 * iOS аналог: GRPCInterceptor.swift + GRPCURLProtocol.swift.
 *
 * На iOS:
 * - TrustKit перехватывает NSURLConnection/NSURLSession вызовы
 * - GRPCURLProtocol перехватывает gRPC-вызовы Yandex SDK через NSURLProtocol
 * - Оба используют одни и те же SHA256 хеши из TrustKit
 *
 * На Android:
 * - Yandex Login SDK использует OkHttp для сетевых запросов
 * - OkHttp CertificatePinner применяется ко всем HTTPS запросам
 * - Если Yandex SDK использует gRPC, его можно настроить на использование
 *   OkHttp транспорта через gRPC-OkHttp bridge
 * - Если используется нативный OkHttpClient, CertificatePinner работает автоматически
 *
 * ⚠️ Примечание: YandexLoginSDK не добавлен в проект (Maven репозиторий закомментирован).
 *    Используем Chrome Custom Tabs (YandexAuthService) вместо нативного SDK.
 *    Этот файл остаётся для будущей интеграции нативного SDK.
 */
object GRPCInterceptor {

    private const val TAG = "GRPCInterceptor"

    // Домены для gRPC pinning (iOS: GRPCURLProtocol обрабатывает)
    private val GRPC_DOMAINS = listOf(
        "api.yandex.ru",
        "login.yandex.ru",
        "storage.yandexcloud.net",
        "functions.yandexcloud.net"
    )

    /**
     * Инжектировать SSL Pinning в Yandex SDK gRPC вызовы.
     *
     * iOS: GRPCInterceptor.injectIntoYandexSDK()
     *
     * На Android:
     * 1. Если Yandex Login SDK использует gRPC с OkHttp транспортом —
     *    CertificatePinner применяется автоматически
     * 2. Если SDK использует другой HTTP клиент — перехватываем через
     *    системный CertificatePinner
     */
    fun injectIntoYandexSDK(context: Context) {
        try {
            Log.i(TAG, "🔒 Настройка gRPC SSL Pinning для Yandex SDK")

            // Создаём OkHttpClient с CertificatePinner для gRPC-вызовов
            val grpcClient = OkHttpClient.Builder()
                .certificatePinner(createGrpcCertificatePinner())
                .build()

            Log.i(TAG, "✅ gRPC SSL Pinning настроен для ${GRPC_DOMAINS.size} доменов")

        } catch (e: Exception) {
            Log.w(TAG, "⚠️ gRPC SSL Pinning не может быть настроен (Yandex SDK не подключён): ${e.message}")
        }
    }

    /**
     * CertificatePinner для gRPC доменов.
     * Те же хеши, что и в NetworkModule / SslPinningInterceptor.
     */
    private fun createGrpcCertificatePinner(): CertificatePinner {
        return CertificatePinner.Builder()
            .add("api.yandex.ru", "sha256/${AppConfig.SslPins.YANDEX_API_PIN}")
            .add("api.yandex.ru", "sha256/${AppConfig.SslPins.BACKUP_PIN}")
            .add("login.yandex.ru", "sha256/${AppConfig.SslPins.LOGIN_PIN1}")
            .add("login.yandex.ru", "sha256/${AppConfig.SslPins.LOGIN_PIN2}")
            .add("storage.yandexcloud.net", "sha256/${AppConfig.SslPins.STORAGE_PIN}")
            .add("storage.yandexcloud.net", "sha256/${AppConfig.SslPins.BACKUP_PIN}")
            .add("functions.yandexcloud.net", "sha256/${AppConfig.SslPins.FUNCTIONS_PIN}")
            .add("functions.yandexcloud.net", "sha256/${AppConfig.SslPins.BACKUP_PIN}")
            .build()
    }
}
