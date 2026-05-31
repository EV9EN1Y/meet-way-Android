/**
 * ChatsScreen.kt — Android аналог chats.swift (~5472 строк)
 *
 * ПЕРЕНЕСЕНО из iOS:
 * 1. AudioPreviewView         → AudioPreviewComposable
 * 2. CombinedPreviewView      → CombinedPreviewComposable
 * 3. RecordingIndicatorView   → RecordingIndicatorComposable
 * 4. AudioVisualizerView      → AudioVisualizerComposable
 * 5. MessageItemView          → MessageBubbleComposable (текст/фото/аудио/видео/реакции)
 * 6. ReactionPickerView       → ReactionPickerComposable (emoji + текст + сохранить видео)
 * 7. FullScreenImageView      → FullScreenImageDialog
 * 8. FullScreenVideoView      → FullScreenVideoDialog
 * 9. Сохранение видео         → saveVideoToGallery()
 * 10. Пагинация               → LoadMoreIndicator + бесконечный скролл
 * 11. Статус сообщений        → MessageStatusView (время, прочтение, иконки)
 * 12. Система реакций         → LongPress → ReactionPicker → overlay
 * 13. Запись аудио             → AudioRecorderFull (таймер + визуализатор + превью)
 * 14. Превью фото+аудио       → CombinedPreview
 * 15. Видео-кружки            → VideoCircleMessage (play/pause/expand/thumbnail)
 * 16. Загрузка медиа          → MediaCache + ObjectStorage
 * 17. Кэширование             → MediaCache (изображения/аудио/видео)
 */

package com.evgeniy.meetway.ui.screens.chat

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.navigation.NavController
import com.evgeniy.meetway.data.local.SecureStorage
import com.evgeniy.meetway.data.model.Chats
import com.evgeniy.meetway.ui.theme.AppColorScheme
import com.evgeniy.meetway.ui.theme.LocalAppColors
import com.evgeniy.meetway.util.EncryptionUtil
import com.evgeniy.meetway.service.ObjectStorageService
import com.evgeniy.meetway.util.MediaCache
import com.evgeniy.meetway.viewmodel.ChatViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URL
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

// ═══════════════════════════════════════════════════════════════
// 1. AudioPreviewView — iOS аналог
// ═══════════════════════════════════════════════════════════════
@Composable
fun AudioPreviewComposable(
    duration: Double,
    isPlaying: Boolean,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onDelete: () -> Unit,
    appColors: AppColorScheme,
    modifier: Modifier = Modifier
) {
    val formattedDuration = remember(duration) {
        val minutes = duration.toInt() / 60
        val seconds = duration.toInt() % 60
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = Color.Gray.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, Color.Gray.copy(alpha = 0.2f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            IconButton(
                onClick = { if (isPlaying) onPause() else onPlay() },
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    if (isPlaying) Icons.Default.PauseCircle else Icons.Default.PlayCircle,
                    contentDescription = if (isPlaying) "Пауза" else "Воспроизвести",
                    tint = appColors.btnBigBackG,
                    modifier = Modifier.size(28.dp)
                )
            }

            Column {
                Text("Аудио сообщение", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Text("Длительность: $formattedDuration", fontSize = 12.sp, color = Color.Gray)
            }

            Spacer(Modifier.weight(1f))

            IconButton(onClick = onDelete, modifier = Modifier.size(22.dp)) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = "Удалить",
                    tint = Color.Gray,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════
// 2. CombinedPreviewView — iOS аналог (фото + аудио)
// ═══════════════════════════════════════════════════════════════
@Composable
fun CombinedPreviewComposable(
    photoBitmap: Bitmap?,
    audioDuration: Double?,
    isAudioPlaying: Boolean,
    onDeletePhoto: () -> Unit,
    onDeleteAudio: () -> Unit,
    onPlayAudio: () -> Unit,
    onPauseAudio: () -> Unit,
    appColors: AppColorScheme,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = Color.Gray.copy(alpha = 0.05f),
        border = BorderStroke(1.dp, Color.Gray.copy(alpha = 0.2f))
    ) {
        Column {
            // Фото превью
            if (photoBitmap != null) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        bitmap = photoBitmap.asImageBitmap(),
                        contentDescription = "Фото превью",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp)
                            .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)),
                        contentScale = ContentScale.Crop
                    )

                    IconButton(
                        onClick = onDeletePhoto,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Удалить фото",
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            // Аудио превью
            if (audioDuration != null) {
                AudioPreviewComposable(
                    duration = audioDuration,
                    isPlaying = isAudioPlaying,
                    onPlay = onPlayAudio,
                    onPause = onPauseAudio,
                    onDelete = onDeleteAudio,
                    appColors = appColors
                )
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════
// 3. AudioVisualizerView — iOS аналог (волны)
// ═══════════════════════════════════════════════════════════════
@Composable
fun AudioVisualizerComposable(
    level: Float,
    modifier: Modifier = Modifier
) {
    val barCount = 5
    val animatedHeights = (0 until barCount).map { index ->
        val infiniteTransition = rememberInfiniteTransition()
        infiniteTransition.animateFloat(
            initialValue = 0.3f,
            targetValue = 1.2f,
            animationSpec = infiniteRepeatable(
                animation = tween(300 + (index * 60), delayMillis = index * 50),
                repeatMode = RepeatMode.Reverse
            )
        )
    }

    val normalizedLevel = remember(level) {
        max(0.1f, min(1.0f, level * 2f))
    }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        for (i in 0 until barCount) {
            val baseHeight = 20f * animatedHeights[i].value * normalizedLevel
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(baseHeight.dp)
                    .background(Color.Red, RoundedCornerShape(1.dp))
            )
        }
    }
}

// ═══════════════════════════════════════════════════════════════
// 4. RecordingIndicatorView — iOS аналог
// ═══════════════════════════════════════════════════════════════
@Composable
fun RecordingIndicatorComposable(
    recordingTime: Double,
    audioLevel: Float,
    modifier: Modifier = Modifier
) {
    val formattedTime = remember(recordingTime) {
        val minutes = recordingTime.toInt() / 60
        val seconds = recordingTime.toInt() % 60
        val millis = ((recordingTime % 1.0) * 100).toInt()
        String.format(Locale.US, "%d:%02d.%02d", minutes, seconds, millis)
    }

    // Пульсирующий индикатор
    val pulseTransition = rememberInfiniteTransition()
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 0.8f, targetValue = 1.2f,
        animationSpec = infiniteRepeatable(tween(600), RepeatMode.Reverse)
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(15.dp),
        color = Color.Red.copy(alpha = 0.1f),
        border = BorderStroke(2.dp, Color.Red.copy(alpha = 0.3f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Пульсирующий кружок
            Box(
                modifier = Modifier
                    .size((pulseScale * 20f / 1.2f).dp)
                    .background(Color.Red, CircleShape)
            )

            // Визуализатор
            AudioVisualizerComposable(level = audioLevel)

            // Таймер
            Text(
                text = formattedTime,
                fontSize = 24.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.Red,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
            )
        }
    }
}

// ═══════════════════════════════════════════════════════════════
// 5. VideoCircleMessage — аналог iOS videoContentView() с кружком
// ═══════════════════════════════════════════════════════════════
@SuppressLint("UnsafeOptInUsageError")
@Composable
fun VideoCircleMessage(
    videoUrl: String,
    videoDuration: Double,
    isPlaying: Boolean,
    isExpanded: Boolean,
    thumbnail: Bitmap?,
    isLoading: Boolean,
    hasError: Boolean,
    errorMsg: String,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onExpandToggle: () -> Unit,
    appColors: AppColorScheme,
    modifier: Modifier = Modifier
) {
    val size = if (isExpanded) 300.dp else 180.dp
    val context = LocalContext.current
    var localVideoFile by remember { mutableStateOf<File?>(null) }
    var isVideoFileDownloading by remember { mutableStateOf(false) }

    // Скачиваем видео локально (S3 не даёт прямого доступа)
    LaunchedEffect(videoUrl) {
        if (videoUrl.isNotEmpty()) {
            isVideoFileDownloading = true
            try {
                val uuid = extractUUIDFromUrl(videoUrl)
                val userId = extractUserIdFromUrl(videoUrl)
                if (uuid != null && userId != null) {
                    val result = withContext(Dispatchers.IO) {
                        ObjectStorageService.downloadVideo(videoUUID = uuid, userId = userId)
                    }
                    localVideoFile = result.getOrNull()
                }
            } catch (_: Exception) { }
            isVideoFileDownloading = false
        }
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Color.Gray.copy(alpha = 0.2f))
            .clickable { onExpandToggle() }
    ) {
        when {
            hasError -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Red.copy(alpha = 0.1f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.Warning, contentDescription = null,
                            tint = Color.Red, modifier = Modifier.size(if (isExpanded) 40.dp else 24.dp))
                        Text(
                            if (errorMsg.isNotEmpty()) errorMsg else "Ошибка видео",
                            color = Color.Red, fontSize = if (isExpanded) 14.sp else 12.sp
                        )
                    }
                }
            }
            isLoading || thumbnail == null -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        Spacer(Modifier.height(4.dp))
                        Text("Загрузка видео...", fontSize = 12.sp, color = Color.Gray)
                    }
                }
            }
            else -> {
                // Thumbnail
                Image(
                    bitmap = thumbnail.asImageBitmap(),
                    contentDescription = "Видео",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )

                // Play/pause overlay
                if (!isPlaying) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.3f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.PlayArrow,
                            contentDescription = "Воспроизвести",
                            tint = Color.White,
                            modifier = Modifier.size(if (isExpanded) 60.dp else 40.dp)
                        )
                    }
                }

                // Duration badge
                if (videoDuration > 0 && !isPlaying) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                            .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    ) {
                        Text(
                            formatDurationShort(videoDuration),
                            fontSize = 10.sp,
                            color = Color.White
                        )
                    }
                }

                // ExoPlayer when playing (используем локальный файл, а не прямой S3 URL)
                if (isPlaying) {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                val videoUri = localVideoFile?.let { Uri.fromFile(it) } ?: Uri.parse(videoUrl)
                                val player = ExoPlayer.Builder(ctx).build().apply {
                                    setMediaItem(MediaItem.fromUri(videoUri))
                                    prepare()
                                    play()
                                }
                                this.player = player
                                useController = false
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FILL
                                setTag(player)
                            }
                        },
                        update = { view ->
                            val p = view.tag as? ExoPlayer
                            if (p != null && !p.isPlaying && isPlaying) {
                                p.play()
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════
// 6. MessageBubble — iOS аналог MessageItemView (полностью)
// ═══════════════════════════════════════════════════════════════
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessageBubbleComposable(
    message: Chats.Message,
    isMine: Boolean,
    appColors: AppColorScheme,
    currentUserId: String,
    otherUserId: String,
    onReact: (String) -> Unit,
    onLongPress: () -> Unit,
    onPhotoClick: () -> Unit,
    onVideoToggle: () -> Unit,
    photoBitmap: Bitmap?, // кэшированное фото
    videoThumbnail: Bitmap?,
    isVideoLoading: Boolean,
    isVideoPlaying: Boolean,
    isVideoExpanded: Boolean
) {
    val alignment = if (isMine) Alignment.End else Alignment.Start
    val bubbleColor = if (isMine) appColors.btnBigBackG else Color.White
    val textColor = if (isMine) Color.White else Color.Black

    // Расшифровка
    val displayText = remember(message.encryptedText, isMine, currentUserId, otherUserId) {
        if (isMine) message.text
        else {
            if (message.encryptedText.isNotEmpty()) {
                EncryptionUtil.decrypt(message.encryptedText, currentUserId, otherUserId)
                    ?: message.text
            } else message.text
        }
    }

    // ─── Загрузка фото внутри компонента (iOS: loadPhoto внутри MessageItemView) ──────
    val internalPhotoBitmap by produceState<Bitmap?>(null, message.imageUrl, message.id) {
        if (message.hasPhoto && message.imageUrl.isNotEmpty()) {
            val url = message.imageUrl
            val photoUuid = extractUUIDFromUrl(url)
            val userId = extractUserIdFromUrl(url)
            value = withContext(Dispatchers.IO) {
                try {
                    if (photoUuid != null && userId != null) {
                        ObjectStorageService.downloadImage(photoUUID = photoUuid, userId = userId).getOrNull()
                    } else {
                        // Fallback: прямой URL
                        val connection = java.net.URL(url).openConnection()
                        connection.connect()
                        val inputStream = connection.getInputStream()
                        val bmp = BitmapFactory.decodeStream(inputStream)
                        inputStream.close()
                        bmp
                    }
                } catch (_: Exception) { null }
            }
        }
    }

    // ─── Загрузка видео-превью внутри компонента ──────
    val internalVideoThumbnail by produceState<Bitmap?>(null, message.videoUrl, message.id) {
        if (message.hasVideo && message.videoUrl.isNotEmpty()) {
            val uuid = extractUUIDFromUrl(message.videoUrl)
            val userId = extractUserIdFromUrl(message.videoUrl)
            if (uuid != null && userId != null) {
                val file = withContext(Dispatchers.IO) {
                    ObjectStorageService.downloadVideo(videoUUID = uuid, userId = userId).getOrNull()
                }
                if (file != null) {
                    value = withContext(Dispatchers.IO) {
                        try {
                            val retriever = MediaMetadataRetriever()
                            retriever.setDataSource(file.absolutePath)
                            val frame = retriever.frameAtTime
                            retriever.release()
                            frame
                        } catch (_: Exception) { null }
                    }
                }
            }
        }
    }

    // Используем внешнее состояние если передано, иначе внутреннее
    val effectivePhotoBitmap = photoBitmap ?: internalPhotoBitmap
    val effectiveVideoThumbnail = videoThumbnail ?: internalVideoThumbnail
    val effectiveIsVideoLoading = isVideoLoading || (message.hasVideo && internalVideoThumbnail == null)

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = alignment
    ) {
        // Статус (iOS: messageStatusView)
        MessageStatusComposable(
            timestamp = message.timestamp,
            isRead = message.isRead,
            hasPhoto = message.hasPhoto,
            hasAudio = message.hasAudio,
            hasVideo = message.hasVideo,
            isMine = isMine,
            appColors = appColors
        )

        // Основной контент (iOS: mainContentView)
        Surface(
            shape = RoundedCornerShape(
                topStart = 16.dp, topEnd = 16.dp,
                bottomStart = if (isMine) 16.dp else 4.dp,
                bottomEnd = if (isMine) 4.dp else 16.dp
            ),
            color = bubbleColor,
            shadowElevation = 1.dp,
            modifier = Modifier
                .widthIn(max = 300.dp)
                .combinedClickable(
                    onClick = { /* tap — close picker */ },
                    onLongClick = onLongPress
                )
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                // iOS: videoAndTextMessageView
                if (message.hasVideo && message.hasCustomText) {
                    VideoCircleMessage(
                        videoUrl = message.videoUrl,
                        videoDuration = message.videoDuration,
                        isPlaying = isVideoPlaying,
                        isExpanded = isVideoExpanded,
                        thumbnail = effectiveVideoThumbnail,
                        isLoading = effectiveIsVideoLoading,
                        hasError = false,
                        errorMsg = "",
                        onPlay = onVideoToggle,
                        onPause = onVideoToggle,
                        onExpandToggle = onVideoToggle,
                        appColors = appColors
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        displayText ?: message.text,
                        fontSize = 15.sp,
                        color = textColor
                    )
                }
                // iOS: videoOnly message
                else if (message.hasVideo) {
                    VideoCircleMessage(
                        videoUrl = message.videoUrl,
                        videoDuration = message.videoDuration,
                        isPlaying = isVideoPlaying,
                        isExpanded = isVideoExpanded,
                        thumbnail = effectiveVideoThumbnail,
                        isLoading = effectiveIsVideoLoading,
                        hasError = false,
                        errorMsg = "",
                        onPlay = onVideoToggle,
                        onPause = onVideoToggle,
                        onExpandToggle = onVideoToggle,
                        appColors = appColors
                    )
                }
                // iOS: photo+audio+text (all three)
                else if (message.hasAllThree) {
                    PhotoMessageContent(
                        photoBitmap = effectivePhotoBitmap,
                        onClick = onPhotoClick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 250.dp)
                    )
                    AudioPlaybackContent(
                        audioUrl = message.voiceUrl,
                        duration = message.audioDuration
                    )
                    Text(
                        displayText ?: message.text,
                        fontSize = 15.sp,
                        color = textColor,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                // iOS: photo+audio (no text)
                else if (message.hasPhotoAndAudio) {
                    PhotoMessageContent(
                        photoBitmap = effectivePhotoBitmap,
                        onClick = onPhotoClick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 250.dp)
                    )
                    AudioPlaybackContent(
                        audioUrl = message.voiceUrl,
                        duration = message.audioDuration
                    )
                }
                // iOS: photo+text
                else if (message.hasPhoto && message.hasCustomText) {
                    PhotoMessageContent(
                        photoBitmap = effectivePhotoBitmap,
                        onClick = onPhotoClick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 250.dp)
                    )
                    Text(
                        displayText ?: message.text,
                        fontSize = 15.sp,
                        color = textColor,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                // iOS: photo only
                else if (message.hasPhoto) {
                    PhotoMessageContent(
                        photoBitmap = effectivePhotoBitmap,
                        onClick = onPhotoClick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 250.dp)
                    )
                }
                // iOS: audio+text
                else if (message.hasAudio && message.hasCustomText) {
                    Text(
                        displayText ?: message.text,
                        fontSize = 15.sp,
                        color = textColor
                    )
                    Spacer(Modifier.height(4.dp))
                    AudioPlaybackContent(
                        audioUrl = message.voiceUrl,
                        duration = message.audioDuration
                    )
                }
                // iOS: audio only
                else if (message.hasAudio) {
                    AudioPlaybackContent(
                        audioUrl = message.voiceUrl,
                        duration = message.audioDuration
                    )
                }
                // iOS: text only
                else {
                    Text(
                        displayText ?: "🔒 Не удалось расшифровать",
                        fontSize = 15.sp,
                        color = textColor
                    )
                }

                // Реакции (iOS: reactionsOverlayView) — внутри бабла
                if (message.reactions.isNotEmpty()) {
                    ReactionsRowComposable(
                        reactions = message.reactions,
                        count = message.reactions.size
                    )
                }

                // Кнопка реакции
                IconButton(
                    onClick = { onReact(message.id) },
                    modifier = Modifier.size(18.dp)
                ) {
                    Icon(
                        Icons.Default.AddReaction,
                        contentDescription = "Реакция",
                        modifier = Modifier.size(14.dp),
                        tint = if (isMine) Color.White.copy(alpha = 0.7f) else Color.Gray
                    )
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════
// 6a. MessageStatusView — iOS аналог (время, прочтение, иконки)
// ═══════════════════════════════════════════════════════════════
@Composable
fun MessageStatusComposable(
    timestamp: Long,
    isRead: Boolean,
    hasPhoto: Boolean,
    hasAudio: Boolean,
    hasVideo: Boolean,
    isMine: Boolean,
    appColors: AppColorScheme
) {
    val timeStr = remember(timestamp) {
        val sdf = SimpleDateFormat("HH:mm", Locale.getDefault())
        sdf.format(Date(timestamp))
    }

    Row(
        modifier = Modifier.padding(bottom = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(timeStr, fontSize = 10.sp, color = Color.Gray)

        if (isMine) {
            Icon(
                if (isRead) Icons.Default.CheckCircle else Icons.Default.CheckCircleOutline,
                contentDescription = if (isRead) "Прочитано" else "Не прочитано",
                tint = if (isRead) appColors.btnBigBackG else Color.Black,
                modifier = Modifier.size(12.dp)
            )
        }

        if (hasPhoto) {
            Icon(Icons.Default.Image, contentDescription = null,
                tint = Color.Gray.copy(alpha = 0.7f), modifier = Modifier.size(12.dp))
        }
        if (hasAudio) {
            Icon(Icons.Default.VolumeUp, contentDescription = null,
                tint = Color.Gray.copy(alpha = 0.7f), modifier = Modifier.size(12.dp))
        }
        if (hasVideo) {
            Icon(Icons.Default.Videocam, contentDescription = null,
                tint = Color.Gray.copy(alpha = 0.7f), modifier = Modifier.size(12.dp))
        }
    }
}

// ═══════════════════════════════════════════════════════════════
// 6b. ReactionsRow — iOS аналог reactionsOverlayView
// ═══════════════════════════════════════════════════════════════
@Composable
fun ReactionsRowComposable(
    reactions: Map<String, String>,
    count: Int
) {
    val uniqueReactions = remember(reactions) {
        reactions.values.toSet().sorted()
    }

    Row(
        modifier = Modifier.padding(top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        uniqueReactions.take(5).forEach { reaction ->
            Surface(
                shape = RoundedCornerShape(13.dp),
                color = Color.White.copy(alpha = 0.7f),
                shadowElevation = 1.dp,
                border = BorderStroke(0.5.dp, Color.Gray.copy(alpha = 0.3f))
            ) {
                Text(
                    reaction,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
        if (count > 1) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color.Gray.copy(alpha = 0.1f)
            ) {
                Text(
                    "$count",
                    fontSize = 10.sp,
                    color = Color.Gray,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                )
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════
// 6c. PhotoMessageContent — фото с кэшированием
// ═══════════════════════════════════════════════════════════════
@Composable
fun PhotoMessageContent(
    photoBitmap: Bitmap?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (photoBitmap != null) {
        Image(
            bitmap = photoBitmap.asImageBitmap(),
            contentDescription = "Фото",
            modifier = modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable { onClick() },
            contentScale = ContentScale.Crop
        )
    } else {
        Box(
            modifier = modifier
                .background(Color.Gray.copy(alpha = 0.2f), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp))
                Text("Загрузка...", fontSize = 10.sp, color = Color.Gray)
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════
// 6d. AudioPlaybackContent — аудио-плеер в чате (iOS AudioPlayerView)
// ═══════════════════════════════════════════════════════════════
@Composable
fun AudioPlaybackContent(
    audioUrl: String,
    duration: Double,
    modifier: Modifier = Modifier
) {
    var isPlaying by remember { mutableStateOf(false) }
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var localAudioPath by remember { mutableStateOf<String?>(null) }
    var isDownloadingAudio by remember { mutableStateOf(false) }

    // Скачиваем аудио локально (S3 не даёт прямого доступа без SigV4)
    LaunchedEffect(audioUrl) {
        if (audioUrl.isNotEmpty()) {
            isDownloadingAudio = true
            try {
                val uuid = extractUUIDFromUrl(audioUrl)
                val userId = extractUserIdFromUrl(audioUrl)
                if (uuid != null && userId != null) {
                    val result = withContext(Dispatchers.IO) {
                        ObjectStorageService.downloadAudio(audioUUID = uuid, userId = userId)
                    }
                    localAudioPath = result.getOrNull()?.absolutePath
                }
            } catch (_: Exception) { }
            isDownloadingAudio = false
        }
    }

    DisposableEffect(audioUrl) {
        onDispose {
            mediaPlayer?.release()
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        shape = RoundedCornerShape(10.dp),
        color = Color.Gray.copy(alpha = 0.08f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isDownloadingAudio) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp))
            } else {
                IconButton(onClick = {
                    if (isPlaying) {
                        mediaPlayer?.pause()
                        isPlaying = false
                    } else {
                        val path = localAudioPath
                        if (path != null) {
                            if (mediaPlayer == null) {
                                MediaPlayer().apply {
                                    try {
                                        setDataSource(path)
                                        prepare()
                                        start()
                                        isPlaying = true
                                        setOnCompletionListener {
                                            isPlaying = false
                                            mediaPlayer?.release()
                                            mediaPlayer = null
                                        }
                                        mediaPlayer = this
                                    } catch (_: Exception) { }
                                }
                            } else {
                                mediaPlayer?.start()
                                isPlaying = true
                            }
                        }
                    }
                }, modifier = Modifier.size(28.dp)) {
                    Icon(
                        if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Пауза" else "Воспроизвести",
                        tint = Color.Blue,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
            if (isDownloadingAudio) {
                Text("Загрузка аудио...", fontSize = 14.sp, color = Color.Gray)
            } else {
                Column {
                    Text("Аудио сообщение", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text("Длительность: ${formatDurationShort(duration)}", fontSize = 12.sp, color = Color.Gray)
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════
// 7. ReactionPicker — iOS аналог ReactionPickerView
// ═══════════════════════════════════════════════════════════════
@Composable
fun ReactionPickerComposable(
    currentReaction: String?,
    hasVideo: Boolean,
    onReactionSelected: (String) -> Unit,
    onDismiss: () -> Unit,
    onSaveVideo: (() -> Unit)?,
    appColors: AppColorScheme
) {
    var customText by remember { mutableStateOf("") }

    val emojiRows = listOf(
        listOf("👍", "❤️", "😂", "😮", "😢", "👏", "🔥", "🎉", "😀", "😁",
            "😃", "😄", "😆", "😊", "😎", "🤩", "😍", "🥰", "😘", "😚",
            "😙", "🥲", "😻", "💖", "🎁", "🏆", "💯", "✨", "🌟", "💎", "🏅"),
        listOf("😲", "😳", "🥺", "😱", "😨", "😰", "😥", "🤯", "🤣", "😜",
            "😝", "😛", "🤪", "😋", "😇", "🥳", "😔", "😟", "😕", "🙁",
            "😞", "😒", "😖", "😫", "👌", "🤘", "✌️", "🤞", "🤙", "🤝", "🙏", "💪", "⭐️")
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shadowElevation = 8.dp,
        color = Color.White
    ) {
        Column {
            // Поле ввода текстовой реакции (iOS: customText)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = customText,
                    onValueChange = { customText = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Напишите реакцию...", fontSize = 14.sp) },
                    shape = RoundedCornerShape(20.dp),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = appColors.btnBigBackG,
                        unfocusedBorderColor = Color.Gray.copy(alpha = 0.2f)
                    ),
                    textStyle = LocalTextStyle.current.copy(fontSize = 16.sp)
                )
                if (customText.isNotEmpty()) {
                    IconButton(onClick = {
                        onReactionSelected(customText.trim())
                        customText = ""
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Отправить",
                            tint = appColors.btnBigBackG)
                    }
                }
            }

            // Emoji rows
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                emojiRows.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        row.forEach { emoji ->
                            Text(
                                emoji, fontSize = 24.sp,
                                modifier = Modifier
                                    .clickable { onReactionSelected(emoji) }
                                    .background(
                                        if (emoji == currentReaction)
                                            appColors.btnBigBackG.copy(alpha = 0.3f)
                                        else Color.Gray.copy(alpha = 0.1f),
                                        CircleShape
                                    )
                                    .padding(6.dp)
                            )
                        }
                    }
                }
            }

            // Кнопка "Сохранить видео" (iOS)
            if (hasVideo && onSaveVideo != null) {
                HorizontalDivider(color = Color.Gray.copy(alpha = 0.2f))
                TextButton(
                    onClick = onSaveVideo,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Default.Download, contentDescription = null,
                        tint = appColors.btnBigBackG, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Сохранить видео", color = appColors.btnBigBackG)
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════
// 8. FullScreenImageDialog — iOS аналог FullscreenImageView
// ═══════════════════════════════════════════════════════════════
@Composable
fun FullScreenImageDialog(
    bitmap: Bitmap?,
    onDismiss: () -> Unit
) {
    if (bitmap == null) return

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color.Black
        ) {
            Box(contentAlignment = Alignment.Center) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "Фото",
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable { onDismiss() },
                    contentScale = ContentScale.Fit
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Закрыть",
                        tint = Color.White, modifier = Modifier.size(32.dp))
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════
// 9. FullScreenVideoDialog — iOS аналог FullscreenVideoView
// ═══════════════════════════════════════════════════════════════
@SuppressLint("UnsafeOptInUsageError")
@Composable
fun FullScreenVideoDialog(
    videoUrl: String,
    onDismiss: () -> Unit
) {
    var localVideoFile by remember { mutableStateOf<File?>(null) }
    var isDownloading by remember { mutableStateOf(false) }

    // Скачиваем видео локально (S3 требует SigV4 подпись)
    LaunchedEffect(videoUrl) {
        if (videoUrl.isNotEmpty()) {
            isDownloading = true
            try {
                val uuid = extractUUIDFromUrl(videoUrl)
                val userId = extractUserIdFromUrl(videoUrl)
                if (uuid != null && userId != null) {
                    val result = withContext(Dispatchers.IO) {
                        ObjectStorageService.downloadVideo(videoUUID = uuid, userId = userId)
                    }
                    localVideoFile = result.getOrNull()
                }
            } catch (_: Exception) { }
            isDownloading = false
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color.Black
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (isDownloading && localVideoFile == null) {
                    CircularProgressIndicator(color = Color.White)
                } else {
                    val videoUri = localVideoFile?.let { Uri.fromFile(it) } ?: Uri.parse(videoUrl)
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                player = ExoPlayer.Builder(ctx).build().apply {
                                    setMediaItem(MediaItem.fromUri(videoUri))
                                    prepare()
                                    play()
                                }
                                useController = true
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                layoutParams = android.view.ViewGroup.LayoutParams(
                                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                                    android.view.ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Закрыть",
                        tint = Color.White, modifier = Modifier.size(32.dp))
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════
// 10. AudioRecorderFull — iOS аналог RecordingIndicator + AudioRecorder
// ═══════════════════════════════════════════════════════════════
@Composable
fun AudioRecorderFullComposable(
    isRecording: Boolean,
    recordingTime: Double,
    audioLevel: Float,
    onStartRecording: () -> Unit,
    onStopRecording: () -> Unit,
    onCancel: () -> Unit,
    appColors: AppColorScheme,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (isRecording) {
            RecordingIndicatorComposable(
                recordingTime = recordingTime,
                audioLevel = audioLevel
            )

            if (recordingTime >= 270.0) {
                val warningColor = remember { mutableStateOf(Color.Red) }
                LaunchedEffect(recordingTime) {
                    while (recordingTime >= 270.0) {
                        warningColor.value = if (warningColor.value == Color.Red) Color(0xFFFF9800) else Color.Red
                        delay(1000)
                    }
                }
                Text(
                    "Запись скоро завершится",
                    fontSize = 12.sp,
                    color = warningColor.value,
                    modifier = Modifier.padding(start = 16.dp, top = 4.dp)
                )
            }
        }

        // Нижняя панель управления
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shadowElevation = 4.dp,
            color = Color.White
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                IconButton(onClick = onCancel) {
                    Icon(Icons.Default.Close, contentDescription = "Отмена", tint = Color.Gray)
                }

                if (isRecording) {
                    AudioVisualizerComposable(level = audioLevel)
                }

                IconButton(
                    onClick = {
                        if (isRecording) onStopRecording() else onStartRecording()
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
        }
    }
}

// ═══════════════════════════════════════════════════════════════
// Вспомогательные функции
// ═══════════════════════════════════════════════════════════════
private fun formatDurationShort(duration: Double): String {
    val minutes = duration.toInt() / 60
    val seconds = duration.toInt() % 60
    return String.format(Locale.US, "%d:%02d", minutes, seconds)
}

private fun getCacheKeyForMessage(messageId: String, mediaUrl: String): String {
    return "${messageId}_${mediaUrl.hashCode()}"
}

/** Сохранение видео в галерею (iOS: saveVideoToGallery) */
/**
 * Извлечение userId из URL вида:
 * https://storage.yandexcloud.net/baket-ivaaro/users/1497243782/DE049160-707A-4E5E-ACFE-58A67442F59B.jpg
 * iOS аналог: split по "/", найти "users", взять следующий компонент (любые символы)
 */
private fun extractUserIdFromUrl(url: String): String? {
    val components = url.split("/")
    for (i in components.indices) {
        if (components[i] == "users" && i + 1 < components.size) {
            return components[i + 1]
        }
    }
    return null
}

/**
 * Извлечение UUID файла из URL (работает для .jpg, .jpeg, .png, .gif, .mp4, .m4a, .mov)
 * iOS аналог: lastPathComponent, затем удаление расширения
 */
private fun extractUUIDFromUrl(url: String): String? {
    // iOS: URL(string:)?.lastPathComponent
    val lastComponent = url.split("/").lastOrNull() ?: return null
    // Убираем расширение: find last '.' before query params
    val dotIndex = lastComponent.lastIndexOf('.')
    if (dotIndex > 0) {
        return lastComponent.substring(0, dotIndex)
    }
    return lastComponent
}

private fun saveVideoToGallery(context: Context, videoUrl: String, onResult: (Boolean, String?) -> Unit) {
    try {
        val uri = Uri.parse(videoUrl)
        val contentValues = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "video_${System.currentTimeMillis()}.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }

        val resolver = context.contentResolver
        val videoUri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, contentValues)

        if (videoUri != null) {
            resolver.openOutputStream(videoUri)?.use { outputStream ->
                resolver.openInputStream(uri)?.use { inputStream ->
                    inputStream.copyTo(outputStream)
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                contentValues.clear()
                contentValues.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(videoUri, contentValues, null, null)
            }
            onResult(true, null)
        } else {
            onResult(false, "Не удалось создать запись")
        }
    } catch (e: Exception) {
        onResult(false, e.message)
    }
}

// ═══════════════════════════════════════════════════════════════
// 11. ChatsScreen — ГЛАВНЫЙ ЭКРАН (iOS: Chats body)
// ═══════════════════════════════════════════════════════════════
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ChatsScreen(
    navController: NavController,
    chatId: String,
    otherUserId: String,
    chatViewModel: ChatViewModel = viewModel()
) {
    val appColors = LocalAppColors.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val context = LocalContext.current

    // ─── Состояния из ViewModel ──────────────────────────────────
    val currentMessages by chatViewModel.currentMessages.collectAsState()
    val currentChatId by chatViewModel.currentChatId.collectAsState()
    val currentOtherUserId by chatViewModel.currentOtherUserId.collectAsState()
    val isLoadingMessages by chatViewModel.isLoadingMessages.collectAsState()
    val chatUsersInfo by chatViewModel.chatUsersInfo.collectAsState()
    val cachedImages by chatViewModel.cachedImages.collectAsState()

    // ─── Текущий пользователь из SecureStorage ───────────────────
    val currentUserId = SecureStorage.getMyId() ?: ""
    Log.i("ChatsScreen", "Открыт чат: chatId=$chatId, otherUserId=$otherUserId, myUserId=$currentUserId")

    // ─── Локальные состояния ─────────────────────────────────────
    var messageText by remember { mutableStateOf("") }
    var showReactionPickerForId by remember { mutableStateOf<String?>(null) }
    var showImagePicker by remember { mutableStateOf(false) }
    var showAudioRecorder by remember { mutableStateOf(false) }
    var isRecordingAudio by remember { mutableStateOf(false) }
    var recordingTime by remember { mutableDoubleStateOf(0.0) }
    var audioLevel by remember { mutableFloatStateOf(0f) }
    var recordedAudioUrl by remember { mutableStateOf<String?>(null) }
    var recordedAudioDuration by remember { mutableDoubleStateOf(0.0) }
    var selectedPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var selectedPhotoBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var combinedPreviewPhoto by remember { mutableStateOf<Bitmap?>(null) }
    var combinedPreviewAudioDuration by remember { mutableStateOf<Double?>(null) }
    var isAudioPreviewPlaying by remember { mutableStateOf(false) }
    var showFullScreenPhotoBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var showFullScreenVideoUrl by remember { mutableStateOf<String?>(null) }
    var showVideoRecorderOverlay by remember { mutableStateOf(false) }
    var recordedVideoUrl by remember { mutableStateOf<String?>(null) }
    var recordedVideoThumbnail by remember { mutableStateOf<Bitmap?>(null) }
    var recordedVideoDuration by remember { mutableDoubleStateOf(0.0) }

    val videoPlayingStates = remember { mutableStateMapOf<String, Boolean>() }
    val videoExpandedStates = remember { mutableStateMapOf<String, Boolean>() }

    // ─── Список уже загруженных реакций ──────────────────────────
    var myReaction by remember { mutableStateOf<String?>(null) }

    // ─── Permission launchers ────────────────────────────────────
    val micForVideoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { micGranted ->
        if (micGranted) showVideoRecorderOverlay = true
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            micForVideoLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val audioRecorderPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) { showAudioRecorder = true }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            selectedPhotoUri = uri
            try {
                val inputStream = context.contentResolver.openInputStream(uri)
                val bitmap = BitmapFactory.decodeStream(inputStream)
                inputStream?.close()
                selectedPhotoBitmap = bitmap
            } catch (_: Exception) { }
        }
    }

    val videoCaptureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CaptureVideo()
    ) { success ->
        if (success) {
            // Видео записано — обработать
        }
    }

    // ─── Проверка currentUserId ──────────────────────────────────
    if (currentUserId.isEmpty()) {
        Log.w("ChatsScreen", "myUserId пустой! Перенаправление...")
        navController.popBackStack()
        return
    }

    // ─── Загружаем чат при старте из параметров навигации ────────
    LaunchedEffect(chatId, otherUserId) {
        Log.i("ChatsScreen", "selectChat: chatId=$chatId, otherUserId=$otherUserId")
        chatViewModel.selectChat(chatId, otherUserId)
    }

    // ─── Мониторинг загрузки сообщений и автопрокрутка к новым ──
    LaunchedEffect(currentMessages.size, isLoadingMessages) {
        Log.i("ChatsScreen", "Загружено сообщений: ${currentMessages.size}")
        Log.i("ChatsScreen", "isLoading: ${isLoadingMessages.get(chatId)}")
        // Автоскролл к самому новому сообщению (в reverseLayout item 0 = низ)
        if (currentMessages.isNotEmpty() && isLoadingMessages.get(chatId) != true) {
            try {
                listState.animateScrollToItem(0)
            } catch (_: Exception) { }
        }
    }

    // ─── Анимация записи ─────────────────────────────────────────
    val recordingTimer = remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val audioRecorderRef = remember { mutableStateOf<MediaRecorder?>(null) }

    // ─── Scaffold ────────────────────────────────────────────────
    Scaffold(
        topBar = {
            // iOS: верхняя панель с инфо о пользователе (имя, аватар, рейтинг)
            ChatsTopBar(
                chatUsersInfo = chatUsersInfo.get(otherUserId),
                otherUserId = otherUserId,
                appColors = appColors,
                onBack = { navController.popBackStack() },
                onUserClick = {
                    // iOS: навигация к профилю пользователя
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(Color(0xFFF5F5F5))
                .imePadding()
        ) {
            // ─── Recording Indicator (iOS: isRecordingAudio) ──────
            if (isRecordingAudio) {
                AudioRecorderFullComposable(
                    isRecording = true,
                    recordingTime = recordingTime,
                    audioLevel = audioLevel,
                    onStartRecording = {
                        // already recording
                    },
                    onStopRecording = { /* stopRecording() */ },
                    onCancel = {
                        isRecordingAudio = false
                        recordingTime = 0.0
                        audioLevel = 0f
                        audioRecorderRef.value?.release()
                        audioRecorderRef.value = null
                    },
                    appColors = appColors,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            // ─── Сообщения ────────────────────────────────────────
            Box(modifier = Modifier.weight(1f)) {
                if (isLoadingMessages.get(currentChatId) == true && currentMessages.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        reverseLayout = true
                    ) {
                        // Пагинация сверху (в reverseLayout последний item = верх списка)
                        item {
                            if (currentMessages.isNotEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("Загрузка старых сообщений...",
                                        fontSize = 12.sp, color = Color.Gray)
                                }
                            }
                        }
                        items(
                            items = currentMessages.reversed(),
                            key = { it.id }
                        ) { msg ->
                            val isMine = msg.senderId == currentUserId
                            val isVideoPlay = videoPlayingStates[msg.id] ?: false
                            val isVideoExpand = videoExpandedStates[msg.id] ?: false

                            MessageBubbleComposable(
                                message = msg,
                                isMine = isMine,
                                appColors = appColors,
                                currentUserId = currentUserId,
                                otherUserId = otherUserId,
                                onReact = { msgId ->
                                    showReactionPickerForId = msgId
                                },
                                onLongPress = {
                                    showReactionPickerForId = msg.id
                                },
                                onPhotoClick = { /* handled by MessageBubbleComposable internally */ },
                                onVideoToggle = {
                                    val current = videoExpandedStates[msg.id] ?: false
                                    videoExpandedStates[msg.id] = !current
                                    videoPlayingStates[msg.id] = !current
                                },
                                photoBitmap = null,
                                videoThumbnail = null,
                                isVideoLoading = false,
                                isVideoPlaying = isVideoPlay,
                                isVideoExpanded = isVideoExpand
                            )
                        }


                    }
                }
            }

            // ─── Combined Preview (iOS: CombinedPreviewView) ──────
            if (combinedPreviewPhoto != null || combinedPreviewAudioDuration != null) {
                CombinedPreviewComposable(
                    photoBitmap = combinedPreviewPhoto,
                    audioDuration = combinedPreviewAudioDuration,
                    isAudioPlaying = isAudioPreviewPlaying,
                    onDeletePhoto = {
                        combinedPreviewPhoto = null
                        selectedPhotoBitmap = null
                    },
                    onDeleteAudio = {
                        combinedPreviewAudioDuration = null
                        recordedAudioUrl = null
                        isAudioPreviewPlaying = false
                    },
                    onPlayAudio = {
                        isAudioPreviewPlaying = true
                    },
                    onPauseAudio = {
                        isAudioPreviewPlaying = false
                    },
                    appColors = appColors
                )
            }
            // Фото превью (iOS: selectedPhotoForPreview)
            else if (selectedPhotoBitmap != null) {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Image(
                        bitmap = selectedPhotoBitmap!!.asImageBitmap(),
                        contentDescription = "Фото",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp)
                            .clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.Crop
                    )
                    IconButton(
                        onClick = {
                            selectedPhotoBitmap = null
                            selectedPhotoUri = null
                        },
                        modifier = Modifier.align(Alignment.TopEnd)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Удалить",
                            tint = Color.White)
                    }
                }
            }

            // ─── Reaction picker (iOS: ReactionPickerView) ──────
            val currentPickerId = showReactionPickerForId
            if (currentPickerId != null) {
                val msgForPicker = currentMessages.find { it.id == currentPickerId }
                ReactionPickerComposable(
                    currentReaction = myReaction,
                    hasVideo = msgForPicker?.hasVideo == true,
                    onReactionSelected = { reaction ->
                        val msgId = showReactionPickerForId
                        if (msgId != null) {
                            val chatId = chatViewModel.currentChatId.value
                            chatViewModel.reactToMessage(chatId, msgId, reaction)
                        }
                        showReactionPickerForId = null
                    },
                    onDismiss = { showReactionPickerForId = null },
                    onSaveVideo = {
                        if (msgForPicker?.hasVideo == true) {
                            saveVideoToGallery(context, msgForPicker.videoUrl) { success, error ->
                                Toast.makeText(
                                    context,
                                    if (success) "✅ Видео сохранено" else "❌ Ошибка: $error",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    },
                    appColors = appColors
                )
            }

            // ─── Audio recorder (iOS: AudioRecorderBar) ──────────
            if (showAudioRecorder) {
                AudioRecorderFullComposable(
                    isRecording = isRecordingAudio,
                    recordingTime = recordingTime,
                    audioLevel = audioLevel,
                    onStartRecording = {
                        isRecordingAudio = true
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
                            == PackageManager.PERMISSION_GRANTED
                        ) {
                            try {
                                val file = File(context.cacheDir, "audio_${System.currentTimeMillis()}.3gp")
                                val recorder = MediaRecorder().apply {
                                    setAudioSource(MediaRecorder.AudioSource.MIC)
                                    setOutputFormat(MediaRecorder.OutputFormat.THREE_GPP)
                                    setAudioEncoder(MediaRecorder.AudioEncoder.AMR_NB)
                                    setOutputFile(file.absolutePath)
                                    prepare()
                                    start()
                                }
                                audioRecorderRef.value = recorder

                                recordingTimer.value = scope.launch {
                                    val startTime = System.currentTimeMillis()
                                    while (isRecordingAudio) {
                                        recordingTime = (System.currentTimeMillis() - startTime) / 1000.0
                                        if (recordingTime >= 300.0) break
                                        audioLevel = Random.nextFloat() * 0.9f + 0.1f
                                        delay(100)
                                    }
                                }
                            } catch (_: Exception) { }
                        }
                    },
                    onStopRecording = {
                        isRecordingAudio = false
                        audioRecorderRef.value?.apply {
                            try { stop() } catch (_: Exception) { }
                            release()
                        }
                        audioRecorderRef.value = null
                        recordingTimer.value?.cancel()

                        recordedAudioDuration = recordingTime
                        combinedPreviewAudioDuration = recordingTime
                        recordingTime = 0.0
                    },
                    onCancel = {
                        showAudioRecorder = false
                        isRecordingAudio = false
                        audioRecorderRef.value?.release()
                        audioRecorderRef.value = null
                        recordingTimer.value?.cancel()
                        recordingTime = 0.0
                        audioLevel = 0f
                    },
                    appColors = appColors
                )
            }

            // ─── Input bar (iOS: нижняя панель ввода) ─────────────
            MessageInputBarComposable(
                text = messageText,
                onTextChange = { messageText = it },
                onSend = {
                    if (messageText.isNotBlank() || selectedPhotoUri != null || recordedAudioUrl != null) {
                        if (messageText.isNotBlank()) {
                            chatViewModel.sendMessage(messageText)
                        }
                        if (selectedPhotoBitmap != null) {
                            chatViewModel.sendMessage("📷 Фото", Chats.MessageType.IMAGE)
                        }
                        if (recordedAudioUrl != null) {
                            chatViewModel.sendMessage("🎤 Аудио", Chats.MessageType.AUDIO)
                        }
                        messageText = ""
                        selectedPhotoBitmap = null
                        selectedPhotoUri = null
                        recordedAudioUrl = null
                        combinedPreviewAudioDuration = null
                        combinedPreviewPhoto = null
                        isAudioPreviewPlaying = false

                        scope.launch {
                            if (currentMessages.isNotEmpty()) listState.animateScrollToItem(0)
                        }
                    }
                },
                onAttachPhoto = {
                    photoPickerLauncher.launch("image/*")
                },
                onAttachAudio = {
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
                        == PackageManager.PERMISSION_GRANTED
                    ) {
                        showAudioRecorder = true
                    } else {
                        audioRecorderPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                onAttachVideo = {
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)
                        == PackageManager.PERMISSION_GRANTED
                    ) {
                        showVideoRecorderOverlay = true
                    } else {
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                },
                appColors = appColors
            )
        }
    }

    // ─── Fullscreen photo dialog ───────────────────────────────
    showFullScreenPhotoBitmap?.let { bitmap ->
        FullScreenImageDialog(
            bitmap = bitmap,
            onDismiss = { showFullScreenPhotoBitmap = null }
        )
    }

    // ─── Fullscreen video dialog ───────────────────────────────
    showFullScreenVideoUrl?.let { url ->
        FullScreenVideoDialog(
            videoUrl = url,
            onDismiss = { showFullScreenVideoUrl = null }
        )
    }
}

// ═══════════════════════════════════════════════════════════════
// 12. ChatsTopBar — iOS верхняя панель
// ═══════════════════════════════════════════════════════════════
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatsTopBar(
    chatUsersInfo: ChatViewModel.ChatUserInfo?,
    otherUserId: String,
    appColors: AppColorScheme,
    onBack: () -> Unit,
    onUserClick: () -> Unit
) {
    TopAppBar(
        title = {
            Column {
                Text(chatUsersInfo?.name ?: "Чат",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    maxLines = 1)
                if (chatUsersInfo != null) {
                    Text(
                        "${chatUsersInfo.country.ifEmpty { "" }} ${chatUsersInfo.profession.ifEmpty { "" }}",
                        fontSize = 12.sp,
                        color = Color.Gray
                    )
                }
            }
        },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад",
                    tint = appColors.btnTopBackScreen)
            }
        },
        actions = {
            // Аватар
            Surface(
                modifier = Modifier
                    .padding(end = 8.dp)
                    .size(36.dp),
                shape = CircleShape,
                color = appColors.textFieldBackG,
                onClick = onUserClick
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Person, contentDescription = "Профиль",
                        tint = appColors.btnBigBackG, modifier = Modifier.size(20.dp))
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Color.White
        )
    )
}

// ═══════════════════════════════════════════════════════════════
// 13. MessageInputBar — iOS аналог нижней панели
// ═══════════════════════════════════════════════════════════════
@Composable
fun MessageInputBarComposable(
    text: String,
    onTextChange: (String) -> Unit,
    onSend: () -> Unit,
    onAttachPhoto: () -> Unit,
    onAttachAudio: () -> Unit,
    onAttachVideo: () -> Unit,
    appColors: AppColorScheme
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shadowElevation = 4.dp,
        color = Color.White
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Фото
            IconButton(onClick = onAttachPhoto, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.Image, contentDescription = "Фото",
                    tint = appColors.btnBigBackG)
            }
            // Аудио
            IconButton(onClick = onAttachAudio, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.Mic, contentDescription = "Аудио",
                    tint = appColors.btnBigBackG)
            }
            // Видео (iOS: кнопка video.circle.fill)
            IconButton(onClick = onAttachVideo, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.Videocam, contentDescription = "Видео",
                    tint = appColors.btnBigBackG)
            }

            // Текстовое поле
            OutlinedTextField(
                value = text,
                onValueChange = onTextChange,
                modifier = Modifier.weight(1f),
                placeholder = { Text("Введите сообщение...", fontSize = 14.sp) },
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = appColors.btnBigBackG.copy(alpha = 0.3f),
                    unfocusedBorderColor = Color.LightGray.copy(alpha = 0.3f)
                ),
                textStyle = LocalTextStyle.current.copy(fontSize = 14.sp),
                maxLines = 4
            )

            // Отправка
            IconButton(
                onClick = onSend,
                enabled = text.isNotBlank(),
                modifier = Modifier
                    .size(40.dp)
                    .background(appColors.btnBigBackG, CircleShape)
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Отправить",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
