package com.evgeniy.meetway.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.evgeniy.meetway.ui.theme.AppColorScheme

/**
 * Видеоплеер-кружок — аналог iOS VideoCircleView.swift.
 * Показывает индикатор загрузки видео.
 */
@Composable
fun VideoCircleView(
    appColors: AppColorScheme,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.size(60.dp),
        shape = CircleShape,
        color = appColors.textFieldBackG
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                Icons.Default.PlayArrow,
                contentDescription = "Видео",
                tint = appColors.btnBigBackG,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}
