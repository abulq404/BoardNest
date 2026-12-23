package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.app.session.GameSessionController
import com.example.ui.theme.BnBackground
import com.example.ui.theme.BnBorder
import com.example.ui.theme.BnSurfaceElevated
import com.example.ui.theme.BnTextPrimary
import com.example.ui.theme.SeatCoral
import com.example.ui.theme.SeatGold

@Composable
private fun rememberCountdownVisualState(
    isActive: Boolean,
    remainingSec: Int,
    totalSec: Int,
    seatColor: Color,
): Triple<Float, Color, Float> {
    val targetFraction = if (isActive && totalSec > 0 && remainingSec > 0) {
        (remainingSec.toFloat() / totalSec.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(durationMillis = 280, easing = LinearEasing),
        label = "countdown_fraction",
    )

    val targetColor = when {
        !isActive || totalSec <= 0 -> seatColor
        remainingSec in 1..5 -> SeatCoral
        remainingSec in 6..10 -> SeatGold
        else -> seatColor
    }
    val ringColor by animateColorAsState(
        targetValue = targetColor,
        animationSpec = tween(durationMillis = 220),
        label = "countdown_color",
    )

    val isUrgent = isActive && remainingSec in 1..5
    val pulseAlpha = if (isUrgent) {
        val transition = rememberInfiniteTransition(label = "urgent_timer_pulse")
        val alpha by transition.animateFloat(
            initialValue = 0.55f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(tween(420, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "urgent_alpha",
        )
        alpha
    } else {
        1f
    }

    return Triple(animatedFraction, ringColor, pulseAlpha)
}

/**
 * Circular avatar wrapped with a smooth 2.5.dp countdown ring.
 * Tiny numeric countdown badge appears strictly when <= 10s remain.
 */
@Composable
fun CountdownAvatarRing(
    displayName: String,
    seatColor: Color,
    isActive: Boolean,
    remainingSec: Int,
    totalSec: Int,
    avatarBitmap: Bitmap? = null,
    styleIndex: Int = 0,
    avatarSize: Dp = 28.dp,
    modifier: Modifier = Modifier,
) {
    val (fraction, ringColor, pulseAlpha) = rememberCountdownVisualState(
        isActive = isActive,
        remainingSec = remainingSec,
        totalSec = totalSec,
        seatColor = seatColor,
    )
    val outerSize = avatarSize + 10.dp
    val showBadge = isActive && remainingSec in 1..10

    Box(
        modifier = modifier.size(outerSize),
        contentAlignment = Alignment.Center,
    ) {
        if (isActive) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val strokePx = 2.5.dp.toPx()
                val pad = strokePx / 2f
                val arcSize = Size(size.width - strokePx, size.height - strokePx)
                drawArc(
                    color = BnBorder.copy(alpha = 0.45f),
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(pad, pad),
                    size = arcSize,
                    style = Stroke(width = strokePx),
                )
                if (fraction > 0f) {
                    drawArc(
                        color = ringColor.copy(alpha = pulseAlpha),
                        startAngle = -90f,
                        sweepAngle = 360f * fraction,
                        useCenter = false,
                        topLeft = Offset(pad, pad),
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round),
                    )
                }
            }
        }

        PlayerAvatar(
            displayName = displayName,
            ringColor = if (isActive) seatColor else seatColor.copy(alpha = 0.45f),
            avatarBitmap = avatarBitmap,
            styleIndex = styleIndex,
            size = avatarSize,
        )

        AnimatedVisibility(
            visible = showBadge,
            enter = fadeIn(tween(180)) + scaleIn(tween(180), initialScale = 0.7f),
            exit = fadeOut(tween(140)) + scaleOut(tween(140), targetScale = 0.7f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = 4.dp, y = (-4).dp),
        ) {
            CountdownMiniBadge(
                seconds = remainingSec,
                accentColor = ringColor,
                pulseAlpha = pulseAlpha,
            )
        }
    }
}

/**
 * Rounded-rect 2.5.dp countdown ring hugging the Ludo die.
 * Numeric badge fades in ONLY during the final 10 seconds.
 */
@Composable
fun CountdownDieFrame(
    dieValue: Int?,
    seatColor: Color,
    isActive: Boolean,
    canRoll: Boolean,
    isRolling: Boolean,
    remainingSec: Int,
    totalSec: Int,
    onRoll: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val (fraction, ringColor, pulseAlpha) = rememberCountdownVisualState(
        isActive = isActive,
        remainingSec = remainingSec,
        totalSec = totalSec,
        seatColor = seatColor,
    )
    val showBadge = isActive && remainingSec in 1..10
    val dieSize = 48.dp
    val frameSize = dieSize + 8.dp

    Box(
        modifier = modifier.size(frameSize),
        contentAlignment = Alignment.Center,
    ) {
        if (isActive && totalSec > 0 && remainingSec > 0) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val strokePx = 2.5.dp.toPx()
                val pad = strokePx / 2f
                val corner = CornerRadius(14.dp.toPx(), 14.dp.toPx())
                val rrPath = Path().apply {
                    addRoundRect(
                        RoundRect(
                            left = pad,
                            top = pad,
                            right = size.width - pad,
                            bottom = size.height - pad,
                            cornerRadius = corner,
                        ),
                    )
                }
                drawPath(
                    path = rrPath,
                    color = BnBorder.copy(alpha = 0.45f),
                    style = Stroke(width = strokePx),
                )
                val pm = PathMeasure()
                pm.setPath(rrPath, false)
                val seg = Path()
                pm.getSegment(0f, pm.length * fraction, seg, true)
                drawPath(
                    path = seg,
                    color = ringColor.copy(alpha = pulseAlpha),
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
            }
        }

        TactileDieView(
            value = dieValue,
            enabled = canRoll,
            isActive = isActive,
            isRolling = isRolling,
            accentColor = seatColor,
            dieSize = dieSize,
            onClick = onRoll,
            testTag = testTag,
        )

        AnimatedVisibility(
            visible = showBadge,
            enter = fadeIn(tween(180)) + scaleIn(tween(180), initialScale = 0.7f),
            exit = fadeOut(tween(140)) + scaleOut(tween(140), targetScale = 0.7f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = 5.dp, y = (-5).dp),
        ) {
            CountdownMiniBadge(
                seconds = remainingSec,
                accentColor = ringColor,
                pulseAlpha = pulseAlpha,
            )
        }
    }
}

@Composable
private fun CountdownMiniBadge(
    seconds: Int,
    accentColor: Color,
    pulseAlpha: Float,
) {
    Box(
        modifier = Modifier
            .size(18.dp)
            .clip(CircleShape)
            .background(BnBackground)
            .border(1.5.dp, accentColor.copy(alpha = pulseAlpha), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = seconds.toString(),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 9.sp,
                lineHeight = 9.sp,
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
            ),
            color = accentColor,
            maxLines = 1,
        )
    }
}

/**
 * 3D-feel ivory/pearl rounded die cube with beveled bottom edge, subtle vertical gradient,
 * recessed dark pips, quick tumble wobble when rolling, and active-seat breathing glow when rollable.
 */
@Composable
fun TactileDieView(
    value: Int?,
    enabled: Boolean,
    isActive: Boolean,
    isRolling: Boolean,
    accentColor: Color,
    dieSize: Dp = 48.dp,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "die_wobble")
    val rollAngle = if (isRolling) {
        val a by transition.animateFloat(
            initialValue = -10f,
            targetValue = 10f,
            animationSpec = infiniteRepeatable(tween(90, easing = LinearEasing), RepeatMode.Reverse),
            label = "die_roll_angle",
        )
        a
    } else 0f

    val rollScale = if (isRolling) {
        val s by transition.animateFloat(
            initialValue = 0.94f,
            targetValue = 1.07f,
            animationSpec = infiniteRepeatable(tween(110, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "die_roll_scale",
        )
        s
    } else 1f

    val glowAlpha = if (enabled && !isRolling) {
        val g by transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 0.85f,
            animationSpec = infiniteRepeatable(tween(720, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "die_glow_alpha",
        )
        g
    } else 0f

    val interactionSource = remember { MutableInteractionSource() }
    val dieAlpha = if (isActive || enabled || isRolling) 1f else 0.55f

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(dieSize)
            .graphicsLayer {
                rotationZ = rollAngle
                scaleX = rollScale
                scaleY = rollScale
            }
            .alpha(dieAlpha)
            .clip(RoundedCornerShape(11.dp))
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = accentColor),
                onClick = onClick,
            )
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(dieSize)) {
            val w = size.width
            val h = size.height
            val cr = CornerRadius(11.dp.toPx(), 11.dp.toPx())

            if (value != null) {
                // Contact shadow / beveled bottom lip
                drawRoundRect(
                    color = Color(0xFF0A0F14).copy(alpha = 0.45f),
                    topLeft = Offset(0f, 3.dp.toPx()),
                    size = Size(w, h - 3.dp.toPx()),
                    cornerRadius = cr,
                )
                drawRoundRect(
                    color = Color(0xFFBDB5A6),
                    topLeft = Offset(0f, 2.dp.toPx()),
                    size = Size(w, h - 2.dp.toPx()),
                    cornerRadius = cr,
                )
                // Pearl / ivory top face with vertical shading
                val faceH = h - 3.dp.toPx()
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFFF4F1EA), Color(0xFFE7E2D6), Color(0xFFDAD3C5)),
                        startY = 0f,
                        endY = faceH,
                    ),
                    topLeft = Offset.Zero,
                    size = Size(w, faceH),
                    cornerRadius = cr,
                )
                // Top inner specular highlight
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.65f),
                    topLeft = Offset(2.dp.toPx(), 1.5.dp.toPx()),
                    size = Size(w - 4.dp.toPx(), faceH - 3.dp.toPx()),
                    cornerRadius = CornerRadius(9.5.dp.toPx(), 9.5.dp.toPx()),
                    style = Stroke(width = 1.dp.toPx()),
                )
                // Recessed dark pips
                drawTactileDiePips(
                    value = value,
                    faceSize = Size(w, faceH),
                    pipColor = Color(0xFF161E26),
                )
            } else {
                // Resting muted die placeholder for waiting seats
                drawRoundRect(
                    color = Color(0xFF141D26),
                    topLeft = Offset.Zero,
                    size = Size(w, h),
                    cornerRadius = cr,
                )
                drawRoundRect(
                    color = BnBorder,
                    topLeft = Offset(1.dp.toPx(), 1.dp.toPx()),
                    size = Size(w - 2.dp.toPx(), h - 2.dp.toPx()),
                    cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
                    style = Stroke(width = 1.dp.toPx()),
                )
                drawCircle(
                    color = Color(0xFF566677),
                    radius = w * 0.08f,
                    center = Offset(w / 2f, h / 2f),
                )
            }

            if (enabled && !isRolling) {
                drawRoundRect(
                    color = accentColor.copy(alpha = glowAlpha),
                    topLeft = Offset(1.dp.toPx(), 1.dp.toPx()),
                    size = Size(w - 2.dp.toPx(), h - 2.dp.toPx()),
                    cornerRadius = cr,
                    style = Stroke(width = 2.4.dp.toPx()),
                )
            }
        }
    }
}

private fun DrawScope.drawTactileDiePips(value: Int, faceSize: Size, pipColor: Color) {
    val w = faceSize.width
    val h = faceSize.height
    val r = minOf(w, h) * 0.095f
    val cx = w * 0.5f
    val cy = h * 0.5f
    val lx = w * 0.25f
    val rx = w * 0.75f
    val ty = h * 0.25f
    val by = h * 0.75f
    val coords = when (value) {
        1 -> listOf(Offset(cx, cy))
        2 -> listOf(Offset(lx, ty), Offset(rx, by))
        3 -> listOf(Offset(lx, ty), Offset(cx, cy), Offset(rx, by))
        4 -> listOf(Offset(lx, ty), Offset(rx, ty), Offset(lx, by), Offset(rx, by))
        5 -> listOf(Offset(lx, ty), Offset(rx, ty), Offset(cx, cy), Offset(lx, by), Offset(rx, by))
        else -> listOf(
            Offset(lx, ty), Offset(rx, ty),
            Offset(lx, cy), Offset(rx, cy),
            Offset(lx, by), Offset(rx, by),
        )
    }
    coords.forEach { pos ->
        // Subtle recessed rim
        drawCircle(
            color = Color.White.copy(alpha = 0.55f),
            radius = r,
            center = Offset(pos.x, pos.y + 0.8f),
        )
        drawCircle(color = pipColor, radius = r, center = pos)
        // Tiny top inner rim shadow for depth
        drawCircle(
            color = Color(0xFF0A0E12),
            radius = r * 0.55f,
            center = Offset(pos.x, pos.y - r * 0.14f),
        )
    }
}

@Composable
fun TurnToastPill(
    toastMessageKey: String?,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val text = when (toastMessageKey) {
        GameSessionController.TOAST_TIME_UP -> stringResource(R.string.time_up_auto_move)
        else -> null
    }
    AnimatedVisibility(
        visible = text != null,
        enter = fadeIn(tween(180)) + scaleIn(tween(180), initialScale = 0.92f),
        exit = fadeOut(tween(180)) + scaleOut(tween(180), targetScale = 0.92f),
        modifier = modifier,
    ) {
        if (text != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = BnSurfaceElevated,
                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.65f)),
                shadowElevation = 4.dp,
            ) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = BnTextPrimary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                )
            }
        }
    }
}
