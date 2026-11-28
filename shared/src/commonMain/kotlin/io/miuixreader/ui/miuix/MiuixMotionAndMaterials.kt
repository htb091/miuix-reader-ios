package io.miuixreader.ui.miuix

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurDefaults
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.textureBlur
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Nonlinear HyperOS / Folme-inspired motion tokens for fluid iOS 16 60fps transitions.
 */
object HyperOsMotion {
    val EaseOutQuint = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)
    val PageSettleEasing = CubicBezierEasing(0.18f, 0.92f, 0.24f, 1.0f)

    fun <T> softSpring() = spring<T>(
        dampingRatio = 0.82f,
        stiffness = 390f,
    )

    fun <T> snappySpring() = spring<T>(
        dampingRatio = 0.80f,
        stiffness = 540f,
    )
}

/**
 * Interactive nonlinear spring press-scale (HyperOS card & button feel).
 */
fun Modifier.hyperOsPressScale(
    pressedScale: Float = 0.962f,
    onClick: () -> Unit,
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = HyperOsMotion.snappySpring(),
        label = "hyperOsPressScale",
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick,
        )
}

/**
 * Artifact-free, 60fps Miuix Soft-Glow Glass Surface:
 * - When `backdrop != null && blurEnabled`, applies single-pass `textureBlur` (radius <= 16dp)
 *   over an OPAQUE-backed `LayerBackdrop` so zero alpha-bleed color blocks ever appear over CJK text.
 * - When `backdrop == null` (e.g., Reader HUD so page turning stays 60fps with zero offscreen copy),
 *   uses a rich HyperOS multi-layer translucent soft-glow surface with specular rim & ambient shadow.
 */
@Composable
fun Modifier.miuixSoftGlowSurface(
    backdrop: LayerBackdrop?,
    shape: Shape = RoundedCornerShape(20.dp),
    isDark: Boolean = MiuixTheme.colorScheme.background.red < 0.3f,
    tintColor: Color = MiuixTheme.colorScheme.surface,
    blurRadius: Float = 16f,
    blurEnabled: Boolean = true,
    elevation: Dp = 10.dp,
): Modifier {
    val useRealBlur = backdrop != null && blurEnabled
    val tintAlpha = if (useRealBlur) {
        if (isDark) 0.72f else 0.78f
    } else {
        if (isDark) 0.90f else 0.93f
    }
    val blurColors = BlurDefaults.blurColors(
        blendColors = listOf(BlendColorEntry(tintColor.copy(alpha = tintAlpha))),
        saturation = 1.12f,
    )
    val specularBrush = Brush.verticalGradient(
        colors = if (isDark) {
            listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.05f))
        } else {
            listOf(Color.White.copy(alpha = 0.90f), Color.Black.copy(alpha = 0.06f))
        },
    )
    val shadowColor = if (isDark) {
        Color.Black.copy(alpha = 0.42f)
    } else {
        Color.Black.copy(alpha = 0.12f)
    }

    return this
        .shadow(
            elevation = elevation,
            shape = shape,
            ambientColor = shadowColor,
            spotColor = shadowColor,
        )
        .clip(shape)
        .then(
            if (useRealBlur) {
                Modifier.textureBlur(
                    backdrop = backdrop!!,
                    shape = shape,
                    blurRadius = blurRadius,
                    colors = blurColors,
                )
            } else {
                Modifier.background(
                    Brush.verticalGradient(
                        listOf(
                            tintColor.copy(alpha = (tintAlpha + 0.04f).coerceAtMost(0.98f)),
                            tintColor.copy(alpha = tintAlpha),
                        ),
                    ),
                )
            },
        )
        .border(width = 0.75.dp, brush = specularBrush, shape = shape)
}

/**
 * Continuous Morphing HyperOS Top Bar (`collapseFraction` in `0f..1f`):
 * - Single unbroken title text smoothly shrinks AND glides from left-aligned large title (28sp)
 *   to center-aligned compact title (~18sp) using GPU-only `graphicsLayer` transforms (zero relayout!).
 * - Background renders an artifact-free gradient-masked frosted blur over an opaque `LayerBackdrop`.
 */
@Composable
fun MiuixMorphingTopBar(
    title: String,
    subtitle: String = "",
    collapseFraction: Float,
    backdrop: LayerBackdrop?,
    blurEnabled: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val fraction = collapseFraction.coerceIn(0f, 1f)
    val surface = MiuixTheme.colorScheme.surface
    val density = LocalDensity.current

    val compactBarHeight = 48.dp
    val expandedExtraHeight = if (subtitle.isNotBlank()) 52.dp else 40.dp
    val currentBodyHeight = lerp(
        start = compactBarHeight.value + expandedExtraHeight.value,
        stop = compactBarHeight.value,
        fraction = fraction,
    ).dp

    val blurColors = BlurDefaults.blurColors(
        blendColors = listOf(BlendColorEntry(surface.copy(alpha = 0.72f))),
        saturation = 1.10f,
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(Unit) { detectTapGestures {} },
    ) {
        // Artifact-free top bar progressive frosted gradient backdrop (fades out smoothly at bottom edge)
        val backdropAlpha = lerp(0.86f, 1f, fraction)
        Box(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer {
                    compositingStrategy = CompositingStrategy.Offscreen
                    alpha = backdropAlpha
                }
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Black,
                                0.78f to Color.Black,
                                1.0f to Color.Transparent,
                            ),
                        ),
                        blendMode = BlendMode.DstIn,
                    )
                },
        ) {
            if (backdrop != null && blurEnabled) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .textureBlur(
                            backdrop = backdrop,
                            shape = RectangleShape,
                            blurRadius = 15f,
                            colors = blurColors,
                        ),
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    surface.copy(alpha = 0.96f),
                                    surface.copy(alpha = 0.90f),
                                ),
                            ),
                        ),
                )
            }
        }

        // Foreground layout padded cleanly below iOS status bar
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .height(currentBodyHeight),
        ) {
            val barWidthPx = with(density) { maxWidth.toPx() }
            val compactHeightPx = with(density) { compactBarHeight.toPx() }
            val startX = with(density) { 16.dp.toPx() }
            val startY = with(density) { 44.dp.toPx() }

            var titleWidthPx by remember { mutableIntStateOf(0) }
            var titleHeightPx by remember { mutableIntStateOf(0) }

            val targetScale = 0.64f
            val scale = lerp(1.0f, targetScale, fraction)
            val scaledW = titleWidthPx * scale
            val scaledH = titleHeightPx * scale
            val centeredX = ((barWidthPx - scaledW) / 2f).coerceAtLeast(startX)
            val centeredY = ((compactHeightPx - scaledH) / 2f).coerceAtLeast(0f)

            val tx = lerp(startX, centeredX, fraction)
            val ty = lerp(startY, centeredY, fraction)

            // Single continuously morphing title (left large -> center small, GPU-only transform)
            Text(
                text = title,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                color = MiuixTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .onSizeChanged {
                        if (titleWidthPx == 0 || it.width != titleWidthPx) {
                            titleWidthPx = it.width
                            titleHeightPx = it.height
                        }
                    }
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0f, 0f)
                        translationX = tx
                        translationY = ty
                        scaleX = scale
                        scaleY = scale
                    },
            )

            // Subtitle smoothly glides & fades out during the first half of collapse
            if (subtitle.isNotBlank()) {
                val subAlpha = (1f - fraction * 2.2f).coerceIn(0f, 1f)
                if (subAlpha > 0.01f) {
                    val subY = with(density) { 80.dp.toPx() } - with(density) { (fraction * 14f).dp.toPx() }
                    Text(
                        text = subtitle,
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.graphicsLayer {
                            translationX = startX
                            translationY = subY
                            alpha = subAlpha
                        },
                    )
                }
            }

            // Right-aligned actions pinned to compact 48dp top bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .height(compactBarHeight)
                    .padding(end = 12.dp),
                content = actions,
            )
        }
    }
}

/**
 * Floating HyperOS Soft-Glow Capsule Navigation Bar for SE 3 9:16 portrait.
 */
@Composable
fun MiuixFloatingCapsuleBottomBar(
    items: List<Pair<String, String>>,
    selectedIndex: Int,
    backdrop: LayerBackdrop?,
    blurEnabled: Boolean = true,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pillShape = RoundedCornerShape(26.dp)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 24.dp, vertical = 10.dp),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .miuixSoftGlowSurface(
                    backdrop = backdrop,
                    shape = pillShape,
                    blurRadius = 16f,
                    blurEnabled = blurEnabled,
                    elevation = 12.dp,
                )
                .padding(4.dp),
        ) {
            val itemWidth = maxWidth / items.size.coerceAtLeast(1)
            val indicatorOffset by animateDpAsState(
                targetValue = itemWidth * selectedIndex,
                animationSpec = HyperOsMotion.snappySpring(),
                label = "capsuleIndicatorOffset",
            )

            Box(
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(itemWidth)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(22.dp))
                    .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.14f)),
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().fillMaxHeight(),
            ) {
                items.forEachIndexed { index, (label, glyph) ->
                    val selected = index == selectedIndex
                    val scale by animateFloatAsState(
                        targetValue = if (selected) 1.04f else 0.96f,
                        animationSpec = HyperOsMotion.snappySpring(),
                        label = "navItemScale",
                    )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(22.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onSelect(index) },
                            )
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                            },
                    ) {
                        Text(
                            text = glyph,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) {
                                MiuixTheme.colorScheme.primary
                            } else {
                                MiuixTheme.colorScheme.onSurfaceVariantSummary
                            },
                        )
                        Text(
                            text = label,
                            fontSize = 10.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) {
                                MiuixTheme.colorScheme.primary
                            } else {
                                MiuixTheme.colorScheme.onSurfaceVariantSummary
                            },
                        )
                    }
                }
            }
        }
    }
}

/**
 * Miuix-style anchored floating popup list menu with nonlinear scale + fade + soft-glow glass.
 */
@Composable
fun MiuixAnchoredPopupMenu(
    expanded: Boolean,
    items: List<String>,
    selectedIndex: Int,
    backdrop: LayerBackdrop?,
    blurEnabled: Boolean = true,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = expanded,
        enter = fadeIn(tween(180, easing = HyperOsMotion.EaseOutQuint)) +
            scaleIn(
                initialScale = 0.86f,
                transformOrigin = TransformOrigin(1f, 0f),
                animationSpec = HyperOsMotion.snappySpring(),
            ),
        exit = fadeOut(tween(140)) +
            scaleOut(
                targetScale = 0.90f,
                transformOrigin = TransformOrigin(1f, 0f),
                animationSpec = tween(140),
            ),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .width(196.dp)
                .miuixSoftGlowSurface(
                    backdrop = backdrop,
                    shape = RoundedCornerShape(18.dp),
                    blurRadius = 18f,
                    blurEnabled = blurEnabled,
                    elevation = 16.dp,
                )
                .pointerInput(Unit) { detectTapGestures {} }
                .padding(6.dp),
        ) {
            items.forEachIndexed { idx, label ->
                val isSelected = idx == selectedIndex
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (isSelected) MiuixTheme.colorScheme.primary.copy(alpha = 0.14f)
                            else Color.Transparent,
                        )
                        .clickable {
                            onSelect(idx)
                            onDismiss()
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = label,
                        fontSize = 13.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isSelected) {
                            MiuixTheme.colorScheme.primary
                        } else {
                            MiuixTheme.colorScheme.onSurface
                        },
                    )
                    if (isSelected) {
                        Text(
                            text = "✓",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = MiuixTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}
