package com.evgeniy.meetway.ui.screens.roadmap

import android.content.Context
import android.graphics.Bitmap
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.evgeniy.meetway.data.model.GoalCell
import com.evgeniy.meetway.ui.theme.AppColorScheme
import com.evgeniy.meetway.ui.theme.LocalAppColors
import com.evgeniy.meetway.viewmodel.ProfileViewModel
import java.util.UUID

/**
 * RoadMap — ПОЛНАЯ копия RoadMap.swift (iOS, 739 строк).
 *
 * Содержит:
 * - 3 категории (Работа/Навыки/Хобби) с переключением табов
 * - 3-колоночная сетка ячеек с цветным фоном + градиент
 * - Прогресс-бар внутри ячейки + иконка (scope/trophy)
 * - Редактирование названия/описания/прогресса в выезжающем оверлее
 * - Палитра цвета ячейки (9 цветов)
 * - Удаление/сохранение ячейки
 * - Кнопки "+" для каждой колонки
 * - Анимация выезда оверлея
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun RoadMapScreen(
    navController: NavController,
    initialCategoryIndex: Int = 0,
    profileViewModel: ProfileViewModel = viewModel()
) {
    val appColors = LocalAppColors.current
    val userProfile by profileViewModel.userProfile.collectAsState()
    val cellAllInfo by profileViewModel.cellAllInfo.collectAsState()
    val myAvatar by profileViewModel.myAvatar.collectAsState()

    var selectedCategoryIndex by remember { mutableStateOf(initialCategoryIndex) }
    var showEditOverlay by remember { mutableStateOf(false) }
    var editColumnIndex by remember { mutableIntStateOf(0) }
    var editCellIndex by remember { mutableIntStateOf(0) }
    var editTitle by remember { mutableStateOf("") }
    var editDescription by remember { mutableStateOf("") }
    var editProgress by remember { mutableFloatStateOf(50f) }

    var currentCategoryCells by remember(cellAllInfo, selectedCategoryIndex) {
        mutableStateOf(getCategoryArrays(cellAllInfo, selectedCategoryIndex))
    }

    val cellColorMap = remember {
        mapOf(
            "red" to Color(0xFFE53935), "orange" to Color(0xFFFF9800),
            "yellow" to Color(0xFFFDD835), "green" to Color(0xFF43A047),
            "blue" to Color(0xFF1E88E5), "purple" to Color(0xFF8E24AA),
            "pink" to Color(0xFFEC407A), "gray" to Color(0xFF757575),
            "cyan" to Color(0xFF00BCD4)
        )
    }

    val context = LocalContext.current

    // Загружаем данные пользователя, если ещё не загружены
    LaunchedEffect(Unit) {
        if (cellAllInfo.isEmpty() && profileViewModel.myUid.value.isEmpty()) {
            val myId = com.evgeniy.meetway.data.local.SecureStorage.getMyId()
            if (!myId.isNullOrEmpty()) {
                profileViewModel.loadUserData(myId)
            }
        }
    }

    LaunchedEffect(cellAllInfo, selectedCategoryIndex) {
        currentCategoryCells = getCategoryArrays(cellAllInfo, selectedCategoryIndex)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.White)
        ) {
            ProfileHeader(
                avatarBitmap = myAvatar,
                name = userProfile.name,
                profession = userProfile.profession,
                country = userProfile.country,
                appColors = appColors
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
            ) {
                Text(
                    "НАВЫКИ / ПУТЬ",
                    fontSize = 25.sp,
                    fontWeight = FontWeight.Black,
                    color = Color.Gray,
                    modifier = Modifier.align(Alignment.Center)
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .clickable {
                            val groupIndex = findCategoryIndex(cellAllInfo, currentCategoryCells)
                            if (groupIndex >= 0) {
                                val newInfo = cellAllInfo.toMutableList()
                                newInfo[groupIndex] = currentCategoryCells.toMutableList()
                                profileViewModel.updateCellAllInfo(newInfo)
                                profileViewModel.saveToServer()
                            }
                            navController.popBackStack()
                        }
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Назад",
                            tint = appColors.btnTopBackScreen,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            "Назад",
                            fontSize = 14.sp,
                            color = appColors.btnTopBackScreen
                        )
                    }
                }
            }

            if (currentCategoryCells.isNotEmpty() && currentCategoryCells[0].isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = appColors.barFont,
                        border = BorderStroke(1.dp, appColors.btnBigEmptyBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = currentCategoryCells[0][0].title,
                            color = appColors.textBlackForeAll,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                .fillMaxWidth(),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                CategoryTabs(
                    selectedIndex = selectedCategoryIndex,
                    onSelect = { selectedCategoryIndex = it },
                    appColors = appColors
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                // iOS: отображаем ячейки категории в сетке
            // Каждая категория содержит колонки, в каждой колонке — ячейки
            val hasData = currentCategoryCells.isNotEmpty() &&
                currentCategoryCells.any { col -> col.any { it.title.isNotEmpty() } }
            if (hasData) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Проходим по всем колонкам категории
                        for (colIdx in currentCategoryCells.indices) {
                            val column = currentCategoryCells[colIdx]
                            if (column.isEmpty()) continue

                            // Заголовок колонки (первая ячейка с identType="header")
                            val headerCell = column.firstOrNull { it.identType == "header" }
                            if (headerCell != null && headerCell.title.isNotEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = appColors.barFont,
                                    border = BorderStroke(1.dp, appColors.btnBigEmptyBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = headerCell.title,
                                        color = appColors.textBlackForeAll,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(12.dp),
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }

                            // Ячейки колонки (кроме заголовка)
                            val cells = column.filter { it.identType != "header" }
                            if (cells.isNotEmpty()) {
                                // Сетка 2 колонки для компактности
                                val rows = cells.chunked(2)
                                rows.forEach { rowCells ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        rowCells.forEach { cell ->
                                            RoadMapCell(
                                                cell = cell,
                                                appColors = appColors,
                                                cellColors = cellColorMap,
                                                modifier = Modifier.weight(1f),
                                                onTap = {
                                                    val vibrator = context.getSystemService(
                                                        Context.VIBRATOR_SERVICE
                                                    ) as? Vibrator
                                                    vibrator?.vibrate(
                                                        VibrationEffect.createOneShot(
                                                            10,
                                                            VibrationEffect.DEFAULT_AMPLITUDE
                                                        )
                                                    )
                                                    editColumnIndex = colIdx
                                                    editCellIndex = column.indexOf(cell)
                                                    editTitle = cell.title
                                                    editDescription = cell.description
                                                    editProgress = cell.progress.toFloatOrNull()
                                                        ?: 50f
                                                    showEditOverlay = true
                                                }
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                }
                            }
                        }
                    }
                }
            } else {
                // Пустое состояние
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Нет ячеек. Нажмите + чтобы добавить",
                        fontSize = 16.sp,
                        color = Color.Gray,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Row(
                modifier = Modifier
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .background(
                        appColors.btnTopBackScreen.copy(alpha = 0.3f),
                        RoundedCornerShape(30.dp)
                    )
                    .border(
                        BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)),
                        RoundedCornerShape(30.dp)
                    )
                    .height(50.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (colBtnIdx in 1..3) {
                    if (colBtnIdx < currentCategoryCells.size) {
                        IconButton(
                            onClick = {
                                val updated = currentCategoryCells.toMutableList()
                                val col = updated[colBtnIdx].toMutableList()
                                col.add(
                                    GoalCell(
                                        title = "step",
                                        description = "описание",
                                        progress = "90",
                                        color = "blue",
                                        opacity = "1",
                                        url = "q",
                                        url2 = "w",
                                        imd = UUID.randomUUID().toString(),
                                        numbWin = 0,
                                        numbGoal = 0,
                                        identType = ""
                                    )
                                )
                                updated[colBtnIdx] = col
                                currentCategoryCells = updated
                            }
                        ) {
                            Icon(
                                Icons.Default.AddCircleOutline,
                                contentDescription = "Добавить",
                                tint = Color.Black,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = showEditOverlay,
            enter = slideInHorizontally(
                animationSpec = tween(300),
                initialOffsetX = { it }
            ),
            exit = slideOutHorizontally(
                targetOffsetX = { it }
            )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.13f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { showEditOverlay = false }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { }
                ) {
                    Spacer(modifier = Modifier.height(300.dp))

                    Surface(
                        shape = RoundedCornerShape(35.dp),
                        color = appColors.alertBackG,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = { showEditOverlay = false }) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Назад",
                                        tint = appColors.alertBtnBackG
                                    )
                                }
                                Text(
                                    "Редактировать:",
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color.Black,
                                    modifier = Modifier.weight(1f),
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.width(48.dp))
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            OutlinedTextField(
                                value = editTitle,
                                onValueChange = { editTitle = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        appColors.textFieldBackG,
                                        RoundedCornerShape(10.dp)
                                    ),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = appColors.textFieldForeBorder,
                                    unfocusedBorderColor = Color.Transparent,
                                    cursorColor = Color.Black
                                ),
                                textStyle = LocalTextStyle.current.copy(
                                    fontSize = 20.sp,
                                    color = appColors.textFieldForeG
                                ),
                                maxLines = 6
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            OutlinedTextField(
                                value = editDescription,
                                onValueChange = { editDescription = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        appColors.textFieldBackG,
                                        RoundedCornerShape(10.dp)
                                    ),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = appColors.textFieldForeBorder,
                                    unfocusedBorderColor = Color.Transparent,
                                    cursorColor = Color.Black
                                ),
                                textStyle = LocalTextStyle.current.copy(
                                    fontSize = 16.sp,
                                    color = appColors.textFieldForeG
                                ),
                                maxLines = 10
                            )

                            Spacer(modifier = Modifier.height(16.dp))

                            Text(
                                "Прогресс достижения цели:",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = appColors.alertForeG
                            )

                            Slider(
                                value = editProgress,
                                onValueChange = { editProgress = it },
                                onValueChangeFinished = {
                                    updateCellInCategory(
                                        currentCategoryCells,
                                        editColumnIndex,
                                        editCellIndex,
                                        progress = editProgress.toDouble()
                                    ).also { currentCategoryCells = it }
                                },
                                valueRange = 0f..100f,
                                steps = 99,
                                modifier = Modifier.padding(horizontal = 20.dp),
                                colors = SliderDefaults.colors(
                                    thumbColor = appColors.alertSliderFull,
                                    activeTrackColor = appColors.alertSliderFull,
                                    inactiveTrackColor = appColors.alertSliderNull
                                )
                            )

                            Text(
                                "${editProgress.toInt()}",
                                color = Color.Black
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp)
                                    .background(
                                        Color.Gray.copy(alpha = 0.7f),
                                        RoundedCornerShape(35.dp)
                                    )
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                cellColorMap.forEach { (name, color) ->
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(RoundedCornerShape(13.dp))
                                            .background(color)
                                            .clickable {
                                                updateCellInCategory(
                                                    currentCategoryCells,
                                                    editColumnIndex,
                                                    editCellIndex,
                                                    colorName = name
                                                ).also { currentCategoryCells = it }
                                            }
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                TextButton(
                                    onClick = {
                                        if (editCellIndex != 0) {
                                            val updated = currentCategoryCells.toMutableList()
                                            if (editColumnIndex in updated.indices &&
                                                editCellIndex in updated[editColumnIndex].indices
                                            ) {
                                                updated[editColumnIndex] =
                                                    updated[editColumnIndex].toMutableList().also {
                                                        it.removeAt(editCellIndex)
                                                    }
                                                currentCategoryCells = updated
                                                showEditOverlay = false
                                                val groupIdx = findCategoryIndex(
                                                    cellAllInfo,
                                                    updated
                                                )
                                                if (groupIdx >= 0) {
                                                    val newInfo = cellAllInfo.toMutableList()
                                                    newInfo[groupIdx] = updated.toMutableList()
                                                    profileViewModel.updateCellAllInfo(newInfo)
                                                    profileViewModel.saveToServer()
                                                }
                                            }
                                        }
                                    }
                                ) {
                                    Text(
                                        "Удалить",
                                        color = Color.Red,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp
                                    )
                                }

                                Button(
                                    onClick = {
                                        updateCellInCategory(
                                            currentCategoryCells,
                                            editColumnIndex,
                                            editCellIndex,
                                            title = editTitle,
                                            description = editDescription
                                        ).also { currentCategoryCells = it }
                                        showEditOverlay = false
                                        val groupIdx = findCategoryIndex(
                                            cellAllInfo,
                                            currentCategoryCells
                                        )
                                        if (groupIdx >= 0) {
                                            val newInfo = cellAllInfo.toMutableList()
                                            newInfo[groupIdx] =
                                                currentCategoryCells.toMutableList()
                                            profileViewModel.updateCellAllInfo(newInfo)
                                            profileViewModel.saveToServer()
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = appColors.alertBtnBackG
                                    ),
                                    shape = RoundedCornerShape(15.dp)
                                ) {
                                    Text(
                                        "Сохранить",
                                        color = appColors.alertBtnForeG,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(580.dp))
                }
            }
        }
        }
    }
}

/**
 * Извлекает [[GoalCell]] для одной категории (аналог iOS arrayCells).
 * Структура: [0] = заголовок, [1..3] = колонки с ячейками
 */
private fun getCategoryArrays(
    cellAllInfo: List<List<List<GoalCell>>>,
    categoryIndex: Int
): MutableList<MutableList<GoalCell>> {
    if (cellAllInfo.isEmpty()) {
        return mutableListOf(
            mutableListOf(GoalCell("", "", "0", "cyan", "1", "", "", "header", 0, 0, "")),
            mutableListOf(),
            mutableListOf()
        )
    }
    val category = cellAllInfo.getOrElse(categoryIndex) { emptyList() }
    if (category.isEmpty()) {
        return mutableListOf(
            mutableListOf(GoalCell("", "", "0", "cyan", "1", "", "", "header", 0, 0, "")),
            mutableListOf(),
            mutableListOf()
        )
    }
    val result = mutableListOf<MutableList<GoalCell>>()
    result.add(category[0].toMutableList())
    for (i in 1 until category.size) {
        result.add(category[i].toMutableList())
    }
    while (result.size < 4) {
        result.add(mutableListOf())
    }
    return result
}

/**
 * Находит индекс категории в cellAllInfo по массиву currentCategoryCells
 */
private fun findCategoryIndex(
    cellAllInfo: List<List<List<GoalCell>>>,
    searchCells: List<List<GoalCell>>
): Int {
    if (searchCells.isEmpty() || searchCells[0].isEmpty()) return -1
    val headerId = searchCells[0][0].imd
    for (i in cellAllInfo.indices) {
        if (cellAllInfo[i].isNotEmpty() &&
            cellAllInfo[i][0].isNotEmpty() &&
            cellAllInfo[i][0][0].imd == headerId
        ) return i
    }
    return -1
}

/**
 * Обновляет ячейку в массиве
 */
private fun updateCellInCategory(
    cells: MutableList<MutableList<GoalCell>>,
    columnIndex: Int,
    cellIndex: Int,
    title: String? = null,
    description: String? = null,
    progress: Double? = null,
    colorName: String? = null
): MutableList<MutableList<GoalCell>> {
    val result = cells.toMutableList()
    if (columnIndex in result.indices && cellIndex in result[columnIndex].indices) {
        val cell = result[columnIndex][cellIndex]
        result[columnIndex][cellIndex] = cell.copy(
            title = title ?: cell.title,
            description = description ?: cell.description,
            progress = progress?.toInt()?.toString() ?: cell.progress,
            color = colorName ?: cell.color
        )
    }
    return result
}

/**
 * ProfileHeader — аналог iOS HStack с аватаром + VStack (имя, профессия, страна)
 */
@Composable
private fun ProfileHeader(
    avatarBitmap: Bitmap?,
    name: String,
    profession: String,
    country: String,
    appColors: AppColorScheme
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 10.dp, end = 10.dp, top = 35.dp),
        horizontalArrangement = Arrangement.spacedBy(15.dp),
        verticalAlignment = Alignment.Top
    ) {
        if (avatarBitmap != null) {
            Image(
                bitmap = avatarBitmap.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier
                    .size(100.dp)
                    .clip(CircleShape),
                contentScale = ContentScale.Crop
            )
        } else {
            Box(
                modifier = Modifier
                    .size(100.dp)
                    .clip(RoundedCornerShape(30.dp))
                    .background(Color.Gray.copy(alpha = 0.3f))
            )
        }

        Column(
            modifier = Modifier.padding(top = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = name.ifEmpty { "Имя" },
                fontWeight = FontWeight.Black,
                fontSize = 25.sp
            )
            if (profession.isNotEmpty()) {
                Text(profession, fontSize = 18.sp, fontWeight = FontWeight.Medium)
            }
            if (country.isNotEmpty()) {
                Text(country, fontSize = 18.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

/**
 * CategoryTabs — табы переключения категорий (Работа / Навыки / Хобби)
 */
@Composable
private fun CategoryTabs(
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    appColors: AppColorScheme
) {
    val categories = listOf("Работа", "Навыки", "Хобби")
    Row(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .background(appColors.textFieldBackG, RoundedCornerShape(10.dp))
            .height(40.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        categories.forEachIndexed { index, label ->
            Text(
                text = label,
                modifier = Modifier.clickable { onSelect(index) },
                fontWeight = if (selectedIndex == index) FontWeight.Bold else FontWeight.Normal,
                color = if (selectedIndex == index) appColors.btnBigBackG else Color.Gray,
                fontSize = 16.sp
            )
        }
    }
}

/**
 * RoadMapCell — карточка ячейки роадмапа
 * - Цветной фон + градиентная накладка
 * - Заголовок + описание
 * - Прогресс-бар + иконка (scope/trophy)
 */
@Composable
private fun RoadMapCell(
    cell: GoalCell,
    appColors: AppColorScheme,
    cellColors: Map<String, Color>,
    onTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val progress = cell.progress.toFloatOrNull() ?: 0f
    val isComplete = progress >= 95f
    val cellColor = cellColors[cell.color] ?: cellColors["cyan"] ?: Color(0xFF00BCD4)
    val cellWidth = 140.dp
    val cellHeight = 140.dp

    Card(
        modifier = modifier
            .width(cellWidth)
            .height(cellHeight)
            .padding(vertical = 5.dp)
            .clickable { onTap() },
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = cellColor),
        elevation = CardDefaults.cardElevation(0.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0f),
                                Color.Black.copy(alpha = 0.1f)
                            )
                        ),
                        shape = RoundedCornerShape(20.dp)
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(6.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = cell.title,
                    color = Color.White,
                    fontSize = 13.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 3.dp)
                )

                if (cell.description.isNotEmpty()) {
                    Text(
                        text = cell.description,
                        color = Color.White,
                        fontSize = 11.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 3.dp)
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(60.dp)
                            .height(20.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.White),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        val barWidthFraction = (progress / 100f).coerceIn(0f, 1f)
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(fraction = barWidthFraction)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.Green.copy(alpha = 0.5f))
                        )
                        Text(
                            text = "${progress.toInt()}%",
                            color = Color.Black,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    Icon(
                        imageVector = if (isComplete) Icons.Default.Star else Icons.Default.TravelExplore,
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
