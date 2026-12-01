package io.miuixreader.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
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
import io.miuixreader.engine.reader.BookContentCache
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
import io.miuixreader.engine.source.BookSourceEngine
import io.miuixreader.engine.sync.BookFilenameParser
import io.miuixreader.engine.sync.ChapterTitleMatcher
import io.miuixreader.engine.txt.LegadoTxtTocEngine
import io.miuixreader.engine.tts.MultiTtsConfig
import io.miuixreader.engine.tts.MultiTtsEngine
import io.miuixreader.engine.tts.TtsReplaceRule
import io.miuixreader.engine.tts.TtsSpeaker
import io.miuixreader.engine.tts.TtsUtterance
import io.miuixreader.model.BookChapter
import io.miuixreader.model.BookFormat
import io.miuixreader.model.LegadoBookSource
import io.miuixreader.model.LegadoTxtTocRule
import io.miuixreader.model.LocalBook
import io.miuixreader.model.OnlineChapter
import io.miuixreader.model.OnlineSearchBook
import io.miuixreader.platform.PlatformBridge
import io.miuixreader.ui.icons.MiuixReaderIcons
import io.miuixreader.ui.miuix.GlassHighlightSize
import io.miuixreader.ui.miuix.HyperOsMotion
import io.miuixreader.ui.miuix.MiuixGlassDropdownPreference
import io.miuixreader.ui.miuix.MiuixSegmentedTabs
import io.miuixreader.ui.miuix.MiuixVerticalFastScroller
import io.miuixreader.ui.miuix.hyperOsPressScale
import io.miuixreader.ui.miuix.miuixSoftGlowSurface
import io.miuixreader.ui.theme.ReaderSettings
import io.miuixreader.ui.theme.ReadingPalette
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.layout.BottomSheetDefaults
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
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
    deferLoading: Boolean = false,
    onlineBookSource: LegadoBookSource? = null,
    allBookSources: List<LegadoBookSource> = emptyList(),
    androidIndexOffset: Int = 0,
    pendingSyncAnchorRemoteIndex: Int? = null,
    pendingSyncAnchorRemoteTitle: String? = null,
    onSyncAnchorCalibrated: (remoteIndex: Int, resolvedLocalIndex: Int, matchedTitle: String) -> Unit = { _, _, _ -> },
    ttsConfig: MultiTtsConfig = MultiTtsConfig(),
    importedTtsSpeakers: List<TtsSpeaker> = emptyList(),
    systemTtsSpeakers: List<TtsSpeaker> = emptyList(),
    ttsReplaceRules: List<TtsReplaceRule> = emptyList(),
    onUpdateTtsConfig: (MultiTtsConfig) -> Unit = {},
    onOpenTtsManager: () -> Unit = {},
    onSwitchOnlineSource: (OnlineSearchBook) -> Unit = {},
    onUpdateSettings: (ReaderSettings) -> Unit,
    onProgressChanged: (chapterIndex: Int, charOffset: Int, chapterTitle: String, totalChapters: Int, userMoved: Boolean) -> Unit,
    onBack: () -> Unit,
) {
    var selectedRuleId by remember(book.id) { mutableStateOf(book.tocRuleId) }
    val isOnlineMode = book.isOnlineBook

    // Online book state (TOC + disk-backed chapter text cache + auto-heal error tracking)
    var onlineChapters by remember(book.id) { mutableStateOf<List<OnlineChapter>>(emptyList()) }
    var onlineError by remember(book.id) { mutableStateOf<String?>(null) }
    val onlineChapterTexts = remember(book.id) { mutableStateMapOf<Int, String>() }
    val onlineChapterErrors = remember(book.id) { mutableStateMapOf<Int, String>() }
    var onlineContentVersion by remember(book.id) { mutableIntStateOf(0) }
    var tocRefreshNonce by remember(book.id) { mutableIntStateOf(0) }
    var chapterRetryNonce by remember(book.id) { mutableIntStateOf(0) }
    var autoRefreshedTocForKey by remember(book.id) { mutableStateOf("") }
    val onlineCacheKey = remember(book.id, book.originSourceUrl, book.onlineBookUrl) {
        if (isOnlineMode) {
            BookSourceEngine.cacheKeyFor(book.originSourceUrl.orEmpty(), book.onlineBookUrl.orEmpty())
        } else {
            ""
        }
    }

    // Instant 0ms hit if preloaded in BookContentCache; otherwise defer heavy disk read & regex
    // until HyperOS open animation completes so launching stays locked at 60fps!
    val initialCached = remember(book.id, selectedRuleId) {
        if (isOnlineMode) {
            null
        } else {
            BookContentCache.get(book.id, selectedRuleId)
                ?: if (book.sampleContent != null) {
                    BookContentCache.loadAndCacheBlocking(book, selectedRuleId)
                } else {
                    null
                }
        }
    }
    var fullText by remember(book.id, book.filePath) {
        mutableStateOf(initialCached?.fullText ?: "")
    }
    var parseResult by remember(book.id, book.filePath) {
        mutableStateOf(initialCached?.parseResult)
    }
    var isLoadingBook by remember(book.id, book.filePath) {
        mutableStateOf(initialCached == null)
    }

    var currentChapterIdx by remember(book.id) {
        mutableIntStateOf(
            if (initialCached != null) {
                ChapterTitleMatcher.resolveChapterIndex(
                    chapters = initialCached.parseResult.chapters,
                    fallbackIndex = book.durChapterIndex,
                    targetTitle = book.durChapterTitle,
                )
            } else {
                book.durChapterIndex.coerceAtLeast(0)
            },
        )
    }
    var currentPageInChapter by remember(book.id) { mutableIntStateOf(0) }
    var currentChapterPageCount by remember(book.id) { mutableIntStateOf(1) }
    var targetCharOffsetOnLoad by remember(book.id) { mutableStateOf<Int?>(book.durChapterPos) }
    var jumpToLastPageOnChapterChange by remember(book.id) { mutableStateOf(false) }
    var initialAnchorResolved by remember(book.id, selectedRuleId) { mutableStateOf(initialCached != null) }
    var lastAppliedRemoteSyncTime by remember(book.id) {
        mutableStateOf(if (book.syncedFromWebDav) book.durChapterTime else 0L)
    }
    var initialEmittedPos by remember(book.id) { mutableStateOf<Pair<Int, Int>?>(null) }

    LaunchedEffect(
        book.id,
        book.filePath,
        selectedRuleId,
        deferLoading,
        onlineBookSource?.bookSourceUrl,
        book.onlineBookUrl,
        book.onlineTocUrl,
        tocRefreshNonce,
    ) {
        if (isOnlineMode) {
            if (deferLoading) return@LaunchedEffect
            val previousTitle = parseResult?.chapters?.getOrNull(currentChapterIdx)?.title
                ?.takeIf { it.isNotBlank() } ?: book.durChapterTitle
            val previousIdx = currentChapterIdx
            isLoadingBook = true
            onlineError = null
            onlineChapterTexts.clear()
            onlineChapterErrors.clear()
            onlineContentVersion++
            // 1. Use local TOC cache unless user/auto-heal requested a live refresh (`tocRefreshNonce > 0`)
            val forceFreshToc = tocRefreshNonce > 0
            val cachedToc = if (forceFreshToc) {
                null
            } else {
                withContext(Dispatchers.Default) {
                    BookSourceEngine.loadCachedToc(onlineCacheKey)
                }
            }
            val resolvedToc: List<OnlineChapter> = if (!cachedToc.isNullOrEmpty()) {
                cachedToc
            } else if (onlineBookSource != null && !book.onlineBookUrl.isNullOrBlank()) {
                BookSourceEngine.fetchToc(
                    source = onlineBookSource,
                    bookUrl = book.onlineBookUrl,
                    knownTocUrl = if (forceFreshToc) null else book.onlineTocUrl,
                    cacheKey = onlineCacheKey,
                ).fold(
                    onSuccess = { it },
                    onFailure = { err ->
                        onlineError = err.message ?: "获取在线目录失败"
                        emptyList()
                    },
                )
            } else {
                onlineError = "未找到对应的书源配置（请在「设置 -> 书源管理」导入对应书源或点击右上角换源）"
                emptyList()
            }

            if (resolvedToc.isNotEmpty()) {
                onlineChapters = resolvedToc
                val mapped = resolvedToc.map { oc ->
                    BookChapter(index = oc.index, title = oc.title, startOffset = 0, endOffset = 0)
                }
                parseResult = LegadoTxtTocEngine.ParseResult(
                    chapters = mapped,
                    matchedRule = LegadoTxtTocRule(
                        id = -200L,
                        name = "在线书源：${onlineBookSource?.bookSourceName ?: "已缓存"}",
                        rule = "Legado BookSource",
                    ),
                )
                initialAnchorResolved = true
                val resolvedOnline = ChapterTitleMatcher.resolveChapterIndexWithConfidence(
                    chapters = mapped,
                    fallbackIndex = previousIdx,
                    targetTitle = previousTitle,
                )
                currentChapterIdx = resolvedOnline.index
                initialEmittedPos = null
                currentPageInChapter = 0
                if (pendingSyncAnchorRemoteIndex != null && !pendingSyncAnchorRemoteTitle.isNullOrBlank()) {
                    val anchorMatch = ChapterTitleMatcher.resolveChapterIndexWithConfidence(
                        chapters = mapped,
                        fallbackIndex = (pendingSyncAnchorRemoteIndex - androidIndexOffset).coerceAtLeast(0),
                        targetTitle = pendingSyncAnchorRemoteTitle,
                    )
                    if (anchorMatch.matchedByTitle) {
                        onSyncAnchorCalibrated(pendingSyncAnchorRemoteIndex, anchorMatch.index, pendingSyncAnchorRemoteTitle)
                    }
                }
            } else {
                onlineChapters = emptyList()
                val errBody = onlineError ?: "未能拉取在线目录"
                fullText = errBody
                parseResult = LegadoTxtTocEngine.splitChapters(errBody)
                currentChapterIdx = 0
            }
            isLoadingBook = false
            return@LaunchedEffect
        }

        val hit = BookContentCache.get(book.id, selectedRuleId)
        if (hit != null) {
            fullText = hit.fullText
            parseResult = hit.parseResult
            if (pendingSyncAnchorRemoteIndex != null && !pendingSyncAnchorRemoteTitle.isNullOrBlank()) {
                val anchorMatch = ChapterTitleMatcher.resolveChapterIndexWithConfidence(
                    chapters = hit.parseResult.chapters,
                    fallbackIndex = (pendingSyncAnchorRemoteIndex - androidIndexOffset).coerceAtLeast(0),
                    targetTitle = pendingSyncAnchorRemoteTitle,
                )
                if (anchorMatch.matchedByTitle) {
                    onSyncAnchorCalibrated(pendingSyncAnchorRemoteIndex, anchorMatch.index, pendingSyncAnchorRemoteTitle)
                }
            }
            currentChapterIdx = if (!initialAnchorResolved) {
                initialAnchorResolved = true
                initialEmittedPos = null
                ChapterTitleMatcher.resolveChapterIndex(
                    chapters = hit.parseResult.chapters,
                    fallbackIndex = book.durChapterIndex,
                    targetTitle = book.durChapterTitle,
                )
            } else {
                currentChapterIdx.coerceIn(0, (hit.parseResult.chapters.size - 1).coerceAtLeast(0))
            }
            isLoadingBook = false
            return@LaunchedEffect
        }
        // Wait for the HyperOS open mask animation to settle before reading multi-MB files!
        if (deferLoading) return@LaunchedEffect

        isLoadingBook = true
        val loaded = withContext(Dispatchers.Default) {
            BookContentCache.loadAndCacheBlocking(book, selectedRuleId)
        }
        fullText = loaded.fullText
        parseResult = loaded.parseResult
        initialAnchorResolved = true
        initialEmittedPos = null
        currentChapterIdx = ChapterTitleMatcher.resolveChapterIndex(
            chapters = loaded.parseResult.chapters,
            fallbackIndex = book.durChapterIndex,
            targetTitle = book.durChapterTitle,
        )
        if (pendingSyncAnchorRemoteIndex != null && !pendingSyncAnchorRemoteTitle.isNullOrBlank()) {
            val anchorMatch = ChapterTitleMatcher.resolveChapterIndexWithConfidence(
                chapters = loaded.parseResult.chapters,
                fallbackIndex = (pendingSyncAnchorRemoteIndex - androidIndexOffset).coerceAtLeast(0),
                targetTitle = pendingSyncAnchorRemoteTitle,
            )
            if (anchorMatch.matchedByTitle) {
                onSyncAnchorCalibrated(pendingSyncAnchorRemoteIndex, anchorMatch.index, pendingSyncAnchorRemoteTitle)
            }
        }
        isLoadingBook = false
    }

    // Polite online chapter fetcher:
    // 1. Loads current chapter first; on failure, auto-refreshes stale TOC once before surfacing error UI (never poisons cache!).
    // 2. Sequentially preloads (+1, +2, -1) with 350ms spacing so shared Wi-Fi IPs never trigger site anti-crawl rate limits!
    LaunchedEffect(
        isOnlineMode,
        currentChapterIdx,
        onlineChapters.size,
        onlineBookSource?.bookSourceUrl,
        onlineCacheKey,
        chapterRetryNonce,
    ) {
        if (!isOnlineMode || onlineChapters.isEmpty()) return@LaunchedEffect
        val src = onlineBookSource ?: return@LaunchedEffect

        val curIdx = currentChapterIdx
        if (curIdx in onlineChapters.indices && onlineChapterTexts[curIdx] == null) {
            onlineChapterErrors.remove(curIdx)
            val curCh = onlineChapters[curIdx]
            val res = BookSourceEngine.fetchChapterContent(src, curCh, onlineCacheKey)
            res.fold(
                onSuccess = { body ->
                    onlineChapterErrors.remove(curIdx)
                    onlineChapterTexts[curIdx] = body
                    onlineContentVersion++
                },
                onFailure = { err ->
                    // Auto-heal once: stale cached TOC URLs often 404 or fail after site changes / Android advances!
                    val healKey = "$onlineCacheKey|$curIdx"
                    if (autoRefreshedTocForKey != healKey) {
                        autoRefreshedTocForKey = healKey
                        BookSourceEngine.deleteCachedToc(onlineCacheKey)
                        tocRefreshNonce++
                    } else {
                        onlineChapterErrors[curIdx] = err.message ?: "本章正文获取失败，请重试或换源"
                        onlineContentVersion++
                    }
                },
            )
        }

        // Only preload neighbors if the current chapter succeeded (don't hammer a failing/blocked source!)
        if (curIdx in onlineChapterErrors) return@LaunchedEffect

        val surroundIndices = listOf(curIdx + 1, curIdx + 2, curIdx - 1)
            .filter { it in onlineChapters.indices && onlineChapterTexts[it] == null }
        for (idx in surroundIndices) {
            delay(350L)
            val ch = onlineChapters.getOrNull(idx) ?: continue
            val body = BookSourceEngine.fetchChapterContent(src, ch, onlineCacheKey).getOrNull()
            if (body != null) {
                onlineChapterErrors.remove(idx)
                onlineChapterTexts[idx] = body
                onlineContentVersion++
            }
        }
    }

    val chapters = parseResult?.chapters.orEmpty()

    // Live-sync observer: if WebDAV auto-sync pulls newer Android progress AFTER opening,
    // refresh stale online TOC if needed, resolve exact chapter by title, and jump seamlessly!
    LaunchedEffect(book.syncedFromWebDav, book.durChapterTime, book.durChapterIndex, book.durChapterTitle, chapters.size) {
        if (!isLoadingBook && chapters.isNotEmpty() && book.syncedFromWebDav && book.durChapterTime > lastAppliedRemoteSyncTime) {
            lastAppliedRemoteSyncTime = book.durChapterTime
            // If Android advanced beyond our cached online TOC, force a fresh live TOC pull first!
            if (isOnlineMode && book.durChapterIndex >= chapters.size && tocRefreshNonce == 0) {
                BookSourceEngine.deleteCachedToc(onlineCacheKey)
                tocRefreshNonce++
                return@LaunchedEffect
            }
            val syncedMatch = ChapterTitleMatcher.resolveChapterIndexWithConfidence(
                chapters = chapters,
                fallbackIndex = book.durChapterIndex,
                targetTitle = book.durChapterTitle,
            )
            val syncedIdx = syncedMatch.index
            if (pendingSyncAnchorRemoteIndex != null && !pendingSyncAnchorRemoteTitle.isNullOrBlank()) {
                val anchorMatch = ChapterTitleMatcher.resolveChapterIndexWithConfidence(
                    chapters = chapters,
                    fallbackIndex = (pendingSyncAnchorRemoteIndex - androidIndexOffset).coerceAtLeast(0),
                    targetTitle = pendingSyncAnchorRemoteTitle,
                )
                if (anchorMatch.matchedByTitle) {
                    onSyncAnchorCalibrated(pendingSyncAnchorRemoteIndex, anchorMatch.index, pendingSyncAnchorRemoteTitle)
                }
            }
            if (syncedIdx != currentChapterIdx || book.durChapterPos != (targetCharOffsetOnLoad ?: -1)) {
                currentChapterIdx = syncedIdx
                targetCharOffsetOnLoad = book.durChapterPos
                jumpToLastPageOnChapterChange = false
                // Reset to null so pagination snapping to page.startCharOffset never triggers a false userMoved!
                initialEmittedPos = null
            }
        }
    }

    var showHud by remember { mutableStateOf(false) }
    var showTocSheet by remember { mutableStateOf(false) }
    var showSearchSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showSwitchSourceSheet by remember { mutableStateOf(false) }
    var showTtsSheet by remember { mutableStateOf(false) }
    var switchSourceSearching by remember { mutableStateOf(false) }
    var switchSourceCandidates by remember(book.id) { mutableStateOf<List<OnlineSearchBook>>(emptyList()) }
    var switchSourceHint by remember(book.id) { mutableStateOf<String?>(null) }
    var switchSourceJob by remember { mutableStateOf<Job?>(null) }
    var autoPageRunning by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    // MultiTTS Live Playback State
    var ttsActive by remember(book.id) { mutableStateOf(false) }
    var ttsPaused by remember(book.id) { mutableStateOf(false) }
    var ttsUtterances by remember(book.id) { mutableStateOf<List<TtsUtterance>>(emptyList()) }
    var ttsUtteranceIdx by remember(book.id) { mutableIntStateOf(0) }
    var ttsCurrentRoleLabel by remember(book.id) { mutableStateOf("旁白") }
    var ttsCurrentSpeakerName by remember(book.id) { mutableStateOf("") }
    var ttsErrorText by remember(book.id) { mutableStateOf<String?>(null) }
    var ttsSleepEndTimeMs by remember(book.id) { mutableStateOf(0L) }
    var ttsSleepAfterChapter by remember(book.id) { mutableStateOf(false) }
    var ttsSleepRemainingMin by remember(book.id) { mutableIntStateOf(0) }
    var ttsRestartNonce by remember(book.id) { mutableIntStateOf(0) }
    var ttsCurrentPageStartChar by remember(book.id) { mutableIntStateOf(0) }

    val activeNarratorSpeaker = remember(ttsConfig.narratorSpeakerId, importedTtsSpeakers, systemTtsSpeakers) {
        MultiTtsEngine.resolveSpeaker(ttsConfig.narratorSpeakerId, importedTtsSpeakers, systemTtsSpeakers)
    }
    val activeDialogueSpeaker = remember(ttsConfig.dialogueSpeakerId, importedTtsSpeakers, systemTtsSpeakers, activeNarratorSpeaker) {
        if (ttsConfig.dialogueSpeakerId.isBlank()) activeNarratorSpeaker
        else MultiTtsEngine.resolveSpeaker(ttsConfig.dialogueSpeakerId, importedTtsSpeakers, systemTtsSpeakers)
    }

    fun stopTtsPlayback() {
        ttsActive = false
        ttsPaused = false
        ttsErrorText = null
        ttsSleepEndTimeMs = 0L
        ttsSleepAfterChapter = false
        ttsSleepRemainingMin = 0
        PlatformBridge.ttsStop()
        PlatformBridge.ttsUpdateNowPlaying("", "", false)
    }

    fun startTtsFromCurrentPage() {
        autoPageRunning = false
        ttsErrorText = null
        ttsPaused = false
        ttsUtteranceIdx = 0
        ttsActive = true
        ttsRestartNonce++
    }

    DisposableEffect(book.id) {
        PlatformBridge.setTtsRemoteCommandListener { cmd ->
            when (cmd) {
                "play" -> if (ttsActive && ttsPaused) {
                    ttsPaused = false
                    PlatformBridge.ttsResume()
                    PlatformBridge.ttsUpdateNowPlaying(book.name, chapters.getOrNull(currentChapterIdx)?.title.orEmpty(), true)
                }
                "pause" -> if (ttsActive && !ttsPaused) {
                    ttsPaused = true
                    PlatformBridge.ttsPause()
                    PlatformBridge.ttsUpdateNowPlaying(book.name, chapters.getOrNull(currentChapterIdx)?.title.orEmpty(), false)
                }
                "toggle" -> if (ttsActive) {
                    ttsPaused = !ttsPaused
                    if (ttsPaused) PlatformBridge.ttsPause() else PlatformBridge.ttsResume()
                    PlatformBridge.ttsUpdateNowPlaying(book.name, chapters.getOrNull(currentChapterIdx)?.title.orEmpty(), !ttsPaused)
                }
                "next" -> if (ttsActive) {
                    if (ttsUtteranceIdx + 1 < ttsUtterances.size) {
                        ttsUtteranceIdx++
                        ttsRestartNonce++
                    } else if (currentChapterIdx < chapters.lastIndex) {
                        currentChapterIdx++
                        currentPageInChapter = 0
                        ttsUtteranceIdx = 0
                        ttsCurrentPageStartChar = 0
                        ttsRestartNonce++
                    }
                }
                "prev" -> if (ttsActive) {
                    if (ttsUtteranceIdx > 0) {
                        ttsUtteranceIdx--
                        ttsRestartNonce++
                    } else if (currentChapterIdx > 0) {
                        currentChapterIdx--
                        currentPageInChapter = 0
                        ttsUtteranceIdx = 0
                        ttsCurrentPageStartChar = 0
                        ttsRestartNonce++
                    }
                }
            }
        }
        onDispose {
            PlatformBridge.setTtsRemoteCommandListener(null)
            PlatformBridge.ttsStop()
            PlatformBridge.ttsUpdateNowPlaying("", "", false)
        }
    }

    LaunchedEffect(ttsActive, ttsSleepEndTimeMs) {
        if (!ttsActive || ttsSleepEndTimeMs <= 0L) {
            ttsSleepRemainingMin = 0
            return@LaunchedEffect
        }
        while (ttsActive && ttsSleepEndTimeMs > 0L) {
            val leftMs = ttsSleepEndTimeMs - PlatformBridge.currentTimeMillis()
            if (leftMs <= 0L) {
                stopTtsPlayback()
                break
            }
            ttsSleepRemainingMin = ((leftMs + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
            delay(1000L)
        }
    }

    LaunchedEffect(
        ttsActive,
        currentChapterIdx,
        onlineContentVersion,
        ttsRestartNonce,
        ttsConfig.narratorSpeakerId,
        ttsConfig.dialogueSpeakerId,
        ttsConfig.enableDualRole,
        ttsConfig.globalSpeed,
        ttsConfig.globalPitch,
        ttsConfig.baiduApiKey,
        ttsConfig.customGatewayUrl,
    ) {
        if (!ttsActive || isLoadingBook) return@LaunchedEffect
        val ch = chapters.getOrNull(currentChapterIdx) ?: return@LaunchedEffect
        val chapterBody = if (isOnlineMode) {
            onlineChapterTexts[currentChapterIdx]
        } else {
            LegadoTxtTocEngine.sliceChapterText(fullText, ch)
        }
        if (chapterBody.isNullOrBlank()) {
            ttsCurrentSpeakerName = "等待本章正文加载…"
            return@LaunchedEffect
        }

        val list = MultiTtsEngine.splitChapterIntoUtterances(
            chapterText = chapterBody,
            dualRoleEnabled = ttsConfig.enableDualRole,
            replaceRules = ttsReplaceRules,
        )
        ttsUtterances = list
        if (list.isEmpty()) {
            if (currentChapterIdx < chapters.lastIndex) {
                currentChapterIdx++
                currentPageInChapter = 0
                ttsUtteranceIdx = 0
            } else {
                stopTtsPlayback()
            }
            return@LaunchedEffect
        }

        var idx = if (ttsUtteranceIdx in list.indices) {
            ttsUtteranceIdx
        } else {
            0
        }
        if (idx == 0 && ttsCurrentPageStartChar > 0) {
            val found = list.indexOfFirst { it.charOffsetInChapter >= ttsCurrentPageStartChar }
            if (found > 0) idx = found
        }

        var prefetchedIdx = -1
        var prefetchedJob: Deferred<Result<ByteArray>>? = null

        try {
            while (ttsActive && idx < list.size) {
                while (ttsPaused && ttsActive) {
                    delay(120L)
                }
                if (!ttsActive) break

                val utt = list[idx]
                ttsUtteranceIdx = idx
                val useDialogue = ttsConfig.enableDualRole && utt.isDialogue
                val sp = if (useDialogue) activeDialogueSpeaker else activeNarratorSpeaker
                ttsCurrentRoleLabel = if (useDialogue) "对话" else "旁白"
                ttsCurrentSpeakerName = sp.name
                ttsErrorText = null

                targetCharOffsetOnLoad = utt.charOffsetInChapter
                PlatformBridge.ttsUpdateNowPlaying(
                    title = book.name,
                    subtitle = "${ch.title} · ${sp.name}",
                    isPlaying = !ttsPaused,
                )

                val nextIdx = idx + 1
                var nextJobForLater: Deferred<Result<ByteArray>>? = null
                if (nextIdx < list.size) {
                    val nextUtt = list[nextIdx]
                    val nextSp = if (ttsConfig.enableDualRole && nextUtt.isDialogue) activeDialogueSpeaker else activeNarratorSpeaker
                    if (!nextSp.isSystemVoice) {
                        nextJobForLater = async(Dispatchers.Default) {
                            MultiTtsEngine.synthesizeAudioBytes(nextUtt.text, nextSp, ttsConfig)
                        }
                    }
                }

                val ok = if (sp.isSystemVoice) {
                    MultiTtsEngine.speakSystemSuspend(utt.text, sp, ttsConfig)
                } else {
                    val synthRes = if (prefetchedIdx == idx && prefetchedJob != null) {
                        prefetchedJob.await()
                    } else {
                        MultiTtsEngine.synthesizeAudioBytes(utt.text, sp, ttsConfig)
                    }
                    synthRes.fold(
                        onSuccess = { bytes ->
                            MultiTtsEngine.playAudioBytesSuspend(
                                bytes = bytes,
                                rate = 1.0f,
                                volume = ttsConfig.globalVolume,
                            )
                        },
                        onFailure = { err ->
                            ttsErrorText = err.message ?: "语音合成失败"
                            ttsPaused = true
                            PlatformBridge.ttsUpdateNowPlaying(book.name, "语音合成已暂停", false)
                            false
                        },
                    )
                }

                prefetchedIdx = nextIdx
                prefetchedJob = nextJobForLater

                if (!ttsActive) break
                if (ttsPaused) continue
                if (!ok) {
                    delay(120L)
                    continue
                }
                if (ttsConfig.sentencePauseMs > 0) {
                    delay(ttsConfig.sentencePauseMs.toLong())
                }
                idx++
            }

            if (ttsActive && idx >= list.size) {
                if (ttsSleepAfterChapter) {
                    stopTtsPlayback()
                } else if (currentChapterIdx < chapters.lastIndex) {
                    ttsUtteranceIdx = 0
                    ttsCurrentPageStartChar = 0
                    currentChapterIdx++
                    currentPageInChapter = 0
                } else {
                    stopTtsPlayback()
                }
            }
        } finally {
            prefetchedJob?.cancel()
        }
    }

    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val readerBackdrop = rememberLayerBackdrop()

    val palette = settings.palette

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

    // Capture real Metal GPU backdrop ONLY when HUD / AutoPage pill is visible & NOT actively dragging!
    val needsReaderBlur = showHud || autoPageRunning
    var hudBackdropActive by remember { mutableStateOf(false) }
    LaunchedEffect(needsReaderBlur) {
        if (needsReaderBlur) {
            hudBackdropActive = true
        } else {
            delay(220)
            hudBackdropActive = false
        }
    }
    val captureReaderBackdrop = settings.enableSoftGlowBlur &&
        hudBackdropActive &&
        activeDirection == null &&
        !isSettling
    val activeHudBackdrop = if (captureReaderBackdrop) readerBackdrop else null

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background),
    ) {
        val statusBarTopDp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val navBarBottomDp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .then(if (captureReaderBackdrop) Modifier.layerBackdrop(readerBackdrop) else Modifier)
                .background(palette.background),
        ) {
            val viewportWidthPx = with(density) { maxWidth.toPx() }
            val landscapeExtraSide = if (isLandscape16x9) {
                ((maxWidth.value - 560f) / 2f).coerceAtLeast(0f)
            } else {
                0f
            }
            val effectiveLeftPadDp = settings.leftPaddingDp + landscapeExtraSide
            val effectiveRightPadDp = settings.rightPaddingDp + landscapeExtraSide
            val effectiveTopPadDp = settings.topPaddingDp
            val effectiveBottomPadDp = settings.bottomPaddingDp
            val indentSpaces = settings.firstLineIndentSpaces.coerceIn(0, 4)

            val chromeReserveDp = (if (settings.showHeaderFooter) 52f else 12f) +
                statusBarTopDp.value + navBarBottomDp.value
            val contentWidthPx = with(density) {
                (maxWidth.value - effectiveLeftPadDp - effectiveRightPadDp)
                    .coerceAtLeast(120f).dp.toPx().toInt()
            }
            val contentHeightPx = with(density) {
                (maxHeight.value - chromeReserveDp - effectiveTopPadDp - effectiveBottomPadDp)
                    .coerceAtLeast(160f).dp.toPx().toInt()
            }
            val firstPageHeaderReservePx = with(density) { 54.dp.toPx().toInt() }
            val paragraphSpacingPx = with(density) { settings.paragraphSpacingDp.dp.toPx() }

            val paginationSpec = PaginationSpec(
                widthPx = contentWidthPx,
                heightPx = contentHeightPx,
                fontSizeSp = settings.fontSizeSp,
                lineHeightMultiplier = settings.lineHeightMultiplier,
                letterSpacingSp = settings.letterSpacingSp,
                paragraphSpacingPx = paragraphSpacingPx,
                firstLineIndentSpaces = indentSpaces,
                fontWeightIndex = settings.fontWeightIndex,
            )

            val chapterCache = remember(fullText, chapters, paginationSpec, bodyStyle, onlineContentVersion) {
                mutableMapOf<Int, List<PaginatedPage>>()
            }

            fun getChapterPages(chIdx: Int): List<PaginatedPage> {
                if (chIdx !in chapters.indices) return emptyList()
                return chapterCache.getOrPut(chIdx) {
                    val ch = chapters[chIdx]
                    val rawBody = if (isOnlineMode && onlineChapters.isNotEmpty()) {
                        onlineChapterTexts[chIdx]
                            ?: "正在从书源加载「${ch.title}」…\n\n加载完成后将自动缓存到本地并预读后续 3 章。"
                    } else {
                        LegadoTxtTocEngine.sliceChapterText(fullText, ch)
                    }
                    TextPaginator.paginateChapter(
                        textMeasurer = textMeasurer,
                        chapterIndex = chIdx,
                        chapterTitle = ch.title,
                        rawChapterText = rawBody,
                        bodyStyle = bodyStyle,
                        spec = paginationSpec,
                        firstPageHeaderReservePx = firstPageHeaderReservePx,
                    )
                }
            }

            val currentPages = remember(chapterCache, currentChapterIdx, chapters.size, onlineContentVersion) {
                getChapterPages(currentChapterIdx)
            }
            val prevChapterLastPage = remember(chapterCache, currentChapterIdx, chapters.size, onlineContentVersion) {
                if (currentChapterIdx > 0) getChapterPages(currentChapterIdx - 1).lastOrNull() else null
            }
            val nextChapterFirstPage = remember(chapterCache, currentChapterIdx, chapters.size, onlineContentVersion) {
                if (currentChapterIdx < chapters.lastIndex) getChapterPages(currentChapterIdx + 1).firstOrNull() else null
            }

            LaunchedEffect(currentChapterIdx, currentPages, targetCharOffsetOnLoad) {
                currentChapterPageCount = currentPages.size.coerceAtLeast(1)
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

            val safePageIdx = if (jumpToLastPageOnChapterChange && currentPages.isNotEmpty()) {
                currentPages.lastIndex
            } else {
                currentPageInChapter.coerceIn(0, (currentPages.size - 1).coerceAtLeast(0))
            }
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

            val currentOnlineFailure = if (isOnlineMode) {
                onlineError ?: onlineChapterErrors[currentChapterIdx]
            } else {
                null
            }

            LaunchedEffect(isLoadingBook, currentChapterIdx, safePageIdx, currentPage?.startCharOffset, chapters.size, currentOnlineFailure) {
                currentPage?.startCharOffset?.let { ttsCurrentPageStartChar = it }
                // Never emit/sync progress while chapter failed to load so Android never receives corrupted progress!
                if (!isLoadingBook && currentOnlineFailure == null && chapters.isNotEmpty() && currentPage != null) {
                    val chTitle = chapters.getOrNull(currentChapterIdx)?.title ?: ""
                    val posSig = currentChapterIdx to currentPage.startCharOffset
                    val userMoved = initialEmittedPos != null && initialEmittedPos != posSig
                    if (initialEmittedPos == null) {
                        initialEmittedPos = posSig
                    }
                    onProgressChanged(
                        currentChapterIdx,
                        currentPage.startCharOffset,
                        chTitle,
                        chapters.size,
                        userMoved,
                    )
                }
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
                            prevChapterLastPage?.let { currentPageInChapter = it.pageIndexInChapter }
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

            if (isLoadingBook) {
                // Minimalist HyperOS breathing placeholder while deferred async book load runs (zero jank!)
                val pulseTransition = rememberInfiniteTransition(label = "bookLoadPulse")
                val pulseAlpha by pulseTransition.animateFloat(
                    initialValue = 0.35f,
                    targetValue = 0.85f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(700),
                        repeatMode = RepeatMode.Reverse,
                    ),
                    label = "bookLoadAlpha",
                )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(horizontal = 36.dp),
                ) {
                    Text(
                        text = book.name,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textColor.copy(alpha = 0.85f),
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Box(
                        modifier = Modifier
                            .width(92.dp)
                            .height(3.5.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(palette.secondaryText.copy(alpha = 0.22f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.55f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(2.dp))
                                .background(MiuixTheme.colorScheme.primary.copy(alpha = pulseAlpha)),
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "正在加载章节排版…",
                        fontSize = 12.sp,
                        color = palette.secondaryText.copy(alpha = pulseAlpha),
                    )
                }
            } else if (currentOnlineFailure != null) {
                // Interactive Online Chapter Error Recovery Panel (Retry / Refresh TOC / Switch Source)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .pointerInput(Unit) {
                            detectTapGestures { showHud = !showHud }
                        }
                        .padding(horizontal = 28.dp),
                ) {
                    Text(
                        text = chapters.getOrNull(currentChapterIdx)?.title ?: book.name,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textColor,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = currentOnlineFailure,
                        fontSize = 13.sp,
                        color = palette.secondaryText,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(MiuixTheme.colorScheme.primary)
                                .hyperOsPressScale(pressedScale = 0.94f, hapticOnTap = true) {
                                    onlineChapterErrors.remove(currentChapterIdx)
                                    onlineChapterTexts.remove(currentChapterIdx)
                                    BookSourceEngine.deleteCachedChapterText(onlineCacheKey, currentChapterIdx)
                                    chapterRetryNonce++
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = "重新加载",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MiuixTheme.colorScheme.onPrimary,
                            )
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.textColor.copy(alpha = 0.10f))
                                .hyperOsPressScale(pressedScale = 0.94f, hapticOnTap = true) {
                                    onlineError = null
                                    onlineChapterErrors.clear()
                                    BookSourceEngine.deleteCachedToc(onlineCacheKey)
                                    tocRefreshNonce++
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = "刷新目录",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.textColor,
                            )
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.16f))
                                .hyperOsPressScale(pressedScale = 0.94f, hapticOnTap = true) {
                                    showSwitchSourceSheet = true
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = "换源",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MiuixTheme.colorScheme.primary,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "提示：若安卓端已换源，点「换源」切至同一正常书源即可无缝续读",
                        fontSize = 11.sp,
                        color = palette.secondaryText.copy(alpha = 0.78f),
                        textAlign = TextAlign.Center,
                    )
                }
            } else if (settings.transitionMode == ReaderTransitionMode.SCROLL) {
                val scrollState = rememberScrollState()
                LaunchedEffect(currentChapterIdx) { scrollState.scrollTo(0) }
                val ch = chapters.getOrNull(currentChapterIdx)
                val chapterParagraphs = remember(fullText, ch, indentSpaces, onlineContentVersion) {
                    if (ch != null) {
                        val rawChText = if (isOnlineMode) {
                            onlineChapterTexts[ch.index] ?: "正在加载章节内容…"
                        } else {
                            LegadoTxtTocEngine.sliceChapterText(fullText, ch)
                        }
                        TextPaginator.formatChapterParagraphs(
                            rawChapterText = rawChText,
                            chapterTitle = ch.title,
                            firstLineIndentSpaces = indentSpaces,
                        )
                    } else {
                        listOf(fullText)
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
                                start = effectiveLeftPadDp.dp,
                                end = effectiveRightPadDp.dp,
                                top = effectiveTopPadDp.dp,
                                bottom = effectiveBottomPadDp.dp,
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
                            Column(verticalArrangement = Arrangement.spacedBy(settings.paragraphSpacingDp.dp)) {
                                chapterParagraphs.forEach { para ->
                                    Text(text = para, style = bodyStyle)
                                }
                            }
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
                                    leftPadDp = effectiveLeftPadDp,
                                    rightPadDp = effectiveRightPadDp,
                                    topPadDp = effectiveTopPadDp,
                                    bottomPadDp = effectiveBottomPadDp,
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
                                    leftPadDp = effectiveLeftPadDp,
                                    rightPadDp = effectiveRightPadDp,
                                    topPadDp = effectiveTopPadDp,
                                    bottomPadDp = effectiveBottomPadDp,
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
                                    leftPadDp = effectiveLeftPadDp,
                                    rightPadDp = effectiveRightPadDp,
                                    topPadDp = effectiveTopPadDp,
                                    bottomPadDp = effectiveBottomPadDp,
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

                    // Dynamic Legado Parallax / Cover edge shadow through status bar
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

            if (settings.warmGlowOverlayAlpha > 0.005f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFFFFB74D).copy(alpha = settings.warmGlowOverlayAlpha)),
                )
            }
        }

        // Auto-Page live pill (follows global Glass Opacity, Blur Radius & Diagonal Highlight)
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
                        backdrop = activeHudBackdrop,
                        shape = RoundedCornerShape(16.dp),
                        isDark = palette.isDark,
                        tintColor = if (palette.isDark) Color(0xFF24262E) else Color(0xFFFAFAFC),
                        blurEnabled = settings.enableSoftGlowBlur,
                        elevation = 8.dp,
                        highlightSize = GlassHighlightSize.SMALL,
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

        // Separated Miuix Top HUD with REAL Metal Frosted Glass Blur + Diagonal Top-Left <-> Bottom-Right Highlight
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
            val hudBg = if (palette.isDark) Color(0xFF24262E) else Color(0xFFFAFAFC)
            val currentChapterTitle = chapters.getOrNull(currentChapterIdx)?.title ?: "正文"

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(44.dp)
                        .hyperOsPressScale(pressedScale = 0.90f, hapticOnTap = true) {
                            autoPageRunning = false
                            showHud = false
                            onBack()
                        }
                        .miuixSoftGlowSurface(
                            backdrop = activeHudBackdrop,
                            shape = CircleShape,
                            isDark = palette.isDark,
                            tintColor = hudBg,
                            blurEnabled = settings.enableSoftGlowBlur,
                            elevation = 10.dp,
                            highlightSize = GlassHighlightSize.SMALL,
                        ),
                ) {
                    Icon(
                        imageVector = MiuixReaderIcons.BackChevron,
                        contentDescription = "返回书架",
                        tint = hudText,
                        modifier = Modifier.size(20.dp),
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .miuixSoftGlowSurface(
                            backdrop = activeHudBackdrop,
                            shape = RoundedCornerShape(22.dp),
                            isDark = palette.isDark,
                            tintColor = hudBg,
                            blurEnabled = settings.enableSoftGlowBlur,
                            elevation = 10.dp,
                            highlightSize = GlassHighlightSize.MIDDLE,
                        )
                        .padding(start = 16.dp, end = 8.dp),
                ) {
                    Column(
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.weight(1f),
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
                            color = hudText.copy(alpha = 0.68f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (book.isOnlineBook || allBookSources.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.14f))
                                .hyperOsPressScale(pressedScale = 0.92f, hapticOnTap = true) {
                                    showSwitchSourceSheet = true
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = "换源",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MiuixTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }

        // Clean 4-Icon Bottom Floating HUD Bar with Toggleable Book/Chapter Progress Slider & Equal-Height Chapter Buttons
        AnimatedVisibility(
            visible = showHud && !showTocSheet && !showSettingsSheet && !showSearchSheet && !showSwitchSourceSheet && !showTtsSheet,
            enter = fadeIn(tween(220, easing = HyperOsMotion.EaseOutQuint)) +
                slideInVertically(tween(280, easing = HyperOsMotion.EaseOutQuint)) { it / 2 },
            exit = fadeOut(tween(160)) +
                slideOutVertically(tween(180)) { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            val hudText = if (palette.isDark) Color(0xFFF2F2F7) else Color(0xFF1C1C1E)
            val hudBg = if (palette.isDark) Color(0xFF24262E) else Color(0xFFFAFAFC)
            val isChapterPageMode = settings.readerProgressBarMode == 1
            var sliderChapter by remember(currentChapterIdx) {
                mutableFloatStateOf(currentChapterIdx.toFloat())
            }
            var sliderPage by remember(currentChapterIdx, currentPageInChapter, currentChapterPageCount) {
                mutableFloatStateOf(
                    currentPageInChapter.coerceIn(0, (currentChapterPageCount - 1).coerceAtLeast(0)).toFloat(),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .miuixSoftGlowSurface(
                        backdrop = activeHudBackdrop,
                        shape = RoundedCornerShape(24.dp),
                        isDark = palette.isDark,
                        tintColor = hudBg,
                        blurEnabled = settings.enableSoftGlowBlur,
                        elevation = 14.dp,
                        highlightSize = GlassHighlightSize.BIG,
                    )
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                // Item 9: Compact mode toggle (全书进度 / 章内进度) + live progress counter
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp, vertical = 2.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(hudText.copy(alpha = 0.08f))
                            .hyperOsPressScale(pressedScale = 0.94f, hapticOnTap = true) {
                                val nextMode = if (isChapterPageMode) 0 else 1
                                onUpdateSettings(settings.copy(readerProgressBarMode = nextMode))
                            }
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = if (isChapterPageMode) "章内进度" else "全书进度",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.primary,
                        )
                        Text(
                            text = "· 切换",
                            fontSize = 10.sp,
                            color = hudText.copy(alpha = 0.56f),
                        )
                    }

                    val totalCh = chapters.size.coerceAtLeast(1)
                    val safePageDisplay = (currentPageInChapter.coerceIn(0, (currentChapterPageCount - 1).coerceAtLeast(0))) + 1
                    Text(
                        text = if (isChapterPageMode) {
                            "本章 $safePageDisplay / $currentChapterPageCount 页"
                        } else {
                            "第 ${currentChapterIdx + 1} / $totalCh 章"
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = hudText.copy(alpha = 0.72f),
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Item 9: Equal-height (28.dp) left/right chapter buttons aligned cleanly with Miuix Slider
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .height(28.dp)
                            .width(34.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(hudText.copy(alpha = if (currentChapterIdx > 0) 0.10f else 0.04f))
                            .hyperOsPressScale(pressedScale = 0.90f, hapticOnTap = currentChapterIdx > 0) {
                                if (currentChapterIdx > 0) {
                                    currentChapterIdx--
                                    currentPageInChapter = 0
                                }
                            },
                    ) {
                        Icon(
                            imageVector = MiuixReaderIcons.BackChevron,
                            contentDescription = "上一章",
                            tint = hudText.copy(alpha = if (currentChapterIdx > 0) 0.92f else 0.30f),
                            modifier = Modifier.size(15.dp),
                        )
                    }

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .height(28.dp),
                    ) {
                        if (isChapterPageMode) {
                            val maxPageIdx = (currentChapterPageCount - 1).coerceAtLeast(1).toFloat()
                            Slider(
                                value = sliderPage.coerceIn(0f, maxPageIdx),
                                onValueChange = {
                                    sliderPage = it
                                    val idx = it.roundToInt().coerceIn(0, (currentChapterPageCount - 1).coerceAtLeast(0))
                                    if (idx != currentPageInChapter) {
                                        currentPageInChapter = idx
                                    }
                                },
                                valueRange = 0f..maxPageIdx,
                            )
                        } else {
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
                    }

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .height(28.dp)
                            .width(34.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(hudText.copy(alpha = if (currentChapterIdx < chapters.lastIndex) 0.10f else 0.04f))
                            .hyperOsPressScale(pressedScale = 0.90f, hapticOnTap = currentChapterIdx < chapters.lastIndex) {
                                if (currentChapterIdx < chapters.lastIndex) {
                                    currentChapterIdx++
                                    currentPageInChapter = 0
                                }
                            },
                    ) {
                        Icon(
                            imageVector = MiuixReaderIcons.NextChevron,
                            contentDescription = "下一章",
                            tint = hudText.copy(alpha = if (currentChapterIdx < chapters.lastIndex) 0.92f else 0.30f),
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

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
                        icon = MiuixReaderIcons.Headphones,
                        contentDescription = "语音朗读",
                        highlighted = ttsActive,
                        tint = if (ttsActive) MiuixTheme.colorScheme.primary else hudText,
                    ) {
                        if (!ttsActive) {
                            startTtsFromCurrentPage()
                        }
                        showHud = false
                        showTtsSheet = true
                    }

                    ReaderIconCircleButton(
                        icon = if (autoPageRunning) MiuixReaderIcons.AutoPause else MiuixReaderIcons.AutoPlay,
                        contentDescription = "自动翻页",
                        highlighted = autoPageRunning,
                        tint = if (autoPageRunning) MiuixTheme.colorScheme.primary else hudText,
                    ) {
                        autoPageRunning = !autoPageRunning
                        if (autoPageRunning) {
                            if (ttsActive) stopTtsPlayback()
                            showHud = false
                        }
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

        // Breathable Reader Settings Sheet: Seamless BottomSheet background + Full-Size Miuix Sliders + Glass Popups
        OverlayBottomSheet(
            show = showSettingsSheet,
            title = "阅读设置",
            insideMargin = DpSize(16.dp, 0.dp),
            defaultWindowInsetsPadding = false,
            onDismissRequest = { showSettingsSheet = false },
        ) {
            val settingsTabs = listOf("主题", "排版", "翻页", "分章")
            val pagerState = rememberPagerState(initialPage = 0, pageCount = { settingsTabs.size })
            val sheetBackdrop = rememberLayerBackdrop()
            val sheetBgColor = BottomSheetDefaults.backgroundColor()

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(if (isLandscape16x9) 0.82f else 0.72f)
                    // Match OverlayBottomSheet's exact backgroundColor so ZERO black cutout seam appears!
                    .layerBackdrop(sheetBackdrop)
                    .background(sheetBgColor)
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
                    height = 40.dp,
                )
                Spacer(modifier = Modifier.height(14.dp))

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                ) { page ->
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = 18.dp),
                    ) {
                        when (page) {
                            0 -> {
                                // Tab 0: Theme & Eye-Care (Full-Size Sliders & Breathable Spacing)
                                Card(modifier = Modifier.fillMaxWidth()) {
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

                                Card(modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Text(
                                            text = "主题预设（纸张与文字配色）",
                                            fontSize = 14.sp,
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
                                                    Spacer(modifier = Modifier.height(5.dp))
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
                                // Tab 1: Breathable Typography Layout with Full-Size Miuix Sliders & All Spacing Controls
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
                                        MiuixGlassDropdownPreference(
                                            title = "正文字重",
                                            items = listOf("细体 (300)", "常规 (400)", "中等 (500)", "粗体 (700)"),
                                            selectedIndex = settings.fontWeightIndex.coerceIn(0, 3),
                                            backdrop = sheetBackdrop,
                                            blurEnabled = settings.enableSoftGlowBlur,
                                            onSelectedIndexChange = { idx ->
                                                onUpdateSettings(
                                                    settings.copy(fontWeightIndex = idx, boldText = idx >= 2),
                                                )
                                            },
                                        )
                                    }
                                }

                                Card(modifier = Modifier.fillMaxWidth()) {
                                    Column {
                                        SliderPreference(
                                            value = settings.letterSpacingSp,
                                            onValueChange = {
                                                onUpdateSettings(
                                                    settings.copy(letterSpacingSp = (it * 10f).roundToInt() / 10f),
                                                )
                                            },
                                            title = "字距",
                                            valueText = "${settings.letterSpacingSp} sp",
                                            valueRange = 0f..3.0f,
                                        )
                                        SliderPreference(
                                            value = settings.lineHeightMultiplier,
                                            onValueChange = {
                                                onUpdateSettings(
                                                    settings.copy(lineHeightMultiplier = (it * 20f).roundToInt() / 20f),
                                                )
                                            },
                                            title = "行距",
                                            valueText = "${(settings.lineHeightMultiplier * 100).roundToInt()}%",
                                            valueRange = 1.20f..2.30f,
                                        )
                                        SliderPreference(
                                            value = settings.paragraphSpacingDp,
                                            onValueChange = {
                                                val v = it.roundToInt().toFloat()
                                                onUpdateSettings(
                                                    settings.copy(
                                                        paragraphSpacingDp = v,
                                                        paragraphGapEnabled = v > 0f,
                                                    ),
                                                )
                                            },
                                            title = "段间距",
                                            valueText = "${settings.paragraphSpacingDp.roundToInt()} dp",
                                            valueRange = 0f..28f,
                                        )
                                    }
                                }

                                Card(modifier = Modifier.fillMaxWidth()) {
                                    Column {
                                        SliderPreference(
                                            value = settings.leftPaddingDp,
                                            onValueChange = {
                                                val v = it.roundToInt().toFloat()
                                                onUpdateSettings(settings.copy(leftPaddingDp = v, horizontalPaddingDp = v))
                                            },
                                            title = "左边距",
                                            valueText = "${settings.leftPaddingDp.roundToInt()} dp",
                                            valueRange = 6f..40f,
                                        )
                                        SliderPreference(
                                            value = settings.rightPaddingDp,
                                            onValueChange = {
                                                onUpdateSettings(settings.copy(rightPaddingDp = it.roundToInt().toFloat()))
                                            },
                                            title = "右边距",
                                            valueText = "${settings.rightPaddingDp.roundToInt()} dp",
                                            valueRange = 6f..40f,
                                        )
                                        SliderPreference(
                                            value = settings.topPaddingDp,
                                            onValueChange = {
                                                val v = it.roundToInt().toFloat()
                                                onUpdateSettings(settings.copy(topPaddingDp = v, verticalPaddingDp = v))
                                            },
                                            title = "上边距",
                                            valueText = "${settings.topPaddingDp.roundToInt()} dp",
                                            valueRange = 2f..36f,
                                        )
                                        SliderPreference(
                                            value = settings.bottomPaddingDp,
                                            onValueChange = {
                                                onUpdateSettings(settings.copy(bottomPaddingDp = it.roundToInt().toFloat()))
                                            },
                                            title = "下边距",
                                            valueText = "${settings.bottomPaddingDp.roundToInt()} dp",
                                            valueRange = 2f..36f,
                                        )
                                    }
                                }

                                Card(modifier = Modifier.fillMaxWidth()) {
                                    Column {
                                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                                            Row(
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                Text(
                                                    text = "首行缩进",
                                                    fontSize = 15.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = MiuixTheme.colorScheme.onSurface,
                                                )
                                                Text(
                                                    text = if (settings.firstLineIndentSpaces == 0) "关闭" else "${settings.firstLineIndentSpaces} 格全角",
                                                    fontSize = 13.sp,
                                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(10.dp))
                                            MiuixSegmentedTabs(
                                                tabs = listOf("无", "1格", "2格", "3格", "4格"),
                                                selectedIndex = settings.firstLineIndentSpaces.coerceIn(0, 4),
                                                onSelected = { spaces ->
                                                    onUpdateSettings(
                                                        settings.copy(
                                                            firstLineIndentSpaces = spaces,
                                                            firstLineIndent = spaces > 0,
                                                        ),
                                                    )
                                                },
                                                height = 38.dp,
                                            )
                                        }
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
                                // Tab 2: Page Transition & Auto-Page (Full-Size Miuix Sliders)
                                Card(modifier = Modifier.fillMaxWidth()) {
                                    Column {
                                        MiuixGlassDropdownPreference(
                                            title = "翻页动画",
                                            summary = settings.transitionMode.description,
                                            items = ReaderTransitionMode.entries.map { it.displayName },
                                            selectedIndex = ReaderTransitionMode.entries.indexOf(settings.transitionMode),
                                            backdrop = sheetBackdrop,
                                            blurEnabled = settings.enableSoftGlowBlur,
                                            onSelectedIndexChange = { idx ->
                                                onUpdateSettings(
                                                    settings.copy(transitionMode = ReaderTransitionMode.fromIndex(idx)),
                                                )
                                            },
                                        )
                                        MiuixGlassDropdownPreference(
                                            title = "点击翻页热区",
                                            summary = settings.tapZoneMode.description,
                                            items = ReaderTapZoneMode.entries.map { it.displayName },
                                            selectedIndex = ReaderTapZoneMode.entries.indexOf(settings.tapZoneMode),
                                            backdrop = sheetBackdrop,
                                            blurEnabled = settings.enableSoftGlowBlur,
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
                                // Tab 3: Legado TXT TOC Rule & Book Info
                                val ruleItems = listOf("自动智能匹配（推荐）") +
                                    LegadoTxtTocEngine.defaultRules.map { it.name }
                                val selectedRuleIndex = if (selectedRuleId <= 0L) {
                                    0
                                } else {
                                    (LegadoTxtTocEngine.defaultRules.indexOfFirst { it.id == selectedRuleId } + 1)
                                        .coerceAtLeast(0)
                                }
                                Card(modifier = Modifier.fillMaxWidth()) {
                                    MiuixGlassDropdownPreference(
                                        title = "TXT 分章正则规则",
                                        summary = "已识别 ${chapters.size} 章 · 兼容 Legado txtTocRule",
                                        items = ruleItems,
                                        selectedIndex = selectedRuleIndex,
                                        backdrop = sheetBackdrop,
                                        blurEnabled = settings.enableSoftGlowBlur,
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
                                Card(modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.padding(16.dp)) {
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

        // Full-Book Keyword Search OverlayBottomSheet
        OverlayBottomSheet(
            show = showSearchSheet,
            title = "全书搜索",
            insideMargin = DpSize(16.dp, 0.dp),
            defaultWindowInsetsPadding = false,
            onDismissRequest = { showSearchSheet = false },
        ) {
            val hits = remember(searchQuery, fullText, chapters) {
                val q = searchQuery.trim()
                if (q.isEmpty()) {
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

        // Full-Height TOC OverlayBottomSheet with Sleek Right-Edge Vertical Fast-Scroller & Reverse Toggle
        OverlayBottomSheet(
            show = showTocSheet,
            title = "目录 · 共 ${chapters.size} 章",
            insideMargin = DpSize(16.dp, 0.dp),
            defaultWindowInsetsPadding = false,
            onDismissRequest = { showTocSheet = false },
        ) {
            var tocReversed by remember(book.id) { mutableStateOf(false) }
            val displayChapters = remember(chapters, tocReversed) {
                if (tocReversed) chapters.asReversed() else chapters
            }
            val currentDisplayPos = remember(displayChapters, currentChapterIdx) {
                displayChapters.indexOfFirst { it.index == currentChapterIdx }.coerceAtLeast(0)
            }
            val tocListState = rememberLazyListState(
                initialFirstVisibleItemIndex = (currentDisplayPos - 3).coerceAtLeast(0),
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(if (isLandscape16x9) 0.78f else 0.72f),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                ) {
                    Text(
                        text = "当前：第 ${currentChapterIdx + 1} / ${chapters.size.coerceAtLeast(1)} 章",
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(MiuixTheme.colorScheme.surfaceContainer)
                            .hyperOsPressScale(pressedScale = 0.94f, hapticOnTap = true) {
                                coroutineScope.launch {
                                    tocListState.scrollToItem((currentDisplayPos - 2).coerceAtLeast(0))
                                }
                            }
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = "回当前章",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = MiuixTheme.colorScheme.primary,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(MiuixTheme.colorScheme.surfaceContainer)
                            .hyperOsPressScale(pressedScale = 0.94f, hapticOnTap = true) {
                                tocReversed = !tocReversed
                            }
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = if (tocReversed) "倒序" else "正序",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(bottom = navBarBottomDp + 16.dp),
                ) {
                    LazyColumn(
                        state = tocListState,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        contentPadding = PaddingValues(top = 2.dp, bottom = 12.dp, end = 16.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(displayChapters, key = { it.index }) { chapter ->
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

                    MiuixVerticalFastScroller(
                        listState = tocListState,
                        itemCount = displayChapters.size,
                        previewLabelForIndex = { idx ->
                            val ch = displayChapters.getOrNull(idx)
                            if (ch != null) {
                                "第 ${ch.index + 1} 章 · ${ch.title.take(14)}"
                            } else {
                                ""
                            }
                        },
                    )
                }
            }
        }

        // Reader Live Switch-Source OverlayBottomSheet
        fun startSwitchSourceSearch() {
            val enabledSources = allBookSources.filter {
                it.enabled && it.isTextSource && !it.searchUrl.isNullOrBlank()
            }
            if (enabledSources.isEmpty()) {
                switchSourceHint = "尚未导入或启用书源，请先在「发现 -> 书源管理」导入书源"
                return
            }
            switchSourceJob?.cancel()
            switchSourceCandidates = emptyList()
            switchSourceSearching = true
            switchSourceHint = "正在检索 ${enabledSources.size} 个书源中《${book.name}》的可用来源…"
            val targetKey = BookFilenameParser.normalizedTitleKey(book.name)
            switchSourceJob = coroutineScope.launch {
                val acc = LinkedHashMap<String, OnlineSearchBook>()
                var hitCount = 0
                BookSourceEngine.searchAllSources(
                    sources = enabledSources,
                    keyword = book.name,
                    onBatchResult = { list ->
                        var added = false
                        val latestSourceName = list.firstOrNull()?.sourceName.orEmpty()
                        for (item in list) {
                            val itemKey = BookFilenameParser.normalizedTitleKey(item.name)
                            val titleMatched = targetKey.isBlank() ||
                                itemKey == targetKey ||
                                itemKey.contains(targetKey) ||
                                targetKey.contains(itemKey)
                            if (!titleMatched) continue
                            val dedupeKey = "${item.sourceUrl}|${item.bookUrl}"
                            if (dedupeKey !in acc) {
                                acc[dedupeKey] = item
                                added = true
                            }
                        }
                        if (added) {
                            hitCount = acc.size
                            switchSourceCandidates = acc.values.sortedWith(
                                compareByDescending<OnlineSearchBook> {
                                    it.sourceUrl == book.originSourceUrl
                                }.thenByDescending {
                                    BookFilenameParser.normalizedTitleKey(it.name) == targetKey
                                }.thenByDescending {
                                    it.lastChapter.isNotBlank()
                                },
                            )
                            val srcSuffix = if (latestSourceName.isNotBlank()) "（$latestSourceName）" else ""
                            switchSourceHint = "正在全网检索书源… 已找到 $hitCount 个可用来源$srcSuffix"
                        }
                    },
                )
                switchSourceSearching = false
                switchSourceHint = if (acc.isEmpty()) {
                    "暂未搜索到其他可用书源，可尝试在「发现」页导入更多书源"
                } else {
                    "检索完成：共找到 ${acc.size} 个可用书源，点击即可无缝换源并自动定位当前章节"
                }
            }
        }

        LaunchedEffect(showSwitchSourceSheet) {
            if (showSwitchSourceSheet && switchSourceCandidates.isEmpty() && !switchSourceSearching) {
                startSwitchSourceSearch()
            }
        }

        OverlayBottomSheet(
            show = showSwitchSourceSheet,
            title = "换源 · ${book.name}",
            insideMargin = DpSize(16.dp, 0.dp),
            defaultWindowInsetsPadding = false,
            onDismissRequest = { showSwitchSourceSheet = false },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(if (isLandscape16x9) 0.78f else 0.68f),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                ) {
                    Text(
                        text = switchSourceHint ?: "点击下方书源即可切换并对齐到当前阅读章节",
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(MiuixTheme.colorScheme.surfaceContainer)
                            .hyperOsPressScale(pressedScale = 0.94f, hapticOnTap = true) {
                                startSwitchSourceSearch()
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = if (switchSourceSearching) "检索中…" else "重新搜索",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.primary,
                        )
                    }
                }

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = navBarBottomDp + 28.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    items(switchSourceCandidates, key = { "${it.sourceUrl}|${it.bookUrl}" }) { candidate ->
                        val isActiveSource = candidate.sourceUrl == book.originSourceUrl
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .hyperOsPressScale(pressedScale = 0.98f, hapticOnTap = true) {
                                    onSwitchOnlineSource(candidate)
                                    showSwitchSourceSheet = false
                                    showHud = false
                                },
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = candidate.sourceName.ifBlank { candidate.sourceUrl },
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isActiveSource) {
                                                MiuixTheme.colorScheme.primary
                                            } else {
                                                MiuixTheme.colorScheme.onSurface
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (isActiveSource) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.14f))
                                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                            ) {
                                                Text(
                                                    text = "当前源",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MiuixTheme.colorScheme.primary,
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = buildString {
                                            if (candidate.author.isNotBlank()) append("${candidate.author} · ")
                                            append(candidate.lastChapter.ifBlank { candidate.name })
                                        },
                                        fontSize = 12.sp,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text(
                                    text = if (isActiveSource) "使用中" else "切换",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MiuixTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Compact Floating Miuix Glass MultiTTS Pill when listening with HUD hidden
        AnimatedVisibility(
            visible = ttsActive && !showHud && !showTtsSheet && !showTocSheet && !showSettingsSheet && !showSearchSheet && !showSwitchSourceSheet,
            enter = fadeIn(tween(220, easing = HyperOsMotion.EaseOutQuint)) +
                slideInVertically(tween(260, easing = HyperOsMotion.EaseOutQuint)) { it / 2 },
            exit = fadeOut(tween(150)) +
                slideOutVertically(tween(180)) { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 16.dp, vertical = 18.dp),
        ) {
            val pillText = if (palette.isDark) Color(0xFFF2F2F7) else Color(0xFF1C1C1E)
            val pillBg = if (palette.isDark) Color(0xFF24262E) else Color(0xFFFAFAFC)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .hyperOsPressScale(pressedScale = 0.97f, hapticOnTap = true) { showTtsSheet = true }
                    .miuixSoftGlowSurface(
                        backdrop = activeHudBackdrop,
                        shape = RoundedCornerShape(24.dp),
                        isDark = palette.isDark,
                        tintColor = pillBg,
                        blurEnabled = settings.enableSoftGlowBlur,
                        elevation = 12.dp,
                        highlightSize = GlassHighlightSize.MIDDLE,
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(
                            if (ttsCurrentRoleLabel == "对话") Color(0xFF8B5CF6).copy(alpha = 0.18f)
                            else MiuixTheme.colorScheme.primary.copy(alpha = 0.16f),
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = ttsCurrentRoleLabel,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (ttsCurrentRoleLabel == "对话") Color(0xFF8B5CF6) else MiuixTheme.colorScheme.primary,
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = ttsCurrentSpeakerName.ifBlank { activeNarratorSpeaker.name },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = pillText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = when {
                            !ttsErrorText.isNullOrBlank() -> "合成暂停 · 点击查看"
                            ttsPaused -> "已暂停 · 点击展开控制"
                            ttsSleepAfterChapter -> "读完本章自动停止"
                            ttsSleepRemainingMin > 0 -> "定时 ${ttsSleepRemainingMin} 分钟后停止"
                            else -> "正在朗读 (${ttsUtteranceIdx + 1}/${ttsUtterances.size.coerceAtLeast(1)})"
                        },
                        fontSize = 10.sp,
                        color = if (!ttsErrorText.isNullOrBlank()) Color(0xFFEF4444) else pillText.copy(alpha = 0.65f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                ReaderIconCircleButton(
                    icon = if (ttsPaused) MiuixReaderIcons.AutoPlay else MiuixReaderIcons.AutoPause,
                    contentDescription = if (ttsPaused) "继续朗读" else "暂停朗读",
                    tint = MiuixTheme.colorScheme.primary,
                    highlighted = true,
                    size = 34.dp,
                    iconSize = 16.dp,
                ) {
                    ttsPaused = !ttsPaused
                    if (ttsPaused) {
                        PlatformBridge.ttsPause()
                    } else {
                        if (!ttsErrorText.isNullOrBlank()) {
                            ttsErrorText = null
                            ttsRestartNonce++
                        } else {
                            PlatformBridge.ttsResume()
                        }
                    }
                    PlatformBridge.ttsUpdateNowPlaying(book.name, chapters.getOrNull(currentChapterIdx)?.title.orEmpty(), !ttsPaused)
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(pillText.copy(alpha = 0.10f))
                        .hyperOsPressScale(pressedScale = 0.90f, hapticOnTap = true) {
                            stopTtsPlayback()
                        }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = "退出",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = pillText.copy(alpha = 0.85f),
                    )
                }
            }
        }

        // Full MultiTTS Listening Control Sheet (Play/Pause/Prev/Next + Speed + Dual-Role + Sleep Timer + Manager Shortcut)
        OverlayBottomSheet(
            show = showTtsSheet,
            title = "语音朗读 · MultiTTS",
            insideMargin = DpSize(16.dp, 0.dp),
            defaultWindowInsetsPadding = false,
            onDismissRequest = { showTtsSheet = false },
        ) {
            val curUtterance = ttsUtterances.getOrNull(ttsUtteranceIdx)
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = navBarBottomDp + 24.dp),
            ) {
                // Current spoken sentence & active role card
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(
                                            if (ttsCurrentRoleLabel == "对话") Color(0xFF8B5CF6).copy(alpha = 0.18f)
                                            else MiuixTheme.colorScheme.primary.copy(alpha = 0.15f),
                                        )
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = ttsCurrentRoleLabel,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (ttsCurrentRoleLabel == "对话") Color(0xFF8B5CF6) else MiuixTheme.colorScheme.primary,
                                    )
                                }
                                Text(
                                    text = ttsCurrentSpeakerName.ifBlank { activeNarratorSpeaker.name },
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MiuixTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = "${ttsUtteranceIdx + 1}/${ttsUtterances.size.coerceAtLeast(1)} 句",
                                fontSize = 11.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                        if (!ttsErrorText.isNullOrBlank()) {
                            Text(
                                text = ttsErrorText!!,
                                fontSize = 12.sp,
                                color = Color(0xFFEF4444),
                            )
                        } else if (curUtterance != null) {
                            Text(
                                text = curUtterance.text,
                                fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                // Transport controls: Prev / Play-Pause / Next / Stop
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MiuixTheme.colorScheme.surfaceContainer)
                            .hyperOsPressScale(pressedScale = 0.94f, hapticOnTap = true) {
                                if (ttsUtteranceIdx > 0) {
                                    ttsUtteranceIdx--
                                    ttsPaused = false
                                    ttsRestartNonce++
                                } else if (currentChapterIdx > 0) {
                                    currentChapterIdx--
                                    currentPageInChapter = 0
                                    ttsUtteranceIdx = 0
                                    ttsCurrentPageStartChar = 0
                                    ttsPaused = false
                                    ttsRestartNonce++
                                }
                            }
                            .padding(vertical = 11.dp),
                    ) {
                        Text("上一句", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MiuixTheme.colorScheme.onSurface)
                    }

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1.3f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MiuixTheme.colorScheme.primary)
                            .hyperOsPressScale(pressedScale = 0.94f, hapticOnTap = true) {
                                if (!ttsActive) {
                                    startTtsFromCurrentPage()
                                } else {
                                    ttsPaused = !ttsPaused
                                    if (ttsPaused) {
                                        PlatformBridge.ttsPause()
                                    } else {
                                        if (!ttsErrorText.isNullOrBlank()) {
                                            ttsErrorText = null
                                            ttsRestartNonce++
                                        } else {
                                            PlatformBridge.ttsResume()
                                        }
                                    }
                                    PlatformBridge.ttsUpdateNowPlaying(book.name, chapters.getOrNull(currentChapterIdx)?.title.orEmpty(), !ttsPaused)
                                }
                            }
                            .padding(vertical = 11.dp),
                    ) {
                        Text(
                            text = if (!ttsActive || ttsPaused) "开始 / 继续" else "暂停朗读",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.onPrimary,
                        )
                    }

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MiuixTheme.colorScheme.surfaceContainer)
                            .hyperOsPressScale(pressedScale = 0.94f, hapticOnTap = true) {
                                if (ttsUtteranceIdx + 1 < ttsUtterances.size) {
                                    ttsUtteranceIdx++
                                    ttsPaused = false
                                    ttsRestartNonce++
                                } else if (currentChapterIdx < chapters.lastIndex) {
                                    currentChapterIdx++
                                    currentPageInChapter = 0
                                    ttsUtteranceIdx = 0
                                    ttsCurrentPageStartChar = 0
                                    ttsPaused = false
                                    ttsRestartNonce++
                                }
                            }
                            .padding(vertical = 11.dp),
                    ) {
                        Text("下一句", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MiuixTheme.colorScheme.onSurface)
                    }

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(0.85f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFFEF4444).copy(alpha = 0.12f))
                            .hyperOsPressScale(pressedScale = 0.94f, hapticOnTap = true) {
                                stopTtsPlayback()
                                showTtsSheet = false
                            }
                            .padding(vertical = 11.dp),
                    ) {
                        Text("停止", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFEF4444))
                    }
                }

                // Speed Slider + Dual-Role Switch
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(12.dp),
                    ) {
                        val speedLabel = "${((ttsConfig.globalSpeed * 10).roundToInt() / 10f)}×"
                        Text("朗读语速：$speedLabel", fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                        Slider(
                            value = ttsConfig.globalSpeed,
                            onValueChange = { onUpdateTtsConfig(ttsConfig.copy(globalSpeed = (it * 20).roundToInt() / 20f)) },
                            valueRange = 0.6f..2.2f,
                        )
                        SwitchPreference(
                            title = "旁白 / 对话双角色分轨",
                            summary = if (ttsConfig.enableDualRole) {
                                "旁白：${activeNarratorSpeaker.name} · 对话：${activeDialogueSpeaker.name}"
                            } else {
                                "自动识别引号对话并切换对话音色"
                            },
                            checked = ttsConfig.enableDualRole,
                            onCheckedChange = { onUpdateTtsConfig(ttsConfig.copy(enableDualRole = it)) },
                        )
                    }
                }

                // Sleep Timer Chips
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(12.dp),
                    ) {
                        Text(
                            text = when {
                                ttsSleepAfterChapter -> "定时关闭：读完本章自动停止"
                                ttsSleepRemainingMin > 0 -> "定时关闭：剩余约 ${ttsSleepRemainingMin} 分钟"
                                else -> "定时关闭：未开启"
                            },
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            listOf(
                                0 to "关闭",
                                15 to "15分",
                                30 to "30分",
                                60 to "60分",
                                -1 to "本章完",
                            ).forEach { (mins, label) ->
                                val selected = when (mins) {
                                    -1 -> ttsSleepAfterChapter
                                    0 -> !ttsSleepAfterChapter && ttsSleepEndTimeMs == 0L
                                    else -> !ttsSleepAfterChapter && ttsSleepRemainingMin in (mins - 2)..(mins + 1) && ttsSleepEndTimeMs > 0L
                                }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (selected) MiuixTheme.colorScheme.primary
                                            else MiuixTheme.colorScheme.surfaceContainer,
                                        )
                                        .hyperOsPressScale(pressedScale = 0.94f, hapticOnTap = true) {
                                            when (mins) {
                                                0 -> {
                                                    ttsSleepAfterChapter = false
                                                    ttsSleepEndTimeMs = 0L
                                                    ttsSleepRemainingMin = 0
                                                }
                                                -1 -> {
                                                    ttsSleepEndTimeMs = 0L
                                                    ttsSleepRemainingMin = 0
                                                    ttsSleepAfterChapter = true
                                                }
                                                else -> {
                                                    ttsSleepAfterChapter = false
                                                    ttsSleepEndTimeMs = PlatformBridge.currentTimeMillis() + mins * 60_000L
                                                    ttsSleepRemainingMin = mins
                                                }
                                            }
                                        }
                                        .padding(vertical = 8.dp),
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 11.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (selected) MiuixTheme.colorScheme.onPrimary else MiuixTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }

                // Open Full-Screen MultiTTS Voice & Config Manager
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MiuixTheme.colorScheme.surfaceContainer)
                        .hyperOsPressScale(pressedScale = 0.96f, hapticOnTap = true) {
                            showTtsSheet = false
                            onOpenTtsManager()
                        }
                        .padding(vertical = 13.dp),
                ) {
                    Text(
                        text = "切换音色 / 导入 MultiTTS 配置文件 (${importedTtsSpeakers.size + systemTtsSpeakers.size} 个音色)",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.primary,
                    )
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
        highlighted -> MiuixTheme.colorScheme.primary.copy(alpha = 0.20f)
        else -> tint.copy(alpha = 0.10f)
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
    leftPadDp: Float,
    rightPadDp: Float,
    topPadDp: Float,
    bottomPadDp: Float,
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
                    start = leftPadDp.dp,
                    end = rightPadDp.dp,
                    top = topPadDp.dp,
                    bottom = bottomPadDp.dp,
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
            Column(
                verticalArrangement = Arrangement.spacedBy(settings.paragraphSpacingDp.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                page.paragraphs.forEach { para ->
                    Text(
                        text = para,
                        style = bodyStyle,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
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
