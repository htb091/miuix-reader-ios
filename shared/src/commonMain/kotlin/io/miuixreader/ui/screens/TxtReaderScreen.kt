package io.miuixreader.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.miuixreader.engine.reader.PaginatedPage
import io.miuixreader.engine.reader.PaginationSpec
import io.miuixreader.engine.reader.ReaderCoverShadowPolicy
import io.miuixreader.engine.reader.ReaderPageTransition
import io.miuixreader.engine.reader.ReaderPageTransitionPolicy
import io.miuixreader.engine.reader.ReaderParallaxPolicy
import io.miuixreader.engine.reader.ReaderTapZoneMode
import io.miuixreader.engine.reader.ReaderTransitionMode
import io.miuixreader.engine.reader.ReaderTurnDirection
import io.miuixreader.engine.reader.TextPaginator
import io.miuixreader.engine.txt.LegadoTxtTocEngine
import io.miuixreader.model.BookFormat
import io.miuixreader.model.LocalBook
import io.miuixreader.platform.PlatformBridge
import io.miuixreader.ui.icons.MiuixReaderIcons
import io.miuixreader.ui.miuix.HyperOsMotion
import io.miuixreader.ui.miuix.MiuixSegmentedTabs
import io.miuixreader.ui.miuix.hyperOsPressScale
import io.miuixreader.ui.miuix.miuixSoftGlowSurface
import io.miuixreader.ui.theme.ReaderSettings
import io.miuixreader.ui.theme.ReadingPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SliderPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs
import kotlin.math.roundToInt

private data class SearchHit(
    val chapterIndex: Int,
    val chapterTitle: String,
    val charOffsetInChapter: Int,
    val snippet: String,
)

private fun resolveFontWeight(index: Int, legacyBold: Boolean): FontWeight = when (index) {
    0 -> FontWeight.Light
    1 -> if (legacyBold) FontWeight.Medium else FontWeight.Normal
    2 -> FontWeight.Medium
    3 -> FontWeight.Bold
    else -> FontWeight.Normal
}

@Composable
fun TxtReaderScreen(
    book: LocalBook,
    settings: ReaderSettings,
    isLandscape16x9: Boolean,
    onUpdateSettings: (ReaderSettings) -> Unit,
    onProgressChanged: (chapterIndex: Int, charOffset: Int, chapterTitle: String, totalChapters: Int) -> Unit,
    onBack: () -> Unit,
) {
    val fullText = remember(book.id, book.filePath) {
        when {
            book.sampleContent != null -> book.sampleContent
            book.format == BookFormat.TXT && book.filePath != null ->
                PlatformBridge.readTxtFile(book.filePath)
                    ?: "无法解码该 TXT 文件，请确认文件存在且编码受支持。"
            else ->
                "当前文件格式为 ${book.format.badge}。\n\nM3 阶段将接入开源引擎 Readium Swift Toolkit 原生渲染 EPUB / PDF。"
        }
    }

    var selectedRuleId by remember(book.id) { mutableStateOf(book.tocRuleId) }
    val parseResult = remember(fullText, selectedRuleId) {
        LegadoTxtTocEngine.splitChapters(fullText, preferredRuleId = selectedRuleId)
    }
    val chapters = parseResult.chapters

    var currentChapterIdx by remember(book.id) {
        mutableIntStateOf(book.durChapterIndex.coerceIn(0, (chapters.size - 1).coerceAtLeast(0)))
    }
    var currentPageInChapter by remember(book.id) { mutableIntStateOf(0) }
    var targetCharOffsetOnLoad by remember(book.id) { mutableStateOf<Int?>(book.durChapterPos) }
    var jumpToLastPageOnChapterChange by remember(book.id) { mutableStateOf(false) }

    var showHud by remember { mutableStateOf(false) }
    var showTocSheet by remember { mutableStateOf(false) }
    var showSearchSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var autoPageRunning by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()

    val palette = settings.palette

    // Sync iOS 16 status bar text color (white icons on dark themes, dark icons on light themes)
    LaunchedEffect(palette.isDark) {
        PlatformBridge.updateStatusBarStyle(darkIcons = !palette.isDark)
    }

    val effectiveFontWeight = resolveFontWeight(settings.fontWeightIndex, settings.boldText)
    val bodyStyle = remember(
        settings.fontSizeSp,
        settings.lineHeightMultiplier,
        settings.letterSpacingSp,
        effectiveFontWeight,
        palette,
    ) {
        TextStyle(
            fontSize = settings.fontSizeSp.sp,
            lineHeight = (settings.fontSizeSp * settings.lineHeightMultiplier).sp,
            letterSpacing = settings.letterSpacingSp.sp,
            fontWeight = effectiveFontWeight,
            color = palette.textColor,
        )
    }

    // Zero-Recomposition 60fps Drag State
    var activeDirection by remember { mutableStateOf<ReaderTurnDirection?>(null) }
    val dragOffsetState = remember { mutableFloatStateOf(0f) }
    var isSettling by remember { mutableStateOf(false) }
    val settleAnim = remember { Animatable(0f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background),
    ) {
        val statusBarTopDp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val navBarBottomDp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val viewportWidthPx = with(density) { maxWidth.toPx() }
            val effectiveHorizontalPadDp = if (isLandscape16x9) {
                ((maxWidth.value - 560f) / 2f).coerceAtLeast(settings.horizontalPaddingDp)
            } else {
                settings.horizontalPaddingDp
            }
            val chromeReserveDp = (if (settings.showHeaderFooter) 52f else 12f) +
                statusBarTopDp.value + navBarBottomDp.value
            val contentWidthPx = with(density) {
                (maxWidth.value - effectiveHorizontalPadDp * 2f).coerceAtLeast(120f).dp.toPx().toInt()
            }
            val contentHeightPx = with(density) {
                (maxHeight.value - chromeReserveDp - settings.verticalPaddingDp * 2f)
                    .coerceAtLeast(160f).dp.toPx().toInt()
            }
            val firstPageHeaderReservePx = with(density) { 54.dp.toPx().toInt() }

            val paginationSpec = PaginationSpec(
                widthPx = contentWidthPx,
                heightPx = contentHeightPx,
                fontSizeSp = settings.fontSizeSp,
                lineHeightMultiplier = settings.lineHeightMultiplier,
                letterSpacingSp = settings.letterSpacingSp,
                paragraphSpacingLines = if (settings.paragraphGapEnabled) 1 else 0,
                firstLineIndent = settings.firstLineIndent,
                boldText = settings.fontWeightIndex >= 2,
            )

            val chapterCache = remember(fullText, chapters, paginationSpec, bodyStyle) {
                mutableMapOf<Int, List<PaginatedPage>>()
            }

            fun getChapterPages(chIdx: Int): List<PaginatedPage> {
                if (chIdx !in chapters.indices) return emptyList()
                return chapterCache.getOrPut(chIdx) {
                    val ch = chapters[chIdx]
                    TextPaginator.paginateChapter(
                        textMeasurer = textMeasurer,
                        chapterIndex = chIdx,
                        chapterTitle = ch.title,
                        rawChapterText = LegadoTxtTocEngine.sliceChapterText(fullText, ch),
                        bodyStyle = bodyStyle,
                        spec = paginationSpec,
                        firstPageHeaderReservePx = firstPageHeaderReservePx,
                    )
                }
            }

            val currentPages = remember(chapterCache, currentChapterIdx) {
                getChapterPages(currentChapterIdx)
            }
            val prevChapterLastPage = remember(chapterCache, currentChapterIdx) {
                if (currentChapterIdx > 0) getChapterPages(currentChapterIdx - 1).lastOrNull() else null
            }
            val nextChapterFirstPage = remember(chapterCache, currentChapterIdx) {
                if (currentChapterIdx < chapters.lastIndex) getChapterPages(currentChapterIdx + 1).firstOrNull() else null
            }

            LaunchedEffect(currentChapterIdx, currentPages) {
                if (currentPages.isEmpty()) return@LaunchedEffect
                when {
                    jumpToLastPageOnChapterChange -> {
                        currentPageInChapter = currentPages.lastIndex
                        jumpToLastPageOnChapterChange = false
                        targetCharOffsetOnLoad = null
                    }

                    targetCharOffsetOnLoad != null -> {
                        currentPageInChapter = TextPaginator.findPageForCharOffset(
                            currentPages,
                            targetCharOffsetOnLoad ?: 0,
                        )
                        targetCharOffsetOnLoad = null
                    }

                    else -> {
                        currentPageInChapter = currentPageInChapter.coerceIn(0, currentPages.lastIndex)
                    }
                }
            }

            val safePageIdx = currentPageInChapter.coerceIn(0, (currentPages.size - 1).coerceAtLeast(0))
            val currentPage = currentPages.getOrNull(safePageIdx)
            val previousPage: PaginatedPage? = if (safePageIdx > 0) {
                currentPages.getOrNull(safePageIdx - 1)
            } else {
                prevChapterLastPage
            }
            val nextPage: PaginatedPage? = if (safePageIdx < currentPages.lastIndex) {
                currentPages.getOrNull(safePageIdx + 1)
            } else {
                nextChapterFirstPage
            }

            LaunchedEffect(currentChapterIdx, safePageIdx, currentPage?.startCharOffset, chapters.size) {
                val chTitle = chapters.getOrNull(currentChapterIdx)?.title ?: ""
                onProgressChanged(
                    currentChapterIdx,
                    currentPage?.startCharOffset ?: 0,
                    chTitle,
                    chapters.size,
                )
            }

            fun commitTurn(direction: ReaderTurnDirection) {
                when (direction) {
                    ReaderTurnDirection.NEXT -> {
                        if (safePageIdx < currentPages.lastIndex) {
                            currentPageInChapter = safePageIdx + 1
                        } else if (currentChapterIdx < chapters.lastIndex) {
                            currentChapterIdx++
                            currentPageInChapter = 0
                        } else {
                            autoPageRunning = false
                        }
                    }

                    ReaderTurnDirection.PREVIOUS -> {
                        if (safePageIdx > 0) {
                            currentPageInChapter = safePageIdx - 1
                        } else if (currentChapterIdx > 0) {
                            jumpToLastPageOnChapterChange = true
                            currentChapterIdx--
                        }
                    }
                }
            }

            fun triggerAnimatedTurn(direction: ReaderTurnDirection) {
                if (isSettling) return
                val available = if (direction == ReaderTurnDirection.NEXT) nextPage != null else previousPage != null
                if (!available) {
                    if (direction == ReaderTurnDirection.NEXT) autoPageRunning = false
                    return
                }

                if (settings.transitionMode == ReaderTransitionMode.NONE) {
                    commitTurn(direction)
                    return
                }

                val targetOffset = if (direction == ReaderTurnDirection.NEXT) -viewportWidthPx else viewportWidthPx
                val duration = ReaderPageTransitionPolicy.settleDurationMillis(
                    mode = settings.transitionMode,
                    currentOffsetPx = 0f,
                    targetOffsetPx = targetOffset,
                    pageExtentPx = viewportWidthPx,
                    baseDurationMillis = settings.pageTurnDurationMs,
                )
                coroutineScope.launch {
                    isSettling = true
                    activeDirection = direction
                    dragOffsetState.floatValue = 0f
                    settleAnim.snapTo(0f)
                    settleAnim.animateTo(
                        targetValue = targetOffset,
                        animationSpec = tween(
                            durationMillis = duration,
                            easing = HyperOsMotion.PageSettleEasing,
                        ),
                    ) {
                        dragOffsetState.floatValue = value
                    }
                    commitTurn(direction)
                    dragOffsetState.floatValue = 0f
                    activeDirection = null
                    isSettling = false
                }
            }

            // Live Auto-Page Turn loop (smooth Parallax / Cover / Slide turning at user-set interval)
            LaunchedEffect(
                autoPageRunning,
                settings.autoPageIntervalSec,
                currentChapterIdx,
                safePageIdx,
                showHud,
                showSettingsSheet,
                showTocSheet,
                showSearchSheet,
            ) {
                if (autoPageRunning && !showHud && !showSettingsSheet && !showTocSheet && !showSearchSheet) {
                    delay(settings.autoPageIntervalSec.coerceIn(3, 30) * 1000L)
                    if (autoPageRunning && !showHud) {
                        triggerAnimatedTurn(ReaderTurnDirection.NEXT)
                    }
                }
            }

            if (settings.transitionMode == ReaderTransitionMode.SCROLL) {
                val scrollState = rememberScrollState()
                LaunchedEffect(currentChapterIdx) { scrollState.scrollTo(0) }
                val ch = chapters.getOrNull(currentChapterIdx)
                val chapterText = remember(fullText, ch, settings.firstLineIndent, settings.paragraphGapEnabled) {
                    if (ch != null) {
                        TextPaginator.formatChapterBody(
                            rawChapterText = LegadoTxtTocEngine.sliceChapterText(fullText, ch),
                            chapterTitle = ch.title,
                            firstLineIndent = settings.firstLineIndent,
                            extraParagraphGap = settings.paragraphGapEnabled,
                        )
                    } else {
                        fullText
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .pointerInput(Unit) {
                            detectTapGestures { showHud = !showHud }
                        },
                ) {
                    if (settings.showHeaderFooter) {
                        ReaderHeaderRow(
                            chapterTitle = ch?.title ?: book.name,
                            pageHint = "${currentChapterIdx + 1}/${chapters.size} 章",
                            palette = palette,
                        )
                    }
                    Box(
                        contentAlignment = Alignment.TopCenter,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(scrollState)
                            .padding(
                                horizontal = effectiveHorizontalPadDp.dp,
                                vertical = settings.verticalPaddingDp.dp,
                            ),
                    ) {
                        Column(modifier = Modifier.widthIn(max = 580.dp).fillMaxWidth()) {
                            Text(
                                text = ch?.title ?: book.name,
                                fontSize = (settings.fontSizeSp + 3.5f).sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.textColor,
                                textAlign = if (settings.titleCentered) TextAlign.Center else TextAlign.Start,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(text = chapterText, style = bodyStyle)
                            Spacer(modifier = Modifier.height(28.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                ChapterNavChip(
                                    label = "上一章",
                                    enabled = currentChapterIdx > 0,
                                    palette = palette,
                                    modifier = Modifier.weight(1f),
                                ) { if (currentChapterIdx > 0) currentChapterIdx-- }
                                ChapterNavChip(
                                    label = "下一章",
                                    enabled = currentChapterIdx < chapters.lastIndex,
                                    palette = palette,
                                    modifier = Modifier.weight(1f),
                                ) { if (currentChapterIdx < chapters.lastIndex) currentChapterIdx++ }
                            }
                            Spacer(modifier = Modifier.height(24.dp))
                        }
                    }
                }
            } else {
                // Full-bleed edge-to-edge 60fps Paginated Page-Turn Surface
                val mode = settings.transitionMode
                val parallaxFraction = settings.parallaxFraction

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clipToBounds()
                        .pointerInput(
                            settings.tapZoneMode,
                            mode,
                            currentChapterIdx,
                            safePageIdx,
                            currentPages.size,
                            showHud,
                        ) {
                            detectTapGestures { offset ->
                                if (showHud) {
                                    showHud = false
                                    return@detectTapGestures
                                }
                                val xRatio = offset.x / size.width.coerceAtLeast(1)
                                val yRatio = offset.y / size.height.coerceAtLeast(1)

                                when (settings.tapZoneMode) {
                                    ReaderTapZoneMode.CLASSIC -> when {
                                        xRatio < 0.32f -> triggerAnimatedTurn(ReaderTurnDirection.PREVIOUS)
                                        xRatio > 0.68f -> triggerAnimatedTurn(ReaderTurnDirection.NEXT)
                                        else -> showHud = true
                                    }

                                    ReaderTapZoneMode.ONE_HAND_RIGHT -> when {
                                        xRatio in 0.30f..0.70f && yRatio in 0.28f..0.72f -> showHud = true
                                        xRatio < 0.30f && yRatio < 0.55f -> triggerAnimatedTurn(ReaderTurnDirection.PREVIOUS)
                                        else -> triggerAnimatedTurn(ReaderTurnDirection.NEXT)
                                    }

                                    ReaderTapZoneMode.TAP_NEXT_ONLY -> when {
                                        xRatio in 0.32f..0.68f && yRatio in 0.30f..0.70f -> showHud = true
                                        else -> triggerAnimatedTurn(ReaderTurnDirection.NEXT)
                                    }
                                }
                            }
                        }
                        .pointerInput(
                            mode,
                            settings.pageTurnDurationMs,
                            currentChapterIdx,
                            safePageIdx,
                            previousPage != null,
                            nextPage != null,
                            viewportWidthPx,
                        ) {
                            var lockedDirection: ReaderTurnDirection? = null
                            var totalDelta = 0f
                            var lastDelta = 0f
                            val velocityTracker = VelocityTracker()

                            detectHorizontalDragGestures(
                                onDragStart = {
                                    if (isSettling) return@detectHorizontalDragGestures
                                    showHud = false
                                    autoPageRunning = false
                                    lockedDirection = null
                                    totalDelta = 0f
                                    lastDelta = 0f
                                    dragOffsetState.floatValue = 0f
                                    velocityTracker.resetTracking()
                                },
                                onHorizontalDrag = { change, dragAmount ->
                                    if (isSettling) return@detectHorizontalDragGestures
                                    change.consume()
                                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                                    totalDelta += dragAmount
                                    if (dragAmount != 0f) lastDelta = dragAmount
                                    if (lockedDirection == null && totalDelta != 0f) {
                                        val dir = if (totalDelta > 0f) {
                                            ReaderTurnDirection.PREVIOUS
                                        } else {
                                            ReaderTurnDirection.NEXT
                                        }
                                        val canMove = if (dir == ReaderTurnDirection.PREVIOUS) {
                                            previousPage != null
                                        } else {
                                            nextPage != null
                                        }
                                        if (canMove) {
                                            lockedDirection = dir
                                            activeDirection = dir
                                        }
                                    }
                                    val dir = lockedDirection ?: return@detectHorizontalDragGestures
                                    dragOffsetState.floatValue = when (dir) {
                                        ReaderTurnDirection.PREVIOUS -> totalDelta.coerceIn(0f, viewportWidthPx)
                                        ReaderTurnDirection.NEXT -> totalDelta.coerceIn(-viewportWidthPx, 0f)
                                    }
                                },
                                onDragCancel = {
                                    if (isSettling) return@detectHorizontalDragGestures
                                    val startVal = dragOffsetState.floatValue
                                    coroutineScope.launch {
                                        isSettling = true
                                        settleAnim.snapTo(startVal)
                                        settleAnim.animateTo(
                                            targetValue = 0f,
                                            animationSpec = tween(180, easing = HyperOsMotion.PageSettleEasing),
                                        ) {
                                            dragOffsetState.floatValue = value
                                        }
                                        dragOffsetState.floatValue = 0f
                                        activeDirection = null
                                        isSettling = false
                                    }
                                },
                                onDragEnd = {
                                    if (isSettling) return@detectHorizontalDragGestures
                                    val dir = lockedDirection ?: return@detectHorizontalDragGestures
                                    val curOffset = dragOffsetState.floatValue
                                    val snap = ReaderPageTransition(
                                        direction = dir,
                                        offsetPx = curOffset,
                                        pageExtentPx = viewportWidthPx,
                                        dragging = true,
                                    )
                                    val velocityX = velocityTracker.calculateVelocity().x
                                    val decision = ReaderPageTransitionPolicy.release(
                                        transition = snap,
                                        velocityPxPerSecond = velocityX,
                                        lastDragDeltaPx = lastDelta,
                                    )
                                    val duration = ReaderPageTransitionPolicy.settleDurationMillis(
                                        mode = mode,
                                        currentOffsetPx = curOffset,
                                        targetOffsetPx = decision.targetOffsetPx,
                                        pageExtentPx = viewportWidthPx,
                                        baseDurationMillis = settings.pageTurnDurationMs,
                                    )
                                    coroutineScope.launch {
                                        isSettling = true
                                        if (duration > 0) {
                                            settleAnim.snapTo(curOffset)
                                            settleAnim.animateTo(
                                                targetValue = decision.targetOffsetPx,
                                                animationSpec = tween(
                                                    durationMillis = duration,
                                                    easing = HyperOsMotion.PageSettleEasing,
                                                ),
                                            ) {
                                                dragOffsetState.floatValue = value
                                            }
                                        }
                                        if (decision.commit) {
                                            commitTurn(dir)
                                        }
                                        dragOffsetState.floatValue = 0f
                                        activeDirection = null
                                        isSettling = false
                                    }
                                },
                            )
                        },
                ) {
                    val dir = activeDirection
                    val currentOnTop = dir == ReaderTurnDirection.NEXT && mode != ReaderTransitionMode.FADE

                    @Composable
                    fun NextPageLayer() {
                        if (dir == ReaderTurnDirection.NEXT && nextPage != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        val off = dragOffsetState.floatValue
                                        val prog = (abs(off) / viewportWidthPx).coerceIn(0f, 1f)
                                        when (mode) {
                                            ReaderTransitionMode.PARALLAX ->
                                                translationX = (viewportWidthPx + off) * parallaxFraction
                                            ReaderTransitionMode.SLIDE ->
                                                translationX = viewportWidthPx + off
                                            ReaderTransitionMode.FADE ->
                                                alpha = prog
                                            else -> translationX = 0f
                                        }
                                    }
                                    .background(palette.background),
                            ) {
                                BookPageSheetContent(
                                    bookName = book.name,
                                    page = nextPage,
                                    totalChapters = chapters.size,
                                    bodyStyle = bodyStyle,
                                    settings = settings,
                                    horizontalPadDp = effectiveHorizontalPadDp,
                                )
                                if (mode == ReaderTransitionMode.PARALLAX || mode == ReaderTransitionMode.COVER) {
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        val prog = (abs(dragOffsetState.floatValue) / viewportWidthPx).coerceIn(0f, 1f)
                                        val maxDim = if (mode == ReaderTransitionMode.PARALLAX) 0.14f else 0.10f
                                        val dim = ((1f - prog) * maxDim).coerceIn(0f, maxDim)
                                        if (dim > 0.002f) drawRect(Color.Black.copy(alpha = dim))
                                    }
                                }
                            }
                        }
                    }

                    @Composable
                    fun CurrentPageLayer() {
                        if (currentPage != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        val off = dragOffsetState.floatValue
                                        val prog = (abs(off) / viewportWidthPx).coerceIn(0f, 1f)
                                        when (dir) {
                                            ReaderTurnDirection.NEXT -> when (mode) {
                                                ReaderTransitionMode.PARALLAX,
                                                ReaderTransitionMode.COVER,
                                                ReaderTransitionMode.SLIDE,
                                                -> translationX = off
                                                ReaderTransitionMode.FADE -> alpha = 1f - prog * 0.35f
                                                else -> Unit
                                            }

                                            ReaderTurnDirection.PREVIOUS -> when (mode) {
                                                ReaderTransitionMode.PARALLAX -> translationX = off * parallaxFraction
                                                ReaderTransitionMode.SLIDE -> translationX = off
                                                ReaderTransitionMode.FADE -> alpha = 1f - prog * 0.35f
                                                else -> Unit
                                            }

                                            null -> Unit
                                        }
                                    }
                                    .background(palette.background),
                            ) {
                                BookPageSheetContent(
                                    bookName = book.name,
                                    page = currentPage,
                                    totalChapters = chapters.size,
                                    bodyStyle = bodyStyle,
                                    settings = settings,
                                    horizontalPadDp = effectiveHorizontalPadDp,
                                )
                                if (dir == ReaderTurnDirection.PREVIOUS &&
                                    (mode == ReaderTransitionMode.PARALLAX || mode == ReaderTransitionMode.COVER)
                                ) {
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        val prog = (abs(dragOffsetState.floatValue) / viewportWidthPx).coerceIn(0f, 1f)
                                        val maxDim = if (mode == ReaderTransitionMode.PARALLAX) 0.14f else 0.10f
                                        val dim = (prog * maxDim).coerceIn(0f, maxDim)
                                        if (dim > 0.002f) drawRect(Color.Black.copy(alpha = dim))
                                    }
                                }
                            }
                        }
                    }

                    @Composable
                    fun PreviousPageLayer() {
                        if (dir == ReaderTurnDirection.PREVIOUS && previousPage != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        val off = dragOffsetState.floatValue
                                        val prog = (abs(off) / viewportWidthPx).coerceIn(0f, 1f)
                                        when (mode) {
                                            ReaderTransitionMode.PARALLAX,
                                            ReaderTransitionMode.COVER,
                                            ReaderTransitionMode.SLIDE,
                                            -> translationX = -viewportWidthPx + off
                                            ReaderTransitionMode.FADE -> alpha = prog
                                            else -> Unit
                                        }
                                    }
                                    .background(palette.background),
                            ) {
                                BookPageSheetContent(
                                    bookName = book.name,
                                    page = previousPage,
                                    totalChapters = chapters.size,
                                    bodyStyle = bodyStyle,
                                    settings = settings,
                                    horizontalPadDp = effectiveHorizontalPadDp,
                                )
                            }
                        }
                    }

                    if (currentOnTop) {
                        NextPageLayer()
                        CurrentPageLayer()
                    } else {
                        CurrentPageLayer()
                        PreviousPageLayer()
                        if (mode == ReaderTransitionMode.FADE) {
                            NextPageLayer()
                        }
                    }

                    // Dynamic Legado Parallax (18dp) / Cover (36dp) edge shadow through status bar
                    if (dir != null && (mode == ReaderTransitionMode.PARALLAX || mode == ReaderTransitionMode.COVER)) {
                        val isParallax = mode == ReaderTransitionMode.PARALLAX
                        val shadowWidthPx = with(density) {
                            (if (isParallax) ReaderParallaxPolicy.shadowWidthDp else ReaderCoverShadowPolicy.widthDp).dp.toPx()
                        }
                        val baseColor = Color(
                            if (isParallax) ReaderParallaxPolicy.shadowColorArgb else ReaderCoverShadowPolicy.colorArgb,
                        )
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val off = dragOffsetState.floatValue
                            val prog = (abs(off) / viewportWidthPx).coerceIn(0f, 1f)
                            if (prog > 0f && prog < 1f) {
                                val edgeX = ReaderCoverShadowPolicy.edgePx(dir, off, viewportWidthPx)
                                val fade = if (isParallax) {
                                    ReaderParallaxPolicy.shadowFade(dir, prog, viewportWidthPx, shadowWidthPx)
                                } else {
                                    1f
                                }
                                if (fade > 0.01f) {
                                    drawRect(
                                        brush = Brush.horizontalGradient(
                                            colors = listOf(
                                                baseColor.copy(alpha = baseColor.alpha * fade),
                                                Color.Transparent,
                                            ),
                                            startX = edgeX,
                                            endX = edgeX + shadowWidthPx,
                                        ),
                                        topLeft = Offset(edgeX, 0f),
                                        size = Size(shadowWidthPx, size.height),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Optional eye-care warm soft-glow overlay
        if (settings.warmGlowOverlayAlpha > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFFFFB74D).copy(alpha = settings.warmGlowOverlayAlpha)),
            )
        }

        // Subtle live indicator pill when Auto-Page is active and HUD is hidden
        AnimatedVisibility(
            visible = autoPageRunning && !showHud,
            enter = fadeIn(tween(200)) + scaleIn(initialScale = 0.85f),
            exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.85f),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(end = 14.dp, bottom = 24.dp),
        ) {
            Box(
                modifier = Modifier
                    .hyperOsPressScale(hapticOnTap = true) { autoPageRunning = false }
                    .miuixSoftGlowSurface(
                        backdrop = null,
                        shape = RoundedCornerShape(16.dp),
                        isDark = palette.isDark,
                        tintColor = if (palette.isDark) Color(0xFF222228) else Color(0xFFFAFAFC),
                        elevation = 8.dp,
                    )
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = MiuixReaderIcons.AutoPause,
                        contentDescription = "暂停自动翻页",
                        tint = MiuixTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "自动翻页中 (${settings.autoPageIntervalSec}s)",
                        fontSize = 11.sp,
                        color = MiuixTheme.colorScheme.primary,
                    )
                }
            }
        }

        // Separated Miuix Top HUD: Left circular back button + Right book/chapter capsule (Requirement #3)
        AnimatedVisibility(
            visible = showHud,
            enter = fadeIn(tween(220, easing = HyperOsMotion.EaseOutQuint)) +
                slideInVertically(tween(260, easing = HyperOsMotion.EaseOutQuint)) { -it / 2 },
            exit = fadeOut(tween(160)) +
                slideOutVertically(tween(180)) { -it / 2 },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            val hudText = if (palette.isDark) Color(0xFFF2F2F7) else Color(0xFF1C1C1E)
            val hudBg = if (palette.isDark) Color(0xFF202026) else Color(0xFFFAFAFC)
            val currentChapterTitle = chapters.getOrNull(currentChapterIdx)?.title ?: "正文"

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                // Detached Miuix circular back control
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(44.dp)
                        .hyperOsPressScale(pressedScale = 0.90f, hapticOnTap = true) {
                            autoPageRunning = false
                            onBack()
                        }
                        .miuixSoftGlowSurface(
                            backdrop = null,
                            shape = CircleShape,
                            isDark = palette.isDark,
                            tintColor = hudBg,
                            elevation = 10.dp,
                        ),
                ) {
                    Icon(
                        imageVector = MiuixReaderIcons.BackChevron,
                        contentDescription = "返回书架",
                        tint = hudText,
                        modifier = Modifier.size(20.dp),
                    )
                }

                // Detached Miuix capsule showing ONLY Book Title (large) + Chapter Title (small)
                Column(
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .miuixSoftGlowSurface(
                            backdrop = null,
                            shape = RoundedCornerShape(22.dp),
                            isDark = palette.isDark,
                            tintColor = hudBg,
                            elevation = 10.dp,
                        )
                        .padding(horizontal = 16.dp),
                ) {
                    Text(
                        text = book.name,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = hudText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = currentChapterTitle,
                        fontSize = 11.sp,
                        color = hudText.copy(alpha = 0.62f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Clean 4-Icon Bottom Floating HUD Bar (Requirement #2: TOC / AutoPage / Search / Settings)
        AnimatedVisibility(
            visible = showHud && !showTocSheet && !showSettingsSheet && !showSearchSheet,
            enter = fadeIn(tween(220, easing = HyperOsMotion.EaseOutQuint)) +
                slideInVertically(tween(280, easing = HyperOsMotion.EaseOutQuint)) { it / 2 },
            exit = fadeOut(tween(160)) +
                slideOutVertically(tween(180)) { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            val hudText = if (palette.isDark) Color(0xFFF2F2F7) else Color(0xFF1C1C1E)
            val hudBg = if (palette.isDark) Color(0xFF202026) else Color(0xFFFAFAFC)
            var sliderChapter by remember(currentChapterIdx) {
                mutableFloatStateOf(currentChapterIdx.toFloat())
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .miuixSoftGlowSurface(
                        backdrop = null,
                        shape = RoundedCornerShape(24.dp),
                        isDark = palette.isDark,
                        tintColor = hudBg,
                        elevation = 14.dp,
                    )
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                // Chapter progress slider with minimalist icon steppers
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    ReaderIconCircleButton(
                        icon = MiuixReaderIcons.BackChevron,
                        contentDescription = "上一章",
                        enabled = currentChapterIdx > 0,
                        tint = hudText,
                        size = 34.dp,
                        iconSize = 17.dp,
                    ) {
                        if (currentChapterIdx > 0) {
                            currentChapterIdx--
                            currentPageInChapter = 0
                        }
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        val maxRange = (chapters.size - 1).coerceAtLeast(1).toFloat()
                        Slider(
                            value = sliderChapter.coerceIn(0f, maxRange),
                            onValueChange = {
                                sliderChapter = it
                                val idx = it.roundToInt().coerceIn(0, (chapters.size - 1).coerceAtLeast(0))
                                if (idx != currentChapterIdx) {
                                    currentChapterIdx = idx
                                    currentPageInChapter = 0
                                }
                            },
                            valueRange = 0f..maxRange,
                        )
                    }
                    ReaderIconCircleButton(
                        icon = MiuixReaderIcons.NextChevron,
                        contentDescription = "下一章",
                        enabled = currentChapterIdx < chapters.lastIndex,
                        tint = hudText,
                        size = 34.dp,
                        iconSize = 17.dp,
                    ) {
                        if (currentChapterIdx < chapters.lastIndex) {
                            currentChapterIdx++
                            currentPageInChapter = 0
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 4 Crisp Miuix Icon-Only Action Buttons: 目录 / 自动翻页 / 搜索 / 设置
                Row(
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    ReaderIconCircleButton(
                        icon = MiuixReaderIcons.TocList,
                        contentDescription = "目录",
                        tint = hudText,
                    ) { showTocSheet = true }

                    ReaderIconCircleButton(
                        icon = if (autoPageRunning) MiuixReaderIcons.AutoPause else MiuixReaderIcons.AutoPlay,
                        contentDescription = "自动翻页",
                        highlighted = autoPageRunning,
                        tint = if (autoPageRunning) MiuixTheme.colorScheme.primary else hudText,
                    ) {
                        autoPageRunning = !autoPageRunning
                        if (autoPageRunning) showHud = false
                    }

                    ReaderIconCircleButton(
                        icon = MiuixReaderIcons.Search,
                        contentDescription = "全书搜索",
                        tint = hudText,
                    ) { showSearchSheet = true }

                    ReaderIconCircleButton(
                        icon = MiuixReaderIcons.Settings,
                        contentDescription = "阅读设置",
                        tint = hudText,
                    ) { showSettingsSheet = true }
                }
            }
        }

        // Legado-Style Unified Reader Settings Sheet (Requirements #1, #2, #5, #6, #7)
        OverlayBottomSheet(
            show = showSettingsSheet,
            title = "阅读设置",
            insideMargin = DpSize(16.dp, 0.dp),
            defaultWindowInsetsPadding = false,
            onDismissRequest = { showSettingsSheet = false },
        ) {
            val settingsTabs = listOf("主题", "排版", "翻页", "分章")
            val pagerState = rememberPagerState(initialPage = 0, pageCount = { settingsTabs.size })

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(if (isLandscape16x9) 0.78f else 0.64f)
                    .padding(bottom = navBarBottomDp + 12.dp),
            ) {
                MiuixSegmentedTabs(
                    tabs = settingsTabs,
                    selectedIndex = pagerState.currentPage,
                    onSelected = { target ->
                        coroutineScope.launch {
                            pagerState.animateScrollToPage(
                                page = target,
                                animationSpec = tween(280, easing = HyperOsMotion.EaseOutQuint),
                            )
                        }
                    },
                )
                Spacer(modifier = Modifier.height(12.dp))

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                ) { page ->
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = 16.dp),
                    ) {
                        when (page) {
                            0 -> {
                                // Tab 0: Legado GlobalThemePage style (Day/Night quick switch + Aa cards + Eye care)
                                Card(modifier = Modifier.fillMaxWidth()) {
                                    Column {
                                        SwitchPreference(
                                            title = "夜间阅读模式",
                                            summary = if (palette.isDark) "当前为暗色纸张（状态栏已自动反白）" else "一键切换至暗夜深灰纸张",
                                            checked = palette.isDark,
                                            onCheckedChange = { dark ->
                                                PlatformBridge.hapticLight()
                                                onUpdateSettings(
                                                    settings.copy(
                                                        palette = if (dark) ReadingPalette.NIGHT_GRAY else ReadingPalette.WARM_SEPIA,
                                                    ),
                                                )
                                            },
                                        )
                                    }
                                }

                                Card(modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Text(
                                            text = "主题预设（纸张与文字配色）",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = MiuixTheme.colorScheme.onSurface,
                                        )
                                        Spacer(modifier = Modifier.height(12.dp))
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            ReadingPalette.entries.forEach { option ->
                                                val selected = option == settings.palette
                                                Column(
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .hyperOsPressScale(pressedScale = 0.93f, hapticOnTap = true) {
                                                            onUpdateSettings(settings.copy(palette = option))
                                                        },
                                                ) {
                                                    Box(
                                                        contentAlignment = Alignment.Center,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(44.dp)
                                                            .clip(RoundedCornerShape(12.dp))
                                                            .background(option.background)
                                                            .border(
                                                                width = if (selected) 2.2.dp else 1.dp,
                                                                color = if (selected) {
                                                                    MiuixTheme.colorScheme.primary
                                                                } else {
                                                                    MiuixTheme.colorScheme.outline
                                                                },
                                                                shape = RoundedCornerShape(12.dp),
                                                            ),
                                                    ) {
                                                        Text(
                                                            text = "Aa",
                                                            fontSize = 15.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = option.textColor,
                                                        )
                                                    }
                                                    Spacer(modifier = Modifier.height(4.dp))
                                                    Text(
                                                        text = option.displayName.take(2),
                                                        fontSize = 11.sp,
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

                                Card(modifier = Modifier.fillMaxWidth()) {
                                    Column {
                                        SliderPreference(
                                            value = settings.warmGlowOverlayAlpha,
                                            onValueChange = {
                                                onUpdateSettings(settings.copy(warmGlowOverlayAlpha = it))
                                            },
                                            title = "护眼柔光暖色滤镜",
                                            valueText = "${(settings.warmGlowOverlayAlpha * 100 / 0.28f).roundToInt()}%",
                                            valueRange = 0f..0.28f,
                                        )
                                        SwitchPreference(
                                            title = "显示页眉与页脚状态信息",
                                            summary = "展示章节名、页码与全书百分比",
                                            checked = settings.showHeaderFooter,
                                            onCheckedChange = { onUpdateSettings(settings.copy(showHeaderFooter = it)) },
                                        )
                                    }
                                }
                            }

                            1 -> {
                                // Tab 1: Legado TypographyTabs style
                                Card(modifier = Modifier.fillMaxWidth()) {
                                    Column {
                                        SliderPreference(
                                            value = settings.fontSizeSp,
                                            onValueChange = {
                                                onUpdateSettings(settings.copy(fontSizeSp = (it * 2f).roundToInt() / 2f))
                                            },
                                            title = "正文字号",
                                            valueText = "${settings.fontSizeSp} sp",
                                            valueRange = 13f..26f,
                                        )
                                        OverlayDropdownPreference(
                                            title = "正文字重",
                                            summary = listOf("细体 (300)", "常规 (400)", "中等 (500)", "粗体 (700)")
                                                .getOrElse(settings.fontWeightIndex) { "常规 (400)" },
                                            items = listOf("细体 (300)", "常规 (400)", "中等 (500)", "粗体 (700)"),
                                            selectedIndex = settings.fontWeightIndex.coerceIn(0, 3),
                                            onSelectedIndexChange = { idx ->
                                                onUpdateSettings(
                                                    settings.copy(fontWeightIndex = idx, boldText = idx >= 2),
                                                )
                                            },
                                        )
                                        SliderPreference(
                                            value = settings.lineHeightMultiplier,
                                            onValueChange = {
                                                onUpdateSettings(
                                                    settings.copy(lineHeightMultiplier = (it * 20f).roundToInt() / 20f),
                                                )
                                            },
                                            title = "行距倍数",
                                            valueText = "${(settings.lineHeightMultiplier * 100).roundToInt()}%",
                                            valueRange = 1.25f..2.20f,
                                        )
                                        SliderPreference(
                                            value = settings.letterSpacingSp,
                                            onValueChange = {
                                                onUpdateSettings(
                                                    settings.copy(letterSpacingSp = (it * 10f).roundToInt() / 10f),
                                                )
                                            },
                                            title = "字间距",
                                            valueText = "${settings.letterSpacingSp} sp",
                                            valueRange = 0f..2.5f,
                                        )
                                    }
                                }

                                Card(modifier = Modifier.fillMaxWidth()) {
                                    Column {
                                        SliderPreference(
                                            value = settings.horizontalPaddingDp,
                                            onValueChange = {
                                                onUpdateSettings(settings.copy(horizontalPaddingDp = it.roundToInt().toFloat()))
                                            },
                                            title = "左右边距",
                                            valueText = "${settings.horizontalPaddingDp.roundToInt()} dp",
                                            valueRange = 8f..34f,
                                        )
                                        SliderPreference(
                                            value = settings.verticalPaddingDp,
                                            onValueChange = {
                                                onUpdateSettings(settings.copy(verticalPaddingDp = it.roundToInt().toFloat()))
                                            },
                                            title = "上下边距",
                                            valueText = "${settings.verticalPaddingDp.roundToInt()} dp",
                                            valueRange = 4f..26f,
                                        )
                                        SwitchPreference(
                                            title = "段落首行缩进",
                                            summary = "中文段落自动补齐两格全角缩进",
                                            checked = settings.firstLineIndent,
                                            onCheckedChange = { onUpdateSettings(settings.copy(firstLineIndent = it)) },
                                        )
                                        SwitchPreference(
                                            title = "段间空行",
                                            summary = "段落间增加呼吸间距",
                                            checked = settings.paragraphGapEnabled,
                                            onCheckedChange = { onUpdateSettings(settings.copy(paragraphGapEnabled = it)) },
                                        )
                                        SwitchPreference(
                                            title = "章节标题居中",
                                            summary = "切换章节大标题左对齐或居中排版",
                                            checked = settings.titleCentered,
                                            onCheckedChange = { onUpdateSettings(settings.copy(titleCentered = it)) },
                                        )
                                    }
                                }
                            }

                            2 -> {
                                // Tab 2: Legado PageAnim & AutoRead style
                                Card(modifier = Modifier.fillMaxWidth()) {
                                    Column {
                                        OverlayDropdownPreference(
                                            title = "翻页动画",
                                            summary = settings.transitionMode.description,
                                            items = ReaderTransitionMode.entries.map { it.displayName },
                                            selectedIndex = ReaderTransitionMode.entries.indexOf(settings.transitionMode),
                                            onSelectedIndexChange = { idx ->
                                                onUpdateSettings(
                                                    settings.copy(transitionMode = ReaderTransitionMode.fromIndex(idx)),
                                                )
                                            },
                                        )
                                        OverlayDropdownPreference(
                                            title = "点击翻页热区",
                                            summary = settings.tapZoneMode.description,
                                            items = ReaderTapZoneMode.entries.map { it.displayName },
                                            selectedIndex = ReaderTapZoneMode.entries.indexOf(settings.tapZoneMode),
                                            onSelectedIndexChange = { idx ->
                                                onUpdateSettings(
                                                    settings.copy(tapZoneMode = ReaderTapZoneMode.fromIndex(idx)),
                                                )
                                            },
                                        )
                                    }
                                }
                                Card(modifier = Modifier.fillMaxWidth()) {
                                    Column {
                                        SliderPreference(
                                            value = settings.parallaxFraction,
                                            onValueChange = {
                                                onUpdateSettings(
                                                    settings.copy(parallaxFraction = (it * 100f).roundToInt() / 100f),
                                                )
                                            },
                                            title = "视差底层位移比例",
                                            summary = "Legado 默认 22%，越大立体视差越明显",
                                            valueText = "${(settings.parallaxFraction * 100).roundToInt()}%",
                                            valueRange = 0.10f..0.45f,
                                            enabled = settings.transitionMode == ReaderTransitionMode.PARALLAX,
                                        )
                                        SliderPreference(
                                            value = settings.pageTurnDurationMs.toFloat(),
                                            onValueChange = {
                                                onUpdateSettings(
                                                    settings.copy(pageTurnDurationMs = (it / 10f).roundToInt() * 10),
                                                )
                                            },
                                            title = "非线性翻页落位时长",
                                            valueText = "${settings.pageTurnDurationMs} ms",
                                            valueRange = 160f..460f,
                                        )
                                        SliderPreference(
                                            value = settings.autoPageIntervalSec.toFloat(),
                                            onValueChange = {
                                                onUpdateSettings(settings.copy(autoPageIntervalSec = it.roundToInt()))
                                            },
                                            title = "自动翻页间隔",
                                            summary = "点按底栏播放图标即可开启自动视差翻页",
                                            valueText = "${settings.autoPageIntervalSec} 秒/页",
                                            valueRange = 3f..25f,
                                        )
                                    }
                                }
                            }

                            else -> {
                                // Tab 3: Legado TXT TOC Rule & Info
                                val ruleItems = listOf("自动智能匹配（推荐）") +
                                    LegadoTxtTocEngine.defaultRules.map { it.name }
                                val selectedRuleIndex = if (selectedRuleId <= 0L) {
                                    0
                                } else {
                                    (LegadoTxtTocEngine.defaultRules.indexOfFirst { it.id == selectedRuleId } + 1)
                                        .coerceAtLeast(0)
                                }
                                Card(modifier = Modifier.fillMaxWidth()) {
                                    Column {
                                        OverlayDropdownPreference(
                                            title = "TXT 分章正则规则",
                                            summary = "已识别 ${chapters.size} 章 · 兼容 Legado txtTocRule",
                                            items = ruleItems,
                                            selectedIndex = selectedRuleIndex,
                                            onSelectedIndexChange = { idx ->
                                                selectedRuleId = if (idx == 0) {
                                                    -1L
                                                } else {
                                                    LegadoTxtTocEngine.defaultRules[idx - 1].id
                                                }
                                                currentChapterIdx = 0
                                                currentPageInChapter = 0
                                            },
                                        )
                                    }
                                }
                                Card(modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Text(
                                            text = "本书信息",
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MiuixTheme.colorScheme.onSurface,
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "格式：${book.format.badge} · 约 ${fullText.length / 1000} 千字 · 共 ${chapters.size} 章",
                                            fontSize = 12.sp,
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Full-Book Keyword Search OverlayBottomSheet (Requirement #2)
        OverlayBottomSheet(
            show = showSearchSheet,
            title = "全书搜索",
            insideMargin = DpSize(16.dp, 0.dp),
            defaultWindowInsetsPadding = false,
            onDismissRequest = { showSearchSheet = false },
        ) {
            val hits = remember(searchQuery, fullText, chapters) {
                val q = searchQuery.trim()
                if (q.length < 1) {
                    emptyList()
                } else {
                    val found = mutableListOf<SearchHit>()
                    for (ch in chapters) {
                        if (found.size >= 80) break
                        val body = LegadoTxtTocEngine.sliceChapterText(fullText, ch)
                        var idx = body.indexOf(q, ignoreCase = true)
                        while (idx >= 0 && found.size < 80) {
                            val start = (idx - 16).coerceAtLeast(0)
                            val end = (idx + q.length + 28).coerceAtMost(body.length)
                            val snippet = body.substring(start, end).replace('\n', ' ')
                            found += SearchHit(
                                chapterIndex = ch.index,
                                chapterTitle = ch.title,
                                charOffsetInChapter = idx,
                                snippet = snippet,
                            )
                            idx = body.indexOf(q, startIndex = idx + q.length, ignoreCase = true)
                        }
                    }
                    found
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(if (isLandscape16x9) 0.78f else 0.66f),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MiuixTheme.colorScheme.surfaceContainer)
                        .padding(horizontal = 12.dp, vertical = 11.dp),
                ) {
                    Icon(
                        imageVector = MiuixReaderIcons.Search,
                        contentDescription = null,
                        tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.size(18.dp),
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "输入关键词检索全书正文...",
                                fontSize = 14.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                fontSize = 14.sp,
                                color = MiuixTheme.colorScheme.onSurface,
                            ),
                            cursorBrush = SolidColor(MiuixTheme.colorScheme.primary),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = if (searchQuery.isBlank()) "支持中文/英文全书定位跳转" else "共找到 ${hits.size} 处匹配",
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Spacer(modifier = Modifier.height(6.dp))
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(bottom = navBarBottomDp + 24.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                ) {
                    items(hits) { hit ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .hyperOsPressScale(pressedScale = 0.98f, hapticOnTap = true) {
                                    currentChapterIdx = hit.chapterIndex
                                    targetCharOffsetOnLoad = hit.charOffsetInChapter
                                    showSearchSheet = false
                                    showHud = false
                                },
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = hit.chapterTitle,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MiuixTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "...${hit.snippet}...",
                                    fontSize = 13.sp,
                                    color = MiuixTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Full-Height TOC OverlayBottomSheet
        OverlayBottomSheet(
            show = showTocSheet,
            title = "目录 · 共 ${chapters.size} 章",
            insideMargin = DpSize(16.dp, 0.dp),
            defaultWindowInsetsPadding = false,
            onDismissRequest = { showTocSheet = false },
        ) {
            val tocListState = rememberLazyListState(
                initialFirstVisibleItemIndex = (currentChapterIdx - 3).coerceAtLeast(0),
            )
            LazyColumn(
                state = tocListState,
                verticalArrangement = Arrangement.spacedBy(2.dp),
                contentPadding = PaddingValues(top = 4.dp, bottom = navBarBottomDp + 28.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(if (isLandscape16x9) 0.76f else 0.68f),
            ) {
                items(chapters, key = { it.index }) { chapter ->
                    val isCurrent = chapter.index == currentChapterIdx
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (isCurrent) MiuixTheme.colorScheme.primary.copy(alpha = 0.14f)
                                else Color.Transparent,
                            )
                            .clickable {
                                PlatformBridge.hapticLight()
                                currentChapterIdx = chapter.index
                                currentPageInChapter = 0
                                showTocSheet = false
                                showHud = false
                            }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                    ) {
                        Text(
                            text = chapter.title,
                            fontSize = 14.sp,
                            fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isCurrent) {
                                MiuixTheme.colorScheme.primary
                            } else {
                                MiuixTheme.colorScheme.onSurface
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReaderIconCircleButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    enabled: Boolean = true,
    highlighted: Boolean = false,
    size: androidx.compose.ui.unit.Dp = 44.dp,
    iconSize: androidx.compose.ui.unit.Dp = 21.dp,
    onClick: () -> Unit,
) {
    val bg = when {
        highlighted -> MiuixTheme.colorScheme.primary.copy(alpha = 0.16f)
        else -> tint.copy(alpha = 0.08f)
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(bg)
            .then(
                if (enabled) {
                    Modifier.hyperOsPressScale(pressedScale = 0.88f, hapticOnTap = true, onClick = onClick)
                } else {
                    Modifier
                },
            ),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) tint else tint.copy(alpha = 0.30f),
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
private fun BookPageSheetContent(
    bookName: String,
    page: PaginatedPage,
    totalChapters: Int,
    bodyStyle: TextStyle,
    settings: ReaderSettings,
    horizontalPadDp: Float,
) {
    val palette = settings.palette
    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        if (settings.showHeaderFooter) {
            ReaderHeaderRow(
                chapterTitle = page.chapterTitle,
                pageHint = "${page.pageIndexInChapter + 1}/${page.totalPagesInChapter}",
                palette = palette,
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(
                    horizontal = horizontalPadDp.dp,
                    vertical = settings.verticalPaddingDp.dp,
                ),
        ) {
            if (page.isFirstPageOfChapter) {
                Text(
                    text = page.chapterTitle,
                    fontSize = (settings.fontSizeSp + 3.5f).sp,
                    lineHeight = (settings.fontSizeSp + 9f).sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textColor,
                    textAlign = if (settings.titleCentered) TextAlign.Center else TextAlign.Start,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(14.dp))
            }
            Text(
                text = page.text,
                style = bodyStyle,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (settings.showHeaderFooter) {
            val pct = if (totalChapters <= 0) 0 else ((page.chapterIndex + 1) * 100 / totalChapters)
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 5.dp),
            ) {
                Text(
                    text = bookName,
                    fontSize = 10.sp,
                    color = palette.secondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "全书 $pct% · 第 ${page.chapterIndex + 1}/$totalChapters 章",
                    fontSize = 10.sp,
                    color = palette.secondaryText,
                )
            }
        }
    }
}

@Composable
private fun ReaderHeaderRow(
    chapterTitle: String,
    pageHint: String,
    palette: ReadingPalette,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp),
    ) {
        Text(
            text = chapterTitle,
            fontSize = 11.sp,
            color = palette.secondaryText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = pageHint,
            fontSize = 11.sp,
            color = palette.secondaryText,
        )
    }
}

@Composable
private fun ChapterNavChip(
    label: String,
    enabled: Boolean,
    palette: ReadingPalette,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(palette.secondaryText.copy(alpha = if (enabled) 0.14f else 0.06f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 10.dp),
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            color = if (enabled) palette.textColor else palette.secondaryText.copy(alpha = 0.5f),
        )
    }
}
