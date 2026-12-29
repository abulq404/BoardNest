package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AvatarFrameStyle
import com.example.ui.theme.BnGold
import com.example.ui.theme.BnSurfaceElevated
import com.example.ui.theme.BnTextPrimary

val FrameSlateSilver = Color(0xFF9BA7B4)

/**
 * Reusable circular avatar supporting either a saved local photo bitmap
 * or 4 minimal geometric monogram presets, plus selectable Avatar Frame Ring styles
 * (Classic Gold, Slate Silver, Seat Color).
 */
@Composable
fun PlayerAvatar(
    displayName: String,
    ringColor: Color,
    avatarBitmap: Bitmap? = null,
    styleIndex: Int = 0,
    frameStyle: AvatarFrameStyle = AvatarFrameStyle.SEAT_COLOR,
    size: Dp = 64.dp,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
) {
    val initial = remember(displayName) {
        displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "P"
    }
    val resolvedBorderColor = when (frameStyle) {
        AvatarFrameStyle.CLASSIC_GOLD -> BnGold
        AvatarFrameStyle.SLATE_SILVER -> FrameSlateSilver
        AvatarFrameStyle.SEAT_COLOR -> ringColor
    }
    val fontSize = (size.value * 0.40f).sp

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(BnSurfaceElevated)
            .border(
                width = (size.value * 0.048f).coerceIn(1.5f, 3f).dp,
                color = resolvedBorderColor,
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (avatarBitmap != null) {
            Image(
                bitmap = avatarBitmap.asImageBitmap(),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            val preset = styleIndex.mod(4)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val side = this.size.minDimension
                val center = Offset(side / 2f, side / 2f)
                when (preset) {
                    0 -> {
                        drawCircle(
                            color = ringColor.copy(alpha = 0.22f),
                            radius = side * 0.38f,
                            center = center,
                            style = Stroke(width = side * 0.03f),
                        )
                    }
                    1 -> {
                        drawCircle(
                            color = ringColor.copy(alpha = 0.28f),
                            radius = side * 0.5f,
                            center = center
                        )
                    }
                    2 -> {
                        val d = side * 0.54f
                        rotate(45f, pivot = center) {
                            drawRect(
                                color = ringColor.copy(alpha = 0.22f),
                                topLeft = Offset(center.x - d / 2f, center.y - d / 2f),
                                size = Size(d, d),
                                style = Stroke(width = side * 0.035f),
                            )
                        }
                    }
                    else -> {
                        drawArc(
                            color = BnGold.copy(alpha = 0.45f),
                            startAngle = -45f,
                            sweepAngle = 90f,
                            useCenter = false,
                            style = Stroke(width = side * 0.045f),
                        )
                        drawArc(
                            color = ringColor.copy(alpha = 0.40f),
                            startAngle = 135f,
                            sweepAngle = 90f,
                            useCenter = false,
                            style = Stroke(width = side * 0.045f),
                        )
                    }
                }
            }
            Text(
                text = initial,
                color = if (preset == 1) BnTextPrimary else ringColor,
                fontSize = fontSize,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
