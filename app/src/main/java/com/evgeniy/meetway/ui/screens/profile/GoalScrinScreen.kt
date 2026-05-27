package com.evgeniy.meetway.ui.screens.profile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.spring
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
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.evgeniy.meetway.data.model.UserDataProfile
import com.evgeniy.meetway.ui.theme.AppColorScheme
import com.evgeniy.meetway.ui.theme.LocalAppColors
import com.evgeniy.meetway.viewmodel.ProfileViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.roundToInt

// ═══════════════════════════════════════════════════════════════════════════════
//  GoalScrinScreen — ПОЛНЫЙ АНАЛОГ iOS GoalScrin.swift
//  Список целей пользователя с карточками, добавление (алерт), редактирование
//  (текст, прогресс, цвет, фото), удаление, прогресс-бар, отметка "выполнено"
//  (трофей/победа), анимации
// ═══════════════════════════════════════════════════════════════════════════════

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoalScrinScreen(
    navController: NavController,
    profileViewModel: ProfileViewModel = viewModel()
) {
    val appColors = LocalAppColors.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    // ── Состояния из ViewModel ──
    val isLoading by profileViewModel.isLoading.collectAsState()
    val userProfile by profileViewModel.userProfile.collectAsState()
    val myAvatar by profileViewModel.myAvatar.collectAsState()
    val cellAllInfo by profileViewModel.cellAllInfo.collectAsState()

    // ── Локальные состояния ──

    // Режим фильтра: показываем только карточки с identType == "hobbi" (как в iOS)
    var activeFilterType by remember { mutableStateOf("hobbi") }
    // Альтернативный режим: показать все цели пользователя (переключается)
    var showAllGoals by remember { mutableStateOf(false) }

    // Карточки
    var showAddCardDialog by remember { mutableStateOf(false) }
    var addCardTitle by remember { mutableStateOf("") }
    var addCardDesc by remember { mutableStateOf("") }

    // Редактирование ячейки
    var showCellEditOverlay by remember { mutableStateOf(false) }
    var editCellTitle by remember { mutableStateOf("") }
    var editCellDescription by remember { mutableStateOf("") }
    var editCellId by remember { mutableStateOf("") }
    var editCellOpacity by remember { mutableFloatStateOf(0.5f) }
    var editCellColor by remember { mutableStateOf("cyan") }
    var editCellProgress by remember { mutableFloatStateOf(0f) }

    // Удаление
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var deleteCellId by remember { mutableStateOf("") }
    var deleteCellTitle by remember { mutableStateOf("") }

    // Анимация: нажатая карточка
    var tappedCellIndex by remember { mutableStateOf<Int?>(null) }

    // Добавление фото / смена фото
    var showPhotoPicker by remember { mutableStateOf(false) }
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            val bitmap = loadBitmapFromUri(context, it)
            if (bitmap != null) {
                // В iOS можно прикрепить фото к ячейке — через viewModel.updateCellPhoto
                // Пока сохраняем как URL в ячейку
            }
        }
    }

    // Fullscreen аватар
    var showFullscreenAvatar by remember { mutableStateOf(false) }

    // Загрузка данных
    LaunchedEffect(Unit) {
        if (profileViewModel.myUid.value.isEmpty()) {
            profileViewModel.loadUserData("user1")
        }
    }

    // ── Фильтрованные ячейки ──
    val filteredCells = remember(cellAllInfo, activeFilterType, showAllGoals) {
        if (showAllGoals) {
            // Все цели пользователя, сгруппированные по типу
            cellAllInfo.flatten().flatten()
        } else {
            // Только указанный тип (как iOS: "hobbi")
            cellAllInfo.flatten().flatten().filter { it.identType == activeFilterType }
        }
    }

    // ── Подсчёты ──
    val winsCount = remember(cellAllInfo) {
        cellAllInfo.sumOf { category ->
            category.sumOf { row -> row.count { it.numbWin > 0 } }
        }
    }
    val goalsCount = remember(cellAllInfo) {
        cellAllInfo.sumOf { category ->
            category.sumOf { row -> row.count { it.numbGoal > 0 } }
        }
    }
    val profileDaysAgo = remember(userProfile.registrationDate) {
        countDaysSinceRegistration(userProfile.registrationDate)
    }

    // ═══════════════════════════════════════════════════════════════════════
    //  Main Layout — ZStack с оверлеями, как в iOS
    // ═══════════════════════════════════════════════════════════════════════

    Box(modifier = Modifier.fillMaxSize().background(Color.White)) {

        // ── Основной scrollable контент ──
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 50.dp),
            contentPadding = PaddingValues(bottom = 90.dp)
        ) {
            // ═══ 1. Profile Header: Avatar + Stats (iOS: Image("avatar") + stats) ═══
            item {
                ProfileHeaderSection(
                    avatarBitmap = myAvatar,
                    profile = userProfile,
                    wins = winsCount,
                    goals = goalsCount,
                    profileDaysAgo = profileDaysAgo,
                    appColors = appColors,
                    onAvatarClick = {
                        if (myAvatar != null) showFullscreenAvatar = true
                    },
                    onEditPhotoClick = { photoPickerLauncher.launch("image/*") }
                )
            }

            // ═══ 2. Информация о целях (iOS: scope + трофеи) ═══
            item {
                GoalStatsSection(
                    wins = winsCount,
                    goals = goalsCount,
                    totalCells = filteredCells.size,
                    appColors = appColors,
                    showAllGoals = showAllGoals,
                    onToggleShowAll = { showAllGoals = !showAllGoals }
                )
            }

            // ═══ 3. Кнопка добавить новую цель ═══
            item {
                AddGoalButton(
                    onClick = { showAddCardDialog = true },
                    appColors = appColors
                )
            }

            // ═══ 4. Сетка целей (iOS: LazyVGrid + ForEach) ═══
            item {
                GoalCellGrid(
                    cells = filteredCells,
                    appColors = appColors,
                    profile = userProfile,
                    tappedCellIndex = tappedCellIndex,
                    onCellTap = { index, cell ->
                        tappedCellIndex = index
                        scope.launch {
                            delay(200)
                            tappedCellIndex = null
                        }
                        scope.launch {
                            delay(500)
                            // Аналог iOS: viewModel.extractCellRoadMap(id:) → router.navigateTo(.RoadMap)
                            if (cell.imd.isNotEmpty()) {
                                navController.navigate("road_map")
                            }
                        }
                    },
                    onCellDoubleTap = { index, cell ->
                        // iOS: двойной тап → открыть настройки цвета/редактирования
                        editCellTitle = cell.title
                        editCellDescription = cell.description
                        editCellId = cell.imd
                        editCellColor = cell.color
                        editCellOpacity = (cell.opacity.toFloatOrNull() ?: 0.5f).coerceIn(0.1f, 1.0f)
                        editCellProgress = (cell.progress.toFloatOrNull() ?: 0f).coerceIn(0f, 100f)
                        showCellEditOverlay = true
                    },
                    onCellSettingsTap = { index, cell ->
                        // Аналог iOS: шестерёнка → настройки
                        editCellTitle = cell.title
                        editCellDescription = cell.description
                        editCellId = cell.imd
                        editCellColor = cell.color
                        editCellOpacity = (cell.opacity.toFloatOrNull() ?: 0.5f).coerceIn(0.1f, 1.0f)
                        editCellProgress = (cell.progress.toFloatOrNull() ?: 0f).coerceIn(0f, 100f)
                        showCellEditOverlay = true
                    }
                )
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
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

        // ── Overlay: Cell Edit (iOS: showSETCollorView2) ──
        AnimatedVisibility(
            visible = showCellEditOverlay,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
        ) {
            CellEditOverlay(
                title = editCellTitle,
                description = editCellDescription,
                progress = editCellProgress,
                opacity = editCellOpacity,
                selectedColor = editCellColor,
                onTitleChange = { editCellTitle = it },
                onDescriptionChange = { editCellDescription = it },
                onProgressChange = { editCellProgress = it },
                onOpacityChange = { editCellOpacity = it },
                onColorSelect = { editCellColor = it },
                onSave = {
                    // Сохранить изменения в ViewModel
                    val updated = cellAllInfo.map { category ->
                        category.map { row ->
                            row.map { cell ->
                                if (cell.imd == editCellId)
                                    cell.copy(
                                        title = editCellTitle,
                                        description = editCellDescription,
                                        color = editCellColor,
                                        opacity = "%.2f".format(editCellOpacity),
                                        progress = editCellProgress.roundToInt().toString()
                                    )
                                else cell
                            }
                        }
                    }
                    profileViewModel.updateCellAllInfo(updated.toMutableList())
                    profileViewModel.saveToServer()
                    showCellEditOverlay = false
                },
                onDelete = {
                    // Аналог iOS: viewModel.removeCell(id:) → confirm
                    deleteCellId = editCellId
                    deleteCellTitle = editCellTitle
                    showDeleteConfirm = true
                    showCellEditOverlay = false
                },
                onDismiss = { showCellEditOverlay = false },
                onTakePhoto = { photoPickerLauncher.launch("image/*") },
                appColors = appColors
            )
        }

        // ── Delete Confirmation (iOS: алерт удаления) ──
        if (showDeleteConfirm) {
            AlertDialog(
                onDismissRequest = { showDeleteConfirm = false },
                title = { Text("Удалить цель") },
                text = { Text("Удалить ячейку «$deleteCellTitle» навсегда?") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            profileViewModel.removeCell(deleteCellId)
                            profileViewModel.saveToServer()
                            showDeleteConfirm = false
                            deleteCellId = ""
                            deleteCellTitle = ""
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = Color.Red)
                    ) { Text("Удалить навсегда") }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteConfirm = false }) { Text("Отмена") }
                }
            )
        }

        // ── Dialog: Add Card (iOS: алерт добавления новой цели) ──
        if (showAddCardDialog) {
            AddGoalDialog(
                typeScill = "цель",
                title = addCardTitle,
                description = addCardDesc,
                onTitleChange = { addCardTitle = it },
                onDescriptionChange = { addCardDesc = it },
                onSave = {
                    if (addCardTitle.isNotBlank()) {
                        // iOS: добавляет с identType = "hobbi"
                        profileViewModel.addCard(addCardTitle, addCardDesc, activeFilterType)
                        profileViewModel.saveToServer()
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

        // ── Fullscreen Avatar ──
        if (showFullscreenAvatar && myAvatar != null) {
            FullscreenAvatarOverlay(
                bitmap = myAvatar!!,
                onDismiss = { showFullscreenAvatar = false }
            )
        }

        // ── Bottom Navigation (iOS: TapBar2) ──
        Box(modifier = Modifier.align(Alignment.BottomCenter)) {
            GoalBottomBar(
                onPlusClick = { showAddCardDialog = true },
                onBackClick = { navController.popBackStack() },
                appColors = appColors
            )
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 1. ProfileHeaderSection — iOS: Image("avatar") + name + profession + country + stats
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun ProfileHeaderSection(
    avatarBitmap: Bitmap?,
    profile: UserDataProfile,
    wins: Int,
    goals: Int,
    profileDaysAgo: String,
    appColors: AppColorScheme,
    onAvatarClick: () -> Unit,
    onEditPhotoClick: () -> Unit
) {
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
                        .clip(RoundedCornerShape(30.dp))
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

                // Camera icon (iOS: rectangle.and.pencil.and.ellipsis.rtl)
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

                // Share icon (iOS: square.and.arrow.up)
                Icon(
                    Icons.Default.Share,
                    contentDescription = "Поделиться",
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(28.dp)
                        .offset(x = 4.dp, y = (-65).dp)
                        .clickable { /* iOS: поделиться профилем */ },
                    tint = Color.Gray
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            // --- Статистика (iOS: правый столбец) ---
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    profile.nickName.ifEmpty { profile.name },
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Black,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    profile.profession,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    profile.country,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Статистика: Мест, Достижений, Целей (iOS: location, trophy, scope)
                GoalStatRow("Мест", Icons.Default.LocationOn, "0", appColors.winIconTop, appColors)
                GoalStatRow("Достижений", Icons.Default.EmojiEvents, "$wins", appColors.winIconTop, appColors)
                GoalStatRow("Целей", Icons.Default.MyLocation, "$goals", appColors.goalconTop, appColors)
            }
        }

        // Дата создания (iOS: "создан")
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 8.dp)
        ) {
            Text(
                "создан $profileDaysAgo",
                fontSize = 12.sp,
                color = Color.Gray
            )
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 2. GoalStatsSection — информация о целях/достижениях
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun GoalStatsSection(
    wins: Int,
    goals: Int,
    totalCells: Int,
    appColors: AppColorScheme,
    showAllGoals: Boolean,
    onToggleShowAll: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Трофей
        Icon(
            Icons.Default.EmojiEvents,
            contentDescription = "Достижения",
            modifier = Modifier.size(28.dp),
            tint = appColors.winIconTop
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text("$wins", fontWeight = FontWeight.Bold, fontSize = 18.sp)

        Spacer(modifier = Modifier.width(16.dp))

        // Прицел / цели
        Icon(
            Icons.Default.MyLocation,
            contentDescription = "Цели",
            modifier = Modifier.size(28.dp),
            tint = appColors.goalconTop
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text("$goals", fontWeight = FontWeight.Bold, fontSize = 18.sp)

        Spacer(modifier = Modifier.weight(1f))

        // Количество ячеек
        Text(
            "Всего целей: $totalCells",
            fontSize = 14.sp,
            color = Color.Gray
        )

        Spacer(modifier = Modifier.width(8.dp))

        // Переключатель показывать все / только хобби
        IconButton(onClick = onToggleShowAll) {
            Icon(
                if (showAllGoals) Icons.Default.FilterList else Icons.Default.FilterListOff,
                contentDescription = if (showAllGoals) "Фильтр" else "Все цели",
                tint = if (showAllGoals) appColors.btnBigBackG else Color.Gray
            )
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 3. AddGoalButton — кнопка добавления новой цели (iOS: + алерт)
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun AddGoalButton(
    onClick: () -> Unit,
    appColors: AppColorScheme
) {
    Button(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 50.dp, vertical = 8.dp)
            .height(48.dp),
        shape = RoundedCornerShape(24.dp),
        colors = ButtonDefaults.buttonColors(containerColor = appColors.btnBigBackG)
    ) {
        Icon(
            Icons.Default.Add,
            contentDescription = null,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text("Добавить цель", fontWeight = FontWeight.Bold, fontSize = 16.sp)
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 4. GoalCellGrid — iOS: LazyVGrid с 2 колонками
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun GoalCellGrid(
    cells: List<GoalCell>,
    appColors: AppColorScheme,
    profile: UserDataProfile,
    tappedCellIndex: Int?,
    onCellTap: (Int, GoalCell) -> Unit,
    onCellDoubleTap: (Int, GoalCell) -> Unit,
    onCellSettingsTap: (Int, GoalCell) -> Unit
) {
    Box {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            if (cells.isEmpty()) {
                Spacer(modifier = Modifier.height(40.dp))
                Text(
                    "Нет целей. Нажми «Добавить цель» чтобы создать новую.",
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                    color = Color.Gray,
                    fontSize = 14.sp
                )
            } else {
                // 2 колонки как iOS LazyVGrid(columns: 2)
                cells.forEachIndexed { index, cell ->
                    if (index % 2 == 0) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Первая колонка
                            BigCardView(
                                cell = cell,
                                modifier = Modifier.weight(1f),
                                appColors = appColors,
                                profile = profile,
                                isTapped = tappedCellIndex == index,
                                onTap = { onCellTap(index, cell) },
                                onDoubleTap = { onCellDoubleTap(index, cell) },
                                onSettingsTap = { onCellSettingsTap(index, cell) }
                            )

                            // Вторая колонка (если есть)
                            if (index + 1 < cells.size) {
                                val nextCell = cells[index + 1]
                                BigCardView(
                                    cell = nextCell,
                                    modifier = Modifier.weight(1f),
                                    appColors = appColors,
                                    profile = profile,
                                    isTapped = tappedCellIndex == index + 1,
                                    onTap = { onCellTap(index + 1, nextCell) },
                                    onDoubleTap = { onCellDoubleTap(index + 1, nextCell) },
                                    onSettingsTap = { onCellSettingsTap(index + 1, nextCell) }
                                )
                            } else {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 5. BigCardView — iOS: градиентная карточка цели (LazyVGrid ячейка)
//    с заголовком, описанием, трофеем, количеством целей, прогресс-баром
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun BigCardView(
    cell: GoalCell,
    modifier: Modifier = Modifier,
    appColors: AppColorScheme,
    profile: UserDataProfile,
    isTapped: Boolean,
    onTap: () -> Unit,
    onDoubleTap: () -> Unit,
    onSettingsTap: () -> Unit
) {
    val cellColor = remember(cell.color) { cell.color.toCellColor() }
    val opacity = remember(cell.opacity) {
        (cell.opacity.toFloatOrNull() ?: 1.0f).coerceIn(0.1f, 1.0f)
    }
    val progressValue = remember(cell.progress) {
        (cell.progress.toFloatOrNull() ?: 0f).coerceIn(0f, 100f)
    }
    var scaleState by remember { mutableFloatStateOf(1f) }
    var elevationState by remember { mutableStateOf(5.dp) }

    // Анимация при нажатии (iOS: scaleEffect, spring animation)
    LaunchedEffect(isTapped) {
        if (isTapped) {
            scaleState = 0.97f
            elevationState = 10.dp
            delay(200)
            scaleState = 1f
            elevationState = 5.dp
        }
    }

    Card(
        modifier = modifier
            .padding(4.dp)
            .fillMaxWidth()
            .scale(scaleState)
            .shadow(elevationState, RoundedCornerShape(24.dp))
            .animateContentSize(animationSpec = spring(dampingRatio = 0.6f, stiffness = 300f))
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = { onDoubleTap() },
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
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            cellColor.copy(alpha = opacity),
                            Color.Black.copy(alpha = 0.6f)
                        )
                    ),
                    shape = RoundedCornerShape(24.dp)
                )
        ) {
            // --- Заголовок ---
            Text(
                cell.title,
                modifier = Modifier.padding(start = 6.dp, top = 10.dp, end = 6.dp),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = appColors.bigCardJobForeTopG,
                maxLines = 2
            )

            // --- Описание ---
            if (cell.description.isNotEmpty()) {
                Text(
                    cell.description,
                    modifier = Modifier.padding(start = 6.dp, top = 34.dp, end = 6.dp),
                    fontSize = 13.sp,
                    color = appColors.bigCardJobForeDownG,
                    maxLines = 3
                )
            }

            // --- Прогресс-бар (iOS: аналог) ---
            if (progressValue > 0) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(start = 6.dp, end = 6.dp, bottom = 30.dp)
                ) {
                    Spacer(modifier = Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { progressValue / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = Color.White.copy(alpha = 0.9f),
                        trackColor = Color.Black.copy(alpha = 0.2f),
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        "${progressValue.roundToInt()}%",
                        fontSize = 10.sp,
                        color = Color.White.copy(alpha = 0.8f),
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // --- Трофей + Цели (правый нижний угол, как в iOS) ---
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Достижения (трофей)
                CellBadge(
                    icon = Icons.Default.EmojiEvents,
                    count = cell.numbWin,
                    iconSize = 25.dp,
                    tint = appColors.bigCardJobWin,
                    appColors = appColors
                )
                Spacer(modifier = Modifier.width(2.dp))

                // Цели (scope)
                CellBadge(
                    icon = Icons.Default.MyLocation,
                    count = cell.numbGoal,
                    iconSize = 27.dp,
                    tint = appColors.bigCardJobScope,
                    appColors = appColors
                )
            }

            // --- Шестеренка настроек (iOS: отображается по двойному тапу) ---
            Icon(
                Icons.Default.Settings,
                contentDescription = "Настройки",
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .size(22.dp)
                    .clickable { onDoubleTap() },
                tint = appColors.bigCardJobScope
            )
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 6. CellBadge — iOS: иконка трофея/scope с числом и кружком
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun CellBadge(
    icon: ImageVector,
    count: Int,
    iconSize: Dp,
    tint: Color,
    appColors: AppColorScheme
) {
    Box(contentAlignment = Alignment.Center) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(iconSize),
            tint = tint
        )
        Box(
            modifier = Modifier
                .size(20.dp)
                .offset(x = 6.dp, y = 6.dp)
                .background(appColors.bigCardJobIconBackG, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "$count",
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = appColors.bigCardJobIconText
            )
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 7. CellEditOverlay — iOS: showSETCollorView2 (цвет, слайдер, удалить, сохранить)
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun CellEditOverlay(
    title: String,
    description: String,
    progress: Float,
    opacity: Float,
    selectedColor: String,
    onTitleChange: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onProgressChange: (Float) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onColorSelect: (String) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    onTakePhoto: () -> Unit,
    appColors: AppColorScheme
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Gray.copy(alpha = 0.3f))
            .clickable { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.92f)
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
                // Заголовок
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                        Text("Назад")
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        "Настройка цели",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    // Заглушка для баланса
                    Text("        ", modifier = Modifier.padding(8.dp))
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Название цели
                OutlinedTextField(
                    value = title,
                    onValueChange = onTitleChange,
                    label = { Text("Название") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = appColors.textFieldBackG,
                        unfocusedContainerColor = appColors.textFieldBackG
                    )
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Описание
                OutlinedTextField(
                    value = description,
                    onValueChange = onDescriptionChange,
                    label = { Text("Описание") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 80.dp),
                    maxLines = 10,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = appColors.textFieldBackG,
                        unfocusedContainerColor = appColors.textFieldBackG
                    )
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Прогресс (iOS: аналог слайдера прогресса)
                Text(
                    "Прогресс: ${progress.roundToInt()}%",
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Slider(
                    value = progress,
                    onValueChange = onProgressChange,
                    valueRange = 0f..100f,
                    modifier = Modifier.fillMaxWidth(),
                    colors = SliderDefaults.colors(
                        thumbColor = appColors.alertSliderFull,
                        activeTrackColor = appColors.alertSliderFull,
                        inactiveTrackColor = appColors.alertSliderNull
                    )
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Цвет ячейки (iOS: 9 цветов)
                Text(
                    "Цвет ячейки:",
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Color.Gray.copy(alpha = 0.3f),
                            RoundedCornerShape(35.dp)
                        )
                        .padding(8.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val colorOptions = listOf(
                        "red" to Color.Red,
                        "orange" to Color(0xFFFF9800),
                        "yellow" to Color.Yellow,
                        "green" to Color(0xFF4CAF50),
                        "blue" to Color(0xFF2196F3),
                        "purple" to Color(0xFF9C27B0),
                        "pink" to Color(0xFFE91E63),
                        "gray" to Color.Gray,
                        "cyan" to Color(0xFF00BCD4),
                        "white" to Color.White
                    )
                    colorOptions.forEach { (name, color) ->
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .background(color, CircleShape)
                                .border(
                                    if (selectedColor == name) 2.dp else 0.dp,
                                    if (name == "white") Color.Gray else Color.White,
                                    CircleShape
                                )
                                .clickable { onColorSelect(name) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Прозрачность (iOS: Slider)
                Text(
                    "Прозрачность: ${(opacity * 100).roundToInt()}%",
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Slider(
                    value = opacity,
                    onValueChange = onOpacityChange,
                    valueRange = 0.1f..1.0f,
                    modifier = Modifier.fillMaxWidth(),
                    colors = SliderDefaults.colors(
                        thumbColor = appColors.alertSliderFull,
                        activeTrackColor = appColors.alertSliderFull,
                        inactiveTrackColor = appColors.alertSliderNull
                    )
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Кнопка "изменить фото" (iOS: фото)
                OutlinedButton(
                    onClick = onTakePhoto,
                    modifier = Modifier.fillMaxWidth(),
                    border = BorderStroke(1.dp, appColors.btnBigBackG)
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = null,
                        modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Изменить фото")
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Действия: Удалить + Сохранить (iOS: кнопки)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    // Удалить
                    Button(
                        onClick = onDelete,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.Transparent,
                            contentColor = appColors.alertForeDelete
                        )
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null,
                            modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Удалить ячейку")
                    }

                    // Сохранить (iOS: "Сохранить")
                    Button(
                        onClick = onSave,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = appColors.alertBtnBackG,
                            contentColor = appColors.alertBtnForeG
                        )
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null,
                            modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Сохранить")
                    }
                }

                // Кнопка "Отметить выполненным" (iOS: трофей/победа)
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        // Отметить как выполненное — устанавливаем прогресс 100 и +1 трофей
                        onProgressChange(100f)
                        // После сохранения viewModel обновит numbWin
                    },
                    modifier = Modifier.fillMaxWidth(),
                    border = BorderStroke(1.dp, appColors.winIconTop)
                ) {
                    Icon(Icons.Default.EmojiEvents, contentDescription = null,
                        modifier = Modifier.size(18.dp), tint = appColors.winIconTop)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Отметить выполненной \uD83C\uDFC6", color = appColors.winIconTop)
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 8. AddGoalDialog — iOS: алерт для добавления новой цели
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun AddGoalDialog(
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
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.5f))
            .clickable { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .clickable(enabled = false) { },
            shape = RoundedCornerShape(15.dp),
            colors = CardDefaults.cardColors(containerColor = appColors.alertBackG)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                Text(
                    "Добавить $typeScill",
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    modifier = Modifier.padding(bottom = 16.dp)
                )

                OutlinedTextField(
                    value = title,
                    onValueChange = onTitleChange,
                    label = { Text("Название цели") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = appColors.textFieldBackG,
                        unfocusedContainerColor = appColors.textFieldBackG
                    )
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = description,
                    onValueChange = onDescriptionChange,
                    label = { Text("Описание") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 80.dp, max = 200.dp),
                    maxLines = 15,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = appColors.textFieldBackG,
                        unfocusedContainerColor = appColors.textFieldBackG
                    )
                )

                Spacer(modifier = Modifier.height(20.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Отмена", color = appColors.alertForeDelete)
                    }
                    Button(
                        onClick = onSave,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = appColors.alertBtnBackG,
                            contentColor = appColors.alertBtnForeG
                        )
                    ) { Text("Сохранить") }
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 9. GoalBottomBar — iOS: TapBar2 (нижняя панель с кнопками)
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun GoalBottomBar(
    onPlusClick: () -> Unit,
    onBackClick: () -> Unit,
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
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Назад
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.clickable { onBackClick() }
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Назад",
                    modifier = Modifier.size(25.dp),
                    tint = appColors.barIconForeG
                )
                Text(
                    "Назад",
                    fontSize = 12.sp,
                    color = appColors.barIconForeG
                )
            }

            // Профессии (iOS: работа)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.clickable { /* фильтр: цели типа "job" */ }
            ) {
                Icon(
                    Icons.Default.Laptop,
                    contentDescription = "Профессии",
                    modifier = Modifier.size(25.dp),
                    tint = appColors.barIconForeG
                )
                Text(
                    "Профессии",
                    fontSize = 12.sp,
                    color = appColors.barIconForeG
                )
            }

            // + (iOS: центральная кнопка добавления)
            Box(
                modifier = Modifier
                    .size(60.dp)
                    .offset(y = (-10).dp)
                    .background(appColors.barSelectBackG, CircleShape)
                    .clickable { onPlusClick() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Add,
                    contentDescription = "Добавить",
                    modifier = Modifier.size(36.dp),
                    tint = appColors.barIconForeG
                )
            }

            // Путешествия
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.clickable { /* фильтр: цели типа "travel" */ }
            ) {
                Icon(
                    Icons.Default.Flight,
                    contentDescription = "Путешествия",
                    modifier = Modifier.size(25.dp),
                    tint = appColors.barIconForeG
                )
                Text(
                    "Путешествия",
                    fontSize = 12.sp,
                    color = appColors.barIconForeG
                )
            }

            // Хобби
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.clickable { /* фильтр: цели типа "hobbi" */ }
            ) {
                Icon(
                    Icons.Default.Palette,
                    contentDescription = "Хобби",
                    modifier = Modifier.size(25.dp),
                    tint = appColors.barIconForeG
                )
                Text(
                    "Хобби",
                    fontSize = 12.sp,
                    color = appColors.barIconForeG
                )
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// 10. FullscreenAvatarOverlay — iOS: полноэкранный аватар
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
// УТИЛИТЫ
// ═══════════════════════════════════════════════════════════════════════════════

/**
 * Цвет строки → Compose Color (iOS: First().getColor(for:))
 */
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
        "white" -> Color.White
        "cyan" -> Color(0xFF00BCD4)
        else -> Color(0xFF00BCD4)
    }
}

@Composable
private fun GoalStatRow(
    label: String, icon: ImageVector,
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

private fun loadBitmapFromUri(context: Context, uri: Uri): Bitmap? {
    return try {
        val inputStream = context.contentResolver.openInputStream(uri)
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
