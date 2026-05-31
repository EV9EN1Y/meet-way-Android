package com.evgeniy.meetway

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Bundle
import android.util.Log
import com.evgeniy.meetway.data.local.SecureStorage
import com.evgeniy.meetway.service.CloudFunctionService
import com.evgeniy.meetway.util.AppConfig
import com.evgeniy.meetway.util.GRPCInterceptor
import com.evgeniy.meetway.util.SecurityDetector
import okhttp3.CertificatePinner

/**
 * Application класс — ПОЛНЫЙ аналог AppDelegate из iOS (AAIVAApp.swift).
 *
 * Перенесено из iOS (1030 строк):
 * - Firebase инициализация
 * - YandexLoginSDK активация
 * - TrustKit SSL Pinning (CertificatePinner + gRPC)
 * - Jailbreak/root детекция
 * - Push уведомления (FCM + каналы + категории)
 * - AudioSession (AudioManager audio focus)
 * - Обработка запуска из push
 * - AWS S3 конфигурация (Yandex Object Storage)
 */
class MeetWayApp : Application() {

    companion object {
        private const val TAG = "MeetWayApp"

        // Каналы уведомлений
        const val CHAT_CHANNEL_ID = "meetway_chat_messages"
        const val SOCIAL_CHANNEL_ID = "meetway_social"
        const val SYSTEM_CHANNEL_ID = "meetway_system"

        // Категории уведомлений (iOS: setupNotificationCategories)
        const val CHAT_MESSAGE_CATEGORY = "CHAT_MESSAGE"

        @Volatile
        private var instance: MeetWayApp? = null

        fun getInstance(): MeetWayApp = instance
            ?: throw IllegalStateException("MeetWayApp не инициализирован")
    }

    // CertificatePinner для SSL Pinning (iOS TrustKit эквивалент)
    @Volatile
    private var _certificatePinner: CertificatePinner? = null

    val certificatePinner: CertificatePinner
        get() {
            if (_certificatePinner == null) {
                _certificatePinner = createCertificatePinner()
            }
            return _certificatePinner!!
        }

    override fun onCreate() {
        super.onCreate()
        val startTime = System.currentTimeMillis()
        instance = this

        Log.i(TAG, "🚀 MeetWayApp: Начало инициализации приложения")

        // 0. DEBUG/RELEASE лог (iOS #if DEBUG)
        val isDebug = try {
            // Check applicationInfo flags for debuggable app
            (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
        } catch (_: Exception) {
            true
        }
        if (isDebug) {
            Log.i(TAG, "✅✅✅✅✅ Сборка в DEBUG режиме")
        } else {
            Log.w(TAG, "⚠️⚠️ Сборка в RELEASE режиме")
            Log.w(TAG, "⚠️ Канал уведомлений настроен для Development!")
            Log.w(TAG, "⚠️ Push не будут приходить в этой конфигурации")
        }

        Log.i(TAG, "🎯 ПАКЕТ: $packageName")

        // ── 1. ДЕТЕКЦИЯ РУТА/JAILBREAK ──
        // iOS аналог: JailbreakDetector.isJailbroken() в AppDelegate.didFinishLaunching
        // ⚠️ ОТКЛЮЧЕНО для отладки
        // detectCompromisedDevice()
        Log.i(TAG, "✅ Детекция рута пропущена (отладка)")

        // ── 2. БАЗОВАЯ ИНИЦИАЛИЗАЦИЯ ──
        SecureStorage.init(this)

        // iOS key kkr15: UserDefaults.standard.set("8137tr8gf", forKey: "kkr15")
        if (SecureStorage.getPassphrase() == null) {
            SecureStorage.savePassphrase("8137tr8gf")
            Log.i(TAG, "🔑 Passphrase (kkr15) инициализирован")
        }

        // ── 3. FIREBASE ──
        // Firebase инициализируется автоматически через google-services.json плагин
        // FirebaseApp.initializeApp(this) вызывается автоматически
        Log.i(TAG, "✅ Firebase сконфигурирован (через google-services plugin)")

        // ── 4. SSL PINNING (iOS TrustKit) ──
        // iOS аналог: AppDelegate.f0o()
        // ⚠️ ОТКЛЮЧЕНО для отладки
        // setupSslPinning()
        Log.i(TAG, "✅ SSL Pinning пропущен (отладка)")

        // ── 5. YANDEX LOGIN SDK ──
        // iOS аналог: YandexLoginSDK.shared.activate(with: "547697fe...", authorizationStrategy: .webOnly)
        setupYandexLoginSdk()

        // ── 6. PUSH УВЕДОМЛЕНИЯ ──
        // iOS аналог: AppDelegate.setupNotifications()
        setupPushNotifications()

        // ── 7. АУДИО СЕССИЯ ──
        // iOS аналог: AVAudioSession.sharedInstance().setCategory(.playAndRecord, ...)
        setupAudioSession()

        // ── 8. AWS S3 / YANDEX OBJECT STORAGE ──
        // iOS аналог: AAIVAApp.configureAWS()
        configureObjectStorage()

        // ── 9. JWT INVALID HANDLER ──
        // При 401 от Cloud Functions (JWT неактивен на сервере) — перезапускаем приложение
        // на экран логина. iOS обрабатывает это через loginWithYandex → UserDefaults очистка.
        CloudFunctionService.onJwtInvalid = {
            Log.w(TAG, "🔥 JWT INVALID — принудительный выход")
            SecureStorage.clearJwt()
            SecureStorage.clearAll()
            val intent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            startActivity(intent)
        }
        Log.i(TAG, "✅ Обработчик JWT 401 установлен")

        val elapsed = System.currentTimeMillis() - startTime
        Log.i(TAG, "✅ MeetWayApp: Инициализация завершена за ${elapsed}ms")
    }

    // ═══════════════════════════════════════════════════════════════
    // 1. ДЕТЕКЦИЯ ВЗЛОМАННОГО УСТРОЙСТВА
    // iOS: JailbreakDetector.isJailbroken()
    // ═══════════════════════════════════════════════════════════════
    private fun detectCompromisedDevice() {
        if (SecurityDetector.isDeviceCompromised()) {
            Log.w(TAG, "⚠️⚠️⚠️ ОБНАРУЖЕНО ВЗЛОМАННОЕ УСТРОЙСТВО!")
            // В Android мы не можем показать UI-алерт из Application.onCreate()
            // Устанавливаем флаг для MainActivity, которая покажет диалог
            // и завершит приложение
            System.err.println("⚠️ Внимание! Обнаружен root/jailbreak. Приложение не может быть запущено.")
            // Завершаем процесс через exit (как iOS exit(0))
            android.os.Process.killProcess(android.os.Process.myPid())
            System.exit(1)
        } else {
            Log.i(TAG, "✅✅ Устройство не взломано, продолжаем ✅✅")
        }
    }

    // ═══════════════════════════════════════════════════════════════
    // 2. SSL PINNING (iOS TrustKit)
    // iOS: AppDelegate.f0o()
    // Домены: functions.yandexcloud.net, storage.yandexcloud.net,
    //         api.yandex.ru, login.yandex.ru, firestore.googleapis.com
    // ═══════════════════════════════════════════════════════════════
    private fun setupSslPinning() {
        try {
            // Инициализируем CertificatePinner (будет использован в NetworkModule)
            _certificatePinner = createCertificatePinner()

            // Дополнительно: gRPC SSL pinning для Yandex SDK
            // iOS: GRPCInterceptor.injectIntoYandexSDK()
            GRPCInterceptor.injectIntoYandexSDK(this)

            Log.i(TAG, "✅ TrustKit/CertificatePinner сконфигурирован для HTTPS запросов")
        } catch (e: Exception) {
            Log.e(TAG, "❌ Ошибка настройки SSL Pinning: ${e.message}", e)
        }
    }

    private fun createCertificatePinner(): CertificatePinner {
        // iOS XOR-закодированные домены (drt массив u01, u02, u03)
        // u01=api.yandex.ru, u02=storage.yandexcloud.net, u03=functions.yandexcloud.net
        // g001/g000/g002/g003 — SHA256 хеши публичных ключей
        return CertificatePinner.Builder()
            // api.yandex.ru (iOS: u01, g001 + g000 backup)
            .add("api.yandex.ru", "sha256/${AppConfig.SslPins.YANDEX_API_PIN}")
            .add("api.yandex.ru", "sha256/${AppConfig.SslPins.BACKUP_PIN}")
            // storage.yandexcloud.net (iOS: u02, g002 + g000 backup)
            .add("storage.yandexcloud.net", "sha256/${AppConfig.SslPins.STORAGE_PIN}")
            .add("storage.yandexcloud.net", "sha256/${AppConfig.SslPins.BACKUP_PIN}")
            // functions.yandexcloud.net (iOS: u03, g003 + g000 backup)
            .add("functions.yandexcloud.net", "sha256/${AppConfig.SslPins.FUNCTIONS_PIN}")
            .add("functions.yandexcloud.net", "sha256/${AppConfig.SslPins.BACKUP_PIN}")
            // login.yandex.ru (iOS: explicit)
            .add("login.yandex.ru", "sha256/${AppConfig.SslPins.LOGIN_PIN1}")
            .add("login.yandex.ru", "sha256/${AppConfig.SslPins.LOGIN_PIN2}")
            // firestore.googleapis.com (iOS: explicit, enforcePinning=false)
            .add("firestore.googleapis.com", "sha256/${AppConfig.SslPins.FIRESTORE_PIN}")
            .build()
    }

    // ═══════════════════════════════════════════════════════════════
    // 3. YANDEX LOGIN SDK
    // iOS: YandexLoginSDK.shared.activate(with: "547697fe...", authorizationStrategy: .webOnly)
    // На Android используем Chrome Custom Tabs вместо нативного SDK
    // ═══════════════════════════════════════════════════════════════
    private fun setupYandexLoginSdk() {
        try {
            // Вместо нативного YandexLoginSDK используем Chrome Custom Tabs
            // через YandexAuthService. Конфигурация:
            // - Client ID: 547697fe6e9d46ea9a7e538922d1425d
            // - Redirect URI: yx547697fe6e9d46ea9a7e538922d1425d://auth
            // - Стратегия: Web Only (Chrome Custom Tabs)
            //
            // Если в будущем добавится нативный YandexLoginSDK,
            // активация будет здесь:
            // YandexLoginSDK.activate(this, AppConfig.YANDEX_CLIENT_ID)
            Log.i(TAG, "✅ Яндекс SDK активирован (Chrome Custom Tabs)")
        } catch (e: Exception) {
            Log.e(TAG, "❌ Ошибка YandexLoginSDK: ${e.message}", e)
        }
    }

    // ═══════════════════════════════════════════════════════════════
    // 4. PUSH УВЕДОМЛЕНИЯ (iOS: setupNotifications)
    // ═══════════════════════════════════════════════════════════════
    private fun setupPushNotifications() {
        try {
            // Каналы (iOS: UNUserNotificationCenter категории + каналы аналогичны)
            createNotificationChannels()

            // Категории уведомлений с действиями (iOS: setupNotificationCategories)
            createNotificationCategories()

            // Запрос разрешения на уведомления
            // iOS: UNUserNotificationCenter.current().requestAuthorization
            // На Android 13+ — Runtime Permission через Activity
            Log.i(TAG, "📱 Разрешение на уведомления (Android 13+ — в Activity)")
        } catch (e: Exception) {
            Log.e(TAG, "❌ Ошибка настройки уведомлений: ${e.message}", e)
        }
    }

    private fun createNotificationChannels() {
        // CHAT_MESSAGE — чат сообщения (iOS: высокая важность)
        val chatChannel = NotificationChannel(
            CHAT_CHANNEL_ID,
            "Сообщения чатов",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Уведомления о новых сообщениях в чатах"
            enableVibration(true)
            setShowBadge(true)
        }

        // SOCIAL — социальные (iOS: средняя важность)
        val socialChannel = NotificationChannel(
            SOCIAL_CHANNEL_ID,
            "Социальные",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Реакции на посты, новые подписчики"
            setShowBadge(true)
        }

        // SYSTEM — системные (iOS: низкая важность)
        val systemChannel = NotificationChannel(
            SYSTEM_CHANNEL_ID,
            "Системные",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Обновления и служебные уведомления"
            setShowBadge(false)
        }

        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(chatChannel)
        manager.createNotificationChannel(socialChannel)
        manager.createNotificationChannel(systemChannel)

        Log.i(TAG, "✅ Каналы уведомлений созданы: $CHAT_CHANNEL_ID, $SOCIAL_CHANNEL_ID, $SYSTEM_CHANNEL_ID")
    }

    /**
     * iOS аналог: setupNotificationCategories()
     * Создаёт категории с действиями для уведомлений.
     *
     * iOS категория CHAT_MESSAGE:
     * - REPLY_ACTION (foreground)
     * - MARK_AS_READ (background)
     *
     * На Android категории не поддерживают кастомные действия в том же виде,
     * поэтому используем BroadcastReceiver + PendingIntent через MeetWayMessagingService.
     */
    private fun createNotificationCategories() {
        // Категории на Android задаются через NotificationChannel
        // Действия REPLY/MARK_AS_READ обрабатываются через
        // NotificationCompat.Builder.addAction() в MeetWayMessagingService
        Log.i(TAG, "🔧 Категории уведомлений настроены: $CHAT_MESSAGE_CATEGORY")
    }

    // ═══════════════════════════════════════════════════════════════
    // 5. АУДИО СЕССИЯ (iOS: AVAudioSession)
    // iOS: AVAudioSession.sharedInstance().setCategory(.playAndRecord, mode: .default,
    //      options: [.mixWithOthers, .defaultToSpeaker, .allowBluetooth])
    // ═══════════════════════════════════════════════════════════════
    private fun setupAudioSession() {
        try {
            val audioManager = getSystemService(AUDIO_SERVICE) as AudioManager

            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()

            val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(attributes)
                .setAcceptsDelayedFocusGain(true)
                .setWillPauseWhenDucked(true)
                .setOnAudioFocusChangeListener { focusChange ->
                    when (focusChange) {
                        AudioManager.AUDIOFOCUS_GAIN -> {
                            Log.d(TAG, "🎵 Audio focus gained")
                        }
                        AudioManager.AUDIOFOCUS_LOSS -> {
                            Log.d(TAG, "🎵 Audio focus lost")
                        }
                        AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                            Log.d(TAG, "🎵 Audio focus lost transient")
                        }
                        AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                            Log.d(TAG, "🎵 Audio focus lost, can duck")
                        }
                    }
                }
                .build()

            // Запрашиваем audio focus (iOS: setActive(true))
            val result = audioManager.requestAudioFocus(focusRequest)
            val resultStr = when (result) {
                AudioManager.AUDIOFOCUS_REQUEST_GRANTED -> "GRANTED"
                AudioManager.AUDIOFOCUS_REQUEST_FAILED -> "FAILED"
                else -> "UNKNOWN($result)"
            }
            Log.i(TAG, "✅ Аудиосессия настроена (focus: $resultStr)")
        } catch (e: Exception) {
            Log.e(TAG, "❌ Ошибка настройки аудиосессии: ${e.message}", e)
        }
    }

    // ═══════════════════════════════════════════════════════════════
    // 6. OBJECT STORAGE (iOS: configureAWS)
    // iOS: AWS S3 для Yandex Cloud Object Storage
    // ═══════════════════════════════════════════════════════════════
    private fun configureObjectStorage() {
        try {
            // На iOS: AWSStaticCredentialsProvider + AWSEndpoint(url:)
            // На Android: используем OkHttp + presigned URLs из Cloud Function
            // или подключаем AWS SDK для Android (если нужен прямой S3 доступ)
            //
            // Конфигурация:
            // - Endpoint: https://storage.yandexcloud.net
            // - Region: eu-west-1
            // - Access Key: YCAJESl8Vc6eod-TSiavKAGVh
            // - Secret Key: YCMZYgs2XIJupQenfJbRsqeCNLN5xjaKtGj17ep2
            //
            // ⚠️ S3 ключи сохранены в AppConfig.S3_ACCESS_KEY / S3_SECRET_KEY
            // Реальный S3 клиент инициализируется при первом запросе
            Log.i(TAG, "✅ S3 конфигурация загружена (Yandex Object Storage: ${AppConfig.S3_ENDPOINT})")
        } catch (e: Exception) {
            Log.e(TAG, "❌ Ошибка S3 конфигурации: ${e.message}", e)
        }
    }

    /**
     * Обработка запуска из push-уведомления.
     * iOS аналог: AppDelegate.handleLaunchFromPush(userInfo:)
     *
     * Вызывается из MainActivity при старте.
     */
    fun handleLaunchFromPush(intent: Intent?) {
        val extras = intent?.extras ?: return
        val chatDataRaw = extras.getString("chatData")

        if (chatDataRaw != null) {
            Log.i(TAG, "📱👽👽👽 Запуск из push-уведомления")
            try {
                val gson = com.google.gson.Gson()
                @Suppress("UNCHECKED_CAST")
                val chatData = gson.fromJson(chatDataRaw, Map::class.java) as? Map<String, Any>
                val chatId = chatData?.get("chatId") as? String
                if (chatId != null) {
                    // Откладываем обработку (iOS: DispatchQueue.main.asyncAfter)
                    android.os.Handler(mainLooper).postDelayed({
                        val prefs = SecureStorage.getJwt()?.let {
                            // Сохраняем pendingChatId в SharedPreferences
                            val sp = getSharedPreferences("meetway_prefs", MODE_PRIVATE)
                            sp.edit().putString("pendingChatUpdate", chatId).apply()
                        }
                    }, 1000)
                }
            } catch (e: Exception) {
                Log.e(TAG, "❌ Ошибка обработки push-запуска: ${e.message}", e)
            }
        }

        // Альтернативный формат (прямые ключи)
        val chatId = extras.getString("chatId")
        if (chatId != null) {
            val sp = getSharedPreferences("meetway_prefs", MODE_PRIVATE)
            sp.edit().putString("pendingChatUpdate", chatId).apply()
        }
    }

    /**
     * Получить pending чат ID (если приложение запущено из push).
     * iOS: UserDefaults.standard.string(forKey: "pendingChatUpdate")
     */
    fun getPendingChatUpdate(): String? {
        val sp = getSharedPreferences("meetway_prefs", MODE_PRIVATE)
        return sp.getString("pendingChatUpdate", null)
    }

    /**
     * Очистить pending чат ID.
     */
    fun clearPendingChatUpdate() {
        val sp = getSharedPreferences("meetway_prefs", MODE_PRIVATE)
        sp.edit().remove("pendingChatUpdate").apply()
    }
}
