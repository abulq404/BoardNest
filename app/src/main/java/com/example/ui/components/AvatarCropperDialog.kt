package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.AvatarCropMath
import com.example.ui.theme.BnBackground
import com.example.ui.theme.BnGold
import com.example.ui.theme.BnTextPrimary
import com.example.ui.theme.BnTextSecondary
import kotlin.math.max
import kotlin.math.min

/**
 * WhatsApp-style full-screen dark circular avatar cropper.
 * Supports pinch-zoom (1f..4f), pan with hard edge clamping (no blank gaps),
 * 3x3 alignment grid while interacting, 90° clockwise rotation, Cancel, and gold Save.
 */
@Composable
fun AvatarCropperDialog(
    sourceBitmap: Bitmap,
    onCancel: () -> Unit,
    onSave: (cropDiameterPx: Float, transform: AvatarCropMath.CropTransform) -> Unit
) {
    var transform by remember(sourceBitmap) { mutableStateOf(AvatarCropMath.CropTransform()) }
    var isDragging by remember { mutableStateOf(false) }
    val density = LocalDensity.current

    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(BnBackground)
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.crop_photo_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = BnTextPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                TextButton(
                    onClick = { transform = AvatarCropMath.rotate90(transform) },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("crop_rotate_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RotateRight,
                        contentDescription = stringResource(R.string.crop_rotate_90),
                        tint = BnGold,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.crop_rotate_90),
                        color = BnGold,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Interactive crop stage
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                val cropDiameterDp = (min(maxWidth.value, maxHeight.value) - 48f).coerceAtLeast(180f).dp
                val cropDiameterPx = with(density) { cropDiameterDp.toPx() }

                val rotated90or270 = (transform.rotationDegrees == 90 || transform.rotationDegrees == 270)
                val effW = if (rotated90or270) sourceBitmap.height.toFloat() else sourceBitmap.width.toFloat()
                val effH = if (rotated90or270) sourceBitmap.width.toFloat() else sourceBitmap.height.toFloat()
                val baseScale = max(cropDiameterPx / effW.coerceAtLeast(1f), cropDiameterPx / effH.coerceAtLeast(1f))
                val imageWidthDp = with(density) { (sourceBitmap.width * baseScale).toDp() }
                val imageHeightDp = with(density) { (sourceBitmap.height * baseScale).toDp() }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(effW, effH, cropDiameterPx) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                isDragging = true
                                val nextZoom = AvatarCropMath.clampZoom(transform.zoom * zoom)
                                transform = AvatarCropMath.clampTransform(
                                    transform = transform.copy(
                                        zoom = nextZoom,
                                        offsetX = transform.offsetX + pan.x,
                                        offsetY = transform.offsetY + pan.y
                                    ),
                                    imageWidth = effW,
                                    imageHeight = effH,
                                    cropDiameterPx = cropDiameterPx
                                )
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = sourceBitmap.asImageBitmap(),
                        contentDescription = stringResource(R.string.crop_photo_title),
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier
                            .size(imageWidthDp, imageHeightDp)
                            .graphicsLayer {
                                scaleX = transform.zoom
                                scaleY = transform.zoom
                                translationX = transform.offsetX
                                translationY = transform.offsetY
                                rotationZ = transform.rotationDegrees.toFloat()
                            }
                    )

                    // Dark scrim with transparent circular cutout
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val r = cropDiameterPx / 2f
                        val circlePath = Path().apply {
                            addOval(Rect(center.x - r, center.y - r, center.x + r, center.y + r))
                        }
                        clipPath(circlePath, clipOp = ClipOp.Difference) {
                            drawRect(color = BnBackground.copy(alpha = 0.72f))
                        }
                        drawCircle(
                            color = BnGold.copy(alpha = 0.85f),
                            radius = r,
                            center = center,
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }

                    // 3x3 guide grid while pinching/panning
                    androidx.compose.animation.AnimatedVisibility(visible = isDragging, enter = fadeIn(), exit = fadeOut()) {
                        Canvas(modifier = Modifier.size(cropDiameterDp)) {
                            val thirdW = size.width / 3f
                            val thirdH = size.height / 3f
                            val lineColor = Color.White.copy(alpha = 0.28f)
                            drawLine(lineColor, Offset(thirdW, 0f), Offset(thirdW, size.height), strokeWidth = 1.dp.toPx())
                            drawLine(lineColor, Offset(thirdW * 2f, 0f), Offset(thirdW * 2f, size.height), strokeWidth = 1.dp.toPx())
                            drawLine(lineColor, Offset(0f, thirdH), Offset(size.width, thirdH), strokeWidth = 1.dp.toPx())
                            drawLine(lineColor, Offset(0f, thirdH * 2f), Offset(size.width, thirdH * 2f), strokeWidth = 1.dp.toPx())
                        }
                    }
                }

                // Bottom actions bar anchored cleanly below stage
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = stringResource(R.string.crop_photo_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = BnTextSecondary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = onCancel,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("crop_cancel_button")
                        ) {
                            Text(
                                text = stringResource(R.string.cancel),
                                color = BnTextPrimary
                            )
                        }
                        Button(
                            onClick = { onSave(cropDiameterPx, transform) },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BnGold,
                                contentColor = BnBackground
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("crop_save_button")
                        ) {
                            Text(
                                text = stringResource(R.string.save),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}
