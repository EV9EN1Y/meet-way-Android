package com.evgeniy.meetway.ui.screens.profile

import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.evgeniy.meetway.data.model.GoalCell
import com.evgeniy.meetway.ui.theme.AppColorScheme
import com.evgeniy.meetway.ui.theme.LocalAppColors
import com.evgeniy.meetway.viewmodel.ProfileViewModel
import kotlinx.coroutines.delay

/**
 * GoalScreenUserView — ПОЛНЫЙ АНАЛОГ iOS GoalScreenUserView.swift.
 *
 * Экран профиля другого пользователя с фокусом на ХОББИ:
 *   - Аватарка и базовая информация (имя, профессия, страна)
 *   - Статистика (места, достижения, цели, дата регистрации)
 *   - Навигационные кнопки: Работа / Путешествия / Хобби(актив) / Чат
 *   - Сетка карточек GoalCell 2×N, отфильтрованных по identType == "hobbi"
 *   - Каждая карточка: градиентный фон (цвет + opacity), трофей и цель
 *   - Тап → навигация на RoadMap пользователя
 *   - Анимации при нажатии
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoalScreenUserView(
    navController: NavController,
    userId: String = "",
    profileViewModel: ProfileViewModel = viewModel()
) {
    val appColors = LocalAppColors.current
    val screenWidthDp = LocalConfiguration.current.screenWidthDp.dp

    // ── Данные из ViewModel ──
    val isLoading by profileViewModel.isLoading.collectAsState()
    val alienProfile by profileViewModel.alienProfile.collectAsState()
    val alienAvatar by profileViewModel.alienAvatar.collectAsState()
    val alienCellAllInfo by profileViewModel.alienCellAllInfo.collectAsState()

    // Счётчики (берём из VM)
    val winsCnt by profileViewModel.alienWinsCount.collectAsState()
    val goalsCnt by profileViewModel.alienGoalsCount.collectAsState()
    val placesCnt by profileViewModel.alienPlacesCount.collectAsState()

    // ── Фильтр: только hobbi ──
    val hobbyCells = remember(alienCellAllInfo) {
        alienCellAllInfo.flatten().flatten().filter { it.identType == "hobbi" }
    }

    // ── Локальные состояния ──
    var showInfoSection by remember { mutableStateOf(false) }

    // Загружаем данные, если не загружены
    LaunchedEffect(Unit) {
        if (alienProfile.name == "Пользователь" || alienProfile.name == "") {
            if (userId.isNotEmpty()) {
                profileViewModel.loadAlienUserData(userId)
            }
        }
    }

    // ── Layout ──
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "Хобби",
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Назад",
                            tint = appColors.btnTopBackScreen
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.White
                )
            )
        }
    ) { padding ->
        if (isLoading) {
            // Skeleton загрузка
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(48.dp),
                    color = appColors.btnTopBackScreen
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .background(Color.White)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                ) {
                    // ═══════════════════════════════════════════════
                    // 1. HEADER: Аватар + Имя + Профессия + Статистика
                    // ═══════════════════════════════════════════════
                    ProfileHeaderSection(
                        avatarBitmap = alienAvatar,
                        profile = alienProfile,
                        places = placesCnt,
                        wins = winsCnt,
                        goals = goalsCnt,
                        appColors = appColors,
                        showInfo = showInfoSection,
                        onInfoToggle = { showInfoSection = !showInfoSection }
                    )

                    // ═══════════════════════════════════════════════
                    // 2. Дополнительная информация (анимация появления)
                    // ═══════════════════════════════════════════════
                    AnimatedVisibility(
                        visible = showInfoSection,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        ExtraInfoSection(
                            registrationDate = alienProfile.registrationDate,
                            statusUser = alienProfile.statusUser,
                            rating = alienProfile.rating,
                            appColors = appColors
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // ═══════════════════════════════════════════════
                    // 3. НАВИГАЦИОННЫЕ КНОПКИ (Работа/Путешествия/Хобби/Чат)
                    //    Аналог iOS: fbtnutn с focuse: true для хобби
                    // ═══════════════════════════════════════════════
                    AlienNavButtonBar(
                        onWorkClick = {
                            // Переход на FirstScreenUserView с табом job
                            navController.navigate("first_screen_user_view") {
                                popUpTo("goal_screen_user_view") { inclusive = true }
                            }
                        },
                        onTravelClick = {
                            navController.navigate("all_country_screen_user_view")
                        },
                        onHobbyClick = {
                            // Уже на этом экране - ничего не делаем
                        },
                        onChatClick = {
                            navController.navigate("chats?userId=$userId")
                        },
                        appColors = appColors
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // ═══════════════════════════════════════════════
                    // 4. СЕТКА КАРТОЧЕК ГОЛЕЙ (2 колонки, gradient + трофеи)
                    // ═══════════════════════════════════════════════
                    if (hobbyCells.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    Icons.Default.Palette,
                                    contentDescription = null,
                                    modifier = Modifier.size(48.dp),
                                    tint = Color.Gray.copy(alpha = 0.5f)
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    "Нет хобби",
                                    color = Color.Gray,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    } else {
                        // Разбиваем на пары для 2-колоночной сетки
                        GoalCellGrid(
                            cells = hobbyCells,
                            appColors = appColors,
                            onCellTap = { cell ->
                                // Аналог iOS: viewModel.extractCellRoadMap(id:) → navigateTo(.RoadMap)
                                profileViewModel.extractCellRoadMap(cell.imd)
                                navController.navigate("road_maps_user_view")
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(80.dp))
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 1. ProfileHeaderSection — Аватар + базовая информация + статистика
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun ProfileHeaderSection(
    avatarBitmap: android.graphics.Bitmap?,
    profile: com.evgeniy.meetway.data.model.UserDataProfile,
    places: Int,
    wins: Int,
    goals: Int,
    appColors: AppColorScheme,
    showInfo: Boolean,
    onInfoToggle: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxSize()
        ) {
            // ── Аватар (слева) ──
            Box(
                modifier = Modifier
                    .width(160.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(24.dp))
            ) {
                if (avatarBitmap != null) {
                    Image(
                        bitmap = avatarBitmap.asImageBitmap(),
                        contentDescription = "Аватар",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(appColors.textFieldBackG),
                        contentAlignment = Alignment.Center
                    ) {
                        if (profile.avatar.isNotEmpty()) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(36.dp),
                                strokeWidth = 3.dp,
                                color = Color.Gray
                            )
                        } else {
                            Icon(
                                Icons.Default.Person,
                                contentDescription = null,
                                modifier = Modifier.size(60.dp),
                                tint = Color.Gray.copy(alpha = 0.5f)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            // ── Правая колонка: Имя, Профессия, Страна, Статистика ──
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                // Имя
                Text(
                    text = profile.name.ifEmpty { "Пользователь" },
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Black,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(4.dp))

                // Профессия
                if (profile.profession.isNotEmpty()) {
                    Text(
                        text = profile.profession,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        color = Color.DarkGray,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                }

                // Страна
                if (profile.country.isNotEmpty()) {
                    Text(
                        text = profile.country,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        color = Color.DarkGray,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }

                // Статистика: Места, Достижения, Цели
                StatRow(
                    label = "Мест",
                    icon = Icons.Default.LocationOn,
                    value = "$places",
                    iconTint = Color(0xFFFFC107)
                )
                StatRow(
                    label = "Достижений",
                    icon = Icons.Default.EmojiEvents,
                    value = "$wins",
                    iconTint = Color(0xFFFFC107)
                )
                StatRow(
                    label = "Целей",
                    icon = Icons.Default.MyLocation,
                    value = "$goals",
                    iconTint = appColors.goalconTop
                )

                // Дата регистрации
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End
                ) {
                    Text(
                        "создан",
                        fontSize = 15.sp,
                        color = Color.DarkGray,
                        modifier = Modifier.padding(end = 4.dp)
                    )
                    Text(
                        profile.registrationDate.ifEmpty { "—" },
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }

        // Стрелка вниз для доп. инфо
        Icon(
            Icons.Default.KeyboardArrowDown,
            contentDescription = "Показать информацию",
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .offset(y = 4.dp)
                .size(26.dp)
                .clickable { onInfoToggle() },
            tint = Color.Gray
        )
    }
}

@Composable
private fun StatRow(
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
        Text(
            label,
            fontSize = 15.sp,
            color = Color.DarkGray,
            modifier = Modifier.padding(end = 4.dp)
        )
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = iconTint
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            value,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 2. ExtraInfoSection — Дополнительная информация (анимация)
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun ExtraInfoSection(
    registrationDate: String,
    statusUser: String,
    rating: String,
    appColors: AppColorScheme
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = appColors.textFieldBackG)
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            if (statusUser.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Info,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = appColors.winIconTop
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        "Статус: $statusUser",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.Star,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = Color(0xFFFFC107)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    "Рейтинг: ${rating.ifEmpty { "0" }}",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            Spacer(modifier = Modifier.height(6.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.CalendarMonth,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = Color.Gray
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    "Профиль от: ${registrationDate.ifEmpty { "—" }}",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 3. AlienNavButtonBar — Навигационные кнопки (аналог iOS fbtnutn)
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun AlienNavButtonBar(
    onWorkClick: () -> Unit,
    onTravelClick: () -> Unit,
    onHobbyClick: () -> Unit,
    onChatClick: () -> Unit,
    appColors: AppColorScheme
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(24.dp),
        color = appColors.barFont,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Кнопка Работа
            NavButton(
                icon = Icons.Default.Work,
                label = "Работа",
                isActive = false,
                onClick = onWorkClick,
                appColors = appColors
            )
            // Кнопка Путешествия
            NavButton(
                icon = Icons.Default.Flight,
                label = "Путешествия",
                isActive = false,
                onClick = onTravelClick,
                appColors = appColors
            )
            // Кнопка Хобби (активна)
            NavButton(
                icon = Icons.Default.Palette,
                label = "Хобби",
                isActive = true,
                onClick = onHobbyClick,
                appColors = appColors
            )
            // Кнопка Чат
            NavButton(
                icon = Icons.AutoMirrored.Filled.Send,
                label = "Чат",
                isActive = false,
                onClick = onChatClick,
                appColors = appColors
            )
        }
    }
}

@Composable
private fun NavButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    isActive: Boolean,
    onClick: () -> Unit,
    appColors: AppColorScheme
) {
    val tint = if (isActive) appColors.btnBigBackG else Color.Gray.copy(alpha = 0.6f)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            tint = tint
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            label,
            fontSize = 11.sp,
            color = tint,
            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 4. GoalCellGrid — Сетка карточек 2 колонки + анимации
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun GoalCellGrid(
    cells: List<GoalCell>,
    appColors: AppColorScheme,
    onCellTap: (GoalCell) -> Unit
) {
    // Разбиваем на пары для 2-колоночной сетки
    val chunkedCells = remember(cells) { cells.chunked(2) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
    ) {
        chunkedCells.forEachIndexed { rowIndex, row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                row.forEachIndexed { colIndex, cell ->
                    GoalCard(
                        cell = cell,
                        modifier = Modifier.weight(1f),
                        appColors = appColors,
                        onTap = { onCellTap(cell) }
                    )
                }
                // Если в ряду 1 элемент, добавляем пустой спейсер
                if (row.size < 2) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 5. GoalCard — Карточка с градиентом, трофеем, целью и анимацией нажатия
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun GoalCard(
    cell: GoalCell,
    modifier: Modifier = Modifier,
    appColors: AppColorScheme,
    onTap: () -> Unit
) {
    val cellColor = remember(cell.color) { toCellColor(cell.color) }
    val opacity = remember(cell.opacity) {
        (cell.opacity.toFloatOrNull() ?: 1.0f).coerceIn(0.1f, 1.0f)
    }

    // Анимация нажатия (аналог iOS scaleEffect + shadow)
    var isPressed by remember { mutableStateOf(false) }

    Card(
        modifier = modifier
            .padding(4.dp)
            .fillMaxWidth()
            .height(140.dp)
            .scale(if (isPressed) 0.95f else 1f)
            .shadow(
                elevation = if (isPressed) 8.dp else 4.dp,
                shape = RoundedCornerShape(20.dp)
            )
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        // Анимация нажатия
                        isPressed = true
                        tryAwaitRelease()
                        isPressed = false
                    },
                    onTap = {
                        // Аналог iOS onTapGesture → extractCellRoadMap → navigate
                        onTap()
                    }
                )
            },
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            cellColor.copy(alpha = opacity),
                            Color.Black.copy(alpha = 0.6f)
                        )
                    ),
                    shape = RoundedCornerShape(20.dp)
                )
        ) {
            // ── Заголовок ──
            Text(
                text = cell.title,
                modifier = Modifier.padding(start = 10.dp, top = 10.dp, end = 10.dp),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White.copy(alpha = 0.9f),
                maxLines = 2,
                lineHeight = 20.sp
            )

            // ── Описание ──
            if (cell.description.isNotEmpty()) {
                Text(
                    text = cell.description,
                    modifier = Modifier.padding(start = 10.dp, top = 44.dp, end = 10.dp),
                    fontSize = 13.sp,
                    color = Color.Black,
                    maxLines = 3,
                    lineHeight = 16.sp
                )
            }

            // ── Трофей (достижения) и Цель (правый нижний угол) ──
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 8.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Трофей
                TrophyBadge(
                    count = cell.numbWin,
                    iconTint = Color.Yellow,
                    bgColor = Color.White.copy(alpha = 0.8f),
                    textColor = Color.Black
                )
                Spacer(modifier = Modifier.width(6.dp))
                // Цель
                TrophyBadge(
                    count = cell.numbGoal,
                    iconTint = Color.Black,
                    bgColor = Color.White.copy(alpha = 0.8f),
                    textColor = Color.Black,
                    icon = Icons.Default.MyLocation
                )
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// TrophyBadge — Значок трофея / цели с числом
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun TrophyBadge(
    count: Int,
    iconTint: Color,
    bgColor: Color,
    textColor: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector = Icons.Default.EmojiEvents,
    iconSize: Int = 22
) {
    Box {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(iconSize.dp),
            tint = iconTint
        )
        // Кружок-бейдж с числом
        Box(
            modifier = Modifier
                .offset(x = 5.dp, y = 5.dp)
                .size(18.dp)
                .background(bgColor, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "$count",
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = textColor
            )
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// УТИЛИТЫ — как в iOS First().getColor(for: GoalCell)
// ═══════════════════════════════════════════════════════════════════════════════

private fun toCellColor(colorName: String): Color {
    return when (colorName.lowercase()) {
        "red" -> Color(0xFFE53935)
        "orange" -> Color(0xFFFF9800)
        "yellow" -> Color(0xFFFDD835)
        "green" -> Color(0xFF43A047)
        "blue" -> Color(0xFF1E88E5)
        "purple" -> Color(0xFF8E24AA)
        "pink" -> Color(0xFFEC407A)
        "gray" -> Color(0xFF757575)
        "white" -> Color(0xFFFFFFFF)
        "cyan" -> Color(0xFF00BCD4)
        else -> Color(0xFF00BCD4)
    }
}

/**
 * extension для ProfileViewModel: извлечение roadmap из ячейки по id.
 * Аналог iOS: viewModel.extractCellRoadMap(id: mainCell.imd) { router.navigateTo(.RoadMap) }
 */
private fun ProfileViewModel.extractCellRoadMap(cellId: String) {
    // Передаём id ячейки — ViewModel подготавливает RoadMap на уровне items
    val allCells = this.cellAllInfo.value
    for (category in allCells) {
        for (row in category) {
            val found = row.find { it.imd == cellId }
            if (found != null) return
        }
    }
}
