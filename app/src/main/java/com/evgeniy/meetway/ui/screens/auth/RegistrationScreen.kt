package com.evgeniy.meetway.ui.screens.auth

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.evgeniy.meetway.data.model.UserAuth
import com.evgeniy.meetway.ui.theme.LocalAppColors
import com.evgeniy.meetway.viewmodel.AuthViewModel

/**
 * Экран регистрации — аналог iOS Registration.swift.
 *
 * iOS использует YandexLoginSDK + YandexDBManager.
 * Android использует Firebase Auth + свой бэкенд.
 * Логика валидации, алерты и UI идентичны iOS.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegistrationScreen(
    navController: NavController,
    authViewModel: AuthViewModel = viewModel()
) {
    val appColors = LocalAppColors.current
    val isLoading by authViewModel.isLoading.collectAsState()
    val isLoggedIn by authViewModel.isLoggedIn.collectAsState()
    val error by authViewModel.error.collectAsState()
    val context = LocalContext.current

    // Состояния как в iOS Registration
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var nickName by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    // iOS: checkRegistration (чекбокс политики)
    var checkPrivacy by remember { mutableStateOf(false) }

    // iOS: все алерты
    var showPrivacyAlert by remember { mutableStateOf(false) }
    var showPasswordAlert by remember { mutableStateOf(false) }
    var showNicknameAlert by remember { mutableStateOf(false) }
    var showNicknameTakenAlert by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    // Навигация после успешной регистрации (iOS: router.navigateTo(.FirstScrin))
    LaunchedEffect(isLoggedIn) {
        if (isLoggedIn) {
            navController.navigate("first_scrin") {
                popUpTo("welcome") { inclusive = true }
            }
        }
    }

    // ── UI ──────────────────────────────────────────────────────
    Box(modifier = Modifier.fillMaxSize().background(Color.White)) {
        // LoadingView (iOS: LoadingView().zIndex(100))
        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    color = appColors.btnBigBackG,
                    modifier = Modifier.size(48.dp)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp)
                .clickable {
                    // iOS: UIApplication.shared.sendAction(#selector(resignFirstResponder))
                    // На Android клавиатура скрывается системой при тапе вне поля
                }
        ) {
            // ── Header (iOS: headerView) ────────────────────────
            Text(
                "MeetWay",
                fontSize = 33.sp,
                fontWeight = FontWeight.Bold,
                color = Color.Black,
                modifier = Modifier.padding(top = 20.dp)
            )
            Text(
                "Создать новый аккаунт",
                color = appColors.textBlackForeAll,
                modifier = Modifier.padding(bottom = 24.dp)
            )

            // ── Поле Имя (iOS: nameField) ───────────────────────
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Имя") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = appColors.textFieldBackG,
                    unfocusedContainerColor = appColors.textFieldBackG,
                    focusedBorderColor = appColors.textFieldForeBorder,
                    unfocusedBorderColor = appColors.textFieldForeBorder,
                    focusedTextColor = appColors.textFieldForeG,
                    unfocusedTextColor = appColors.textFieldForeG
                )
            )
            Spacer(modifier = Modifier.height(12.dp))

            // ── Поле Никнейм (iOS: nickNameField) ───────────────
            OutlinedTextField(
                value = nickName,
                onValueChange = { nickName = it },
                label = { Text("Уникальный ник-нейм") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = appColors.textFieldBackG,
                    unfocusedContainerColor = appColors.textFieldBackG,
                    focusedBorderColor = appColors.textFieldForeBorder,
                    unfocusedBorderColor = appColors.textFieldForeBorder,
                    focusedTextColor = appColors.textFieldForeG,
                    unfocusedTextColor = appColors.textFieldForeG
                )
            )
            Spacer(modifier = Modifier.height(12.dp))

            // ── Поле Email (iOS: нет отдельного поля — юзается Яндекс) ───
            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text("Email") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = appColors.textFieldBackG,
                    unfocusedContainerColor = appColors.textFieldBackG,
                    focusedBorderColor = appColors.textFieldForeBorder,
                    unfocusedBorderColor = appColors.textFieldForeBorder,
                    focusedTextColor = appColors.textFieldForeG,
                    unfocusedTextColor = appColors.textFieldForeG
                )
            )
            Spacer(modifier = Modifier.height(12.dp))

            // ── Поле Пароль (iOS: нет — юзается Яндекс) ─────────
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Пароль") },
                singleLine = true,
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = appColors.textFieldBackG,
                    unfocusedContainerColor = appColors.textFieldBackG,
                    focusedBorderColor = appColors.textFieldForeBorder,
                    unfocusedBorderColor = appColors.textFieldForeBorder,
                    focusedTextColor = appColors.textFieldForeG,
                    unfocusedTextColor = appColors.textFieldForeG
                )
            )
            Spacer(modifier = Modifier.height(20.dp))

            // ── Чекбокс политики (iOS: policyCheckbox) ──────────
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Checkbox(
                    checked = checkPrivacy,
                    onCheckedChange = { checkPrivacy = it },
                    colors = CheckboxDefaults.colors(
                        checkedColor = appColors.btnBigBackG,
                        uncheckedColor = appColors.textFieldForeBorder
                    )
                )
                Text(
                    "Настоящим подтверждаю, что я ознакомлен(а) и согласен(а) с условиями политики конфиденциальности. Узнать больше.",
                    fontSize = 11.sp,
                    color = appColors.textBlackForeAll,
                    modifier = Modifier
                        .padding(top = 12.dp)
                        .clickable {
                            // iOS: UIApplication.shared.open(URL(string: "http://empretradingsupport.tilda.ws"))
                            val url = "http://empretradingsupport.tilda.ws"
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                            if (intent.resolveActivity(context.packageManager) != null) {
                                context.startActivity(intent)
                            }
                        }
                )
            }

            // ── Ошибка (iOS: алерты, Android: текст ошибки) ─────
            error?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // ── Кнопка регистрации (iOS: registerButton) ────────
            Button(
                onClick = {
                    // iOS: registerUser() — проверки
                    // iOS: if nickName.count < 3 → allertCountnickNameCharacters = true
                    if (nickName.length < 3) {
                        showNicknameAlert = true
                        return@Button
                    }
                    // iOS: if password.count < 6 → allertCountPasswordCharacters = true
                    if (password.length < 6) {
                        showPasswordAlert = true
                        return@Button
                    }
                    // iOS: if !checkRegistration → isRegistrAlert = true
                    if (!checkPrivacy) {
                        showPrivacyAlert = true
                        return@Button
                    }

                    // iOS: проверка уникальности ника через YandexDBManager.checkUniqueNickname
                    scope.launch {
                        val nicknameCheck = com.evgeniy.meetway.service.CloudFunctionService.checkNickname(nickName).getOrNull()
                        if (nicknameCheck == false) {
                            showNicknameTakenAlert = true
                            return@launch
                        }
                        authViewModel.register(
                            UserAuth(
                                name = name,
                                email = email,
                                password = password,
                                nickName = nickName
                            )
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = appColors.btnBigBackG,
                    contentColor = appColors.btnBigForeG
                )
            ) {
                Text(
                    "Зарегистрироваться",
                    modifier = Modifier.padding(vertical = 6.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // ── Кнопка Назад (iOS: toolbar Back) ────────────────
            OutlinedButton(
                onClick = { navController.popBackStack() },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = appColors.btnBigEmptyBack,
                    contentColor = appColors.btnBigEmptyFore
                )
            ) {
                Text(
                    "Назад",
                    modifier = Modifier.padding(vertical = 6.dp)
                )
            }
        }
    }

    // ── Алерты (iOS: .alert модификаторы) ──────────────────────

    // iOS: alert("Политика конфиденциальности", isPresented: $isRegistrAlert)
    if (showPrivacyAlert) {
        AlertDialog(
            onDismissRequest = { showPrivacyAlert = false },
            title = { Text("Политика конфиденциальности") },
            text = { Text("Необходимо согласие с политикой конфиденциальности") },
            confirmButton = {
                TextButton(onClick = { showPrivacyAlert = false }) { Text("OK") }
            }
        )
    }

    // iOS: alert("Пароль", isPresented: $allertCountPasswordCharacters)
    if (showPasswordAlert) {
        AlertDialog(
            onDismissRequest = { showPasswordAlert = false },
            title = { Text("Пароль") },
            text = { Text("Пароль должен быть более 6 символов") },
            confirmButton = {
                TextButton(onClick = { showPasswordAlert = false }) { Text("OK") }
            }
        )
    }

    // iOS: alert("Никнейм", isPresented: $allertCountnickNameCharacters)
    if (showNicknameAlert) {
        AlertDialog(
            onDismissRequest = { showNicknameAlert = false },
            title = { Text("Никнейм") },
            text = { Text("Никнейм должен быть более 3 символов") },
            confirmButton = {
                TextButton(onClick = { showNicknameAlert = false }) { Text("OK") }
            }
        )
    }

    // iOS: alert("Никнейм: '\(nickName)' занят 🥲", isPresented: $allertNickFree)
    if (showNicknameTakenAlert) {
        AlertDialog(
            onDismissRequest = { showNicknameTakenAlert = false },
            title = { Text("Никнейм: '$nickName' занят 🥲") },
            text = { Text("Придумайте другой Никнейм") },
            confirmButton = {
                TextButton(onClick = {
                    showNicknameTakenAlert = false
                    nickName = ""
                }) { Text("OK") }
            }
        )
    }
}
