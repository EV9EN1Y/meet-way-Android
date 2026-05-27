package com.evgeniy.meetway.ui.screens.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.evgeniy.meetway.service.FirebaseService
import com.evgeniy.meetway.ui.theme.LocalAppColors
import kotlinx.coroutines.launch

/**
 * Экран восстановления пароля — ПОЛНЫЙ аналог iOS RecoverPassword.swift.
 *
 * iOS аналог:
 * ─────────────────────────────────────────────────────────────────────
 * struct RecoverPassword: View {
 *     @EnvironmentObject var viewModel: ViewModel
 *     @State var email: String = ""
 *     @State private var showAlert: Bool = false
 *     @State private var alertMessage: String = ""
 *     @FocusState private var EmailFocused: Bool
 *     let fireMan = FireBaseManager()
 *
 *     var body: some View {
 *         // Text("UJOIN")
 *         // TextField("Email", text: $viewModel.mailRegistration) с onChange
 *         // Button("Отправить запрос") → fireMan.resetPassword(email) { success in ... }
 *         // Alert с результатом
 *         // Toolbar back button → router.navigateBack()
 *     }
 * }
 * ─────────────────────────────────────────────────────────────────────
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecoverPasswordScreen(
    navController: NavController
) {
    val appColors = LocalAppColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current

    // iOS: @State var email: String = ""
    var email by remember { mutableStateOf("") }
    var showAlert by remember { mutableStateOf(false) }
    var alertMessage by remember { mutableStateOf("") }
    var emailFocused by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .clickable {
                // iOS: UIApplication.shared.sendAction(#selector(resignFirstResponder))
                keyboardController?.hide()
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp)
                .padding(top = 60.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // iOS: Text("UJOIN") с padding(.bottom, 300)
            Text(
                "UJOIN",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = appColors.textBlackForeAll,
                modifier = Modifier.padding(bottom = 100.dp)
            )

            // iOS: Text("Восстановление пароля")
            Text(
                "Восстановление пароля",
                fontSize = 20.sp,
                color = appColors.textBlackForeAll,
                modifier = Modifier.padding(bottom = 24.dp)
            )

            // iOS: TextField("Email", text: $viewModel.mailRegistration)
            OutlinedTextField(
                value = email,
                onValueChange = { newValue ->
                    // iOS: .onChange(of: viewModel.mailRegistration) { newValue in
                    //     viewModel.mailRegistration = newValue.replacingOccurrences(of: " ", with: "") }
                    email = newValue.replace(" ", "")
                },
                label = { Text("Email") },
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { emailFocused = it.isFocused }
                    .padding(vertical = 4.dp),
                shape = RoundedCornerShape(10.dp),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Email,
                    imeAction = ImeAction.Done
                ),
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = if (emailFocused) appColors.textFieldForeBorder else Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                    focusedContainerColor = appColors.textFieldBackG,
                    unfocusedContainerColor = appColors.textFieldBackG,
                    focusedTextColor = appColors.textFieldForeG,
                    unfocusedTextColor = appColors.textFieldForeG
                )
            )

            Spacer(modifier = Modifier.height(16.dp))

            // iOS: Button("Отправить запрос") → fireMan.resetPassword(email) { ... }
            Button(
                onClick = {
                    keyboardController?.hide()
                    scope.launch {
                        // iOS: fireMan.resetPassword(email: viewModel.mailRegistration) { success in
                        //     if success { alertMessage = "Инструкция..." } else { alertMessage = "Неправильно..." }
                        // }
                        val result = FirebaseService.resetPassword(email)
                        result.onSuccess {
                            alertMessage = "Инструкция по восстановлению пароля отправлена на $email."
                            showAlert = true
                        }.onFailure {
                            alertMessage = "Неправильно указан формат электронной почты"
                            showAlert = true
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = appColors.btnBigBackG,
                    contentColor = appColors.btnBigForeG
                )
            ) {
                Text("Отправить запрос", modifier = Modifier.padding(vertical = 6.dp))
            }
        }
    }

    // iOS: .alert(isPresented: $showAlert) → Alert(title:, message:, dismissButton:)
    if (showAlert) {
        AlertDialog(
            onDismissRequest = { showAlert = false },
            title = { Text("Уведомление") },
            text = { Text(alertMessage) },
            confirmButton = {
                TextButton(onClick = {
                    showAlert = false
                    // iOS: if alertMessage.contains("отправлена") → router.navigateTo(.EnterAccount)
                    if (alertMessage.contains("отправлена")) {
                        navController.navigate("enter_account?email=$email&password=") {
                            popUpTo("recover_password") { inclusive = true }
                        }
                    }
                }) {
                    Text("OK")
                }
            }
        )
    }
}
