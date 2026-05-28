package com.evgeniy.meetway.service

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import com.evgeniy.meetway.util.AppConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.*
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Yandex Object Storage (S3-совместимое).
 *
 * Полный аналог ObjectStorageYandex из iOS (использует AWSS3 SDK).
 * На Android используем OkHttp + AWS SigV4 подпись (S3 REST API).
 *
 * iOS импорт: AWSS3, AVFAudio, AVFoundation
 * Android аналог: OkHttp, SigV4 signing, локальное кэширование
 *
 * Бакет: "baket-ivaaro"
 * Сжатие фото: JPEG quality 0.4 → 40
 * ACL: public-read для фото
 * Retry: 3 попытки с экспоненциальным бэкоффом
 */
object ObjectStorageService {

    private const val TAG = "ObjectStorageService"

    private const val S3_SERVICE = "s3"
    private const val QUALITY = 40             // JPEG quality 0.4 в iOS → 40 в Android
    private const val MAX_RETRIES = 3
    private const val BUCKET = "baket-ivaaro"

    private val client = OkHttpClient.Builder()
        .connectTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(120, java.util.concurrent.TimeUnit.SECONDS)
        .writeTimeout(120, java.util.concurrent.TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    // Директория кэша для загруженных файлов
    private var cacheDir: File? = null

    /**
     * Инициализация директории кэша (вызвать один раз при старте приложения).
     * Аналог временной директории в iOS (FileManager.default.temporaryDirectory).
     */
    fun initCacheDir(baseCacheDir: File) {
        cacheDir = File(baseCacheDir, "object_storage_cache").apply {
            mkdirs()
            Log.i(TAG, "📁 Cache directory initialized: $absolutePath")
        }
    }

    fun getCacheDir(): File? = cacheDir

    private fun getCacheFile(uuid: String, extension: String): File? {
        val dir = cacheDir ?: return null
        return File(dir, "$uuid.$extension")
    }

    // ========================================================================
    // ═══════════════════════════════════════════════════════════════════════
    // IMAGE METHODS
    // ═══════════════════════════════════════════════════════════════════════
    // ========================================================================

    /**
     * ЗАГРУЗИТЬ ФОТО (первоначальное сохранение).
     * Аналог: ObjectStorageYandex.uploadImage(_:userId:completion:)
     *
     * @param imageData JPEG данные изображения
     * @param userId ID пользователя
     * @param contentType MIME тип (по умолчанию image/jpeg)
     * @param onProgress callback прогресса (0.0..1.0)
     * @return URL загруженного файла
     */
    suspend fun uploadImage(
        imageData: ByteArray,
        userId: String,
        contentType: String = "image/jpeg",
        onProgress: ((Float) -> Unit)? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        retryWithProgress(MAX_RETRIES, onProgress) { progress ->
            try {
                val photoUUID = UUID.randomUUID().toString()
                val key = "users/$userId/$photoUUID.jpg"
                Log.i(TAG, "📸 Uploading image: key=$key, size=${imageData.size} bytes")

                val resultUrl = putObject(
                    key = key,
                    data = imageData,
                    contentType = contentType,
                    acl = "public-read"     // iOS: ACL public-read
                )

                progress?.invoke(1.0f)
                Log.i(TAG, "✅ Image uploaded: $resultUrl")
                Result.success(resultUrl)
            } catch (e: Exception) {
                Log.e(TAG, "❌ Image upload failed: ${e.message}", e)
                Result.failure(e)
            }
        }
    }

    /**
     * Загрузить изображение из Bitmap (сжимает до JPEG quality 0.4).
     * Аналог: iOS uploadImage с UIImage + compressionQuality: 0.4
     */
    suspend fun uploadImage(
        bitmap: Bitmap,
        userId: String,
        onProgress: ((Float) -> Unit)? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, QUALITY, stream)
        Log.d(TAG, "📸 Bitmap compressed: original=${bitmap.byteCount}, compressed=${stream.size()}")
        uploadImage(stream.toByteArray(), userId, "image/jpeg", onProgress)
    }

    /**
     * СКАЧАТЬ ФОТО.
     * Аналог: ObjectStorageYandex.downloadImage(photoUUID:userId:completion:)
     *
     * Поддерживает как UUID, так и полный URL (парсит lastPathComponent).
     * iOS: AWSS3GetObjectRequest → UIImage
     * Android: OkHttp GET → BitmapFactory.decodeByteArray
     */
    suspend fun downloadImage(
        photoUUID: String,
        userId: String
    ): Result<Bitmap> = withContext(Dispatchers.IO) {
        retry(MAX_RETRIES) {
            try {
                val uuid = extractUUID(photoUUID)
                val key = "users/$userId/$uuid.jpg"
                Log.i(TAG, "📥 Downloading image: key=$key")

                val bytes = getObject(key)
                var bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    ?: throw IOException("Failed to decode bitmap from $key")

                // Применяем EXIF ориентацию (iOS делает это автоматически, Android — нет)
                try {
                    val exif = ExifInterface(ByteArrayInputStream(bytes))
                    val orientation = exif.getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                    val matrix = Matrix()
                    when (orientation) {
                        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
                        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
                        ExifInterface.ORIENTATION_TRANSPOSE -> {
                            matrix.preScale(-1f, 1f)
                            matrix.postRotate(90f)
                        }
                        ExifInterface.ORIENTATION_TRANSVERSE -> {
                            matrix.preScale(1f, -1f)
                            matrix.postRotate(90f)
                        }
                    }
                    if (orientation != ExifInterface.ORIENTATION_NORMAL) {
                        val corrected = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
                        if (corrected != bitmap) {
                            bitmap.recycle()
                            bitmap = corrected
                            Log.d(TAG, "🔄 EXIF orientation corrected: $orientation → ${bitmap.width}x${bitmap.height}")
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "⚠️ Не удалось прочитать EXIF: ${e.message}")
                }

                Log.i(TAG, "✅ Image downloaded: ${bitmap.width}x${bitmap.height}")
                Result.success(bitmap)
            } catch (e: Exception) {
                Log.e(TAG, "❌ Image download failed: ${e.message}", e)
                Result.failure(e)
            }
        }
    }

    /**
     * УДАЛИТЬ ФОТО.
     * Аналог: ObjectStorageYandex.deleteImage(photoUUID:userId:completion:)
     * iOS: AWSS3DeleteObjectRequest
     * Android: OkHttp DELETE
     */
    suspend fun deleteImage(
        photoUUID: String,
        userId: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        retry(MAX_RETRIES) {
            try {
                val key = "users/$userId/$photoUUID.jpg"
                Log.i(TAG, "🗑️ Deleting image: key=$key")

                deleteObject(key)

                Log.i(TAG, "✅ Image deleted: $key")
                Result.success(Unit)
            } catch (e: Exception) {
                Log.e(TAG, "❌ Image delete failed: ${e.message}", e)
                Result.failure(e)
            }
        }
    }

    // ========================================================================
    // ═══════════════════════════════════════════════════════════════════════
    // AUDIO METHODS
    // ═══════════════════════════════════════════════════════════════════════
    // ========================================================================

    /**
     * ЗАГРУЗИТЬ АУДИО В OBJECT STORAGE.
     * Аналог: uploadAudioFile (private) из iOS
     *
     * @param audioData бинарные данные аудио (обычно .m4a/MPEG4 AAC)
     * @param userId ID пользователя
     * @param onProgress callback прогресса
     * @return URL загруженного аудиофайла
     */
    suspend fun uploadAudio(
        audioData: ByteArray,
        userId: String,
        onProgress: ((Float) -> Unit)? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        retryWithProgress(MAX_RETRIES, onProgress) { progress ->
            try {
                val audioUUID = UUID.randomUUID().toString()
                val key = "users/$userId/$audioUUID.m4a"
                Log.i(TAG, "🎤 Uploading audio: key=$key, size=${audioData.size} bytes")

                val resultUrl = putObject(
                    key = key,
                    data = audioData,
                    contentType = "audio/mp4"       // iOS: kAudioFormatMPEG4AAC → audio/mp4
                )

                progress?.invoke(1.0f)
                Log.i(TAG, "✅ Audio uploaded: $resultUrl")
                Result.success(resultUrl)
            } catch (e: Exception) {
                Log.e(TAG, "❌ Audio upload failed: ${e.message}", e)
                Result.failure(e)
            }
        }
    }

    /**
     * ЗАГРУЗИТЬ АУДИОФАЙЛ С ДИСКА.
     * Аналог: uploadAudioFile с локального URL из iOS
     */
    suspend fun uploadAudioFromFile(
        file: File,
        userId: String,
        onProgress: ((Float) -> Unit)? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val fileSize = file.length()
            Log.i(TAG, "📦 Audio file size: ${fileSize / 1024.0} KB")
            val audioData = file.readBytes()
            uploadAudio(audioData, userId, onProgress)
        } catch (e: Exception) {
            Log.e(TAG, "❌ Failed to read audio file: ${e.message}", e)
            Result.failure(e)
        }
    }

    /**
     * СКАЧАТЬ АУДИОФАЙЛ ИЗ OBJECT STORAGE (с кэшированием).
     * Аналог: ObjectStorageYandex.downloadAudio(audioUUID:userId:completion:)
     *
     * Поддерживает как UUID, так и полный URL.
     * iOS: AWSS3GetObjectRequest → временный .m4a файл
     * Android: OkHttp GET → кэшированный файл
     */
    suspend fun downloadAudio(
        audioUUID: String,
        userId: String
    ): Result<File> = withContext(Dispatchers.IO) {
        retry(MAX_RETRIES) {
            try {
                val uuid = extractUUID(audioUUID)
                val key = "users/$userId/$uuid.m4a"
                Log.i(TAG, "🎧 Downloading audio: key=$key")

                // Проверка кэша
                val cacheFile = getCacheFile(uuid, "m4a")
                if (cacheFile?.exists() == true && cacheFile.length() > 0) {
                    Log.i(TAG, "✅ Audio loaded from cache: ${cacheFile.absolutePath}")
                    return@retry Result.success(cacheFile)
                }

                val bytes = getObject(key)
                Log.i(TAG, "✅ Audio data received: ${bytes.size} bytes")

                // Сохраняем в кэш или временный файл
                val tempFile = cacheFile ?: File.createTempFile("audio_${uuid}", ".m4a")
                tempFile.writeBytes(bytes)

                Log.i(TAG, "🎵 Audio downloaded: ${tempFile.absolutePath}")
                Result.success(tempFile)
            } catch (e: Exception) {
                Log.e(TAG, "❌ Audio download failed: ${e.message}", e)
                Result.failure(e)
            }
        }
    }

    /**
     * УДАЛИТЬ АУДИОФАЙЛ ИЗ OBJECT STORAGE.
     * Аналог: ObjectStorageYandex.deleteAudio(audioUUID:userId:completion:)
     * iOS: AWSS3DeleteObjectRequest
     */
    suspend fun deleteAudio(
        audioUUID: String,
        userId: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        retry(MAX_RETRIES) {
            try {
                val key = "users/$userId/$audioUUID.m4a"
                Log.i(TAG, "🗑️ Deleting audio: key=$key")

                deleteObject(key)

                // Очищаем кэш (как iOS удаляет локальный файл)
                getCacheFile(audioUUID, "m4a")?.let {
                    if (it.exists()) {
                        it.delete()
                        Log.d(TAG, "🗑️ Audio cache cleared: ${it.name}")
                    }
                }

                Log.i(TAG, "✅ Audio deleted: $key")
                Result.success(Unit)
            } catch (e: Exception) {
                Log.e(TAG, "❌ Audio delete failed: ${e.message}", e)
                Result.failure(e)
            }
        }
    }

    // ========================================================================
    // ═══════════════════════════════════════════════════════════════════════
    // VIDEO METHODS
    // ═══════════════════════════════════════════════════════════════════════
    // ========================================================================

    /**
     * ЗАГРУЗИТЬ ВИДЕО В OBJECT STORAGE.
     * Аналог: ObjectStorageYandex.uploadVideo(_:userId:completion:)
     *
     * iOS: AWSS3PutObjectRequest → .mp4
     * Android: OkHttp PUT
     *
     * @param videoData бинарные данные видео (.mp4)
     * @param userId ID пользователя
     * @param onProgress callback прогресса
     * @return URL загруженного видеофайла
     */
    suspend fun uploadVideo(
        videoData: ByteArray,
        userId: String,
        onProgress: ((Float) -> Unit)? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        retryWithProgress(MAX_RETRIES, onProgress) { progress ->
            try {
                val videoUUID = UUID.randomUUID().toString()
                val key = "users/$userId/$videoUUID.mp4"
                Log.i(TAG, "🎬 Uploading video: key=$key, size=${videoData.size} bytes (${videoData.size / 1024.0 / 1024.0} MB)")

                val resultUrl = putObject(
                    key = key,
                    data = videoData,
                    contentType = "video/mp4"
                )

                progress?.invoke(1.0f)
                Log.i(TAG, "✅ Video uploaded: $resultUrl")
                Result.success(resultUrl)
            } catch (e: Exception) {
                Log.e(TAG, "❌ Video upload failed: ${e.message}", e)
                Result.failure(e)
            }
        }
    }

    /**
     * ЗАГРУЗИТЬ ВИДЕОФАЙЛ С ДИСКА.
     * Аналог: iOS uploadVideo с локального URL
     */
    suspend fun uploadVideoFromFile(
        file: File,
        userId: String,
        onProgress: ((Float) -> Unit)? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val fileSizeMB = file.length() / (1024.0 * 1024.0)
            Log.i(TAG, "📦 Video file size: ${"%.2f".format(fileSizeMB)} MB")

            if (!file.exists()) {
                return@withContext Result.failure(
                    IOException("Video file not found: ${file.absolutePath}")
                )
            }

            val videoData = file.readBytes()
            uploadVideo(videoData, userId, onProgress)
        } catch (e: Exception) {
            Log.e(TAG, "❌ Failed to read video file: ${e.message}", e)
            Result.failure(e)
        }
    }

    /**
     * СКАЧАТЬ ВИДЕО ИЗ OBJECT STORAGE (с кэшированием).
     * Аналог: ObjectStorageYandex.downloadVideo(videoUUID:userId:completion:)
     *
     * iOS: AWSS3GetObjectRequest → временный .mp4 файл
     * Android: OkHttp GET → кэшированный файл
     */
    suspend fun downloadVideo(
        videoUUID: String,
        userId: String
    ): Result<File> = withContext(Dispatchers.IO) {
        retry(MAX_RETRIES) {
            try {
                val uuid = extractUUID(videoUUID)
                val key = "users/$userId/$uuid.mp4"
                Log.i(TAG, "🎬 Downloading video: key=$key")

                // Проверка кэша
                val cacheFile = getCacheFile(uuid, "mp4")
                if (cacheFile?.exists() == true && cacheFile.length() > 0) {
                    Log.i(TAG, "✅ Video loaded from cache: ${cacheFile.absolutePath}")
                    return@retry Result.success(cacheFile)
                }

                val bytes = getObject(key)
                Log.i(TAG, "✅ Video data received: ${bytes.size} bytes (${bytes.size / 1024.0 / 1024.0} MB)")

                // Сохраняем в кэш или временный файл
                val tempFile = cacheFile ?: File.createTempFile("video_${uuid}", ".mp4")
                tempFile.writeBytes(bytes)

                Log.i(TAG, "🎥 Video downloaded: ${tempFile.absolutePath}")
                Result.success(tempFile)
            } catch (e: Exception) {
                Log.e(TAG, "❌ Video download failed: ${e.message}", e)
                Result.failure(e)
            }
        }
    }

    /**
     * УДАЛИТЬ ВИДЕО ИЗ OBJECT STORAGE.
     * Аналог: ObjectStorageYandex.deleteVideo(videoUUID:userId:completion:)
     * iOS: AWSS3DeleteObjectRequest
     */
    suspend fun deleteVideo(
        videoUUID: String,
        userId: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        retry(MAX_RETRIES) {
            try {
                val key = "users/$userId/$videoUUID.mp4"
                Log.i(TAG, "🗑️ Deleting video: key=$key")

                deleteObject(key)

                // Очищаем кэш
                getCacheFile(videoUUID, "mp4")?.let {
                    if (it.exists()) {
                        it.delete()
                        Log.d(TAG, "🗑️ Video cache cleared: ${it.name}")
                    }
                }

                Log.i(TAG, "✅ Video deleted: $key")
                Result.success(Unit)
            } catch (e: Exception) {
                Log.e(TAG, "❌ Video delete failed: ${e.message}", e)
                Result.failure(e)
            }
        }
    }

    // ========================================================================
    // ═══════════════════════════════════════════════════════════════════════
    // URL EXTRACTORS
    // ═══════════════════════════════════════════════════════════════════════
    // ========================================================================

    /**
     * Извлечь UUID фото из URL.
     * Аналог: iOS парсинг lastPathComponent.replacingOccurrences(of: ".jpg", with: "")
     *
     * Пример: "https://storage.yandexcloud.net/baket-ivaaro/users/abc123/photo-uuid.jpg"
     * → "photo-uuid"
     */
    fun extractPhotoUUID(url: String): String? {
        return try {
            val lastPath = Uri.parse(url).lastPathSegment ?: return null
            lastPath
                .replace(".jpg", "")
                .replace(".jpeg", "")
                .also { Log.d(TAG, "🔍 Extracted photoUUID: $it from URL: $url") }
        } catch (e: Exception) {
            // Если это уже UUID без URL
            val clean = url
                .replace(".jpg", "")
                .replace(".jpeg", "")
            if (clean != url) clean else null
        }
    }

    /**
     * Извлечь userId из URL фото.
     *
     * Пример: "https://storage.yandexcloud.net/baket-ivaaro/users/abc123/photo-uuid.jpg"
     * → "abc123"
     */
    fun extractUserId(url: String): String? {
        return try {
            val segments = Uri.parse(url).pathSegments
            // segments: ["baket-ivaaro", "users", "<userId>", "<uuid>.jpg"]
            val usersIdx = segments.indexOf("users")
            if (usersIdx >= 0 && usersIdx + 1 < segments.size) {
                segments[usersIdx + 1]
            } else null
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Внутренний: извлечь чистый UUID из строки (URL или UUID).
     * Аналог iOS: URL + lastPathComponent + replacingOccurrences
     */
    private fun extractUUID(input: String): String {
        return try {
            val uri = Uri.parse(input)
            val lastPath = uri.lastPathSegment
            if (lastPath != null) {
                lastPath
                    .replace(".jpg", "").replace(".jpeg", "")
                    .replace(".m4a", "").replace(".mp4", "")
            } else input
        } catch (e: Exception) {
            input
        }
    }

    // ========================================================================
    // ═══════════════════════════════════════════════════════════════════════
    // S3 CORE OPERATIONS (с AWS SigV4 подписью)
    // ═══════════════════════════════════════════════════════════════════════
    // ========================================================================

    /**
     * PUT объект в Object Storage.
     * Аналог: AWSS3PutObjectRequest
     *
     * Использует AWS Signature V4 для аутентификации.
     * Формат URL: https://storage.yandexcloud.net/{bucket}/{key}
     */
    private fun putObject(
        key: String,
        data: ByteArray,
        contentType: String,
        acl: String? = null
    ): String {
        val url = "https://$BUCKET.storage.yandexcloud.net/$key"
        val method = "PUT"
        val amzDate = getAmzDate()
        val dateStamp = getDateStamp()

        // iOS: Content-Length НЕ включается в подпись, вместо него x-amz-content-sha256
        val payloadHash = sha256Hex(data)
        val amzHeaders = mutableMapOf(
            "Host" to "$BUCKET.storage.yandexcloud.net",
            "x-amz-date" to amzDate,
            "Content-Type" to contentType,
            "x-amz-content-sha256" to payloadHash
        )

        // iOS: ACL public-read для фото
        if (acl != null) {
            amzHeaders["x-amz-acl"] = acl
        }

        // Вычисляем AWS SigV4 подпись (как iOS — без Content-Length)
        val authorization = signV4(method, "/$key", amzHeaders, data, dateStamp, amzDate)
        amzHeaders["Authorization"] = authorization

        Log.d(TAG, "🚀 S3 PUT $key (${data.size} bytes)")

        // iOS: OkHttp сам добавит Content-Type и Content-Length из body — это ок
        val request = Request.Builder()
            .url(url)
            .put(data.toRequestBody(contentType.toMediaTypeOrNull()))
            .apply {
                // header() вместо addHeader() — заменяет, а не добавляет дубли
                amzHeaders.forEach { (k, v) -> header(k, v) }
            }
            .build()

        val response = executeWithRetry(request)
        if (!response.isSuccessful) {
            val errorBody = response.body?.string()
            response.close()
            throw IOException("S3 PUT failed for key '$key': ${response.code} $errorBody")
        }
        response.close()
        return url
    }

    /**
     * GET объект из Object Storage.
     * Аналог: AWSS3GetObjectRequest
     */
    private fun getObject(key: String): ByteArray {
        val url = "https://$BUCKET.storage.yandexcloud.net/$key"
        val method = "GET"
        val amzDate = getAmzDate()
        val dateStamp = getDateStamp()

        // iOS: для GET добавляем x-amz-content-sha256 с хэшем пустого тела
        val payloadHash = sha256Hex(ByteArray(0))
        val headers = mutableMapOf(
            "Host" to "$BUCKET.storage.yandexcloud.net",
            "x-amz-date" to amzDate,
            "x-amz-content-sha256" to payloadHash
        )

        val authorization = signV4(method, "/$key", headers, ByteArray(0), dateStamp, amzDate)
        headers["Authorization"] = authorization

        Log.d(TAG, "📥 S3 GET $key")

        val request = Request.Builder()
            .url(url)
            .get()
            .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
            .build()

        val response = executeWithRetry(request)
        if (!response.isSuccessful) {
            response.close()
            throw IOException("S3 GET failed for key '$key': ${response.code}")
        }

        val bytes = response.body?.bytes()
            ?: throw IOException("Empty response body for key '$key'")
        response.close()
        return bytes
    }

    /**
     * DELETE объект из Object Storage.
     * Аналог: AWSS3DeleteObjectRequest
     */
    private fun deleteObject(key: String) {
        val url = "https://$BUCKET.storage.yandexcloud.net/$key"
        val method = "DELETE"
        val amzDate = getAmzDate()
        val dateStamp = getDateStamp()

        val headers = mutableMapOf(
            "Host" to "$BUCKET.storage.yandexcloud.net",
            "x-amz-date" to amzDate
        )

        val authorization = signV4(method, "/$key", headers, ByteArray(0), dateStamp, amzDate)
        headers["Authorization"] = authorization

        Log.d(TAG, "🗑️ S3 DELETE $key")

        val request = Request.Builder()
            .url(url)
            .delete()
            .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
            .build()

        val response = executeWithRetry(request)
        if (!response.isSuccessful) {
            response.close()
            throw IOException("S3 DELETE failed for key '$key': ${response.code}")
        }
        response.close()
    }

    /**
     * Получить длительность аудио (через HEAD запрос + частичное скачивание метаданных).
     * Аналог: ObjectStorageYandex.getAudioDuration(audioUUID:userId:completion:)
     *
     * ВАЖНО: Yandex Object Storage не возвращает длительность audio/mp4 через HEAD.
     * Для точной длительности необходимо скачать файл (используйте downloadAudio).
     */
    suspend fun getAudioDuration(
        audioUUID: String,
        userId: String
    ): Result<Double> = withContext(Dispatchers.IO) {
        retry(MAX_RETRIES) {
            try {
                val uuid = extractUUID(audioUUID)
                val key = "users/$userId/$uuid.m4a"
                Log.i(TAG, "⏱️ Getting audio duration: key=$key")

                // HEAD запрос для получения Content-Length
                val url = "https://$BUCKET.storage.yandexcloud.net/$key"
                val method = "HEAD"
                val amzDate = getAmzDate()
                val dateStamp = getDateStamp()

                val headers = mutableMapOf(
                    "Host" to "$BUCKET.storage.yandexcloud.net",
                    "x-amz-date" to amzDate
                )

                val authorization = signV4(method, "/$key", headers, ByteArray(0), dateStamp, amzDate)
                headers["Authorization"] = authorization

                val request = Request.Builder()
                    .url(url)
                    .head()
                    .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                    .build()

                val response = executeWithRetry(request)
                val contentLength = response.header("Content-Length")?.toLongOrNull() ?: 0L
                val duration = contentLength / 16000.0 // ~16 KB/s для AAC 64kbps
                response.close()

                Log.i(TAG, "⏱️ Audio duration (estimated): ${"%.1f".format(duration)}s (size: $contentLength bytes)")
                Result.success(duration)
            } catch (e: Exception) {
                Log.e(TAG, "❌ getAudioDuration failed: ${e.message}", e)
                Result.failure(e)
            }
        }
    }

    // ========================================================================
    // ═══════════════════════════════════════════════════════════════════════
    // RETRY LOGIC (3 попытки с экспоненциальным бэкоффом)
    // ═══════════════════════════════════════════════════════════════════════
    // ========================================================================

    /**
     * Выполнить HTTP запрос с повторными попытками (для синхронных вызовов).
     */
    private fun executeWithRetry(request: Request, maxRetries: Int = MAX_RETRIES): Response {
        var lastException: Throwable? = null

        for (attempt in 1..maxRetries) {
            try {
                val response = client.newCall(request).execute()

                // Не повторяем 4xx ошибки (кроме 429 Too Many Requests)
                if (response.code in 400..499 && response.code != 429) {
                    return response
                }

                if (response.isSuccessful || attempt == maxRetries) {
                    return response
                }

                // Повторяем 5xx и 429
                response.close()
            } catch (e: IOException) {
                lastException = e
                if (attempt == maxRetries) {
                    throw IOException("Request failed after $maxRetries retries", e)
                }
                Log.w(TAG, "⚠️ Attempt $attempt failed: ${e.message}, retrying...")
            }

            // Exponential backoff: 1s, 2s, 4s
            if (attempt < maxRetries) {
                val backoff = (1000L * Math.pow(2.0, (attempt - 1).toDouble())).toLong()
                Thread.sleep(backoff)
            }
        }

        throw lastException ?: IOException("Request failed after $maxRetries retries")
    }

    /**
     * Выполнить блок с повторными попытками (для suspend-функций).
     */
    private suspend fun <T> retry(
        maxRetries: Int = MAX_RETRIES,
        block: suspend () -> Result<T>
    ): Result<T> {
        var lastError: Throwable? = null
        for (attempt in 1..maxRetries) {
            try {
                val result = block()
                if (result.isSuccess) return result
                lastError = result.exceptionOrNull()
            } catch (e: Throwable) {
                lastError = e
            }
            if (attempt < maxRetries) {
                Log.w(TAG, "⚠️ Retry $attempt/$maxRetries failed: ${lastError?.message}")
                delay((1000L * Math.pow(2.0, (attempt - 1).toDouble())).toLong())
            }
        }
        return Result.failure(
            lastError ?: IOException("Operation failed after $maxRetries retries")
        )
    }

    /**
     * Выполнить блок с повторными попытками и callback прогресса.
     */
    private suspend fun <T> retryWithProgress(
        maxRetries: Int = MAX_RETRIES,
        progressCallback: ((Float) -> Unit)?,
        block: suspend (progress: ((Float) -> Unit)?) -> Result<T>
    ): Result<T> {
        var lastError: Throwable? = null
        for (attempt in 1..maxRetries) {
            try {
                // Сигнал о начале попытки
                if (attempt > 1) progressCallback?.invoke(-0.1f) // negative = retry
                val result = block(progressCallback)
                if (result.isSuccess) return result
                lastError = result.exceptionOrNull()
            } catch (e: Throwable) {
                lastError = e
            }
            if (attempt < maxRetries) {
                Log.w(TAG, "⚠️ Retry $attempt/$maxRetries: ${lastError?.message}")
                delay((1000L * Math.pow(2.0, (attempt - 1).toDouble())).toLong())
            }
        }
        return Result.failure(
            lastError ?: IOException("Operation failed after $maxRetries retries")
        )
    }

    // ========================================================================
    // ═══════════════════════════════════════════════════════════════════════
    // AWS SigV4 SIGNING
    // ═══════════════════════════════════════════════════════════════════════
    // ========================================================================

    /**
     * AWS Signature Version 4 для Yandex Object Storage.
     *
     * См. https://yandex.cloud/ru/docs/storage/s3/signing-requests
     */
    private fun signV4(
        method: String,
        canonicalUri: String,
        headers: Map<String, String>,
        payload: ByteArray,
        dateStamp: String,
        amzDate: String
    ): String {
        val accessKey = AppConfig.S3_ACCESS_KEY
        val secretKey = AppConfig.S3_SECRET_KEY
        val region = AppConfig.S3_REGION

        // ─ 1. Канонический запрос (CanonicalRequest) ─
        val canonicalQueryString = ""
        val sortedHeaders = headers.entries.sortedBy { it.key.lowercase(Locale.US) }
        val canonicalHeaders = sortedHeaders.joinToString("") {
            "${it.key.lowercase(Locale.US)}:${it.value.trim()}\n"
        }
        val signedHeadersStr = sortedHeaders.joinToString(";") {
            it.key.lowercase(Locale.US)
        }
        val payloadHash = sha256Hex(payload)

        val canonicalRequest = buildString {
            appendLine(method)
            appendLine(canonicalUri)
            appendLine(canonicalQueryString)
            append(canonicalHeaders)
        append("\n")
            appendLine(signedHeadersStr)
            append(payloadHash)
        }

        // ─ 2. Строка для подписи (StringToSign) ─
        val algorithm = "AWS4-HMAC-SHA256"
        val credentialScope = "$dateStamp/$region/$S3_SERVICE/aws4_request"
        val canonicalRequestHash = sha256Hex(canonicalRequest.toByteArray(Charsets.UTF_8))
        

        val stringToSign = buildString {
            appendLine(algorithm)
            appendLine(amzDate)
            appendLine(credentialScope)
            append(canonicalRequestHash)
        }

        // 🔥 DEBUG: полный canonical request для сверки
        Log.d(TAG, "=== 🔥 S3 SigV4 DEBUG ===")
        Log.d(TAG, "📝 CanonicalURI: $canonicalUri")
        Log.d(TAG, "📝 SignedHeaders: $signedHeadersStr")
        Log.d(TAG, "📝 CanonicalHeaders:\n${canonicalHeaders}")
        Log.d(TAG, "📝 CanonicalRequest (raw): $canonicalRequest")
        Log.d(TAG, "📝 CanonicalRequest (bytes): ${canonicalRequest.toByteArray(Charsets.UTF_8).joinToString(" ") { "%02x".format(it) }}")
        Log.d(TAG, "📝 CanonicalRequestHash: $canonicalRequestHash")
        Log.d(TAG, "📝 CredentialScope: $credentialScope")
        Log.d(TAG, "📝 AmzDate: $amzDate")
        Log.d(TAG, "📝 StringToSign: $stringToSign")
        Log.d(TAG, "=== 🔥 END S3 DEBUG ===")

        // ─ 3. Сигнатура ─
        val signingKey = getSignatureKey(secretKey, dateStamp, region, S3_SERVICE)
        val signature = hmacSha256Hex(signingKey, stringToSign.toByteArray(Charsets.UTF_8))

        // ─ 4. Authorization header ─
        return "$algorithm Credential=$accessKey/$credentialScope, SignedHeaders=$signedHeadersStr, Signature=$signature"
    }

    private fun sha256Hex(data: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256")
        return bytesToHex(digest.digest(data))
    }

    private fun hmacSha256Hex(key: ByteArray, data: ByteArray): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return bytesToHex(mac.doFinal(data))
    }

    private fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(data)
    }

    /**
     * Получить ключ подписи (SigningKey) для AWS SigV4.
     *
     * kSecret = "AWS4" + SecretKey
     * kDate = HMAC-SHA256(kSecret, DateStamp)
     * kRegion = HMAC-SHA256(kDate, Region)
     * kService = HMAC-SHA256(kRegion, Service)
     * kSigning = HMAC-SHA256(kService, "aws4_request")
     */
    private fun getSignatureKey(
        secretKey: String,
        dateStamp: String,
        region: String,
        service: String
    ): ByteArray {
        val kDate = hmacSha256("AWS4$secretKey".toByteArray(Charsets.UTF_8), dateStamp.toByteArray(Charsets.UTF_8))
        val kRegion = hmacSha256(kDate, region.toByteArray(Charsets.UTF_8))
        val kService = hmacSha256(kRegion, service.toByteArray(Charsets.UTF_8))
        return hmacSha256(kService, "aws4_request".toByteArray(Charsets.UTF_8))
    }

    private fun bytesToHex(bytes: ByteArray): String {
        return bytes.joinToString("") { "%02x".format(it) }
    }

    // ========================================================================
    // ═══════════════════════════════════════════════════════════════════════
    // DATE HELPERS
    // ═══════════════════════════════════════════════════════════════════════
    // ========================================================================

    /**
     * Формат: YYYYMMDD'T'HHmmss'Z' (например, "20230710T120000Z")
     */
    private fun getAmzDate(): String {
        val sdf = SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date())
    }

    /**
     * Формат: YYYYMMDD (например, "20230710")
     */
    private fun getDateStamp(): String {
        val sdf = SimpleDateFormat("yyyyMMdd", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date())
    }

    // ========================================================================
    // ═══════════════════════════════════════════════════════════════════════
    // UTILITY
    // ═══════════════════════════════════════════════════════════════════════
    // ========================================================================

    /**
     * Получить размер файла в MB (строкой).
     * Аналог: ObjectStorageYandex.getFileSizeMB(url:)
     */
    fun getFileSizeMB(path: String): String {
        return try {
            val file = File(path)
            if (file.exists()) {
                val mbSize = file.length() / (1024.0 * 1024.0)
                "%.2f".format(mbSize)
            } else "Unknown"
        } catch (e: Exception) {
            "Unknown"
        }
    }
}
