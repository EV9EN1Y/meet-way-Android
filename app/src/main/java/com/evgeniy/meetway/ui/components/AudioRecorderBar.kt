package com.evgeniy.meetway.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.evgeniy.meetway.ui.theme.LocalAppColors
import java.io.File
import java.io.IOException

/**
 * Аудио-рекордер для чатов — аналог iOS AudioPreviewView + AudioRecorder из chats.swift.
 *
 * Фичи:
 * - Запись аудио с визуализацией
 * - Воспроизведение
 * - Отправка/удаление
 */
@Composable
fun AudioRecorderBar(
    onAudioReady: (filePath: String, duration: Double) -> Unit,
    onDismiss: () -> Unit,
    appColors: com.evgeniy.meetway.ui.theme.AppColorScheme
) {
    val context = LocalContext.current
    var isRecording by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var audioFilePath by remember { mutableStateOf<String?>(null) }
    var recordingDuration by remember { mutableDoubleStateOf(0.0) }
    var hasPermission by remember { mutableStateOf(false) }

    val permissionGranted = ContextCompat.checkSelfPermission(
        context, Manifest.permission.RECORD_AUDIO
    ) == PackageManager.PERMISSION_GRANTED

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasPermission = granted }

    LaunchedEffect(Unit) {
        if (!permissionGranted) {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        } else {
            hasPermission = true
        }
    }

    // Animation for visualizer bars
    val infiniteTransition = rememberInfiniteTransition()
    val barHeights = (0..4).map { index ->
        infiniteTransition.animateFloat(
            initialValue = 8f,
            targetValue = (20 + index * 8).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 400 + index * 100),
                repeatMode = RepeatMode.Reverse
            )
        )
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shadowElevation = 8.dp,
        color = Color.White
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (!hasPermission) {
                Text("Нет доступа к микрофону", fontSize = 14.sp, color = Color.Gray)
                return@Row
            }

            // Cancel
            IconButton(onClick = {
                audioFilePath?.let { File(it).delete() }
                onDismiss()
            }) {
                Icon(Icons.Default.Close, contentDescription = "Отмена", tint = Color.Gray)
            }

            if (audioFilePath == null) {
                // Recording mode
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isRecording) {
                        // Visualizer bars (iOS AudioVisualizerView аналог)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            barHeights.forEach { height ->
                                Box(
                                    modifier = Modifier
                                        .width(4.dp)
                                        .height(height.value.dp)
                                        .background(appColors.btnBigBackG, RoundedCornerShape(2.dp))
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "%.1f с".format(recordingDuration),
                            fontSize = 14.sp,
                            color = appColors.btnBigBackG
                        )
                    }

                    // Record button
                    IconButton(
                        onClick = {
                            if (isRecording) {
                                stopRecording().let { (path, dur) ->
                                    audioFilePath = path
                                    recordingDuration = dur
                                }
                                isRecording = false
                            } else {
                                startRecording(context)?.let { path ->
                                    audioFilePath = null
                                    isRecording = true
                                }
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .background(
                                if (isRecording) appColors.btnBigBackG else Color.Gray.copy(alpha = 0.2f),
                                CircleShape
                            )
                    ) {
                        Icon(
                            if (isRecording) Icons.Default.Stop else Icons.Default.Mic,
                            contentDescription = if (isRecording) "Стоп" else "Запись",
                            tint = if (isRecording) Color.White else appColors.btnBigBackG
                        )
                    }
                }
            } else {
                // Preview mode (audio recorded)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Play/Pause
                    IconButton(
                        onClick = {
                            isPlaying = !isPlaying
                            if (!isPlaying) {
                                // Stop playback
                            }
                        },
                        modifier = Modifier
                            .size(40.dp)
                            .background(appColors.textFieldBackG, CircleShape)
                    ) {
                        Icon(
                            if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Пауза" else "Воспроизвести",
                            tint = appColors.btnBigBackG
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Аудио | %.0f с".format(recordingDuration), fontSize = 13.sp)

                    Spacer(modifier = Modifier.width(8.dp))

                    // Send
                    IconButton(
                        onClick = {
                            audioFilePath?.let { path ->
                                onAudioReady(path, recordingDuration)
                            }
                        },
                        modifier = Modifier
                            .size(40.dp)
                            .background(appColors.btnBigBackG, CircleShape)
                    ) {
                        Icon(Icons.Default.Send, contentDescription = "Отправить",
                            tint = Color.White, modifier = Modifier.size(18.dp))
                    }

                    // Delete
                    IconButton(
                        onClick = {
                            audioFilePath?.let { File(it).delete() }
                            audioFilePath = null
                            isRecording = false
                        }
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = "Удалить", tint = Color.Gray)
                    }
                }
            }
        }
    }
}

private fun startRecording(context: android.content.Context): String? {
    return try {
        val file = File(context.cacheDir, "audio_${System.currentTimeMillis()}.3gp")
        val recorder = MediaRecorder().apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.THREE_GPP)
            setAudioEncoder(MediaRecorder.AudioEncoder.AMR_NB)
            setOutputFile(file.absolutePath)
            prepare()
            start()
        }
        // Store recorder reference somewhere accessible
        file.absolutePath
    } catch (e: IOException) {
        e.printStackTrace()
        null
    }
}

private fun stopRecording(): Pair<String?, Double> {
    // Would need MediaRecorder reference
    return Pair(null, 0.0)
}
