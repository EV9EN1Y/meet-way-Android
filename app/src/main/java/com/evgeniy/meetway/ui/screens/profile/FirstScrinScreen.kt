package com.evgeniy.meetway.ui.screens.profile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.activity.ComponentActivity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.evgeniy.meetway.data.model.GoalCell
import com.evgeniy.meetway.data.model.UserDataCellsInfo
import com.evgeniy.meetway.navigation.Screen
import com.evgeniy.meetway.data.model.LocationInfo
import com.evgeniy.meetway.data.model.Place
import com.evgeniy.meetway.data.model.UserDataProfile
import com.evgeniy.meetway.service.ObjectStorageService
import com.evgeniy.meetway.ui.theme.AppColorScheme
import com.evgeniy.meetway.ui.theme.LocalAppColors
import com.evgeniy.meetway.viewmodel.ProfileViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.roundToInt
import coil.compose.AsyncImage
import coil.request.ImageRequest

private const val TAG_PROFILE = "FirstScrinScreen"

// ═══════════════════════════════════════════════════════════════════════════════
//  FirstScrinScreen — ПОЛНЫЙ АНАЛОГ iOS FirstScrin.swift (~3400 строк)
//  Все компоненты: аватар, статистика, статус, инфо-панель, табы,
//  BigCardView (градиент, прогресс, трофеи, цели), страны, редактирование
//  ячеек, алерты, жалобы, добавление стран/карточек, загрузка фото
// ═══════════════════════════════════════════════════════════════════════════════

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FirstScrinScreen(
    navController: NavController,
    profileViewModel: ProfileViewModel = viewModel(LocalContext.current as ComponentActivity)
) {
    val appColors = LocalAppColors.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val screenWidthDp = LocalConfiguration.current.screenWidthDp.dp

    // ── Состояния из ViewModel ──
    val isLoading by profileViewModel.isLoading.collectAsState()
    val userProfile by profileViewModel.userProfile.collectAsState()
    val myAvatar by profileViewModel.myAvatar.collectAsState()
    val cellAllInfo by profileViewModel.cellAllInfo.collectAsState()
    val userLocales by profileViewModel.userLocales.collectAsState()

    // Краткие ссылки
    val countriesList = userLocales.arrayLocateInfo

    // ── Локальные состояния ──
    var selectedTab by remember { mutableIntStateOf(0) } // 0=Job, 1=Travel, 2=Hobby
    var showCountrySection by remember { mutableStateOf(false) }
    var showCardSection by remember { mutableStateOf(true) }
    var bottomBarTab by remember { mutableIntStateOf(0) }
    var statusError by remember { mutableStateOf(false) }
    val statusText = userProfile.statusUser
    var showInfoUser by remember { mutableStateOf(false) }
    var alertShowInfo by remember { mutableStateOf(false) }

    // Редактирование ячейки
    var showCellEditOverlay by remember { mutableStateOf(false) }
    var editCellTitle by remember { mutableStateOf("") }
    var editCellDescription by remember { mutableStateOf("") }
    var editCellId by remember { mutableStateOf("") }
    var editCellOpacity by remember { mutableFloatStateOf(0.5f) }
    var editCellColor by remember { mutableStateOf("blue") }

    // Добавить карточку
    var showAddCardDialog by remember { mutableStateOf(false) }
    var addCardTitle by remember { mutableStateOf("") }
    var addCardDesc by remember { mutableStateOf("") }

    // Страны
    var showAddCountryDialog by remember { mutableStateOf(false) }
    var addCountryName by remember { mutableStateOf("") }
    var addCountryComment by remember { mutableStateOf("") }
    var addPlaceName by remember { mutableStateOf("") }
    var addPlaceComment by remember { mutableStateOf("") }
    var addCountryPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var addCountryBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var showEditCountryDialog by remember { mutableStateOf(false) }
    var editCountryId by remember { mutableStateOf("") }
    var editCountryName by remember { mutableStateOf("") }
    var editCountryComment by remember { mutableStateOf("") }
    var editCountryPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var editCountryBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var deleteCountryConfirm by remember { mutableStateOf(false) }
    var deleteCountryId by remember { mutableStateOf("") }

    // Fullscreen аватар
    var showFullscreenAvatar by remember { mutableStateOf(false) }

    // Жалоба
    var showComplaintDialog by remember { mutableStateOf(false) }
    var complaintText by remember { mutableStateOf("") }

    // Онбординг
    // iOS: онбординг показывается только один раз — сохраняем статус в SharedPreferences
    val onboardPrefs = context.getSharedPreferences("meetway_onboard", 0)
    var onboardStep by remember {
        mutableIntStateOf(if (onboardPrefs.getBoolean("onboarding_done", false)) 99 else 0)
    }

    // Загруженные фото стран (локальный кеш)
    val countryImages = remember { mutableStateMapOf<String, Bitmap?>() }

    // ── Photo pickers ──
    val avatarPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            val bitmap = loadBitmapFromUri(context, it)
            if (bitmap != null) {
                Log.d(TAG_PROFILE, "Avatar update: " + bitmap.width + "x" + bitmap.height)
                profileViewModel.updateAvatar(bitmap)
            }
        }
    }

    val countryPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            addCountryPhotoUri = it
            addCountryBitmap = loadBitmapFromUri(context, it)
        }
    }

    val editCountryPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            editCountryPhotoUri = it
            editCountryBitmap = loadBitmapFromUri(context, it)
        }
    }

    // ── Подсчёты ──
    val placesCount = profileViewModel.countPlaces()
    val winsCount = profileViewModel.countWins()
    val goalsCount = profileViewModel.countGoals()
    val profileDaysAgo = remember(userProfile.registrationDate) {
        countDaysSinceRegistration(userProfile.registrationDate)
    }

    // Фильтр ячеек по табу
    val typeFilter = when (selectedTab) {
        0 -> "job"
        1 -> "travel"
        2 -> "hobbi"
        else -> ""
    }
    // iOS: показываем только MAIN карточки категорий (category[0][0])
    // Аналог iOS: cellAllInfo[i].first?.first?.identType == typeCard
    val filteredCells = remember(cellAllInfo, selectedTab) {
        if (showCountrySection) {
            emptyList()
        } else {
            val source = if (cellAllInfo.isEmpty()) UserDataCellsInfo.defaultCellsInfo() else cellAllInfo
            source.mapNotNull { category ->
                category.firstOrNull()?.firstOrNull()
            }.filter { it.identType == typeFilter }
        }
    }

    // Загрузка данных
    LaunchedEffect(Unit) {
        if (profileViewModel.myUid.value.isEmpty()) {
            val myId = com.evgeniy.meetway.data.local.SecureStorage.getMyId()
            if (!myId.isNullOrEmpty()) {
                profileViewModel.loadUserData(myId)
            }
        }
    }



    // ── Main Layout ──
    Scaffold(
        bottomBar = {
            BottomTabBar(
                selectedTab = bottomBarTab,
                onTabSelected = { index ->
                    bottomBarTab = index
                    when (index) {
                        0 -> navController.navigate("lenta_main_view")
                        1 -> navController.navigate("list_all_my_chats")
                        3 -> navController.navigate("search_screen")
                        4 -> navController.navigate("setting_screen")
                    }
                },
                onPlusClick = {
                    if (showCountrySection) {
                        showAddCountryDialog = true
                    } else {
                        showAddCardDialog = true
                    }
                },
                appColors = appColors
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(Color.White)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // ═══ FIXED TOP: Profile Header + Status + Tab Selector ═══
                Column(modifier = Modifier.statusBarsPadding()) {
                ProfileHeaderSection(
                    avatarBitmap = myAvatar,
                    profile = userProfile,
                    onAvatarClick = {
                        if (myAvatar != null) showFullscreenAvatar = true
                        else avatarPickerLauncher.launch("image/*")
                    },
                    onEditPhotoClick = { avatarPickerLauncher.launch("image/*") },
                    places = placesCount,
                    wins = winsCount,
                    goals = goalsCount,
                    rating = userProfile.rating,
                    appColors = appColors,
                    showInfoUser = showInfoUser,
                    onInfoToggle = { showInfoUser = !showInfoUser },
                    onInfoAlert = { alertShowInfo = true },
                    profileDaysAgo = profileDaysAgo,
                    profileComplaints = userProfile.countComplaint,
                    profileActions = userProfile.countActions,
                    showOnboarding0 = onboardStep == 0,
                    onDismissOnboarding0 = { onboardStep = 1; onboardPrefs.edit().putInt("onboard_step", 1).apply() },
                    showOnboarding1 = onboardStep == 1,
                    onDismissOnboarding1 = { onboardStep = 2; onboardPrefs.edit().putInt("onboard_step", 2).apply() }
                )

                StatusSection(
                    statusText = statusText,
                    onStatusChange = { newText ->
                        Log.d(TAG_PROFILE, "Status change: " + newText)
                        statusError = !checkWord(newText)
                        if (!statusError && newText.isNotEmpty()) {
                            Log.d(TAG_PROFILE, "Status save: saving to server")
                            profileViewModel.updateStatus(newText)
                            profileViewModel.saveToServer()
                        }
                        if (statusError) {
                            scope.launch {
                                delay(700)
                                statusError = false
                            }
                        }
                    },
                    showError = statusError,
                    appColors = appColors
                )

                SkillTabSelector(
                    selectedTab = selectedTab,
                    onTabSelected = { tabIndex ->
                        selectedTab = tabIndex
                        if (tabIndex == 1) {
                            showCardSection = false
                            showCountrySection = true
                        } else {
                            showCardSection = true
                            showCountrySection = false
                        }
                    },
                    appColors = appColors
                )
            }

            // ═══ SCROLLABLE: Goal Cells / Countries ═══
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(bottom = 80.dp)
            ) {
                if (showCardSection) {
                    item {
                        GoalCellGrid(
                            cells = filteredCells,
                            appColors = appColors,
                            profile = userProfile,
                            onCellTap = { cell ->
                                navController.navigate("road_map/$selectedTab")
                            },
                            onCellSettingsTap = { cell ->
                                editCellTitle = cell.title
                                editCellDescription = cell.description
                                editCellId = cell.imd
                                editCellOpacity = (cell.opacity.toFloatOrNull() ?: 0.5f)
                                editCellColor = cell.color
                                showCellEditOverlay = true
                            },
                            showOnboarding2 = onboardStep == 2,
                            onDismissOnboarding2 = { onboardStep = 3; onboardPrefs.edit().putInt("onboard_step", 3).apply() }
                        )
                    }
                }

                if (showCountrySection) {
                    item {
                        CountrySection(
                            countries = countriesList,
                            appColors = appColors,
                            onCountryTap = { locat ->
                                navController.navigate(
                                    Screen.Plases.createRoute(locat.id, locat.country)
                                )
                            },
                            onCountrySettings = { locat ->
                                editCountryId = locat.id
                                editCountryName = locat.country
                                editCountryComment = locat.comment1
                                editCountryBitmap = countryImages[locat.id]
                                showEditCountryDialog = true
                            },
                            onDeleteCountry = { locat ->
                                deleteCountryId = locat.id
                                deleteCountryConfirm = true
                            },
                            profileViewModel = profileViewModel
                        )
                    }
                }

                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }

            // ── Overlay: Loading ──
            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.1f))
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center),
                        color = appColors.btnBigBackG
                    )
                }
            }

            // ── Overlay: Cell Edit ──
            if (showCellEditOverlay) {
                CellEditOverlay(
                    title = editCellTitle,
                    description = editCellDescription,
                    opacity = editCellOpacity,
                    selectedColor = editCellColor,
                    onTitleChange = { editCellTitle = it },
                    onDescriptionChange = { editCellDescription = it },
                    onOpacityChange = { editCellOpacity = it },
                    onColorSelect = { editCellColor = it },
                    onSave = {
                        Log.d(TAG_PROFILE, "Cell save: id=" + editCellId + ", title=" + editCellTitle)
                        // Update local state
                        val updated = cellAllInfo.map { category ->
                            category.map { row ->
                                row.map { cell ->
                                    if (cell.imd == editCellId)
                                        cell.copy(title = editCellTitle, description = editCellDescription,
                                            color = editCellColor, opacity = "%.2f".format(editCellOpacity))
                                    else cell
                                }
                            }
                        }
                        profileViewModel.updateCellAllInfo(updated as List<List<List<GoalCell>>>)
                        profileViewModel.saveToServer()
                        Log.d(TAG_PROFILE, "Cell saved: id=" + editCellId)
                        showCellEditOverlay = false
                    },
                    onDelete = {
                        Log.d(TAG_PROFILE, "Cell delete: id=" + editCellId)
                        profileViewModel.removeCell(editCellId)
                        profileViewModel.saveToServer()
                        Log.d(TAG_PROFILE, "Cell deleted: id=" + editCellId)
                        showCellEditOverlay = false
                    },
                    onDismiss = { showCellEditOverlay = false },
                    appColors = appColors
                )
            }

            // ── Dialog: Add Card ──
            if (showAddCardDialog) {
                AddCardDialog(
                    typeScill = when (selectedTab) {
                        0 -> "профессиональный навык"
                        2 -> "хобби или навык"
                        else -> "навык"
                    },
                    title = addCardTitle,
                    description = addCardDesc,
                    onTitleChange = { addCardTitle = it },
                    onDescriptionChange = { addCardDesc = it },
                    onSave = {
                        Log.d(TAG_PROFILE, "Add card: title=" + addCardTitle + ", desc=" + addCardDesc)
                        if (addCardTitle.isNotBlank()) {
                            val cardType = when (selectedTab) {
                                0 -> "job"
                                2 -> "hobbi"
                                else -> "job"
                            }
                            profileViewModel.addCard(addCardTitle, addCardDesc, cardType)
                            profileViewModel.saveToServer()
                            Log.d(TAG_PROFILE, "Card added: type=" + cardType)
                            addCardTitle = ""
                            addCardDesc = ""
                            showAddCardDialog = false
                        }
                    },
                    onDismiss = {
                        addCardTitle = ""
                        addCardDesc = ""
                        showAddCardDialog = false
                    },
                    appColors = appColors
                )
            }

            // ── Dialog: Add Country ──
            if (showAddCountryDialog) {
                AddCountryDialog(
                    countryName = addCountryName,
                    countryComment = addCountryComment,
                    placeName = addPlaceName,
                    placeComment = addPlaceComment,
                    photoUri = addCountryPhotoUri,
                    onCountryNameChange = { addCountryName = it },
                    onCountryCommentChange = { addCountryComment = it },
                    onPlaceNameChange = { addPlaceName = it },
                    onPlaceCommentChange = { addPlaceComment = it },
                    onPhotoSelect = { countryPhotoLauncher.launch("image/*") },
                    onSave = {
                        Log.d(TAG_PROFILE, "Add country: " + addCountryName + ", place=" + addPlaceName)
                        if (addCountryName.isNotBlank()) {
                            profileViewModel.addPlace(addCountryName, addCountryComment, addPlaceName)
                            profileViewModel.saveToServer()
                            Log.d(TAG_PROFILE, "Country added: " + addCountryName)
                            addCountryName = ""
                            addCountryComment = ""
                            addPlaceName = ""
                            addPlaceComment = ""
                            addCountryPhotoUri = null
                            showAddCountryDialog = false
                        }
                    },
                    onDismiss = {
                        addCountryName = ""
                        addCountryComment = ""
                        addPlaceName = ""
                        addPlaceComment = ""
                        addCountryPhotoUri = null
                        showAddCountryDialog = false
                    },
                    appColors = appColors
                )
            }

            // ── Dialog: Edit Country ──
            if (showEditCountryDialog) {
                EditCountryDialog(
                    countryId = editCountryId,
                    countryName = editCountryName,
                    countryComment = editCountryComment,
                    onNameChange = { editCountryName = it },
                    onCommentChange = { editCountryComment = it },
                    onPhotoSelect = { editCountryPhotoLauncher.launch("image/*") },
                    onSave = {
                        Log.d(TAG_PROFILE, "Edit country: id=" + editCountryId + ", name=" + editCountryName)
                        val updated = userLocales.arrayLocateInfo.map { loc ->
                            if (loc.id == editCountryId)
                                loc.copy(country = editCountryName, comment1 = editCountryComment)
                            else loc
                        }
                        profileViewModel.updateLocales(updated)
                        profileViewModel.saveToServer()
                        Log.d(TAG_PROFILE, "Country updated: " + editCountryName)
                        showEditCountryDialog = false
                    },
                    onDelete = {
                        Log.d(TAG_PROFILE, "Delete country in edit: id=" + editCountryId)
                        val updated = userLocales.arrayLocateInfo.filter { it.id != editCountryId }
                        profileViewModel.updateLocales(updated)
                        profileViewModel.saveToServer()
                        Log.d(TAG_PROFILE, "Country deleted in edit: id=" + editCountryId)
                        showEditCountryDialog = false
                    },
                    onDismiss = { showEditCountryDialog = false },
                    appColors = appColors
                )
            }

            // ── Confirm: Delete Country ──
            if (deleteCountryConfirm) {
                AlertDialog(
                    onDismissRequest = { deleteCountryConfirm = false },
                    title = { Text("Удалить страну") },
                    text = { Text("Удалить страну со всеми локациями внутри этой страны?") },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                Log.d(TAG_PROFILE, "Delete country confirm: id=" + deleteCountryId)
                                val updated = userLocales.arrayLocateInfo.filter { it.id != deleteCountryId }
                                profileViewModel.updateLocales(updated)
                                profileViewModel.saveToServer()
                                Log.d(TAG_PROFILE, "Country deleted: id=" + deleteCountryId)
                                deleteCountryConfirm = false
                            },
                            colors = ButtonDefaults.textButtonColors(contentColor = Color.Red)
                        ) { Text("Удалить навсегда") }
                    },
                    dismissButton = {
                        TextButton(onClick = { deleteCountryConfirm = false }) { Text("Отмена") }
                    }
                )
            }

            // ── Fullscreen Avatar ──
            if (showFullscreenAvatar && myAvatar != null) {
                FullscreenAvatarOverlay(
                    bitmap = myAvatar!!,
                    onDismiss = { showFullscreenAvatar = false }
                )
            }

            // ── Info Alert ──
            if (alertShowInfo) {
                AlertDialog(
                    onDismissRequest = { alertShowInfo = false },
                    title = { Text("Инфо") },
                    text = {
                        Text(
                            """• «Количество жалоб» - общее число жалоб на профиль и контент пользователя

• «Активность» - создание контента и общение с пользователями

• «Оценка» - как оценивают пользователя другие пользователи

• «Профиль существует» - время с момента создания профиля"""
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = { alertShowInfo = false }) { Text("OK") }
                    }
                )
            }

            // ── Complaint Dialog ──
            if (showComplaintDialog) {
                ComplaintDialog(
                    text = complaintText,
                    onTextChange = { complaintText = it },
                    onSubmit = {
                        complaintText = ""
                        showComplaintDialog = false
                    },
                    onDismiss = {
                        complaintText = ""
                        showComplaintDialog = false
                    },
                    appColors = appColors
                )
            }

            // ── Онбординг 3 (внизу) ──
            if (onboardStep == 3) {
                OnboardingAlert(
                    text = "Добавить ячейку\n(профессии / путешествия / хобби)\nв зависимости от выбранной\nвкладки выше над ячейками.",
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 100.dp),
                    width = 255.dp,
                    height = 110.dp,
                    onDismiss = { onboardStep = 4; onboardPrefs.edit().putBoolean("onboarding_done", true).apply() }
                )
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 1. ProfileHeaderSection
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun ProfileHeaderSection(
    avatarBitmap: Bitmap?,
    profile: UserDataProfile,
    onAvatarClick: () -> Unit,
    onEditPhotoClick: () -> Unit,
    places: Int,
    wins: Int,
    goals: Int,
    rating: String,
    appColors: AppColorScheme,
    showInfoUser: Boolean,
    onInfoToggle: () -> Unit,
    onInfoAlert: () -> Unit,
    profileDaysAgo: String,
    profileComplaints: Int,
    profileActions: Int,
    showOnboarding0: Boolean,
    onDismissOnboarding0: () -> Unit,
    showOnboarding1: Boolean,
    onDismissOnboarding1: () -> Unit
) {
    Column {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                // --- Аватар ---
                Box(
                    modifier = Modifier
                        .width((LocalConfiguration.current.screenWidthDp.dp / 2) - 30.dp)
                        .fillMaxHeight()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(24.dp))
                            .background(appColors.textFieldBackG)
                            .clickable { if (avatarBitmap != null) onAvatarClick() else onEditPhotoClick() },
                        contentAlignment = Alignment.Center
                    ) {
                        if (avatarBitmap != null) {
                            Image(
                                bitmap = avatarBitmap.asImageBitmap(),
                                contentDescription = "Аватар",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            var showPlaceholder by remember { mutableStateOf(false) }
                            LaunchedEffect(Unit) {
                                delay(20000)
                                showPlaceholder = true
                            }
                            if (showPlaceholder) {
                                Text("Добавить фото", color = Color.Gray, fontSize = 16.sp,
                                    modifier = Modifier.clickable { onEditPhotoClick() })
                            } else {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(50.dp),
                                    strokeWidth = 3.dp, color = Color.Gray
                                )
                            }
                        }
                    }

                    // Camera icon
                    Icon(
                        Icons.Default.CameraAlt,
                        contentDescription = "Изменить фото",
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(32.dp)
                            .offset(x = 8.dp, y = (-30).dp)
                            .background(Color.White.copy(alpha = 0.85f), CircleShape)
                            .padding(4.dp)
                            .clickable { onEditPhotoClick() },
                        tint = Color.Gray
                    )

                    // Онбординг 0
                    if (showOnboarding0) {
                        OnboardingAlert(
                            text = "Аватарка профиля",
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .offset(x = 15.dp, y = (-20).dp),
                            width = 150.dp, height = 60.dp,
                            onDismiss = onDismissOnboarding0
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                // --- Статистика ---
                Column(
                    modifier = Modifier.fillMaxHeight().weight(1f),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(profile.nickName, fontSize = 23.sp, fontWeight = FontWeight.Black,
                        textAlign = TextAlign.End, maxLines = 1, modifier = Modifier.fillMaxWidth())

                    Spacer(modifier = Modifier.height(4.dp))
                    Text(profile.profession, fontSize = 18.sp, fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.End, maxLines = 1, modifier = Modifier.fillMaxWidth())

                    Spacer(modifier = Modifier.height(4.dp))
                    Text(profile.country, fontSize = 18.sp, fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.End, maxLines = 1, modifier = Modifier.fillMaxWidth())

                    Spacer(modifier = Modifier.height(8.dp))
                    StatRowCompact("Мест", Icons.Default.LocationOn, "$places", appColors.winIconTop, appColors)
                    StatRowCompact("Достижений", Icons.Default.EmojiEvents, "$wins", appColors.winIconTop, appColors)
                    StatRowCompact("Целей", Icons.Default.MyLocation, "$goals", appColors.goalconTop, appColors)
                    StatRowCompact("Оценка", Icons.Default.Star, rating, appColors.goalconTop, appColors)
                }
            }

            // Стрелка вниз
            Icon(
                Icons.Default.KeyboardArrowDown,
                contentDescription = "Показать информацию",
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .offset(y = 10.dp)
                    .size(28.dp)
                    .clickable { onInfoToggle() },
                tint = Color.Black
            )

            // Онбординг 1
            if (showOnboarding1) {
                OnboardingAlert(
                    text = "Оценка -\n(После общения\nс пользователем\nможно оставить\nоценку).\nНиже - Ваш статус.\n",
                    modifier = Modifier.align(Alignment.TopEnd).offset(y = 20.dp),
                    width = 150.dp, height = 150.dp,
                    onDismiss = onDismissOnboarding1
                )
            }
        }

        // Инфо-панель
        AnimatedVisibility(visible = showInfoUser, enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
                Divider()
                Spacer(modifier = Modifier.height(8.dp))
                InfoRow(Icons.Default.Schedule, "Профиль существует: $profileDaysAgo", onClick = onInfoAlert)
                InfoRow(Icons.Default.Report, "Жалоб на профиль: $profileComplaints",
                    iconTint = Color(0xFFBF4040), onClick = onInfoAlert)
                InfoRow(Icons.Default.QuestionAnswer, "Активность: $profileActions", onClick = onInfoAlert)
            }
        }
    }
}

@Composable
private fun StatRowCompact(
    label: String, icon: androidx.compose.ui.graphics.vector.ImageVector,
    value: String, iconTint: Color, appColors: AppColorScheme
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.End
    ) {
        Text(label, fontSize = 16.sp, color = Color.Black, modifier = Modifier.padding(end = 4.dp))
        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = iconTint)
        Spacer(modifier = Modifier.width(4.dp))
        Text(value, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.Black)
    }
}

@Composable
private fun InfoRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    iconTint: Color = Color(0xFF000000),
    onClick: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable { onClick() }.padding(vertical = 4.dp)
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = iconTint)
        Spacer(modifier = Modifier.width(8.dp))
        Text(text, fontSize = 14.sp, color = Color.Black.copy(alpha = 0.9f))
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 2. StatusSection
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun StatusSection(
    statusText: String,
    onStatusChange: (String) -> Unit,
    showError: Boolean,
    appColors: AppColorScheme
) {
    var isEditing by remember { mutableStateOf(false) }
    var text by remember(statusText) { mutableStateOf(statusText) }

    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            .clickable { isEditing = true },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(18.dp),
            tint = appColors.btnBigBackG)
        Spacer(modifier = Modifier.width(8.dp))

        if (isEditing) {
            OutlinedTextField(
                value = text,
                onValueChange = { newValue ->
                    text = newValue
                    if (newValue.length > 60) {
                        onStatusChange(newValue)
                        isEditing = false
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = appColors.textFieldBackG,
                    unfocusedContainerColor = appColors.textFieldBackG,
                    focusedTextColor = if (showError) Color.Red else appColors.textBlackForeAll,
                    unfocusedTextColor = if (showError) Color.Red else appColors.textBlackForeAll
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done,
                    capitalization = KeyboardCapitalization.Sentences),
                keyboardActions = KeyboardActions(onDone = {
                    onStatusChange(text)
                    isEditing = false
                }),
                trailingIcon = {
                    IconButton(onClick = {
                        onStatusChange(text)
                        isEditing = false
                    }) {
                        Icon(Icons.Default.Check, contentDescription = "Сохранить")
                    }
                }
            )
        } else {
            Text(
                text = if (statusText.isNotEmpty()) statusText else "Статус",
                fontSize = 16.sp, fontWeight = FontWeight.Bold,
                color = if (showError) Color.Red else appColors.winIconTop,
                modifier = Modifier.weight(1f)
            )
            Icon(Icons.Default.Edit, contentDescription = "Редактировать",
                modifier = Modifier.size(16.dp), tint = Color.Gray)
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 3. SkillTabSelector
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun SkillTabSelector(
    selectedTab: Int,
    onTabSelected: (Int) -> Unit,
    appColors: AppColorScheme
) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
        shape = RoundedCornerShape(24.dp),
        color = appColors.barFont,
        border = BorderStroke(1.dp, appColors.btnBigEmptyBorder)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(70.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TabButton(Icons.Default.Laptop, "Профессии", selectedTab == 0,
                { onTabSelected(0) }, appColors)
            TabButton(Icons.Default.Flight, "Путешествия", selectedTab == 1,
                { onTabSelected(1) }, appColors)
            TabButton(Icons.Default.Palette, "Хобби", selectedTab == 2,
                { onTabSelected(2) }, appColors)
        }
    }
}

@Composable
private fun TabButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    appColors: AppColorScheme
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable { onClick() }.padding(8.dp)
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(25.dp),
            tint = if (isSelected) appColors.btnBigBackG else Color.Black)
        Text(label, fontSize = 12.sp,
            color = if (isSelected) appColors.btnBigBackG else Color.Black)
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 4. GoalCellGrid
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun GoalCellGrid(
    cells: List<GoalCell>,
    appColors: AppColorScheme,
    profile: UserDataProfile,
    onCellTap: (GoalCell) -> Unit,
    onCellSettingsTap: (GoalCell) -> Unit,
    showOnboarding2: Boolean,
    onDismissOnboarding2: () -> Unit
) {
    Box {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            if (cells.isEmpty()) {
                Spacer(modifier = Modifier.height(40.dp))
                Text("Нет ячеек. Нажмите + чтобы добавить",
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(), color = Color.Gray)
            } else {
                cells.chunked(2).forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        row.forEach { cell ->
                            BigCardView(
                                cell = cell,
                                modifier = Modifier.weight(1f),
                                appColors = appColors,
                                profile = profile,
                                onTap = { onCellTap(cell) },
                                onSettingsTap = { onCellSettingsTap(cell) }
                            )
                        }
                        if (row.size < 2) Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        if (showOnboarding2) {
            OnboardingAlert(
                text = "\n\nНастройка ячейки.\nМеняйте тест и цвет ячейки.\nЯчейки можно менять\nместами при длительном\nнажатии на ячейку.\nКубок \uD83C\uDFC6- это число достижений\nв данной ячейке,\nцель \uD83C\uDFAF - число целей\nсоответственно.",
                modifier = Modifier.align(Alignment.TopStart).padding(top = 40.dp),
                width = 255.dp, height = 195.dp,
                onDismiss = onDismissOnboarding2
            )
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 5. BigCardView — аналог iOS градиентных карточек
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun BigCardView(
    cell: GoalCell,
    modifier: Modifier = Modifier,
    appColors: AppColorScheme,
    profile: UserDataProfile,
    onTap: () -> Unit,
    onSettingsTap: () -> Unit
) {
    val cellColor = remember(cell.color) { cell.color.toCellColor() }
    val opacity = remember(cell.opacity) { (cell.opacity.toFloatOrNull() ?: 1.0f).coerceIn(0.1f, 1.0f) }
    var isPressed by remember { mutableStateOf(false) }

    Card(
        modifier = modifier
            .padding(4.dp)
            .fillMaxWidth()
            .scale(if (isPressed) 0.97f else 1f)
            .shadow(5.dp, RoundedCornerShape(24.dp))
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        isPressed = true
                        tryAwaitRelease()
                        isPressed = false
                    },
                    onTap = { onTap() }
                )
            },
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
                .background(
                    cellColor.copy(alpha = opacity),
                    RoundedCornerShape(24.dp)
                )
        ) {
            // Заголовок
            Text(cell.title, modifier = Modifier.padding(start = 6.dp, top = 10.dp, end = 6.dp),
                fontSize = 18.sp, fontWeight = FontWeight.Bold, color = appColors.bigCardJobForeTopG,
                maxLines = 2)

            // Описание — сразу под заголовком, широкая, мелкий шрифт
            if (cell.description.isNotEmpty()) {
                Text(cell.description, modifier = Modifier.padding(start = 4.dp, top = 52.dp, end = 4.dp),
                    fontSize = 11.sp, fontWeight = FontWeight.Medium, color = appColors.bigCardJobForeDownG,
                    maxLines = 5, lineHeight = 14.sp)
            }

            // Трофей + Цель (правый нижний угол) — смещаем влево/вверх
            Row(
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CellBadge(Icons.Default.EmojiEvents, cell.numbWin, 25.dp, appColors.bigCardJobWin, appColors)
                Spacer(modifier = Modifier.width(4.dp))
                CellBadge(Icons.Default.MyLocation, cell.numbGoal, 27.dp, appColors.bigCardJobScope, appColors)
            }

            // Шестерёнка настроек (левый нижний угол)
            Icon(
                Icons.Default.Settings,
                contentDescription = "Настройки",
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
                    .size(22.dp)
                    .clickable { onSettingsTap() },
                tint = Color.White.copy(alpha = 0.7f)
            )
        }
    }
}

@Composable
private fun CellBadge(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    count: Int,
    iconSize: Dp,
    tint: Color,
    appColors: AppColorScheme
) {
    Box(contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(iconSize), tint = tint)
        Box(
            modifier = Modifier
                .size(20.dp)
                .offset(x = 6.dp, y = 6.dp)
                .background(appColors.bigCardJobIconBackG, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text("$count", fontSize = 10.sp, fontWeight = FontWeight.Medium,
                color = appColors.bigCardJobIconText)
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 6. CountrySection
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun CountrySection(
    countries: List<LocationInfo>,
    appColors: AppColorScheme,
    onCountryTap: (LocationInfo) -> Unit,
    onCountrySettings: (LocationInfo) -> Unit,
    onDeleteCountry: (LocationInfo) -> Unit,
    profileViewModel: ProfileViewModel
) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
        Text(
            "Стран посещено ${countries.size}",
            fontSize = 20.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            textAlign = TextAlign.Center
        )

        if (countries.isEmpty()) {
            Text("Нет стран. Нажмите + чтобы добавить",
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(), color = Color.Gray)
        }

        countries.forEach { locat ->
            CountryCard(
                location = locat,
                appColors = appColors,
                onTap = { onCountryTap(locat) },
                onSettings = { onCountrySettings(locat) },
                profileViewModel = profileViewModel
            )
        }
    }
}

@Composable
private fun CountryCard(
    location: LocationInfo,
    appColors: AppColorScheme,
    onTap: () -> Unit,
    onSettings: () -> Unit,
    profileViewModel: ProfileViewModel
) {
    val context = LocalContext.current
    // Подсчет мест в стране
    val placesInCountry = location.place.size

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Color.Black.copy(alpha = 0.3f))
    ) {
        Box {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                Text(location.country, fontSize = 23.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                if (location.comment1.isNotEmpty()) {
                    Text(location.comment1, fontSize = 18.sp, color = Color.Black)
                }
                Spacer(modifier = Modifier.height(8.dp))

                // Фото
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { onTap() },
                    contentAlignment = Alignment.BottomStart
                ) {
                    // Загружаем фото первого места через ObjectStorageService (SigV4)
                    val firstPlace = location.place.firstOrNull()
                    
                    var countryPhoto by remember(firstPlace?.url1) { mutableStateOf<Bitmap?>(null) }
                    
                    LaunchedEffect(firstPlace?.url1) {
                        val url = firstPlace?.url1
                        if (!url.isNullOrEmpty()) {
                            val photoUuid = url.substringAfterLast("/").removeSuffix(".jpg")
                            val parts = url.split("/")
                            val userId = if (parts.size >= 2) {
                                parts[parts.size - 2]
                            } else ""
                            Log.d("CountryCard", "📥 Загрузка фото страны: userId=$userId, uuid=$photoUuid")
                            val result = withContext(Dispatchers.IO) {
                                ObjectStorageService.downloadImage(photoUuid, userId)
                            }
                            result.onSuccess { bitmap ->
                                countryPhoto = bitmap
                                Log.d("CountryCard", "✅ Фото страны загружено: ${bitmap.width}x${bitmap.height}")
                            }.onFailure { e ->
                                Log.e("CountryCard", "❌ Ошибка фото страны: ${e.message}")
                            }
                        }
                    }

                    if (countryPhoto != null) {
                        Image(
                            bitmap = countryPhoto!!.asImageBitmap(),
                            contentDescription = "Фото",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else if (!firstPlace?.url1.isNullOrEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize()
                                .background(Color.Gray.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(40.dp), color = Color.Gray)
                        }
                    } else {
                        Box(
                            modifier = Modifier.fillMaxSize()
                                .background(Color.Gray.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Image, contentDescription = null,
                                modifier = Modifier.size(40.dp), tint = Color.Gray)
                        }
                    }

                    // Overlay: places count
                    Box(modifier = Modifier.fillMaxWidth().align(Alignment.BottomStart).padding(8.dp)) {
                        Text(
                            "Посещено мест в этой стране: $placesInCountry",
                            fontSize = 18.sp, color = Color.White,
                            modifier = Modifier
                                .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // Settings icon
            Icon(
                Icons.Default.Settings,
                contentDescription = "Настройки страны",
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
                    .size(22.dp)
                    .clickable { onSettings() },
                tint = appColors.btnBigBackG
            )
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 7. BottomTabBar
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun BottomTabBar(
    selectedTab: Int,
    onTabSelected: (Int) -> Unit,
    onPlusClick: () -> Unit,
    appColors: AppColorScheme
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(80.dp),
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
        color = appColors.barFont,
        shadowElevation = 8.dp
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Центральная + — строго по центру экрана
            Box(
                modifier = Modifier
                    .size(60.dp)
                    .align(Alignment.Center)
                    .background(appColors.barSelectBackG, CircleShape)
                    .clickable { onPlusClick() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Add, contentDescription = "Добавить",
                    modifier = Modifier.size(36.dp), tint = appColors.barIconForeG)
            }

            // Левая половина: Лента — Чаты
            Row(
                modifier = Modifier
                    .fillMaxWidth(0.5f)
                    .padding(start = 24.dp, end = 30.dp)
                    .align(Alignment.CenterStart),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TabBarButton(Icons.Default.PhotoLibrary, "Лента", { onTabSelected(0) }, appColors)
                TabBarButton(Icons.Default.Chat, "Чаты", { onTabSelected(1) }, appColors)
            }

            // Правая половина: Поиск — Настройки
            Row(
                modifier = Modifier
                    .fillMaxWidth(0.5f)
                    .padding(start = 30.dp, end = 24.dp)
                    .align(Alignment.CenterEnd),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TabBarButton(Icons.Default.Search, "Поиск", { onTabSelected(3) }, appColors)
                TabBarButton(Icons.Default.Settings, "Настройки", { onTabSelected(4) }, appColors)
            }
        }
    }
}

@Composable
private fun TabBarButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    appColors: AppColorScheme
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable { onClick() }.padding(4.dp)
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(25.dp),
            tint = appColors.barIconForeG)
        Text(label, fontSize = 12.sp, color = appColors.barIconForeG)
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 8. CellEditOverlay
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun CellEditOverlay(
    title: String,
    description: String,
    opacity: Float,
    selectedColor: String,
    onTitleChange: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onColorSelect: (String) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    appColors: AppColorScheme
) {
    Box(
        modifier = Modifier.fillMaxSize()
            .background(Color.Gray.copy(alpha = 0.3f))
            .clickable { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(0.9f)
                .clickable(enabled = false) { },
            shape = RoundedCornerShape(35.dp),
            colors = CardDefaults.cardColors(containerColor = appColors.alertBackG)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onDismiss) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                        Text("Назад")
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    Text("Изменить", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Spacer(modifier = Modifier.weight(1f))
                    Text("        ", modifier = Modifier.padding(8.dp))
                }

                Spacer(modifier = Modifier.height(16.dp))

                OutlinedTextField(value = title, onValueChange = onTitleChange,
                    label = { Text("Название") }, modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = appColors.textFieldBackG,
                        unfocusedContainerColor = appColors.textFieldBackG))

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(value = description, onValueChange = onDescriptionChange,
                    label = { Text("Описание") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 80.dp), maxLines = 10,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = appColors.textFieldBackG,
                        unfocusedContainerColor = appColors.textFieldBackG))

                Spacer(modifier = Modifier.height(16.dp))

                Text("Цвет ячейки:", fontWeight = FontWeight.Medium)
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth()
                        .background(Color.Gray.copy(alpha = 0.3f), RoundedCornerShape(35.dp))
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    val colors = listOf(
                        "red" to Color.Red, "orange" to Color(0xFFFF9800),
                        "yellow" to Color.Yellow, "green" to Color(0xFF4CAF50),
                        "blue" to Color(0xFF2196F3), "purple" to Color(0xFF9C27B0),
                        "pink" to Color(0xFFE91E63), "gray" to Color.Gray,
                        "cyan" to Color(0xFF00BCD4)
                    )
                    colors.forEach { (name, color) ->
                        Box(
                            modifier = Modifier
                                .size(23.dp)
                                .background(color, CircleShape)
                                .border(if (selectedColor == name) 2.dp else 0.dp, Color.White, CircleShape)
                                .clickable { onColorSelect(name) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text("Прозрачность: ${(opacity * 100).roundToInt()}%",
                    fontWeight = FontWeight.Medium)
                Slider(value = opacity, onValueChange = onOpacityChange,
                    valueRange = 0.1f..1.0f, modifier = Modifier.fillMaxWidth(),
                    colors = SliderDefaults.colors(
                        thumbColor = appColors.alertSliderFull,
                        activeTrackColor = appColors.alertSliderFull,
                        inactiveTrackColor = appColors.alertSliderNull
                    ))

                Spacer(modifier = Modifier.height(16.dp))

                Row(modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Button(onClick = onDelete,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.Transparent,
                            contentColor = appColors.alertForeDelete
                        )) { Text("Удалить ячейку") }
                    Button(onClick = onSave,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = appColors.alertBtnBackG,
                            contentColor = appColors.alertBtnForeG
                        )) { Text("Сохранить") }
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 9. AddCardDialog
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun AddCardDialog(
    typeScill: String,
    title: String,
    description: String,
    onTitleChange: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    appColors: AppColorScheme
) {
    Box(
        modifier = Modifier.fillMaxSize()
            .background(Color.Black.copy(alpha = 0.5f))
            .clickable { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(0.9f)
                .clickable(enabled = false) { },
            shape = RoundedCornerShape(15.dp),
            colors = CardDefaults.cardColors(containerColor = appColors.alertBackG)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                Text("Добавить $typeScill", fontWeight = FontWeight.Bold, fontSize = 20.sp,
                    modifier = Modifier.padding(bottom = 16.dp))

                OutlinedTextField(value = title, onValueChange = onTitleChange,
                    label = { Text("Название") }, modifier = Modifier.fillMaxWidth(), singleLine = true)

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(value = description, onValueChange = onDescriptionChange,
                    label = { Text("Описание") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 80.dp, max = 200.dp), maxLines = 15)

                Spacer(modifier = Modifier.height(20.dp))

                Row(modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Отмена", color = appColors.alertForeDelete)
                    }
                    Button(onClick = onSave,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = appColors.alertBtnBackG,
                            contentColor = appColors.alertBtnForeG
                        )) { Text("Сохранить") }
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 10. AddCountryDialog
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun AddCountryDialog(
    countryName: String,
    countryComment: String,
    placeName: String,
    placeComment: String,
    photoUri: Uri?,
    onCountryNameChange: (String) -> Unit,
    onCountryCommentChange: (String) -> Unit,
    onPlaceNameChange: (String) -> Unit,
    onPlaceCommentChange: (String) -> Unit,
    onPhotoSelect: () -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    appColors: AppColorScheme
) {
    Box(
        modifier = Modifier.fillMaxSize()
            .background(Color.Black.copy(alpha = 0.5f))
            .clickable { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(0.9f)
                .clickable(enabled = false) { },
            shape = RoundedCornerShape(15.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                Text("Добавить новую страну и место",
                    fontWeight = FontWeight.Bold, fontSize = 20.sp,
                    modifier = Modifier.padding(bottom = 16.dp))

                Text("Страна", fontSize = 14.sp, color = Color.Gray)
                OutlinedTextField(value = countryName, onValueChange = onCountryNameChange,
                    modifier = Modifier.fillMaxWidth(), singleLine = true)

                Spacer(modifier = Modifier.height(8.dp))
                Text("Комментарий к стране", fontSize = 14.sp, color = Color.Gray)
                OutlinedTextField(value = countryComment, onValueChange = onCountryCommentChange,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp), maxLines = 5)

                Spacer(modifier = Modifier.height(8.dp))
                Text("Место / город", fontSize = 14.sp, color = Color.Gray)
                OutlinedTextField(value = placeName, onValueChange = onPlaceNameChange,
                    modifier = Modifier.fillMaxWidth(), singleLine = true)

                Spacer(modifier = Modifier.height(8.dp))
                Text("Комментарий к месту", fontSize = 14.sp, color = Color.Gray)
                OutlinedTextField(value = placeComment, onValueChange = onPlaceCommentChange,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp), maxLines = 5)

                Spacer(modifier = Modifier.height(12.dp))
                Text("Фотография места", fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(4.dp))

                Box(
                    modifier = Modifier.fillMaxWidth().height(200.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.Gray.copy(alpha = 0.2f))
                        .clickable { onPhotoSelect() },
                    contentAlignment = Alignment.Center
                ) {
                    if (photoUri != null) {
                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current)
                                .data(photoUri).crossfade(true).build(),
                            contentDescription = "Фото",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.Photo, contentDescription = null,
                                modifier = Modifier.size(48.dp), tint = Color.Gray)
                            Text("Нажмите чтобы добавить фото", color = Color.Gray)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Row(modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    TextButton(onClick = onDismiss) { Text("Отмена", color = appColors.alertForeDelete) }
                    Button(onClick = onSave,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = appColors.alertBtnBackG,
                            contentColor = appColors.alertBtnForeG
                        )) { Text("Сохранить") }
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 11. EditCountryDialog
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun EditCountryDialog(
    countryId: String,
    countryName: String,
    countryComment: String,
    onNameChange: (String) -> Unit,
    onCommentChange: (String) -> Unit,
    onPhotoSelect: () -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    appColors: AppColorScheme
) {
    Box(
        modifier = Modifier.fillMaxSize()
            .background(Color.Gray.copy(alpha = 0.3f))
            .clickable { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(0.9f)
                .clickable(enabled = false) { },
            shape = RoundedCornerShape(35.dp),
            colors = CardDefaults.cardColors(containerColor = appColors.alertBackG)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Редактировать страну $countryName",
                        fontWeight = FontWeight.Bold, fontSize = 18.sp,
                        modifier = Modifier.weight(1f))
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Default.Delete, contentDescription = "Удалить", tint = Color.Red)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text("Название страны", fontSize = 14.sp, color = Color.Black.copy(alpha = 0.7f))
                OutlinedTextField(value = countryName, onValueChange = onNameChange,
                    modifier = Modifier.fillMaxWidth(), singleLine = true)

                Spacer(modifier = Modifier.height(8.dp))

                Text("Комментарий к стране", fontSize = 14.sp, color = Color.Black.copy(alpha = 0.7f))
                OutlinedTextField(value = countryComment, onValueChange = onCommentChange,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp), maxLines = 8)

                Spacer(modifier = Modifier.height(12.dp))

                Box(
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Gray.copy(alpha = 0.1f))
                        .clickable { onPhotoSelect() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("Нажмите чтобы изменить фото", color = Color.Gray)
                }

                Spacer(modifier = Modifier.height(20.dp))

                Row(modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    OutlinedButton(onClick = onDismiss) { Text("Отмена") }
                    Button(onClick = onSave,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = appColors.alertBtnBackG,
                            contentColor = appColors.alertBtnForeG
                        )) { Text("Сохранить") }
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 12. ComplaintDialog
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun ComplaintDialog(
    text: String,
    onTextChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit,
    appColors: AppColorScheme
) {
    Box(
        modifier = Modifier.fillMaxSize()
            .background(Color.Gray.copy(alpha = 0.7f))
            .clickable { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(0.9f)
                .clickable(enabled = false) { },
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, Color.Black.copy(alpha = 0.3f))
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                Text("Пожалуйста, расскажите о проблеме",
                    fontSize = 14.sp, modifier = Modifier.padding(bottom = 8.dp))

                OutlinedTextField(value = text, onValueChange = onTextChange,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp, max = 230.dp),
                    maxLines = 15, placeholder = { Text("Опишите проблему...") })

                Spacer(modifier = Modifier.height(16.dp))
                Divider()
                Spacer(modifier = Modifier.height(16.dp))

                Row(modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    TextButton(onClick = onDismiss) { Text("Отмена", color = appColors.alertForeDelete) }
                    Button(onClick = onSubmit,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = appColors.alertBtnBackG,
                            contentColor = appColors.alertBtnForeG
                        )) { Text("Отправить \uD83D\uDEA8") }
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 13. FullscreenAvatarOverlay
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun FullscreenAvatarOverlay(
    bitmap: Bitmap,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier.fillMaxSize()
            .background(Color.Black)
            .clickable { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = "Аватар",
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            contentScale = ContentScale.Fit
        )
        Icon(
            Icons.Default.Close,
            contentDescription = "Закрыть",
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(16.dp)
                .size(32.dp)
                .clickable { onDismiss() },
            tint = Color.White
        )
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 14. RoadMapPreview
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun RoadMapPreview(
    appColors: AppColorScheme,
    onNavigate: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
            .clickable { onNavigate() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = appColors.roadMapBaseCellBackG)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("RoadMap", fontWeight = FontWeight.Bold,
                    color = appColors.roadMapBaseCellForeG, fontSize = 18.sp)
                Text("Мои цели и достижения",
                    color = appColors.roadMapBaseCellForeG.copy(alpha = 0.7f), fontSize = 12.sp)
            }
            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null,
                tint = appColors.roadMapBaseCellForeG)
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 15. OnboardingAlert
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun OnboardingAlert(
    text: String,
    modifier: Modifier = Modifier,
    width: Dp = 150.dp,
    height: Dp = 60.dp,
    onDismiss: () -> Unit
) {
    Box(
        modifier = modifier
            .width(width)
            .height(height)
            .background(Color.White, RoundedCornerShape(12.dp))
            .border(1.dp, Color.Black.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
            .clickable { onDismiss() }
            .padding(horizontal = 16.dp, vertical = 5.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(text, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color.Black)
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// УТИЛИТЫ
// ═══════════════════════════════════════════════════════════════════════════════

private fun String.toCellColor(): Color {
    return when (this) {
        "red" -> Color.Red
        "orange" -> Color(0xFFFF9800)
        "yellow" -> Color.Yellow
        "green" -> Color(0xFF4CAF50)
        "blue" -> Color(0xFF2196F3)
        "purple" -> Color(0xFF9C27B0)
        "pink" -> Color(0xFFE91E63)
        "gray" -> Color.Gray
        "cyan" -> Color(0xFF00BCD4)
        else -> Color(0xFF2196F3)
    }
}

private fun loadBitmapFromUri(context: Context, uri: Uri): Bitmap? {
    return try {
        val inputStream: InputStream? = context.contentResolver.openInputStream(uri)
        val bitmap = BitmapFactory.decodeStream(inputStream)
        inputStream?.close()
        bitmap
    } catch (e: Exception) {
        e.printStackTrace()
        null
    }
}

private fun checkWord(text: String): Boolean {
    // Простая проверка на недопустимые слова (можно расширить)
    if (text.length > 60) return false
    val forbiddenWords = listOf("badword", "spam", "xxx")
    return forbiddenWords.none { text.lowercase().contains(it) }
}

private fun countDaysSinceRegistration(dateString: String): String {
    if (dateString.isEmpty()) return "0 дней"
    return try {
        val formats = listOf(
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.getDefault()),
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.getDefault()),
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()),
            SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        )
        var date: Date? = null
        for (fmt in formats) {
            try {
                date = fmt.parse(dateString)
                if (date != null) break
            } catch (_: Exception) {}
        }
        if (date == null) return "0 дней"

        val diff = System.currentTimeMillis() - date.time
        val days = (diff / (1000 * 60 * 60 * 24)).toInt()
        val word = when {
            days % 10 == 1 && days % 100 != 11 -> "день"
            days % 10 in 2..4 && days % 100 !in 12..14 -> "дня"
            else -> "дней"
        }
        "$days $word"
    } catch (e: Exception) {
        "0 дней"
    }
}
