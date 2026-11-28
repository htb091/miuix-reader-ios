package io.miuixreader.engine.reader

import kotlinx.serialization.Serializable
import kotlin.math.abs

/**
 * Ported from HapeLee/legado-with-MD3 `ReaderPageTransition.kt` & `PageAnim.kt`.
 * Preserves Legado's `pageAnim` numeric IDs for future WebDAV config compatibility.
 */
@Serializable
enum class ReaderTransitionMode(
    val legadoPageAnimId: Int,
    val displayName: String,
    val description: String,
) {
    PARALLAX(8, "视差", "底层页以 22% 速度产生立体视差位移与边缘阴影（推荐）"),
    COVER(0, "覆盖", "当前页滑出揭示静止的下一页，带柔和书页阴影"),
    SLIDE(1, "平移", "前后页 1:1 紧贴连贯横向滑动"),
    FADE(4, "淡入", "非线性柔和交叉淡入淡出"),
    SCROLL(3, "上下滚动", "章节内连续纵向滑动阅读"),
    NONE(5, "无动画", "即时切换，接近墨水屏零延迟观感");

    companion object {
        fun fromIndex(index: Int): ReaderTransitionMode =
            entries.getOrElse(index) { PARALLAX }
    }
}

@Serializable
enum class ReaderTapZoneMode(
    val displayName: String,
    val description: String,
) {
    CLASSIC("经典左中右", "左 1/3 上一页 · 中 1/3 呼出菜单 · 右 1/3 下一页"),
    ONE_HAND_RIGHT("单手右侧优先", "左上角上一页 · 中间呼出菜单 · 右侧与下半区均为下一页"),
    TAP_NEXT_ONLY("全屏点击下翻", "除中央菜单区外，左右点击均为下一页（适合单手持握）");

    companion object {
        fun fromIndex(index: Int): ReaderTapZoneMode =
            entries.getOrElse(index) { CLASSIC }
    }
}

enum class ReaderTurnDirection { PREVIOUS, NEXT }

/**
 * Exact shadow metrics ported from `HapeLee/legado-with-MD3` `ReaderCoverShadowPolicy`.
 */
object ReaderCoverShadowPolicy {
    const val colorArgb: Long = 0x30111111L
    const val widthDp: Float = 36f

    fun edgePx(direction: ReaderTurnDirection, displayOffsetPx: Float, pageWidthPx: Float): Float =
        when (direction) {
            ReaderTurnDirection.PREVIOUS -> displayOffsetPx
            ReaderTurnDirection.NEXT -> pageWidthPx + displayOffsetPx
        }
}

/**
 * Exact Parallax ("视差") policy ported from `HapeLee/legado-with-MD3` `ReaderParallaxPolicy`.
 * By default the lower sheet travels at 22% of the upper sheet's displacement with an 18dp shadow edge.
 */
object ReaderParallaxPolicy {
    const val defaultMovementFraction: Float = 0.22f
    const val shadowWidthDp: Float = 18f
    const val shadowColorArgb: Long = 0x55000000L

    fun shadowFade(
        direction: ReaderTurnDirection,
        progress: Float,
        pageWidthPx: Float,
        shadowWidthPx: Float,
    ): Float {
        if (progress <= 0f || progress >= 1f || shadowWidthPx <= 0f) return 0f
        val movingFraction = if (direction == ReaderTurnDirection.NEXT) 1f - progress else progress
        return (pageWidthPx * movingFraction / shadowWidthPx).coerceIn(0f, 1f)
    }
}

data class ReaderPageTransition(
    val direction: ReaderTurnDirection? = null,
    val offsetPx: Float = 0f,
    val pageExtentPx: Float = 0f,
    val dragging: Boolean = false,
) {
    val progress: Float
        get() = if (pageExtentPx <= 0f) 0f else (abs(offsetPx) / pageExtentPx).coerceIn(0f, 1f)
}

data class ReaderTransitionDecision(
    val targetOffsetPx: Float,
    val commit: Boolean,
)

data class ReaderPageTransform(
    val translationX: Float = 0f,
    val alpha: Float = 1f,
    val dimAlpha: Float = 0f,
)

data class ReaderTransitionTransforms(
    val previous: ReaderPageTransform? = null,
    val current: ReaderPageTransform = ReaderPageTransform(),
    val next: ReaderPageTransform? = null,
    val currentOnTop: Boolean = false,
)

object ReaderPageTransitionPolicy {

    fun settleDurationMillis(
        mode: ReaderTransitionMode,
        currentOffsetPx: Float,
        targetOffsetPx: Float,
        pageExtentPx: Float,
        baseDurationMillis: Int = 280,
    ): Int {
        if (pageExtentPx <= 0f || baseDurationMillis <= 0 || currentOffsetPx == targetOffsetPx) return 0
        if (mode == ReaderTransitionMode.NONE) return 0
        return if (mode == ReaderTransitionMode.FADE) {
            baseDurationMillis
        } else {
            val remainingRatio = abs(targetOffsetPx - currentOffsetPx) / pageExtentPx
            (baseDurationMillis * remainingRatio).toInt().coerceIn(90, baseDurationMillis)
        }
    }

    fun drag(
        deltaPx: Float,
        pageExtentPx: Float,
        hasPrevious: Boolean,
        hasNext: Boolean,
        lockedDirection: ReaderTurnDirection? = null,
    ): ReaderPageTransition {
        if (pageExtentPx <= 0f || (deltaPx == 0f && lockedDirection == null)) {
            return ReaderPageTransition(pageExtentPx = pageExtentPx)
        }
        val direction = lockedDirection
            ?: if (deltaPx > 0f) ReaderTurnDirection.PREVIOUS else ReaderTurnDirection.NEXT
        val available = if (direction == ReaderTurnDirection.PREVIOUS) hasPrevious else hasNext
        return ReaderPageTransition(
            direction = direction,
            offsetPx = if (!available) 0f else when (direction) {
                ReaderTurnDirection.PREVIOUS -> deltaPx.coerceIn(0f, pageExtentPx)
                ReaderTurnDirection.NEXT -> deltaPx.coerceIn(-pageExtentPx, 0f)
            },
            pageExtentPx = pageExtentPx,
            dragging = available,
        )
    }

    fun release(
        transition: ReaderPageTransition,
        velocityPxPerSecond: Float,
        commitProgress: Float = 0.28f,
        flingVelocityPxPerSecond: Float = 650f,
        cancelled: Boolean = false,
        lastDragDeltaPx: Float? = null,
    ): ReaderTransitionDecision {
        val direction = transition.direction
            ?: return ReaderTransitionDecision(targetOffsetPx = 0f, commit = false)
        val velocityCommits = when (direction) {
            ReaderTurnDirection.PREVIOUS -> velocityPxPerSecond >= flingVelocityPxPerSecond
            ReaderTurnDirection.NEXT -> velocityPxPerSecond <= -flingVelocityPxPerSecond
        }
        val movingForward = lastDragDeltaPx?.takeIf { abs(it) > 1.5f }?.let {
            if (direction == ReaderTurnDirection.NEXT) it < 0f else it > 0f
        }
        val commit = !cancelled && transition.dragging &&
            (velocityCommits || (movingForward ?: (transition.progress >= commitProgress)))
        val target = if (!commit) 0f else when (direction) {
            ReaderTurnDirection.PREVIOUS -> transition.pageExtentPx
            ReaderTurnDirection.NEXT -> -transition.pageExtentPx
        }
        return ReaderTransitionDecision(targetOffsetPx = target, commit = commit)
    }
}

fun ReaderPageTransition.transforms(
    mode: ReaderTransitionMode,
    parallaxFraction: Float = ReaderParallaxPolicy.defaultMovementFraction,
): ReaderTransitionTransforms {
    val width = pageExtentPx
    if (width <= 0f) return ReaderTransitionTransforms()
    return when (direction) {
        ReaderTurnDirection.PREVIOUS -> when (mode) {
            ReaderTransitionMode.FADE -> ReaderTransitionTransforms(
                previous = ReaderPageTransform(alpha = progress),
                current = ReaderPageTransform(alpha = 1f - progress * 0.35f),
            )

            ReaderTransitionMode.PARALLAX -> ReaderTransitionTransforms(
                previous = ReaderPageTransform(translationX = -width + offsetPx),
                current = ReaderPageTransform(
                    translationX = offsetPx * parallaxFraction,
                    dimAlpha = (progress * 0.14f).coerceIn(0f, 0.14f),
                ),
            )

            ReaderTransitionMode.COVER -> ReaderTransitionTransforms(
                previous = ReaderPageTransform(translationX = -width + offsetPx),
                current = ReaderPageTransform(
                    translationX = 0f,
                    dimAlpha = (progress * 0.10f).coerceIn(0f, 0.10f),
                ),
            )

            ReaderTransitionMode.SLIDE -> ReaderTransitionTransforms(
                previous = ReaderPageTransform(translationX = -width + offsetPx),
                current = ReaderPageTransform(translationX = offsetPx),
            )

            else -> ReaderTransitionTransforms()
        }

        ReaderTurnDirection.NEXT -> when (mode) {
            ReaderTransitionMode.FADE -> ReaderTransitionTransforms(
                current = ReaderPageTransform(alpha = 1f - progress * 0.35f),
                next = ReaderPageTransform(alpha = progress),
            )

            ReaderTransitionMode.PARALLAX -> ReaderTransitionTransforms(
                current = ReaderPageTransform(translationX = offsetPx),
                next = ReaderPageTransform(
                    translationX = (width + offsetPx) * parallaxFraction,
                    dimAlpha = ((1f - progress) * 0.14f).coerceIn(0f, 0.14f),
                ),
                currentOnTop = true,
            )

            ReaderTransitionMode.COVER -> ReaderTransitionTransforms(
                current = ReaderPageTransform(translationX = offsetPx),
                next = ReaderPageTransform(
                    translationX = 0f,
                    dimAlpha = ((1f - progress) * 0.10f).coerceIn(0f, 0.10f),
                ),
                currentOnTop = true,
            )

            ReaderTransitionMode.SLIDE -> ReaderTransitionTransforms(
                current = ReaderPageTransform(translationX = offsetPx),
                next = ReaderPageTransform(translationX = width + offsetPx),
                currentOnTop = true,
            )

            else -> ReaderTransitionTransforms()
        }

        null -> ReaderTransitionTransforms()
    }
}
