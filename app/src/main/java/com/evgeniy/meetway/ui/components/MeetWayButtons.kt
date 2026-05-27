package com.evgeniy.meetway.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.evgeniy.meetway.ui.theme.AppColorScheme

/**
 * Фабрика кнопок — ПОЛНЫЙ аналог iOS FactButt.swift.
 *
 * iOS аналог (закомментированный код для справки):
 * ─────────────────────────────────────────────────────────────────────
 * class FactButt {
 *     // Кнопка с иконкой для таб-бара
 *     func fbtnutn(focuse: Bool, size: CGFloat, iconS: String, action: @escaping () -> Void) -> some View {
 *         // focusColor = focuse ? viewModel.theme.barSelectBackG : Color.clear
 *         // Image(systemName: iconS) с фоном focusColor, cornerRadius 40
 *     }
 *
 *     // Кнопка подвала
 *     func tapBar(size: CGFloat, iconS: String, collorFront: Color, collorBack: Color, action: @escaping () -> Void) {
 *         // Image(systemName: iconS) с переданными цветами
 *     }
 * }
 * ─────────────────────────────────────────────────────────────────────
 *
 * Все кнопки используют AppColorScheme для стилизации.
 */

/**
 * Полноразмерная кнопка (iOS: Button с кнопкой "Войти" во Welcome).
 */
@Composable
fun MeetWayButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    appColors: AppColorScheme
) {
    Button(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().padding(vertical = 6.dp),
        shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = appColors.btnBigBackG,
            contentColor = appColors.btnBigForeG
        )
    ) {
        Text(text, modifier = Modifier.padding(vertical = 6.dp))
    }
}

/**
 * Контурная кнопка (iOS: кнопка "Зарегистрироваться" с border).
 */
@Composable
fun MeetWayOutlinedButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    appColors: AppColorScheme
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().padding(vertical = 6.dp),
        shape = RoundedCornerShape(10.dp),
        border = ButtonDefaults.outlinedButtonBorder,
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = appColors.btnBigEmptyBack,
            contentColor = appColors.btnBigEmptyFore
        )
    ) {
        Text(text, modifier = Modifier.padding(vertical = 6.dp))
    }
}

/**
 * Иконка-кнопка для таб-бара (iOS: fbtnutn() с иконкой и фокусом).
 *
 * iOS аналог: Button с Image(systemName: iconS), фон = focusColor, cornerRadius 40.
 * @param isFocused iOS: focusColor = focuse ? theme.barSelectBackG : Color.clear
 * @param size iOS: frame(height: size).frame(width: size)
 */
@Composable
fun MeetWayIconButton(
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    appColors: AppColorScheme,
    isFocused: Boolean = false,
    size: Int = 30
) {
    val focusColor = if (isFocused) appColors.barSelectBackG else Color.Transparent

    IconButton(
        onClick = onClick,
        modifier = modifier
            .size(size.dp)
            .background(
                color = focusColor,
                shape = RoundedCornerShape(40)
            )
    ) {
        icon()
    }
}

/**
 * Иконка-кнопка с ImageVector (обёртка над MeetWayIconButton).
 * iOS аналог: Image(systemName: iconS) в таб-баре.
 */
@Composable
fun MeetWayImageIconButton(
    imageVector: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    appColors: AppColorScheme,
    isFocused: Boolean = false,
    iconSize: Int = 30,
    tint: Color = appColors.barIconForeG
) {
    MeetWayIconButton(
        icon = {
            Icon(
                imageVector = imageVector,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(iconSize.dp)
            )
        },
        onClick = onClick,
        modifier = modifier,
        appColors = appColors,
        isFocused = isFocused,
        size = iconSize + 16 // padding вокруг иконки
    )
}

/**
 * Кнопка подвала (iOS: tapBar()).
 * Простая кнопка с иконкой и фоновой обводкой.
 */
@Composable
fun MeetWayTapBarButton(
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Int = 30,
    frontColor: Color = Color.Black,
    backColor: Color = Color.Transparent
) {
    IconButton(
        onClick = onClick,
        modifier = modifier
            .size(size.dp)
            .background(
                color = backColor.copy(alpha = 0.5f),
                shape = RoundedCornerShape(10)
            )
    ) {
        icon()
    }
}
