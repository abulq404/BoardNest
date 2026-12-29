package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.core.engine.GameId
import com.example.ui.theme.BnBackground
import com.example.ui.theme.BnBorder
import com.example.ui.theme.BnGold
import com.example.ui.theme.BnIconSlate
import com.example.ui.theme.BnIconTileBg

/**
 * Cohesive luxury dark-tabletop artwork icons for all BoardNest games.
 * Drawn purely with Compose Canvas vector geometry — zero images or emojis.
 */
@Composable
fun GameArtworkIcon(
    gameId: GameId,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    showResumeBadge: Boolean = false,
) {
    val cornerRadius = size * 0.27f
    val iconPadding = size * 0.16f

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(cornerRadius))
                .background(BnIconTileBg)
                .border(1.dp, BnBorder, RoundedCornerShape(cornerRadius)),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(
                modifier = Modifier
                    .size(size)
                    .padding(iconPadding),
            ) {
                when (gameId) {
                    GameId.LUDO -> drawLudoIcon(BnGold, BnIconSlate, BnBorder)
                    GameId.SHOLO_GUTI -> drawSholoGutiIcon(BnGold, BnIconSlate, BnBorder)
                    GameId.DOTS_AND_BOXES -> drawDotsAndBoxesIcon(BnGold, BnIconSlate)
                    GameId.CARROM -> drawCarromIcon(BnGold, BnIconSlate, BnBorder)
                    GameId.CHESS -> drawChessIcon(BnGold, BnIconSlate, BnBorder)
                    GameId.TIC_TAC_TOE -> drawTicTacToeIcon(BnGold, BnIconSlate)
                }
            }
        }

        if (showResumeBadge) {
            val badgeSize = (size * 0.36f).coerceAtLeast(14.dp)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 2.dp, y = 2.dp)
                    .size(badgeSize)
                    .clip(CircleShape)
                    .background(BnGold)
                    .border(1.5.dp, BnIconTileBg, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.size(badgeSize * 0.56f)) {
                    val w = this.size.width
                    val h = this.size.height
                    val playPath = Path().apply {
                        moveTo(w * 0.22f, h * 0.12f)
                        lineTo(w * 0.88f, h * 0.50f)
                        lineTo(w * 0.22f, h * 0.88f)
                        close()
                    }
                    drawPath(playPath, color = BnBackground)
                }
            }
        }
    }
}

/**
 * 1. Ludo: Symmetrical 2x2 home-yard cross arms, 4 corner token dots, and subtle center diamond.
 */
private fun DrawScope.drawLudoIcon(gold: Color, slate: Color, border: Color) {
    val s = size.minDimension
    val strokeW = (s * 0.06f).coerceAtLeast(1.2f)
    val armInset = s * 0.36f
    val armEnd = s * 0.64f

    // Outer frame
    drawRoundRect(
        color = slate.copy(alpha = 0.72f),
        topLeft = Offset(strokeW * 0.5f, strokeW * 0.5f),
        size = Size(s - strokeW, s - strokeW),
        cornerRadius = CornerRadius(s * 0.14f, s * 0.14f),
        style = Stroke(width = strokeW),
    )

    // Symmetrical cross lane dividers
    drawLine(border.copy(alpha = 0.95f), Offset(armInset, 0f), Offset(armInset, s), strokeWidth = strokeW * 0.9f)
    drawLine(border.copy(alpha = 0.95f), Offset(armEnd, 0f), Offset(armEnd, s), strokeWidth = strokeW * 0.9f)
    drawLine(border.copy(alpha = 0.95f), Offset(0f, armInset), Offset(s, armInset), strokeWidth = strokeW * 0.9f)
    drawLine(border.copy(alpha = 0.95f), Offset(0f, armEnd), Offset(s, armEnd), strokeWidth = strokeW * 0.9f)

    // 4 subtle corner home-yard token dots
    val d = s * 0.19f
    val r = s * 0.095f
    val corners = listOf(
        Offset(d, d),
        Offset(s - d, d),
        Offset(d, s - d),
        Offset(s - d, s - d),
    )
    corners.forEachIndexed { idx, pt ->
        drawCircle(
            color = if (idx == 0 || idx == 3) gold else slate,
            radius = r,
            center = pt,
        )
    }

    // Center gold diamond
    val c = s * 0.5f
    val half = s * 0.135f
    val diamond = Path().apply {
        moveTo(c, c - half)
        lineTo(c + half, c)
        lineTo(c, c + half)
        lineTo(c - half, c)
        close()
    }
    drawPath(diamond, color = gold)
}

/**
 * 2. Sholo Guti: Iconic symmetrical hourglass / triangle-grid silhouette with 3 bead dots.
 */
private fun DrawScope.drawSholoGutiIcon(gold: Color, slate: Color, border: Color) {
    val s = size.minDimension
    val strokeW = (s * 0.055f).coerceAtLeast(1.1f)
    val left = s * 0.16f
    val right = s * 0.84f
    val midX = s * 0.50f
    val topY = s * 0.06f
    val botY = s * 0.94f
    val gTop = s * 0.30f
    val gBot = s * 0.70f

    // Top triangle base & legs
    drawLine(slate, Offset(left, topY), Offset(right, topY), strokeWidth = strokeW, cap = StrokeCap.Round)
    drawLine(slate, Offset(left, topY), Offset(midX, gTop), strokeWidth = strokeW, cap = StrokeCap.Round)
    drawLine(slate, Offset(right, topY), Offset(midX, gTop), strokeWidth = strokeW, cap = StrokeCap.Round)
    drawLine(slate.copy(alpha = 0.75f), Offset(midX, topY), Offset(midX, botY), strokeWidth = strokeW * 0.9f, cap = StrokeCap.Round)

    // Bottom triangle base & legs
    drawLine(slate, Offset(left, botY), Offset(right, botY), strokeWidth = strokeW, cap = StrokeCap.Round)
    drawLine(slate, Offset(left, botY), Offset(midX, gBot), strokeWidth = strokeW, cap = StrokeCap.Round)
    drawLine(slate, Offset(right, botY), Offset(midX, gBot), strokeWidth = strokeW, cap = StrokeCap.Round)

    // Central square + crisp Alquerque diagonals
    drawRect(
        color = slate,
        topLeft = Offset(left, gTop),
        size = Size(right - left, gBot - gTop),
        style = Stroke(width = strokeW),
    )
    drawLine(border.copy(alpha = 1f), Offset(left, s * 0.50f), Offset(right, s * 0.50f), strokeWidth = strokeW * 0.85f)
    drawLine(slate.copy(alpha = 0.75f), Offset(left, gTop), Offset(right, gBot), strokeWidth = strokeW * 0.85f)
    drawLine(slate.copy(alpha = 0.75f), Offset(right, gTop), Offset(left, gBot), strokeWidth = strokeW * 0.85f)

    // 3 tiny bead circles on key intersections
    val r = s * 0.088f
    drawCircle(color = slate, radius = r, center = Offset(midX, gTop))
    drawCircle(color = gold, radius = r, center = Offset(midX, s * 0.50f))
    drawCircle(color = gold, radius = r, center = Offset(midX, gBot))
}

/**
 * 3. Dots & Boxes: Crisp 3x3 dot matrix, connected gold edges, and 1 softly filled box.
 */
private fun DrawScope.drawDotsAndBoxesIcon(gold: Color, slate: Color) {
    val s = size.minDimension
    val p0 = s * 0.14f
    val p1 = s * 0.50f
    val p2 = s * 0.86f
    val coords = listOf(p0, p1, p2)
    val lineW = (s * 0.075f).coerceAtLeast(1.5f)
    val dotR = (s * 0.075f).coerceAtLeast(1.5f)

    // Faint neutral guide lines
    drawLine(slate.copy(alpha = 0.28f), Offset(p1, p0), Offset(p2, p0), strokeWidth = lineW * 0.65f, cap = StrokeCap.Round)
    drawLine(slate.copy(alpha = 0.28f), Offset(p2, p0), Offset(p2, p1), strokeWidth = lineW * 0.65f, cap = StrokeCap.Round)
    drawLine(slate.copy(alpha = 0.28f), Offset(p0, p1), Offset(p0, p2), strokeWidth = lineW * 0.65f, cap = StrokeCap.Round)

    // Softly filled claimed top-left box
    drawRoundRect(
        color = gold.copy(alpha = 0.26f),
        topLeft = Offset(p0, p0),
        size = Size(p1 - p0, p1 - p0),
        cornerRadius = CornerRadius(s * 0.04f, s * 0.04f),
    )

    // Claimed gold edges enclosing top-left box + 1 connected edge extending right
    drawLine(gold, Offset(p0, p0), Offset(p1, p0), strokeWidth = lineW, cap = StrokeCap.Round)
    drawLine(gold, Offset(p0, p0), Offset(p0, p1), strokeWidth = lineW, cap = StrokeCap.Round)
    drawLine(gold, Offset(p1, p0), Offset(p1, p1), strokeWidth = lineW, cap = StrokeCap.Round)
    drawLine(gold, Offset(p0, p1), Offset(p1, p1), strokeWidth = lineW, cap = StrokeCap.Round)
    drawLine(slate, Offset(p1, p1), Offset(p2, p1), strokeWidth = lineW, cap = StrokeCap.Round)
    drawLine(slate, Offset(p2, p1), Offset(p2, p2), strokeWidth = lineW, cap = StrokeCap.Round)

    // 3x3 dot matrix on top
    for (r in coords) {
        for (c in coords) {
            drawCircle(color = if (r <= p1 && c <= p1) gold else slate, radius = dotR, center = Offset(c, r))
        }
    }
}

/**
 * 4. Carrom: Square board frame, 4 corner pockets, diagonal ticks, center queen, bottom striker ring.
 */
private fun DrawScope.drawCarromIcon(gold: Color, slate: Color, border: Color) {
    val s = size.minDimension
    val strokeW = (s * 0.065f).coerceAtLeast(1.3f)
    val pad = s * 0.04f

    // Outer frame
    drawRoundRect(
        color = slate.copy(alpha = 0.85f),
        topLeft = Offset(pad, pad),
        size = Size(s - pad * 2f, s - pad * 2f),
        cornerRadius = CornerRadius(s * 0.14f, s * 0.14f),
        style = Stroke(width = strokeW),
    )

    // 4 tiny corner pockets
    val pOff = s * 0.16f
    val pR = s * 0.072f
    listOf(
        Offset(pOff, pOff),
        Offset(s - pOff, pOff),
        Offset(pOff, s - pOff),
        Offset(s - pOff, s - pOff),
    ).forEach { pt ->
        drawCircle(color = border, radius = pR, center = pt)
        drawCircle(color = slate.copy(alpha = 0.55f), radius = pR, center = pt, style = Stroke(strokeW * 0.55f))
    }

    // Subtle diagonal aim ticks
    val tIn = s * 0.34f
    val tOut = s * 0.25f
    drawLine(slate.copy(alpha = 0.45f), Offset(tOut, tOut), Offset(tIn, tIn), strokeWidth = strokeW * 0.6f, cap = StrokeCap.Round)
    drawLine(slate.copy(alpha = 0.45f), Offset(s - tOut, tOut), Offset(s - tIn, tIn), strokeWidth = strokeW * 0.6f, cap = StrokeCap.Round)
    drawLine(slate.copy(alpha = 0.45f), Offset(tOut, s - tOut), Offset(tIn, s - tIn), strokeWidth = strokeW * 0.6f, cap = StrokeCap.Round)
    drawLine(slate.copy(alpha = 0.45f), Offset(s - tOut, s - tOut), Offset(s - tIn, s - tIn), strokeWidth = strokeW * 0.6f, cap = StrokeCap.Round)

    // Center ring & small gold queen dot
    val c = s * 0.50f
    drawCircle(color = slate.copy(alpha = 0.72f), radius = s * 0.145f, center = Offset(c, c * 0.94f), style = Stroke(strokeW * 0.7f))
    drawCircle(color = gold, radius = s * 0.068f, center = Offset(c, c * 0.94f))

    // Bottom baseline + sleek striker ring
    val baseY = s * 0.78f
    drawLine(slate.copy(alpha = 0.6f), Offset(s * 0.24f, baseY), Offset(s * 0.76f, baseY), strokeWidth = strokeW * 0.6f, cap = StrokeCap.Round)
    drawCircle(color = BnIconTileBg, radius = s * 0.088f, center = Offset(s * 0.50f, baseY))
    drawCircle(color = gold, radius = s * 0.088f, center = Offset(s * 0.50f, baseY), style = Stroke(strokeW * 0.85f))
}

/**
 * 5. Chess: Crisp geometric Crown/King silhouette over faint 2x2 checkered accent.
 */
private fun DrawScope.drawChessIcon(gold: Color, slate: Color, border: Color) {
    val s = size.minDimension
    val strokeW = (s * 0.06f).coerceAtLeast(1.2f)

    // Faint 2x2 checkered corner background
    val half = s * 0.5f
    drawRect(color = border.copy(alpha = 0.36f), topLeft = Offset(0f, 0f), size = Size(half, half))
    drawRect(color = border.copy(alpha = 0.36f), topLeft = Offset(half, half), size = Size(half, half))

    // Clean crown/king cross finial
    val midX = s * 0.50f
    drawLine(gold, Offset(midX, s * 0.10f), Offset(midX, s * 0.28f), strokeWidth = strokeW, cap = StrokeCap.Round)
    drawLine(gold, Offset(midX - s * 0.09f, s * 0.18f), Offset(midX + s * 0.09f, s * 0.18f), strokeWidth = strokeW, cap = StrokeCap.Round)

    // Geometric Staunton crown body
    val crown = Path().apply {
        moveTo(s * 0.20f, s * 0.72f)
        lineTo(s * 0.14f, s * 0.38f)
        lineTo(s * 0.34f, s * 0.52f)
        lineTo(midX, s * 0.28f)
        lineTo(s * 0.66f, s * 0.52f)
        lineTo(s * 0.86f, s * 0.38f)
        lineTo(s * 0.80f, s * 0.72f)
        close()
    }
    drawPath(crown, color = gold.copy(alpha = 0.24f))
    drawPath(crown, color = gold, style = Stroke(width = strokeW, join = StrokeJoin.Round, cap = StrokeCap.Round))

    // Pedestal base
    drawRoundRect(
        color = gold,
        topLeft = Offset(s * 0.18f, s * 0.78f),
        size = Size(s * 0.64f, s * 0.12f),
        cornerRadius = CornerRadius(s * 0.05f, s * 0.05f),
    )
    drawLine(slate.copy(alpha = 0.7f), Offset(s * 0.24f, s * 0.72f), Offset(s * 0.76f, s * 0.72f), strokeWidth = strokeW * 0.75f, cap = StrokeCap.Round)
}

/**
 * 6. Tic-Tac-Toe: Crisp 3x3 hairline hash grid, muted gold X (#E2BE78), and slate O (#6F8091).
 */
private fun DrawScope.drawTicTacToeIcon(gold: Color, slate: Color) {
    val s = size.minDimension
    val lineW = (s * 0.055f).coerceAtLeast(1.1f)
    val markW = (s * 0.09f).coerceAtLeast(1.8f)
    val p1 = s / 3f
    val p2 = (s * 2f) / 3f

    // 3x3 hairline hash grid
    drawLine(slate.copy(alpha = 0.55f), Offset(p1, s * 0.06f), Offset(p1, s * 0.94f), strokeWidth = lineW, cap = StrokeCap.Round)
    drawLine(slate.copy(alpha = 0.55f), Offset(p2, s * 0.06f), Offset(p2, s * 0.94f), strokeWidth = lineW, cap = StrokeCap.Round)
    drawLine(slate.copy(alpha = 0.55f), Offset(s * 0.06f, p1), Offset(s * 0.94f, p1), strokeWidth = lineW, cap = StrokeCap.Round)
    drawLine(slate.copy(alpha = 0.55f), Offset(s * 0.06f, p2), Offset(s * 0.94f, p2), strokeWidth = lineW, cap = StrokeCap.Round)

    // Muted gold X in center & top-left
    val r = s * 0.095f
    listOf(Offset(s * 0.5f, s * 0.5f), Offset(s * 0.165f, s * 0.165f)).forEach { c ->
        drawLine(gold, Offset(c.x - r, c.y - r), Offset(c.x + r, c.y + r), strokeWidth = markW, cap = StrokeCap.Round)
        drawLine(gold, Offset(c.x + r, c.y - r), Offset(c.x - r, c.y + r), strokeWidth = markW, cap = StrokeCap.Round)
    }

    // Slate O in bottom-right & top-right
    listOf(Offset(s * 0.835f, s * 0.835f), Offset(s * 0.835f, s * 0.165f)).forEach { c ->
        drawCircle(slate, radius = r, center = c, style = Stroke(width = markW))
    }
}

