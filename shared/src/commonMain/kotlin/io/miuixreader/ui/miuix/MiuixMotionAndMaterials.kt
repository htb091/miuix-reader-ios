package io.miuixreader.ui.miuix

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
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
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import io.miuixreader.platform.PlatformBridge
import io.miuixreader.ui.icons.MiuixReaderIcons
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.DropdownArrowEndAction
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.ListPopupDefaults
import top.yukonga.miuix.kmp.basic.PopupPositionProvider
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.rememberListPopupLayoutInfo
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurDefaults
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.ProgressiveBlur
import top.yukonga.miuix.kmp.blur.highlight.Highlight
import top.yukonga.miuix.kmp.blur.progressiveTextureBlur
import top.yukonga.miuix.kmp.blur.textureBlur
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.MiuixPopupUtils.Companion.PopupLayout

/**
 * Nonlinear HyperOS / Folme-inspired motion tokens for fluid iOS 16 60fps transitions.
 */
object HyperOsMotion {
    val EaseOutQuint = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)
    val PageSettleEasing = CubicBezierEasing(0.18f, 0.92f, 0.24f, 1.0f)

    // Subtle, graceful HyperOS top-bar morph curve (close to natural diagonal with gentle arc)
    val MorphArcX = CubicBezierEasing(0.30f, 0.06f, 0.28f, 1.0f)
    val MorphArcY = CubicBezierEasing(0.22f, 0.30f, 0.26f, 1.0f)

    // HyperOS app open/close nonlinear curves
    val AppLaunchPosEasing = CubicBezierEasing(0.20f, 0.90f, 0.28f, 1.0f)

    fun <T> softSpring() = spring<T>(
        dampingRatio = 0.84f,
        stiffness = 360f,
    )

    fun <T> snappySpring() = spring<T>(
        dampingRatio = 0.80f,
        stiffness = 520f,
    )

    // Folme arcBounds / arcPosition springs ported from Miuix GlassMotion (damping=0.80, response=0.35s / 0.22s)
    fun <T> glassPopupSize(entering: Boolean) = spring<T>(
        dampingRatio = 0.80f,
        stiffness = if (entering) 322f else 780f,
    )

    fun <T> glassPopupPosition(entering: Boolean) = spring<T>(
        dampingRatio = 0.80f,
        stiffness = if (entering) 780f else 322f,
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
 * Multi-ring feathered edge gradient shadow halo (ported from Miuix GlassShadows.High / Regular).
 * Separates floating glass panels & popups from the background cleanly WITHOUT full-screen dimming!
 */
fun Modifier.drawGlassEdgeShadow(
    cornerRadius: Dp = 20.dp,
    spreadRadius: Dp = 28.dp,
    offsetY: Dp = 5.dp,
    isDark: Boolean = false,
    alphaMultiplier: () -> Float = { 1f },
): Modifier = this.drawBehind {
    val mul = alphaMultiplier().coerceIn(0f, 1f)
    if (mul <= 0.01f) return@drawBehind

    val baseRadiusPx = cornerRadius.toPx()
    val maxSpreadPx = spreadRadius.toPx()
    val shiftYPx = offsetY.toPx()
    val peakAlpha = (if (isDark) 0.34f else 0.14f) * mul
    val steps = 11

    for (i in steps downTo 1) {
        val t = i.toFloat() / steps.toFloat() // 1.0 outer -> 0.09 inner
        val expand = maxSpreadPx * t
        // Quadratic falloff keeps core dense near rim and feathering silky wide outward
        val falloff = (1f - t) * (1f - t)
        val layerAlpha = (peakAlpha * falloff * 0.42f).coerceIn(0f, 0.25f)
        if (layerAlpha > 0.002f) {
            drawRoundRect(
                color = Color.Black.copy(alpha = layerAlpha),
                topLeft = Offset(-expand, -expand + shiftYPx * t),
                size = Size(size.width + expand * 2f, size.height + expand * 2f),
                cornerRadius = CornerRadius(baseRadiusPx + expand * 0.65f, baseRadiusPx + expand * 0.65f),
            )
        }
    }
    // Crisp ambient contact ring right along the glass edge
    drawRoundRect(
        color = Color.Black.copy(alpha = (if (isDark) 0.26f else 0.09f) * mul),
        topLeft = Offset(-1.dp.toPx(), 0.5.dp.toPx()),
        size = Size(size.width + 2.dp.toPx(), size.height + 2.dp.toPx()),
        cornerRadius = CornerRadius(baseRadiusPx + 1.dp.toPx(), baseRadiusPx + 1.dp.toPx()),
        style = Stroke(width = 1.5.dp.toPx()),
    )
}

enum class GlassHighlightSize { SMALL, MIDDLE, BIG }

/**
 * Miuix Soft-Glow Glass Surface:
 * - Over an opaque-backed `LayerBackdrop`, renders REAL Metal `textureBlur` + Miuix 3D `BloomStroke`
 *   edge `Highlight` shader + crisp top-edge specular rim.
 * - When `backdrop == null`, falls back gracefully to translucent high-craft soft-glow.
 */
@Composable
fun Modifier.miuixSoftGlowSurface(
    backdrop: LayerBackdrop?,
    shape: Shape = RoundedCornerShape(20.dp),
    isDark: Boolean = MiuixTheme.colorScheme.background.red < 0.3f,
    tintColor: Color = MiuixTheme.colorScheme.surface,
    blurRadius: Float = 22f,
    blurEnabled: Boolean = true,
    elevation: Dp = 10.dp,
    highlightSize: GlassHighlightSize = GlassHighlightSize.MIDDLE,
    tintAlphaOverride: Float? = null,
): Modifier {
    val useRealBlur = backdrop != null && blurEnabled
    val tintAlpha = tintAlphaOverride ?: if (useRealBlur) {
        if (isDark) 0.44f else 0.52f
    } else {
        if (isDark) 0.86f else 0.90f
    }
    val blurColors = BlurDefaults.blurColors(
        blendColors = listOf(BlendColorEntry(tintColor.copy(alpha = tintAlpha))),
        saturation = 1.24f,
    )
    val glassHighlight = remember(isDark, highlightSize) {
        when (highlightSize) {
            GlassHighlightSize.SMALL -> if (isDark) Highlight.GlassStrokeSmallDark else Highlight.GlassStrokeSmallLight
            GlassHighlightSize.MIDDLE -> if (isDark) Highlight.GlassStrokeMiddleDark else Highlight.GlassStrokeMiddleLight
            GlassHighlightSize.BIG -> if (isDark) Highlight.GlassStrokeBigDark else Highlight.GlassStrokeBigLight
        }
    }
    val specularBrush = Brush.verticalGradient(
        colors = if (isDark) {
            listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.06f))
        } else {
            listOf(Color.White.copy(alpha = 0.95f), Color.Black.copy(alpha = 0.07f))
        },
    )
    val shadowColor = if (isDark) {
        Color.Black.copy(alpha = 0.48f)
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
            if (useRealBlur) {
                Modifier.textureBlur(
                    backdrop = backdrop!!,
                    shape = shape,
                    blurRadius = blurRadius,
                    colors = blurColors,
                    highlight = glassHighlight,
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
 * High-contrast Miuix Glass Circular Button with real Metal blur + 3D BloomStroke Highlight rim.
 * Ensures top-right Bookshelf action buttons stand out crisply in both dark and light modes.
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
    val isDark = MiuixTheme.colorScheme.background.red < 0.3f
    val primary = MiuixTheme.colorScheme.primary
    val useRealBlur = backdrop != null && blurEnabled

    val tintColor = when {
        highlighted -> primary
        isDark -> Color(0xFF3A3D47) // Elevated luminous slate glass so dark mode contrast is unmistakable
        else -> Color.White
    }
    val tintAlpha = when {
        highlighted -> if (useRealBlur) 0.84f else 0.96f
        isDark -> if (useRealBlur) 0.62f else 0.88f
        else -> if (useRealBlur) 0.74f else 0.94f
    }
    val fg = when {
        highlighted -> MiuixTheme.colorScheme.onPrimary
        isDark -> Color(0xFFF5F6FA)
        else -> Color(0xFF1A1C22)
    }
    val borderBrush = Brush.verticalGradient(
        colors = when {
            highlighted -> listOf(
                Color.White.copy(alpha = 0.58f),
                Color.White.copy(alpha = 0.14f),
            )
            isDark -> listOf(
                Color.White.copy(alpha = 0.42f),
                Color.White.copy(alpha = 0.12f),
            )
            else -> listOf(
                Color.White.copy(alpha = 0.98f),
                Color.Black.copy(alpha = 0.10f),
            )
        },
    )
    val blurColors = BlurDefaults.blurColors(
        blendColors = listOf(BlendColorEntry(tintColor.copy(alpha = tintAlpha))),
        saturation = 1.3f,
    )
    val highlight = if (isDark || highlighted) Highlight.GlassStrokeSmallDark else Highlight.GlassStrokeSmallLight
    val glowColor = if (highlighted) primary.copy(alpha = 0.48f) else Color.Black.copy(alpha = if (isDark) 0.52f else 0.16f)

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .hyperOsPressScale(pressedScale = 0.90f, hapticOnTap = true, onClick = onClick)
            .shadow(
                elevation = if (highlighted) 10.dp else 7.dp,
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
                        blurRadius = 20f,
                        colors = blurColors,
                        highlight = highlight,
                    )
                } else {
                    Modifier.background(
                        Brush.verticalGradient(
                            listOf(
                                tintColor.copy(alpha = (tintAlpha + 0.06f).coerceAtMost(1f)),
                                tintColor.copy(alpha = tintAlpha),
                            ),
                        ),
                    )
                },
            )
            .border(width = 0.9.dp, brush = borderBrush, shape = CircleShape),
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
 * Legado / Miuix-Glass style Floating Option Popup:
 * - ZERO full-screen window dimming (distinguishes foreground & background via soft multi-ring edge gradient shadow).
 * - Semi-transparent real Metal frosted glass material (`textureBlur` + `Highlight.GlassStrokeBig*`).
 * - Authentic Miuix `GlassDropdownPopup` nonlinear dual-spring arc + scale + `BlurEffect` blur transition animation!
 */
@Composable
fun MiuixGlassListPopup(
    show: Boolean,
    items: List<String>,
    selectedIndex: Int,
    backdrop: LayerBackdrop?,
    blurEnabled: Boolean = true,
    alignment: PopupPositionProvider.Align = PopupPositionProvider.Align.End,
    popupPositionProvider: PopupPositionProvider = ListPopupDefaults.DropdownPositionProvider,
    renderInRootScaffold: Boolean = true,
    onDismissRequest: () -> Unit,
    onSelect: (Int) -> Unit,
) {
    val visibility = remember { MutableTransitionState(false) }
    LaunchedEffect(show) {
        visibility.targetState = show
    }
    val transition = rememberTransition(visibility, label = "miuixGlassPopup")
    val sizeProgress by transition.animateFloat(
        transitionSpec = { HyperOsMotion.glassPopupSize(targetState) },
        label = "glassPopupSize",
    ) { if (it) 1f else 0f }
    val posProgress by transition.animateFloat(
        transitionSpec = { HyperOsMotion.glassPopupPosition(targetState) },
        label = "glassPopupPos",
    ) { if (it) 1f else 0f }
    val fadeProgress by transition.animateFloat(
        transitionSpec = { tween(durationMillis = if (targetState) 75 else 185, easing = LinearEasing) },
        label = "glassPopupFade",
    ) { if (it) 1f else 0f }
    val sharpnessProgress by transition.animateFloat(
        transitionSpec = { tween(durationMillis = if (targetState) 160 else 195, easing = LinearEasing) },
        label = "glassPopupBlur",
    ) { if (it) 1f else 0f }

    val active = show || sizeProgress > 0.005f || fadeProgress > 0.005f
    if (!active) return

    var parentBounds by remember { mutableStateOf(IntRect.Zero) }
    var popupContentSize by remember { mutableStateOf(IntSize.Zero) }
    var hostPositionInWindow by remember { mutableStateOf(Offset.Zero) }

    // Measure parent anchor bounds in window coordinates
    Spacer(
        modifier = Modifier.onGloballyPositioned { child ->
            child.parentLayoutCoordinates?.let { parent ->
                val pos = parent.positionInWindow()
                parentBounds = IntRect(
                    left = pos.x.toInt(),
                    top = pos.y.toInt(),
                    right = pos.x.toInt() + parent.size.width,
                    bottom = pos.y.toInt() + parent.size.height,
                )
            }
        },
    )
    if (parentBounds == IntRect.Zero) return

    val layoutInfo = rememberListPopupLayoutInfo(
        alignment = alignment,
        popupPositionProvider = popupPositionProvider,
        parentBounds = parentBounds,
        popupContentSize = popupContentSize,
    )

    val visibleState = remember { mutableStateOf(false) }
    visibleState.value = active

    val isDark = MiuixTheme.colorScheme.background.red < 0.3f
    val density = LocalDensity.current
    val useRealBlur = backdrop != null && blurEnabled
    val glassTint = if (isDark) {
        Color(0xFF282A31).copy(alpha = if (useRealBlur) 0.56f else 0.88f)
    } else {
        Color(0xFFFCFCFE).copy(alpha = if (useRealBlur) 0.64f else 0.92f)
    }
    val blurColors = BlurDefaults.blurColors(
        blendColors = listOf(BlendColorEntry(glassTint)),
        saturation = 1.28f,
    )
    val glassHighlight = if (isDark) Highlight.GlassStrokeBigDark else Highlight.GlassStrokeBigLight
    val borderBrush = Brush.verticalGradient(
        colors = if (isDark) {
            listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.07f))
        } else {
            listOf(Color.White.copy(alpha = 0.96f), Color.Black.copy(alpha = 0.08f))
        },
    )

    PopupLayout(
        visible = visibleState,
        enableWindowDim = false, // ZERO full-screen dimming!
        enableBackHandler = false,
        enterTransition = EnterTransition.None,
        exitTransition = ExitTransition.None,
        renderInRootScaffold = renderInRootScaffold,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    hostPositionInWindow = coords.positionInWindow()
                }
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { onDismissRequest() })
                }
                .layout { measurable, constraints ->
                    val windowBounds = layoutInfo.windowBounds
                    val popupMargin = layoutInfo.popupMargin
                    val minW = 196.dp.roundToPx().coerceAtMost(constraints.maxWidth)
                    val maxW = 268.dp.roundToPx().coerceAtMost(constraints.maxWidth)
                    val maxH = (windowBounds.height - popupMargin.top - popupMargin.bottom - 24.dp.roundToPx())
                        .coerceAtLeast(120.dp.roundToPx())
                    val placeable = measurable.measure(
                        constraints.copy(
                            minWidth = minW,
                            maxWidth = maxW,
                            minHeight = 0,
                            maxHeight = maxH,
                        ),
                    )
                    val measuredSize = IntSize(placeable.width, placeable.height)
                    val calculatedOffset = popupPositionProvider.calculatePosition(
                        parentBounds,
                        windowBounds,
                        layoutDirection,
                        measuredSize,
                        popupMargin,
                        alignment,
                    )
                    val adjustedOffset = IntOffset(
                        x = calculatedOffset.x - hostPositionInWindow.x.toInt(),
                        y = calculatedOffset.y - hostPositionInWindow.y.toInt(),
                    )
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        placeable.place(adjustedOffset)
                    }
                },
        ) {
            val clampedSize = sizeProgress.coerceIn(0f, 1.05f)
            val clampedPos = posProgress.coerceIn(0f, 1.05f)
            val cornerDp = lerp(8f, 20f, clampedSize.coerceIn(0f, 1f)).dp
            val popupShape = RoundedCornerShape(cornerDp)
            val (showBelow, showAbove, isRightAligned) = layoutInfo.popupLayoutPosition

            Box(
                modifier = Modifier
                    .onGloballyPositioned { coords ->
                        if (popupContentSize != coords.size) {
                            popupContentSize = coords.size
                        }
                    }
                    .graphicsLayer {
                        val scale = lerp(0.68f, 1.0f, clampedSize).coerceAtLeast(0.01f)
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = layoutInfo.localTransformOrigin
                        // Dual-speed arc translation from anchor edge (Miuix GlassDropdownPopup feel)
                        val arcDx = (1f - clampedPos) * (if (isRightAligned) 10.dp.toPx() else -10.dp.toPx())
                        val arcDy = (1f - clampedPos) * when {
                            showBelow -> -14.dp.toPx()
                            showAbove -> 14.dp.toPx()
                            else -> 0f
                        }
                        translationX = arcDx
                        translationY = arcDy
                        alpha = fadeProgress.coerceIn(0f, 1f)
                        // Authentic Miuix glass blur-in / blur-out transition
                        val blurDp = (1f - sharpnessProgress.coerceIn(0f, 1f)) * (if (show) 12f else 24f)
                        val blurPx = blurDp * this.density
                        renderEffect = if (blurPx > 0.6f) BlurEffect(blurPx, blurPx, TileMode.Decal) else null
                    }
                    .drawGlassEdgeShadow(
                        cornerRadius = cornerDp,
                        spreadRadius = 30.dp,
                        offsetY = 6.dp,
                        isDark = isDark,
                        alphaMultiplier = { fadeProgress },
                    )
                    .clip(popupShape)
                    .then(
                        if (useRealBlur) {
                            Modifier.textureBlur(
                                backdrop = backdrop!!,
                                shape = popupShape,
                                blurRadius = 26f,
                                colors = blurColors,
                                highlight = glassHighlight,
                            )
                        } else {
                            Modifier.background(glassTint)
                        },
                    )
                    .border(width = 0.8.dp, brush = borderBrush, shape = popupShape)
                    // Consume inner taps so clicking padding inside the glass card won't dismiss
                    .pointerInput(Unit) { detectTapGestures {} },
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 6.dp, horizontal = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    items.forEachIndexed { idx, label ->
                        val isSelected = idx == selectedIndex
                        val itemBg = if (isSelected) {
                            MiuixTheme.colorScheme.primary.copy(alpha = if (isDark) 0.22f else 0.13f)
                        } else {
                            Color.Transparent
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(13.dp))
                                .background(itemBg)
                                .clickable(enabled = show) {
                                    PlatformBridge.hapticLight()
                                    onSelect(idx)
                                    onDismissRequest()
                                }
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                        ) {
                            Text(
                                text = label,
                                fontSize = 14.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isSelected) {
                                    MiuixTheme.colorScheme.primary
                                } else {
                                    MiuixTheme.colorScheme.onSurface
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (isSelected) {
                                Spacer(modifier = Modifier.width(10.dp))
                                Icon(
                                    imageVector = MiuixReaderIcons.Check,
                                    contentDescription = "已选中",
                                    tint = MiuixTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Drop-in Glass Dropdown Preference matching Miuix Settings rows, powered by [MiuixGlassListPopup]
 * (no full-screen dimming, soft edge gradient shadow, frosted glass blur & blur-in/out motion).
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
 * Includes a spring-animated floating active pill + iOS Taptic Engine light haptic feedback.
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
 * Velocity-Responsive Morphing HyperOS Top Bar with TRUE Progressive Gaussian Blur:
 * - Tracks finger & fast fling velocity 1:1 while scrolling (`isScrolling == true`, ZERO lag!),
 *   then settles cleanly with a critically-damped HyperOS spring on release.
 * - Gentle, natural curved glide from left large title (28sp) to centered compact title (~18sp).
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
    val clampedTarget = collapseFraction.coerceIn(0f, 1f)
    val morphAnim = remember { Animatable(clampedTarget) }
    LaunchedEffect(clampedTarget, isScrolling) {
        if (isScrolling) {
            // Finger-locked 1:1 tracking so fast flicks never lag half a beat behind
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

    val blurColors = BlurDefaults.blurColors(
        blendColors = listOf(BlendColorEntry(surface.copy(alpha = 0.24f))),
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

            val tX = HyperOsMotion.MorphArcX.transform(progress)
            val tY = HyperOsMotion.MorphArcY.transform(progress)
            val targetScale = 0.65f
            val scale = lerp(1.0f, targetScale, progress)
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
                val subAlpha = (1f - progress * 2.4f).coerceIn(0f, 1f)
                if (subAlpha > 0.01f) {
                    val subY = with(density) { 80.dp.toPx() } - with(density) { (progress * 12f).dp.toPx() }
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
                    blurRadius = 22f,
                    blurEnabled = blurEnabled,
                    elevation = 12.dp,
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
