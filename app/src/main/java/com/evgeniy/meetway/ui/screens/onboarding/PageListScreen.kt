package com.evgeniy.meetway.ui.screens.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController

/**
 * Онбординг при первом входе — аналог iOS pageList.swift.
 * Показывает 7 экранов-баннеров с индикатором страниц.
 * На последнем слайде тап → переход на Welcome.
 */
@Composable
fun PageListScreen(navController: NavController) {
    val pages = listOf(
        "Добро пожаловать в MeetWay!" to "Социальная сеть для профессионалов",
        "Создайте профиль" to "Расскажите о своих навыках и достижениях",
        "Добавляйте цели" to "Ставьте цели и отслеживайте прогресс",
        "Находите единомышленников" to "Общайтесь с профессионалами со всего мира",
        "Делитесь достижениями" to "Публикуйте свои успехи в ленте",
        "Исследуйте места" to "Отмечайте города и страны, где вы были",
        "Готово!" to "Начните своё путешествие с MeetWay"
    )
    val colors = listOf(
        Color(0xFF00BCD4), Color(0xFF4CAF50), Color(0xFFFF9800),
        Color(0xFF9C27B0), Color(0xFFE91E63), Color(0xFF2196F3),
        Color(0xFF00BCD4)
    )

    var currentPage by remember { mutableIntStateOf(0) }

    Box(modifier = Modifier.fillMaxSize()) {
        // Page content
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors[currentPage])
                .clickable {
                    if (currentPage == pages.size - 1) {
                        navController.navigate("welcome") {
                            popUpTo("page_list") { inclusive = true }
                        }
                    } else {
                        currentPage++
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(32.dp)
            ) {
                Text(
                    pages[currentPage].first,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    pages[currentPage].second,
                    fontSize = 16.sp,
                    color = Color.White.copy(alpha = 0.85f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }

        // Page indicator dots
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            pages.indices.forEach { index ->
                Box(
                    modifier = Modifier
                        .size(if (index == currentPage) 10.dp else 8.dp)
                        .clip(CircleShape)
                        .background(if (index == currentPage) Color.White else Color.White.copy(alpha = 0.5f))
                )
            }
        }
    }
}
