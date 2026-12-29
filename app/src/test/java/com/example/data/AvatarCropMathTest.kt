package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AvatarCropMathTest {

    @Test
    fun clampZoom_boundsBetweenOneAndFour() {
        assertEquals(1f, AvatarCropMath.clampZoom(0.2f), 0.001f)
        assertEquals(2.5f, AvatarCropMath.clampZoom(2.5f), 0.001f)
        assertEquals(4f, AvatarCropMath.clampZoom(9f), 0.001f)
    }

    @Test
    fun rotate90_wrapsCleanlyAndResetsPan() {
        val start = AvatarCropMath.CropTransform(zoom = 2f, offsetX = 40f, offsetY = -20f, rotationDegrees = 270)
        val rotated = AvatarCropMath.rotate90(start)
        assertEquals(0, rotated.rotationDegrees)
        assertEquals(0f, rotated.offsetX, 0.001f)
        assertEquals(0f, rotated.offsetY, 0.001f)
        assertEquals(2f, rotated.zoom, 0.001f)
    }

    @Test
    fun clampTransform_keepsImageCoveringCircle() {
        val clamped = AvatarCropMath.clampTransform(
            transform = AvatarCropMath.CropTransform(zoom = 1f, offsetX = 500f, offsetY = -500f),
            imageWidth = 1000f,
            imageHeight = 1000f,
            cropDiameterPx = 300f,
        )
        assertEquals(0f, clamped.offsetX, 0.001f)
        assertEquals(0f, clamped.offsetY, 0.001f)
    }

    @Test
    fun computeSourceCropRect_staysStrictlyInBounds() {
        val rect = AvatarCropMath.computeSourceCropRect(
            bitmapWidth = 1200,
            bitmapHeight = 800,
            cropDiameterPx = 300f,
            transform = AvatarCropMath.CropTransform(zoom = 2.5f, offsetX = 999f, offsetY = -999f),
        )
        assertTrue(rect.left >= 0)
        assertTrue(rect.top >= 0)
        assertTrue(rect.size >= 1)
        assertTrue(rect.left + rect.size <= 1200)
        assertTrue(rect.top + rect.size <= 800)
    }
}
