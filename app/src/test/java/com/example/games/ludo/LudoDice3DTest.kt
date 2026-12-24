package com.example.games.ludo

import com.example.ui.components.LudoDice3DMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class LudoDice3DTest {

    @Test
    fun allSixFacesAlignStraightTowardCameraAtTargetEuler() {
        for (value in 1..6) {
            val (rx, ry, rz) = LudoDice3DMath.targetEulerForValue(value)
            val normal = LudoDice3DMath.rotatedNormal(value, rx, ry, rz)
            assertTrue(
                "Face $value rotated normal.z expected > 0.99 but was ${normal.z}",
                normal.z > 0.99f,
            )
            assertTrue("Face $value normal.x should be near 0 (${normal.x})", abs(normal.x) < 0.05f)
            assertTrue("Face $value normal.y should be near 0 (${normal.y})", abs(normal.y) < 0.05f)
        }
    }

    @Test
    fun oppositeFacesSumToSeven() {
        val normalsByFace = LudoDice3DMath.faces.associate { it.value to it.normal }
        val pairs = listOf(1 to 6, 2 to 5, 3 to 4)
        for ((a, b) in pairs) {
            val na = normalsByFace.getValue(a)
            val nb = normalsByFace.getValue(b)
            assertEquals("Opposite faces $a and $b should sum to 7", 7, a + b)
            val dot = na.x * nb.x + na.y * nb.y + na.z * nb.z
            assertTrue("Opposite faces $a and $b normals must oppose (dot=$dot)", dot < -0.99f)
        }
    }

    @Test
    fun buildStepPathReturnsExactSequentialCoordinates() {
        // Yard exit (-1 -> 0) returns strictly 1 coordinate (start square)
        val exitPath = LudoEngine.buildStepPath(corner = 0, tokenIndex = 0, fromProgress = -1, toProgress = 0)
        assertEquals(1, exitPath.size)
        assertEquals(LudoState.coordinateForProgress(0, 0, 0), exitPath.single())

        // Roll N along track returns strictly N sequential coordinates
        for (roll in 1..6) {
            val from = 4
            val to = from + roll
            val path = LudoEngine.buildStepPath(corner = 2, tokenIndex = 1, fromProgress = from, toProgress = to)
            assertEquals("Roll $roll should emit $roll step coordinates", roll, path.size)
            for (i in 0 until roll) {
                assertEquals(
                    LudoState.coordinateForProgress(2, 1, from + i + 1),
                    path[i],
                )
            }
        }
    }
}
