package com.example.ui.components

import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.BnBackground
import com.example.ui.theme.BnBorder
import com.example.ui.theme.BnGold
import com.example.ui.theme.BnGoldDeep
import com.example.ui.theme.BnIconBackground
import com.example.ui.theme.BnIconDimmed
import com.example.ui.theme.BnIconTileBg
import com.example.ui.theme.BnIconTileSelectedBg
import com.example.ui.theme.BnSettingsBg
import com.example.ui.theme.BnSettingsBorder
import com.example.ui.theme.BnSettingsIconPressed
import com.example.ui.theme.BnSettingsIconResting
import com.example.ui.theme.BnSurface
import com.example.ui.theme.BnTextPrimary
import com.example.ui.theme.BnTextSecondary
import com.example.ui.theme.SeatShapes

val BnCardTopColor = Color(0xFF1C2733)
val BnCardBottomColor = Color(0xFF151E28)
val BnCardGradient: Brush = Brush.verticalGradient(
    colors = listOf(BnCardTopColor, BnCardBottomColor),
)

@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        } catch (_: Throwable) {
            false
        }
    }
}

fun Modifier.pressScale(
    interactionSource: MutableInteractionSource,
    reducedMotion: Boolean = false,
    pressedScale: Float = 0.97f,
): Modifier = composed {
    if (reducedMotion) return@composed this
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessHigh,
        ),
        label = "press_scale",
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

fun Modifier.cardTopHighlight(cornerRadiusDp: Dp = 16.dp): Modifier = this.drawWithContent {
    drawContent()
    val strokePx = 0.75.dp.toPx()
    val inset = cornerRadiusDp.toPx() * 0.55f
    drawLine(
        color = Color.White.copy(alpha = 0.06f),
        start = Offset(inset, strokePx),
        end = Offset(size.width - inset, strokePx),
        strokeWidth = strokePx,
    )
}

/**
 * Custom vector BoardNest emblem matching the attached icon:
 * dark emerald rounded square containing a 45° rotated rounded gold diamond with 5 pips.
 */
@Composable
fun BoardNestLogo(
    size: Dp = 84.dp,
    modifier: Modifier = Modifier,
) {
    val description = stringResource(R.string.app_name)
    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = description },
    ) {
        val side = this.size.minDimension
        drawRoundRect(
            color = BnIconBackground,
            topLeft = Offset.Zero,
            size = Size(side, side),
            cornerRadius = CornerRadius(side * 0.22f, side * 0.22f),
        )
        val diamondSide = side * 0.50f
        val center = Offset(side / 2f, side / 2f)
        rotate(degrees = 45f, pivot = center) {
            drawRoundRect(
                color = BnGoldDeep,
                topLeft = Offset(center.x - diamondSide / 2f, center.y - diamondSide / 2f),
                size = Size(diamondSide, diamondSide),
                cornerRadius = CornerRadius(diamondSide * 0.30f, diamondSide * 0.30f),
            )
        }
        val pipR = side * 0.068f
        val pipOffset = side * 0.185f
        val pips = listOf(
            center,
            Offset(center.x, center.y - pipOffset),
            Offset(center.x, center.y + pipOffset),
            Offset(center.x - pipOffset, center.y),
            Offset(center.x + pipOffset, center.y),
        )
        for (p in pips) {
            drawCircle(color = BnIconBackground, radius = pipR, center = p)
        }
    }
}

@Composable
fun ColorDotBadge(
    color: Color,
    colorIndex: Int = 0,
    showColorBlindMark: Boolean = false,
    size: Dp = 28.dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(8.dp))
            .background(color),
        contentAlignment = Alignment.Center,
    ) {
        if (showColorBlindMark) {
            val shape = SeatShapes.getOrElse(colorIndex.mod(SeatShapes.size)) { "●" }
            Text(
                text = shape,
                color = BnBackground,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
fun ScreenHeader(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.back),
                    tint = BnTextPrimary,
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
        }
        if (leading != null) {
            leading()
            Spacer(modifier = Modifier.width(10.dp))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = BnTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null) {
            trailing()
        }
    }
}

/**
 * Shared dark monochrome Settings gear button used in every section heading
 * and slim active game top bar (#141D26 circle, #26323E border, #6E7B88 resting / #9BA7B4 pressed,
 * strict 48dp minimum touch target, zero gold/chromatic tint).
 */
@Composable
fun SettingsGearButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    visualSize: Dp = 44.dp,
    iconSize: Dp = 20.dp,
    tag: String = "settings_icon_button",
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val settingsLabel = stringResource(R.string.settings)

    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(
                enabled = true,
                interactionSource = interactionSource,
                indication = ripple(
                    bounded = true,
                    radius = 24.dp,
                    color = BnSettingsIconPressed.copy(alpha = 0.35f),
                ),
                role = Role.Button,
                onClickLabel = settingsLabel,
                onClick = onClick,
            )
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(visualSize)
                .clip(CircleShape)
                .background(BnSettingsBg)
                .border(1.dp, BnSettingsBorder, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Settings,
                contentDescription = settingsLabel,
                tint = if (pressed) BnSettingsIconPressed else BnSettingsIconResting,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

@Composable
fun GoldPrimaryButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val reducedMotion = rememberReducedMotion()
    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = BnGold,
            contentColor = BnBackground,
            disabledContainerColor = BnBorder,
            disabledContentColor = BnTextSecondary,
        ),
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
            .pressScale(interactionSource, reducedMotion),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun GoldOutlinedButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val reducedMotion = rememberReducedMotion()
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.2.dp, if (enabled) BnGold.copy(alpha = 0.72f) else BnBorder),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = Color.Transparent,
            contentColor = BnTextPrimary,
            disabledContentColor = BnTextSecondary,
        ),
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
            .pressScale(interactionSource, reducedMotion),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Cohesive BoardNest dark icon tile matching Home game artwork tiles.
 * Used across Mode, Difficulty, Settings, and setup option rows.
 */
@Composable
fun OptionIconTile(
    icon: ImageVector,
    selected: Boolean,
    modifier: Modifier = Modifier,
    locked: Boolean = false,
    size: Dp = 42.dp,
    iconSize: Dp = 21.dp,
) {
    val tileBg by animateColorAsState(
        targetValue = if (selected && !locked) BnIconTileSelectedBg else BnIconTileBg,
        label = "option_tile_bg",
    )
    val tileBorder by animateColorAsState(
        targetValue = if (selected && !locked) BnGold.copy(alpha = 0.40f) else BnBorder,
        label = "option_tile_border",
    )
    val iconTint by animateColorAsState(
        targetValue = when {
            locked -> BnIconDimmed
            selected -> BnGold
            else -> BnTextSecondary
        },
        label = "option_tile_icon_tint",
    )
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(tileBg)
            .border(1.dp, tileBorder, shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
fun BoardNestOptionCard(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailingText: String? = null,
    selected: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val borderColor by animateColorAsState(
        targetValue = if (selected && enabled) BnGold else BnBorder,
        label = "card_border",
    )
    val shape = RoundedCornerShape(16.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val reducedMotion = rememberReducedMotion()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .pressScale(interactionSource, reducedMotion)
            .clip(shape)
            .then(
                if (enabled) Modifier.background(BnCardGradient)
                else Modifier.background(BnSurface.copy(alpha = 0.72f))
            )
            .cardTopHighlight(16.dp)
            .border(if (selected && enabled) 1.5.dp else 1.dp, borderColor, shape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = BnGold.copy(alpha = 0.22f)),
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OptionIconTile(
            icon = icon,
            selected = selected,
            locked = !enabled,
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (enabled) BnTextPrimary else BnTextPrimary.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = BnTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailingText != null) {
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = trailingText,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) BnGold else BnTextSecondary,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun StatBadgeCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(BnSurface)
            .border(1.dp, BnBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
            ),
            color = BnGold,
            maxLines = 1,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = BnTextSecondary,
            maxLines = 1,
        )
    }
}
