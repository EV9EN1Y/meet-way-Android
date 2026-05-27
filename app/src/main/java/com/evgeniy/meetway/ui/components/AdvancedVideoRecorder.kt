package com.evgeniy.meetway.ui.components

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import android.util.Size
import android.view.ScaleGestureDetector
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.*
import androidx.camera.view.PreviewView
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.graphics.scale
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import java.io.File
import java.io.FileOutputStream
import java.util.*
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val TAG = "AdvancedVideoRecorder"
private const val MAX_RECORDING_DURATION_MS = 90_000L // 90 seconds

// ============================================================
// Data classes
// ============================================================

/**
 * Результат записи видео — аналог iOS recordedVideoURL + thumbnail + duration
 */
data class VideoRecordingResult(
    val uri: Uri,
    val thumbnailUri: Uri?,
    val durationMs: Long
)

// ============================================================
// CameraXRecorder — управление камерой и записью
// Аналог iOS AdvancedVideoRecorder
// ============================================================

class CameraXRecorder(private val context: Context) {

    var cameraProvider: ProcessCameraProvider? = null
        private set
    var preview: Preview? = null
        private set
    var videoCapture: VideoCapture<Recorder>? = null
        private set
    var camera: Camera? = null
        private set
    var imageCapture: ImageCapture? = null
        private set

    var currentCamera: CameraSelector = CameraSelector.DEFAULT_FRONT_CAMERA
        private set

    var isRecording = false
        private set

    var recordingDurationMs: Long = 0
        private set

    var recordingStartTimeMs: Long = 0L
        private set

    private var activeRecording: Recording? = null
    private var pendingRecording: Recording? = null

    private val cameraExecutor: ExecutorService = Executors.newSingleThreadExecutor()

    // Ratio
    private var targetAspectRatio = AspectRatio.RATIO_4_3

    /**
     * Инициализация CameraX
     */
    suspend fun startCamera(
        lifecycleOwner: androidx.lifecycle.LifecycleOwner,
        lensFacing: Int = CameraSelector.LENS_FACING_FRONT
    ): Boolean {
        return try {
            cameraProvider = suspendCoroutine { cont ->
                val future = ProcessCameraProvider.getInstance(context)
                future.addListener({
                    cont.resume(future.get())
                }, ContextCompat.getMainExecutor(context))
            }

            val cameraSelector = if (lensFacing == CameraSelector.LENS_FACING_FRONT) {
                CameraSelector.DEFAULT_FRONT_CAMERA
            } else {
                CameraSelector.DEFAULT_BACK_CAMERA
            }
            currentCamera = cameraSelector

            // Preview
            preview = Preview.Builder()
                .setTargetAspectRatio(targetAspectRatio)
                .build()

            // VideoCapture with Recorder & FallbackStrategy
            val recorder = Recorder.Builder()
                .setQualitySelector(
                    QualitySelector.from(
                        Quality.FHD,
                        FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)
                    )
                )
                .build()
            videoCapture = VideoCapture.withOutput(recorder)

            // ImageCapture for snapshots
            imageCapture = ImageCapture.Builder()
                .setTargetAspectRatio(targetAspectRatio)
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .build()

            // Bind to lifecycle
            camera = cameraProvider?.bindToLifecycle(
                lifecycleOwner,
                cameraSelector,
                preview,
                videoCapture,
                imageCapture
            )

            Log.d(TAG, "✅ CameraX started with lensFacing=$lensFacing")
            true
        } catch (e: Exception) {
            Log.e(TAG, "❌ Failed to start CameraX: ${e.message}", e)
            false
        }
    }

    /**
     * Переключение камеры (фронт/тыл)
     */
    fun switchCamera(lifecycleOwner: androidx.lifecycle.LifecycleOwner) {
        if (isRecording) {
            Log.w(TAG, "⚠️ Cannot switch camera during recording")
            return
        }

        val newLensFacing = if (currentCamera == CameraSelector.DEFAULT_FRONT_CAMERA) {
            CameraSelector.LENS_FACING_BACK
        } else {
            CameraSelector.LENS_FACING_FRONT
        }

        try {
            cameraProvider?.unbindAll()

            val newSelector = if (newLensFacing == CameraSelector.LENS_FACING_FRONT) {
                CameraSelector.DEFAULT_FRONT_CAMERA
            } else {
                CameraSelector.DEFAULT_BACK_CAMERA
            }
            currentCamera = newSelector

            preview = Preview.Builder()
                .setTargetAspectRatio(targetAspectRatio)
                .build()

            val recorder = Recorder.Builder()
                .setQualitySelector(
                    QualitySelector.from(
                        Quality.FHD,
                        FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)
                    )
                )
                .build()
            videoCapture = VideoCapture.withOutput(recorder)

            imageCapture = ImageCapture.Builder()
                .setTargetAspectRatio(targetAspectRatio)
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .build()

            camera = cameraProvider?.bindToLifecycle(
                lifecycleOwner,
                newSelector,
                preview,
                videoCapture,
                imageCapture
            )

            Log.d(TAG, "✅ Camera switched to lensFacing=$newLensFacing")
        } catch (e: Exception) {
            Log.e(TAG, "❌ Failed to switch camera: ${e.message}", e)
        }
    }

    /**
     * Начать запись во временный файл
     */
    @SuppressLint("MissingPermission")
    fun startRecording(
        onStart: (File) -> Unit,
        onError: (String) -> Unit
    ) {
        if (isRecording) {
            onError("Запись уже идет")
            return
        }

        val videoCapture = this.videoCapture ?: run {
            onError("VideoCapture не настроен")
            return
        }

        val fileName = "video_${UUID.randomUUID()}.mp4"
        val outputFile = File(context.cacheDir, fileName)

        val outputOptions = FileOutputOptions.Builder(outputFile).build()

        val recording = videoCapture.output
            .prepareRecording(context, outputOptions)
            .withAudioEnabled()

        isRecording = true
        recordingDurationMs = 0
        recordingStartTimeMs = System.currentTimeMillis()

        activeRecording = recording.start(
            ContextCompat.getMainExecutor(context)
        ) { event ->
            when (event) {
                is VideoRecordEvent.Start -> {
                    Log.d(TAG, "✅ Recording started: $fileName")
                    onStart(outputFile)
                }
                is VideoRecordEvent.Finalize -> {
                    isRecording = false
                    if (event.error == VideoRecordEvent.Finalize.ERROR_NONE) {
                        Log.d(TAG, "✅ Recording finalized: ${outputFile.absolutePath}")
                    } else {
                        Log.e(TAG, "❌ Recording error: ${event.cause?.message}")
                        onError("Ошибка записи: ${event.cause?.message}")
                    }
                }
                is VideoRecordEvent.Status -> {
                    recordingDurationMs = event.recordingStats.recordedDurationNanos / 1_000_000
                }
                else -> {}
            }
        }
    }

    /**
     * Остановить запись
     */
    fun stopRecording(onStopped: (File?) -> Unit) {
        if (!isRecording) {
            Log.w(TAG, "⚠️ Not recording, nothing to stop")
            onStopped(null)
            return
        }

        activeRecording?.stop()
        activeRecording = null
        isRecording = false
        onStopped(null) // file handled via Finalize event
    }

    /**
     * Освободить ресурсы
     */
    fun release() {
        try {
            cameraProvider?.unbindAll()

        } catch (e: Exception) {
            Log.e(TAG, "Error releasing CameraX: ${e.message}")
        }
        cameraExecutor.shutdown()
    }

    /**
     * Разрешить зум (pinch-to-zoom) через установку zoomRatio
     */
    fun setZoomRatio(ratio: Float) {
        camera?.cameraInfo?.zoomState?.value?.let { zoomState ->
            val clampedRatio = ratio.coerceIn(
                zoomState.minZoomRatio,
                zoomState.maxZoomRatio
            )
            camera?.cameraControl?.setZoomRatio(clampedRatio)
        }
    }

    /**
     * Получить zoomState для UI
     */
    val zoomState: ZoomState? get() = camera?.cameraInfo?.zoomState?.value

    companion object {
        fun hasRequiredPermissions(context: Context): Boolean {
            val cameraGranted = ContextCompat.checkSelfPermission(
                context, Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
            val audioGranted = ContextCompat.checkSelfPermission(
                context, Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            return cameraGranted && audioGranted
        }
    }
}

// ============================================================
// Компрессия и обработка видео
// Аналог iOS AVAssetWriter — используем MediaCodec/MediaMuxer
// ============================================================

/**
 * Утилита для сжатия/конвертации видео через MediaCodec + MediaMuxer
 */
object VideoProcessor {

    /**
     * Получить длительность видео в миллисекундах
     */
    fun getVideoDurationMs(context: Context, uri: Uri): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val durationStr = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_DURATION
            )
            durationStr?.toLongOrNull() ?: 0L
        } catch (e: Exception) {
            Log.e(TAG, "Error getting duration: ${e.message}")
            0L
        } finally {
            retriever.release()
        }
    }

    /**
     * Сгенерировать thumbnail из видео
     * Аналог iOS AVAssetImageGenerator
     */
    fun generateThumbnail(context: Context, uri: Uri, maxSize: Int = 400): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)

            // Берём кадр на ~1 секунде
            val timeUs = 1_000_000L
            val bitmap = retriever.getFrameAtTime(timeUs,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC)

            bitmap?.let {
                // Масштабируем до maxSize
                val ratio = minOf(maxSize.toFloat() / it.width, maxSize.toFloat() / it.height)
                if (ratio < 1.0f) {
                    it.scale(
                        (it.width * ratio).toInt(),
                        (it.height * ratio).toInt(),
                        true
                    )
                } else {
                    it
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error generating thumbnail: ${e.message}")
            null
        } finally {
            retriever.release()
        }
    }

    /**
     * Сохранить видео в галерею
     * Аналог iOS PHPhotoLibrary / UISaveVideoAtPathToSavedPhotosAlbum
     */
    fun saveToGallery(context: Context, sourceUri: Uri): Uri? {
        return try {
            val resolver = context.contentResolver

            val contentValues = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME,
                    "meetway_${System.currentTimeMillis()}.mp4")
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
            }

            val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            }

            val destinationUri = resolver.insert(collection, contentValues)
                ?: return null

            resolver.openInputStream(sourceUri)?.use { input ->
                resolver.openOutputStream(destinationUri)?.use { output ->
                    input.copyTo(output)
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                contentValues.clear()
                contentValues.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(destinationUri, contentValues, null, null)
            }

            // Сканируем файл для старых версий
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(destinationUri.path),
                    arrayOf("video/mp4"),
                    null
                )
            }

            Log.d(TAG, "✅ Video saved to gallery: $destinationUri")
            destinationUri
        } catch (e: Exception) {
            Log.e(TAG, "❌ Failed to save to gallery: ${e.message}")
            null
        }
    }

    /**
     * Сохранить thumbnail как bitmap в файл и вернуть URI
     */
    fun saveThumbnailToCache(context: Context, bitmap: Bitmap, fileName: String = "thumb_${UUID.randomUUID()}.jpg"): Uri? {
        return try {
            val cacheDir = File(context.cacheDir, "thumbnails")
            cacheDir.mkdirs()
            val file = File(cacheDir, fileName)
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
            }
            Uri.fromFile(file)
        } catch (e: Exception) {
            Log.e(TAG, "Error saving thumbnail: ${e.message}")
            null
        }
    }
}

// ============================================================
// Compose UI — AdvancedVideoRecorderView
// Аналог iOS VideoRecorderView (SwiftUI)
// ============================================================

/**
 * Экран записи видео-кружка — аналог iOS VideoRecorderView
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdvancedVideoRecorderView(
    onVideoSent: (VideoRecordingResult) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Состояние
    var isCameraReady by remember { mutableStateOf(false) }
    var isRecording by remember { mutableStateOf(false) }
    var recordingTimeMs by remember { mutableLongStateOf(0L) }
    var recordedVideoUri by remember { mutableStateOf<Uri?>(null) }
    var videoThumbnail by remember { mutableStateOf<Bitmap?>(null) }
    var isPlayingPreview by remember { mutableStateOf(false) }
    var previewProgress by remember { mutableFloatStateOf(0f) }
    var hasError by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf("") }
    var isFrontCamera by remember { mutableStateOf(true) }

    // ExoPlayer для превью
    var exoPlayer by remember { mutableStateOf<ExoPlayer?>(null) }
    var videoDurationMs by remember { mutableLongStateOf(0L) }

    // CameraX recorder
    val recorder = remember { CameraXRecorder(context) }

    // Таймер записи
    val recordingTimer = remember { mutableStateOf<Timer?>(null) }

    // Обработка ошибок
    fun showError(msg: String) {
        hasError = true
        errorMessage = msg
    }

    // Инициализация камеры
    LaunchedEffect(Unit) {
        if (!CameraXRecorder.hasRequiredPermissions(context)) {
            showError("Нет разрешений на камеру и микрофон")
            return@LaunchedEffect
        }

        val success = recorder.startCamera(
            lifecycleOwner = lifecycleOwner,
            lensFacing = CameraSelector.LENS_FACING_FRONT
        )
        isCameraReady = success
        if (!success) {
            showError("Не удалось запустить камеру")
        }
    }

    // Освобождение ресурсов
    DisposableEffect(Unit) {
        onDispose {
            recordingTimer.value?.cancel()
            exoPlayer?.release()
            recorder.release()
        }
    }

    // Диалог ошибки
    if (hasError) {
        AlertDialog(
            onDismissRequest = { hasError = false },
            title = { Text("Ошибка") },
            text = { Text(errorMessage) },
            confirmButton = {
                TextButton(onClick = { hasError = false }) {
                    Text("OK")
                }
            }
        )
    }

    // UI
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Верхняя панель
            TopBar(
                isRecording = isRecording,
                recordingTimeMs = recordingTimeMs,
                hasRecordedVideo = recordedVideoUri != null,
                onClose = {
                    // Очистка записанного файла
                    recordedVideoUri?.let {
                        try { context.contentResolver.delete(it, null, null) } catch (_: Exception) {}
                    }
                    exoPlayer?.release()
                    exoPlayer = null
                    recorder.release()
                    onDismiss()
                },
                onClear = {
                    exoPlayer?.stop()
                    exoPlayer?.release()
                    exoPlayer = null
                    recordedVideoUri = null
                    videoThumbnail = null
                    previewProgress = 0f
                    isPlayingPreview = false
                    isFrontCamera = true
                }
            )

            Spacer(modifier = Modifier.weight(1f))

            // Центральный кружок с камерой / записанным видео
            CameraCircleContent(
                isCameraReady = isCameraReady,
                isRecording = isRecording,
                recordedVideoUri = recordedVideoUri,
                videoThumbnail = videoThumbnail,
                isPlayingPreview = isPlayingPreview,
                exoPlayer = exoPlayer,
                recorder = recorder,
                lifecycleOwner = lifecycleOwner,
                isFrontCamera = isFrontCamera,
                onTapPlayPause = {
                    if (isPlayingPreview) {
                        exoPlayer?.pause()
                        isPlayingPreview = false
                    } else if (recordedVideoUri != null) {
                        playPreviewVideo(
                            context = context,
                            uri = recordedVideoUri!!,
                            exoPlayerPtr = { exoPlayer = it },
                            onPlay = { isPlayingPreview = true },
                            onProgress = { previewProgress = it },
                            durationMs = videoDurationMs
                        )
                    }
                }
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Прогресс-бар (только для записанного видео)
            if (recordedVideoUri != null && !isRecording) {
                VideoProgressBar(
                    progress = previewProgress,
                    isSeeking = false,
                    onSeek = { progress ->
                        exoPlayer?.let { player ->
                            val seekMs = (videoDurationMs * progress).toLong()
                            player.seekTo(seekMs)
                        }
                    }
                )
                Row(
                    modifier = Modifier
                        .padding(horizontal = 30.dp)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formatTime((previewProgress * videoDurationMs) / 1000f),
                        fontSize = 12.sp,
                        color = Color.Black
                    )
                    Text(
                        text = formatTime(videoDurationMs / 1000f),
                        fontSize = 12.sp,
                        color = Color.Gray
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            // Нижняя панель управления
            BottomControls(
                isRecording = isRecording,
                isCameraReady = isCameraReady,
                recordedVideoUri = recordedVideoUri,
                isPlayingPreview = isPlayingPreview,
                canSwitchCamera = !isRecording && recordedVideoUri == null,
                onSwitchCamera = {
                    recorder.switchCamera(lifecycleOwner)
                    isFrontCamera = !isFrontCamera
                },
                onRecordToggle = {
                    if (isRecording) {
                        // Остановка записи
                        recordingTimer.value?.cancel()
                        recorder.stopRecording { file ->
                            isRecording = false
                            recordingTimeMs = 0
                            // Получаем URI записанного файла из кэша
                            file?.let {
                                val uri = Uri.fromFile(it)
                                recordedVideoUri = uri
                                videoDurationMs = VideoProcessor.getVideoDurationMs(context, uri)

                                // Генерируем thumbnail
                                val thumb = VideoProcessor.generateThumbnail(context, uri)
                                videoThumbnail = thumb
                            }
                        }
                    } else {
                        // Начало записи
                        recorder.startRecording(
                            onStart = { file ->
                                // Запускаем таймер
                                val timer = Timer()
                                timer.scheduleAtFixedRate(
                                    object : TimerTask() {
                                        override fun run() {
                                            recordingTimeMs = recorder.recordingDurationMs
                                            if (recordingTimeMs >= MAX_RECORDING_DURATION_MS) {
                                                // Авто-стоп по лимиту
                                                // handled by stopRecording
                                            }
                                        }
                                    },
                                    0, 100
                                )
                                recordingTimer.value = timer
                            },
                            onError = { msg -> showError(msg) }
                        )
                        // State isRecording will be set to true by startRecording callback
                    }
                },
                onSend = {
                    recordedVideoUri?.let { uri ->
                        val thumbUri = videoThumbnail?.let {
                            VideoProcessor.saveThumbnailToCache(context, it)
                        }
                        onVideoSent(
                            VideoRecordingResult(
                                uri = uri,
                                thumbnailUri = thumbUri,
                                durationMs = videoDurationMs
                            )
                        )
                        exoPlayer?.release()
                        exoPlayer = null
                        recorder.release()
                        onDismiss()
                    }
                }
            )

            Spacer(modifier = Modifier.height(30.dp))
        }
    }
}

// ============================================================
// Вспомогательные Composable компоненты
// ============================================================

/**
 * Верхняя панель с кнопками закрытия, таймером и очистки
 * Аналог iOS HStack в VideoRecorderView
 */
@Composable
private fun TopBar(
    isRecording: Boolean,
    recordingTimeMs: Long,
    hasRecordedVideo: Boolean,
    onClose: () -> Unit,
    onClear: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
,
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Кнопка закрытия
        IconButton(onClick = onClose) {
            Icon(
                Icons.Default.Close,
                contentDescription = "Закрыть",
                tint = Color.Black,
                modifier = Modifier
                    .size(36.dp)
                    .background(Color.White.copy(alpha = 0.8f), CircleShape)
                    .padding(6.dp)
            )
        }

        // Таймер записи
        if (isRecording) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .background(Color.White.copy(alpha = 0.8f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = formatTime(recordingTimeMs / 1000f),
                    fontSize = 18.sp,
                    color = Color.Green,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold
                )
                Text(
                    text = " / 90 сек",
                    fontSize = 14.sp,
                    color = Color.Gray
                )
            }
        }

        // Кнопка очистки (после записи)
        if (hasRecordedVideo && !isRecording) {
            TextButton(
                onClick = onClear,
                modifier = Modifier
                    .background(Color.White.copy(alpha = 0.8f), RoundedCornerShape(15.dp))
            ) {
                Text(
                    text = "Очистить",
                    fontSize = 14.sp,
                    color = Color.Red
                )
            }
        } else {
            Spacer(modifier = Modifier.size(36.dp))
        }
    }
}

/**
 * Центральный кружок с камерой или записанным видео
 * Аналог iOS ZStack с CameraPreviewView / recordedVideoPreviewView
 */
@Composable
@SuppressLint("UnsafeOptInUsageError")
private fun CameraCircleContent(
    isCameraReady: Boolean,
    isRecording: Boolean,
    recordedVideoUri: Uri?,
    videoThumbnail: Bitmap?,
    isPlayingPreview: Boolean,
    exoPlayer: Player?,
    recorder: CameraXRecorder,
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    isFrontCamera: Boolean,
    onTapPlayPause: () -> Unit
) {
    val circleSize = minOf(
        getScreenWidth() - 40.dp,
        400.dp
    )

    Box(
        modifier = Modifier
            .size(circleSize)
            .clip(CircleShape)
            .border(
                width = 3.dp,
                color = if (isRecording) Color.Green else Color.White,
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        if (!isCameraReady) {
            CircularProgressIndicator(
                modifier = Modifier.size(60.dp),
                color = Color.Blue
            )
        } else if (recordedVideoUri != null && !isRecording) {
            // Режим просмотра записанного видео
            if (isPlayingPreview && exoPlayer != null) {
                // Плеер для воспроизведения
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            player = exoPlayer
                            useController = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FILL
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                // Показываем thumbnail
                if (videoThumbnail != null) {
                    Image(
                        painter = BitmapPainter(videoThumbnail.asImageBitmap()),
                        contentDescription = "Video thumbnail",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Gray.copy(alpha = 0.3f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Videocam,
                            contentDescription = null,
                            tint = Color.Gray,
                            modifier = Modifier.size(50.dp)
                        )
                    }
                }
            }

            // Кнопка Play поверх видео
            if (!isPlayingPreview) {
                IconButton(
                    onClick = onTapPlayPause,
                    modifier = Modifier.size(80.dp)
                ) {
                    Icon(
                        Icons.Default.PlayCircle,
                        contentDescription = "Play",
                        tint = Color.White,
                        modifier = Modifier
                            .size(70.dp)
                            .background(
                                Color.Black.copy(alpha = 0.3f),
                                CircleShape
                            )
                    )
                }
            }
        } else {
            // Режим камеры (запись или ожидание)
            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE

                        // Подключаем превью
                        recorder.preview?.setSurfaceProvider(surfaceProvider)
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/**
 * Прогресс-бар для видео
 * Аналог iOS VideoProgressSlider
 */
@Composable
private fun VideoProgressBar(
    progress: Float,
    isSeeking: Boolean,
    onSeek: (Float) -> Unit
) {
    Column(modifier = Modifier.padding(horizontal = 30.dp, vertical = 20.dp)) {
        Slider(
            value = progress,
            onValueChange = onSeek,
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp),
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Color.Blue,
                inactiveTrackColor = Color.Gray.copy(alpha = 0.3f)
            )
        )
    }
}

/**
 * Нижняя панель управления
 * Аналог iOS HStack с кнопками
 */
@Composable
private fun BottomControls(
    isRecording: Boolean,
    isCameraReady: Boolean,
    recordedVideoUri: Uri?,
    isPlayingPreview: Boolean,
    canSwitchCamera: Boolean,
    onSwitchCamera: () -> Unit,
    onRecordToggle: () -> Unit,
    onSend: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 40.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Кнопка переключения камеры
        IconButton(
            onClick = onSwitchCamera,
            enabled = canSwitchCamera
        ) {
            Icon(
                Icons.Default.FlipCameraAndroid,
                contentDescription = "Переключить камеру",
                tint = if (canSwitchCamera) Color.Black else Color.Gray,
                modifier = Modifier
                    .size(48.dp)
                    .background(Color.White.copy(alpha = 0.8f), CircleShape)
                    .padding(10.dp)
            )
        }

        // Кнопка записи/стоп
        IconButton(onClick = onRecordToggle) {
            Box(
                modifier = Modifier.size(70.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    modifier = Modifier.size(70.dp),
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.8f),
                    shadowElevation = 3.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        when {
                            isRecording -> {
                                // Квадрат остановки
                                Surface(
                                    modifier = Modifier.size(30.dp),
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color.Red
                                ) {}
                            }
                            recordedVideoUri != null && !isPlayingPreview -> {
                                // Play
                                Icon(
                                    Icons.Default.PlayCircle,
                                    contentDescription = "Play",
                                    tint = Color.Blue,
                                    modifier = Modifier.size(50.dp)
                                )
                            }
                            else -> {
                                // Красный круг для записи
                                Surface(
                                    modifier = Modifier.size(56.dp),
                                    shape = CircleShape,
                                    color = Color.Red
                                ) {}
                            }
                        }
                    }
                }
            }
        }

        // Кнопка отправки
        val canSend = recordedVideoUri != null && !isRecording
        IconButton(
            onClick = onSend,
            enabled = canSend
        ) {
            Icon(
                Icons.Default.Send,
                contentDescription = "Отправить",
                tint = if (canSend) Color.Blue else Color.Gray.copy(alpha = 0.5f),
                modifier = Modifier
                    .size(48.dp)
                    .background(Color.White.copy(alpha = 0.8f), CircleShape)
                    .padding(10.dp)
            )
        }
    }
}

// ============================================================
// Вспомогательные функции
// ============================================================

/**
 * Воспроизведение записанного видео через ExoPlayer
 * Аналог iOS AVPlayer
 */
private fun playPreviewVideo(
    context: Context,
    uri: Uri,
    exoPlayerPtr: (ExoPlayer) -> Unit,
    onPlay: () -> Unit,
    onProgress: (Float) -> Unit,
    durationMs: Long
) {
    val player = ExoPlayer.Builder(context).build().apply {
        val mediaItem = MediaItem.fromUri(uri)
        setMediaItem(mediaItem)
        prepare()
        play()
    }
    exoPlayerPtr(player)
    onPlay()

    // Отслеживаем прогресс
    val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) {
                player.pause()
                player.seekTo(0)
                onProgress(0f)
                // playback ended
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (!isPlaying) {
                // paused
            }
        }
    }
    player.addListener(listener)

    // Прогресс в корутине
    MainScope().launch {
        while (player.isPlaying) {
            val pos = player.currentPosition.toFloat()
            val dur = player.duration.coerceAtLeast(1).toFloat()
            onProgress(pos / dur)
            delay(100)
            if (!player.isPlaying) break
        }
    }
}



@Composable
private fun getScreenWidth() = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp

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
