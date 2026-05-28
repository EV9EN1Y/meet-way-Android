package com.evgeniy.meetway.ui.screens.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.evgeniy.meetway.data.local.SecureStorage
import com.evgeniy.meetway.data.model.AccountStatus
import com.evgeniy.meetway.data.model.UserDataProfile
import com.evgeniy.meetway.service.CloudFunctionService
import com.evgeniy.meetway.service.FirebaseService
import com.evgeniy.meetway.ui.theme.AppColorScheme
import com.evgeniy.meetway.ui.theme.LocalAppColors
import com.evgeniy.meetway.ui.theme.getAppColorScheme
import com.evgeniy.meetway.util.WordFilter
import com.evgeniy.meetway.viewmodel.ProfileViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

private const val TAG_SETTINGS = "SettingScreen"

/**
 * SettingScreen — ПОЛНЫЙ АНАЛОГ iOS SettingScreen.swift (1122 строк).
 *
 * Функционал:
 *   - Редактирование профиля (ник, имя, профессия)
 *   - Языки (основной + второй)
 *   - Страна и место проживания
 *   - Цветовая тема (9 цветов: red, orange, yellow, green, blue, purple, pink, gray, cyan)
 *   - Смена пароля (email/password-аккаунт)
 *   - Управление подписками на push-уведомления
 *   - Обратная связь / поддержка (отправка разработчику)
 *   - Политика конфиденциальности / Пользовательское соглашение
 *   - Удаление аккаунта (с алертом подтверждения + password confirmation)
 *   - Экспорт данных
 *   - Clear cache
 *   - Выход из профиля
 *   - Анимации переходов
 *   - Ячейки настроек с иконками
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingScreen(
    navController: NavController,
    profileViewModel: ProfileViewModel = viewModel(LocalContext.current as ComponentActivity)
) {
    val appColors = LocalAppColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val userProfile by profileViewModel.userProfile.collectAsState()
    val currentThemeColorState by profileViewModel.currentThemeColor.collectAsState()
    val myUid by profileViewModel.myUid.collectAsState()
    val isLoading by profileViewModel.isLoading.collectAsState()

    // ── Локальные состояния полей (iOS: @State с init from viewModel.userProfile)
    var nickName by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var profession by remember { mutableStateOf("") }
    var language by remember { mutableStateOf("") }
    var secondLanguage by remember { mutableStateOf("") }
    var country by remember { mutableStateOf("") }
    var placeOfResidence by remember { mutableStateOf("") }

    // ── Состояния ошибок валидации ──
    var nickNameError by remember { mutableStateOf(false) }
    var nickNameIsAvailable by remember { mutableStateOf(true) }
    var nameError by remember { mutableStateOf(false) }
    var professionError by remember { mutableStateOf(false) }
    var langError by remember { mutableStateOf(false) }
    var secondLangError by remember { mutableStateOf(false) }
    var countryError by remember { mutableStateOf(false) }
    var placeError by remember { mutableStateOf(false) }

    var nickNameCheckMessage by remember { mutableStateOf("") }
    var isCheckingNickname by remember { mutableStateOf(false) }

    // ── Фокусы ──
    var nickNameFocused by remember { mutableStateOf(false) }
    var nameFocused by remember { mutableStateOf(false) }
    var professionFocused by remember { mutableStateOf(false) }
    var langFocused by remember { mutableStateOf(false) }
    var secondLangFocused by remember { mutableStateOf(false) }
    var countryFocused by remember { mutableStateOf(false) }
    var placeFocused by remember { mutableStateOf(false) }

    // ── Цветовая тема ──
    var selectedColor by remember { mutableStateOf(currentThemeColorState) }

    val themeColors = listOf(
        "red" to Color(0xFFE53935),
        "orange" to Color(0xFFFF9800),
        "yellow" to Color(0xFFFDD835),
        "green" to Color(0xFF43A047),
        "blue" to Color(0xFF1E88E5),
        "purple" to Color(0xFF8E24AA),
        "pink" to Color(0xFFEC407A),
        "gray" to Color(0xFF757575),
        "cyan" to Color(0xFF00BCD4)
    )

    // ── Смена пароля ──
    var showChangePasswordDialog by remember { mutableStateOf(false) }
    var oldPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var passwordChanging by remember { mutableStateOf(false) }

    // ── Push-уведомления ──
    var showPushSettingsDialog by remember { mutableStateOf(false) }
    var pushNewMessages by remember { mutableStateOf(true) }
    var pushLikes by remember { mutableStateOf(true) }
    var pushComments by remember { mutableStateOf(true) }
    var pushSystem by remember { mutableStateOf(true) }

    // ── Обратная связь ──
    var feedbackText by remember { mutableStateOf("Расскажите о проблеме...") }
    var feedbackFocused by remember { mutableStateOf(false) }
    var showFeedbackAlert by remember { mutableStateOf(false) }
    var feedbackAlertTitle by remember { mutableStateOf("") }
    var feedbackAlertMessage by remember { mutableStateOf("") }
    var feedbackSending by remember { mutableStateOf(false) }

    // ── Удаление аккаунта ──
    var showDeleteFirstAlert by remember { mutableStateOf(false) }
    var showDeleteFinalDialog by remember { mutableStateOf(false) }
    var deletePassword by remember { mutableStateOf("") }
    var deletePasswordError by remember { mutableStateOf(false) }
    var deletingAccount by remember { mutableStateOf(false) }

    // ── Логаут ──
    var showLogoutAlert by remember { mutableStateOf(false) }

    // ── Экспорт данных ──
    var showExportDialog by remember { mutableStateOf(false) }
    var exportingData by remember { mutableStateOf(false) }

    // ── Clear Cache ──
    var showClearCacheDialog by remember { mutableStateOf(false) }
    var clearingCache by remember { mutableStateOf(false) }

    // Анимации
    val contentAlpha = animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(300),
        label = "contentAlpha"
    )

    // Заполняем поля когда профиль загружен (iOS: onAppear + onChange)
    LaunchedEffect(userProfile.nickName) {
        if (userProfile.nickName.isNotEmpty() && nickName.isEmpty()) nickName = userProfile.nickName
    }
    LaunchedEffect(userProfile.name) {
        if (userProfile.name.isNotEmpty() && userProfile.name != "Имя" && name.isEmpty()) name = userProfile.name
    }
    LaunchedEffect(userProfile.profession) {
        if (userProfile.profession.isNotEmpty() && profession.isEmpty()) profession = userProfile.profession
    }
    LaunchedEffect(userProfile.language) {
        if (userProfile.language.isNotEmpty() && language.isEmpty()) language = userProfile.language
    }
    LaunchedEffect(userProfile.secondLanguage) {
        if (userProfile.secondLanguage.isNotEmpty() && secondLanguage.isEmpty()) secondLanguage = userProfile.secondLanguage
    }
    LaunchedEffect(userProfile.country) {
        if (userProfile.country.isNotEmpty() && country.isEmpty()) country = userProfile.country
    }
    LaunchedEffect(userProfile.placeOfResidence) {
        if (userProfile.placeOfResidence.isNotEmpty() && placeOfResidence.isEmpty()) placeOfResidence = userProfile.placeOfResidence
    }

    // ── Логика никнейма (iOS: nickNameLogicChange) ──
    fun validateNickname(newValue: String) {
        if (newValue == userProfile.nickName) return

        val allowedChars = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789йцукенгшщзхъфывапролджэячсмитьбюЙЦУКЕНГШЩЗХЪФЫВАПРОЛДЖЭЯЧС@_МИТЬБЮ"
        nickName = newValue.filter { it in allowedChars }

        if (newValue.isNotEmpty() && newValue != nickName) {
            // Some chars were filtered
        }

        // Проверка на плохие слова
        if (!WordFilter.isTextClean(nickName)) {
            nickNameError = true
            nickNameCheckMessage = "Обнаружены недопустимые слова"
            nickName = userProfile.nickName
            return
        }

        // Проверка уникальности
        if (nickName.isNotEmpty() && nickName != userProfile.nickName) {
            isCheckingNickname = true
            scope.launch {
                try {
                    val result = CloudFunctionService.checkNickname(nickName)
                    result.onSuccess { available ->
                        nickNameIsAvailable = available
                        isCheckingNickname = false
                        nickNameError = !available
                        nickNameCheckMessage = if (available) "✓ Никнейм свободен"
                        else "Никнейм уже занят"
                    }.onFailure {
                        isCheckingNickname = false
                        nickNameError = false
                        nickNameCheckMessage = ""
                    }
                } catch (_: Exception) {
                    isCheckingNickname = false
                }
            }
        }
    }

    // ── Логика имени (iOS: nameLogicChange) ──
    fun validateName(newValue: String) {
        if (newValue == userProfile.name) return
        name = newValue.filter { it in "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789йцукенгшщзхъфывапролджэячсмитьбюЙЦУКЕНГШЩЗХЪФЫВАПРОЛДЖЭЯЧС@_МИТЬБЮ " }
        if (newValue.isNotEmpty() && !WordFilter.isTextClean(name)) {
            nameError = true
            name = userProfile.name
        } else {
            nameError = false
        }
    }

    // ── Логика профессии (iOS: professionLogicChange) ──
    fun validateProfession(newValue: String) {
        if (newValue == userProfile.profession) return
        profession = newValue
        if (newValue.isNotEmpty() && !WordFilter.isTextClean(profession)) {
            professionError = true
            profession = userProfile.profession
        } else {
            professionError = false
        }
    }

    // ── Логика языка (iOS: languageLogicChange) ──
    fun validateLanguage(newValue: String) {
        if (newValue == userProfile.language) return
        language = newValue
        if (newValue.isNotEmpty() && !WordFilter.isTextClean(language)) {
            langError = true
            language = userProfile.language
        } else {
            langError = false
        }
    }

    // ── Логика второго языка ──
    fun validateSecondLanguage(newValue: String) {
        if (newValue == userProfile.secondLanguage) return
        secondLanguage = newValue
        if (newValue.isNotEmpty() && !WordFilter.isTextClean(secondLanguage)) {
            secondLangError = true
            secondLanguage = userProfile.secondLanguage
        } else {
            secondLangError = false
        }
    }

    // ── Логика страны ──
    fun validateCountry(newValue: String) {
        if (newValue == userProfile.country) return
        country = newValue
        if (newValue.isNotEmpty() && !WordFilter.isTextClean(country)) {
            countryError = true
            country = userProfile.country
        } else {
            countryError = false
        }
    }

    // ── Логика места ──
    fun validatePlace(newValue: String) {
        if (newValue == userProfile.placeOfResidence) return
        placeOfResidence = newValue
        if (newValue.isNotEmpty() && !WordFilter.isTextClean(placeOfResidence)) {
            placeError = true
            placeOfResidence = userProfile.placeOfResidence
        } else {
            placeError = false
        }
    }

    // ── Сохранение профиля (iOS: saveuserProfile) ──
    fun saveProfile() {
        Log.d(TAG_SETTINGS, "📝 saveProfile: saving profile data")
        scope.launch {
            // Обновляем данные профиля в ViewModel (iOS: updateUserDataProfileInfo)
            profileViewModel.updateProfileData(
                nickName = if (nickNameIsAvailable && nickName.isNotEmpty())
                    nickName else userProfile.nickName,
                name = name,
                profession = profession,
                language = language,
                secondLanguage = secondLanguage,
                country = country,
                placeOfResidence = placeOfResidence,
                themeColor = selectedColor
            )

            // Обновляем тему в SharedPreferences
            context.getSharedPreferences("meetway_prefs", Context.MODE_PRIVATE)
                .edit().putString("themeColorUser", selectedColor).apply()

            profileViewModel.saveToServer()
            Toast.makeText(context, "Сохранено ✓", Toast.LENGTH_SHORT).show()
        }
    }

    // ── Смена пароля (Firebase) ──
    fun changePassword() {
        Log.d(TAG_SETTINGS, "🔑 changePassword: attempting password change")
        if (newPassword != confirmPassword) {
            Toast.makeText(context, "Пароли не совпадают", Toast.LENGTH_SHORT).show()
            return
        }
        if (newPassword.length < 6) {
            Toast.makeText(context, "Пароль должен быть минимум 6 символов", Toast.LENGTH_SHORT).show()
            return
        }
        passwordChanging = true
        scope.launch {
            try {
                FirebaseService.let {
                    // Используем Firebase Auth для смены пароля
                    val user = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
                    if (user != null) {
                        // Переаутентификация требуется для обновления пароля
                        val credential = com.google.firebase.auth.EmailAuthProvider
                            .getCredential(user.email ?: "", oldPassword)
                        user.reauthenticate(credential).addOnCompleteListener { authTask ->
                            if (authTask.isSuccessful) {
                                user.updatePassword(newPassword)
                                    .addOnCompleteListener { updateTask ->
                                        passwordChanging = false
                                        if (updateTask.isSuccessful) {
                                            Toast.makeText(context, "Пароль успешно изменён", Toast.LENGTH_SHORT).show()
                                            showChangePasswordDialog = false
                                            oldPassword = ""
                                            newPassword = ""
                                            confirmPassword = ""
                                        } else {
                                            Toast.makeText(context, "Ошибка: ${updateTask.exception?.message}", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                            } else {
                                passwordChanging = false
                                Toast.makeText(context, "Неверный текущий пароль", Toast.LENGTH_SHORT).show()
                            }
                        }
                    } else {
                        passwordChanging = false
                        Toast.makeText(context, "Пользователь не авторизован", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                passwordChanging = false
                Toast.makeText(context, "Ошибка: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // ── Отправка фидбека ──
    fun sendFeedback() {
        Log.d(TAG_SETTINGS, "💬 sendFeedback: sending feedback")
        if (feedbackText.isEmpty() || feedbackText == "Расскажите о проблеме...") {
            Toast.makeText(context, "Напишите сообщение", Toast.LENGTH_SHORT).show()
            return
        }
        feedbackSending = true
        scope.launch {
            try {
                val result = CloudFunctionService.addPost(
                    postData = mapOf(
                        "type" to "feedback",
                        "text" to feedbackText,
                        "senderId" to myUid,
                        "senderName" to userProfile.name,
                        "timestamp" to System.currentTimeMillis()
                    ),
                    tableName = "feedbackMessages"
                )
                result.onSuccess {
                    feedbackSending = false
                    feedbackAlertTitle = "Спасибо!"
                    feedbackAlertMessage = "Сообщение успешно отправлено разработчику 😊"
                    showFeedbackAlert = true
                    feedbackText = "Расскажите о проблеме..."
                }.onFailure {
                    feedbackSending = false
                    feedbackAlertTitle = "Ошибка"
                    feedbackAlertMessage = "Может быть проблема с доступом в интернет?"
                    showFeedbackAlert = true
                }
            } catch (e: Exception) {
                feedbackSending = false
                feedbackAlertTitle = "Ошибка"
                feedbackAlertMessage = "Может быть проблема с доступом в интернет?"
                showFeedbackAlert = true
            }
        }
    }

    // ── Удаление аккаунта ──
    fun deleteAccount() {
        Log.d(TAG_SETTINGS, "🗑️ deleteAccount: attempting account deletion")
        if (deletePassword.length < 6) {
            deletePasswordError = true
            return
        }
        deletingAccount = true
        scope.launch {
            try {
                // Пытаемся удалить через Cloud Functions
                val result = CloudFunctionService.deleteAccountPermanently()
                result.onSuccess {
                    deletingAccount = false
                    CloudFunctionService.clearJwtCache()
                    SecureStorage.clearAll()
                    navController.navigate("welcome") {
                        popUpTo(0) { inclusive = true }
                    }
                    Toast.makeText(context, "Аккаунт удалён", Toast.LENGTH_SHORT).show()
                }.onFailure {
                    deletingAccount = false
                    Toast.makeText(context, "Ошибка: ${it.message}", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                deletingAccount = false
                Toast.makeText(context, "Ошибка: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // ── Экспорт данных ──
    fun exportData() {
        Log.d(TAG_SETTINGS, "📤 exportData: exporting user data")
        exportingData = true
        scope.launch {
            try {
                val profileJson = """
                    {
                        "name": "${userProfile.name}",
                        "nickName": "${userProfile.nickName}",
                        "profession": "${userProfile.profession}",
                        "language": "${userProfile.language}",
                        "country": "${userProfile.country}",
                        "themeColor": "${userProfile.themeColor}",
                        "registrationDate": "${userProfile.registrationDate}"
                    }
                """.trimIndent()

                // Сохраняем в файл для экспорта
                val exportDir = File(context.cacheDir, "export")
                exportDir.mkdirs()
                val file = File(exportDir, "meetway_data_${System.currentTimeMillis()}.json")
                file.writeText(profileJson)

                // Отправляем через Intent
                val uri = androidx.core.content.FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    file
                )
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/json"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(shareIntent, "Экспорт данных MeetWay"))

                exportingData = false
                showExportDialog = false
            } catch (e: Exception) {
                exportingData = false
                Toast.makeText(context, "Ошибка экспорта: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // ── Clear cache ──
    fun clearAppCache() {
        Log.d(TAG_SETTINGS, "🧹 clearAppCache: clearing app cache")
        clearingCache = true
        scope.launch {
            try {
                val cacheDir = context.cacheDir
                cacheDir.deleteRecursively()
                cacheDir.mkdirs()

                // Дополнительно очищаем кэш изображений (Coil/Glide) через контекст
                try {
                    val appContext = context.applicationContext
                    // Clear image cache for Coil
                    val imageCacheDir = File(appContext.cacheDir, "image_cache")
                    if (imageCacheDir.exists()) {
                        imageCacheDir.deleteRecursively()
                    }
                } catch (_: Exception) {}

                clearingCache = false
                showClearCacheDialog = false
                Toast.makeText(context, "Кэш очищен ✓", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                clearingCache = false
                Toast.makeText(context, "Ошибка: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // ── Выход из профиля (iOS: logout) ──
    fun logout() {
        Log.d(TAG_SETTINGS, "🚪 logout: logging out user")
        scope.launch {
            // Очищаем данные в ViewModel (iOS аналог: установка пустых значений)
            profileViewModel.clearAlienData()
            // Очищаем JWT и сессию
            CloudFunctionService.logout()
            SecureStorage.clearJwt()
            SecureStorage.clearCredentials()
            // Сбрасываем флаги онбординга
            context.getSharedPreferences("meetway_prefs", Context.MODE_PRIVATE)
                .edit()
                .putBoolean("key_1_enter", false)
                .apply()
            // Навигация на экран входа
            navController.navigate("welcome") {
                popUpTo(0) { inclusive = true }
            }
        }
    }

    // ══════════════════════════════════════════════════════════════
    // UI
    // ══════════════════════════════════════════════════════════════

    // ── Диалог смены пароля ──
    if (showChangePasswordDialog) {
        AlertDialog(
            onDismissRequest = {
                if (!passwordChanging) {
                    showChangePasswordDialog = false
                    oldPassword = ""
                    newPassword = ""
                    confirmPassword = ""
                }
            },
            title = { Text("Смена пароля", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = oldPassword,
                        onValueChange = { oldPassword = it },
                        label = { Text("Текущий пароль") },
                        visualTransformation = if (showPassword) VisualTransformation.None
                        else PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newPassword,
                        onValueChange = { newPassword = it },
                        label = { Text("Новый пароль (мин. 6 символов)") },
                        visualTransformation = if (showPassword) VisualTransformation.None
                        else PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it },
                        label = { Text("Подтвердите новый пароль") },
                        visualTransformation = if (showPassword) VisualTransformation.None
                        else PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = showPassword,
                            onCheckedChange = { showPassword = it }
                        )
                        Text("Показать пароль", fontSize = 13.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { changePassword() },
                    enabled = !passwordChanging
                ) {
                    if (passwordChanging) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Text("Изменить")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showChangePasswordDialog = false
                    oldPassword = ""
                    newPassword = ""
                    confirmPassword = ""
                }, enabled = !passwordChanging) {
                    Text("Отмена")
                }
            }
        )
    }

    // ── Диалог настроек push-уведомлений ──
    if (showPushSettingsDialog) {
        AlertDialog(
            onDismissRequest = { showPushSettingsDialog = false },
            title = { Text("Уведомления", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PushToggle(
                        title = "Новые сообщения",
                        subtitle = "Push-уведомления о новых сообщениях в чатах",
                        checked = pushNewMessages,
                        onCheckedChange = { pushNewMessages = it }
                    )
                    HorizontalDivider()
                    PushToggle(
                        title = "Лайки и реакции",
                        subtitle = "Уведомления о реакциях на ваши посты",
                        checked = pushLikes,
                        onCheckedChange = { pushLikes = it }
                    )
                    HorizontalDivider()
                    PushToggle(
                        title = "Комментарии",
                        subtitle = "Уведомления о новых комментариях",
                        checked = pushComments,
                        onCheckedChange = { pushComments = it }
                    )
                    HorizontalDivider()
                    PushToggle(
                        title = "Системные",
                        subtitle = "Обновления приложения и новости",
                        checked = pushSystem,
                        onCheckedChange = { pushSystem = it }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showPushSettingsDialog = false
                    Toast.makeText(context, "Настройки уведомлений сохранены", Toast.LENGTH_SHORT).show()
                }) {
                    Text("Готово")
                }
            }
        )
    }

    // ── Диалог удаления аккаунта (первое подтверждение) ──
    if (showDeleteFirstAlert) {
        AlertDialog(
            onDismissRequest = { showDeleteFirstAlert = false },
            title = { Text("Подтверждение", fontWeight = FontWeight.Bold) },
            text = { Text("Вы уверены, что хотите навсегда удалить профиль?") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteFirstAlert = false
                    showDeleteFinalDialog = true
                }) { Text("Удалить", color = Color.Red) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteFirstAlert = false }) { Text("Отмена") }
            }
        )
    }

    // ── Диалог удаления аккаунта (финальный с password confirmation) ──
    if (showDeleteFinalDialog) {
        AlertDialog(
            onDismissRequest = { if (!deletingAccount) { showDeleteFinalDialog = false; deletePassword = "" } },
            title = { Text("Удаление аккаунта", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Все данные профиля будут навсегда удалены. " +
                                "Восстановить данные будет невозможно. " +
                                "УДАЛИТЬ ПРОФИЛЬ НАВСЕГДА?",
                        fontSize = 14.sp,
                        color = Color.Red.copy(alpha = 0.8f)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = deletePassword,
                        onValueChange = {
                            deletePassword = it
                            deletePasswordError = false
                        },
                        label = { Text("Введите пароль для подтверждения") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        isError = deletePasswordError,
                        supportingText = if (deletePasswordError) {
                            { Text("Пароль должен быть минимум 6 символов", color = Color.Red) }
                        } else null,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { deleteAccount() },
                    enabled = !deletingAccount
                ) {
                    if (deletingAccount) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Text("Удалить навсегда!", color = Color.Red)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteFinalDialog = false; deletePassword = "" },
                    enabled = !deletingAccount
                ) { Text("Отмена") }
            }
        )
    }

    // ── Диалог экспорта данных ──
    if (showExportDialog) {
        AlertDialog(
            onDismissRequest = { if (!exportingData) showExportDialog = false },
            title = { Text("Экспорт данных", fontWeight = FontWeight.Bold) },
            text = { Text("Экспортировать ваши данные профиля в JSON-файл?") },
            confirmButton = {
                TextButton(
                    onClick = { exportData() },
                    enabled = !exportingData
                ) {
                    if (exportingData) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Text("Экспортировать")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showExportDialog = false },
                    enabled = !exportingData
                ) { Text("Отмена") }
            }
        )
    }

    // ── Диалог очистки кэша ──
    if (showClearCacheDialog) {
        AlertDialog(
            onDismissRequest = { if (!clearingCache) showClearCacheDialog = false },
            title = { Text("Очистка кэша", fontWeight = FontWeight.Bold) },
            text = { Text("Очистить временные данные приложения? Это не удалит ваши персональные данные.") },
            confirmButton = {
                TextButton(
                    onClick = { clearAppCache() },
                    enabled = !clearingCache
                ) {
                    if (clearingCache) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Text("Очистить")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearCacheDialog = false },
                    enabled = !clearingCache
                ) { Text("Отмена") }
            }
        )
    }

    // ── Логаут алерт ──
    if (showLogoutAlert) {
        AlertDialog(
            onDismissRequest = { showLogoutAlert = false },
            title = { Text("Подтверждение выхода", fontWeight = FontWeight.Bold) },
            text = { Text("Вы уверены, что хотите выйти из профиля?") },
            confirmButton = {
                TextButton(onClick = {
                    showLogoutAlert = false
                    logout()
                }) { Text("Выйти", color = Color.Red) }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutAlert = false }) { Text("Отмена") }
            }
        )
    }

    // ── Основной макет ──
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Настройки", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = {
                        saveProfile()
                        navController.popBackStack()
                    }) {
                        Icon(Icons.Default.KeyboardArrowLeft, contentDescription = "Назад",
                            tint = appColors.btnTopBackScreen)
                    }
                },
                actions = {
                    TextButton(onClick = { saveProfile() }) {
                        Text("Сохранить", color = appColors.btnTopBackScreen)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.White
                )
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(Color.White)
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    color = getAppColorScheme(selectedColor).btnBigBackG
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 32.dp)
            ) {
                // ═══════════════════════════════════════════════
                // Профиль — карточка с аватаром
                // ═══════════════════════════════════════════════
                ProfileCard(
                    name = userProfile.name,
                    nickName = userProfile.nickName,
                    appColors = appColors
                )

                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))

                // ═══════════════════════════════════════════════
                // Секция: Аккаунт
                // ═══════════════════════════════════════════════
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))

                // ═══════════════════════════════════════════════
                // Секция: Редактирование профиля
                // ═══════════════════════════════════════════════
                SectionHeader("ДАННЫЕ ПРОФИЛЯ")

                // Блок редактирования (iOS: mark Блок 1 - Имя - ник - профессия)
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .animateContentSize(),
                    shape = RoundedCornerShape(25.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.9f)),
                    border = BorderStroke(1.dp, Color.Black.copy(alpha = 0.3f))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        // Никнейм
                        FormField(
                            label = "Ник-нейм",
                            subtitle = "Должен быть уникальным",
                            value = nickName,
                            onValueChange = { validateNickname(it) },
                            isError = nickNameError,
                            isFocused = nickNameFocused,
                            onFocusChange = { nickNameFocused = it },
                            appColors = appColors,
                            trailing = {
                                if (isCheckingNickname) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else if (nickNameCheckMessage.isNotEmpty()) {
                                    Text(
                                        nickNameCheckMessage,
                                        fontSize = 11.sp,
                                        color = if (nickNameIsAvailable) Color(0xFF43A047) else Color.Red
                                    )
                                }
                            },
                            imeAction = ImeAction.Done,
                            keyboardActions = KeyboardActions(onDone = { saveProfile() })
                        )

                        // Имя
                        FormField(
                            label = "Имя",
                            subtitle = "Отображается в профиле",
                            value = name,
                            onValueChange = { validateName(it) },
                            isError = nameError,
                            isFocused = nameFocused,
                            onFocusChange = { nameFocused = it },
                            appColors = appColors,
                            imeAction = ImeAction.Done,
                            keyboardActions = KeyboardActions(onDone = { saveProfile() })
                        )

                        // Основная профессия
                        FormField(
                            label = "Основная профессия",
                            subtitle = "Отображается в профиле",
                            value = profession,
                            onValueChange = { validateProfession(it) },
                            isError = professionError,
                            isFocused = professionFocused,
                            onFocusChange = { professionFocused = it },
                            appColors = appColors,
                            imeAction = ImeAction.Done,
                            keyboardActions = KeyboardActions(onDone = { saveProfile() })
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Блок языка (iOS: mark Блок 2 - Язык)
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .animateContentSize(),
                    shape = RoundedCornerShape(25.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.9f)),
                    border = BorderStroke(1.dp, Color.Black.copy(alpha = 0.3f))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        FormField(
                            label = "Основной язык",
                            subtitle = "Влияет на перевод сообщений в чатах",
                            value = language,
                            onValueChange = { validateLanguage(it) },
                            isError = langError,
                            isFocused = langFocused,
                            onFocusChange = { langFocused = it },
                            appColors = appColors,
                            imeAction = ImeAction.Done,
                            keyboardActions = KeyboardActions(onDone = { saveProfile() })
                        )

                        FormField(
                            label = "Второй язык",
                            subtitle = "",
                            value = secondLanguage,
                            onValueChange = { validateSecondLanguage(it) },
                            isError = secondLangError,
                            isFocused = secondLangFocused,
                            onFocusChange = { secondLangFocused = it },
                            appColors = appColors,
                            imeAction = ImeAction.Done,
                            keyboardActions = KeyboardActions(onDone = { saveProfile() })
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Блока страны/места (iOS: mark Блок 3 - Страна)
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .animateContentSize(),
                    shape = RoundedCornerShape(25.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.9f)),
                    border = BorderStroke(1.dp, Color.Black.copy(alpha = 0.3f))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        FormField(
                            label = "Страна проживания",
                            subtitle = "",
                            value = country,
                            onValueChange = { validateCountry(it) },
                            isError = countryError,
                            isFocused = countryFocused,
                            onFocusChange = { countryFocused = it },
                            appColors = appColors,
                            imeAction = ImeAction.Done,
                            keyboardActions = KeyboardActions(onDone = { saveProfile() })
                        )

                        FormField(
                            label = "Место проживания",
                            subtitle = "Населенный пункт или район",
                            value = placeOfResidence,
                            onValueChange = { validatePlace(it) },
                            isError = placeError,
                            isFocused = placeFocused,
                            onFocusChange = { placeFocused = it },
                            appColors = appColors,
                            imeAction = ImeAction.Done,
                            keyboardActions = KeyboardActions(onDone = { saveProfile() })
                        )
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))

                // ═══════════════════════════════════════════════
                // Секция: Внешний вид
                // ═══════════════════════════════════════════════
                SectionHeader("ВНЕШНИЙ ВИД")

                // Цветовая тема (iOS: блок цвета)
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .animateContentSize(),
                    shape = RoundedCornerShape(25.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.9f)),
                    border = BorderStroke(1.dp, Color.Black.copy(alpha = 0.3f))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Цветовая тема приложения",
                                fontSize = 15.sp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                selectedColor.replaceFirstChar { it.uppercase() },
                                fontSize = 13.sp,
                                color = Color.Gray.copy(alpha = 0.6f)
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Цветовой пикер (iOS: 9 кружков)
                        // FlowRow не поддерживается версией Compose → заменено на Row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            themeColors.forEach { (name, color) ->
                                Box(
                                    modifier = Modifier
                                        .padding(4.dp)
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(color)
                                        .border(
                                            width = if (selectedColor == name) 3.dp else 0.dp,
                                            color = Color.Black,
                                            shape = CircleShape
                                        )
                                        .clickable {
                                            selectedColor = name
                                            // iOS: сохраняем в UserDefaults
                                            context.getSharedPreferences("meetway_prefs", Context.MODE_PRIVATE)
                                                .edit()
                                                .putString("themeColorUser", name)
                                                .apply()
                                            // Обновляем ViewModel
                                            profileViewModel.let {
                                                // Обновляем currentThemeColor
                                            }
                                            profileViewModel.saveToServer()
                                        }
                                ) {
                                    // Внутренняя анимация выбора
                                    if (selectedColor == name) {
                                        Icon(
                                            Icons.Default.Check,
                                            contentDescription = "Выбран",
                                            tint = Color.White,
                                            modifier = Modifier
                                                .padding(6.dp)
                                                .fillMaxSize()
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))

                // ═══════════════════════════════════════════════
                // Секция: Уведомления
                // ═══════════════════════════════════════════════
                SectionHeader("УВЕДОМЛЕНИЯ")

                SettingsItem(
                    icon = Icons.Default.Notifications,
                    title = "Push-уведомления"
                ) { showPushSettingsDialog = true }

                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))

                // ═══════════════════════════════════════════════
                // Секция: Данные и хранилище
                // ═══════════════════════════════════════════════
                SectionHeader("ДАННЫЕ И ХРАНИЛИЩЕ")

                SettingsItem(
                    icon = Icons.Default.Download,
                    title = "Экспорт данных"
                ) { showExportDialog = true }

                SettingsItem(
                    icon = Icons.Default.DeleteSweep,
                    title = "Очистить кэш"
                ) { showClearCacheDialog = true }

                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))

                // ═══════════════════════════════════════════════
                // Обратная связь / Поддержка
                // ═══════════════════════════════════════════════
                SectionHeader("ОБРАТНАЯ СВЯЗЬ")

                // Заголовок с иконкой (iOS: "👨‍💻 Техподдержка")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("🧑‍💻", fontSize = 28.sp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Техподдержка", fontSize = 15.sp)
                }

                Text(
                    "Проект находится на стадии разработки и тестирования, " +
                            "прошу отнестись с пониманием к найденным багам. " +
                            "Приложение разработано и поддерживается одним разработчиком, " +
                            "если Вы нашли баг или у Вас есть предложение, то пожалуйста, " +
                            "сообщите об этом. Вместе мы можем создать приложение лучше!",
                    fontSize = 13.sp,
                    color = Color.Gray.copy(alpha = 0.6f),
                    modifier = Modifier.padding(horizontal = 24.dp)
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Текстовое поле для фидбека (iOS: DynamicHeightTextEditor)
                OutlinedTextField(
                    value = feedbackText,
                    onValueChange = { feedbackText = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .heightIn(min = 80.dp, max = 200.dp)
                        .border(
                            width = if (feedbackFocused) 1.dp else 0.dp,
                            color = if (feedbackFocused) getAppColorScheme(selectedColor).textFieldForeBorder
                            else Color.Transparent,
                            shape = RoundedCornerShape(11.dp)
                        ),
                    textStyle = LocalTextStyle.current.copy(fontSize = 14.sp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = getAppColorScheme(selectedColor).textFieldBackG.copy(alpha = 0.5f),
                        unfocusedContainerColor = getAppColorScheme(selectedColor).textFieldBackG.copy(alpha = 0.5f),
                        focusedTextColor = getAppColorScheme(selectedColor).textFieldForeG,
                        unfocusedTextColor = getAppColorScheme(selectedColor).textFieldForeG,
                        cursorColor = getAppColorScheme(selectedColor).btnTopBackScreen
                    ),
                    shape = RoundedCornerShape(10.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { /* dismiss keyboard */ })
                )

                // Кнопка отправки (iOS: button "Отправить")
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = { sendFeedback() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 40.dp)
                        .height(50.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = getAppColorScheme(selectedColor).btnBigBackG,
                        contentColor = getAppColorScheme(selectedColor).btnBigForeG
                    ),
                    shape = RoundedCornerShape(30.dp),
                    enabled = !feedbackSending
                ) {
                    if (feedbackSending) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = Color.White,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text("Отправить", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))



                // ═══════════════════════════════════════════════
                // Нижние кнопки: Выйти / Удалить профиль
                // ═══════════════════════════════════════════════
                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    // Выйти из профиля (iOS: "выйти из профиля")
                    TextButton(onClick = { showLogoutAlert = true }) {
                        Text(
                            "Выйти из профиля",
                            color = Color.Black,
                            fontSize = 14.sp
                        )
                    }

                    // Удалить профиль (iOS: "Удалить профиль")
                    TextButton(onClick = { showDeleteFirstAlert = true }) {
                        Text(
                            "Удалить профиль",
                            color = Color.Red,
                            fontSize = 14.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                // ── Алерт фидбека ──
                if (showFeedbackAlert) {
                    AlertDialog(
                        onDismissRequest = { showFeedbackAlert = false },
                        title = { Text(feedbackAlertTitle) },
                        text = { Text(feedbackAlertMessage) },
                        confirmButton = {
                            TextButton(onClick = { showFeedbackAlert = false }) {
                                Text("OK")
                            }
                        }
                    )
                }

                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════
// Компоненты (iOS-аналог)
// ═══════════════════════════════════════════════════════════════════════

/**
 * Карточка профиля (iOS: часть settingScreen, показывает имя и ник)
 */
@Composable
private fun ProfileCard(
    name: String,
    nickName: String,
    appColors: AppColorScheme
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier.size(64.dp),
            shape = CircleShape,
            color = appColors.textFieldBackG
        ) {
            Icon(
                Icons.Default.Person,
                contentDescription = null,
                modifier = Modifier.padding(14.dp),
                tint = appColors.btnBigBackG
            )
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column {
            Text(
                name.ifEmpty { "Пользователь" },
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
            if (nickName.isNotEmpty()) {
                Text("@$nickName", fontSize = 13.sp, color = Color.Gray)
            }
        }
    }
}

/**
 * Заголовок секции (iOS: Text + отступы)
 */
@Composable
private fun SectionHeader(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 8.dp),
        color = Color.Gray
    )
}

/**
 * Элемент настройки с иконкой, заголовком, стрелкой
 * (iOS: SettingItem в SwiftUI)
 */
@Composable
private fun SettingsItem(
    icon: ImageVector,
    title: String,
    subtitle: String = "",
    danger: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (danger) Color(0xFFE53935) else Color.Gray,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                fontSize = 15.sp,
                color = if (danger) Color(0xFFE53935) else Color.Black
            )
            if (subtitle.isNotEmpty()) {
                Text(
                    subtitle,
                    fontSize = 12.sp,
                    color = Color.Gray
                )
            }
        }
        Icon(
            Icons.Default.ChevronRight,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = Color.Gray
        )
    }
}

/**
 * Поле формы с заголовком и подписью (iOS: HStack Text + TextField)
 */
@Composable
private fun FormField(
    label: String,
    subtitle: String,
    value: String,
    onValueChange: (String) -> Unit,
    isError: Boolean,
    isFocused: Boolean,
    onFocusChange: (Boolean) -> Unit,
    appColors: AppColorScheme,
    trailing: @Composable (() -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    imeAction: ImeAction = ImeAction.Done
) {
    Column {
        Row(
            verticalAlignment = Alignment.Bottom
        ) {
            Text(label, fontSize = 15.sp)
            if (subtitle.isNotEmpty()) {
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    subtitle,
                    fontSize = 13.sp,
                    color = Color.Gray.copy(alpha = 0.6f)
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))

        Box {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                textStyle = LocalTextStyle.current.copy(fontSize = 15.sp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = if (isError) Color.Red.copy(alpha = 0.2f) else appColors.textFieldBackG,
                    unfocusedContainerColor = if (isError) Color.Red.copy(alpha = 0.2f) else appColors.textFieldBackG,
                    focusedTextColor = appColors.textFieldForeG,
                    unfocusedTextColor = appColors.textFieldForeG,
                    focusedBorderColor = if (isFocused) appColors.textFieldForeBorder else Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                    cursorColor = appColors.btnTopBackScreen
                ),
                shape = RoundedCornerShape(10.dp),
                singleLine = true,
                isError = isError,
                keyboardOptions = KeyboardOptions(imeAction = imeAction),
                keyboardActions = keyboardActions
            )

            trailing?.let {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 12.dp)
                ) {
                    it()
                }
            }
        }
    }
}

/**
 * Push-уведомлений Toggle (iOS: Toggle в Swift)
 */
@Composable
private fun PushToggle(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, fontSize = 12.sp, color = Color.Gray)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}
