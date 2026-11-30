package io.miuixreader.ui.miuix

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.util.lerp
import io.miuixreader.platform.PlatformBridge
import io.miuixreader.ui.icons.MiuixReaderIcons
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.DropdownArrowEndAction
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.PopupPositionProvider
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurDefaults
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.ProgressiveBlur
import top.yukonga.miuix.kmp.blur.highlight.BloomStroke
import top.yukonga.miuix.kmp.blur.highlight.Highlight
import top.yukonga.miuix.kmp.blur.highlight.LightPosition
import top.yukonga.miuix.kmp.blur.highlight.LightSource
import top.yukonga.miuix.kmp.blur.progressiveTextureBlur
import top.yukonga.miuix.kmp.blur.textureBlur
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.MiuixPopupUtils.Companion.PopupLayout
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Global user-tunable Miuix Glass Appearance (applied to bars, buttons, and HUDs; NOT list popups).
 */
@Immutable
data class GlassAppearanceConfig(
    val highlightAngleDeg: Float = 45f, // 45° = Top-Left <-> Bottom-Right Miuix diagonal specular
    val highlightWidthDp: Float = 1.0f,
    val opacity: Float = 0.50f,
    val blurRadiusDp: Float = 24f,
)

val LocalGlassAppearance = compositionLocalOf { GlassAppearanceConfig() }

/**
 * Builds an authentic Miuix 3D `BloomStroke` Highlight with 180°-opposed dual specular peaks
 * (`dualPeak = true`), defaulting to Top-Left <-> Bottom-Right diagonal sweep.
 */
@Composable
fun rememberDiagonalGlassHighlight(
    isDark: Boolean,
    angleDeg: Float = LocalGlassAppearance.current.highlightAngleDeg,
    widthDp: Float = LocalGlassAppearance.current.highlightWidthDp,
    intensityMultiplier: Float = 1.0f,
): Highlight = remember(isDark, angleDeg, widthDp, intensityMultiplier) {
    val rad = angleDeg.toDouble() * PI / 180.0
    // In BloomStroke shader: lightDir = normalize(pos.x - 0.5, pos.y - 0.7, pos.z).
    // At angleDeg = 45°, (-cos(45°), -sin(45°)) points directly toward Top-Left,
    // and dualPeak=true mirrors the specular peak 180° onto Bottom-Right!
    val lx = 0.5f - (cos(rad) * 0.46).toFloat()
    val ly = 0.7f - (sin(rad) * 0.46).toFloat()
    val clampedWidth = widthDp.coerceIn(0.4f, 2.6f)
    val baseIntensity = (if (isDark) 0.82f else 0.62f) * intensityMultiplier
    Highlight(
        width = clampedWidth.dp,
        alpha = 1f,
        style = BloomStroke(
            color = Color.White.copy(alpha = if (isDark) 0.09f else 0.06f),
            innerBlurRadius = (clampedWidth * 2.3f).coerceIn(1.2f, 5.0f).dp,
            primaryLight = LightSource(
                position = LightPosition(lx, ly, -0.38f),
                color = Color.White,
                intensity = baseIntensity,
            ),
            secondaryLight = LightSource(
                position = LightPosition(0.5f, 0.7f, -0.5f),
                color = Color.White,
                intensity = 0f,
            ),
            dualPeak = true,
        ),
    )
}

/**
 * Fallback diagonal linear-gradient rim brush aligned to `angleDeg` when Metal blur is disabled.
 */
private fun diagonalFallbackBorderBrush(
    isDark: Boolean,
    angleDeg: Float,
): Brush {
    val peak = if (isDark) Color.White.copy(alpha = 0.34f) else Color.White.copy(alpha = 0.92f)
    val mid = if (isDark) Color.White.copy(alpha = 0.05f) else Color.Black.copy(alpha = 0.06f)
    val rad = angleDeg.toDouble() * PI / 180.0
    val dx = cos(rad).toFloat()
    val dy = sin(rad).toFloat()
    // Offset-based gradient matching diagonal top-left <-> bottom-right at 45°
    return Brush.linearGradient(
        colorStops = arrayOf(
            0.0f to peak,
            0.48f to mid,
            0.52f to mid,
            1.0f to peak.copy(alpha = peak.alpha * 0.82f),
        ),
        start = Offset(0f, 0f),
        end = Offset(if (dx >= 0f) 420f * dx else 420f, if (dy >= 0f) 420f * dy else 420f),
    )
}

/**
 * Nonlinear HyperOS / Folme-inspired motion tokens for fluid iOS 16 60fps transitions.
 */
object HyperOsMotion {
    val EaseOutQuint = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)
    val PageSettleEasing = CubicBezierEasing(0.18f, 0.92f, 0.24f, 1.0f)

    // Subtle, graceful HyperOS top-bar morph curve
    val MorphArcX = CubicBezierEasing(0.30f, 0.06f, 0.28f, 1.0f)
    val MorphArcY = CubicBezierEasing(0.22f, 0.30f, 0.26f, 1.0f)

    // HyperOS 3 app open curves (tuned for 2x slower ~530ms unhurried, graceful expansion!)
    val HyperOsLaunchPos = CubicBezierEasing(0.26f, 0.74f, 0.34f, 1.0f)
    val HyperOsLaunchWidth = CubicBezierEasing(0.30f, 0.68f, 0.38f, 1.0f)
    val HyperOsLaunchHeight = CubicBezierEasing(0.34f, 0.64f, 0.42f, 1.0f)

    // On close, height contracts faster early on (floating card feel), then decelerates smoothly into slot
    val HyperOsClosePos = CubicBezierEasing(0.20f, 0.86f, 0.25f, 1.0f)
    val HyperOsCloseWidth = CubicBezierEasing(0.22f, 0.84f, 0.28f, 1.0f)
    val HyperOsCloseHeight = CubicBezierEasing(0.14f, 0.90f, 0.22f, 1.0f)

    // Kept for compatibility
    val AppLaunchPosEasing = HyperOsLaunchPos

    fun <T> softSpring() = spring<T>(
        dampingRatio = 0.84f,
        stiffness = 360f,
    )

    fun <T> snappySpring() = spring<T>(
        dampingRatio = 0.80f,
        stiffness = 520f,
    )

    // Subtle Miuix GlassDropdownPopup Folme springs (critically cushioned — zero exaggerated bounce!)
    fun <T> glassPopupSize(entering: Boolean) = spring<T>(
        dampingRatio = 0.92f,
        stiffness = if (entering) 340f else 760f,
    )

    fun <T> glassPopupPosition(entering: Boolean) = spring<T>(
        dampingRatio = 0.93f,
        stiffness = if (entering) 760f else 340f,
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
 * Subtle multi-ring feathered edge gradient shadow halo calibrated to Miuix `GlassShadows.Regular`
 * (delicate depth separation without dark muddy halo or full-screen dimming).
 */
fun Modifier.drawGlassEdgeShadow(
    cornerRadius: Dp = 22.dp,
    spreadRadius: Dp = 26.dp,
    offsetY: Dp = 3.dp,
    isDark: Boolean = false,
    alphaMultiplier: () -> Float = { 1f },
): Modifier = this.drawBehind {
    val mul = alphaMultiplier().coerceIn(0f, 1f)
    if (mul <= 0.01f) return@drawBehind

    val baseRadiusPx = cornerRadius.toPx()
    val maxSpreadPx = spreadRadius.toPx()
    val shiftYPx = offsetY.toPx()
    // Subtle calibrated shadow matching Miuix GlassShadows.Regular (~0.05-0.14 soft ambient)
    val peakAlpha = (if (isDark) 0.16f else 0.09f) * mul
    val steps = 10

    for (i in steps downTo 1) {
        val t = i.toFloat() / steps.toFloat()
        val expand = maxSpreadPx * t
        val falloff = (1f - t) * (1f - t)
        val layerAlpha = (peakAlpha * falloff * 0.30f).coerceIn(0f, 0.08f)
        if (layerAlpha > 0.0015f) {
            drawRoundRect(
                color = Color.Black.copy(alpha = layerAlpha),
                topLeft = Offset(-expand, -expand + shiftYPx * t),
                size = Size(size.width + expand * 2f, size.height + expand * 2f),
                cornerRadius = CornerRadius(baseRadiusPx + expand * 0.6f, baseRadiusPx + expand * 0.6f),
            )
        }
    }
    drawRoundRect(
        color = Color.Black.copy(alpha = (if (isDark) 0.12f else 0.06f) * mul),
        topLeft = Offset(-0.5.dp.toPx(), 0.5.dp.toPx()),
        size = Size(size.width + 1.dp.toPx(), size.height + 1.dp.toPx()),
        cornerRadius = CornerRadius(baseRadiusPx + 0.5.dp.toPx(), baseRadiusPx + 0.5.dp.toPx()),
        style = Stroke(width = 1.dp.toPx()),
    )
}

enum class GlassHighlightSize { SMALL, MIDDLE, BIG }

/**
 * Miuix Soft-Glow Glass Surface:
 * - Follows global `LocalGlassAppearance` (blur radius, opacity, diagonal highlight angle & thickness).
 * - Renders REAL Metal `textureBlur` + Miuix 3D `BloomStroke(dualPeak = true)` Top-Left <-> Bottom-Right highlight.
 */
@Composable
fun Modifier.miuixSoftGlowSurface(
    backdrop: LayerBackdrop?,
    shape: Shape = RoundedCornerShape(20.dp),
    isDark: Boolean = MiuixTheme.colorScheme.background.red < 0.3f,
    tintColor: Color = MiuixTheme.colorScheme.surface,
    blurRadius: Float? = null,
    blurEnabled: Boolean = true,
    elevation: Dp = 10.dp,
    highlightSize: GlassHighlightSize = GlassHighlightSize.MIDDLE,
    tintAlphaOverride: Float? = null,
): Modifier {
    val glassCfg = LocalGlassAppearance.current
    val useRealBlur = backdrop != null && blurEnabled
    val effectiveBlur = (blurRadius ?: glassCfg.blurRadiusDp).coerceIn(4f, 64f)
    val tintAlpha = tintAlphaOverride ?: if (useRealBlur) {
        glassCfg.opacity.coerceIn(0.12f, 0.94f)
    } else {
        (glassCfg.opacity + 0.36f).coerceIn(0.70f, 0.96f)
    }
    val blurColors = BlurDefaults.blurColors(
        blendColors = listOf(BlendColorEntry(tintColor.copy(alpha = tintAlpha))),
        saturation = 1.24f,
    )
    val intensityMul = when (highlightSize) {
        GlassHighlightSize.SMALL -> 1.15f
        GlassHighlightSize.MIDDLE -> 1.0f
        GlassHighlightSize.BIG -> 0.92f
    }
    val glassHighlight = rememberDiagonalGlassHighlight(
        isDark = isDark,
        angleDeg = glassCfg.highlightAngleDeg,
        widthDp = glassCfg.highlightWidthDp,
        intensityMultiplier = intensityMul,
    )
    val shadowColor = if (isDark) {
        Color.Black.copy(alpha = 0.36f)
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
                    blurRadius = effectiveBlur,
                    colors = blurColors,
                    highlight = glassHighlight,
                )
            } else {
                Modifier
                    .background(tintColor.copy(alpha = tintAlpha))
                    .border(
                        width = glassCfg.highlightWidthDp.coerceIn(0.5f, 2.2f).dp,
                        brush = diagonalFallbackBorderBrush(isDark, glassCfg.highlightAngleDeg),
                        shape = shape,
                    )
            },
        )
}

/**
 * High-contrast Miuix Glass Circular Button with real Metal blur + diagonal Top-Left <-> Bottom-Right
 * 3D BloomStroke Highlight rim driven by `LocalGlassAppearance`.
 */
@Composable
fun MiuixGlassHighlightButton(
    icon: ImageVector,
    contentDescription: String,
    backdrop: LayerBackdrop?,
    blurEnabled: Boolean,
    highlighted: Boolean = false,
    size: Dp = 38.dp,
    iconSize: Dp = 18.dp,
    onClick: () -> Unit,
) {
    val glassCfg = LocalGlassAppearance.current
    val isDark = MiuixTheme.colorScheme.background.red < 0.3f
    val primary = MiuixTheme.colorScheme.primary
    val useRealBlur = backdrop != null && blurEnabled

    val tintColor = when {
        highlighted -> primary
        isDark -> Color(0xFF3E424D)
        else -> Color.White
    }
    // Directly follows LocalGlassAppearance opacity, blur radius, highlight angle & highlight width!
    val tintAlpha = when {
        highlighted -> if (useRealBlur) (glassCfg.opacity + 0.28f).coerceIn(0.45f, 0.96f) else 0.96f
        isDark -> if (useRealBlur) (glassCfg.opacity + 0.08f).coerceIn(0.22f, 0.92f) else 0.90f
        else -> if (useRealBlur) (glassCfg.opacity + 0.14f).coerceIn(0.28f, 0.96f) else 0.95f
    }
    val fg = when {
        highlighted -> MiuixTheme.colorScheme.onPrimary
        isDark -> Color(0xFFF8F9FC)
        else -> Color(0xFF111318)
    }
    val blurColors = BlurDefaults.blurColors(
        blendColors = listOf(BlendColorEntry(tintColor.copy(alpha = tintAlpha))),
        saturation = 1.28f,
    )
    val highlight = rememberDiagonalGlassHighlight(
        isDark = isDark || highlighted,
        angleDeg = glassCfg.highlightAngleDeg,
        widthDp = glassCfg.highlightWidthDp,
        intensityMultiplier = if (highlighted) 1.45f else 1.38f,
    )
    val glowColor = when {
        highlighted -> primary.copy(alpha = 0.44f)
        isDark -> Color.Black.copy(alpha = 0.50f)
        else -> Color.Black.copy(alpha = 0.20f)
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .hyperOsPressScale(pressedScale = 0.90f, hapticOnTap = true, onClick = onClick)
            .shadow(
                elevation = if (highlighted) 11.dp else 10.dp,
                shape = CircleShape,
                ambientColor = glowColor,
                spotColor = glowColor,
            )
            .clip(CircleShape)
            .then(
                if (useRealBlur) {
                    Modifier.textureBlur(
                        backdrop = backdrop!!,
                        shape = CircleShape,
                        blurRadius = glassCfg.blurRadiusDp.coerceIn(8f, 48f),
                        colors = blurColors,
                        highlight = highlight,
                    )
                } else {
                    Modifier
                        .background(tintColor.copy(alpha = tintAlpha))
                        .border(
                            width = glassCfg.highlightWidthDp.coerceIn(0.5f, 2.4f).dp,
                            brush = diagonalFallbackBorderBrush(isDark || highlighted, glassCfg.highlightAngleDeg),
                            shape = CircleShape,
                        )
                },
            ),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = fg,
            modifier = Modifier.size(iconSize),
        )
    }
}

/**
 * Authentic Miuix `GlassDropdownPopup` port (matching the reference video frame-by-frame!):
 * - Content-adaptive width (fits widest option + checkmark snugly — ZERO wasted blank space!).
 * - True VERTICAL UNFOLD clip-reveal (`ARC_START_WIDTH = 0.69f`, `ARC_START_RATIO = 0.20f`) with
 *   dual-speed Folme arc springs (`arcBounds` & `arcPosition`).
 * - Exact one-sided exit blur (`snap()` razor-sharp on open; `0dp -> 28dp` soft `BlurEffect` ONLY on close!).
 * - High-opacity (`0.78f` dark / `0.85f` light) deep-blur (`48dp`) frosted glass with subtle `GlassShadows.Regular`
 *   edge halo (independent of global glass opacity/blur sliders) + diagonal Top-Left <-> Bottom-Right highlight!
 */
@Composable
fun MiuixGlassListPopup(
    show: Boolean,
    items: List<String>,
    selectedIndex: Int,
    backdrop: LayerBackdrop?,
    blurEnabled: Boolean = true,
    alignment: PopupPositionProvider.Align = PopupPositionProvider.Align.End,
    renderInRootScaffold: Boolean = true,
    onDismissRequest: () -> Unit,
    onSelect: (Int) -> Unit,
) {
    val visibility = remember { MutableTransitionState(false) }
    LaunchedEffect(show) {
        visibility.targetState = show
    }
    val transition = rememberTransition(visibility, label = "miuixGlassDropdown")
    val sizeProgress by transition.animateFloat(
        transitionSpec = { HyperOsMotion.glassPopupSize(targetState) },
        label = "glassDropdownSize",
    ) { if (it) 1f else 0f }
    val posProgress by transition.animateFloat(
        transitionSpec = { HyperOsMotion.glassPopupPosition(targetState) },
        label = "glassDropdownPos",
    ) { if (it) 1f else 0f }
    // Exact Miuix GlassMotion.arcFade: 50ms linear in, 200ms linear out
    val fadeProgress by transition.animateFloat(
        transitionSpec = { tween(durationMillis = if (targetState) 50 else 200, easing = LinearEasing) },
        label = "glassDropdownFade",
    ) { if (it) 1f else 0f }
    // Exact Miuix GlassMotion.arcBlur: snap() on enter (NO blur on open!), 200ms blur-out ONLY on close!
    val sharpnessProgress by transition.animateFloat(
        transitionSpec = { if (targetState) snap() else tween(durationMillis = 200, easing = LinearEasing) },
        label = "glassDropdownBlur",
    ) { if (it) 1f else 0f }

    val active = show || sizeProgress > 0.003f || fadeProgress > 0.003f
    if (!active) return

    var anchorBounds by remember { mutableStateOf(IntRect.Zero) }
    var hostOrigin by remember { mutableStateOf(Offset.Zero) }

    Spacer(
        modifier = Modifier.onGloballyPositioned { child ->
            child.parentLayoutCoordinates?.let { parent ->
                val pos = parent.positionInWindow()
                anchorBounds = IntRect(
                    left = pos.x.toInt(),
                    top = pos.y.toInt(),
                    right = pos.x.toInt() + parent.size.width,
                    bottom = pos.y.toInt() + parent.size.height,
                )
            }
        },
    )
    if (anchorBounds == IntRect.Zero) return

    val visibleState = remember { mutableStateOf(false) }
    visibleState.value = active

    val isDark = MiuixTheme.colorScheme.background.red < 0.3f
    val glassCfg = LocalGlassAppearance.current
    val useRealBlur = backdrop != null && blurEnabled
    val windowInfo = LocalWindowInfo.current
    val layoutDirection = LocalLayoutDirection.current
    val statusBars = WindowInsets.statusBars
    val navBars = WindowInsets.navigationBars

    // Dedicated high-opacity, strong-blur popup glass (independent of global glass sliders!)
    val popupTintColor = if (isDark) Color(0xFF26272C) else Color(0xFFFCFCFE)
    val popupTintAlpha = if (useRealBlur) {
        if (isDark) 0.78f else 0.85f
    } else {
        if (isDark) 0.95f else 0.97f
    }
    val popupBlurColors = BlurDefaults.blurColors(
        blendColors = listOf(BlendColorEntry(popupTintColor.copy(alpha = popupTintAlpha))),
        saturation = 1.22f,
    )
    val popupHighlight = rememberDiagonalGlassHighlight(
        isDark = isDark,
        angleDeg = glassCfg.highlightAngleDeg,
        widthDp = glassCfg.highlightWidthDp,
        intensityMultiplier = 1.15f,
    )

    PopupLayout(
        visible = visibleState,
        enableWindowDim = false, // Zero full-screen dimming!
        enableBackHandler = false,
        enterTransition = EnterTransition.None,
        exitTransition = ExitTransition.None,
        renderInRootScaffold = renderInRootScaffold,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Outside-tap dismiss layer
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { hostOrigin = it.positionInWindow() }
                    .pointerInput(Unit) {
                        detectTapGestures(onTap = { onDismissRequest() })
                    },
            )

            // Exact Miuix GlassPopupSurface + arcFrame layout:
            // Outer Layout positions the panel container; Inner Layout sizes strictly to animated
            // (panelW, panelH) with .drawGlassEdgeShadow + .clip(animShape) so foreground rows
            // unfold VERTICALLY inside the rounded glass silhouette (never overflowing!).
            val sFrac = sizeProgress.coerceAtLeast(0f)
            val pFrac = posProgress.coerceAtLeast(0f)
            val cornerDp = lerp(6f, 22f, sFrac.coerceIn(0f, 1f)).dp
            val animShape = RoundedCornerShape(cornerDp)
            val panelPlacement = remember { PopupRectHolder() }

            Layout(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        // Hide first tiny sliver on open (ARC_VISIBLE_FRACTION = 0.1f)
                        alpha = if (show && sFrac <= 0.10f) 0f else fadeProgress.coerceIn(0f, 1f)
                        // One-sided exit blur ONLY (snap sharp on enter, soft mist dissolve on close!)
                        val exitBlurDp = (1f - sharpnessProgress.coerceIn(0f, 1f)) * 28f
                        val exitBlurPx = exitBlurDp * this.density
                        renderEffect = if (exitBlurPx > 0.6f) {
                            BlurEffect(exitBlurPx, exitBlurPx, TileMode.Decal)
                        } else {
                            null
                        }
                    },
                content = {
                    // Single animated panel container: shadow OUTSIDE clip, glass + rows INSIDE clip!
                    Layout(
                        modifier = Modifier
                            .drawGlassEdgeShadow(
                                cornerRadius = cornerDp,
                                spreadRadius = 24.dp,
                                offsetY = 3.dp,
                                isDark = isDark,
                                alphaMultiplier = { fadeProgress },
                            )
                            .clip(animShape)
                            .pointerInput(Unit) { detectTapGestures {} },
                        content = {
                            // Child 0: Frosted glass background + diagonal Top-Left <-> Bottom-Right highlight
                            Box(
                                modifier = Modifier
                                    .then(
                                        if (useRealBlur) {
                                            Modifier.textureBlur(
                                                backdrop = backdrop!!,
                                                shape = animShape,
                                                blurRadius = 48f,
                                                colors = popupBlurColors,
                                                highlight = popupHighlight,
                                            )
                                        } else {
                                            Modifier
                                                .background(popupTintColor.copy(alpha = popupTintAlpha))
                                                .border(
                                                    width = glassCfg.highlightWidthDp.coerceIn(0.5f, 2.2f).dp,
                                                    brush = diagonalFallbackBorderBrush(isDark, glassCfg.highlightAngleDeg),
                                                    shape = animShape,
                                                )
                                        },
                                    ),
                            )

                            // Child 1: Content-adaptive intrinsic-width option list (zero wasted blank space!)
                            AdaptivePopupColumn(
                                items = items,
                                selectedIndex = selectedIndex,
                                interactive = show,
                                onSelect = { idx ->
                                    PlatformBridge.hapticLight()
                                    onSelect(idx)
                                    onDismissRequest()
                                },
                            )
                        },
                    ) { innerMeasurables, innerConstraints ->
                        val containerSize = windowInfo.containerSize
                        val winW = containerSize.width.coerceAtLeast(innerConstraints.maxWidth)
                        val winH = containerSize.height.coerceAtLeast(innerConstraints.maxHeight)
                        val safeTop = statusBars.getTop(this).toFloat()
                        val safeBottom = (winH - navBars.getBottom(this)).toFloat().coerceAtLeast(safeTop + 100f)
                        val safeMarginPx = 12.dp.toPx()

                        val minW = 132.dp.roundToPx().coerceAtMost(innerConstraints.maxWidth)
                        val maxW = 264.dp.roundToPx()
                            .coerceAtMost((winW - safeMarginPx * 2f).toInt().coerceAtLeast(minW))
                        val maxH = (safeBottom - safeTop - safeMarginPx * 2f).toInt()
                            .coerceAtLeast(120.dp.roundToPx())

                        // Measure foreground naturally to fit widest option text + checkmark!
                        val foreground = innerMeasurables[1].measure(
                            Constraints(minWidth = minW, maxWidth = maxW, minHeight = 0, maxHeight = maxH),
                        )
                        val endW = foreground.width.toFloat().coerceAtLeast(minW.toFloat())
                        val endH = foreground.height.toFloat().coerceAtLeast(44.dp.toPx())

                        val alignRight = when (alignment) {
                            PopupPositionProvider.Align.End,
                            PopupPositionProvider.Align.TopEnd,
                            PopupPositionProvider.Align.BottomEnd,
                            -> layoutDirection == LayoutDirection.Ltr
                            else -> layoutDirection != LayoutDirection.Ltr
                        }
                        val wantedLeft = if (alignRight) anchorBounds.right - endW else anchorBounds.left.toFloat()
                        val settledLeft = wantedLeft.coerceIn(
                            safeMarginPx,
                            (winW - endW - safeMarginPx).coerceAtLeast(safeMarginPx),
                        )

                        val spaceBelow = safeBottom - safeMarginPx - anchorBounds.top
                        val spaceAbove = anchorBounds.bottom - (safeTop + safeMarginPx)
                        val openDownward = endH <= spaceBelow || spaceBelow >= spaceAbove
                        val wantedTop = if (openDownward) {
                            anchorBounds.top.toFloat()
                        } else {
                            anchorBounds.bottom - endH
                        }
                        val settledTop = wantedTop.coerceIn(
                            safeTop + safeMarginPx,
                            (safeBottom - endH - safeMarginPx).coerceAtLeast(safeTop + safeMarginPx),
                        )
                        val settledRect = Rect(settledLeft, settledTop, settledLeft + endW, settledTop + endH)

                        // Exact Miuix GlassDropdownPopup arcFrame math:
                        // Starts at 69% width and flat 22% aspect ratio, then unfolds VERTICALLY!
                        val startW = endW * 0.69f
                        val startH = (startW * 0.22f).coerceAtMost(endH)
                        val curW = (startW + (endW - startW) * sFrac).coerceAtLeast(1f)
                        val endRatio = endH / endW.coerceAtLeast(1f)
                        val curRatio = 0.22f + (endRatio - 0.22f) * sFrac
                        val curH = (curW * curRatio).coerceAtLeast(1f)

                        val startCx = if (alignRight) settledRect.right - startW / 2f else settledRect.left + startW / 2f
                        val minStartCy = settledRect.top + startH / 2f
                        val maxStartCy = (settledRect.bottom - startH / 2f).coerceAtLeast(minStartCy)
                        val anchorCy = (anchorBounds.top + anchorBounds.bottom) / 2f
                        val startCy = when {
                            anchorBounds.top > settledRect.top && anchorBounds.bottom < settledRect.bottom ->
                                anchorCy.coerceIn(minStartCy, maxStartCy)
                            openDownward -> minStartCy
                            else -> maxStartCy
                        }

                        val curCx = startCx + (settledRect.center.x - startCx) * pFrac
                        val curCy = startCy + (settledRect.center.y - startCy) * pFrac
                        val panelLeft = curCx - curW / 2f
                        val panelTop = curCy - curH / 2f
                        panelPlacement.rect = Rect(panelLeft, panelTop, panelLeft + curW, panelTop + curH)

                        val panelWInt = curW.fastRoundToInt().coerceAtLeast(1)
                        val panelHInt = curH.fastRoundToInt().coerceAtLeast(1)
                        val background = innerMeasurables[0].measure(Constraints.fixed(panelWInt, panelHInt))
                        val contentScale = (0.69f + 0.31f * sFrac).coerceAtLeast(0.01f)

                        // Sizing this Layout to (panelWInt, panelHInt) enforces TRUE vertical clip-unfold!
                        layout(panelWInt, panelHInt) {
                            background.place(0, 0)
                            foreground.placeWithLayer(0, 0) {
                                transformOrigin = TransformOrigin(0f, 0f)
                                scaleX = contentScale
                                scaleY = contentScale
                            }
                        }
                    }
                },
            ) { outerMeasurables, outerConstraints ->
                val panelPlaceable = outerMeasurables[0].measure(outerConstraints.copy(minWidth = 0, minHeight = 0))
                val r = panelPlacement.rect
                val placeX = (r.left - hostOrigin.x).fastRoundToInt()
                val placeY = (r.top - hostOrigin.y).fastRoundToInt()
                layout(outerConstraints.maxWidth, outerConstraints.maxHeight) {
                    panelPlaceable.place(placeX, placeY)
                }
            }
        }
    }
}

private class PopupRectHolder {
    var rect: Rect = Rect.Zero
}

/**
 * Self-sizing popup column that measures the exact intrinsic width of its widest option item
 * (text + checkmark + padding) instead of stretching to a wide empty rectangle.
 */
@Composable
private fun AdaptivePopupColumn(
    items: List<String>,
    selectedIndex: Int,
    interactive: Boolean,
    onSelect: (Int) -> Unit,
) {
    val scrollState = rememberScrollState()
    val primary = MiuixTheme.colorScheme.primary
    val onSurface = MiuixTheme.colorScheme.onSurface

    Layout(
        modifier = Modifier
            .verticalScroll(scrollState)
            .padding(vertical = 8.dp),
        content = {
            items.forEachIndexed { idx, label ->
                val isSelected = idx == selectedIndex
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .padding(horizontal = 6.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(enabled = interactive) { onSelect(idx) }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = label,
                        fontSize = 15.sp,
                        fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                        color = if (isSelected) primary else onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.width(18.dp))
                    Icon(
                        imageVector = MiuixReaderIcons.Check,
                        contentDescription = if (isSelected) "已选中" else null,
                        tint = if (isSelected) primary else Color.Transparent,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        },
    ) { measurables, constraints ->
        var maxRowW = 0
        for (m in measurables) {
            val w = m.maxIntrinsicWidth(constraints.maxHeight)
            if (w > maxRowW) maxRowW = w
        }
        val targetW = maxRowW.coerceIn(constraints.minWidth, constraints.maxWidth)
        val rowConstraints = Constraints(
            minWidth = targetW,
            maxWidth = targetW,
            minHeight = 0,
            maxHeight = Constraints.Infinity,
        )
        val placeables = measurables.map { it.measure(rowConstraints) }
        val totalH = placeables.sumOf { it.height }
        layout(targetW, totalH) {
            var y = 0
            for (p in placeables) {
                p.placeRelative(0, y)
                y += p.height
            }
        }
    }
}

/**
 * Drop-in Glass Dropdown Preference matching Miuix Settings rows, powered by [MiuixGlassListPopup].
 */
@Composable
fun MiuixGlassDropdownPreference(
    title: String,
    items: List<String>,
    selectedIndex: Int,
    backdrop: LayerBackdrop?,
    blurEnabled: Boolean = true,
    summary: String? = null,
    insideMargin: PaddingValues = BasicComponentDefaults.InsideMargin,
    onSelectedIndexChange: (Int) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val actionColor = MiuixTheme.colorScheme.onSurfaceVariantActions
    val currentLabel = items.getOrElse(selectedIndex) { "" }

    BasicComponent(
        title = title,
        summary = summary,
        insideMargin = insideMargin,
        endActions = {
            if (currentLabel.isNotBlank()) {
                Text(
                    text = currentLabel,
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .align(Alignment.CenterVertically)
                        .weight(1f, fill = false),
                    fontSize = MiuixTheme.textStyles.body2.fontSize,
                    color = actionColor,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            DropdownArrowEndAction(actionColor = actionColor)
            MiuixGlassListPopup(
                show = expanded,
                items = items,
                selectedIndex = selectedIndex,
                backdrop = backdrop,
                blurEnabled = blurEnabled,
                alignment = PopupPositionProvider.Align.End,
                onDismissRequest = { expanded = false },
                onSelect = onSelectedIndexChange,
            )
        },
        onClick = {
            PlatformBridge.hapticLight()
            expanded = !expanded
        },
        role = Role.DropdownList,
        holdDownState = expanded,
    )
}

/**
 * Clean HyperOS Segmented Tabs without sticky gray borders between pills.
 */
@Composable
fun MiuixSegmentedTabs(
    tabs: List<String>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 40.dp,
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
            .height(height)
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
 * Velocity-Responsive Morphing HyperOS Top Bar with TRUE Progressive Gaussian Blur
 * driven by `LocalGlassAppearance.blurRadiusDp` and `opacity`.
 */
@Composable
fun MiuixMorphingTopBar(
    title: String,
    subtitle: String = "",
    collapseFraction: Float,
    isScrolling: Boolean = false,
    backdrop: LayerBackdrop?,
    blurEnabled: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val glassCfg = LocalGlassAppearance.current
    val clampedTarget = collapseFraction.coerceIn(0f, 1f)
    val morphAnim = remember { Animatable(clampedTarget) }
    LaunchedEffect(clampedTarget, isScrolling) {
        if (isScrolling) {
            morphAnim.snapTo(clampedTarget)
        } else {
            morphAnim.animateTo(
                targetValue = clampedTarget,
                animationSpec = spring(dampingRatio = 0.94f, stiffness = 620f),
            )
        }
    }
    val progress = morphAnim.value.coerceIn(0f, 1f)

    val surface = MiuixTheme.colorScheme.surface
    val density = LocalDensity.current

    val compactBarHeight = 48.dp
    val expandedExtraHeight = if (subtitle.isNotBlank()) 52.dp else 40.dp
    val currentBodyHeight = lerp(
        start = compactBarHeight.value + expandedExtraHeight.value,
        stop = compactBarHeight.value,
        fraction = progress,
    ).dp

    val topTintAlpha = (glassCfg.opacity * 0.48f).coerceIn(0.10f, 0.55f)
    val blurColors = BlurDefaults.blurColors(
        blendColors = listOf(BlendColorEntry(surface.copy(alpha = topTintAlpha))),
        saturation = 1.18f,
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(Unit) { detectTapGestures {} },
    ) {
        if (backdrop != null && blurEnabled) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        alpha = lerp(0.75f, 1f, progress)
                    }
                    .progressiveTextureBlur(
                        backdrop = backdrop,
                        shape = RectangleShape,
                        blurRadius = glassCfg.blurRadiusDp.coerceIn(8f, 48f),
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

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .height(currentBodyHeight),
        ) {
            // Authentic Miuix original dual parallel BLUR crossfade:
            // 1) Compact centered title de-blurs & sharpens IN smoothly as top bar collapses
            val smallTitleAlpha = ((progress - 0.36f) / 0.64f).coerceIn(0f, 1f)
            if (smallTitleAlpha > 0.01f) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(compactBarHeight)
                        .padding(horizontal = 96.dp),
                ) {
                    Text(
                        text = title,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.graphicsLayer {
                            alpha = smallTitleAlpha
                            val blurPx = (1f - smallTitleAlpha) * 8.5f * this.density
                            renderEffect = if (blurEnabled && blurPx > 0.6f) {
                                BlurEffect(blurPx, blurPx, TileMode.Decal)
                            } else {
                                null
                            }
                        },
                    )
                }
            }

            // 2) Expanded large left-aligned title + subtitle blur OUT smoothly as content scrolls up
            val largeTitleAlpha = (1f - progress * 1.42f).coerceIn(0f, 1f)
            if (largeTitleAlpha > 0.01f) {
                val expandedShiftPx = with(density) { (progress * 18f).dp.toPx() }
                Column(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 16.dp, end = 16.dp, top = 44.dp)
                        .graphicsLayer {
                            translationY = -expandedShiftPx
                            alpha = largeTitleAlpha
                            val blurPx = (1f - largeTitleAlpha) * 11f * this.density
                            renderEffect = if (blurEnabled && blurPx > 0.6f) {
                                BlurEffect(blurPx, blurPx, TileMode.Decal)
                            } else {
                                null
                            }
                        },
                ) {
                    Text(
                        text = title,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = MiuixTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (subtitle.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = subtitle,
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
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
 * Android Legado-MD3 inspired Floating Spotlight Glass Capsule Bottom Bar:
 * - Preserves full Miuix Metal frosted glass material + diagonal highlight.
 * - Active tab glides inside a soft luminous spotlight pill showing Icon + Label.
 * - Inactive tabs stay ultra-clean with centered minimalist Icons only.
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
    val isDark = MiuixTheme.colorScheme.background.red < 0.3f
    val pillShape = RoundedCornerShape(30.dp)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 22.dp, vertical = 10.dp),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .miuixSoftGlowSurface(
                    backdrop = backdrop,
                    shape = pillShape,
                    blurEnabled = blurEnabled,
                    elevation = 14.dp,
                    highlightSize = GlassHighlightSize.BIG,
                )
                .padding(4.dp),
        ) {
            val itemWidth = maxWidth / items.size.coerceAtLeast(1)
            val indicatorOffset by animateDpAsState(
                targetValue = itemWidth * selectedIndex,
                animationSpec = HyperOsMotion.snappySpring(),
                label = "capsuleIndicatorOffset",
            )

            // Luminous Android-MD3 / HyperOS Spotlight Pill Halo behind the active tab
            Box(
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(itemWidth)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(26.dp))
                    .background(
                        Brush.verticalGradient(
                            if (isDark) {
                                listOf(
                                    Color.White.copy(alpha = 0.14f),
                                    MiuixTheme.colorScheme.primary.copy(alpha = 0.18f),
                                )
                            } else {
                                listOf(
                                    Color.White.copy(alpha = 0.72f),
                                    MiuixTheme.colorScheme.primary.copy(alpha = 0.12f),
                                )
                            },
                        ),
                    )
                    .border(
                        width = 0.7.dp,
                        color = if (isDark) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(26.dp),
                    ),
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxSize(),
            ) {
                items.forEachIndexed { index, item ->
                    val selected = index == selectedIndex
                    val scale by animateFloatAsState(
                        targetValue = if (selected) 1.04f else 0.96f,
                        animationSpec = HyperOsMotion.snappySpring(),
                        label = "navItemScale",
                    )
                    val tint = if (selected) {
                        MiuixTheme.colorScheme.primary
                    } else {
                        MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = if (isDark) 0.85f else 0.78f)
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(26.dp))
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
                            modifier = Modifier.size(if (selected) 19.dp else 21.dp),
                        )
                        AnimatedVisibility(
                            visible = selected,
                            enter = fadeIn(tween(180)) + expandVertically(tween(200, easing = HyperOsMotion.EaseOutQuint)),
                            exit = fadeOut(tween(120)) + shrinkVertically(tween(160)),
                        ) {
                            Text(
                                text = item.label,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = tint,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Curated 100%-opaque low-saturation editorial cloth-bound hardcover palettes.
 * Full opacity guarantees zero dark bleed-through during Reader close animations.
 */
val RefinedBookCoverPalettes: List<Pair<Color, Color>> = listOf(
    Color(0xFF314458) to Color(0xFF1F2D3D), // Deep Slate Navy
    Color(0xFF374E47) to Color(0xFF243631), // Muted Pine Sage
    Color(0xFF56453C) to Color(0xFF3B2E27), // Warm Walnut
    Color(0xFF4D4257) to Color(0xFF342B3C), // Dusk Mauve
    Color(0xFF5D3840) to Color(0xFF41242B), // Muted Burgundy
    Color(0xFF414952) to Color(0xFF2B3138), // Graphite Bronze
)

val RefinedBookCoverSeedHexes: List<Long> = listOf(
    0xFF314458,
    0xFF374E47,
    0xFF56453C,
    0xFF4D4257,
    0xFF5D3840,
    0xFF414952,
)

fun refinedCoverColors(seedHex: Long, bookKey: String): Pair<Color, Color> {
    val directIdx = RefinedBookCoverSeedHexes.indexOf(seedHex)
    if (directIdx >= 0) return RefinedBookCoverPalettes[directIdx]
    val legacyIdx = when (seedHex) {
        0xFF2B6DE9 -> 0
        0xFF2F855A -> 1
        0xFFDD6B20 -> 2
        0xFF805AD5 -> 3
        0xFFD53F8C -> 4
        0xFF319795 -> 5
        else -> kotlin.math.abs(bookKey.hashCode()) % RefinedBookCoverPalettes.size
    }
    return RefinedBookCoverPalettes[legacyIdx]
}

/**
 * Sleek right-edge vertical fast-scroller progress bar for long chapter TOC lists:
 * - Slim 4dp pill track & thumb on the right edge (widens smoothly to 6.5dp while scrubbing).
 * - Comfortable 22dp touch target for effortless one-handed thumb scrubbing on iPhone SE 3.
 * - Floating preview pill displays current scrubbed chapter title & index while dragging.
 */
@Composable
fun MiuixVerticalFastScroller(
    listState: LazyListState,
    itemCount: Int,
    previewLabelForIndex: (Int) -> String,
    modifier: Modifier = Modifier,
) {
    if (itemCount <= 6) return
    val scope = rememberCoroutineScope()
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    val scrollFraction by remember(listState, itemCount) {
        derivedStateOf {
            val maxFirst = (itemCount - 1).coerceAtLeast(1)
            (listState.firstVisibleItemIndex.toFloat() / maxFirst.toFloat()).coerceIn(0f, 1f)
        }
    }
    val activeFraction = if (isDragging) dragFraction else scrollFraction
    val thumbWidth by animateDpAsState(
        targetValue = if (isDragging) 6.5.dp else 4.dp,
        animationSpec = HyperOsMotion.snappySpring(),
        label = "fastScrollThumbWidth",
    )
    val thumbAlpha by animateFloatAsState(
        targetValue = if (isDragging || listState.isScrollInProgress) 0.95f else 0.52f,
        animationSpec = tween(180),
        label = "fastScrollThumbAlpha",
    )

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
    ) {
        val density = LocalDensity.current
        val trackHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val thumbHeightDp = 42.dp
        val thumbHeightPx = with(density) { thumbHeightDp.toPx() }
        val usableTravelPx = (trackHeightPx - thumbHeightPx).coerceAtLeast(1f)
        val thumbTopPx = usableTravelPx * activeFraction
        val thumbTopDp = with(density) { thumbTopPx.toDp() }

        fun scrubToOffsetY(yPx: Float) {
            val frac = ((yPx - thumbHeightPx / 2f) / usableTravelPx).coerceIn(0f, 1f)
            dragFraction = frac
            val targetIdx = (frac * (itemCount - 1)).fastRoundToInt().coerceIn(0, itemCount - 1)
            scope.launch {
                listState.scrollToItem(targetIdx)
            }
        }

        // Touch & drag hit column along the right edge ONLY (never blocks list scrolling!)
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(24.dp)
                .pointerInput(itemCount, usableTravelPx) {
                    detectTapGestures { offset ->
                        PlatformBridge.hapticLight()
                        scrubToOffsetY(offset.y)
                    }
                }
                .pointerInput(itemCount, usableTravelPx) {
                    detectVerticalDragGestures(
                        onDragStart = { startOffset ->
                            PlatformBridge.hapticLight()
                            isDragging = true
                            scrubToOffsetY(startOffset.y)
                        },
                        onVerticalDrag = { change, _ ->
                            change.consume()
                            scrubToOffsetY(change.position.y)
                        },
                        onDragEnd = { isDragging = false },
                        onDragCancel = { isDragging = false },
                    )
                },
        ) {
            // Subtle slim track rail
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 3.dp, top = 6.dp, bottom = 6.dp)
                    .width(2.dp)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
            )

            // Active draggable pill thumb
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(y = thumbTopDp)
                    .padding(end = 2.dp)
                    .width(thumbWidth)
                    .height(thumbHeightDp)
                    .clip(CircleShape)
                    .background(
                        if (isDragging) {
                            MiuixTheme.colorScheme.primary
                        } else {
                            MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = thumbAlpha)
                        },
                    ),
            )
        }

        // Floating chapter preview bubble while scrubbing
        if (isDragging) {
            val previewIdx = (dragFraction * (itemCount - 1)).fastRoundToInt().coerceIn(0, itemCount - 1)
            val bubbleY = with(density) {
                (thumbTopPx - 2.dp.toPx()).coerceIn(0f, (trackHeightPx - 36.dp.toPx()).coerceAtLeast(0f)).toDp()
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 32.dp)
                    .offset(y = bubbleY)
                    .shadow(8.dp, RoundedCornerShape(12.dp))
                    .clip(RoundedCornerShape(12.dp))
                    .background(MiuixTheme.colorScheme.primary)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    text = previewLabelForIndex(previewIdx),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
