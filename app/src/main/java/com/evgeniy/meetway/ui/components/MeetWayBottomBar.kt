package com.evgeniy.meetway.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.evgeniy.meetway.ui.theme.LocalAppColors

/**
 * TabBar для главного экрана — ПОЛНЫЙ аналог iOS TapBar2.
 *
 * iOS TapBar2 особенности (все перенесены):
 * - Rectangle c cornerRadius(30), blur(radius: 3)
 * - Overlay stroke .white.opacity(0.3), lineWidth 1
 * - Shadow .black.opacity(0.2), radius 10, x 0, y 5
 * - Width: screen width - 20, Height: 70
 * - 5 иконок: Profile, Chats, [Plus], Search, Settings
 * - Plus: 60x60, cornerRadius(100), offset(y: -10)
 * - Остальные: frame(maxWidth: .infinity), offset(y: -7)
 * - Plus открывает custom alert для добавления карточек
 */
@Composable
fun MainBottomBar(
    selectedTab: Int,
    onTabSelected: (Int) -> Unit,
    showPlusDialog: Boolean,
    onPlusClick: () -> Unit,
    onDismissPlus: () -> Unit,
    onAddSkill: (title: String, description: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val appColors = LocalAppColors.current
    val screenWidth = LocalConfiguration.current.screenWidthDp.dp

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // ─── TabBar2 фон: blur(3) + roundedRect(30) + stroke + shadow (iOS TapBar2) ───
        Box(
            modifier = Modifier
                .width(screenWidth - 20.dp)
                .height(70.dp)
                .shadow(
                    elevation = 10.dp, // iOS: .shadow(color: .black.opacity(0.2), radius: 10, x: 0, y: 5)
                    shape = RoundedCornerShape(30.dp),
                    ambientColor = Color.Black.copy(alpha = 0.2f),
                    spotColor = Color.Black.copy(alpha = 0.2f)
                )
        ) {
            // Blur-фон (iOS: .blur(radius: 3) на Rectangle)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(30.dp))
                    .background(appColors.barFont) // iOS: barFont цвет
                    .blur(radius = 3.dp)
            )
            // Stroke overlay (iOS: .overlay(RoundedRectangle.stroke(.white.opacity(0.3), lineWidth: 1)))
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(30.dp))
                    .background(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.3f),
                                Color.White.copy(alpha = 0.1f)
                            )
                        )
                    )
            )
            // ─── Row с 5 кнопками (iOS: HStack(alignment: .center, spacing: 0)) ───
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 1. Profile — "я"
                InnerTabBarItem(
                    icon = Icons.Default.Person,
                    label = "я",
                    isSelected = selectedTab == 0,
                    onClick = { onTabSelected(0) },
                    appColors = appColors,
                    contentDescription = "Профиль",
                    offsetY = (-7).dp
                )

                // 2. Chats — "чаты"
                InnerTabBarItem(
                    icon = Icons.AutoMirrored.Filled.FormatListBulleted,
                    label = "чаты",
                    isSelected = selectedTab == 1,
                    onClick = { onTabSelected(1) },
                    appColors = appColors,
                    contentDescription = "Чаты",
                    offsetY = (-7).dp
                )

                // 3. Plus — центральная кнопка (iOS: offset(y: -10))
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .offset(y = (-10).dp),
                    contentAlignment = Alignment.Center
                ) {
                    PlusButtonContent(
                        onClick = onPlusClick,
                        appColors = appColors
                    )
                }

                // 4. Search — "поиск"
                InnerTabBarItem(
                    icon = Icons.Default.Search,
                    label = "поиск",
                    isSelected = selectedTab == 3,
                    onClick = { onTabSelected(3) },
                    appColors = appColors,
                    contentDescription = "Поиск",
                    offsetY = (-7).dp
                )

                // 5. Settings — "Настройки"
                InnerTabBarItem(
                    icon = Icons.Default.Settings,
                    label = "Настройки",
                    isSelected = selectedTab == 4,
                    onClick = { onTabSelected(4) },
                    appColors = appColors,
                    contentDescription = "Настройки",
                    offsetY = (-7).dp
                )
            }
        }
    }

    // Custom alert для добавления навыка (как iOS TapBar2 showCustomAlert)
    if (showPlusDialog) {
        AddSkillDialogContent(
            onDismiss = onDismissPlus,
            onSave = { title, desc ->
                onAddSkill(title, desc)
                onDismissPlus()
            }
        )
    }
}

/**
 * Элемент таб-бара внутри Row — использует RowScope.weight().
 * iOS: VStack(alignment: .center) с .frame(maxWidth: .infinity) и .offset(y: -7)
 */
@Composable
private fun RowScope.InnerTabBarItem(
    icon: ImageVector,
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    appColors: com.evgeniy.meetway.ui.theme.AppColorScheme,
    contentDescription: String,
    offsetY: Dp = (-7).dp
) {
    Box(
        modifier = Modifier
            .weight(1f) // iOS: .frame(maxWidth: .infinity)
            .offset(y = offsetY), // iOS: .offset(y: -7)
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.clickable(onClick = onClick)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(25.dp), // iOS: sizeFrame 30, size 25
                tint = if (isSelected) appColors.barSelectBackG else appColors.barIconForeG
            )
            if (label.isNotEmpty()) {
                Text(
                    text = label,
                    fontSize = 12.sp, // iOS: .font(.system(size: 12))
                    color = appColors.barText,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

/**
 * Центральная кнопка Plus внутри Row — использует RowScope.weight().
 * iOS: Image(systemName: "plus.circle"), 60x60, cornerRadius(100),
 *       foreground: barIconForeG, background: barSelectBackG, offset(y: -10)
 */
@Composable
private fun PlusButtonContent(
    onClick: () -> Unit,
    appColors: com.evgeniy.meetway.ui.theme.AppColorScheme
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(56.dp) // iOS: 60x60 size
            .clip(CircleShape) // iOS: .cornerRadius(100)
            .background(appColors.barSelectBackG) // iOS: background: barSelectBackG
    ) {
        Icon(
            imageVector = Icons.Default.Add,
            contentDescription = "Добавить",
            modifier = Modifier.size(32.dp),
            tint = appColors.barIconForeG // iOS: foreground: barIconForeG
        )
    }
}

/**
 * Custom Alert для добавления навыка — ПОЛНЫЙ аналог iOS TapBar2 showCustomAlert.
 *
 * iOS версия (в TapBar2):
 * - ZStack с Rectangle(black.opacity(1), fullscreen) → onTapGesture → dismiss
 * - VStack(white.opacity(0.9), cornerRadius(15), shadow, width=340)
 * - TextField "Название" + TextField "Описание"
 * - Кнопки "Отмена" (gray.opacity(0.2)) + "Сохранить" (blue + white text)
 * - viewModel.addCard(title:description:type:) + viewModel.updateCellAllInfo
 */
@Composable
private fun AddSkillDialogContent(
    onDismiss: () -> Unit,
    onSave: (title: String, description: String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    val appColors = LocalAppColors.current

    // iOS: ZStack с Black fullscreen overlay
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 1f)) // iOS: .fill(Color.black.opacity(1))
            .clickable { onDismiss() } // iOS: .onTapGesture → dismiss
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            // iOS: VStack (white.opacity(0.9), cornerRadius(15), shadow, width=340)
            Surface(
                modifier = Modifier
                    .widthIn(max = 360.dp)
                    .padding(horizontal = 20.dp),
                shape = RoundedCornerShape(15.dp),
                color = Color.White.copy(alpha = 0.9f), // iOS: .background(Color.white.opacity(0.9))
                shadowElevation = 10.dp // iOS: .shadow(radius: 10)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // iOS: Text("Добавить навык").font(.headline)
                    Text(
                        text = "Добавить навык",
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.Black
                    )

                    // iOS: TextField("Название", text: $text1)
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Название") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = appColors.btnBigBackG,
                            unfocusedBorderColor = Color.Gray.copy(alpha = 0.3f)
                        )
                    )

                    // iOS: TextField("Описание", text: $text2)
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Описание") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = appColors.btnBigBackG,
                            unfocusedBorderColor = Color.Gray.copy(alpha = 0.3f)
                        )
                    )

                    // iOS: HStack(spacing: 20) с "Отмена" + "Сохранить"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // iOS: Button("Отмена") .background(Color.gray.opacity(0.2))
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = Color.Black
                            )
                        ) {
                            Text("Отмена")
                        }

                        // iOS: Button("Сохранить") .background(Color.blue) .foregroundColor(.white)
                        Button(
                            onClick = { onSave(title, description) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = appColors.btnBigBackG,
                                contentColor = Color.White
                            )
                        ) {
                            Text("Сохранить")
                        }
                    }
                }
            }
        }
    }
}
