package com.evgeniy.meetway.ui.screens.auth

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.evgeniy.meetway.service.YandexAuthService
import com.evgeniy.meetway.ui.theme.LocalAppColors
import com.evgeniy.meetway.viewmodel.AuthViewModel

/**
 * EnterAccountScreen — аналог iOS EnterAcaunt.swift
 *
 * Отличия от iOS:
 * - Яндекс OAuth (основной вход, email/password закомментированы в iOS)
 * - Back button с иконкой chevron + "Назад"
 * - NavigationLink -> RecoverPassword
 * - Alert при ошибке
 * - Кнопка с анимацией (AuthButtonStyle)
 * - Управление клавиатурой через FocusState
 *
 * Android: сохраняем email/password поля (используются),
 * + добавляем Яндекс OAuth, loading overlay, error alerts.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnterAccountScreen(
    navController: NavController,
    email: String = "",
    password: String = "",
    authViewModel: AuthViewModel = viewModel()
) {
    val context = LocalContext.current
    val appColors = LocalAppColors.current
    val focusManager = LocalFocusManager.current

    // --- States (iOS: @State) ---
    var emailState by remember { mutableStateOf(email) }
    var passwordState by remember { mutableStateOf(password) }
    var showPassword by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var isFailed by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf("") }
    var loginAttempted by remember { mutableStateOf(false) }
    val emailFocusRequester = remember { FocusRequester() }
    val passwordFocusRequester = remember { FocusRequester() }

    // iOS: Обработка показа алертов
    val showErrorAlert = remember { mutableStateOf(false) }
    val alertMessage = remember { mutableStateOf("") }

    // iOS: после loginWithYandex -> yandexId сохраняется в UserDefaults("myID")
    val pref = context.getSharedPreferences("meetway_prefs", 0)

    // iOS: ViewModel обработка логина
    val isLoggedIn by authViewModel.isLoggedIn.collectAsState()
    val vmError by authViewModel.error.collectAsState()

    // iOS: после успешного логина -> navigateTo(.FirstScrin)
    LaunchedEffect(isLoggedIn) {
        if (isLoggedIn) {
            navController.navigate("first_scrin") {
                popUpTo("welcome") { inclusive = true }
            }
        }
    }

    // iOS: отображаем ошибку если логин не удался
    LaunchedEffect(vmError) {
        if (vmError != null) {
            errorMessage = vmError ?: "Ошибка входа"
            isFailed = true
            isLoading = false
        }
    }

    // iOS: Handle Yandex OAuth return
    LaunchedEffect(Unit) {
        val yandexId = pref.getString("myID", null)
        if (yandexId != null && loginAttempted) {
            pref.edit().remove("myID").apply()
            isLoading = false
            // iOS: YandexDBManager.shared.loginWithYandex уже завершился
            // Пользователь авторизован - переходим на главный экран
            if (yandexId.isNotEmpty()) {
                navController.navigate("first_scrin") {
                    popUpTo("welcome") { inclusive = true }
                }
            }
        }
    }

    // iOS: Focus на email поле при появлении
    LaunchedEffect(Unit) {
        emailFocusRequester.requestFocus()
    }

    // --- UI (iOS: SwiftUI body) ---
    Box(modifier = Modifier.fillMaxSize().background(Color.White)) {
        // iOS: LoadingView
        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = appColors.btnBigBackG, modifier = Modifier.size(48.dp))
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
        ) {
            // --- Back button (iOS: toolbar c chevron.left + "Назад") ---
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { navController.popBackStack() }) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Назад",
                        tint = appColors.btnTopBackScreen
                    )
                }
                Text(
                    "Назад",
                    color = appColors.btnTopBackScreen,
                    fontSize = 16.sp
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            // iOS: Text("Вход")
            Text(
                "Вход",
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                color = appColors.textBlackForeAll,
                modifier = Modifier.padding(bottom = 24.dp)
            )

            // --- Yandex login (iOS: ГЛАВНАЯ кнопка входа) ---
            OutlinedButton(
                onClick = {
                    isLoading = true
                    loginAttempted = true
                    YandexAuthService.startLogin(context)
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = appColors.btnBigEmptyBack,
                    contentColor = appColors.btnBigEmptyFore
                )
            ) {
                Icon(Icons.Default.Login, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Войти через Яндекс", modifier = Modifier.padding(vertical = 6.dp))
            }

            Spacer(modifier = Modifier.height(12.dp))

            // --- "или" разделитель ---
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                HorizontalDivider(modifier = Modifier.weight(1f))
                Text("или", modifier = Modifier.padding(horizontal = 16.dp), color = Color.Gray, fontSize = 14.sp)
                HorizontalDivider(modifier = Modifier.weight(1f))
            }

            Spacer(modifier = Modifier.height(12.dp))

            // --- Email field ---
            OutlinedTextField(
                value = emailState,
                onValueChange = { emailState = it.replace(" ", "") },
                label = { Text("Email") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().focusRequester(emailFocusRequester),
                shape = RoundedCornerShape(10.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { passwordFocusRequester.requestFocus() }),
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

            // --- Password field ---
            OutlinedTextField(
                value = passwordState,
                onValueChange = { passwordState = it.replace(" ", "") },
                label = { Text("Пароль") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().focusRequester(passwordFocusRequester),
                shape = RoundedCornerShape(10.dp),
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(
                            imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = if (showPassword) "Скрыть пароль" else "Показать пароль",
                            tint = appColors.textBlackForeAll
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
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

            // --- Login button (email/password) ---
            Button(
                onClick = {
                    isLoading = true
                    isFailed = false
                    errorMessage = ""
                    loginAttempted = true
                    focusManager.clearFocus()
                    authViewModel.loginWithEmail(emailState, passwordState)
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = appColors.btnBigBackG)
            ) {
                Icon(Icons.Default.Login, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Войти", modifier = Modifier.padding(vertical = 6.dp))
            }

            Spacer(modifier = Modifier.height(12.dp))

            // --- Forgot password ---
            TextButton(
                onClick = { navController.navigate("recover_password") },
                colors = ButtonDefaults.textButtonColors(contentColor = appColors.textBlackForeAll)
            ) {
                Text("Забыли пароль?")
            }
        }

        // iOS: Alert ошибки
        if (isFailed && errorMessage.isNotEmpty()) {
            AlertDialog(
                onDismissRequest = { isFailed = false },
                title = { Text("Ошибка входа") },
                text = { Text(errorMessage) },
                confirmButton = {
                    TextButton(onClick = { isFailed = false }) { Text("OK") }
                }
            )
        }
    }
}
