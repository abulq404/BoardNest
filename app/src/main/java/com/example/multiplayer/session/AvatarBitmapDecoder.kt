package com.example.multiplayer.session

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.example.multiplayer.protocol.ProfileValidator

/**
 * Safely decodes validated JPEG avatar bytes (<= 40 KB) from peer packets
 * down to at most 192x192 px, returning null on any corrupt or oversized payload.
 */
object AvatarBitmapDecoder {
    private const val MAX_DIM_PX = 192

    fun decodeToImageBitmap(base64: String?): ImageBitmap? {
        val bytes = ProfileValidator.validateAvatarBytes(base64) ?: return null
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val width = bounds.outWidth
            val height = bounds.outHeight
            if (width <= 0 || height <= 0) return null

            var sample = 1
            while (width / sample > MAX_DIM_PX * 2 || height / sample > MAX_DIM_PX * 2) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts) ?: return null
            val scaled = if (raw.width > MAX_DIM_PX || raw.height > MAX_DIM_PX) {
                val ratio = minOf(MAX_DIM_PX.toFloat() / raw.width, MAX_DIM_PX.toFloat() / raw.height)
                val targetW = (raw.width * ratio).toInt().coerceAtLeast(1)
                val targetH = (raw.height * ratio).toInt().coerceAtLeast(1)
                val out = Bitmap.createScaledBitmap(raw, targetW, targetH, true)
                if (out != raw) raw.recycle()
                out
            } else {
                raw
            }
            scaled.asImageBitmap()
        } catch (_: Throwable) {
            null
        }
    }
}
