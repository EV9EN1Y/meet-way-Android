package com.evgeniy.meetway.ui.screens.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.evgeniy.meetway.service.YandexAuthService
import com.evgeniy.meetway.ui.theme.LocalAppColors
import com.evgeniy.meetway.viewmodel.AuthViewModel

/**
 * Экран "Добро пожаловать" — ПОЛНЫЙ аналог iOS Welcome.swift.
 *
 * iOS аналог:
 * ─────────────────────────────────────────────────────────────────────
 * struct Welcome: View {
 *     @EnvironmentObject var viewModel: ViewModel
 *     @State private var isLoaded: Bool = false        // → isLoading
 *     @State private var isRegisterAccount: Bool = false // → showNotRegisteredAlert
 *
 *     // Button "Войти" → YandexDBManager.shared.loginWithYandex {
 *     //     if success → viewModel.seett(yandexId) → router.navigateTo(.FirstScrin)
 *     //     if error == "USER_NOT_REGISTERED" → isRegisterAccount = true
 *     // }
 *     // Button "Зарегистрироваться" → router.navigateTo(.Registration)
 *     // LoadingView() when isLoaded
 *     // Alert "Ошибка входа" / "Аккаунт не зарегистрирован"
 * }
 *
 * Android: Yandex OAuth через Chrome Custom Tabs + AuthRedirectActivity.
 * ─────────────────────────────────────────────────────────────────────
 * Flow:
 * 1. startLogin() → Custom Tab → пользователь логинится в Яндексе
 * 2. Redirect → AuthRedirectActivity → обмен токена на JWT
 * 3. AuthViewModel.handleYandexLogin(jwt) → isLoggedIn = true
 * 4. LaunchedEffect(isLoggedIn) → навигация на FirstScrin
 */
@Composable
fun WelcomeScreen(
    navController: NavController,
    authViewModel: AuthViewModel = viewModel()
) {
    val appColors = LocalAppColors.current
    val context = LocalContext.current
    val isLoading by authViewModel.isLoading.collectAsState()
    val isLoggedIn by authViewModel.isLoggedIn.collectAsState()
    val authError by authViewModel.error.collectAsState()

    // iOS: isRegisterAccount — алерт "Аккаунт не зарегистрирован"
    var showNotRegisteredAlert by remember { mutableStateOf(false) }

    // iOS: LaunchedEffect — авто-переход при успешном входе
    // iOS: viewModel.seett() → router.navigateTo(.FirstScrin)
    LaunchedEffect(isLoggedIn) {
        if (isLoggedIn) {
            navController.navigate("first_scrin") {
                popUpTo("welcome") { inclusive = true }
            }
        }
    }

    // iOS: обработка ошибок — USER_NOT_REGISTERED
    LaunchedEffect(authError) {
        authError?.let { errorMsg ->
            if (errorMsg.contains("USER_NOT_REGISTERED", ignoreCase = true) ||
                errorMsg.contains("NOT_REGISTERED", ignoreCase = true)
            ) {
                // iOS: isRegisterAccount = true → показываем алерт
                showNotRegisteredAlert = true
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.White)) {
        // iOS: LoadingView().zIndex(1000) when isLoaded == true
        if (isLoading) {
            Box(
                modifier = Modifier.fillMaxSize().zIndex(1000f),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    color = appColors.btnBigBackG,
                    modifier = Modifier.size(48.dp)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // iOS: Text("Добро пожаловать") с foregroundColor(viewModel.funcColorTheme().textBlackForeAll)
            Text(
                "Добро пожаловать",
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                color = appColors.textBlackForeAll,
                modifier = Modifier.padding(bottom = 40.dp)
            )

            // iOS: Button("Войти") → YandexDBManager.shared.loginWithYandex { ... }
            // Android: YandexAuthService.startLogin(context) → Chrome Custom Tabs
            Button(
                onClick = {
                    YandexAuthService.startLogin(context)
                    // iOS: isLoaded = true (перед началом загрузки)
                    // Android: AuthViewModel сам управляет isLoading
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = appColors.btnBigBackG,
                    contentColor = appColors.btnBigForeG
                )
            ) {
                Text("Войти", modifier = Modifier.padding(vertical = 6.dp))
            }

            Spacer(modifier = Modifier.height(8.dp))

            // iOS: Button("Зарегистрироваться") → router.navigateTo(.Registration)
            Button(
                onClick = { navController.navigate("registration") },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp)
                    .border(1.dp, appColors.btnBigEmptyBorder, RoundedCornerShape(10.dp)),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = appColors.btnBigEmptyBack,
                    contentColor = appColors.btnBigEmptyFore
                )
            ) {
                Text("Зарегистрироваться", modifier = Modifier.padding(vertical = 6.dp))
            }
        }
    }

    // iOS: .alert("Ошибка входа", isPresented: $isRegisterAccount) { ... }
    // iOS alert message: "Аккаунт не зарегистрирован. Пожалуйста, пройдите регистрацию"
    if (showNotRegisteredAlert) {
        AlertDialog(
            onDismissRequest = {
                showNotRegisteredAlert = false
                authViewModel.logout() // очищаем ошибочное состояние
            },
            title = { Text("Ошибка входа") },
            text = { Text("Аккаунт не зарегистрирован. Пожалуйста, пройдите регистрацию") },
            confirmButton = {
                TextButton(onClick = {
                    showNotRegisteredAlert = false
                    authViewModel.logout()
                }) {
                    Text("OK")
                }
            }
        )
    }
}
