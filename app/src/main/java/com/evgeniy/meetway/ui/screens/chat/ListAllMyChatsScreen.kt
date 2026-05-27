package com.evgeniy.meetway.ui.screens.chat

import android.app.KeyguardManager
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.Image as ComposeImage
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.evgeniy.meetway.data.local.SecureStorage
import com.evgeniy.meetway.data.model.Chat
import com.evgeniy.meetway.data.model.Chats
import com.evgeniy.meetway.navigation.Screen
import com.evgeniy.meetway.service.ObjectStorageService
import com.evgeniy.meetway.ui.theme.LocalAppColors
import com.evgeniy.meetway.util.EncryptionUtil
import com.evgeniy.meetway.viewmodel.ChatViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

/**
 * ListAllMyChatsScreen — ПОЛНЫЙ аналог listAllMyChats.swift (384 строки) из iOS.
 *
 * iOS View: SwiftUI listAllMyChats
 * - Face ID / Touch ID аутентификация при появлении (authenticateUser)
 * - Загрузка аватарок из ObjectStorage (downloadImage)
 * - Расшифровка сообщений (MessageCryptoManager.decryptMessage)
 * - Индикатор загрузки сообщений для каждого чата
 * - Кнопка "Назад" в верхнем левом углу (safe area inset)
 * - Очистка бейджа когда все прочитаны
 * - Polling чатов (startChatPolling / stopChatPolling)
 * - Свайп назад
 * - Chat модель: Firebase / Yandex инициализаторы
 * - ChatRow: аватар + имя + профессия + страна + расшифрованное сообщение
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListAllMyChatsScreen(
    navController: NavController,
    chatViewModel: ChatViewModel = viewModel()
) {
    val context = LocalContext.current
    val appColors = LocalAppColors.current

    val chats by chatViewModel.chats.collectAsState()
    val isLoadingChats by chatViewModel.isLoadingChats.collectAsState()
    val chatUsersInfo by chatViewModel.chatUsersInfo.collectAsState()
    val preloadedMessages by chatViewModel.preloadedMessages.collectAsState()
    val isLoadingMessages by chatViewModel.isLoadingMessages.collectAsState()

        val myUserId = SecureStorage.getMyId() ?: ""

    // ═══ Biometric Auth State (iOS: authenticateUser) ═══════
    var isBiometricAuthenticated by remember { mutableStateOf(false) }
    var showBiometricDialog by remember { mutableStateOf(true) }

    // ═══ Load chats on first composition ═══════════════════
    LaunchedEffect(Unit) {
        if (!myUserId.isEmpty()) {
            chatViewModel.loadChats()
            chatViewModel.startPolling()
        }
    }

    // ═══ Cleanup on dispose ════════════════════════════════
    DisposableEffect(Unit) {
        onDispose {
            chatViewModel.stopPolling()
        }
    }

    // ═══ Biometric prompt (iOS: LAContext) ═════════════════
    LaunchedEffect(showBiometricDialog) {
        if (!showBiometricDialog) return@LaunchedEffect

        val authenticated = authenticateWithBiometric(context)
        isBiometricAuthenticated = authenticated

        if (!authenticated) {
            // iOS: router.navigateTo(.FirstScrin)
            navController.navigate("first_scrin") {
                popUpTo("list_all_my_chats") { inclusive = true }
            }
        }
        showBiometricDialog = false
    }

    // ═══ UI: ZStack with top alignment (iOS: .edgesIgnoringSafeArea(.top)) ═══
    Box(modifier = Modifier.fillMaxSize()) {
        // ─── Main Content ────────────────────────────────
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // ─── Title + Back (iOS: собственный toolbar) ──
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 50.dp, bottom = 8.dp)
            ) {
                // iOS: Button("Назад") with chevron + padding(.top, safeAreaInsets.top + 8)
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .clickable { navController.popBackStack() }
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Назад",
                            tint = appColors.btnTopBackScreen
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            "Назад",
                            fontSize = 17.sp,
                            color = appColors.btnTopBackScreen
                        )
                    }
                }

                // iOS: Text("Мои чаты").font(.title).padding(.top, 50)
                Text(
                    "Мои чаты",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.align(Alignment.Center),
                    color = appColors.textBlackForeAll
                )
            }

            // ─── Empty state or Chat list (iOS: viewModel.chats.isEmpty) ─
            if (chats.isEmpty() && !isLoadingChats) {
                // iOS: Text("У вас пока нет чатов").foregroundColor(.gray)
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "У вас пока нет чатов",
                        color = Color.Gray,
                        fontSize = 16.sp
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    items(chats) { chat ->
                        val otherUserId = chat.participants
                            .firstOrNull { it != myUserId }
                            ?: chat.participants.firstOrNull()
                            ?: ""

                        // iOS: participants.sorted() + joined(separator: "_")
                        val chatId = listOf(myUserId, otherUserId).sorted()
                            .joinToString("_")

                        val isLoadingMsg =
                            isLoadingMessages[chatId] == true

                        ChatRow(
                            chat = chat,
                            otherUserId = otherUserId,
                            myUserId = myUserId,
                            userInfo = chatUsersInfo[otherUserId],
                            isLoadingMessages = isLoadingMsg,
                            onClick = {
                                // iOS: viewModel.idUserhats = chat.otherUserId
                                chatViewModel.selectChat(chatId, otherUserId)
                                navController.navigate(Screen.ChatRoom.createRoute(chatId, otherUserId))
                            }
                        )

                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = Color.Gray.copy(alpha = 0.15f)
                        )
                    }
                }
            }
        }

        // ─── Loading overlay ─────────────────────────────
        if (isLoadingChats && chats.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(48.dp),
                    color = appColors.btnBigBackG
                )
            }
        }
    }
}

/**
 * ChatRow — ПОЛНЫЙ аналог ChatRow из listAllMyChats.swift.
 *
 * iOS:
 * - Аватар (Image(uiImage: avatarImage) или Circle)
 * - Имя (userInfo?.name ?? "Пользователь")
 * - Профессия (userInfo?.profession2)
 * - Расшифрованное сообщение (decryptedMessage ?? chat.lastMessage)
 * - Страна (userInfo?.country ?? "")
 * - Загрузка аватара через storage.downloadImage()
 * - Расшифровка через MessageCryptoManager
 */
@Composable
private fun ChatRow(
    chat: Chat,
    otherUserId: String,
    myUserId: String,
    userInfo: ChatViewModel.ChatUserInfo?,
    isLoadingMessages: Boolean,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val appColors = LocalAppColors.current
    val scope = rememberCoroutineScope()

    // ─── Avatar state (iOS: @State private var avatarImage) ──
    var avatarImage by remember { mutableStateOf<Bitmap?>(null) }

    // ─── Decrypted message (iOS: @State private var decryptedMessage) ──
    var decryptedMessage by remember { mutableStateOf<String?>(null) }

    // ═══ Load avatar (iOS: onAppear → storage.downloadImage) ═══
    LaunchedEffect(otherUserId, userInfo?.avatarURL) {
        if (userInfo?.avatarURL?.isNotEmpty() == true) {
            try {
                val bitmap = withContext(Dispatchers.IO) {
                    ObjectStorageService.downloadImage(
                        photoUUID = userInfo.avatarURL,
                        userId = otherUserId
                    ).getOrNull()
                }
                avatarImage = bitmap
            } catch (_: Exception) {
                avatarImage = null
            }
        }
    }

    // ═══ Decrypt message (iOS: onAppear → MessageCryptoManager.decryptMessage) ═══
    LaunchedEffect(chat.lastMessage) {
        if (chat.lastMessage.isNotEmpty() && myUserId.isNotEmpty() && otherUserId.isNotEmpty()) {
            Log.d("ChatRow", "🔓 Расшифровка: my=$myUserId, other=$otherUserId, msg.len=${chat.lastMessage.length}")
            Log.d("ChatRow", "📝 Текст (первые 50): ${chat.lastMessage.take(50)}")
            val decrypted = withContext(Dispatchers.Default) {
                EncryptionUtil.decrypt(chat.lastMessage, myUserId, otherUserId)
            }
            Log.d("ChatRow", "✅ Результат: ${if (decrypted != null) decrypted.take(50) else "NULL"}")
            decryptedMessage = decrypted
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // ─── Avatar (iOS: 70x70 Circle) ────────────────────
        Box(
            modifier = Modifier
                .size(70.dp)
                .clip(CircleShape)
                .background(appColors.barSelectBackG),
            contentAlignment = Alignment.Center
        ) {
            if (avatarImage != null) {
                // iOS: Image(uiImage: avatarImage)
                ComposeImage(
                    bitmap = avatarImage!!.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape),
                    contentScale = ContentScale.Crop
                )
            } else if (userInfo?.avatarURL?.isNotEmpty() == true) {
                // Fallback: try Coil for URL
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(userInfo.avatarURL)
                        .crossfade(true)
                        .build(),
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape),
                    contentScale = ContentScale.Crop
                )
            } else {
                // iOS: пустой Circle с barSelectBackG
                Icon(
                    Icons.Default.Person,
                    contentDescription = null,
                    tint = Color.Gray,
                    modifier = Modifier.size(35.dp)
                )
            }
        }

        Spacer(modifier = Modifier.width(15.dp))

        // ─── Info (iOS: VStack(alignment: .leading)) ─────
        Column(modifier = Modifier.weight(1f)) {
            // ─── Row 1: Name + profession (iOS: HStack) ──
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    userInfo?.name ?: otherUserId,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = appColors.textBlackForeAll,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    userInfo?.profession?.take(20) ?: "Профессия",
                    fontSize = 13.sp,
                    color = appColors.textBlackForeAll,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(5.dp))

            // ─── Row 2: Message + country (iOS: HStack) ─
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Loading indicator (iOS: ProgressView overlay per chat)
                    if (isLoadingMessages) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = appColors.btnBigBackG
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }

                    Text(
                        decryptedMessage ?: chat.lastMessage,
                        fontSize = 13.sp,
                        color = Color.Gray,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(4.dp))

                // Country (iOS: userInfo?.country ?? "")
                if (userInfo?.country?.isNotEmpty() == true) {
                    Text(
                        userInfo.country,
                        fontSize = 13.sp,
                        color = Color.Gray,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════
// BIOMETRIC AUTH (iOS: LAContext + authenticateUser)
// ═══════════════════════════════════════════════════════════════

/**
 * Аналог authenticateUser() из iOS (listAllMyChats.swift).
 *
 * iOS:
 *   LAContext().canEvaluatePolicy(.deviceOwnerAuthenticationWithBiometrics)
 *   → evaluatePolicy → completion(true/false)
 *
 * Android API 33+ (minSdk=33 доступен BiometricManager):
 *   Используем BiometricPrompt from AndroidX (если доступен)
 *   или KeyguardManager как fallback.
 */
private suspend fun authenticateWithBiometric(context: Context): Boolean {
    return suspendCoroutine { continuation ->
        // Проверяем, установлена ли биометрия/PIN
        val keyguardManager = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val biometricManager = context.getSystemService(
                Context.BIOMETRIC_SERVICE
            ) as android.hardware.biometrics.BiometricManager

            val canAuth = biometricManager.canAuthenticate(
                android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG
                        or android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )

            if (canAuth != android.hardware.biometrics.BiometricManager.BIOMETRIC_SUCCESS) {
                println("❌ Биометрия не настроена — пропускаем")
                continuation.resume(true)
                return@suspendCoroutine
            }
        } else if (!keyguardManager.isDeviceSecure()) {
            println("❌ Экран блокировки не установлен — пропускаем")
            continuation.resume(true)
            return@suspendCoroutine
        }

        // Используем BiometricPrompt из AndroidX
        // iOS: context.evaluatePolicy(.deviceOwnerAuthenticationWithBiometrics)
        if (context is FragmentActivity) {
            val biometricPrompt = BiometricPrompt(
                context,
                ContextCompat.getMainExecutor(context),
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        println("✅ Аутентификация успешна!")
                        continuation.resume(true)
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        println("❌ Ошибка: $errString")
                        continuation.resume(false)
                    }

                    override fun onAuthenticationFailed() {
                        println("❌ Аутентификация не удалась")
                        // Не вызываем resume — пользователь может попробовать ещё
                    }
                }
            )

            @Suppress("WrongConstant")
            val promptInfo = BiometricPrompt.PromptInfo.Builder()
                .setTitle("MeetWay")
                .setSubtitle("Пожалуйста, авторизуйтесь для доступа к приложению")
                .setAllowedAuthenticators(
                    android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG
                )
                .build()

            biometricPrompt.authenticate(promptInfo)
        } else {
            println("❌ Context не является FragmentActivity")
            continuation.resume(false)
        }
    }
}

// ═══════════════════════════════════════════════════════════════
// TIMESTAMP FORMATTING (iOS: formatTimestamp)
// ═══════════════════════════════════════════════════════════════

/**
 * Форматирование временной метки.
 */
@Suppress("unused")
private fun formatTimestamp(timestamp: Long): String {
    val now = System.currentTimeMillis()
    val diff = now - timestamp

    return when {
        diff < 60_000 -> "только что"
        diff < 3600_000 -> "${diff / 60_000} мин"
        diff < 86400_000 -> {
            val sdf = SimpleDateFormat("HH:mm", Locale.getDefault())
            sdf.format(Date(timestamp))
        }
        diff < 604800_000 -> {
            val sdf = SimpleDateFormat("E", Locale.getDefault())
            sdf.format(Date(timestamp))
        }
        else -> {
            val sdf = SimpleDateFormat("dd.MM.yy", Locale.getDefault())
            sdf.format(Date(timestamp))
        }
    }
}
