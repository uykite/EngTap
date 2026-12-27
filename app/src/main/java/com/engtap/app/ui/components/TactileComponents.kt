package com.engtap.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.engtap.app.ui.EngTapTab
import com.engtap.app.ui.theme.EngTapAmber
import com.engtap.app.ui.theme.EngTapOnPrimary
import com.engtap.app.ui.theme.EngTapOutlineDark
import com.engtap.app.ui.theme.EngTapPrimary
import com.engtap.app.ui.theme.EngTapSecondary
import com.engtap.app.ui.theme.EngTapSurfaceDark
import com.engtap.app.ui.theme.EngTapTertiary

/**
 * Safely parses a hex color string (e.g. "#3B82F6") with fallback so custom categories never crash UI.
 */
fun parseCategoryColor(hex: String, fallback: Color = EngTapPrimary): Color {
    return runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(fallback)
}

/**
 * Darkens a color by [factor] (0..1) for Duolingo-style 3D bottom lips.
 */
fun Color.darken(factor: Float = 0.62f): Color = Color(
    red = (red * factor).coerceIn(0f, 1f),
    green = (green * factor).coerceIn(0f, 1f),
    blue = (blue * factor).coerceIn(0f, 1f),
    alpha = alpha
)

/**
 * Duolingo-style tactile 3D button with a darker bottom shadow lip, spring press depression,
 * and Pixel haptic feedback.
 */
@Composable
fun TactileButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = EngTapPrimary,
    lipColor: Color = containerColor.darken(0.58f),
    contentColor: Color = EngTapOnPrimary,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true,
    lipHeight: Dp = 4.dp,
    cornerRadius: Dp = 16.dp,
    height: Dp = 50.dp
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val effectiveOffset by animateDpAsState(
        targetValue = if (pressed && enabled) lipHeight else 0.dp,
        animationSpec = spring(stiffness = Spring.StiffnessHigh),
        label = "tactile_btn_offset"
    )

    val actualContainer = if (enabled) containerColor else Color(0xFF28313D)
    val actualLip = if (enabled) lipColor else Color(0xFF1A2029)
    val actualContent = if (enabled) contentColor else Color(0xFF64748B)
    val shape = RoundedCornerShape(cornerRadius)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(height + lipHeight)
            .drawBehind {
                val lipPx = lipHeight.toPx()
                val offsetPx = effectiveOffset.toPx()
                val radiusPx = cornerRadius.toPx()
                val faceHeight = (size.height - lipPx).coerceAtLeast(0f)
                val cr = CornerRadius(radiusPx, radiusPx)
                // Bottom 3D lip
                drawRoundRect(
                    color = actualLip,
                    topLeft = Offset(0f, lipPx),
                    size = Size(size.width, faceHeight),
                    cornerRadius = cr
                )
                // Top pressable face
                drawRoundRect(
                    color = actualContainer,
                    topLeft = Offset(0f, offsetPx),
                    size = Size(size.width, faceHeight),
                    cornerRadius = cr
                )
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(bottom = lipHeight)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .offset(y = effectiveOffset)
                .padding(horizontal = 16.dp)
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = actualContent,
                    modifier = Modifier.size(19.dp)
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = text,
                color = actualContent,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.3.sp,
                maxLines = 1
            )
        }
    }
}

/**
 * Tactile 3D rounded card with subtle bottom shadow lip and crisp border.
 */
@Composable
fun TactileCard(
    modifier: Modifier = Modifier,
    containerColor: Color = EngTapSurfaceDark,
    lipColor: Color = Color(0xFF0A0E13),
    borderColor: Color = EngTapOutlineDark,
    cornerRadius: Dp = 20.dp,
    lipHeight: Dp = 3.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val offset by animateDpAsState(
        targetValue = if (pressed && onClick != null) lipHeight else 0.dp,
        animationSpec = spring(stiffness = Spring.StiffnessHigh),
        label = "tactile_card_offset"
    )
    val shape = RoundedCornerShape(cornerRadius)

    Box(
        modifier = modifier
            .drawBehind {
                val lipPx = lipHeight.toPx()
                val radiusPx = cornerRadius.toPx()
                val faceHeight = (size.height - lipPx).coerceAtLeast(0f)
                drawRoundRect(
                    color = lipColor,
                    topLeft = Offset(0f, lipPx),
                    size = Size(size.width, faceHeight),
                    cornerRadius = CornerRadius(radiusPx, radiusPx)
                )
            }
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null
                    ) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onClick()
                    }
                } else Modifier
            )
            .padding(bottom = lipHeight)
    ) {
        // Main card face
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .offset(y = offset)
                .clip(shape)
                .background(containerColor)
                .border(BorderStroke(1.dp, borderColor), shape),
            content = content
        )
    }
}

/**
 * Circular 3D lesson node for the Duolingo-style Learning Path snake.
 */
@Composable
fun TactileCircleNode(
    color: Color,
    isActive: Boolean,
    isLocked: Boolean,
    progress: Float = 0f,
    size: Dp = 74.dp,
    onClick: () -> Unit,
    content: @Composable BoxScope.() -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val lipHeight = 6.dp
    val pressOffset by animateDpAsState(
        targetValue = if (pressed && !isLocked) lipHeight else 0.dp,
        animationSpec = spring(stiffness = Spring.StiffnessHigh),
        label = "node_press"
    )

    val infinite = rememberInfiniteTransition(label = "node_pulse")
    val pulseScale by infinite.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "node_pulse_scale"
    )

    val faceColor = if (isLocked) Color(0xFF1F2732) else color
    val lipColor = if (isLocked) Color(0xFF12171E) else color.darken(0.55f)

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size + 24.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = !isLocked
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
    ) {
        // Active pulsing halo + progress arc
        if (isActive || progress > 0f) {
            Canvas(modifier = Modifier.size((size + 18.dp) * if (isActive) pulseScale else 1f)) {
                val strokeWidth = 5.dp.toPx()
                drawCircle(
                    color = color.copy(alpha = 0.22f),
                    style = Stroke(width = strokeWidth)
                )
                if (progress > 0f) {
                    drawArc(
                        color = color,
                        startAngle = -90f,
                        sweepAngle = 360f * progress.coerceIn(0f, 1f),
                        useCenter = false,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                }
            }
        }

        // 3D Circle Node
        Box(
            modifier = Modifier.size(width = size, height = size + lipHeight),
            contentAlignment = Alignment.TopCenter
        ) {
            Box(
                modifier = Modifier
                    .size(size)
                    .align(Alignment.BottomCenter)
                    .clip(CircleShape)
                    .background(lipColor)
            )
            Box(
                modifier = Modifier
                    .size(size)
                    .offset(y = pressOffset)
                    .clip(CircleShape)
                    .background(faceColor)
                    .border(
                        width = if (isActive) 2.5.dp else 1.5.dp,
                        color = if (isLocked) Color(0xFF2E3846) else Color.White.copy(alpha = 0.28f),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center,
                content = content
            )
        }
    }
}

/**
 * 4-segment mastery progress bar for vocabulary cards (0 = New, 4 = Mastered).
 */
@Composable
fun MasteryBar(
    masteryLevel: Int,
    activeColor: Color = EngTapPrimary,
    modifier: Modifier = Modifier
) {
    val clamped = masteryLevel.coerceIn(0, 4)
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 1..4) {
            val filled = i <= clamped
            Box(
                modifier = Modifier
                    .width(12.dp)
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(
                        if (filled) activeColor else Color(0xFF26303D)
                    )
            )
        }
    }
}

/**
 * Floating pill Bottom Navigation Bar with per-tab accent colors and haptic feedback.
 */
@Composable
fun EngTapBottomBar(
    currentRoute: String?,
    onSelectTab: (EngTapTab) -> Unit
) {
    val haptic = LocalHapticFeedback.current

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        androidx.compose.material3.Surface(
            shape = RoundedCornerShape(26.dp),
            color = Color(0xF0131922),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
            shadowElevation = 12.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                EngTapTab.entries.forEach { tab ->
                    val selected = currentRoute == tab.route
                    val accent = when (tab) {
                        EngTapTab.PRACTICE -> EngTapPrimary
                        EngTapTab.DICTIONARY -> EngTapSecondary
                        EngTapTab.TEACHER -> EngTapTertiary
                        EngTapTab.SETTINGS -> EngTapAmber
                    }
                    val bgColor by animateColorAsState(
                        targetValue = if (selected) accent.copy(alpha = 0.16f) else Color.Transparent,
                        animationSpec = tween(160, easing = FastOutSlowInEasing),
                        label = "tab_bg"
                    )
                    val borderColor by animateColorAsState(
                        targetValue = if (selected) accent.copy(alpha = 0.35f) else Color.Transparent,
                        animationSpec = tween(160, easing = FastOutSlowInEasing),
                        label = "tab_border"
                    )
                    val iconTint by animateColorAsState(
                        targetValue = if (selected) accent else Color(0xFF6E7E93),
                        animationSpec = tween(160, easing = FastOutSlowInEasing),
                        label = "tab_tint"
                    )

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(bgColor)
                            .border(1.dp, borderColor, RoundedCornerShape(18.dp))
                            .clickable {
                                if (!selected) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectTab(tab)
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label,
                            tint = iconTint,
                            modifier = Modifier.size(21.dp)
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = tab.label,
                            fontSize = 10.5.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = iconTint,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
