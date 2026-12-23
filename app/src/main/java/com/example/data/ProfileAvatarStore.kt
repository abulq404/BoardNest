package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min

/**
 * Offline-safe avatar image processor & local storage helper.
 * Uses only Android Photo Picker content URIs (zero storage permissions).
 * Downscales with inJustDecodeBounds + inSampleSize, center-crops to 192x192,
 * compresses JPEG (quality = 75, reduced if needed to stay <= 40 KB),
 * and writes to filesDir/profile_avatar.jpg.
 */
class ProfileAvatarStore(context: Context) {
    private val appContext = context.applicationContext
    private val avatarFile: File get() = File(appContext.filesDir, AVATAR_FILE_NAME)

    companion object {
        const val AVATAR_FILE_NAME = "profile_avatar.jpg"
        const val TARGET_SIZE_PX = 192
        const val INITIAL_JPEG_QUALITY = 75
    }

    suspend fun saveFromUri(uri: Uri): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            appContext.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            } ?: error("Unable to open selected image")

            require(bounds.outWidth > 0 && bounds.outHeight > 0) {
                "Invalid image dimensions"
            }

            val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, TARGET_SIZE_PX)
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = appContext.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: error("Unable to decode image")

            val cropped = centerCropSquare(decoded)
            if (cropped !== decoded) decoded.recycle()

            val scaled = if (cropped.width != TARGET_SIZE_PX || cropped.height != TARGET_SIZE_PX) {
                Bitmap.createScaledBitmap(cropped, TARGET_SIZE_PX, TARGET_SIZE_PX, true).also {
                    if (it !== cropped) cropped.recycle()
                }
            } else {
                cropped
            }

            val compressedBytes = compressToLimit(scaled, MAX_PROFILE_AVATAR_BYTES)
            scaled.recycle()

            FileOutputStream(avatarFile).use { fos ->
                fos.write(compressedBytes)
                fos.flush()
            }
            compressedBytes
        }
    }

    suspend fun loadBytes(): ByteArray? = withContext(Dispatchers.IO) {
        if (!avatarFile.exists()) return@withContext null
        runCatching {
            val bytes = avatarFile.readBytes()
            if (bytes.isEmpty() || bytes.size > MAX_PROFILE_AVATAR_BYTES) null else bytes
        }.getOrNull()
    }

    suspend fun loadBitmap(): Bitmap? = withContext(Dispatchers.IO) {
        if (!avatarFile.exists()) return@withContext null
        runCatching {
            BitmapFactory.decodeFile(avatarFile.absolutePath)
        }.getOrNull()
    }

    suspend fun deleteAvatar() = withContext(Dispatchers.IO) {
        if (avatarFile.exists()) {
            avatarFile.delete()
        }
    }

    fun toBase64IfValid(bytes: ByteArray?): String? {
        if (bytes == null || bytes.isEmpty() || bytes.size > MAX_PROFILE_AVATAR_BYTES) return null
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    private fun computeInSampleSize(width: Int, height: Int, reqSize: Int): Int {
        var inSampleSize = 1
        val minDim = min(width, height)
        while ((minDim / inSampleSize) >= reqSize * 2) {
            inSampleSize *= 2
        }
        return inSampleSize
    }

    private fun centerCropSquare(source: Bitmap): Bitmap {
        val side = min(source.width, source.height)
        val xOffset = (source.width - side) / 2
        val yOffset = (source.height - side) / 2
        if (xOffset == 0 && yOffset == 0) return source
        return Bitmap.createBitmap(source, xOffset, yOffset, side, side)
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
