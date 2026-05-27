package com.evgeniy.meetway.ui.screens.locations

import android.graphics.Bitmap
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.evgeniy.meetway.data.model.LocationInfo
import com.evgeniy.meetway.data.model.Place
import com.evgeniy.meetway.data.model.UserDataProfile
import com.evgeniy.meetway.navigation.Screen
import com.evgeniy.meetway.service.ObjectStorageService
import com.evgeniy.meetway.ui.theme.AppColorScheme
import com.evgeniy.meetway.ui.theme.LocalAppColors
import com.evgeniy.meetway.viewmodel.ProfileViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ═══════════════════════════════════════════════════════════════════════════════
//  AllCountryScreenUserView — ПОЛНЫЙ АНАЛОГ iOS AllCountryScreenUserView.swift
//  Отображение стран и мест другого пользователя:
//    • Профиль (аватар, имя, профессия, страна, статистика)
//    • Навигационная панель (Профессии / Путешествия / Хобби / Чат)
//    • Карточки стран с градиентом, флагом/названием и количеством мест
//    • При тапе на страну — навигация к местам страны (PlasesUserView)
//    • Фото мест / комментарии / анимации появления
//    • Нижний тап-бар (я / чаты / поиск / настройки)
// ═══════════════════════════════════════════════════════════════════════════════

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AllCountryScreenUserView(
    navController: NavController,
    profileViewModel: ProfileViewModel = viewModel()
) {
    val appColors = LocalAppColors.current
    val scope = rememberCoroutineScope()
    val screenWidthDp = LocalConfiguration.current.screenWidthDp.dp

    // ── Состояния из ViewModel (аналог iOS @EnvironmentObject viewModel) ──
    val alienProfile by profileViewModel.alienProfile.collectAsState()
    val alienAvatar by profileViewModel.alienAvatar.collectAsState()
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
    var selectedTab by remember { mutableIntStateOf(1) } // 0=Job, 1=Travel (аналог iOS focus на airplane.circle)
    var scrollOffsetReached by remember { mutableStateOf(false) } // аналог iOS scrollOffset: 70→0

    // Загруженные фото стран (кеш — аналог iOS асинх. загрузки через viewModel)
    val countryImages = remember { mutableStateMapOf<String, Bitmap?>() }

    // Анимация появления
    LaunchedEffect(Unit) {
        delay(50)
        scrollOffsetReached = true
    }

    // ── Main Layout ──
    Scaffold(
        bottomBar = {
            // ── Bottom Tab Bar (iOS нижний тап-бар: я / чаты / + / поиск / настройки) ──
            BottomTabBar(
                onMyProfileClick = {
                    profileViewModel.loadUserData(myUid)
                    navController.navigate("first_scrin")
                },
                onChatsClick = { navController.navigate("list_all_my_chats") },
                onAddClick = {
                    // Аналог iOS showCustomAlert = true — на экране чужого профиля не добавляем
                },
                onSearchClick = { navController.navigate("search_screen") },
                onSettingsClick = { navController.navigate("setting_screen") },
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
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 60.dp),
                contentPadding = PaddingValues(bottom = 80.dp)
            ) {
                // ═══ 1. Profile Header: Avatar + Stats (iOS: Image("avatar") + текст) ═══
                item {
                    ProfileHeaderSection(
                        avatarBitmap = alienAvatar,
                        profile = alienProfile,
                        places = alienPlacesCount,
                        wins = alienWinsCount,
                        goals = alienGoalsCount,
                        countriesCount = countriesList.size,
                        appColors = appColors,
                        scrollOffsetReached = scrollOffsetReached,
                        onBack = { navController.popBackStack() }
                    )
                }

                // ═══ 2. Navigation Tab Bar (iOS: Профессии / Путешествия / Хобби / Чат) ═══
                item {
                    NavigationTabBar(
                        selectedTab = selectedTab,
                        onTabSelected = { tabIndex ->
                            selectedTab = tabIndex
                            when (tabIndex) {
                                0 -> navController.navigate("first_screen_user_view")
                                1 -> { /* уже на этом экране */ }
                                2 -> navController.navigate("goal_screen_user_view")
                                3 -> navController.navigate("chats?userId=$alienUid")
                            }
                        },
                        appColors = appColors
                    )
                }

                // ═══ 3. Заголовок: "Стран посещено N" (iOS: Text("Стран посещено ...")) ═══
                item {
                    AnimatedVisibility(
                        visible = scrollOffsetReached,
                        enter = fadeIn() + slideInVertically(initialOffsetY = { it / 2 })
                    ) {
                        Text(
                            "Стран посещено ${countriesList.size}",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            textAlign = TextAlign.Center
                        )
                    }
                }

                // ═══ 4. Карточки стран (iOS: ForEach + RoundedRectangle + градиент) ═══
                if (countriesList.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Нет стран", color = Color.Gray, fontSize = 16.sp)
                        }
                    }
                } else {
                    items(countriesList) { locat ->
                        CountryCard(
                            location = locat,
                            countryImages = countryImages,
                            appColors = appColors,
                            scrollOffsetReached = scrollOffsetReached,
                            onCardTap = {
                                // iOS: viewModel.idPlase = locat.id → router.navigateTo(.Plases)
                                navController.navigate(
                                    Screen.PlasesUserView.createRoute(locat.id, locat.country)
                                )
                            },
                            profileViewModel = profileViewModel,
                            alienUid = alienUid
                        )
                    }
                }

                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 1. ProfileHeaderSection — iOS: аватар + имя/профессия/страна + статистика
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun ProfileHeaderSection(
    avatarBitmap: Bitmap?,
    profile: UserDataProfile,
    places: Int,
    wins: Int,
    goals: Int,
    countriesCount: Int,
    appColors: AppColorScheme,
    scrollOffsetReached: Boolean,
    onBack: () -> Unit
) {
    val screenWidthDp = LocalConfiguration.current.screenWidthDp.dp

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
                // ── Аватар (слева) — аналог iOS Image("avatar") ──
                Box(
                    modifier = Modifier
                        .width((screenWidthDp / 2) - 30.dp)
                        .fillMaxHeight()
                        .animateContentSize()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(30.dp))
                            .background(appColors.textFieldBackG),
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
                            CircularProgressIndicator(
                                modifier = Modifier.size(50.dp),
                                strokeWidth = 3.dp,
                                color = Color.Gray
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                // ── Правая колонка: имя, профессия, страна, статистика ──
                Column(
                    modifier = Modifier.fillMaxHeight().weight(1f),
                    verticalArrangement = Arrangement.Center
                ) {
                    // Имя (iOS: viewModel.userProfile.name)
                    Text(
                        profile.nickName.ifEmpty { profile.name },
                        fontSize = 25.sp,
                        fontWeight = FontWeight.Black,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(2.dp))

                    // Профессия (iOS: viewModel.userProfile.profession)
                    Text(
                        profile.profession,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(2.dp))

                    // Страна (iOS: viewModel.userProfile.country)
                    Text(
                        profile.country,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // ── Статистика (iOS: Мест / Достижений / Целей / создан) ──
                    StatRow(
                        label = "Мест",
                        icon = Icons.Default.LocationOn,
                        value = "$places",
                        iconTint = Color(0xFFFFC107) // желтый как iOS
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
                        iconTint = Color(0xFFFFC107)
                    )

                    // Дата создания (iOS: viewModel.userProfile.registrationDate)
                    if (profile.registrationDate.isNotEmpty()) {
                        StatRow(
                            label = "создан",
                            icon = Icons.Default.CalendarToday,
                            value = profile.registrationDate.take(10),
                            iconTint = Color(0xFFFFC107)
                        )
                    }

                    // Достижения (если есть)
                    if (profile.achievements.isNotEmpty() && profile.achievements != "0") {
                        StatRow(
                            label = "Достижения",
                            icon = Icons.Default.Star,
                            value = profile.achievements,
                            iconTint = Color(0xFFFFC107)
                        )
                    }
                }
            }

            // ── Кнопка "Назад" (iOS: NavigationBarBackButton) ──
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

            // Кнопка редактирования фото (iOS: иконка карандаша, только для индикации)
            // На чужом профиле неактивна, но показываем для визуального соответствия
            Icon(
                Icons.Default.Edit,
                contentDescription = "Редактировать",
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = (-12).dp, y = 4.dp)
                    .size(30.dp)
                    .background(Color.White, CircleShape)
                    .padding(4.dp),
                tint = Color.Gray
            )
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 2. StatRow — одна строка статистики (iOS: Мест / Достижений / Целей / создан)
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun StatRow(
    label: String,
    icon: ImageVector,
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
            fontSize = 16.sp,
            color = Color.Black,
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
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = Color.Black
        )
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 3. NavigationTabBar — iOS: Профессии / Путешествия / Хобби / Чат
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun NavigationTabBar(
    selectedTab: Int,
    onTabSelected: (Int) -> Unit,
    appColors: AppColorScheme
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 4.dp),
        shape = RoundedCornerShape(30.dp),
        color = appColors.barFont,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)),
        shadowElevation = 8.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(70.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Профессии (Job) — iOS: fbtnutn с иконкой "bag"
            NavTabButton(
                icon = Icons.Default.Work,
                label = "Профессии",
                isSelected = selectedTab == 0,
                onClick = { onTabSelected(0) },
                appColors = appColors
            )
            // Путешествия (Travel) — iOS: fbtnutn с иконкой "airplane.circle" (focus=true)
            NavTabButton(
                icon = Icons.Default.Flight,
                label = "Путешествия",
                isSelected = selectedTab == 1,
                onClick = { onTabSelected(1) },
                appColors = appColors
            )
            // Хобби (Hobby) — iOS: fbtnutn с иконкой "paintpalette"
            NavTabButton(
                icon = Icons.Default.Palette,
                label = "Хобби",
                isSelected = selectedTab == 2,
                onClick = { onTabSelected(2) },
                appColors = appColors
            )
            // Чат (Chat) — iOS: fbtnutn с иконкой "paperplane.circle"
            NavTabButton(
                icon = Icons.AutoMirrored.Filled.Send,
                label = "Чат",
                isSelected = selectedTab == 3,
                onClick = { onTabSelected(3) },
                appColors = appColors
            )
        }
    }
}

@Composable
private fun NavTabButton(
    icon: ImageVector,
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
// 4. CountryCard — iOS: RoundedRectangle + градиент + название/комментарий + тап
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun CountryCard(
    location: LocationInfo,
    countryImages: MutableMap<String, Bitmap?>,
    appColors: AppColorScheme,
    scrollOffsetReached: Boolean,
    onCardTap: () -> Unit,
    profileViewModel: ProfileViewModel,
    alienUid: String
) {
    // Анимация нажатия (iOS: .onTapGesture)
    var isPressed by remember { mutableStateOf(false) }
    val placesInCountry = location.place.size

    AnimatedVisibility(
        visible = scrollOffsetReached,
        enter = fadeIn() + slideInVertically(initialOffsetY = { it })
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 15.dp, vertical = 6.dp)
                .scale(if (isPressed) 0.97f else 1f)
                .animateContentSize(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
            elevation = CardDefaults.cardElevation(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF1A1A2E).copy(alpha = 0.85f),
                                Color(0xFF16213E).copy(alpha = 0.75f)
                            )
                        ),
                        RoundedCornerShape(20.dp)
                    )
                    .border(
                        BorderStroke(1.dp, Color.White.copy(alpha = 0.15f)),
                        RoundedCornerShape(20.dp)
                    )
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            awaitPointerEvent()
                        }
                    }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            isPressed = true
                            onCardTap()
                            isPressed = false
                        }
                        .padding(16.dp)
                ) {
                    // ── Верхняя часть: название страны + количество мест ──
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            // Название страны (iOS: Text(locat.country))
                            Text(
                                location.country,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White.copy(alpha = 0.9f)
                            )
                        }

                        // Количество мест (iOS: не отображается явно, но вычисляется)
                        Box(
                            modifier = Modifier
                                .background(
                                    Color(0xFFFFC107).copy(alpha = 0.3f),
                                    RoundedCornerShape(12.dp)
                                )
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                "$placesInCountry мест",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFFFC107)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // ── Комментарий к стране (iOS: Text(locat.comment1)) ──
                    if (location.comment1.isNotEmpty()) {
                        Text(
                            location.comment1,
                            fontSize = 15.sp,
                            color = Color.Black,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // ── Миниатюры мест (первые 3 с фото или названиями) ──
                    if (location.place.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            location.place.take(3).forEach { place ->
                                PlaceThumbnail(
                                    place = place,
                                    countryImages = countryImages,
                                    appColors = appColors,
                                    profileViewModel = profileViewModel,
                                    alienUid = alienUid
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // ── Список мест с комментариями (iOS: place[].place + place[].comment2) ──
                    if (location.place.isNotEmpty()) {
                        Column {
                            location.place.take(3).forEachIndexed { index, place ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.LocationOn,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = Color(0xFFFFC107)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Column {
                                        Text(
                                            place.place,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White.copy(alpha = 0.9f)
                                        )
                                        if (place.comment2.isNotEmpty()) {
                                            Text(
                                                place.comment2,
                                                fontSize = 12.sp,
                                                color = Color.White.copy(alpha = 0.6f)
                                            )
                                        }
                                    }
                                }
                            }
                            if (location.place.size > 3) {
                                Text(
                                    "+ еще ${location.place.size - 3} мест",
                                    fontSize = 12.sp,
                                    color = Color(0xFFFFC107),
                                    modifier = Modifier.padding(start = 22.dp, top = 4.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // ── Стрелка-индикатор (iOS: навигация) ──
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Text(
                            "Подробнее →",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFFFFC107).copy(alpha = 0.8f)
                        )
                    }
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 5. PlaceThumbnail — миниатюра места (фото или название)
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun PlaceThumbnail(
    place: Place,
    countryImages: MutableMap<String, Bitmap?>,
    appColors: AppColorScheme,
    profileViewModel: ProfileViewModel,
    alienUid: String
) {
    val imageBitmap = countryImages[place.idPlace]

    Box(
        modifier = Modifier
            .size(80.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Gray.copy(alpha = 0.3f)),
        contentAlignment = Alignment.Center
    ) {
        if (imageBitmap != null) {
            Image(
                bitmap = imageBitmap.asImageBitmap(),
                contentDescription = place.place,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            // Показываем иконку места, пока загружается фото
            Icon(
                Icons.Default.LocationOn,
                contentDescription = place.place,
                modifier = Modifier.size(24.dp),
                tint = Color(0xFFFFC107)
            )
            // Загружаем фото при появлении (iOS: асинхронная загрузка)
            LaunchedEffect(place, alienUid) {
                if (place.url1.isNotEmpty() && !countryImages.containsKey(place.idPlace)) {
                    val photoUuid = place.url1.substringAfterLast("/").removeSuffix(".jpg")
                    val result = ObjectStorageService.downloadImage(photoUuid, alienUid)
                    result.onSuccess { bitmap ->
                        countryImages[place.idPlace] = bitmap
                    }
                }
            }
        }

        // Название места снизу (iOS: отображается в списке)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(Color.Black.copy(alpha = 0.5f))
                .padding(2.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                place.place.take(12),
                fontSize = 10.sp,
                color = Color.White,
                maxLines = 1
            )
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 6. BottomTabBar — iOS нижний тап-бар (я / чаты / + / поиск / настройки)
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun BottomTabBar(
    onMyProfileClick: () -> Unit,
    onChatsClick: () -> Unit,
    onAddClick: () -> Unit,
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
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 1. Я (профиль) — iOS: person.fill
            BottomBarButton(
                icon = Icons.Default.Person,
                label = "я",
                onClick = onMyProfileClick,
                appColors = appColors
            )

            // 2. Чаты — iOS: list.bullet.rectangle.fill
            BottomBarButton(
                icon = Icons.AutoMirrored.Filled.Chat,
                label = "чаты",
                onClick = onChatsClick,
                appColors = appColors
            )

            // 3. Центральная кнопка "+" — iOS: plus.circle (на чужом профиле неактивна)
            Box(
                modifier = Modifier
                    .offset(y = (-10).dp)
            ) {
                FloatingActionButton(
                    onClick = onAddClick,
                    modifier = Modifier.size(60.dp),
                    containerColor = appColors.btnBigBackG.copy(alpha = 0.6f),
                    contentColor = Color.Black,
                    shape = CircleShape
                ) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = "Добавить",
                        modifier = Modifier.size(32.dp)
                    )
                }
            }

            // 4. Поиск — iOS: magnifyingglass
            BottomBarButton(
                icon = Icons.Default.Search,
                label = "поиск",
                onClick = onSearchClick,
                appColors = appColors
            )

            // 5. Настройки — iOS: gearshape.fill
            BottomBarButton(
                icon = Icons.Default.Settings,
                label = "Настройки",
                onClick = onSettingsClick,
                appColors = appColors
            )
        }
    }
}

@Composable
private fun BottomBarButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    appColors: AppColorScheme
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clickable { onClick() }
            .padding(6.dp)
            .offset(y = (-7).dp)
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(25.dp),
            tint = appColors.barIconForeG
        )
        Text(
            label,
            fontSize = 12.sp,
            color = appColors.barIconForeG
        )
    }
}
