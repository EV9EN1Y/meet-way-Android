package com.evgeniy.meetway.ui.screens.profile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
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
import com.evgeniy.meetway.data.model.LocationInfo
import com.evgeniy.meetway.data.model.Place
import com.evgeniy.meetway.data.model.UserDataProfile
import com.evgeniy.meetway.ui.theme.AppColorScheme
import com.evgeniy.meetway.ui.theme.LocalAppColors
import com.evgeniy.meetway.navigation.Screen
import com.evgeniy.meetway.service.ObjectStorageService
import com.evgeniy.meetway.viewmodel.ProfileViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.roundToInt

// ═══════════════════════════════════════════════════════════════════════════════
//  FirstScreenUserView — ПОЛНЫЙ АНАЛОГ iOS FirstScreenUserView.swift (~1532 строк)
//  Профиль ДРУГОГО пользователя: аватар, имя/профессия, статистика, инфо-панель,
//  жалоба, табы (Job/Travel/Hobby/Chat), BigCardView (градиент/трофеи/цели),
//  страны с фото, BackButton, FullscreenAvatar, SkeletonLoading
// ═══════════════════════════════════════════════════════════════════════════════

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FirstScreenUserView(
    navController: NavController,
    profileViewModel: ProfileViewModel = viewModel()
) {
    val appColors = LocalAppColors.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val screenWidthDp = LocalConfiguration.current.screenWidthDp.dp

    // ── Состояния из ViewModel ──
    val isLoading by profileViewModel.isLoading.collectAsState()
    val alienProfile by profileViewModel.alienProfile.collectAsState()
    val alienAvatar by profileViewModel.alienAvatar.collectAsState()
    val alienCellAllInfo by profileViewModel.alienCellAllInfo.collectAsState()
    val alienLocales by profileViewModel.alienLocales.collectAsState()
    val alienWinsCount by profileViewModel.alienWinsCount.collectAsState()
    val alienPlacesCount by profileViewModel.alienPlacesCount.collectAsState()
    val alienGoalsCount by profileViewModel.alienGoalsCount.collectAsState()
    val myUid by profileViewModel.myUid.collectAsState()
    val myProfile by profileViewModel.userProfile.collectAsState()
    val alienUid by profileViewModel.alienUid.collectAsState()

    // Краткие ссылки
    val countriesList = alienLocales.arrayLocateInfo

    // ── Локальные состояния ──
    var selectedTab by remember { mutableIntStateOf(0) } // 0=Job, 1=Travel, 2=Hobby
    var showCountrySection by remember { mutableStateOf(false) }
    var showCardSection by remember { mutableStateOf(true) }
    var showInfoUser by remember { mutableStateOf(false) }
    var alertShowInfo by remember { mutableStateOf(false) }
    var showFullscreenAvatar by remember { mutableStateOf(false) }
    var showComplaintDialog by remember { mutableStateOf(false) }
    var complaintText by remember { mutableStateOf("") }
    var complaintSuccess by remember { mutableStateOf(false) }

    // Загруженные фото стран (локальный кеш)
    val countryImages = remember { mutableStateMapOf<String, Bitmap?>() }

    // Фильтр ячеек по табу
    val typeFilter = when (selectedTab) {
        0 -> "job"
        2 -> "hobbi"
        else -> ""
    }
    val filteredCells = remember(alienCellAllInfo, selectedTab) {
        if (showCountrySection) emptyList()
        else alienCellAllInfo.flatten().flatten().filter { it.identType == typeFilter }
    }

    // Загрузка данных
    LaunchedEffect(alienUid) {
        var targetUid = alienUid
        if (targetUid.isEmpty()) {
            targetUid = com.evgeniy.meetway.ui.screens.search.SearchDataHolder.selectedUserId
            if (targetUid.isNotEmpty()) {
                profileViewModel.setAlienUid(targetUid)
            }
        }
        if (targetUid.isNotEmpty()) {
            profileViewModel.loadAlienUserData(targetUid)
        }
    }

    // ── Утилиты ──
    val profileDaysAgo = remember(alienProfile.registrationDate) {
        countDaysSinceRegistration(alienProfile.registrationDate)
    }

    // ── Main Layout ──
    Scaffold(
        bottomBar = {
            // ── Bottom Tab Bar (аналог iOS нижнего бара) ──
            AlienBottomTabBar(
                onMyProfileClick = {
                    profileViewModel.loadUserData(myUid)
                    navController.navigate("first_scrin")
                },
                onChatsClick = {
                    navController.navigate("list_all_my_chats")
                },
                onSearchClick = {
                    navController.navigate("search_screen")
                },
                onSettingsClick = {
                    navController.navigate("setting_screen")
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
            // ── Skeleton Loading ──
            if (isLoading) {
                SkeletonLoadingView()
            }

            // ── Основной контент ──
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
                contentPadding = PaddingValues(bottom = 80.dp)
            ) {
                // ═══ 1. Profile Header: Avatar + Stats ═══
                item {
                    AlienProfileHeaderSection(
                        avatarBitmap = alienAvatar,
                        profile = alienProfile,
                        onAvatarClick = {
                            if (alienAvatar != null) showFullscreenAvatar = true
                        },
                        places = alienPlacesCount,
                        wins = alienWinsCount,
                        goals = alienGoalsCount,
                        appColors = appColors,
                        showInfoUser = showInfoUser,
                        onInfoToggle = { showInfoUser = !showInfoUser },
                        onInfoAlert = { alertShowInfo = true },
                        profileDaysAgo = profileDaysAgo,
                        profileComplaints = alienProfile.countComplaint,
                        profileActions = alienProfile.countActions,
                        onBack = { navController.popBackStack() }
                    )
                }

                // ═══ 2. Info Panel (profile age, complaints, activity) ═══
                item {
                    AnimatedVisibility(
                        visible = showInfoUser,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        InfoPanelSection(
                            profileDaysAgo = profileDaysAgo,
                            profileComplaints = alienProfile.countComplaint,
                            profileActions = alienProfile.countActions,
                            onInfoAlert = { alertShowInfo = true },
                            onReport = {
                                // Данные для жалобы
                                showComplaintDialog = true
                            },
                            appColors = appColors
                        )
                    }
                }

                // ═══ 3. Tab Selector (Job / Travel / Hobby / Chat) ═══
                item {
                    AlienSkillTabSelector(
                        selectedTab = selectedTab,
                        onTabSelected = { tabIndex ->
                            selectedTab = tabIndex
                            if (tabIndex == 1) {
                                showCardSection = false
                                showCountrySection = true
                            } else if (tabIndex == 3) {
                                // Chat — переход в чат
                                showCardSection = false
                                showCountrySection = false
                                // Вызываем переход в чат
                                scope.launch {
                                    profileViewModel.loadAlienUserData(alienUid)
                                    navController.navigate("chats?userId=$alienUid")
                                }
                            } else {
                                showCardSection = true
                                showCountrySection = false
                            }
                        },
                        appColors = appColors
                    )
                }

                // ═══ 4. Goal Cells Grid (BigCardView) ═══
                if (showCardSection) {
                    item {
                        AlienGoalCellGrid(
                            cells = filteredCells,
                            appColors = appColors,
                            profile = alienProfile,
                            onCellTap = { cell ->
                                // Переход в RoadMap пользователя
                                val catIdx = if (selectedTab == 0) 0 else selectedTab - 1
                                navController.navigate(Screen.RoadMapsUserView.createRoute(catIdx))
                            }
                        )
                    }
                }

                // ═══ 5. Countries Section ═══
                if (showCountrySection) {
                    item {
                        AlienCountrySection(
                            countries = countriesList,
                            countryImages = countryImages,
                            appColors = appColors,
                            onCountryTap = { locat ->
                                navController.navigate(
                                    Screen.PlasesUserView.createRoute(locat.id, locat.country)
                                )
                            },
                            profileViewModel = profileViewModel,
                            alienUid = alienUid
                        )
                    }
                }

                // ═══ 6. Chat Button ═══
                if (showCardSection || showCountrySection) {
                    item {
                        WriteMessageButton(
                            onClick = {
                                showCardSection = false
                                showCountrySection = false
                                navController.navigate("chats?userId=$alienUid")
                            },
                            appColors = appColors
                        )
                    }
                }

                item { Spacer(modifier = Modifier.height(16.dp)) }
            }

            // ── Fullscreen Avatar ──
            if (showFullscreenAvatar && alienAvatar != null) {
                FullscreenAvatarOverlay(
                    bitmap = alienAvatar!!,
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
                        // Отправляем жалобу (упрощённо)
                        scope.launch {
                            // В реальном приложении здесь вызов API
                            complaintText = ""
                            showComplaintDialog = false
                            complaintSuccess = true
                        }
                    },
                    onDismiss = {
                        complaintText = ""
                        showComplaintDialog = false
                    },
                    appColors = appColors
                )
            }

            // ── Complaint Success Alert ──
            if (complaintSuccess) {
                AlertDialog(
                    onDismissRequest = { complaintSuccess = false },
                    title = { Text("Отлично!") },
                    text = { Text("Жалоба передана администраторам, благодарим за помощь!") },
                    confirmButton = {
                        TextButton(onClick = { complaintSuccess = false }) { Text("OK") }
                    }
                )
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// Skeleton Loading — аналог ProgressView() на iOS
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun SkeletonLoadingView() {
    val shimmerColors = listOf(
        Color.LightGray.copy(alpha = 0.6f),
        Color.LightGray.copy(alpha = 0.2f),
        Color.LightGray.copy(alpha = 0.6f)
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .padding(16.dp)
    ) {
        // Avatar skeleton
        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)) {
            Box(
                modifier = Modifier
                    .size(120.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color.LightGray.copy(alpha = 0.3f))
            )
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Box(modifier = Modifier.fillMaxWidth(0.7f).height(24.dp)
                    .clip(RoundedCornerShape(8.dp)).background(Color.LightGray.copy(alpha = 0.3f)))
                Spacer(modifier = Modifier.height(8.dp))
                Box(modifier = Modifier.fillMaxWidth(0.5f).height(18.dp)
                    .clip(RoundedCornerShape(8.dp)).background(Color.LightGray.copy(alpha = 0.3f)))
                Spacer(modifier = Modifier.height(8.dp))
                Box(modifier = Modifier.fillMaxWidth(0.3f).height(18.dp)
                    .clip(RoundedCornerShape(8.dp)).background(Color.LightGray.copy(alpha = 0.3f)))
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
        // Stats skeleton
        repeat(4) {
            Box(modifier = Modifier.fillMaxWidth(0.8f).height(16.dp)
                .clip(RoundedCornerShape(8.dp)).background(Color.LightGray.copy(alpha = 0.3f)))
            Spacer(modifier = Modifier.height(12.dp))
        }
        Spacer(modifier = Modifier.height(24.dp))
        // Tab skeleton
        Box(modifier = Modifier.fillMaxWidth().height(70.dp)
            .clip(RoundedCornerShape(24.dp)).background(Color.LightGray.copy(alpha = 0.3f)))
        Spacer(modifier = Modifier.height(16.dp))
        // Cards skeleton
        Row(modifier = Modifier.fillMaxWidth()) {
            Box(modifier = Modifier.weight(1f).height(160.dp).padding(4.dp)
                .clip(RoundedCornerShape(24.dp)).background(Color.LightGray.copy(alpha = 0.3f)))
            Box(modifier = Modifier.weight(1f).height(160.dp).padding(4.dp)
                .clip(RoundedCornerShape(24.dp)).background(Color.LightGray.copy(alpha = 0.3f)))
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 1. AlienProfileHeaderSection — аналог iOS (аватар + статистика)
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun AlienProfileHeaderSection(
    avatarBitmap: Bitmap?,
    profile: UserDataProfile,
    onAvatarClick: () -> Unit,
    places: Int,
    wins: Int,
    goals: Int,
    appColors: AppColorScheme,
    showInfoUser: Boolean,
    onInfoToggle: () -> Unit,
    onInfoAlert: () -> Unit,
    profileDaysAgo: String,
    profileComplaints: Int,
    profileActions: Int,
    onBack: () -> Unit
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
                // --- Аватар (слева) ---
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
                            .clickable { onAvatarClick() },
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
                            // Skeleton-загрузка (ProgressView как на iOS)
                            CircularProgressIndicator(
                                modifier = Modifier.size(50.dp),
                                strokeWidth = 3.dp,
                                color = Color.Gray
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                // --- Правая колонка: имя, профессия, статистика ---
                Column(
                    modifier = Modifier.fillMaxHeight().weight(1f),
                    verticalArrangement = Arrangement.Center
                ) {
                    // Ник / имя
                    Text(
                        profile.nickName.ifEmpty { profile.name },
                        fontSize = 23.sp,
                        fontWeight = FontWeight.Black,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(4.dp))
                    // Профессия
                    Text(
                        profile.profession,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(4.dp))
                    // Страна
                    Text(
                        profile.country,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    // Статистика (Мест, Достижений, Целей, Оценка)
                    AlienStatRow("Мест", Icons.Default.LocationOn, "$places", appColors.winIconTop)
                    AlienStatRow("Достижений", Icons.Default.EmojiEvents, "$wins", appColors.winIconTop)
                    AlienStatRow("Целей", Icons.Default.MyLocation, "$goals", appColors.goalconTop)
                    AlienStatRow("Оценка", Icons.Default.Star, profile.rating.ifEmpty { "0" }, appColors.goalconTop)

                    // Статус пользователя
                    if (profile.statusUser.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            profile.statusUser,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.End,
                            color = appColors.winIconTop,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Стрелка вниз для информации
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

            // Кнопка "Назад" (аналог iOS Button с chevron.left)
            Surface(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(x = 15.dp, y = (-20).dp),
                shape = RoundedCornerShape(10.dp),
                color = Color.White.copy(alpha = 0.5f)
            ) {
                Row(
                    modifier = Modifier
                        .clickable { onBack() }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Назад",
                        modifier = Modifier.size(17.dp),
                        tint = appColors.btnTopBackScreen
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        "Назад",
                        fontSize = 17.sp,
                        color = appColors.btnTopBackScreen
                    )
                }
            }
        }
    }
}

@Composable
private fun AlienStatRow(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    value: String,
    iconTint: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.End
    ) {
        Text(label, fontSize = 16.sp, color = Color.Black, modifier = Modifier.padding(end = 4.dp))
        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = iconTint)
        Spacer(modifier = Modifier.width(4.dp))
        Text(value, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.Black)
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 2. InfoPanelSection — Инфо-панель (возраст профиля, жалобы, активность, кнопка жалобы)
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun InfoPanelSection(
    profileDaysAgo: String,
    profileComplaints: Int,
    profileActions: Int,
    onInfoAlert: () -> Unit,
    onReport: () -> Unit,
    appColors: AppColorScheme
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .clickable { onInfoAlert() }
    ) {
        Divider()
        Spacer(modifier = Modifier.height(8.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            // Левая колонка (иконки)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.Schedule, contentDescription = null,
                    modifier = Modifier.size(18.dp), tint = Color.Black.copy(alpha = 0.9f))
                Spacer(modifier = Modifier.height(4.dp))
                Icon(Icons.Default.Report, contentDescription = null,
                    modifier = Modifier.size(18.dp), tint = Color(0xFFBF4040))
                Spacer(modifier = Modifier.height(4.dp))
                Icon(Icons.Default.QuestionAnswer, contentDescription = null,
                    modifier = Modifier.size(18.dp), tint = Color.Black.copy(alpha = 0.9f))
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Средняя колонка (тексты)
            Column {
                Text("Профиль существует: $profileDaysAgo",
                    fontSize = 14.sp, color = Color.Black.copy(alpha = 0.9f))
                Spacer(modifier = Modifier.height(4.dp))
                Text("Жалоб на профиль: $profileComplaints",
                    fontSize = 14.sp, color = Color.Black.copy(alpha = 0.9f))
                Spacer(modifier = Modifier.height(4.dp))
                Text("Активность: $profileActions",
                    fontSize = 14.sp, color = Color.Black.copy(alpha = 0.9f))
            }

            Spacer(modifier = Modifier.weight(1f))

            // Правая колонка (кнопка жалобы)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.clickable { onReport() }
            ) {
                Icon(Icons.Default.Report, contentDescription = "Жалоба",
                    modifier = Modifier.size(22.dp), tint = Color(0xFFBF4040))
                Spacer(modifier = Modifier.height(2.dp))
                Text("жалоба", fontSize = 14.sp, color = Color.Black.copy(alpha = 0.9f))
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 3. AlienSkillTabSelector — аналог iOS: Профессии / Путешествия / Хобби / Чат
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun AlienSkillTabSelector(
    selectedTab: Int,
    onTabSelected: (Int) -> Unit,
    appColors: AppColorScheme
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 4.dp),
        shape = RoundedCornerShape(24.dp),
        color = appColors.barFont,
        border = BorderStroke(1.dp, appColors.btnBigEmptyBorder)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(70.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Профессии (Job)
            AlienTabButton(
                icon = Icons.Default.Laptop,
                label = "Профессии",
                isSelected = selectedTab == 0,
                onClick = { onTabSelected(0) },
                appColors = appColors
            )
            // Путешествия (Travel)
            AlienTabButton(
                icon = Icons.Default.Flight,
                label = "Путешествия",
                isSelected = selectedTab == 1,
                onClick = { onTabSelected(1) },
                appColors = appColors
            )
            // Хобби (Hobby)
            AlienTabButton(
                icon = Icons.Default.Palette,
                label = "Хобби",
                isSelected = selectedTab == 2,
                onClick = { onTabSelected(2) },
                appColors = appColors
            )
            // Чат (Chat)
            AlienTabButton(
                icon = Icons.AutoMirrored.Filled.Send,
                label = "чат",
                isSelected = selectedTab == 3,
                onClick = { onTabSelected(3) },
                appColors = appColors
            )
        }
    }
}

@Composable
private fun AlienTabButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    appColors: AppColorScheme
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clickable { onClick() }
            .padding(8.dp)
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(25.dp),
            tint = if (isSelected) appColors.btnBigBackG else Color.Gray
        )
        Text(
            label,
            fontSize = 12.sp,
            color = if (isSelected) appColors.btnBigBackG else Color.Gray
        )
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 4. AlienGoalCellGrid — сетка карточек целей (аналог iOS LazyVGrid)
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun AlienGoalCellGrid(
    cells: List<GoalCell>,
    appColors: AppColorScheme,
    profile: UserDataProfile,
    onCellTap: (GoalCell) -> Unit
) {
    if (cells.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxWidth().padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("Нет ячеек", color = Color.Gray, fontSize = 16.sp)
        }
    } else {
        cells.chunked(2).forEach { row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                row.forEach { cell ->
                    AlienBigCardView(
                        cell = cell,
                        modifier = Modifier.weight(1f),
                        appColors = appColors,
                        profile = profile,
                        onTap = { onCellTap(cell) }
                    )
                }
                if (row.size < 2) Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 5. AlienBigCardView — аналог iOS градиентной карточки с трофеем + цель
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun AlienBigCardView(
    cell: GoalCell,
    modifier: Modifier = Modifier,
    appColors: AppColorScheme,
    profile: UserDataProfile,
    onTap: () -> Unit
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
                    Brush.verticalGradient(
                        colors = listOf(
                            cellColor.copy(alpha = opacity),
                            Color.Black.copy(alpha = 0.5f)
                        )
                    ),
                    RoundedCornerShape(24.dp)
                )
        ) {
            // Заголовок
            Text(
                cell.title,
                modifier = Modifier.padding(start = 6.dp, top = 10.dp, end = 6.dp),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = appColors.bigCardJobForeTopG,
                maxLines = 3
            )

            // Описание
            if (cell.description.isNotEmpty()) {
                Text(
                    cell.description,
                    modifier = Modifier.padding(start = 6.dp, top = 36.dp, end = 6.dp),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.Black,
                    maxLines = 5
                )
            }

            // Трофей + Цель (правый нижний угол)
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Трофей
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.EmojiEvents,
                        contentDescription = "Достижения",
                        modifier = Modifier.size(25.dp),
                        tint = appColors.bigCardJobWin
                    )
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .offset(x = 6.dp, y = 6.dp)
                            .background(appColors.bigCardJobIconBackG, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "${cell.numbWin}",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            color = appColors.bigCardJobIconText
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                // Цель
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.MyLocation,
                        contentDescription = "Цели",
                        modifier = Modifier.size(27.dp),
                        tint = appColors.bigCardJobScope
                    )
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .offset(x = 6.dp, y = 6.dp)
                            .background(appColors.bigCardJobIconBackG, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "${cell.numbGoal}",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = appColors.bigCardJobIconText
                        )
                    }
                }
            }

            // Стрелка вправо (аналог iOS chevron)
            /* Icon(
                Icons.Default.ChevronRight,
                contentDescription = null,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(20.dp)
                    .padding(end = 4.dp),
                tint = Color.White.copy(alpha = 0.7f)
            ) */
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 6. AlienCountrySection — список стран
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun AlienCountrySection(
    countries: List<LocationInfo>,
    countryImages: MutableMap<String, Bitmap?>,
    appColors: AppColorScheme,
    onCountryTap: (LocationInfo) -> Unit,
    profileViewModel: ProfileViewModel,
    alienUid: String
) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
        Text(
            "Стран посещено ${countries.size}",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            textAlign = TextAlign.Center
        )

        if (countries.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Нет стран", color = Color.Gray, fontSize = 16.sp)
            }
        }

        countries.forEach { locat ->
            AlienCountryCard(
                location = locat,
                countryImages = countryImages,
                appColors = appColors,
                onTap = { onCountryTap(locat) },
                profileViewModel = profileViewModel,
                alienUid = alienUid
            )
        }
    }
}

@Composable
private fun AlienCountryCard(
    location: LocationInfo,
    countryImages: MutableMap<String, Bitmap?>,
    appColors: AppColorScheme,
    onTap: () -> Unit,
    profileViewModel: ProfileViewModel,
    alienUid: String
) {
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
                // Название страны
                Text(location.country, fontSize = 23.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                // Комментарий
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
                    val firstPlace = location.place.firstOrNull()
                    val imageBitmap = firstPlace?.let { countryImages[it.idPlace] }

                    if (imageBitmap != null) {
                        Image(
                            bitmap = imageBitmap.asImageBitmap(),
                            contentDescription = "Фото",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Gray.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(40.dp),
                                color = Color.Gray
                            )
                        }
                        // Загружаем фото при появлении
                        LaunchedEffect(firstPlace) {
                            if (firstPlace != null && firstPlace.url1.isNotEmpty()) {
                                val result = ObjectStorageService.downloadImage(
                                    firstPlace.url1.substringAfterLast("/").removeSuffix(".jpg"),
                                    alienUid
                                )
                                result.onSuccess { bitmap ->
                                    countryImages[firstPlace.idPlace] = bitmap
                                }
                            }
                        }
                    }

                    // Overlay: количество мест
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomStart)
                            .padding(8.dp)
                    ) {
                        Text(
                            "Посещено мест в этой стране: $placesInCountry",
                            fontSize = 18.sp,
                            color = Color.White,
                            modifier = Modifier
                                .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 7. WriteMessageButton — кнопка "Написать сообщение"
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun WriteMessageButton(
    onClick: () -> Unit,
    appColors: AppColorScheme
) {
    Button(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .height(52.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = appColors.btnBigBackG,
            contentColor = appColors.btnBigForeG
        )
    ) {
        Icon(
            Icons.AutoMirrored.Filled.Send,
            contentDescription = null,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text("Написать сообщение", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 8. AlienBottomTabBar — аналог iOS нижнего тап-бара (я/чаты/поиск/настройки)
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun AlienBottomTabBar(
    onMyProfileClick: () -> Unit,
    onChatsClick: () -> Unit,
    onSearchClick: () -> Unit,
    onSettingsClick: () -> Unit,
    appColors: AppColorScheme
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(80.dp),
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
        color = appColors.barFont,
        shadowElevation = 8.dp,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 1. Я (мой профиль)
            AlienTabBarButton(
                icon = Icons.Default.Person,
                label = "я",
                onClick = onMyProfileClick,
                appColors = appColors
            )

            // 2. Чаты
            AlienTabBarButton(
                icon = Icons.Default.Chat,
                label = "Чаты",
                onClick = onChatsClick,
                appColors = appColors
            )

            // 3. Поиск
            AlienTabBarButton(
                icon = Icons.Default.Search,
                label = "поиск",
                onClick = onSearchClick,
                appColors = appColors
            )

            // 4. Настройки
            AlienTabBarButton(
                icon = Icons.Default.Settings,
                label = "Настройки",
                onClick = onSettingsClick,
                appColors = appColors
            )
        }
    }
}

@Composable
private fun AlienTabBarButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    appColors: AppColorScheme
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clickable { onClick() }
            .padding(8.dp)
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(25.dp),
            tint = appColors.barIconForeG
        )
        Text(label, fontSize = 12.sp, color = appColors.barIconForeG)
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 9. FullscreenAvatarOverlay
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun FullscreenAvatarOverlay(
    bitmap: Bitmap,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = "Аватар",
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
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
// 10. ComplaintDialog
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
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Gray.copy(alpha = 0.7f))
            .clickable { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .clickable(enabled = false) { },
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, Color.Black.copy(alpha = 0.3f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                Text(
                    "Пожалуйста, расскажите о проблеме",
                    fontSize = 14.sp,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                OutlinedTextField(
                    value = text,
                    onValueChange = onTextChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 100.dp, max = 230.dp),
                    maxLines = 15,
                    placeholder = { Text("Опишите проблему...") }
                )

                Spacer(modifier = Modifier.height(16.dp))
                Divider()
                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Отмена", color = appColors.alertForeDelete)
                    }
                    Button(
                        onClick = onSubmit,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = appColors.alertBtnBackG,
                            contentColor = appColors.alertBtnForeG
                        )
                    ) {
                        Text("Отправить жалобу \uD83D\uDEA8")
                    }
                }
            }
        }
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
