package com.evgeniy.meetway.ui.screens.roadmap

import android.content.Context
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
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TravelExplore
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

/**
 * RoadMapsUserViewScreen — ПОЛНЫЙ АНАЛОГ iOS RoadMapsUserView.swift (645 строк).
 *
 * Роадмап ДРУГОГО пользователя (read-only):
 * - Аватар, имя, профессия, страна
 * - Название категории (из [categoryIndex][0][0].title)
 * - 3-колоночная сетка ячеек с прогресс-баром и иконкой (scope/trophy)
 * - Вертикальные соединительные линии между ячейками
 * - Оверлей просмотра ячейки: заголовок + описание (read-only)
 * - Анимация slide-in/slide-out для оверлея
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoadMapsUserViewScreen(
    navController: NavController,
    categoryIndex: Int = 0,
    profileViewModel: ProfileViewModel = viewModel()
) {
    val appColors = LocalAppColors.current
    val context = LocalContext.current
    val alienProfile by profileViewModel.alienProfile.collectAsState()
    val alienAvatar by profileViewModel.alienAvatar.collectAsState()
    val alienCellAllInfo by profileViewModel.alienCellAllInfo.collectAsState()

    var currentCategoryCells by remember(alienCellAllInfo, categoryIndex) {
        mutableStateOf(getAlienCategoryArrays(alienCellAllInfo, categoryIndex))
    }
    LaunchedEffect(alienCellAllInfo, categoryIndex) {
        currentCategoryCells = getAlienCategoryArrays(alienCellAllInfo, categoryIndex)
    }

    var showDetailOverlay by remember { mutableStateOf(false) }
    var detailTitle by remember { mutableStateOf("") }
    var detailDescription by remember { mutableStateOf("") }

    val cellColorMap = remember {
        mapOf(
            "red" to Color(0xFFE53935), "orange" to Color(0xFFFF9800),
            "yellow" to Color(0xFFFDD835), "green" to Color(0xFF43A047),
            "blue" to Color(0xFF1E88E5), "purple" to Color(0xFF8E24AA),
            "pink" to Color(0xFFEC407A), "gray" to Color(0xFF757575),
            "cyan" to Color(0xFF00BCD4)
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.White)
        ) {
            AlienProfileHeader(
                avatarBitmap = alienAvatar,
                name = alienProfile.name,
                profession = alienProfile.profession,
                country = alienProfile.country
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
                IconButton(
                    onClick = { navController.popBackStack() },
                    modifier = Modifier.align(Alignment.CenterStart)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Назад",
                            tint = Color.Black,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            "Назад",
                            fontSize = 17.sp,
                            color = Color.Black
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
            }

            Column(modifier = Modifier.weight(1f)) {
                if (currentCategoryCells.size >= 4) {
                    if (currentCategoryCells.size > 1) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.Top
                            ) {
                                for (colIdx in 1 until minOf(4, currentCategoryCells.size)) {
                                    val column = currentCategoryCells[colIdx]
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        column.forEachIndexed { cellIdx, cell ->
                                            AlienRoadMapCell(
                                                cell = cell,
                                                appColors = appColors,
                                                cellColors = cellColorMap,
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
                                                    detailTitle = cell.title
                                                    detailDescription = cell.description
                                                    showDetailOverlay = true
                                                }
                                            )

                                            if (cellIdx < column.size - 1) {
                                                Box(
                                                    modifier = Modifier
                                                        .width(3.dp)
                                                        .height(20.dp)
                                                        .background(Color.Black.copy(alpha = 0.5f))
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "Нет данных для отображения",
                            color = Color.Gray,
                            fontSize = 16.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }

        AnimatedVisibility(
            visible = showDetailOverlay,
            enter = slideInHorizontally(
                animationSpec = tween(durationMillis = 300),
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
                    ) { showDetailOverlay = false }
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
                            Text(
                                text = detailTitle,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Black,
                                color = appColors.textFieldForeG,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp)
                            )

                            Spacer(modifier = Modifier.height(12.dp))

                            Text(
                                text = detailDescription.ifEmpty { "Нет описания" },
                                fontSize = 18.sp,
                                color = appColors.textFieldForeG,
                                textAlign = TextAlign.Start,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp)
                            )

                            Spacer(modifier = Modifier.height(24.dp))

                            Button(
                                onClick = { showDetailOverlay = false },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = appColors.alertBtnBackG
                                ),
                                shape = RoundedCornerShape(15.dp),
                                modifier = Modifier
                                    .width(200.dp)
                                    .height(35.dp)
                            ) {
                                Text(
                                    "Ок",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = appColors.alertBtnForeG
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                        }
                    }

                    Spacer(modifier = Modifier.height(580.dp))
                }
            }
        }
    }
}

/**
 * Извлекает [[GoalCell]] для одной категории (аналог iOS arrayCellsAlien).
 * Структура: [0] = заголовок, [1..3] = колонки с ячейками
 */
private fun getAlienCategoryArrays(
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
 * AlienProfileHeader — аналог iOS HStack с аватаром + VStack (имя, профессия, страна)
 */
@Composable
private fun AlienProfileHeader(
    avatarBitmap: android.graphics.Bitmap?,
    name: String,
    profession: String,
    country: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(130.dp)
            .padding(start = 10.dp, end = 10.dp, top = 35.dp),
        horizontalArrangement = Arrangement.spacedBy(15.dp),
        verticalAlignment = Alignment.Top
    ) {
        if (avatarBitmap != null) {
            Image(
                bitmap = avatarBitmap.asImageBitmap(),
                contentDescription = "Avatar",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(100.dp)
                    .clip(CircleShape)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(100.dp)
                    .clip(CircleShape)
                    .background(Color.Gray.copy(alpha = 0.3f))
            )
        }

        Column(
            modifier = Modifier
                .padding(top = 0.dp)
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = name.ifEmpty { "Пользователь" },
                fontSize = 25.sp,
                fontWeight = FontWeight.Black,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = profession.ifEmpty { "Профессия" },
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = country.ifEmpty { "Страна" },
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/**
 * AlienRoadMapCell — ячейка роадмапа (iOS: ZStack с Square + VStack)
 * Содержит:
 * - Цветной фон + градиент (iOS: LinearGradient)
 * - Заголовок + описание
 * - Прогресс-бар (iOS: Rectangle + green)
 * - Иконка scope/trophy в зависимости от прогресса
 */
@Composable
private fun AlienRoadMapCell(
    cell: GoalCell,
    appColors: AppColorScheme,
    cellColors: Map<String, Color>,
    onTap: () -> Unit
) {
    val progress = cell.progress.toFloatOrNull() ?: 0f
    val isComplete = progress >= 95f
    val cellColor = cellColors[cell.color] ?: cellColors["cyan"] ?: Color(0xFF00BCD4)
    val cellWidth = 140.dp
    val cellHeight = 140.dp

    Card(
        modifier = Modifier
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
                                Color.Black.copy(alpha = 0.00f),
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
                    fontSize = 16.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 3.dp)
                )

                if (cell.description.isNotEmpty()) {
                    Text(
                        text = cell.description,
                        color = Color.White,
                        fontSize = 14.sp,
                        maxLines = 5,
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
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    Icon(
                        imageVector = if (isComplete) Icons.Default.Star else Icons.Default.TravelExplore,
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(23.dp)
                    )
                }
            }
        }
    }
}
