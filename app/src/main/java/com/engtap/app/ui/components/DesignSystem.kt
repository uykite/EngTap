package com.engtap.app.ui.components

import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.engtap.app.ui.theme.EngTapSecondary
import com.engtap.app.ui.theme.EngTapTertiary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Subtle ~1dp hairline border color adapting to dark/light themes.
 */
fun hairlineColor(isDark: Boolean): Color =
    if (isDark) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.08f)

@Composable
fun engTapHairline(): Color {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return hairlineColor(isDark)
}

/**
 * Soft multi-color mesh gradient built from three off-center radial blobs over [baseColor].
 */
fun Modifier.meshGradientSurface(
    colors: List<Color>,
    baseColor: Color = Color(0xFF111A22)
): Modifier = drawBehind {
    drawRect(color = baseColor)
    if (colors.isEmpty()) return@drawBehind
    val c1 = colors.getOrElse(0) { baseColor }
    val c2 = colors.getOrElse(1) { c1 }
    val c3 = colors.getOrElse(2) { c2 }

    val w = size.width
    val h = size.height
    val maxDim = maxOf(w, h)

    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(c1.copy(alpha = 0.42f), Color.Transparent),
            center = Offset(w * 0.12f, h * 0.18f),
            radius = maxDim * 0.72f
        )
    )
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(c2.copy(alpha = 0.34f), Color.Transparent),
            center = Offset(w * 0.90f, h * 0.85f),
            radius = maxDim * 0.68f
        )
    )
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(c3.copy(alpha = 0.28f), Color.Transparent),
            center = Offset(w * 0.58f, h * 0.10f),
            radius = maxDim * 0.58f
        )
    )
}

/**
 * Evenly spaced tiny dot-grid texture for hero cards and empty-state badges.
 */
fun Modifier.dotGridOverlay(
    spacing: Dp = 20.dp,
    dotRadius: Dp = 1.dp,
    color: Color = Color.White.copy(alpha = 0.055f)
): Modifier = drawBehind {
    val step = spacing.toPx()
    val r = dotRadius.toPx()
    if (step <= 0f) return@drawBehind
    var y = step / 2f
    while (y < size.height) {
        var x = step / 2f
        while (x < size.width) {
            drawCircle(color = color, radius = r, center = Offset(x, y))
            x += step
        }
        y += step
    }
}

/**
 * Smooth horizontal edge fade mask for scrollable chip rows so items fade cleanly instead of clipping.
 */
fun Modifier.horizontalEdgeFade(
    listState: LazyListState,
    fadeWidth: Dp = 24.dp
): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val fadePx = fadeWidth.toPx().coerceAtMost(size.width / 2f)
        if (fadePx <= 0f || size.width <= 0f) return@drawWithContent

        val showLeft = listState.canScrollBackward
        val showRight = listState.canScrollForward
        if (!showLeft && !showRight) return@drawWithContent

        val leftStop = (fadePx / size.width).coerceIn(0f, 0.45f)
        val rightStop = (1f - leftStop).coerceIn(0.55f, 1f)

        val brush = Brush.horizontalGradient(
            0f to if (showLeft) Color.Transparent else Color.Black,
            leftStop to Color.Black,
            rightStop to Color.Black,
            1f to if (showRight) Color.Transparent else Color.Black
        )
        drawRect(brush = brush, blendMode = BlendMode.DstIn)
    }

/**
 * Spring-animated segmented control pill switcher.
 */
@Composable
fun <T> EngTapSegmentedControl(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    activeContainerColor: Color = EngTapSecondary,
    activeContentColor: Color = Color(0xFF082F49),
    horizontalPadding: Dp = 10.dp,
    verticalPadding: Dp = 8.dp
) {
    if (options.isEmpty()) return
    val haptic = LocalHapticFeedback.current
    val selectedIndex = options.indexOf(selected).coerceAtLeast(0)
    val animatedIndex by animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = spring(
            dampingRatio = 0.82f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "segmented_control_index"
    )
    val hairline = engTapHairline()
    val containerBg = Color(0xFF141B24)
    val innerPadding = 3.dp

    BoxWithConstraints(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(containerBg)
            .border(1.dp, hairline, RoundedCornerShape(14.dp))
            .padding(innerPadding)
    ) {
        val segmentWidth = maxWidth / options.size
        val density = LocalDensity.current
        val indicatorOffsetPx = with(density) { (segmentWidth * animatedIndex).toPx() }

        Box(
            modifier = Modifier
                .width(segmentWidth)
                .matchParentSize()
                .offset { IntOffset(indicatorOffsetPx.roundToInt(), 0) }
                .clip(RoundedCornerShape(11.dp))
                .background(activeContainerColor)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            options.forEach { option ->
                val isSelected = option == selected
                val textColor by animateColorAsState(
                    targetValue = if (isSelected) activeContentColor else Color(0xFF94A3B8),
                    animationSpec = tween(160, easing = FastOutSlowInEasing),
                    label = "segmented_label_color"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(11.dp))
                        .clickable {
                            if (!isSelected) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(option)
                            }
                        }
                        .padding(horizontal = horizontalPadding, vertical = verticalPadding),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label(option),
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Bold,
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Tappable rounded filter chip with animated fill tint and optional trailing clear icon when selected.
 */
@Composable
fun EngTapFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = EngTapSecondary,
    showClearIcon: Boolean = true
) {
    val haptic = LocalHapticFeedback.current
    val bgColor by animateColorAsState(
        targetValue = if (selected) accent.copy(alpha = 0.22f) else Color(0xFF151C25),
        animationSpec = tween(160, easing = FastOutSlowInEasing),
        label = "filter_chip_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) accent.copy(alpha = 0.58f) else engTapHairline(),
        animationSpec = tween(160, easing = FastOutSlowInEasing),
        label = "filter_chip_border"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) accent else Color(0xFFCBD5E1),
        animationSpec = tween(160, easing = FastOutSlowInEasing),
        label = "filter_chip_text"
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(
                start = 11.dp,
                end = if (selected && showClearIcon) 8.dp else 11.dp,
                top = 7.dp,
                bottom = 7.dp
            )
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (selected && showClearIcon) {
            Spacer(Modifier.width(5.dp))
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Сбросить",
                tint = contentColor,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

/**
 * Non-interactive status or metadata badge visually distinct from tappable chips.
 */
@Composable
fun EngTapBadge(
    text: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.28f)),
        modifier = modifier
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            letterSpacing = 0.2.sp,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

/**
 * Floating dark pill Toast/Snackbar host with crisp hairline border and optional Undo action.
 */
@Composable
fun EngTapToastHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier
) {
    SnackbarHost(
        hostState = hostState,
        modifier = modifier.padding(horizontal = 16.dp, vertical = 8.dp)
    ) { data ->
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF1A222D),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
            shadowElevation = 10.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(
                    start = 16.dp,
                    end = if (data.visuals.actionLabel != null) 8.dp else 16.dp,
                    top = 10.dp,
                    bottom = 10.dp
                )
            ) {
                Text(
                    text = data.visuals.message,
                    color = Color(0xFFF1F5F9),
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                data.visuals.actionLabel?.let { actionLabel ->
                    Spacer(Modifier.width(8.dp))
                    TextButton(onClick = { data.performAction() }) {
                        Text(
                            text = actionLabel,
                            color = EngTapSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }
    }
}

/**
 * Animated horizontal shimmer placeholder block for layout-matched Skeleton states.
 */
@Composable
fun ShimmerBox(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(10.dp)
) {
    val infinite = rememberInfiniteTransition(label = "shimmer")
    val shift by infinite.animateFloat(
        initialValue = -1f,
        targetValue = 2f,
        animationSpec = infiniteRepeatable(
            animation = tween(1150, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_shift"
    )
    val base = Color(0xFF1D2530)
    val highlight = Color(0xFF2B3645)

    Box(
        modifier = modifier
            .clip(shape)
            .drawBehind {
                val width = size.width.coerceAtLeast(1f)
                val startX = shift * width
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(base, highlight, base),
                        startX = startX,
                        endX = startX + width
                    )
                )
            }
    )
}

/**
 * Layout-matched skeleton bubble shown while Gemini Nano generates a chat reply.
 */
@Composable
fun AiChatSkeletonBubble(modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF1B1F2A),
        border = BorderStroke(1.dp, EngTapTertiary.copy(alpha = 0.28f)),
        modifier = modifier.widthIn(min = 210.dp, max = 270.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 13.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ShimmerBox(modifier = Modifier.fillMaxWidth(0.85f).height(11.dp))
            ShimmerBox(modifier = Modifier.fillMaxWidth(1f).height(11.dp))
            ShimmerBox(modifier = Modifier.fillMaxWidth(0.58f).height(11.dp))
        }
    }
}

/**
 * Layout-matched skeleton row for loading installed Android apps.
 */
@Composable
fun AppListSkeletonRow(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ShimmerBox(
            modifier = Modifier.size(22.dp),
            shape = RoundedCornerShape(6.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ShimmerBox(modifier = Modifier.fillMaxWidth(0.55f).height(13.dp))
            ShimmerBox(modifier = Modifier.fillMaxWidth(0.78f).height(10.dp))
        }
    }
}

/**
 * Returns true if the user has disabled system animator duration scale (reduced motion).
 */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        }.getOrDefault(false)
    }
}

/**
 * One-time staggered fade + slide-up entrance respecting reduced motion.
 */
fun Modifier.staggeredEntrance(
    index: Int,
    stepDelayMs: Int = 50,
    distanceDp: Dp = 14.dp
): Modifier = composed {
    val reducedMotion = rememberReducedMotion()
    val density = LocalDensity.current
    val initialOffset = with(density) { distanceDp.toPx() }
    val alpha = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val offsetY = remember { Animatable(if (reducedMotion) 0f else initialOffset) }

    LaunchedEffect(Unit) {
        if (reducedMotion) {
            alpha.snapTo(1f)
            offsetY.snapTo(0f)
            return@LaunchedEffect
        }
        val waitMs = (index.coerceIn(0, 8) * stepDelayMs).toLong()
        if (waitMs > 0L) delay(waitMs)
        launch {
            alpha.animateTo(1f, animationSpec = tween(220, easing = FastOutSlowInEasing))
        }
        launch {
            offsetY.animateTo(0f, animationSpec = tween(220, easing = FastOutSlowInEasing))
        }
    }

    graphicsLayer {
        this.alpha = alpha.value
        this.translationY = offsetY.value
    }
}
