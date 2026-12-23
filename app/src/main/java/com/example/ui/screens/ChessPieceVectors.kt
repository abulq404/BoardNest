package com.example.ui.screens

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import com.example.games.chess.ChessColor
import com.example.games.chess.ChessPieceType

/**
 * Sharp, weighted Staunton-inspired vector silhouettes for ALL 12 Chess pieces.
 * Zero Unicode or emoji glyphs so rendering is 100% consistent across every Android OEM.
 */
fun DrawScope.drawChessPieceVector(
    type: ChessPieceType,
    color: ChessColor,
    center: Offset,
    sizePx: Float,
    drawShadow: Boolean = true,
) {
    val fill = if (color == ChessColor.WHITE) Color(0xFFF3EFE6) else Color(0xFF1F2730)
    val stroke = if (color == ChessColor.WHITE) Color(0xFF28323D) else Color(0xFFC8D0D8)
    val highlight = if (color == ChessColor.WHITE) Color(0xFFFFFFFF) else Color(0xFF42505E)
    val half = sizePx * 0.5f
    val strokeW = (sizePx * 0.042f).coerceAtLeast(1.4f)

    if (drawShadow) {
        drawOval(
            color = Color.Black.copy(alpha = 0.28f),
            topLeft = Offset(center.x - sizePx * 0.34f, center.y + sizePx * 0.30f),
            size = androidx.compose.ui.geometry.Size(sizePx * 0.68f, sizePx * 0.14f),
        )
    }

    translate(left = center.x - half, top = center.y - half) {
        val path = buildStauntonPath(type, sizePx)
        drawPath(path = path, color = fill)
        drawPath(
            path = path,
            color = stroke,
            style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        // Subtle inner rim/collar accent for weighted Staunton depth
        when (type) {
            ChessPieceType.PAWN -> {
                drawLine(
                    color = highlight.copy(alpha = 0.6f),
                    start = Offset(sizePx * 0.34f, sizePx * 0.44f),
                    end = Offset(sizePx * 0.66f, sizePx * 0.44f),
                    strokeWidth = strokeW * 0.7f,
                    cap = StrokeCap.Round,
                )
            }
            ChessPieceType.KING -> {
                // Cross finial
                drawLine(stroke, Offset(sizePx * 0.50f, sizePx * 0.09f), Offset(sizePx * 0.50f, sizePx * 0.23f), strokeWidth = strokeW * 1.15f, cap = StrokeCap.Round)
                drawLine(stroke, Offset(sizePx * 0.43f, sizePx * 0.15f), Offset(sizePx * 0.57f, sizePx * 0.15f), strokeWidth = strokeW * 1.15f, cap = StrokeCap.Round)
            }
            ChessPieceType.QUEEN -> {
                // Coronet pearl accents
                listOf(0.24f, 0.37f, 0.50f, 0.63f, 0.76f).forEachIndexed { idx, x ->
                    val y = if (idx == 2) 0.18f else if (idx == 1 || idx == 3) 0.23f else 0.28f
                    drawCircle(fill, radius = sizePx * 0.045f, center = Offset(sizePx * x, sizePx * y))
                    drawCircle(stroke, radius = sizePx * 0.045f, center = Offset(sizePx * x, sizePx * y), style = Stroke(width = strokeW * 0.8f))
                }
            }
            ChessPieceType.BISHOP -> {
                // Mitre diagonal slit
                drawLine(
                    color = stroke,
                    start = Offset(sizePx * 0.45f, sizePx * 0.29f),
                    end = Offset(sizePx * 0.58f, sizePx * 0.40f),
                    strokeWidth = strokeW * 0.9f,
                    cap = StrokeCap.Round,
                )
                drawCircle(fill, radius = sizePx * 0.048f, center = Offset(sizePx * 0.50f, sizePx * 0.14f))
                drawCircle(stroke, radius = sizePx * 0.048f, center = Offset(sizePx * 0.50f, sizePx * 0.14f), style = Stroke(width = strokeW * 0.8f))
            }
            ChessPieceType.KNIGHT -> {
                // Subtle eye dot + bridle line
                drawCircle(color = stroke, radius = sizePx * 0.032f, center = Offset(sizePx * 0.42f, sizePx * 0.31f))
                drawLine(
                    color = highlight.copy(alpha = 0.45f),
                    start = Offset(sizePx * 0.58f, sizePx * 0.28f),
                    end = Offset(sizePx * 0.68f, sizePx * 0.62f),
                    strokeWidth = strokeW * 0.7f,
                    cap = StrokeCap.Round,
                )
            }
            ChessPieceType.ROOK -> {
                drawLine(
                    color = highlight.copy(alpha = 0.5f),
                    start = Offset(sizePx * 0.30f, sizePx * 0.34f),
                    end = Offset(sizePx * 0.70f, sizePx * 0.34f),
                    strokeWidth = strokeW * 0.7f,
                )
            }
        }
        // Base plinth rim
        drawLine(
            color = highlight.copy(alpha = 0.5f),
            start = Offset(sizePx * 0.25f, sizePx * 0.78f),
            end = Offset(sizePx * 0.75f, sizePx * 0.78f),
            strokeWidth = strokeW * 0.7f,
            cap = StrokeCap.Round,
        )
    }
}

private fun buildStauntonPath(type: ChessPieceType, s: Float): Path = Path().apply {
    when (type) {
        ChessPieceType.PAWN -> {
            // Head
            addOval(androidx.compose.ui.geometry.Rect(s * 0.35f, s * 0.19f, s * 0.65f, s * 0.46f))
            // Collar + tapered stem + base
            moveTo(s * 0.33f, s * 0.46f)
            lineTo(s * 0.67f, s * 0.46f)
            lineTo(s * 0.62f, s * 0.52f)
            quadraticTo(s * 0.64f, s * 0.66f, s * 0.74f, s * 0.74f)
            lineTo(s * 0.78f, s * 0.85f)
            lineTo(s * 0.22f, s * 0.85f)
            lineTo(s * 0.26f, s * 0.74f)
            quadraticTo(s * 0.36f, s * 0.66f, s * 0.38f, s * 0.52f)
            close()
        }
        ChessPieceType.ROOK -> {
            moveTo(s * 0.26f, s * 0.18f)
            lineTo(s * 0.36f, s * 0.18f)
            lineTo(s * 0.36f, s * 0.26f)
            lineTo(s * 0.45f, s * 0.26f)
            lineTo(s * 0.45f, s * 0.18f)
            lineTo(s * 0.55f, s * 0.18f)
            lineTo(s * 0.55f, s * 0.26f)
            lineTo(s * 0.64f, s * 0.26f)
            lineTo(s * 0.64f, s * 0.18f)
            lineTo(s * 0.74f, s * 0.18f)
            lineTo(s * 0.74f, s * 0.34f)
            lineTo(s * 0.66f, s * 0.40f)
            lineTo(s * 0.68f, s * 0.70f)
            lineTo(s * 0.78f, s * 0.76f)
            lineTo(s * 0.80f, s * 0.86f)
            lineTo(s * 0.20f, s * 0.86f)
            lineTo(s * 0.22f, s * 0.76f)
            lineTo(s * 0.32f, s * 0.70f)
            lineTo(s * 0.34f, s * 0.40f)
            lineTo(s * 0.26f, s * 0.34f)
            close()
        }
        ChessPieceType.KNIGHT -> {
            moveTo(s * 0.23f, s * 0.86f)
            lineTo(s * 0.25f, s * 0.74f)
            quadraticTo(s * 0.42f, s * 0.62f, s * 0.48f, s * 0.48f)
            lineTo(s * 0.32f, s * 0.50f)
            quadraticTo(s * 0.24f, s * 0.46f, s * 0.26f, s * 0.38f)
            lineTo(s * 0.40f, s * 0.24f)
            lineTo(s * 0.45f, s * 0.14f)
            lineTo(s * 0.53f, s * 0.22f)
            quadraticTo(s * 0.74f, s * 0.26f, s * 0.76f, s * 0.56f)
            lineTo(s * 0.74f, s * 0.74f)
            lineTo(s * 0.79f, s * 0.86f)
            close()
        }
        ChessPieceType.BISHOP -> {
            moveTo(s * 0.50f, s * 0.18f)
            quadraticTo(s * 0.70f, s * 0.32f, s * 0.63f, s * 0.50f)
            lineTo(s * 0.69f, s * 0.54f)
            lineTo(s * 0.62f, s * 0.60f)
            quadraticTo(s * 0.66f, s * 0.70f, s * 0.76f, s * 0.76f)
            lineTo(s * 0.79f, s * 0.86f)
            lineTo(s * 0.21f, s * 0.86f)
            lineTo(s * 0.24f, s * 0.76f)
            quadraticTo(s * 0.34f, s * 0.70f, s * 0.38f, s * 0.60f)
            lineTo(s * 0.31f, s * 0.54f)
            lineTo(s * 0.37f, s * 0.50f)
            quadraticTo(s * 0.30f, s * 0.32f, s * 0.50f, s * 0.18f)
            close()
        }
        ChessPieceType.QUEEN -> {
            moveTo(s * 0.24f, s * 0.32f)
            lineTo(s * 0.35f, s * 0.50f)
            lineTo(s * 0.37f, s * 0.26f)
            lineTo(s * 0.45f, s * 0.48f)
            lineTo(s * 0.50f, s * 0.21f)
            lineTo(s * 0.55f, s * 0.48f)
            lineTo(s * 0.63f, s * 0.26f)
            lineTo(s * 0.65f, s * 0.50f)
            lineTo(s * 0.76f, s * 0.32f)
            lineTo(s * 0.70f, s * 0.68f)
            lineTo(s * 0.79f, s * 0.77f)
            lineTo(s * 0.80f, s * 0.86f)
            lineTo(s * 0.20f, s * 0.86f)
            lineTo(s * 0.21f, s * 0.77f)
            lineTo(s * 0.30f, s * 0.68f)
            close()
        }
        ChessPieceType.KING -> {
            moveTo(s * 0.28f, s * 0.68f)
            lineTo(s * 0.23f, s * 0.42f)
            quadraticTo(s * 0.24f, s * 0.28f, s * 0.40f, s * 0.30f)
            quadraticTo(s * 0.50f, s * 0.20f, s * 0.60f, s * 0.30f)
            quadraticTo(s * 0.76f, s * 0.28f, s * 0.77f, s * 0.42f)
            lineTo(s * 0.72f, s * 0.68f)
            lineTo(s * 0.79f, s * 0.76f)
            lineTo(s * 0.80f, s * 0.86f)
            lineTo(s * 0.20f, s * 0.86f)
            lineTo(s * 0.21f, s * 0.76f)
            close()
        }
    }
}
