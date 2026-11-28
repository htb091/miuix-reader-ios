package io.miuixreader.ui.miuix

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import io.miuixreader.platform.PlatformBridge
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurDefaults
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.ProgressiveBlur
import top.yukonga.miuix.kmp.blur.progressiveTextureBlur
import top.yukonga.miuix.kmp.blur.textureBlur
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Nonlinear HyperOS / Folme-inspired motion tokens for fluid iOS 16 60fps transitions.
 */
object HyperOsMotion {
    val EaseOutQuint = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)
    val PageSettleEasing = CubicBezierEasing(0.18f, 0.92f, 0.24f, 1.0f)
    val MorphArcX = CubicBezierEasing(0.42f, 0.0f, 0.20f, 1.0f)
    val MorphArcY = CubicBezierEasing(0.14f, 0.88f, 0.34f, 1.0f)

    fun <T> softSpring() = spring<T>(
        dampingRatio = 0.84f,
        stiffness = 360f,
    )

    fun <T> snappySpring() = spring<T>(
        dampingRatio = 0.80f,
        stiffness = 520f,
    )
}

/**
 * Interactive nonlinear spring press-scale (HyperOS card & button feel).
 */
fun Modifier.hyperOsPressScale(
    pressedScale: Float = 0.962f,
    hapticOnTap: Boolean = false,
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
            onClick = {
                if (hapticOnTap) PlatformBridge.hapticLight()
                onClick()
            },
        )
}

/**
 * Miuix Soft-Glow Glass Surface:
 * - Over an opaque-backed `LayerBackdrop`, renders real Metal `textureBlur` with crisp top-edge specular rim.
 * - When `backdrop == null` (Reader HUD), uses high-craft multi-stop translucent soft-glow with zero offscreen cost.
 */
@Composable
fun Modifier.miuixSoftGlowSurface(
    backdrop: LayerBackdrop?,
    shape: Shape = RoundedCornerShape(20.dp),
    isDark: Boolean = MiuixTheme.colorScheme.background.red < 0.3f,
    tintColor: Color = MiuixTheme.colorScheme.surface,
    blurRadius: Float = 18f,
    blurEnabled: Boolean = true,
    elevation: Dp = 10.dp,
): Modifier {
    val useRealBlur = backdrop != null && blurEnabled
    val tintAlpha = if (useRealBlur) {
        if (isDark) 0.56f else 0.62f
    } else {
        if (isDark) 0.88f else 0.92f
    }
    val blurColors = BlurDefaults.blurColors(
        blendColors = listOf(BlendColorEntry(tintColor.copy(alpha = tintAlpha))),
        saturation = 1.15f,
    )
    val specularBrush = Brush.verticalGradient(
        colors = if (isDark) {
            listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.05f))
        } else {
            listOf(Color.White.copy(alpha = 0.92f), Color.Black.copy(alpha = 0.06f))
        },
    )
    val shadowColor = if (isDark) {
        Color.Black.copy(alpha = 0.44f)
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
                            tintColor.copy(alpha = (tintAlpha + 0.05f).coerceAtMost(0.98f)),
                            tintColor.copy(alpha = tintAlpha),
                        ),
                    ),
                )
            },
        )
        .border(width = 0.75.dp, brush = specularBrush, shape = shape)
}

/**
 * Clean HyperOS Segmented Tabs without sticky gray borders between pills.
 * Includes a spring-animated floating active pill + iOS Taptic Engine light haptic feedback.
 */
@Composable
fun MiuixSegmentedTabs(
    tabs: List<String>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = MiuixTheme.colorScheme.background.red < 0.3f
    val trackColor = if (isDark) {
        Color.White.copy(alpha = 0.08f)
    } else {
        Color.Black.copy(alpha = 0.055f)
    }
    val activePillColor = if (isDark) {
        MiuixTheme.colorScheme.surfaceContainer
    } else {
        Color.White
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(trackColor)
            .padding(3.dp),
    ) {
        val count = tabs.size.coerceAtLeast(1)
        val tabWidth = maxWidth / count
        val safeSelected = selectedIndex.coerceIn(0, count - 1)
        val indicatorOffset by animateDpAsState(
            targetValue = tabWidth * safeSelected,
            animationSpec = HyperOsMotion.snappySpring(),
            label = "segmentedPillOffset",
        )

        // Single floating elevated active pill (zero sticky gray outlines between tabs!)
        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .width(tabWidth)
                .fillMaxHeight()
                .shadow(
                    elevation = if (isDark) 2.dp else 3.dp,
                    shape = RoundedCornerShape(10.dp),
                    ambientColor = Color.Black.copy(alpha = 0.14f),
                    spotColor = Color.Black.copy(alpha = 0.14f),
                )
                .clip(RoundedCornerShape(10.dp))
                .background(activePillColor),
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxSize(),
        ) {
            tabs.forEachIndexed { idx, label ->
                val isSelected = idx == safeSelected
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {
                                if (idx != safeSelected) {
                                    PlatformBridge.hapticLight()
                                    onSelected(idx)
                                }
                            },
                        ),
                ) {
                    Text(
                        text = label,
                        fontSize = 13.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isSelected) {
                            MiuixTheme.colorScheme.onSurface
                        } else {
                            MiuixTheme.colorScheme.onSurfaceVariantSummary
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * Curved-Path Morphing HyperOS Top Bar with TRUE Progressive Gaussian Blur:
 * - True `progressiveTextureBlur(ProgressiveBlur.Top)` over an OPAQUE-backed `LayerBackdrop`:
 *   stronger real Gaussian blur toward the top status bar, ramping smoothly down to clear 0dp blur
 *   with low translucent tint (0.24f) so real blur depth shines through without color-block artifacts.
 * - Single unbroken Title glides along a soft curved arc (MorphArcX / MorphArcY) from
 *   left large title (28sp) to centered compact title (~18sp) with zero stutter.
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
    val smoothedFraction by animateFloatAsState(
        targetValue = collapseFraction.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.90f, stiffness = 420f),
        label = "topBarMorphFraction",
    )
    val surface = MiuixTheme.colorScheme.surface
    val density = LocalDensity.current

    val compactBarHeight = 48.dp
    val expandedExtraHeight = if (subtitle.isNotBlank()) 52.dp else 40.dp
    val currentBodyHeight = lerp(
        start = compactBarHeight.value + expandedExtraHeight.value,
        stop = compactBarHeight.value,
        fraction = HyperOsMotion.MorphArcY.transform(smoothedFraction),
    ).dp

    // Low tint alpha lets true progressive Gaussian blur dominate instead of a milky white veil
    val blurColors = BlurDefaults.blurColors(
        blendColors = listOf(BlendColorEntry(surface.copy(alpha = 0.24f))),
        saturation = 1.15f,
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(Unit) { detectTapGestures {} },
    ) {
        // Real Progressive Gaussian Blur (strongest at top status bar -> 0dp clear at bottom edge)
        if (backdrop != null && blurEnabled) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        // Gently intensify blur band as content slides underneath
                        alpha = lerp(0.75f, 1f, smoothedFraction)
                    }
                    .progressiveTextureBlur(
                        backdrop = backdrop,
                        shape = RectangleShape,
                        blurRadius = 24f,
                        gradient = ProgressiveBlur.Top.copy(
                            startFraction = 0.0f,
                            endFraction = 1.0f,
                            curve = 1.85f,
                        ),
                        colors = blurColors,
                    ),
            )
        } else {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                surface.copy(alpha = 0.96f),
                                surface.copy(alpha = 0.88f),
                                Color.Transparent,
                            ),
                        ),
                    ),
            )
        }

        // Foreground content below status bar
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

            val tX = HyperOsMotion.MorphArcX.transform(smoothedFraction)
            val tY = HyperOsMotion.MorphArcY.transform(smoothedFraction)
            val targetScale = 0.64f
            val scale = lerp(1.0f, targetScale, tY)
            val scaledW = titleWidthPx * scale
            val scaledH = titleHeightPx * scale
            val centeredX = ((barWidthPx - scaledW) / 2f).coerceAtLeast(startX)
            val centeredY = ((compactHeightPx - scaledH) / 2f).coerceAtLeast(0f)

            val tx = lerp(startX, centeredX, tX)
            val ty = lerp(startY, centeredY, tY)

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

            if (subtitle.isNotBlank()) {
                val subAlpha = (1f - smoothedFraction * 2.4f).coerceIn(0f, 1f)
                if (subAlpha > 0.01f) {
                    val subY = with(density) { 80.dp.toPx() } - with(density) { (tY * 14f).dp.toPx() }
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

data class CapsuleNavItem(
    val label: String,
    val icon: ImageVector,
)

/**
 * Floating HyperOS Soft-Glow Capsule Navigation Bar with crisp vector icons + Taptic Engine haptics.
 */
@Composable
fun MiuixFloatingCapsuleBottomBar(
    items: List<CapsuleNavItem>,
    selectedIndex: Int,
    backdrop: LayerBackdrop?,
    blurEnabled: Boolean = true,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pillShape = RoundedCornerShape(28.dp)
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
                .height(56.dp)
                .miuixSoftGlowSurface(
                    backdrop = backdrop,
                    shape = pillShape,
                    blurRadius = 18f,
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
                    .clip(RoundedCornerShape(24.dp))
                    .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.14f)),
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxSize(),
            ) {
                items.forEachIndexed { index, item ->
                    val selected = index == selectedIndex
                    val scale by animateFloatAsState(
                        targetValue = if (selected) 1.05f else 0.95f,
                        animationSpec = HyperOsMotion.snappySpring(),
                        label = "navItemScale",
                    )
                    val tint = if (selected) {
                        MiuixTheme.colorScheme.primary
                    } else {
                        MiuixTheme.colorScheme.onSurfaceVariantSummary
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(24.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {
                                    if (index != selectedIndex) {
                                        PlatformBridge.hapticLight()
                                        onSelect(index)
                                    }
                                },
                            )
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                            },
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.label,
                            tint = tint,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = item.label,
                            fontSize = 10.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = tint,
                        )
                    }
                }
            }
        }
    }
}
