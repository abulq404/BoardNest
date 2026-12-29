package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Base64
import com.example.multiplayer.protocol.AvatarChunker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min

/**
 * Offline-safe avatar image processor & LRU peer cache.
 * Uses only Android Photo Picker content URIs (zero storage permissions).
 * Crops to exact circular-window transform -> 192x192 JPEG quality 75 (<= 36 KB),
 * writes atomically to filesDir/profile_avatar.jpg, and caches peers in
 * filesDir/peer_avatars/<hash>.jpg (max 20 LRU entries).
 */
class ProfileAvatarStore(context: Context) {
    private val appContext = context.applicationContext
    private val avatarFile: File get() = File(appContext.filesDir, AVATAR_FILE_NAME)
    private val peerCacheDir: File get() = File(appContext.filesDir, PEER_CACHE_DIR).apply { mkdirs() }

    data class SavedAvatar(
        val bytes: ByteArray,
        val hash: String
    )

    companion object {
        const val AVATAR_FILE_NAME = "profile_avatar.jpg"
        const val PEER_CACHE_DIR = "peer_avatars"
        const val MAX_PEER_CACHE_ENTRIES = 20
        const val TARGET_SIZE_PX = 192
        const val INITIAL_JPEG_QUALITY = 75
        const val CROP_DECODE_MAX_DIM = 1024
    }

    suspend fun loadPreviewBitmap(uri: Uri, maxDimPx: Int = CROP_DECODE_MAX_DIM): Bitmap? =
        withContext(Dispatchers.IO) {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                appContext.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, bounds)
                } ?: return@withContext null
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxDimPx * 2) {
                    sample *= 2
                }
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                appContext.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, opts)
                }
            }.getOrNull()
        }

    suspend fun saveCroppedBitmap(
        source: Bitmap,
        cropDiameterPx: Float,
        transform: AvatarCropMath.CropTransform
    ): Result<SavedAvatar> = withContext(Dispatchers.IO) {
        runCatching {
            val rotated = if (AvatarCropMath.normalizeRotation(transform.rotationDegrees) != 0) {
                val matrix = Matrix().apply {
                    postRotate(AvatarCropMath.normalizeRotation(transform.rotationDegrees).toFloat())
                }
                Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
            } else {
                source
            }

            val rect = AvatarCropMath.computeSourceCropRect(
                bitmapWidth = rotated.width,
                bitmapHeight = rotated.height,
                cropDiameterPx = cropDiameterPx,
                transform = transform.copy(rotationDegrees = 0)
            )
            val cropped = Bitmap.createBitmap(rotated, rect.left, rect.top, rect.size, rect.size)
            if (rotated !== source) rotated.recycle()

            val scaled = if (cropped.width != TARGET_SIZE_PX || cropped.height != TARGET_SIZE_PX) {
                Bitmap.createScaledBitmap(cropped, TARGET_SIZE_PX, TARGET_SIZE_PX, true).also {
                    if (it !== cropped) cropped.recycle()
                }
            } else {
                cropped
            }

            val compressedBytes = compressToLimit(scaled, MAX_PROFILE_AVATAR_BYTES)
            scaled.recycle()

            writeAtomic(avatarFile, compressedBytes)
            SavedAvatar(bytes = compressedBytes, hash = AvatarChunker.shortSha256(compressedBytes))
        }
    }

    suspend fun saveFromUri(uri: Uri): Result<SavedAvatar> = withContext(Dispatchers.IO) {
        runCatching {
            val preview = loadPreviewBitmap(uri, maxDimPx = 768) ?: error("Unable to open selected image")
            try {
                val saved = saveCroppedBitmap(
                    source = preview,
                    cropDiameterPx = min(preview.width, preview.height).toFloat(),
                    transform = AvatarCropMath.CropTransform()
                ).getOrThrow()
                saved
            } finally {
                if (!preview.isRecycled) preview.recycle()
            }
        }
    }

    suspend fun loadBytes(): ByteArray? = withContext(Dispatchers.IO) {
        if (!avatarFile.exists()) return@withContext null
        runCatching {
            val bytes = avatarFile.readBytes()
            if (bytes.isEmpty() || bytes.size > MAX_PROFILE_AVATAR_BYTES) null else bytes
        }.getOrNull()
    }

    suspend fun loadHash(): String? = withContext(Dispatchers.IO) {
        loadBytes()?.let { AvatarChunker.shortSha256(it) }
    }

    suspend fun loadBitmap(): Bitmap? = withContext(Dispatchers.IO) {
        if (!avatarFile.exists()) return@withContext null
        runCatching { BitmapFactory.decodeFile(avatarFile.absolutePath) }.getOrNull()
    }

    suspend fun deleteAvatar() = withContext(Dispatchers.IO) {
        if (avatarFile.exists()) avatarFile.delete()
    }

    suspend fun savePeerAvatar(hash: String, bytes: ByteArray) = withContext(Dispatchers.IO) {
        val safeHash = hash.filter { it.isLetterOrDigit() }.lowercase().take(12)
        if (safeHash.isEmpty() || bytes.isEmpty() || bytes.size > MAX_PROFILE_AVATAR_BYTES) return@withContext
        val target = File(peerCacheDir, "$safeHash.jpg")
        runCatching {
            writeAtomic(target, bytes)
            target.setLastModified(System.currentTimeMillis())
            trimPeerCache()
        }
    }

    suspend fun loadPeerAvatarBytes(hash: String?): ByteArray? = withContext(Dispatchers.IO) {
        val safeHash = hash?.filter { it.isLetterOrDigit() }?.lowercase()?.take(12).orEmpty()
        if (safeHash.isEmpty()) return@withContext null
        val target = File(peerCacheDir, "$safeHash.jpg")
        if (!target.exists()) return@withContext null
        runCatching {
            target.setLastModified(System.currentTimeMillis())
            target.readBytes().takeIf { it.isNotEmpty() && it.size <= MAX_PROFILE_AVATAR_BYTES }
        }.getOrNull()
    }

    fun hasPeerAvatarCached(hash: String?): Boolean {
        val safeHash = hash?.filter { it.isLetterOrDigit() }?.lowercase()?.take(12).orEmpty()
        if (safeHash.isEmpty()) return false
        return File(peerCacheDir, "$safeHash.jpg").exists()
    }

    private fun trimPeerCache() {
        val files = peerCacheDir.listFiles()?.filter { it.isFile && it.extension == "jpg" } ?: return
        if (files.size <= MAX_PEER_CACHE_ENTRIES) return
        files.sortedBy { it.lastModified() }
            .take(files.size - MAX_PEER_CACHE_ENTRIES)
            .forEach { runCatching { it.delete() } }
    }

    private fun writeAtomic(target: File, bytes: ByteArray) {
        val tmp = File(target.parentFile, "${target.name}.tmp")
        FileOutputStream(tmp).use { fos ->
            fos.write(bytes)
            fos.flush()
        }
        if (target.exists()) target.delete()
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
    }

    fun toBase64IfValid(bytes: ByteArray?): String? {
        if (bytes == null || bytes.isEmpty() || bytes.size > MAX_PROFILE_AVATAR_BYTES) return null
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    private fun compressToLimit(bitmap: Bitmap, maxBytes: Int): ByteArray {
        var quality = INITIAL_JPEG_QUALITY
        var output: ByteArray
        do {
            val baos = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, baos)
            output = baos.toByteArray()
            quality -= 10
        } while (output.size > maxBytes && quality >= 25)
        return output
    }
}
