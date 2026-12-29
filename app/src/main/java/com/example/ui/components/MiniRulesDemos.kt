package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.engine.GameId
import com.example.ui.theme.BnBackground
import com.example.ui.theme.BnBorder
import com.example.ui.theme.BnGold
import com.example.ui.theme.SeatCoral
import com.example.ui.theme.SeatEmerald
import com.example.ui.theme.SeatSky
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Compact 2–3s looping Canvas micro-demo for the How to play sheet of ALL 6 games.
 * Under Battery Saver or system reduced motion, renders a crisp static keyframe.
 */
@Composable
fun MiniRulesDemo(
    gameId: GameId,
    batterySaverEnabled: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = rememberReducedMotion() || batterySaverEnabled
    val t = if (reducedMotion) {
        0.55f
    } else {
        val transition = rememberInfiniteTransition(label = "mini_rules_${gameId.name}")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "rules_t",
        ).value
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(112.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(BnBackground)
            .border(1.dp, BnBorder, RoundedCornerShape(14.dp))
            .testTag("mini_rules_demo_${gameId.name.lowercase()}"),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            when (gameId) {
                GameId.LUDO -> drawLudoDemo(t)
                GameId.SHOLO_GUTI -> drawSholoDemo(t)
                GameId.DOTS_AND_BOXES -> drawDotsDemo(t)
                GameId.CARROM -> drawCarromDemo(t)
                GameId.CHESS -> drawChessDemo(t)
                GameId.TIC_TAC_TOE -> drawTttDemo(t)
            }
        }
    }
}

private fun DrawScope.drawLudoDemo(t: Float) {
    val padX = size.width * 0.14f
    val cy = size.height * 0.54f
    val cellW = (size.width - padX * 2f) / 6f
    val boxH = size.height * 0.36f
    for (i in 0 until 6) {
        val x = padX + i * cellW
        val isStar = i == 2
        drawRoundRect(
            color = if (isStar) BnGold.copy(alpha = 0.22f) else Color(0xFF1A2530),
            topLeft = Offset(x + 2f, cy - boxH / 2f),
            size = Size(cellW - 4f, boxH),
            cornerRadius = CornerRadius(6f, 6f),
        )
        drawRoundRect(
            color = if (isStar) BnGold else BnBorder,
            topLeft = Offset(x + 2f, cy - boxH / 2f),
            size = Size(cellW - 4f, boxH),
            cornerRadius = CornerRadius(6f, 6f),
            style = Stroke(width = if (isStar) 2f else 1f),
        )
    }
    // Animated hopping token from cell 0 -> cell 4
    val stepPos = (t * 4.5f).coerceIn(0f, 4f)
    val hopArc = abs(sin(stepPos * PI)).toFloat() * 18.dp.toPx()
    val tx = padX + (stepPos + 0.5f) * cellW
    val ty = cy - hopArc
    val r = 10.dp.toPx()
    drawCircle(Color.Black.copy(alpha = 0.32f), r * 0.9f, Offset(tx, cy + 4.dp.toPx()))
    drawCircle(SeatCoral, r, Offset(tx, ty))
    drawCircle(Color.White.copy(alpha = 0.7f), r * 0.4f, Offset(tx - r * 0.2f, ty - r * 0.2f))
    // Destination ring on cell 4
    val goalX = padX + 4.5f * cellW
    drawCircle(SeatEmerald.copy(alpha = 0.55f), r * 0.65f, Offset(goalX, cy), style = Stroke(width = 2.5f))
}

private fun DrawScope.drawSholoDemo(t: Float) {
    val cy = size.height * 0.54f
    val left = size.width * 0.22f
    val mid = size.width * 0.50f
    val right = size.width * 0.78f
    drawLine(Color(0xFF8C6B43), Offset(left, cy), Offset(right, cy), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
    listOf(left, mid, right).forEach { x ->
        drawCircle(Color(0xFF6B4B2A), 5.dp.toPx(), Offset(x, cy))
    }
    val p = t.coerceIn(0f, 1f)
    val jumpArc = if (p < 0.72f) sin((p / 0.72f) * PI).toFloat() * 24.dp.toPx() else 0f
    val beadX = left + (right - left) * (p / 0.72f).coerceIn(0f, 1f)
    val beadY = cy - jumpArc
    val enemyAlpha = if (p > 0.55f) ((1f - p) / 0.45f).coerceIn(0f, 1f) else 1f
    val r = 11.dp.toPx()
    drawCircle(SeatCoral.copy(alpha = enemyAlpha), r, Offset(mid, cy))
    drawCircle(BnGold, r, Offset(beadX, beadY))
    drawCircle(Color.White.copy(alpha = 0.5f), r * 0.35f, Offset(beadX - 3f, beadY - 3f))
}

private fun DrawScope.drawDotsDemo(t: Float) {
    val s = minOf(size.width, size.height) * 0.56f
    val x0 = (size.width - s) / 2f
    val y0 = (size.height - s) / 2f
    val x1 = x0 + s
    val y1 = y0 + s
    val strokeW = 4.dp.toPx()
    // Three placed walls
    drawLine(SeatSky, Offset(x0, y0), Offset(x1, y0), strokeWidth = strokeW, cap = StrokeCap.Round)
    drawLine(SeatSky, Offset(x0, y0), Offset(x0, y1), strokeWidth = strokeW, cap = StrokeCap.Round)
    drawLine(SeatCoral, Offset(x1, y0), Offset(x1, y1), strokeWidth = strokeW, cap = StrokeCap.Round)
    // Animated closing bottom edge
    val lineP = (t * 1.6f).coerceIn(0f, 1f)
    drawLine(BnGold, Offset(x0, y1), Offset(x0 + s * lineP, y1), strokeWidth = strokeW, cap = StrokeCap.Round)
    if (lineP >= 0.92f) {
        val fillA = ((t - 0.57f) * 3f).coerceIn(0f, 0.38f)
        drawRect(BnGold.copy(alpha = fillA), Offset(x0 + 4f, y0 + 4f), Size(s - 8f, s - 8f))
    }
    listOf(Offset(x0, y0), Offset(x1, y0), Offset(x0, y1), Offset(x1, y1)).forEach { pt ->
        drawCircle(Color(0xFFF3EFE6), 5.dp.toPx(), pt)
    }
}

private fun DrawScope.drawCarromDemo(t: Float) {
    val cy = size.height * 0.52f
    val pocket = Offset(size.width * 0.80f, size.height * 0.24f)
    val strikerStart = Offset(size.width * 0.22f, size.height * 0.72f)
    val coinPos = Offset(size.width * 0.52f, size.height * 0.48f)
    drawCircle(Color(0xFF0A0E12), 11.dp.toPx(), pocket)
    drawCircle(BnGold.copy(alpha = 0.6f), 11.dp.toPx(), pocket, style = Stroke(width = 2f))
    // Dashed aim guide
    drawLine(
        color = BnGold.copy(alpha = 0.38f),
        start = strikerStart,
        end = coinPos,
        strokeWidth = 2.dp.toPx(),
    )
    if (t < 0.45f) {
        val p = t / 0.45f
        val sx = strikerStart.x + (coinPos.x - strikerStart.x) * p
        val sy = strikerStart.y + (coinPos.y - strikerStart.y) * p
        drawCircle(Color(0xFFF2ECE1), 10.dp.toPx(), Offset(sx, sy))
        drawCircle(SeatCoral, 8.dp.toPx(), coinPos)
    } else {
        val p = ((t - 0.45f) / 0.55f).coerceIn(0f, 1f)
        val cx = coinPos.x + (pocket.x - coinPos.x) * p
        val cy2 = coinPos.y + (pocket.y - coinPos.y) * p
        val coinScale = (1f - p * 0.45f).coerceAtLeast(0.4f)
        drawCircle(Color(0xFFF2ECE1), 10.dp.toPx(), Offset(coinPos.x - 16.dp.toPx() * p, coinPos.y + 8.dp.toPx() * p))
        drawCircle(SeatCoral.copy(alpha = 1f - p * 0.75f), 8.dp.toPx() * coinScale, Offset(cx, cy2))
    }
}

private fun DrawScope.drawChessDemo(t: Float) {
    val sq = minOf(size.width / 6f, size.height * 0.28f)
    val startX = (size.width - sq * 3f) / 2f
    val startY = (size.height - sq * 3f) / 2f
    for (r in 0 until 3) {
        for (c in 0 until 3) {
            val isLight = (r + c) % 2 == 0
            drawRect(
                color = if (isLight) Color(0xFFD9C3A3) else Color(0xFF7B5738),
                topLeft = Offset(startX + c * sq, startY + r * sq),
                size = Size(sq, sq),
            )
        }
    }
    // Knight L-shape jump from (2, 0) to (0, 1)
    val p = (t * 1.35f).coerceIn(0f, 1f)
    val from = Offset(startX + 0.5f * sq, startY + 2.5f * sq)
    val to = Offset(startX + 1.5f * sq, startY + 0.5f * sq)
    val cur = Offset(from.x + (to.x - from.x) * p, from.y + (to.y - from.y) * p - sin(p * PI).toFloat() * 14f)
    drawCircle(BnGold.copy(alpha = 0.55f), sq * 0.24f, to, style = Stroke(width = 2.5f))
    drawCircle(Color(0xFF1F2730), sq * 0.34f, cur)
    drawCircle(Color(0xFFF3EFE6), sq * 0.28f, cur)
    drawPath(
        path = Path().apply {
            moveTo(cur.x - sq * 0.10f, cur.y + sq * 0.12f)
            lineTo(cur.x - sq * 0.08f, cur.y - sq * 0.10f)
            lineTo(cur.x + sq * 0.12f, cur.y - sq * 0.04f)
            lineTo(cur.x + sq * 0.08f, cur.y + sq * 0.12f)
            close()
        },
        color = Color(0xFF1F2730),
    )
}

private fun DrawScope.drawTttDemo(t: Float) {
    val s = minOf(size.width, size.height) * 0.68f
    val x0 = (size.width - s) / 2f
    val y0 = (size.height - s) / 2f
    val cell = s / 3f
    for (i in 1..2) {
        drawLine(BnBorder, Offset(x0 + cell * i, y0), Offset(x0 + cell * i, y0 + s), strokeWidth = 2.5f)
        drawLine(BnBorder, Offset(x0, y0 + cell * i), Offset(x0 + s, y0 + cell * i), strokeWidth = 2.5f)
    }
    fun drawX(r: Int, c: Int, alpha: Float) {
        val cx = x0 + (c + 0.5f) * cell
        val cy = y0 + (r + 0.5f) * cell
        val d = cell * 0.26f
        drawLine(SeatCoral.copy(alpha = alpha), Offset(cx - d, cy - d), Offset(cx + d, cy + d), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
        drawLine(SeatCoral.copy(alpha = alpha), Offset(cx + d, cy - d), Offset(cx - d, cy + d), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
    }
    fun drawO(r: Int, c: Int) {
        val cx = x0 + (c + 0.5f) * cell
        val cy = y0 + (r + 0.5f) * cell
        drawCircle(SeatSky, cell * 0.26f, Offset(cx, cy), style = Stroke(width = 3.dp.toPx()))
    }
    drawX(0, 0, 1f)
    drawO(0, 2)
    drawX(1, 1, 1f)
    drawO(2, 0)
    val lastAlpha = (t * 2.2f).coerceIn(0f, 1f)
    drawX(2, 2, lastAlpha)
    if (lastAlpha > 0.7f) {
        val lineP = ((t - 0.35f) * 2.8f).coerceIn(0f, 1f)
        drawLine(
            color = BnGold,
            start = Offset(x0 + 0.2f * cell, y0 + 0.2f * cell),
            end = Offset(x0 + (0.2f + 2.6f * lineP) * cell, y0 + (0.2f + 2.6f * lineP) * cell),
            strokeWidth = 3.5.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}
