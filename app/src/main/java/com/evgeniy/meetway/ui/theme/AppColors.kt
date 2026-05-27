package com.evgeniy.meetway.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Аналог iOS setColor + funcColorTheme().
 * Система кастомизации цветовой схемы приложения.
 */
data class AppColorScheme(
    val barFont: Color,
    val barIconBackG: Color,
    val barIconForeG: Color,
    val barText: Color,
    val barSelectBackG: Color,

    val btnTopBackScreen: Color,
    val btnBigBackG: Color,
    val btnBigForeG: Color,
    val btnBigBorder: Color,
    val btnBigEmptyBack: Color,
    val btnBigEmptyFore: Color,
    val btnBigEmptyBorder: Color,

    val textFieldBackG: Color,
    val textFieldForeG: Color,
    val textFieldForeBorder: Color,

    val roadMapBaseCellBackG: Color,
    val roadMapBaseCellForeG: Color,

    val alertBackG: Color,
    val alertForeG: Color,
    val alertSliderFull: Color,
    val alertSliderNull: Color,
    val alertForeDelete: Color,
    val alertBtnBackG: Color,
    val alertBtnForeG: Color,

    val winIconBigCard: Color,
    val goalconBigCard: Color,
    val winIconTop: Color,
    val goalconTop: Color,

    val progressRoadMapCardBackG: Color,
    val progressRoadMapCardForeG: Color,

    val textBlackForeAll: Color,

    val bigCardJobForeTopG: Color,
    val bigCardJobForeDownG: Color,
    val bigCardJobWin: Color,
    val bigCardJobScope: Color,
    val bigCardJobIconBackG: Color,
    val bigCardJobIconText: Color,
)

/**
 * Функция-аналог funcColorTheme(themeColorProfile:) из iOS ViewModel.
 */
fun getAppColorScheme(themeColor: String = "cyan", darkTheme: Boolean = false): AppColorScheme {
    val needColor = when (themeColor.lowercase()) {
        "red" -> Color(0xFFE53935)
        "orange" -> Color(0xFFFF9800)
        "yellow" -> Color(0xFFFDD835)
        "green" -> Color(0xFF43A047)
        "blue" -> Color(0xFF1E88E5)
        "purple" -> Color(0xFF8E24AA)
        "pink" -> Color(0xFFEC407A)
        "gray" -> Color(0xFF757575)
        else -> Color(0xFF00BCD4) // cyan / default
    }

    return AppColorScheme(
        barFont = Color.Black.copy(alpha = 0.3f),
        barIconBackG = Color.Transparent,
        barIconForeG = Color.Black,
        barText = Color.Black,
        barSelectBackG = needColor.copy(alpha = 0.5f),

        btnTopBackScreen = needColor,
        btnBigBackG = needColor,
        btnBigForeG = Color.White,
        btnBigBorder = Color.Transparent,
        btnBigEmptyBack = Color.White,
        btnBigEmptyFore = needColor,
        btnBigEmptyBorder = needColor,

        textFieldBackG = needColor.copy(alpha = 0.2f),
        textFieldForeG = Color.Black,
        textFieldForeBorder = needColor,

        roadMapBaseCellBackG = needColor,
        roadMapBaseCellForeG = Color.White,

        alertBackG = Color.White.copy(alpha = 0.98f),
        alertForeG = Color.Black,
        alertSliderFull = needColor,
        alertSliderNull = Color.Gray.copy(alpha = 0.4f),
        alertForeDelete = needColor,
        alertBtnBackG = needColor,
        alertBtnForeG = Color.Black,

        winIconBigCard = needColor,
        goalconBigCard = Color.Black,
        winIconTop = needColor,
        goalconTop = needColor,

        progressRoadMapCardBackG = needColor,
        progressRoadMapCardForeG = Color.Black,

        textBlackForeAll = Color.Black,

        bigCardJobForeTopG = Color.White,
        bigCardJobForeDownG = Color.Black,
        bigCardJobWin = needColor,
        bigCardJobScope = Color.Black,
        bigCardJobIconBackG = Color.White,
        bigCardJobIconText = Color.Black,
    )
}

/**
 * CompositionLocal для доступа к AppColorScheme в любом Composable.
 */
val LocalAppColors = staticCompositionLocalOf { getAppColorScheme() }
