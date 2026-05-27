package com.evgeniy.meetway.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.io.FileOutputStream

/**
 * Кэш медиафайлов — аналог iOS MediaCacheManager.swift.
 * Кэширует изображения и аудио на диске.
 */
object MediaCache {

    private const val IMAGE_CACHE_DIR = "image_cache"
    private const val AUDIO_CACHE_DIR = "audio_cache"
    private const val MAX_CACHE_SIZE_MB = 50L

    private var cacheDir: File? = null

    fun init(context: Context) {
        cacheDir = File(context.cacheDir, "meetway_media")
        cacheDir?.mkdirs()
        File(cacheDir, IMAGE_CACHE_DIR).mkdirs()
        File(cacheDir, AUDIO_CACHE_DIR).mkdirs()
    }

    // ─── Images ─────────────────────────────────────────────────

    fun cacheImage(key: String, bitmap: Bitmap) {
        val file = imageFile(key)
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
        }
        cleanupIfNeeded()
    }

    fun getCachedImage(key: String): Bitmap? {
        val file = imageFile(key)
        return if (file.exists()) {
            BitmapFactory.decodeFile(file.absolutePath)
        } else null
    }

    fun hasCachedImage(key: String): Boolean = imageFile(key).exists()

    // ─── Audio ──────────────────────────────────────────────────

    fun cacheAudio(key: String, data: ByteArray) {
        val file = audioFile(key)
        file.writeBytes(data)
        cleanupIfNeeded()
    }

    fun getCachedAudio(key: String): ByteArray? {
        val file = audioFile(key)
        return if (file.exists()) file.readBytes() else null
    }

    fun hasCachedAudio(key: String): Boolean = audioFile(key).exists()

    // ─── Cleanup ────────────────────────────────────────────────

    fun clearAll() {
        cacheDir?.deleteRecursively()
    }

    private fun cleanupIfNeeded() {
        val totalSize = cacheDir?.walkTopDown()?.sumOf {
            if (it.isFile) it.length() else 0L
        } ?: return
        if (totalSize > MAX_CACHE_SIZE_MB * 1024 * 1024) {
            // Удаляем самые старые файлы
            cacheDir?.walkTopDown()?.filter { it.isFile }?.sortedBy { it.lastModified() }
                ?.take(10)?.forEach { it.delete() }
        }
    }

    private fun imageFile(key: String): File {
        val safeName = key.replace(Regex("[^a-zA-Z0-9]"), "_")
        return File(File(cacheDir, IMAGE_CACHE_DIR), "${safeName}.jpg")
    }

    private fun audioFile(key: String): File {
        val safeName = key.replace(Regex("[^a-zA-Z0-9]"), "_")
        return File(File(cacheDir, AUDIO_CACHE_DIR), "${safeName}.mp3")
    }
}
