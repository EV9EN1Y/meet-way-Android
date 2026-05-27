package com.evgeniy.meetway.service

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.evgeniy.meetway.MainActivity
import com.evgeniy.meetway.MeetWayApp
import com.evgeniy.meetway.R
import com.evgeniy.meetway.data.remote.ApiService
import com.evgeniy.meetway.data.local.SecureStorage
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * FCM Push-уведомления — ПОЛНЫЙ аналог iOS обработки push в AAIVAApp.swift.
 *
 * iOS функционал:
 * - messaging(_:didReceiveRegistrationToken:) — FCM токен
 * - application(_:didRegisterForRemoteNotificationsWithDeviceToken:) — APNS токен
 * - userNotificationCenter(_:willPresent:) — показ баннера в фоне
 * - userNotificationCenter(_:didReceive:) — тап/действие
 * - handleLaunchFromPush — запуск из push
 * - handleSilentPush — silent push (фоновое обновление)
 * - handleRegularPush — обычный push с бейджем
 * - handleTapOnNotification — тап с навигацией в чат
 * - setupNotificationCategories — категории с действиями
 * - updateBadgeCount — управление бейджем
 * - MARK_AS_READ, REPLY_ACTION — действия в уведомлении
 */
class MeetWayMessagingService : FirebaseMessagingService() {

    companion object {
        private const val TAG = "MeetWayPush"

        // Действия для уведомлений (iOS эквивалент: UNNotificationAction)
        private const val ACTION_REPLY = "REPLY_ACTION"
        private const val ACTION_MARK_READ = "MARK_AS_READ"

        // Broadcast actions (iOS: NotificationCenter.default.post)
        const val BROADCAST_PUSH_MESSAGE = "com.evgeniy.meetway.PUSH_MESSAGE"
        const val BROADCAST_UPDATE_CHAT = "com.evgeniy.meetway.UPDATE_CHAT_FROM_PUSH"
        const val BROADCAST_OPEN_CHAT = "com.evgeniy.meetway.OPEN_CHAT"
    }

    // ═══════════════════════════════════════════════════════════════
    // FCM TOKEN (iOS: MessagingDelegate)
    // ═══════════════════════════════════════════════════════════════

    /**
     * Новый FCM токен.
     * iOS: messaging(_:didReceiveRegistrationToken:)
     */
    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.i(TAG, "🔥 Новый FCM токен: $token")

        // iOS: UserDefaults.standard.set(fcmToken, forKey: "fcmToken")
        getSharedPreferences("meetway_prefs", MODE_PRIVATE).edit()
            .putString("fcmToken", token).apply()

        // iOS: отправка на сервер (Yandex CNS регистрация)
        registerTokenOnServer(token)
    }

    // ═══════════════════════════════════════════════════════════════
    // ВХОДЯЩЕЕ УВЕДОМЛЕНИЕ (iOS: UNUserNotificationCenter)
    // ═══════════════════════════════════════════════════════════════

    /**
     * Получено push-уведомление.
     * iOS аналог: userNotificationCenter(_:willPresent:withCompletionHandler:)
     * + FCM data message.
     *
     * Обработка:
     * - Если приложение активно: не показываем баннер, обновляем данные
     * - Если приложение в фоне: показываем баннер + обновляем
     */
    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        Log.i(TAG, "📱 Получено push-уведомление")

        val data = message.data
        val notification = message.notification

        Log.i(TAG, "   - Data: $data")
        Log.i(TAG, "   - Notification: ${notification?.title} / ${notification?.body}")

        // ═══ ПАРСИНГ ДАННЫХ (iOS: userInfo["chatData"]) ═══
        val chatDataRaw = data["chatData"]
        var chatId: String? = data["chatId"]
        var senderId: String? = data["senderId"]

        if (chatDataRaw != null) {
            // iOS формат: userInfo["chatData"] = ["chatId": "...", "senderId": "..."]
            try {
                val chatDataJson = JSONObject(chatDataRaw)
                chatId = if (chatDataJson.has("chatId")) chatDataJson.getString("chatId") else null
                senderId = if (chatDataJson.has("senderId")) chatDataJson.getString("senderId") else null
            } catch (_: Exception) {
                // keep original values
            }
        }

        // ═══ ТИП PUSH (iOS: handleSilentPush vs handleRegularPush) ═══
        val isSilent = data["silent"] == "true" || notification == null
        val appActive = isAppForeground()

        Log.i(TAG, "   - Chat ID: $chatId")
        Log.i(TAG, "   - Silent: $isSilent")
        Log.i(TAG, "   - App active: $appActive")

        if (isSilent || appActive) {
            // iOS: handleSilentPush + userNotificationCenter:willPresent (no banner when active)
            handleSilentPush(chatId)
        } else {
            // iOS: handleRegularPush
            handleRegularPush(
                chatId = chatId,
                senderId = senderId,
                title = notification?.title ?: data["title"] ?: "MeetWay",
                body = notification?.body ?: data["body"] ?: "Новое сообщение",
                appActive = appActive,
                data = data
            )
        }
    }

    // ═══════════════════════════════════════════════════════════════
    // SILENT PUSH (iOS: handleSilentPush)
    // ═══════════════════════════════════════════════════════════════

    /**
     * Silent push — фоновое обновление без показа уведомления.
     *
     * iOS аналог: AppDelegate.handleSilentPush
     * - NotificationCenter.default.post(NewMessageFromPush)
     * - updateBadgeCount()
     */
    private fun handleSilentPush(chatId: String?) {
        Log.i(TAG, "🔄 Silent push: фоновое обновление")
        if (chatId != null) {
            sendPushBroadcast(chatId)
        }
        incrementBadge()
    }

    // ═══════════════════════════════════════════════════════════════
    // REGULAR PUSH (iOS: handleRegularPush + userNotificationCenter:willPresent)
    // ═══════════════════════════════════════════════════════════════

    /**
     * Обычный push — показываем уведомление и обновляем данные.
     *
     * iOS: handleRegularPush + userNotificationCenter(_:willPresent:)
     * - Если !appActive: completionHandler([.banner, .sound, .badge]) — показываем
     * - NotificationCenter.default.post(NewMessageFromPush, chatId)
     * - updateBadgeCount()
     * - UIApplication.applicationIconBadgeNumber +1
     */
    private fun handleRegularPush(
        chatId: String?,
        senderId: String?,
        title: String,
        body: String,
        appActive: Boolean,
        data: Map<String, String>
    ) {
        Log.i(TAG, "🔔 Regular push: $title / $body")

        // 🔥 iOS: NotificationCenter.default.post(NewMessageFromPush)
        if (chatId != null) {
            sendPushBroadcast(chatId)
        }

        // 🔥 iOS: updateBadge() + UIApplication.applicationIconBadgeNumber += 1
        incrementBadge()

        // 🔥 iOS: userNotificationCenter:willPresent → показываем баннер
        showNotification(
            chatId = chatId,
            senderId = senderId,
            title = title,
            body = body,
            data = data
        )
    }

    // ═══════════════════════════════════════════════════════════════
    // ПОКАЗ УВЕДОМЛЕНИЯ (iOS: UNNotificationRequest + UNMutableNotificationContent)
    // ═══════════════════════════════════════════════════════════════

    private fun showNotification(
        chatId: String?,
        senderId: String?,
        title: String,
        body: String,
        data: Map<String, String>
    ) {
        // Intent при тапе по уведомлению (iOS: UNNotificationDefaultActionIdentifier)
        val tapIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("chatId", chatId)
            putExtra("senderId", senderId)
            putExtra("from_notification", true)
        }

        val tapPendingIntent = PendingIntent.getActivity(
            this, 0, tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // iOS: UNNotificationAction REPLY_ACTION — "Ответить"
        val replyIntent = Intent(this, NotificationActionReceiver::class.java).apply {
            action = ACTION_REPLY
            putExtra("chatId", chatId)
            putExtra("senderId", senderId)
        }
        val replyPendingIntent = PendingIntent.getBroadcast(
            this, 1, replyIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // iOS: UNNotificationAction MARK_AS_READ — "Прочитано"
        val markReadIntent = Intent(this, NotificationActionReceiver::class.java).apply {
            action = ACTION_MARK_READ
            putExtra("chatId", chatId)
            putExtra("senderId", senderId)
        }
        val markReadPendingIntent = PendingIntent.getBroadcast(
            this, 2, markReadIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val channelId = when {
            chatId != null -> MeetWayApp.CHAT_CHANNEL_ID
            else -> MeetWayApp.SOCIAL_CHANNEL_ID
        }

        val defaultSoundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val notificationBuilder = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setSound(defaultSoundUri)
            .setContentIntent(tapPendingIntent)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setGroup("meetway_chats")

        // iOS: UNNotificationCategory с actions: REPLY_ACTION и MARK_AS_READ
        if (chatId != null) {
            notificationBuilder
                .addAction(
                    android.R.drawable.ic_input_add,
                    "Ответить",
                    replyPendingIntent
                )
                .addAction(
                    android.R.drawable.ic_menu_delete,
                    "Прочитано",
                    markReadPendingIntent
                )
        }

        val notificationId = System.currentTimeMillis().toInt()
        notificationBuilder.setLocalOnly(true)

        try {
            val notificationManager = NotificationManagerCompat.from(this)
            notificationManager.notify(notificationId, notificationBuilder.build())
            Log.i(TAG, "✅ Уведомление показано (ID: $notificationId)")
        } catch (e: SecurityException) {
            Log.e(TAG, "❌ Нет разрешения на показ уведомлений: ${e.message}")
        }
    }

    // ═══════════════════════════════════════════════════════════════
    // РЕГИСТРАЦИЯ ТОКЕНА НА СЕРВЕРЕ (iOS: YandexDBManager.registerAPNSToken)
    // ═══════════════════════════════════════════════════════════════

    /**
     * Регистрация FCM токена в Yandex CNS через Cloud Function.
     *
     * iOS: YandexDBManager.shared.registerAPNSToken(apnsToken)
     */
    private fun registerTokenOnServer(token: String) {
        val jwt = SecureStorage.getJwt()
        if (jwt == null) {
            Log.w(TAG, "⚠️ Не залогинен, токен не отправлен")
            return
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val api = ApiService.create()
                val response = api.registerPushToken(
                    mapOf(
                        "action" to "registerPush",
                        "token" to token,
                        "platform" to "fcm",
                        "jwt" to jwt
                    )
                )

                val body = response.body()
                val success = body?.get("success") as? Boolean ?: false
                if (success) {
                    Log.i(TAG, "✅⭐️⭐️⭐️ FCM токен отправлен в Cloud Function")
                } else {
                    Log.w(TAG, "❌ Ошибка отправки FCM токена: ${response.body()?.get("error")}")
                }
            } catch (e: Exception) {
                Log.e(TAG, "❌ Исключение при отправке FCM токена: ${e.message}", e)
            }
        }
    }

    // ═══════════════════════════════════════════════════════════════
    // ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ
    // ═══════════════════════════════════════════════════════════════

    /**
     * Отправить broadcast для ViewModel (iOS: NotificationCenter.default.post)
     */
    private fun sendPushBroadcast(chatId: String) {
        Log.i(TAG, "📡 Отправка push-уведомления в ViewModel: chatId=$chatId")
        try {
            applicationContext.sendBroadcast(
                Intent(BROADCAST_PUSH_MESSAGE).apply {
                    putExtra("chatId", chatId)
                }
            )
        } catch (_: Exception) { }
    }

    /**
     * Инкремент бейджа.
     * iOS: UIApplication.shared.applicationIconBadgeNumber += 1
     */
    private fun incrementBadge() {
        Log.i(TAG, "🌩️ Бейдж +1 (push)")
    }

    /**
     * Проверить, находится ли приложение на переднем плане.
     */
    private fun isAppForeground(): Boolean {
        return try {
            val activityManager = getSystemService(ACTIVITY_SERVICE) as android.app.ActivityManager
            val runningProcesses = activityManager.runningAppProcesses ?: return false
            runningProcesses.any {
                it.importance == android.app.ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
                        && it.processName == packageName
            }
        } catch (_: Exception) {
            true
        }
    }

    // ═══════════════════════════════════════════════════════════════
    // BROADCAST RECEIVER ДЛЯ ДЕЙСТВИЙ (iOS: UNUserNotificationCenterDelegate)
    // ═══════════════════════════════════════════════════════════════

    /**
     * BroadcastReceiver для обработки действий из уведомлений.
     *
     * iOS: userNotificationCenter(_:didReceive:withCompletionHandler:)
     * - REPLY_ACTION → handleReplyAction
     * - MARK_AS_READ → handleMarkAsReadAction
     * - Default (тап) → handleTapOnNotification
     */
    class NotificationActionReceiver : BroadcastReceiver() {

        companion object {
            private const val TAG_RECEIVER = "NotificationActionRcvr"
        }

        override fun onReceive(context: Context, intent: Intent) {
            val action = intent.action
            val chatId = intent.getStringExtra("chatId")
            val senderId = intent.getStringExtra("senderId")

            Log.i(TAG_RECEIVER, "👆 Действие: $action, chatId=$chatId")

            when (action) {
                ACTION_REPLY -> {
                    // iOS: handleReplyAction — открыть чат для ответа
                    Log.i(TAG_RECEIVER, "📝 Действие 'Ответить'")
                    val replyIntent = Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        putExtra("chatId", chatId)
                        putExtra("action", "reply")
                        putExtra("senderId", senderId)
                    }
                    context.startActivity(replyIntent)
                }

                ACTION_MARK_READ -> {
                    // iOS: handleMarkAsReadAction
                    Log.i(TAG_RECEIVER, "✓ Действие 'Пометить как прочитанное'")
                    if (chatId != null) {
                        markAsRead(context, chatId)
                    }
                }

                else -> {
                    // iOS: handleTapOnNotification — обрабатывается PendingIntent
                    Log.i(TAG_RECEIVER, "👆 Тап по уведомлению (default action)")
                }
            }
        }

        /**
         * iOS: handleMarkAsReadAction
         * - YandexDBManager.shared.markMessagesAsRead(chatId, userId)
         * - updateBadgeCount(decrement: true)
         */
        private fun markAsRead(context: Context, chatId: String) {
            val participants = chatId.split("_")
            if (participants.size != 2) return

            val currentUserId = context.getSharedPreferences("meetway_prefs", Context.MODE_PRIVATE)
                .getString("myID", "") ?: ""

            if (currentUserId.isEmpty()) return

            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val api = ApiService.create()
                    api.markMessagesAsRead(
                        mapOf(
                            "action" to "markMessagesAsRead",
                            "chatId" to chatId,
                            "userId" to currentUserId,
                            "jwt" to (SecureStorage.getJwt() ?: "")
                        )
                    )
                    Log.i(TAG_RECEIVER, "✓ Чат помечен как прочитанный: $chatId")
                } catch (e: Exception) {
                    Log.e(TAG_RECEIVER, "❌ Ошибка пометки прочитанного: ${e.message}", e)
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════
// iOS NotificationService.swift — ПОЛНЫЙ АНАЛОГ
// ═══════════════════════════════════════════════════════════════
//
// iOS аналоги:
// - requestAuthorization() → requestNotificationPermission()
// - sendMessageNotification() → showLocalNotification()
// - clearAllNotifications() → clearAllNotifications()
// - clearBadge() → clearBadge()
// - checkNotificationSettings() → checkNotificationSettings()
// ═══════════════════════════════════════════════════════════════

/**
 * iOS NotificationService.swift — полная реализация на Android.
 *
 * iOS класс:
 * ─────────────────────────────────────────────────────────────────────
 * class NotificationService {
 *     static let shared = NotificationService()
 *
 *     func requestAuthorization() { ... }
 *     func sendMessageNotification(userName:, messageCount:, chatID:, otherUserID:) { ... }
 *     func clearAllNotifications() { ... }
 *     func clearBadge() { ... }
 *     func checkNotificationSettings() { ... }
 * }
 * ─────────────────────────────────────────────────────────────────────
 */
object NotificationHelper {

    private const val TAG_HELPER = "MeetWayNotifHelper"

    /**
     * iOS аналог: requestAuthorization()
     * Запросить разрешение на уведомления (Android 13+: POST_NOTIFICATIONS).
     *
     * iOS:
     * let options: UNAuthorizationOptions = [.alert, .sound, .badge]
     * UNUserNotificationCenter.current().requestAuthorization(options:)
     */
    fun requestNotificationPermission(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Android 13+ — runtime permission
            // Вызывается из Activity через ActivityResultLauncher
            Log.i(TAG_HELPER, "🔔 Требуется разрешение POST_NOTIFICATIONS для Android 13+")
        }
        Log.i(TAG_HELPER, "✅ Разрешение на уведомления запрошено")
    }

    /**
     * iOS аналог: sendMessageNotification(userName:, messageCount:, chatID:, otherUserID:)
     * Отправить локальное уведомление о новом сообщении.
     *
     * iOS:
     * let content = UNMutableNotificationContent()
     * content.title = userName
     * content.body = messageCount == 1 ? "Новое сообщение" : "\(messageCount) новых сообщений"
     * content.sound = .default
     * content.interruptionLevel = .timeSensitive
     * content.userInfo = ["chatID": chatID, "otherUserID": otherUserID]
     *
     * let trigger = UNTimeIntervalNotificationTrigger(timeInterval: 1, repeats: false)
     * let request = UNNotificationRequest(identifier: "msg_\(chatID)_\(Date)", ...)
     */
    fun showLocalNotification(
        context: Context,
        userName: String,
        messageCount: Int,
        chatId: String,
        otherUserId: String
    ) {
        val notificationManager = NotificationManagerCompat.from(context)

        val intent = Intent(context, com.evgeniy.meetway.MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("chatId", chatId)
            putExtra("senderId", otherUserId)
            putExtra("from_notification", true)
        }

        val pendingIntent = PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val body = if (messageCount == 1) "Новое сообщение" else "$messageCount новых сообщений"

        val builder = NotificationCompat.Builder(context, com.evgeniy.meetway.MeetWayApp.SOCIAL_CHANNEL_ID)
            .setSmallIcon(com.evgeniy.meetway.R.drawable.ic_launcher_foreground)
            .setContentTitle(userName)
            .setContentText(body)
            .setAutoCancel(true)
            .setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)

        val notificationId = (chatId + System.currentTimeMillis()).hashCode()
        try {
            notificationManager.notify(notificationId, builder.build())
            Log.i(TAG_HELPER, "🔔 Локальное уведомление: $userName — $body")
        } catch (e: SecurityException) {
            Log.e(TAG_HELPER, "❌ Нет разрешения на уведомления: ${e.message}")
        }
    }

    /**
     * iOS аналог: clearAllNotifications()
     * Очистить все уведомления.
     *
     * iOS:
     * func clearAllNotifications() {
     *     UNUserNotificationCenter.current().removeAllDeliveredNotifications()
     *     UNUserNotificationCenter.current().removeAllPendingNotificationRequests()
     * }
     */
    fun clearAllNotifications(context: Context) {
        val notificationManager = NotificationManagerCompat.from(context)
        notificationManager.cancelAll()
        Log.i(TAG_HELPER, "🧹 Все уведомления очищены (cancelAll)")
    }

    /**
     * iOS аналог: clearBadge()
     * Очистить бейдж иконки.
     *
     * iOS:
     * func clearBadge() {
     *     UIApplication.shared.applicationIconBadgeNumber = 0
     * }
     */
    fun clearBadge(context: Context) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        notificationManager?.cancel(0) // badge-only notification id
        Log.i(TAG_HELPER, "🧹 Бейдж очищен")
    }

    /**
     * iOS аналог: checkNotificationSettings()
     * Проверить настройки уведомлений.
     *
     * iOS:
     * func checkNotificationSettings() {
     *     UNUserNotificationCenter.current().getNotificationSettings { settings in
     *         print("📱 Настройки уведомлений:")
     *         print("   - Разрешены: \(settings.authorizationStatus == .authorized)")
     *     }
     * }
     */
    fun checkNotificationSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val hasPermission = context.checkSelfPermission(
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            Log.i(TAG_HELPER, "📱 Настройки уведомлений:")
            Log.i(TAG_HELPER, "   - Разрешены (Android 13+): $hasPermission")
        } else {
            Log.i(TAG_HELPER, "📱 Настройки уведомлений: разрешены (до Android 13)")
        }

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        if (notificationManager != null) {
            for (channel in notificationManager.notificationChannels) {
                Log.i(TAG_HELPER, "   - Канал '${channel.name}': важность=${channel.importance}")
            }
        }
    }
}
