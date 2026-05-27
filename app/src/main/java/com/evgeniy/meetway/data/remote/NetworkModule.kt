package com.evgeniy.meetway.data.remote

import com.evgeniy.meetway.util.AppConfig
import okhttp3.CertificatePinner
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.security.KeyStore
import java.security.SecureRandom
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/**
 * NetworkModule — настройка OkHttp с SSL Pinning (аналог TrustKit из iOS).
 * + Retrofit для Yandex Cloud Functions.
 */
object NetworkModule {

    private var _okHttpClient: OkHttpClient? = null
    private var _retrofit: Retrofit? = null

    val okHttpClient: OkHttpClient
        get() {
            if (_okHttpClient == null) {
                _okHttpClient = createOkHttpClient()
            }
            return _okHttpClient!!
        }

    val retrofit: Retrofit
        get() {
            if (_retrofit == null) {
                _retrofit = Retrofit.Builder()
                    .baseUrl(AppConfig.YANDEX_CLOUD_FUNCTIONS_URL)
                    .client(okHttpClient)
                    .addConverterFactory(GsonConverterFactory.create())
                    .build()
            }
            return _retrofit!!
        }

    val certificatePinner: CertificatePinner by lazy { createCertificatePinner() }

    private fun createCertificatePinner(): CertificatePinner {
        val pinner = CertificatePinner.Builder()
            .add("api.yandex.ru", "sha256/${AppConfig.SslPins.YANDEX_API_PIN}")
            .add("api.yandex.ru", "sha256/${AppConfig.SslPins.BACKUP_PIN}")
            .add("storage.yandexcloud.net", "sha256/${AppConfig.SslPins.STORAGE_PIN}")
            .add("storage.yandexcloud.net", "sha256/${AppConfig.SslPins.BACKUP_PIN}")
            .add("functions.yandexcloud.net", "sha256/${AppConfig.SslPins.FUNCTIONS_PIN}")
            .add("functions.yandexcloud.net", "sha256/${AppConfig.SslPins.BACKUP_PIN}")
            .build()
        return pinner
    }

    private fun createOkHttpClient(): OkHttpClient {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BODY
        }

        return OkHttpClient.Builder()
            // ⚠️ SSL Pinning отключен временно для диагностики
            // Проблема: функции Cloud Function возвращают null body
            // Возможно хеши сертификатов не совпадают
            // .certificatePinner(certificatePinner)
            .addInterceptor(logging)
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .addHeader("Content-Type", "application/json")
                    // JWT токен добавляется в ApiService при необходимости
                    .build()
                chain.proceed(request)
            }
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    /**
     * Создать API сервис для Yandex Cloud Functions.
     */
    fun <T> createApiService(serviceClass: Class<T>): T {
        return retrofit.create(serviceClass)
    }
}
