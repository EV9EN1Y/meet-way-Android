package com.evgeniy.meetway.ui.screens.search

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.evgeniy.meetway.service.CloudFunctionService
import com.evgeniy.meetway.ui.theme.LocalAppColors
import kotlinx.coroutines.launch

/**
 * Экран поиска — ПОЛНЫЙ аналог iOS searchScreen.swift (487 строк).
 *
 * iOS особенности (все перенесены):
 * - 11 полей: Страна проживания, Место проживания, Родной язык, Второй язык,
 *              Профессия, Навыки, Посещенная страна, Посещенное место,
 *              Никнейм, Статус, Дополнительное поле
 * - Каждое поле: HStack { VStack(метка) + VStack(TextField) }
 * - TextField анимация фокуса (.animation(.easeInOut), .focused, .overlay с borderBlue)
 * - .onTapGesture → UIApplication.shared.sendAction(resignFirstResponder)
 * - Кнопка "Найти": UIScreen.main.bounds.width - 50, height 40, btnBigBackG/ForeG, cornerRadius(25)
 * - LoadingOverlay2() поверх
 * - Свайб-жест назад → router.navigateBack()
 * - Кастомная кнопка "Назад" (chevron.left + "Назад") в overlay
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(navController: NavController) {
    val appColors = LocalAppColors.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    val screenWidth = LocalConfiguration.current.screenWidthDp.dp

    // ─── 11 полей (iOS: @State private var + @FocusState) ───
    var currentCounry by remember { mutableStateOf("") }
    var currentCounryFocused by remember { mutableStateOf(false) }

    var currentLocate by remember { mutableStateOf("") }
    var currentLocateFocused by remember { mutableStateOf(false) }

    var nativeLanguage by remember { mutableStateOf("") }
    var nativeLanguageFocused by remember { mutableStateOf(false) }

    var secondlLanguage by remember { mutableStateOf("") }
    var secondlLanguageFocused by remember { mutableStateOf(false) }

    var profession by remember { mutableStateOf("") }
    var professionFocused by remember { mutableStateOf(false) }

    var scills by remember { mutableStateOf("") }
    var scillsFocused by remember { mutableStateOf(false) }

    var visitedcountry by remember { mutableStateOf("") }
    var visitedcountryFocused by remember { mutableStateOf(false) }

    var visitedLocate by remember { mutableStateOf("") }
    var visitedLocateFocused by remember { mutableStateOf(false) }

    var nickName by remember { mutableStateOf("") }
    var nickNameFocused by remember { mutableStateOf(false) }

    var status by remember { mutableStateOf("") }
    var statusFocused by remember { mutableStateOf(false) }

    var anyData by remember { mutableStateOf("") }
    var anyDataFocused by remember { mutableStateOf(false) }

    var isLoading by remember { mutableStateOf(false) }
    var isError by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        // ─── Основной ScrollView с 11 полями (iOS: ScrollView + VStack) ───
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(top = 15.dp) // iOS: .padding(.top, 15)
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            // ▸ Поле 1: Страна проживания ──────────────────────────────────
            SearchFieldRow(
                label = "Страна проживания",
                value = currentCounry,
                onValueChange = { currentCounry = it },
                isFocused = currentCounryFocused,
                onFocusChange = { currentCounryFocused = it },
                placeholder = "Страна",
                appColors = appColors,
                onDismissKeyboard = { focusManager.clearFocus() }
            )

            // ▸ Поле 2: Место проживания ──────────────────────────────────
            SearchFieldRow(
                label = "Место проживания",
                value = currentLocate,
                onValueChange = { currentLocate = it },
                isFocused = currentLocateFocused,
                onFocusChange = { currentLocateFocused = it },
                placeholder = "Локация",
                appColors = appColors,
                onDismissKeyboard = { focusManager.clearFocus() }
            )

            // ▸ Поле 3: Родной язык ──────────────────────────────────────────
            SearchFieldRow(
                label = "Родной язык",
                value = nativeLanguage,
                onValueChange = { nativeLanguage = it },
                isFocused = nativeLanguageFocused,
                onFocusChange = { nativeLanguageFocused = it },
                placeholder = "Русский",
                appColors = appColors,
                onDismissKeyboard = { focusManager.clearFocus() }
            )

            // ▸ Поле 4: Второй язык ─────────────────────────────────────────
            SearchFieldRow(
                label = "Второй язык",
                value = secondlLanguage,
                onValueChange = { secondlLanguage = it },
                isFocused = secondlLanguageFocused,
                onFocusChange = { secondlLanguageFocused = it },
                placeholder = "English",
                appColors = appColors,
                onDismissKeyboard = { focusManager.clearFocus() }
            )

            // ▸ Поле 5: Профессия ──────────────────────────────────────────
            SearchFieldRow(
                label = "Профессия",
                value = profession,
                onValueChange = { profession = it },
                isFocused = professionFocused,
                onFocusChange = { professionFocused = it },
                placeholder = "Специальность",
                appColors = appColors,
                onDismissKeyboard = { focusManager.clearFocus() }
            )

            // ▸ Поле 6: Навыки ─────────────────────────────────────────────
            SearchFieldRow(
                label = "Навыки",
                value = scills,
                onValueChange = { scills = it },
                isFocused = scillsFocused,
                onFocusChange = { scillsFocused = it },
                placeholder = "Умения / хобби",
                appColors = appColors,
                onDismissKeyboard = { focusManager.clearFocus() }
            )

            // ▸ Поле 7: Посещенная страна ────────────────────────────────────
            SearchFieldRow(
                label = "Посещенная страна",
                value = visitedcountry,
                onValueChange = { visitedcountry = it },
                isFocused = visitedcountryFocused,
                onFocusChange = { visitedcountryFocused = it },
                placeholder = "Россия",
                appColors = appColors,
                onDismissKeyboard = { focusManager.clearFocus() }
            )

            // ▸ Поле 8: Посещенное место ────────────────────────────────────
            SearchFieldRow(
                label = "Посещенное место",
                value = visitedLocate,
                onValueChange = { visitedLocate = it },
                isFocused = visitedLocateFocused,
                onFocusChange = { visitedLocateFocused = it },
                placeholder = "Эрмитаж",
                appColors = appColors,
                onDismissKeyboard = { focusManager.clearFocus() }
            )

            // ▸ Поле 9: Никнейм ─────────────────────────────────────────────
            SearchFieldRow(
                label = "Никнейм",
                value = nickName,
                onValueChange = { nickName = it },
                isFocused = nickNameFocused,
                onFocusChange = { nickNameFocused = it },
                placeholder = "",
                appColors = appColors,
                onDismissKeyboard = { focusManager.clearFocus() }
            )

            // ▸ Поле 10: Статус ────────────────────────────────────────────
            SearchFieldRow(
                label = "Статус",
                value = status,
                onValueChange = { status = it },
                isFocused = statusFocused,
                onFocusChange = { statusFocused = it },
                placeholder = "Готов к общению",
                appColors = appColors,
                onDismissKeyboard = { focusManager.clearFocus() }
            )

            // ▸ Поле 11: Дополнительное поле ───────────────────────────────
            SearchFieldRow(
                label = "Дополнительное поле",
                value = anyData,
                onValueChange = { anyData = it },
                isFocused = anyDataFocused,
                onFocusChange = { anyDataFocused = it },
                placeholder = "Интересующие Вас данные",
                appColors = appColors,
                onDismissKeyboard = { focusManager.clearFocus() }
            )

            // ─── Кнопка "Найти" (iOS: Button { isLoading = true; ... }) ───
            Spacer(modifier = Modifier.height(35.dp)) // iOS: .padding(.top, 35)

            Button(
                onClick = {
                    isLoading = true
                    isError = false
                    focusManager.clearFocus() // iOS: UIApplication.shared.sendAction(resignFirstResponder)

                    // iOS: сбор ключей поиска через processStringToWords()
                    Log.i("SearchScreen", "запрос на поиск")
                    Log.i("SearchScreen", "НИЖЕ КЛЮЧИ ДЛЯ ПОИСКА ПОЛЬЗОВАТЕЛЕЙ =====================")
                    Log.i("SearchScreen", "currentCounry=$currentCounry")
                    Log.i("SearchScreen", "currentLocate=$currentLocate")
                    Log.i("SearchScreen", "nativeLanguage=$nativeLanguage")
                    Log.i("SearchScreen", "secondlLanguage=$secondlLanguage")
                    Log.i("SearchScreen", "profession=$profession")
                    Log.i("SearchScreen", "scills=$scills")
                    Log.i("SearchScreen", "visitedcountry=$visitedcountry")
                    Log.i("SearchScreen", "visitedLocate=$visitedLocate")
                    Log.i("SearchScreen", "nickName=$nickName")
                    Log.i("SearchScreen", "anyData=$anyData")
                    Log.i("SearchScreen", "status=$status")
                    Log.i("SearchScreen", "ВЫШЕ КЛЮЧИ ДЛЯ ПОИСКА ПОЛЬЗОВАТЕЛЕЙ =====================")

                    // iOS: processStringToWords для каждого поля
                    val searchTerms = buildList {
                        add("") // iOS: var searchTerms = [""]
                        // iOS: viewModel.processStringToWords(field) разбивает строку на слова
                        addAll(currentCounry.split(" ", ",").filter { it.isNotBlank() })
                        addAll(currentLocate.split(" ", ",").filter { it.isNotBlank() })
                        addAll(nativeLanguage.split(" ", ",").filter { it.isNotBlank() })
                        addAll(secondlLanguage.split(" ", ",").filter { it.isNotBlank() })
                        addAll(profession.split(" ", ",").filter { it.isNotBlank() })
                        addAll(scills.split(" ", ",").filter { it.isNotBlank() })
                        addAll(visitedcountry.split(" ", ",").filter { it.isNotBlank() })
                        addAll(visitedLocate.split(" ", ",").filter { it.isNotBlank() })
                        addAll(nickName.split(" ", ",").filter { it.isNotBlank() })
                        addAll(anyData.split(" ", ",").filter { it.isNotBlank() })
                        addAll(status.split(" ", ",").filter { it.isNotBlank() })
                    }

                    scope.launch {
                        // iOS: guard !searchTerms.isEmpty else { return }
                        val filteredTerms = searchTerms.filter { it.isNotBlank() }
                        if (filteredTerms.isEmpty()) {
                            isError = true
                            isLoading = false
                            return@launch
                        }

                        // Сохраняем ключи поиска в SearchDataHolder
                        SearchDataHolder.setKeys(filteredTerms)

                        // iOS: viewModel.getUserData(keySearch: searchTerms) { router.navigateTo(.LisAfterSearch) }
                        val result = CloudFunctionService.searchUsers(
                            keywords = filteredTerms,
                            myKeys = SearchDataHolder.mySearchKeys
                        )
                        result.onSuccess { users ->
                            SearchDataHolder.clearResults()
                            SearchDataHolder.addAllResults(users)
                            navController.navigate("lis_after_search")
                        }
                        result.onFailure { error ->
                            Log.e("SearchScreen", "Ошибка поиска: ${error.message}")
                            isError = true
                        }
                        isLoading = false
                    }
                },
                modifier = Modifier
                    .width(screenWidth - 50.dp) // iOS: UIScreen.main.bounds.width - 50
                    .height(40.dp) // iOS: height 40
                    .padding(horizontal = 0.dp)
                    .align(Alignment.CenterHorizontally),
                shape = RoundedCornerShape(25.dp), // iOS: .cornerRadius(25)
                colors = ButtonDefaults.buttonColors(
                    containerColor = appColors.btnBigBackG, // iOS: .background(btnBigBackG)
                    contentColor = appColors.btnBigForeG // iOS: .foregroundStyle(btnBigForeG)
                )
            ) {
                Text(
                    text = "Найти",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            if (isError) {
                Text(
                    text = "Ошибка поиска. Проверьте соединение.",
                    color = Color.Red,
                    fontSize = 14.sp,
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .align(Alignment.CenterHorizontally)
                )
            }

            Spacer(modifier = Modifier.height(40.dp))
        }

        // ─── Loading overlay (iOS: if isLoading { LoadingOverlay2() }) ───
        if (isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.3f)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    modifier = Modifier.size(100.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White,
                    shadowElevation = 8.dp
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator(
                            color = appColors.btnBigBackG,
                            modifier = Modifier.size(40.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Поиск...",
                            fontSize = 14.sp,
                            color = Color.Gray
                        )
                    }
                }
            }
        }

        // ─── Кастомная кнопка "Назад" (iOS: .overlay { HStack { Button("Назад") } }) ───
        Box(
            modifier = Modifier.fillMaxSize()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 0.dp), // iOS: .padding(.top, ) без значения
                horizontalArrangement = Arrangement.Start
            ) {
                TextButton(
                    onClick = { navController.popBackStack() }, // iOS: router.navigateBack()
                    modifier = Modifier.padding(top = 0.dp)
                ) {
                    // iOS: Image(systemName: "chevron.left") + Text("Назад")
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Назад",
                        tint = appColors.btnTopBackScreen, // iOS: .foregroundColor(btnTopBackScreen)
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Text(
                        text = "Назад",
                        fontSize = 17.sp, // iOS: .font(.system(size: 17))
                        color = appColors.btnTopBackScreen // iOS: .foregroundColor(btnTopBackScreen)
                    )
                }
                Spacer(modifier = Modifier)
            }
        }
    }
}

/**
 * Отдельная строка поля поиска — ПОЛНЫЙ аналог iOS HStack внутри searchScreen.swift.
 *
 * iOS структура (каждого поля):
 * HStack {
 *     VStack { Text("Метка") .foregroundColor(textBlackForeAll) }
 *     VStack { TextField("placeholder", text: $value)
 *         .padding(12)
 *         .background(textFieldBackG)
 *         .cornerRadius(10)
 *         .foregroundColor(textFieldForeG)
 *         .focused($focused)
 *         .overlay(RoundedRectangle(cornerRadius: 11).stroke(focused ? Color.borderBlue : .clear, lineWidth: 2))
 *         .animation(.easeInOut(duration: 0.2), value: focused)
 *     }
 * }.onTapGesture { dismissKeyboard() }
 */
@Composable
private fun SearchFieldRow(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    isFocused: Boolean,
    onFocusChange: (Boolean) -> Unit,
    placeholder: String,
    appColors: com.evgeniy.meetway.ui.theme.AppColorScheme,
    onDismissKeyboard: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onDismissKeyboard() }, // iOS: .onTapGesture (dismiss keyboard)
        verticalAlignment = Alignment.CenterVertically
    ) {
        // iOS: VStack { Text("Метка") }
        Text(
            text = label,
            fontSize = 14.sp,
            color = appColors.textBlackForeAll, // iOS: .foregroundColor(textBlackForeAll)
            modifier = Modifier
                .padding(start = 16.dp) // iOS: .padding(.leading, 16)
                .widthIn(max = 110.dp)
        )

        Spacer(modifier = Modifier.width(16.dp)) // iOS: .padding(.leading, 16)

        // iOS: VStack { TextField }
        Box(
            modifier = Modifier
                .weight(1f)
                .padding(end = 16.dp) // iOS: .padding(.trailing, 16)
        ) {
            // iOS: TextField с padding(12), background, cornerRadius, foreground, focus overlay, animation
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                placeholder = {
                    if (placeholder.isNotEmpty()) {
                        Text(
                            text = placeholder,
                            color = Color.Gray.copy(alpha = 0.5f)
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { state ->
                        onFocusChange(state.isFocused) // iOS: .focused($focused)
                    },
                singleLine = true,
                shape = RoundedCornerShape(10.dp), // iOS: .cornerRadius(10)
                colors = OutlinedTextFieldDefaults.colors(
                    // iOS: .background(textFieldBackG)
                    focusedContainerColor = appColors.textFieldBackG,
                    unfocusedContainerColor = appColors.textFieldBackG,
                    // iOS: .foregroundColor(textFieldForeG)
                    focusedTextColor = appColors.textFieldForeG,
                    unfocusedTextColor = appColors.textFieldForeG,
                    // iOS: .overlay(RoundedRectangle.stroke(focused ? borderBlue : clear, lineWidth: 2))
                    focusedBorderColor = appColors.textFieldForeBorder, // iOS: Color.borderBlue (аналог btnTopBackScreen)
                    unfocusedBorderColor = Color.Transparent // iOS: Color.clear
                ),
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = appColors.textFieldForeG
                )
            )
        }
    }
}
