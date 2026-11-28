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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TopAppBar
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
    /** Decelerating nonlinear curve: quick impulse, silky long settle. */
    val EaseOutQuint = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)

    /** Physical book-page settle deceleration curve. */
    val PageSettleEasing = CubicBezierEasing(0.18f, 0.92f, 0.24f, 1.0f)

    /** Soft HyperOS spring for sheets, tabs, and floating capsules. */
    fun <T> softSpring() = spring<T>(
        dampingRatio = 0.80f,
        stiffness = 380f,
    )

    /** Snappy tactile spring for press bounce and pill indicators. */
    fun <T> snappySpring() = spring<T>(
        dampingRatio = 0.78f,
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
 * Miuix 柔光材质 (Soft-Glow Frosted Glass):
 * Combines real Miuix 0.9.4 `textureBlur` backdrop sampling + gentle ambient shadow
 * + a subtle top-lit 0.75dp specular highlight rim inspired by HyperOS & legado-with-MD3.
 */
@Composable
fun Modifier.miuixSoftGlowSurface(
    backdrop: LayerBackdrop?,
    shape: Shape = RoundedCornerShape(20.dp),
    isDark: Boolean = MiuixTheme.colorScheme.background.red < 0.3f,
    tintColor: Color = MiuixTheme.colorScheme.surface,
    blurRadius: Float = 24f,
    blurEnabled: Boolean = true,
    elevation: Dp = 10.dp,
): Modifier {
    val tintAlpha = if (backdrop != null && blurEnabled) {
        if (isDark) 0.66f else 0.72f
    } else {
        if (isDark) 0.94f else 0.96f
    }
    val blurColors = BlurDefaults.blurColors(
        blendColors = listOf(BlendColorEntry(tintColor.copy(alpha = tintAlpha))),
        brightness = if (isDark) 0.03f else 0.02f,
        saturation = 1.18f,
    )
    val specularBrush = Brush.verticalGradient(
        colors = if (isDark) {
            listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.05f))
        } else {
            listOf(Color.White.copy(alpha = 0.85f), Color.Black.copy(alpha = 0.06f))
        },
    )
    val shadowColor = if (isDark) {
        Color.Black.copy(alpha = 0.45f)
    } else {
        Color.Black.copy(alpha = 0.14f)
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
            if (backdrop != null && blurEnabled) {
                Modifier.textureBlur(
                    backdrop = backdrop,
                    shape = shape,
                    blurRadius = blurRadius,
                    colors = blurColors,
                )
            } else {
                Modifier.background(tintColor.copy(alpha = tintAlpha))
            },
        )
        .border(width = 0.75.dp, brush = specularBrush, shape = shape)
}

/**
 * Miuix 顶栏模糊渐变 (Progressive Blur Gradient Top Bar):
 * Directly mirrors `HapeLee/legado-with-MD3` `MiuixBarEffects.kt` using Miuix 0.9.4
 * `progressiveTextureBlur(gradient = ProgressiveBlur.Top.copy(curve = 2.2f))` + collapsible `TopAppBar`.
 */
@Composable
fun MiuixProgressiveTopBar(
    title: String,
    subtitle: String = "",
    backdrop: LayerBackdrop?,
    scrollBehavior: ScrollBehavior? = null,
    blurEnabled: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
    bottomContent: @Composable () -> Unit = {},
) {
    val surface = MiuixTheme.colorScheme.surface
    val blurColors = BlurDefaults.blurColors(
        blendColors = listOf(BlendColorEntry(surface.copy(alpha = 0.58f))),
        saturation = 1.12f,
    )

    Box(modifier = Modifier.fillMaxWidth()) {
        if (backdrop != null && blurEnabled) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        val scrollAlpha = scrollBehavior?.state?.let { state ->
                            (-state.contentOffset / 36.dp.toPx()).coerceIn(0.18f, 1f)
                        } ?: 0.92f
                        alpha = scrollAlpha
                    }
                    .progressiveTextureBlur(
                        backdrop = backdrop,
                        shape = RectangleShape,
                        blurRadius = 24f,
                        gradient = ProgressiveBlur.Top.copy(curve = 2.2f),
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
                                surface.copy(alpha = 0.84f),
                                Color.Transparent,
                            ),
                        ),
                    ),
            )
        }

        TopAppBar(
            title = title,
            subtitle = subtitle,
            color = Color.Transparent,
            scrollBehavior = scrollBehavior,
            actions = actions,
            bottomContent = bottomContent,
        )
    }
}

/**
 * Floating HyperOS Soft-Glow Capsule Navigation Bar for SE 3 9:16 portrait.
 * Features a spring-driven sliding highlight pill over live blurred content.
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
                    blurRadius = 26f,
                    blurEnabled = blurEnabled,
                    elevation = 14.dp,
                )
                .padding(4.dp),
        ) {
            val itemWidth = maxWidth / items.size.coerceAtLeast(1)
            val indicatorOffset by animateDpAsState(
                targetValue = itemWidth * selectedIndex,
                animationSpec = HyperOsMotion.snappySpring(),
                label = "capsuleIndicatorOffset",
            )

            // Sliding HyperOS highlight capsule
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
                    blurRadius = 26f,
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
