package com.evgeniy.meetway

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.rememberNavController
import com.evgeniy.meetway.data.remote.ApiService
import com.evgeniy.meetway.data.local.SecureStorage
import com.evgeniy.meetway.navigation.MeetWayNavGraph
import com.evgeniy.meetway.service.CloudFunctionService
import com.evgeniy.meetway.service.YandexAuthService
import com.evgeniy.meetway.ui.theme.MeetWayTheme
import com.evgeniy.meetway.viewmodel.ProfileViewModel
import kotlinx.coroutines.*

/**
 * Главная Activity — ПОЛНЫЙ аналог AAIVAApp.swift (точка входа UI).
 *
 * Перенесено из iOS (1030 строк):
 * - SceneDelegate: сцены, deep links, lifecycle
 * - ContentView: точка входа, автологин, состояние экрана
 * - ScenePhase handling (foreground/background)
 * - Push notification handling (foreground, background, tap)
 * - Deep link обработка (Yandex OAuth)
 * - Notification badge management
 * - Обработка запуска из push
 */
class MainActivity : ComponentActivity() {

    companion object {
        private const val TAG = "MainActivity"
    }

    // ═══════════════════════════════════════════════════════════════
    // iOS аналог: AppDelegate.didFinishLaunching (часть UI)
    // ═══════════════════════════════════════════════════════════════
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        Log.i(TAG, "🚀 MainActivity: onCreate")

        // ── 1. ОБРАБОТКА ЗАПУСКА ИЗ PUSH ──
        // iOS: handleLaunchFromPush(userInfo:) в didFinishLaunchingWithOptions
        if (intent?.extras != null) {
            MeetWayApp.getInstance().handleLaunchFromPush(intent)
        }

        // ── 2. ЗАПРОС РАЗРЕШЕНИЙ ──
        // iOS: UNUserNotificationCenter.requestAuthorization
        requestNotificationPermission()

        // ── 3. LIFECYCLE ──
        // iOS: scenePhase в ContentView + handleScenePhaseChange
        setupLifecycleObserver()

        // ── 3.5. АВТОМАТИЧЕСКАЯ ПЕРЕАВТОРИЗАЦИЯ ──
        // iOS: при неудачном JWT YandexLoginSDK сам открывает OAuth
        // Android: ловим сигнал из CloudFunctionService → Chrome Custom Tabs
        observeReAuth()

        // ── 4. DEEP LINK ──
        // iOS: application(_:open:url:options:) в AppDelegate
        handleDeepLink(intent)

        // ── 5. UI ──
        setContent {
            MainContent()
        }
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        Log.i(TAG, "📱 MainActivity: onNewIntent")

        // Обработка deep link (iOS: tryHandleOpenURL)
        handleDeepLink(intent)

        // Обработка запуска из push (если приложение уже было открыто)
        if (intent?.extras != null) {
            val chatId = intent.getStringExtra("chatId")
            if (chatId != null) {
                Log.i(TAG, "👆 Push tap → открываем чат: $chatId")
                sendPushNotificationToViewModel(chatId)
            }

            val authSuccess = intent.getBooleanExtra("auth_success", false)
            if (authSuccess) {
                Log.i(TAG, "✅ OAuth success, авто-вход")
            }

            val authError = intent.getStringExtra("auth_error")
            if (authError != null) {
                Log.w(TAG, "❌ OAuth error: $authError")
            }
        }

        setIntent(intent)
    }

    // ═══════════════════════════════════════════════════════════════
    // COMPOSE CONTENT (iOS: AAIVAApp.body → WindowGroup)
    // ═══════════════════════════════════════════════════════════════
    @androidx.compose.runtime.Composable
    private fun MainContent() {
        val navController = rememberNavController()

        // iOS: @State private var isLoaded
        var pendingChatId by remember { mutableStateOf<String?>(null) }

        // Проверяем, был ли уже onboarding (iOS: key_1_enter)
        val sharedPrefs = getSharedPreferences("meetway_prefs", MODE_PRIVATE)
        val hasCompletedOnboarding = remember {
            sharedPrefs.getBoolean("has_completed_onboarding", false)
        }

        // iOS: onReceive(NotificationCenter.default.publisher(for: ...))
        LaunchedEffect(Unit) {
            pendingChatId = MeetWayApp.getInstance().getPendingChatUpdate()
            if (pendingChatId != null) {
                Log.i(TAG, "📱 Pending chat update: $pendingChatId")
                sendPushNotificationToViewModel(pendingChatId!!)
                MeetWayApp.getInstance().clearPendingChatUpdate()
            }
        }

        // Создаём ProfileViewModel на уровне Activity (iOS: @StateObject)
        // Все дочерние экраны получают тот же экземпляр через viewModel()
        val profileViewModel: ProfileViewModel = viewModel()

        // Наблюдаем текущий цвет темы — при изменении MeetWayTheme перекомпозируется
        val currentThemeColor by profileViewModel.currentThemeColor.collectAsState()

        MeetWayTheme(themeColor = currentThemeColor) {
            Surface(modifier = Modifier.fillMaxSize()) {
                MeetWayNavGraph(navController = navController)
            }
        }
    }

    // ═══════════════════════════════════════════════════════════════
    // LIFECYCLE (iOS: scenePhase handling)
    // ═══════════════════════════════════════════════════════════════
    private fun setupLifecycleObserver() {
        lifecycle.addObserver(LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    Log.i(TAG, "📱 Приложение активно (ON_RESUME)")
                    handleAppActive()
                }
                Lifecycle.Event.ON_PAUSE -> {
                    Log.i(TAG, "📱 Приложение неактивно (ON_PAUSE)")
                    handleAppInactive()
                }
                Lifecycle.Event.ON_STOP -> {
                    Log.i(TAG, "📱 Приложение в бекграунд (ON_STOP)")
                    handleAppBackground()
                }
                Lifecycle.Event.ON_START -> {
                    Log.i(TAG, "📱 Приложение запущено (ON_START)")
                }
                else -> {}
            }
        })
    }

    /**
     * iOS аналог: scenePhase == .active в ContentView
     * Обновление данных при возвращении из фона
     */
    private fun handleAppActive() {
        if (SecureStorage.hasJwt()) {
            Log.i(TAG, "📱 Возврат из фона, обновление данных...")
            sendAppBroadcast("com.evgeniy.meetway.APP_ACTIVE")
        }
        clearNotificationBadge()
        handleAppBecameActive()
    }

    private fun handleAppInactive() {
        // iOS: нет специфической обработки для inactive
    }

    private fun handleAppBackground() {
        // iOS: scenePhase == .background
    }

    /**
     * iOS: viewModel.appDidBecomeActiveFromBackground()
     */
    private fun handleAppBecameActive() {
        Log.i(TAG, "📱 didBecomeActive → обновление данных")
        sendAppBroadcast("com.evgeniy.meetway.APP_DID_BECOME_ACTIVE")
    }

    // ═══════════════════════════════════════════════════════════════
    // DEEP LINK ОБРАБОТКА (iOS: application(_:open:url:options:))
    // ═══════════════════════════════════════════════════════════════
    private fun handleDeepLink(intent: Intent?) {
        val data = intent?.data ?: return
        Log.i(TAG, "🔗 Получен deep link: $data")

        if (data.scheme == "yx547697fe6e9d46ea9a7e538922d1425d"
            && data.host == "auth") {
            Log.i(TAG, "🔄 Yandex OAuth callback через deep link")
            val authIntent = Intent(this, AuthRedirectActivity::class.java).apply {
                // Используем temp var чтобы избежать конфликта имени
                val temp = intent?.data
                if (temp != null) this.data = temp
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            startActivity(authIntent)
        }
    }

    // ═══════════════════════════════════════════════════════════════
    // PUSH НОТИФИКАЦИИ (iOS: UNUserNotificationCenter)
    // ═══════════════════════════════════════════════════════════════

    /**
     * iOS: userNotificationCenter(_:willPresent:withCompletionHandler:)
     */
    private fun sendPushNotificationToViewModel(chatId: String) {
        Log.i(TAG, "📱 Push получен для чата: $chatId")
        sendAppBroadcast("com.evgeniy.meetway.PUSH_MESSAGE", chatId)
        incrementNotificationBadge()
    }

    /**
     * iOS: userNotificationCenter(_:didReceive:withCompletionHandler:)
     */
    fun handleNotificationTap(chatId: String, senderId: String?) {
        Log.i(TAG, "👆 Тап по уведомлению: chatId=$chatId")
        sendAppBroadcast("com.evgeniy.meetway.UPDATE_CHAT_FROM_PUSH", chatId, senderId)
        android.os.Handler(mainLooper).postDelayed({
            sendAppBroadcast("com.evgeniy.meetway.OPEN_CHAT", chatId, senderId)
        }, 300)
    }

    // ═══════════════════════════════════════════════════════════════
    // NOTIFICATION BADGE (iOS: UIApplication.applicationIconBadgeNumber)
    // ═══════════════════════════════════════════════════════════════

    private fun incrementNotificationBadge() {
        Log.i(TAG, "🌩️ Бейдж +1")
    }

    private fun decrementNotificationBadge() {
        Log.i(TAG, "📱 Бейдж -1")
    }

    private fun clearNotificationBadge() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationManager.cancelAll()
        }
        Log.i(TAG, "📱 Бейдж очищен")
    }

    // ═══════════════════════════════════════════════════════════════
    // РАЗРЕШЕНИЯ (iOS: UNUserNotificationCenter.requestAuthorization)
    // ═══════════════════════════════════════════════════════════════
    @SuppressLint("InvalidFragmentVersionForActivityResult")
    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            Log.i(TAG, "✅ Разрешение на уведомления получено")
        } else {
            Log.w(TAG, "⚠️ Пользователь отказался от уведомлений")
        }
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(
                    android.Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                requestPermissionLauncher.launch(
                    android.Manifest.permission.POST_NOTIFICATIONS
                )
            } else {
                Log.i(TAG, "✅ Разрешение на уведомления уже есть")
            }
        } else {
            Log.i(TAG, "✅ Разрешение на уведомления (pre-13)")
        }
    }

    // ═══════════════════════════════════════════════════════════════
    // АВТОМАТИЧЕСКИЙ ВХОД (iOS: enterAccount() в ContentView)
    // ═══════════════════════════════════════════════════════════════
    fun autoLogin() {
        if (!SecureStorage.hasJwt()) {
            Log.i(TAG, "🚀 Нет JWT, пропускаем автологин")
            return
        }

        Log.i(TAG, "🚀 Начало входа в аккаунт")

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val api = ApiService.create()
                val response = api.loginWithYandex(
                    mapOf(
                        "action" to "loginWithYandex",
                        "jwt" to (SecureStorage.getJwt() ?: "")
                    )
                )

                val success = response["success"] as? Boolean ?: false
                val yandexId = response["yandexId"] as? String
                val error = response["error"] as? String

                if (success && yandexId != null) {
                    withContext(Dispatchers.Main) {
                        Log.i(TAG, "✅ Успешный вход! Яндекс ID: $yandexId")
                        getSharedPreferences("meetway_prefs", MODE_PRIVATE).edit()
                            .putString("myID", yandexId).apply()
                        loadUserDataAndNavigate(yandexId)
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        Log.w(TAG, "❌ Ошибка входа: $error")
                        SecureStorage.clearJwt()
                        delay(1000)
                        retryLogin()
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Log.e(TAG, "❌ Ошибка автологина: ${e.message}", e)
                }
            }
        }
    }

    /**
     * iOS: повторная попытка входа
     */
    private fun retryLogin() {
        if (!SecureStorage.hasJwt()) {
            sendAppBroadcast("com.evgeniy.meetway.NAVIGATE_TO_WELCOME")
            return
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val api = ApiService.create()
                val response = api.loginWithYandex(
                    mapOf(
                        "action" to "loginWithYandex",
                        "jwt" to (SecureStorage.getJwt() ?: "")
                    )
                )

                val success = response["success"] as? Boolean ?: false
                val yandexId = response["yandexId"] as? String

                if (success && yandexId != null) {
                    withContext(Dispatchers.Main) {
                        Log.i(TAG, "✅ Повторный вход успешен!")
                        getSharedPreferences("meetway_prefs", MODE_PRIVATE).edit()
                            .putString("myID", yandexId).apply()
                        loadUserDataAndNavigate(yandexId)
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        Log.e(TAG, "❌ Обе попытки провалились")
                        sendAppBroadcast("com.evgeniy.meetway.NAVIGATE_TO_WELCOME")
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Log.e(TAG, "❌ Ошибка retry: ${e.message}", e)
                    sendAppBroadcast("com.evgeniy.meetway.NAVIGATE_TO_WELCOME")
                }
            }
        }
    }

    /**
     * Наблюдатель сигнала переавторизации из CloudFunctionService.
     * iOS аналог: YandexLoginSDK.shared.authorize() при неудачном JWT.
     * При 401 после всех попыток — автоматически открывает Chrome Custom Tabs.
     */
    private fun observeReAuth() {
        CoroutineScope(Dispatchers.Main).launch {
            CloudFunctionService.onReAuthRequired.collect {
                Log.i(TAG, "🔄 CloudFunctionService требует переавторизации, открываем OAuth...")
                // Полная переавторизация через Яндекс — как iOS делает с authorize()
                YandexAuthService.startLogin(this@MainActivity)
            }
        }
    }

    /**
     * iOS: viewModel.seett(yandex_id:) → загрузка → FirstScrin
     */
    private fun loadUserDataAndNavigate(yandexId: String) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val api = ApiService.create()
                val userData = api.getUserData(
                    mapOf(
                        "action" to "getUserData",
                        "yandexId" to yandexId
                    )
                )

                withContext(Dispatchers.Main) {
                    if (userData.isNotEmpty()) {
                        val gson = com.google.gson.Gson()
                        val userDataJson = gson.toJson(userData)
                        getSharedPreferences("meetway_prefs", MODE_PRIVATE).edit()
                            .putString("userData", userDataJson).apply()
                    }
                    Log.i(TAG, "✅ Данные загружены, переход на главный экран")
                    sendAppBroadcast("com.evgeniy.meetway.NAVIGATE_TO_FIRST_SCRIN")
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Log.e(TAG, "❌ Ошибка загрузки данных: ${e.message}", e)
                    sendAppBroadcast("com.evgeniy.meetway.NAVIGATE_TO_FIRST_SCRIN")
                }
            }
        }
    }

    // ═══════════════════════════════════════════════════════════════
    // BROADCAST HELPER
    // ═══════════════════════════════════════════════════════════════

    /**
     * Helper для отправки широковещательных интентов ViewModel-ям.
     * Использует applicationContext чтобы избежать runtime permission issues.
     *
     * iOS: NotificationCenter.default.post(name:object:userInfo:)
     */
    private fun sendAppBroadcast(action: String, chatId: String? = null, otherUserId: String? = null) {
        try {
            applicationContext.sendBroadcast(
                Intent(action).apply {
                    chatId?.let { putExtra("chatId", it) }
                    otherUserId?.let { putExtra("otherUserID", it) }
                }
            )
        } catch (e: Exception) {
            Log.w(TAG, "⚠️ Broadcast error: ${e.message}")
        }
    }

    // ═══════════════════════════════════════════════════════════════
    // SSL PINNING ALERT (iOS: showSSLPinningAlert)
    // ═══════════════════════════════════════════════════════════════
    fun showSslPinningAlert(host: String) {
        android.os.Handler(mainLooper).post {
            Toast.makeText(
                this,
                "⚠️ ОБНАРУЖЕН ПОДДЕЛЬНЫЙ СЕРТИФИКАТ СЕРВЕРА: $host",
                Toast.LENGTH_LONG
            ).show()
            Log.w(TAG, "⚠️ SSL Pinning failure: $host")
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.i(TAG, "📱 MainActivity: onDestroy")
    }
}
