package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pure-Kotlin 3D cube math for the Ludo die.
 * Standard opposite-face layout: 1↔6, 2↔5, 3↔4.
 * Local cube coordinates: +Z faces camera at identity (face 1).
 */
object LudoDice3DMath {
    data class Vec3(val x: Float, val y: Float, val z: Float)

    data class FaceDef(
        val value: Int,
        val normal: Vec3,
        val corners: List<Vec3>, // CCW looking from outside along +normal
        val right: Vec3,
        val up: Vec3,
    )

    data class ProjectedFace(
        val value: Int,
        val corners2D: List<Pair<Float, Float>>,
        val avgZ: Float,
        val normalZ: Float,
        val lightIntensity: Float,
        val pipCenters2D: List<Pair<Float, Float>>,
    )

    /**
     * Exact Euler angles (rx, ry, rz in radians) aligning each face value straight toward
     * the camera (+Z normal = 1.0) using rotation order Rx -> Ry -> Rz.
     */
    fun targetEulerForValue(value: Int): Triple<Float, Float, Float> = when (value.coerceIn(1, 6)) {
        1 -> Triple(0f, 0f, 0f)                     // +Z -> +Z
        6 -> Triple(0f, PI.toFloat(), 0f)           // -Z -> +Z
        2 -> Triple(0f, (-PI / 2.0).toFloat(), 0f)  // +X -> +Z
        5 -> Triple(0f, (PI / 2.0).toFloat(), 0f)   // -X -> +Z
        3 -> Triple((PI / 2.0).toFloat(), 0f, 0f)   // +Y -> +Z
        4 -> Triple((-PI / 2.0).toFloat(), 0f, 0f)  // -Y -> +Z
        else -> Triple(0f, 0f, 0f)
    }

    val faces: List<FaceDef> = listOf(
        // Face 1 (+Z)
        FaceDef(
            value = 1,
            normal = Vec3(0f, 0f, 1f),
            corners = listOf(Vec3(-1f, -1f, 1f), Vec3(1f, -1f, 1f), Vec3(1f, 1f, 1f), Vec3(-1f, 1f, 1f)),
            right = Vec3(1f, 0f, 0f),
            up = Vec3(0f, 1f, 0f),
        ),
        // Face 6 (-Z)
        FaceDef(
            value = 6,
            normal = Vec3(0f, 0f, -1f),
            corners = listOf(Vec3(1f, -1f, -1f), Vec3(-1f, -1f, -1f), Vec3(-1f, 1f, -1f), Vec3(1f, 1f, -1f)),
            right = Vec3(-1f, 0f, 0f),
            up = Vec3(0f, 1f, 0f),
        ),
        // Face 2 (+X)
        FaceDef(
            value = 2,
            normal = Vec3(1f, 0f, 0f),
            corners = listOf(Vec3(1f, -1f, 1f), Vec3(1f, -1f, -1f), Vec3(1f, 1f, -1f), Vec3(1f, 1f, 1f)),
            right = Vec3(0f, 0f, -1f),
            up = Vec3(0f, 1f, 0f),
        ),
        // Face 5 (-X)
        FaceDef(
            value = 5,
            normal = Vec3(-1f, 0f, 0f),
            corners = listOf(Vec3(-1f, -1f, -1f), Vec3(-1f, -1f, 1f), Vec3(-1f, 1f, 1f), Vec3(-1f, 1f, -1f)),
            right = Vec3(0f, 0f, 1f),
            up = Vec3(0f, 1f, 0f),
        ),
        // Face 3 (+Y)
        FaceDef(
            value = 3,
            normal = Vec3(0f, 1f, 0f),
            corners = listOf(Vec3(-1f, 1f, 1f), Vec3(1f, 1f, 1f), Vec3(1f, 1f, -1f), Vec3(-1f, 1f, -1f)),
            right = Vec3(1f, 0f, 0f),
            up = Vec3(0f, 0f, -1f),
        ),
        // Face 4 (-Y)
        FaceDef(
            value = 4,
            normal = Vec3(0f, -1f, 0f),
            corners = listOf(Vec3(-1f, -1f, -1f), Vec3(1f, -1f, -1f), Vec3(1f, -1f, 1f), Vec3(-1f, -1f, 1f)),
            right = Vec3(1f, 0f, 0f),
            up = Vec3(0f, 0f, 1f),
        ),
    )

    private fun pipOffsetsFor(value: Int): List<Pair<Float, Float>> {
        val d = 0.50f
        return when (value) {
            1 -> listOf(0f to 0f)
            2 -> listOf(-d to -d, d to d)
            3 -> listOf(-d to -d, 0f to 0f, d to d)
            4 -> listOf(-d to -d, d to -d, -d to d, d to d)
            5 -> listOf(-d to -d, d to -d, 0f to 0f, -d to d, d to d)
            6 -> listOf(-d to -d, d to -d, -d to 0f, d to 0f, -d to d, d to d)
            else -> emptyList()
        }
    }

    /**
     * Rotates a 3D vector using Euler angles (rx, ry, rz) in Rx -> Ry -> Rz order.
     */
    fun rotate(v: Vec3, rx: Float, ry: Float, rz: Float): Vec3 {
        // Rotate X
        val cx = cos(rx)
        val sx = sin(rx)
        val y1 = v.y * cx - v.z * sx
        val z1 = v.y * sx + v.z * cx
        val x1 = v.x

        // Rotate Y
        val cy = cos(ry)
        val sy = sin(ry)
        val x2 = x1 * cy + z1 * sy
        val z2 = -x1 * sy + z1 * cy
        val y2 = y1

        // Rotate Z
        val cz = cos(rz)
        val sz = sin(rz)
        val x3 = x2 * cz - y2 * sz
        val y3 = x2 * sz + y2 * cz
        return Vec3(x3, y3, z2)
    }

    /**
     * Returns the rotated world normal for a given face value at Euler angles (rx, ry, rz).
     */
    fun rotatedNormal(faceValue: Int, rx: Float, ry: Float, rz: Float): Vec3 {
        val face = faces.first { it.value == faceValue.coerceIn(1, 6) }
        return rotate(face.normal, rx, ry, rz)
    }

    /**
     * Projects visible cube faces using perspective projection, back-face culling (normal.z > 0),
     * and painter's algorithm z-sorting (farthest first).
     */
    fun projectVisibleFaces(
        rx: Float,
        ry: Float,
        rz: Float,
        halfExtentPx: Float,
        centerX: Float,
        centerY: Float,
        cameraDist: Float = 4.6f,
    ): List<ProjectedFace> {
        val lightDir = Vec3(-0.35f, -0.45f, 0.82f)
        val visible = ArrayList<ProjectedFace>(3)

        for (face in faces) {
            val rn = rotate(face.normal, rx, ry, rz)
            if (rn.z <= 0.01f) continue

            var sumZ = 0f
            val c2d = face.corners.map { c ->
                val rc = rotate(c, rx, ry, rz)
                sumZ += rc.z
                val p = cameraDist / (cameraDist - rc.z)
                (centerX + rc.x * p * halfExtentPx) to (centerY + rc.y * p * halfExtentPx)
            }
            val dot = (rn.x * lightDir.x + rn.y * lightDir.y + rn.z * lightDir.z).coerceIn(0f, 1f)
            val intensity = 0.62f + dot * 0.38f

            val pips = pipOffsetsFor(face.value).map { (u, v) ->
                val pt = Vec3(
                    face.normal.x + face.right.x * u + face.up.x * v,
                    face.normal.y + face.right.y * u + face.up.y * v,
                    face.normal.z + face.right.z * u + face.up.z * v,
                )
                val rp = rotate(pt, rx, ry, rz)
                val p = cameraDist / (cameraDist - rp.z)
                (centerX + rp.x * p * halfExtentPx) to (centerY + rp.y * p * halfExtentPx)
            }

            visible.add(
                ProjectedFace(
                    value = face.value,
                    corners2D = c2d,
                    avgZ = sumZ / 4f,
                    normalZ = rn.z,
                    lightIntensity = intensity,
                    pipCenters2D = pips,
                ),
            )
        }

        visible.sortBy { it.avgZ }
        return visible
    }
}

/**
 * True 3D tumbling Ludo die rendered with projected 6-face Canvas geometry.
 * Locks the authoritative target value before animating continuous multi-axis rotations
 * with a parabolic lift, scaling shadow, and settle bounce (1.08 -> 1.0).
 * Zero random flickering!
 */
@Composable
fun LudoDice3D(
    targetValue: Int,
    rollTriggerKey: Int,
    isRolling: Boolean,
    isActive: Boolean,
    canRoll: Boolean,
    accentColor: Color,
    onRoll: () -> Unit,
    onSettle: () -> Unit = {},
    size: Dp = 48.dp,
    testTag: String = "ludo_dice_3d",
    modifier: Modifier = Modifier,
) {
    val safeTarget = targetValue.coerceIn(1, 6)
    val progress = remember { Animatable(1f) }
    val settleScale = remember { Animatable(1f) }

    val targetEuler = remember(safeTarget) { LudoDice3DMath.targetEulerForValue(safeTarget) }
    val twoPi = (PI * 2.0).toFloat()

    // Start angles sit exactly 2 full rotations away so every roll performs ~2 crisp multi-axis tumbles
    val startRx = remember(rollTriggerKey, safeTarget) {
        val dirX = if (rollTriggerKey % 2 == 0) 1f else -1f
        targetEuler.first + dirX * twoPi * 2f
    }
    val startRy = remember(rollTriggerKey, safeTarget) {
        targetEuler.second + twoPi * 2f
    }
    val startRz = remember(rollTriggerKey, safeTarget) {
        targetEuler.third + (if (rollTriggerKey % 3 == 0) 1f else -1f) * twoPi
    }

    LaunchedEffect(rollTriggerKey, isRolling) {
        if (isRolling && rollTriggerKey > 0) {
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 590, easing = FastOutSlowInEasing),
            )
            settleScale.snapTo(1.08f)
            onSettle()
            settleScale.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
            )
        } else {
            progress.snapTo(1f)
            settleScale.snapTo(1f)
        }
    }

    val t = progress.value
    val rx = if (isRolling) startRx + (targetEuler.first - startRx) * t else targetEuler.first
    val ry = if (isRolling) startRy + (targetEuler.second - startRy) * t else targetEuler.second
    val rz = if (isRolling) startRz + (targetEuler.third - startRz) * t else targetEuler.third

    val liftFraction = if (isRolling) sin(PI * t).toFloat() else 0f
    val activeAlpha = if (isActive) 1f else 0.40f

    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(size)
            .graphicsLayer { alpha = activeAlpha }
            .semantics {
                contentDescription = if (canRoll) "Roll die" else "Die showing $safeTarget"
            }
            .testTag(testTag)
            .clickable(
                enabled = canRoll,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = ripple(bounded = false, radius = size * 0.65f, color = accentColor),
                onClick = onRoll,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val s = this.size.minDimension
            val centerX = this.size.width / 2f
            val baseY = this.size.height / 2f
            val liftPx = liftFraction * s * 0.22f
            val cy = baseY - liftPx
            val scale = settleScale.value * (1f + liftFraction * 0.14f)

            // Contact shadow that shrinks and softens as the die lifts
            val shadowScale = (1f - liftFraction * 0.35f).coerceIn(0.5f, 1f)
            drawOval(
                color = Color.Black.copy(alpha = 0.28f * shadowScale),
                topLeft = Offset(centerX - s * 0.36f * shadowScale, baseY + s * 0.30f),
                size = Size(s * 0.72f * shadowScale, s * 0.18f * shadowScale),
            )

            // At rest (t >= 0.999f or not rolling), draw ultra-crisp rounded ivory die matching exact face value
            if (!isRolling || t >= 0.995f) {
                drawCrispRestingDie(
                    value = safeTarget,
                    centerX = centerX,
                    centerY = cy,
                    dieSide = s * 0.78f * scale,
                    accentColor = if (canRoll) accentColor else Color(0xFFD2D8E2),
                )
            } else {
                val half = s * 0.33f * scale
                val faces = LudoDice3DMath.projectVisibleFaces(
                    rx = rx,
                    ry = ry,
                    rz = rz,
                    halfExtentPx = half,
                    centerX = centerX,
                    centerY = cy,
                )
                for (face in faces) {
                    val path = Path().apply {
                        val first = face.corners2D.first()
                        moveTo(first.first, first.second)
                        for (i in 1 until face.corners2D.size) {
                            lineTo(face.corners2D[i].first, face.corners2D[i].second)
                        }
                        close()
                    }
                    val shade = face.lightIntensity.coerceIn(0.58f, 1f)
                    val faceColor = Color(
                        red = 0.97f * shade,
                        green = 0.96f * shade,
                        blue = 0.93f * shade,
                        alpha = 1f,
                    )
                    drawPath(path = path, color = faceColor)
                    drawPath(
                        path = path,
                        color = Color(0xFF9EA6B2).copy(alpha = 0.85f),
                        style = Stroke(width = (s * 0.032f).coerceAtLeast(1.4f)),
                    )
                    val pipRad = (s * 0.068f * scale * (0.72f + 0.28f * face.normalZ)).coerceAtLeast(1.8f)
                    val pipColor = if (face.value == 1 || face.value == 6) Color(0xFFC82D24) else Color(0xFF1F2730)
                    for ((px, py) in face.pipCenters2D) {
                        drawCircle(
                            color = pipColor.copy(alpha = 0.95f),
                            radius = pipRad,
                            center = Offset(px, py),
                        )
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawCrispRestingDie(
    value: Int,
    centerX: Float,
    centerY: Float,
    dieSide: Float,
    accentColor: Color,
) {
    val half = dieSide / 2f
    val topLeft = Offset(centerX - half, centerY - half)
    val corner = CornerRadius(dieSide * 0.22f, dieSide * 0.22f)

    // Bottom bevel edge
    drawRoundRect(
        color = Color(0xFFC7CDD6),
        topLeft = Offset(topLeft.x, topLeft.y + dieSide * 0.06f),
        size = Size(dieSide, dieSide),
        cornerRadius = corner,
    )
    // Glossy ivory body
    drawRoundRect(
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFFFFFFFF), Color(0xFFF3F0E9), Color(0xFFE5E1D8)),
            start = topLeft,
            end = Offset(centerX + half, centerY + half),
        ),
        topLeft = topLeft,
        size = Size(dieSide, dieSide),
        cornerRadius = corner,
    )
    // Rim highlight
    drawRoundRect(
        color = accentColor.copy(alpha = 0.72f),
        topLeft = topLeft,
        size = Size(dieSide, dieSide),
        cornerRadius = corner,
        style = Stroke(width = (dieSide * 0.05f).coerceAtLeast(1.5f)),
    )

    // Crisp classic pips (1 & 6 in rich ruby red, others in dark charcoal)
    val pipColor = if (value == 1 || value == 6) Color(0xFFC82D24) else Color(0xFF1E2630)
    val pipR = dieSide * 0.092f
    val d = dieSide * 0.255f
    val pts = when (value) {
        1 -> listOf(0f to 0f)
        2 -> listOf(-d to -d, d to d)
        3 -> listOf(-d to -d, 0f to 0f, d to d)
        4 -> listOf(-d to -d, d to -d, -d to d, d to d)
        5 -> listOf(-d to -d, d to -d, 0f to 0f, -d to d, d to d)
        else -> listOf(-d to -d, d to -d, -d to 0f, d to 0f, -d to d, d to d)
    }
    for ((ox, oy) in pts) {
        val pc = Offset(centerX + ox, centerY + oy)
        drawCircle(color = pipColor, radius = pipR, center = pc)
        drawCircle(
            color = Color.White.copy(alpha = 0.28f),
            radius = pipR * 0.34f,
            center = Offset(pc.x - pipR * 0.28f, pc.y - pipR * 0.28f),
        )
    }
}
