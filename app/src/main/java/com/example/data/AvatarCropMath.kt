package com.example.data

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure-JVM math helper for the WhatsApp-style circular avatar cropper.
 * Enforces zoom in [1f, 4f], hard pan boundary clamping so no blank corner
 * ever enters the circular crop window, and exact 90° clockwise rotation mapping.
 */
object AvatarCropMath {
    const val MIN_ZOOM = 1f
    const val MAX_ZOOM = 4f
    const val OUTPUT_SIZE_PX = 192

    data class CropTransform(
        val zoom: Float = 1f,
        val offsetX: Float = 0f,
        val offsetY: Float = 0f,
        val rotationDegrees: Int = 0
    )

    data class SourceCropRect(
        val left: Int,
        val top: Int,
        val size: Int
    )

    fun clampZoom(zoom: Float): Float = zoom.coerceIn(MIN_ZOOM, MAX_ZOOM)

    fun normalizeRotation(degrees: Int): Int {
        val m = degrees % 360
        return if (m < 0) m + 360 else m
    }

    fun rotate90(current: CropTransform): CropTransform {
        return current.copy(
            rotationDegrees = normalizeRotation(current.rotationDegrees + 90),
            offsetX = 0f,
            offsetY = 0f
        )
    }

    /**
     * Computes maximum allowed pan offset in viewport pixels so the image always
     * completely covers the circular crop hole of diameter [cropDiameterPx].
     */
    fun maxPanOffsets(
        imageWidth: Float,
        imageHeight: Float,
        cropDiameterPx: Float,
        zoom: Float
    ): Pair<Float, Float> {
        if (imageWidth <= 0f || imageHeight <= 0f || cropDiameterPx <= 0f) return 0f to 0f
        val safeZoom = clampZoom(zoom)
        val baseScale = max(cropDiameterPx / imageWidth, cropDiameterPx / imageHeight)
        val displayedW = imageWidth * baseScale * safeZoom
        val displayedH = imageHeight * baseScale * safeZoom
        val maxX = max(0f, (displayedW - cropDiameterPx) * 0.5f)
        val maxY = max(0f, (displayedH - cropDiameterPx) * 0.5f)
        return maxX to maxY
    }

    fun clampTransform(
        transform: CropTransform,
        imageWidth: Float,
        imageHeight: Float,
        cropDiameterPx: Float
    ): CropTransform {
        val safeZoom = clampZoom(transform.zoom)
        val (maxX, maxY) = maxPanOffsets(imageWidth, imageHeight, cropDiameterPx, safeZoom)
        return transform.copy(
            zoom = safeZoom,
            offsetX = transform.offsetX.coerceIn(-maxX, maxX),
            offsetY = transform.offsetY.coerceIn(-maxY, maxY),
            rotationDegrees = normalizeRotation(transform.rotationDegrees)
        )
    }

    /**
     * Maps the viewport crop transform to a guaranteed in-bounds square region
     * in the (already rotated) source bitmap coordinate space.
     */
    fun computeSourceCropRect(
        bitmapWidth: Int,
        bitmapHeight: Int,
        cropDiameterPx: Float,
        transform: CropTransform
    ): SourceCropRect {
        if (bitmapWidth <= 0 || bitmapHeight <= 0) return SourceCropRect(0, 0, 1)
        val clamped = clampTransform(
            transform = transform,
            imageWidth = bitmapWidth.toFloat(),
            imageHeight = bitmapHeight.toFloat(),
            cropDiameterPx = cropDiameterPx.coerceAtLeast(1f)
        )
        val baseScale = max(
            cropDiameterPx / bitmapWidth.toFloat(),
            cropDiameterPx / bitmapHeight.toFloat()
        )
        val totalScale = (baseScale * clamped.zoom).coerceAtLeast(0.0001f)
        val cropSideSrc = (cropDiameterPx / totalScale)
            .coerceIn(1f, min(bitmapWidth, bitmapHeight).toFloat())

        val centerX = bitmapWidth * 0.5f - clamped.offsetX / totalScale
        val centerY = bitmapHeight * 0.5f - clamped.offsetY / totalScale

        val half = cropSideSrc * 0.5f
        val left = (centerX - half).roundToInt().coerceIn(0, max(0, bitmapWidth - cropSideSrc.roundToInt()))
        val top = (centerY - half).roundToInt().coerceIn(0, max(0, bitmapHeight - cropSideSrc.roundToInt()))
        val size = cropSideSrc.roundToInt().coerceIn(1, min(bitmapWidth - left, bitmapHeight - top))
        return SourceCropRect(left = left, top = top, size = size)
    }
}
