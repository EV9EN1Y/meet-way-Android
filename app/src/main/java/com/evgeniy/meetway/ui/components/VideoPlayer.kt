package com.evgeniy.meetway.ui.components

import android.annotation.SuppressLint
import android.net.Uri
import androidx.compose.animation.*
import androidx.compose.foundation.background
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Видеоплеер — аналог iOS VideoCompanents.swift / VideoPlayerView.
 * Использует Media3 ExoPlayer с поддержкой:
 * - Fullscreen mode
 * - Плейлист (переключение между видео)
 * - Кастомные контролы
 */
@SuppressLint("UnsafeOptInUsageError")
@Composable
fun MeetWayVideoPlayer(
    videoUris: List<String>,
    modifier: Modifier = Modifier,
    autoPlay: Boolean = false,
    showControls: Boolean = true,
    onFullscreenToggle: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var currentIndex by remember { mutableIntStateOf(0) }
    var isPlaying by remember { mutableStateOf(autoPlay) }
    var currentPosition by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var isSeeking by remember { mutableStateOf(false) }

    val exoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            // Добавляем все видео в плейлист
            val mediaItems = videoUris.map { uri ->
                MediaItem.fromUri(Uri.parse(uri))
            }
            if (mediaItems.isNotEmpty()) {
                setMediaItems(mediaItems, currentIndex, 0L)
            }
            prepare()
            if (autoPlay) play()
        }
    }

    // Слушатель для отслеживания прогресса и переключения треков
    DisposableEffect(Unit) {
        val listener = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                currentIndex = exoPlayer.currentMediaItemIndex
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    duration = exoPlayer.duration.coerceAtLeast(1L)
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
        }
        exoPlayer.addListener(listener)

        // Запускаем отслеживание позиции
        scope.launch {
            while (true) {
                if (!isSeeking) {
                    currentPosition = exoPlayer.currentPosition
                }
                delay(100)
            }
        }

        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(250.dp)
            .clip(RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = showControls
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    layoutParams = android.view.ViewGroup.LayoutParams(
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Кнопка fullscreen (правый верхний угол)
        if (onFullscreenToggle != null && showControls) {
            IconButton(
                onClick = onFullscreenToggle,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .size(36.dp)
                    .background(Color.Black.copy(alpha = 0.5f), CircleShape)
            ) {
                Icon(
                    Icons.Default.Fullscreen,
                    contentDescription = "На весь экран",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        // Индикатор плейлиста (если видео больше 1)
        if (videoUris.size > 1 && showControls) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                videoUris.forEachIndexed { index, _ ->
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 3.dp)
                            .size(if (index == currentIndex) 8.dp else 6.dp)
                            .clip(CircleShape)
                            .background(
                                if (index == currentIndex) Color.White
                                else Color.White.copy(alpha = 0.4f)
                            )
                    )
                }
            }
        }

        // Кнопки навигации плейлиста
        if (videoUris.size > 1 && showControls) {
            // Предыдущее
            if (currentIndex > 0) {
                IconButton(
                    onClick = { exoPlayer.seekToPrevious() },
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 8.dp)
                        .size(32.dp)
                        .background(Color.Black.copy(alpha = 0.4f), CircleShape)
                ) {
                    Icon(
                        Icons.Default.SkipPrevious,
                        contentDescription = "Предыдущее",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Следующее
            if (currentIndex < videoUris.size - 1) {
                IconButton(
                    onClick = { exoPlayer.seekToNext() },
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 8.dp)
                        .size(32.dp)
                        .background(Color.Black.copy(alpha = 0.4f), CircleShape)
                ) {
                    Icon(
                        Icons.Default.SkipNext,
                        contentDescription = "Следующее",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

/**
 * Полноэкранный видеоплеер — аналог iOS FullscreenVideoView
 * Открывается как Dialog поверх текущего контента
 */
@SuppressLint("UnsafeOptInUsageError")
@Composable
fun FullscreenVideoPlayer(
    videoUri: String,
    isPresented: Boolean,
    onDismiss: () -> Unit
) {
    if (!isPresented) return

    val context = LocalContext.current
    var isPlaying by remember { mutableStateOf(true) }
    var currentPosition by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var showControls by remember { mutableStateOf(true) }
    var isSeeking by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val exoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            val mediaItem = MediaItem.fromUri(Uri.parse(videoUri))
            setMediaItem(mediaItem)
            prepare()
            play()
        }
    }

    DisposableEffect(Unit) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    duration = exoPlayer.duration.coerceAtLeast(1L)
                }
                if (playbackState == Player.STATE_ENDED) {
                    isPlaying = false
                    exoPlayer.seekTo(0)
                    currentPosition = 0L
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
        }
        exoPlayer.addListener(listener)

        // Progress tracker
        scope.launch {
            while (true) {
                if (!isSeeking) {
                    currentPosition = exoPlayer.currentPosition
                }
                delay(100)
            }
        }

        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    // Auto-hide controls after 3 seconds
    LaunchedEffect(showControls) {
        if (showControls) {
            delay(3000)
            showControls = false
        }
    }

    Dialog(
        onDismissRequest = {
            exoPlayer.pause()
            onDismiss()
        }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable {
                    showControls = !showControls
                }
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = exoPlayer
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        layoutParams = android.view.ViewGroup.LayoutParams(
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            // Контролы (показываются/скрываются)
            AnimatedVisibility(
                visible = showControls,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.4f))
                ) {
                    // Верхняя панель — закрыть
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.Start
                    ) {
                        IconButton(onClick = {
                            exoPlayer.pause()
                            onDismiss()
                        }) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Закрыть",
                                tint = Color.White,
                                modifier = Modifier
                                    .size(40.dp)
                                    .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                                    .padding(8.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    // Центральная кнопка Play/Pause
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        IconButton(
                            onClick = {
                                if (isPlaying) exoPlayer.pause()
                                else exoPlayer.play()
                            },
                            modifier = Modifier.size(80.dp)
                        ) {
                            Icon(
                                if (isPlaying) Icons.Default.PauseCircle
                                else Icons.Default.PlayCircle,
                                contentDescription = if (isPlaying) "Пауза" else "Play",
                                tint = Color.White,
                                modifier = Modifier.size(70.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    // Нижняя панель — прогресс
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.7f))
                            .padding(16.dp)
                    ) {
                        // Прогресс-бар
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = formatTime((currentPosition / 1000f)),
                                fontSize = 12.sp,
                                color = Color.White,
                                modifier = Modifier.width(40.dp)
                            )

                            Slider(
                                value = currentPosition.toFloat(),
                                onValueChange = { newPos ->
                                    isSeeking = true
                                    currentPosition = newPos.toLong()
                                },
                                valueRange = 0f..duration.toFloat(),
                                onValueChangeFinished = {
                                    exoPlayer.seekTo(currentPosition)
                                    isSeeking = false
                                },
                                modifier = Modifier.weight(1f)
                            )

                            Text(
                                text = formatTime((duration / 1000f)),
                                fontSize = 12.sp,
                                color = Color.White,
                                modifier = Modifier.width(40.dp)
                            )
                        }

                        // Кнопки перемотки +/-
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            // Назад 15 сек
                            IconButton(onClick = {
                                val newPos = maxOf(currentPosition - 15_000, 0L)
                                exoPlayer.seekTo(newPos)
                                currentPosition = newPos
                            }) {
                                Icon(
                                    Icons.Default.Replay10,
                                    contentDescription = "-15 сек",
                                    tint = Color.White,
                                    modifier = Modifier.size(28.dp)
                                )
                            }

                            // Вперед 15 сек
                            IconButton(onClick = {
                                val newPos = minOf(currentPosition + 15_000, duration)
                                exoPlayer.seekTo(newPos)
                                currentPosition = newPos
                            }) {
                                Icon(
                                    Icons.Default.Forward10,
                                    contentDescription = "+15 сек",
                                    tint = Color.White,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Компонент для видео-кружка (аналог VideoCircleView из iOS).
 * Показывает превью видео с кнопкой Play.
 */
@Composable
fun VideoCirclePreview(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    thumbnailUrl: String = ""
) {
    Surface(
        modifier = modifier.size(80.dp),
        shape = RoundedCornerShape(40.dp),
        color = Color.Gray.copy(alpha = 0.2f),
        onClick = onClick
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = "▶",
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
    }
}

/**
 * Форматирование времени (аналог iOS formatTime)
 */
private fun formatTime(totalSeconds: Float): String {
    if (totalSeconds.isNaN() || totalSeconds.isInfinite()) return "0:00"
    val total = totalSeconds.toInt()
    val minutes = total / 60
    val seconds = total % 60
    return "%d:%02d".format(minutes, seconds)
}
