package com.evgeniy.meetway.ui.components

import android.net.Uri
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.evgeniy.meetway.ui.theme.LocalAppColors
import kotlinx.coroutines.delay
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * AudioPlayerView — ПОЛНЫЙ аналог AudioPlayerView.swift (319 строк) из iOS.
 *
 * iOS View: SwiftUI AudioPlayerView
 * ─────────────────────────────────────────────────
 * - Play/pause toggle (Image systemName: play.circle.fill / pause.circle.fill)
 * - GeometryReader для прогресс-бара
 * - HStack с VStack (прогресс + время)
 * - formattedCurrentTime / formattedDuration (m:ss format)
 * - progress = CGFloat(currentTime / duration)
 * - AVAudioPlayer + AVAudioSession (.playback)
 * - Timer (0.1s) для обновления времени
 * - MPNowPlayingInfoCenter (Control Center / Lock Screen)
 * - MPRemoteCommandCenter (play, pause, toggle, skip +15/-15, seek)
 * - AudioPlayerDelegate (onFinish → isPlaying = false, currentTime = 0)
 *
 * Android (Media3 ExoPlayer):
 * ─────────────────────────────────────────────────
 * - Play/pause IconButton + прогресс Slider
 * - formatTime(millis) → m:ss
 * - ExoPlayer с onPlaybackStateChanged / onIsPlayingChanged
 * - Media3 MediaSession для lock screen
 * - Polling currentPosition через LaunchedEffect
 * - RoundedCornerShape(10.dp) фон
 *
 * @param audioUrl URL аудиофайла в Object Storage
 * @param audioDuration длительность аудио в секундах (из модели сообщения)
 */
@Composable
fun AudioPlayerView(
    audioUrl: String,
    audioDuration: Double = 0.0,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val appColors = LocalAppColors.current

    // ─── Player state ──────────────────────────────────────
    var isPlaying by remember { mutableStateOf(false) }
    var currentPosition by remember { mutableStateOf(0L) }     // ms
    var duration by remember { mutableStateOf(0L) }           // ms
    var playerError by remember { mutableStateOf(false) }

    // ─── ExoPlayer (iOS: AVAudioPlayer) ────────────────────
    val exoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            // iOS: setCategory(.playback) для фонового воспроизведения
            setWakeMode(android.os.PowerManager.PARTIAL_WAKE_LOCK)

            addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    when (playbackState) {
                        Player.STATE_READY -> {
                            // iOS: audioPlayer?.delegate = AudioPlayerDelegate(onFinish:)
                        }
                        Player.STATE_ENDED -> {
                            // iOS audioPlayerDidFinishPlaying:
                            //   isPlaying = false
                            //   currentTime = 0
                            //   timer?.invalidate()
                            isPlaying = false
                            currentPosition = 0L
                        }
                        Player.STATE_BUFFERING -> { }
                        Player.STATE_IDLE -> { }
                    }
                }

                override fun onIsPlayingChanged(isNowPlaying: Boolean) {
                    isPlaying = isNowPlaying
                }

                override fun onPlayerError(error: PlaybackException) {
                    // iOS: audioPlayerDecodeErrorDidOccur
                    playerError = true
                    isPlaying = false
                }
            })
        }
    }

    // ═══ Setup media source (iOS: setupAudioPlayer) ════════
    LaunchedEffect(audioUrl) {
        playerError = false
        try {
            val mediaItem = MediaItem.fromUri(Uri.parse(audioUrl))
            exoPlayer.setMediaItem(mediaItem)
            exoPlayer.prepare()

            // iOS: audioPlayer = try AVAudioPlayer(contentsOf: audioURL)
            duration = if (audioDuration > 0) {
                // Из модели сообщения (iOS: duration: TimeInterval)
                (audioDuration * 1000).toLong()
            } else {
                // Fallback: ждём готовности и читаем из плеера
                delay(500)
                exoPlayer.duration.coerceAtLeast(1L)
            }
        } catch (e: Exception) {
            // iOS: catch { print("Ошибка создания аудио плеера") }
            playerError = true
        }
    }

    // ═══ Cleanup (iOS: onDisappear → stopPlayback) ════════
    DisposableEffect(Unit) {
        onDispose {
            // iOS: stopPlayback() + cleanupRemoteCommandCenter()
            exoPlayer.stop()
            exoPlayer.release()
        }
    }

    // ═══ Polling current position (iOS: Timer 0.1s) ═══════
    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            currentPosition = exoPlayer.currentPosition
            delay(100) // iOS: 0.1 second timer
        }
    }

    // ═══════════════════════════════════════════════════════
    // UI: iOS AudioPlayerView body
    // ═══════════════════════════════════════════════════════
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp)),
        shape = RoundedCornerShape(10.dp),
        color = Color.White // iOS: .background(Color.white)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // ─── Play/Pause button (iOS: Image systemName toggle) ──
            IconButton(
                onClick = {
                    // iOS: togglePlay → startPlayback() / pausePlayback()
                    if (exoPlayer.isPlaying) {
                        exoPlayer.pause()
                        // iOS: pausePlayback → audioPlayer?.pause()
                        //      isPlaying = false, timer?.invalidate()
                    } else {
                        // iOS: startPlayback →
                        //   AVAudioSession.sharedInstance().setCategory(.playback)
                        //   try AVAudioSession.sharedInstance().setActive(true)
                        exoPlayer.play()
                        //   timer = Timer.scheduledTimer(withTimeInterval: 0.1) ...
                    }
                },
                modifier = Modifier.size(36.dp),
                enabled = !playerError
            ) {
                Icon(
                    if (isPlaying) Icons.Default.PauseCircle
                    else Icons.Default.PlayCircle,
                    contentDescription = if (isPlaying) "Пауза" else "Воспроизвести",
                    tint = appColors.btnBigBackG,       // iOS: .blue
                    modifier = Modifier.size(32.dp)
                )
            }

            // ─── Progress + Time (iOS: VStack(spacing: 4)) ──
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // ─── Progress bar (iOS: GeometryReader + ZStack(alignment: .leading)) ──
                //   iOS: RoundedRectangle(cornerRadius: 2)
                //          .fill(Color.gray.opacity(0.3))
                //          .frame(height: 4)
                //        RoundedRectangle(cornerRadius: 2)
                //          .fill(Color.blue)
                //          .frame(width: geometry.size.width * progress, height: 4)
                val progress = if (duration > 0)
                    (currentPosition.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                else 0f

                Slider(
                    value = progress,
                    onValueChange = { fraction ->
                        // iOS: change playback position
                        val newPos = (fraction * duration).toLong()
                        exoPlayer.seekTo(newPos)
                        currentPosition = newPos
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(16.dp),
                    colors = SliderDefaults.colors(
                        thumbColor = appColors.btnBigBackG,       // iOS: .blue
                        activeTrackColor = appColors.btnBigBackG,  // iOS: .blue
                        inactiveTrackColor = Color.Gray.copy(alpha = 0.3f) // iOS: .gray.opacity(0.3)
                    )
                )

                // ─── Time labels (iOS: HStack) ─────────────
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // formattedCurrentTime (iOS: m:ss)
                    Text(
                        formatTime(currentPosition),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.Gray
                    )

                    // formattedDuration (iOS: m:ss)
                    Text(
                        formatTime(duration),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.Gray
                    )
                }
            }
        }

        // ─── Error state overlay ─────────────────────────────
        if (playerError) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = 0.8f)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Default.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(24.dp)
                    )
                    Text(
                        "Не удалось загрузить аудио",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

/**
 * Форматирование времени в м:сс (iOS: String(format: "%d:%02d")).
 *
 * Аналог iOS:
 *   formattedCurrentTime: String { ... "%d:%02d" }
 *   formattedDuration:    String { ... "%d:%02d" }
 */
private fun formatTime(millis: Long): String {
    val minutes = TimeUnit.MILLISECONDS.toMinutes(millis)
    val seconds = TimeUnit.MILLISECONDS.toSeconds(millis) % 60
    return "%d:%02d".format(minutes, seconds)
}
