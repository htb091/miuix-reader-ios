package io.miuixreader

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import io.miuixreader.engine.epub.EpubParser
import io.miuixreader.engine.reader.BookContentCache
import io.miuixreader.engine.reader.BookCoverCache
import io.miuixreader.engine.source.BookSourceEngine
import io.miuixreader.engine.sync.BackupRestorePayload
import io.miuixreader.engine.sync.BookFilenameParser
import io.miuixreader.engine.sync.ChapterTitleMatcher
import io.miuixreader.engine.sync.SingleSyncResult
import io.miuixreader.engine.sync.WebDavSyncEngine
import io.miuixreader.engine.sync.toWebDavConfig
import io.miuixreader.engine.tts.MultiTtsEngine
import io.miuixreader.model.BookChapter
import io.miuixreader.model.BookFormat
import io.miuixreader.model.LegadoBook
import io.miuixreader.model.LegadoBookProgress
import io.miuixreader.model.LegadoBookSource
import io.miuixreader.model.LocalBook
import io.miuixreader.model.OnlineSearchBook
import io.miuixreader.platform.ImportedBookFile
import io.miuixreader.platform.PlatformBridge
import io.miuixreader.ui.icons.MiuixReaderIcons
import io.miuixreader.ui.miuix.CapsuleNavItem
import io.miuixreader.ui.miuix.GlassAppearanceConfig
import io.miuixreader.ui.miuix.GlassHighlightSize
import io.miuixreader.ui.miuix.HyperOsMotion
import io.miuixreader.ui.miuix.LocalGlassAppearance
import io.miuixreader.ui.miuix.MiuixFloatingCapsuleBottomBar
import io.miuixreader.ui.miuix.RefinedBookCoverSeedHexes
import io.miuixreader.ui.miuix.hyperOsPressScale
import io.miuixreader.ui.miuix.miuixSoftGlowSurface
import io.miuixreader.ui.miuix.refinedCoverColors
import io.miuixreader.ui.sample.SampleBooks
import io.miuixreader.ui.screens.BookSourceManagerScreen
import io.miuixreader.ui.screens.BookshelfScreen
import io.miuixreader.ui.screens.DiscoverScreen
import io.miuixreader.ui.screens.PdfReaderScreen
import io.miuixreader.ui.screens.SettingsScreen
import io.miuixreader.ui.screens.StatsScreen
import io.miuixreader.ui.screens.TtsManagerScreen
import io.miuixreader.ui.screens.TxtReaderScreen
import io.miuixreader.ui.theme.MiuixReaderTheme
import io.miuixreader.ui.theme.ReaderSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurDefaults
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.blur.textureBlur
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.PI
import kotlin.math.sin

private const val PREF_KEY_SETTINGS = "miuix_reader_settings_v2"
private const val PREF_KEY_PROGRESS_MAP = "miuix_reader_progress_map_v1"
private const val PREF_KEY_BOOK_FLAGS = "miuix_reader_book_flags_v1"
private const val PREF_KEY_DELETED_IDS = "miuix_reader_deleted_ids_v1"
private const val PREF_KEY_RESTORED_ANDROID_BOOKS = "miuix_reader_restored_android_books_v1"
private const val PREF_KEY_ONLINE_BOOKS = "miuix_reader_online_books_v1"
private const val PREF_KEY_DAILY_READ_MINUTES = "miuix_reader_daily_read_minutes_v1"
private const val PREF_KEY_SYNC_ANCHORS = "miuix_reader_sync_anchors_v2"

@Serializable
private data class BookSyncAnchor(
    val remoteChapterIndex: Int = 0,
    val remoteChapterTitle: String = "",
    val indexOffset: Int = 0,
    val localTotalChapters: Int = 0,
    val calibrated: Boolean = false,
)

@Serializable
private data class PersistedOnlineBook(
    val id: String,
    val name: String,
    val author: String = "",
    val originSourceUrl: String,
    val originSourceName: String = "",
    val onlineBookUrl: String,
    val onlineTocUrl: String? = null,
    val coverUrl: String? = null,
    val coverTintHex: Long = 0xFF374E47,
    val durChapterIndex: Int = 0,
    val durChapterPos: Int = 0,
    val durChapterTitle: String = "",
    val totalChapters: Int = 1,
    val durChapterTime: Long = 0L,
    val readTimeMillis: Long = 0L,
) {
    fun toLocalBook(): LocalBook = LocalBook(
        id = id,
        name = name,
        author = author,
        format = BookFormat.TXT,
        filePath = null,
        coverTintHex = coverTintHex,
        durChapterIndex = durChapterIndex,
        durChapterPos = durChapterPos,
        durChapterTitle = durChapterTitle,
        totalChapters = totalChapters.coerceAtLeast(1),
        durChapterTime = durChapterTime,
        readTimeMillis = readTimeMillis,
        originSourceUrl = originSourceUrl,
        originSourceName = originSourceName,
        onlineBookUrl = onlineBookUrl,
        onlineTocUrl = onlineTocUrl,
        coverUrl = coverUrl,
    )
}

@Serializable
private data class BookUserFlags(
    val isPinned: Boolean = false,
    val isFavorite: Boolean = false,
    val readTimeMillis: Long = 0L,
)

@Serializable
private data class RestoredAndroidBook(
    val id: String,
    val name: String,
    val author: String = "",
    val formatName: String = BookFormat.TXT.name,
    val coverTintHex: Long = 0xFF2B6DE9,
    val durChapterIndex: Int = 0,
    val durChapterPos: Int = 0,
    val durChapterTitle: String = "",
    val totalChapters: Int = 1,
    val durChapterTime: Long = 0L,
    val readTimeMillis: Long = 0L,
) {
    fun toLocalBook(): LocalBook = LocalBook(
        id = id,
        name = name,
        author = author,
        format = runCatching { BookFormat.valueOf(formatName) }.getOrDefault(BookFormat.TXT),
        filePath = null,
        coverTintHex = coverTintHex,
        durChapterIndex = durChapterIndex,
        durChapterPos = durChapterPos,
        durChapterTitle = durChapterTitle,
        totalChapters = totalChapters.coerceAtLeast(1),
        durChapterTime = durChapterTime,
        readTimeMillis = readTimeMillis,
        syncedFromWebDav = true,
        isCloudPlaceholder = true,
    )
}

private val AppJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

private val CoverPalettePool = RefinedBookCoverSeedHexes

private fun loadPersistedSettings(): ReaderSettings {
    val raw = PlatformBridge.loadString(PREF_KEY_SETTINGS) ?: return ReaderSettings()
    return runCatching { AppJson.decodeFromString<ReaderSettings>(raw) }
        .getOrDefault(ReaderSettings())
}

private fun savePersistedSettings(settings: ReaderSettings) {
    runCatching { PlatformBridge.saveString(PREF_KEY_SETTINGS, AppJson.encodeToString(settings)) }
}

private fun loadPersistedProgressMap(): Map<String, LegadoBookProgress> {
    val raw = PlatformBridge.loadString(PREF_KEY_PROGRESS_MAP) ?: return emptyMap()
    return runCatching { AppJson.decodeFromString<Map<String, LegadoBookProgress>>(raw) }
        .getOrDefault(emptyMap())
}

private fun savePersistedProgressMap(map: Map<String, LegadoBookProgress>) {
    runCatching { PlatformBridge.saveString(PREF_KEY_PROGRESS_MAP, AppJson.encodeToString(map)) }
}

private fun loadBookFlags(): Map<String, BookUserFlags> {
    val raw = PlatformBridge.loadString(PREF_KEY_BOOK_FLAGS) ?: return emptyMap()
    return runCatching { AppJson.decodeFromString<Map<String, BookUserFlags>>(raw) }
        .getOrDefault(emptyMap())
}

private fun saveBookFlags(map: Map<String, BookUserFlags>) {
    runCatching { PlatformBridge.saveString(PREF_KEY_BOOK_FLAGS, AppJson.encodeToString(map)) }
}

private fun loadDeletedIds(): Set<String> {
    val raw = PlatformBridge.loadString(PREF_KEY_DELETED_IDS) ?: return emptySet()
    return runCatching { AppJson.decodeFromString<Set<String>>(raw) }
        .getOrDefault(emptySet())
}

private fun saveDeletedIds(ids: Set<String>) {
    runCatching { PlatformBridge.saveString(PREF_KEY_DELETED_IDS, AppJson.encodeToString(ids)) }
}

private fun loadRestoredAndroidBooks(): List<RestoredAndroidBook> {
    val raw = PlatformBridge.loadString(PREF_KEY_RESTORED_ANDROID_BOOKS) ?: return emptyList()
    return runCatching { AppJson.decodeFromString<List<RestoredAndroidBook>>(raw) }
        .getOrDefault(emptyList())
}

private fun saveRestoredAndroidBooks(list: List<RestoredAndroidBook>) {
    runCatching { PlatformBridge.saveString(PREF_KEY_RESTORED_ANDROID_BOOKS, AppJson.encodeToString(list)) }
}

private fun loadPersistedOnlineBooks(): List<PersistedOnlineBook> {
    val raw = PlatformBridge.loadString(PREF_KEY_ONLINE_BOOKS) ?: return emptyList()
    return runCatching { AppJson.decodeFromString<List<PersistedOnlineBook>>(raw) }
        .getOrDefault(emptyList())
}

private fun savePersistedOnlineBooks(list: List<PersistedOnlineBook>) {
    runCatching { PlatformBridge.saveString(PREF_KEY_ONLINE_BOOKS, AppJson.encodeToString(list)) }
}

private fun loadDailyReadMinutes(): Map<Long, Int> {
    val raw = PlatformBridge.loadString(PREF_KEY_DAILY_READ_MINUTES) ?: return emptyMap()
    return runCatching { AppJson.decodeFromString<Map<Long, Int>>(raw) }
        .getOrDefault(emptyMap())
}

private fun saveDailyReadMinutes(map: Map<Long, Int>) {
    // Keep only the most recent 60 days so preferences stay compact
    val trimmed = map.entries.sortedByDescending { it.key }.take(60).associate { it.key to it.value }
    runCatching { PlatformBridge.saveString(PREF_KEY_DAILY_READ_MINUTES, AppJson.encodeToString(trimmed)) }
}

private fun loadSyncAnchors(): Map<String, BookSyncAnchor> {
    val raw = PlatformBridge.loadString(PREF_KEY_SYNC_ANCHORS) ?: return emptyMap()
    return runCatching { AppJson.decodeFromString<Map<String, BookSyncAnchor>>(raw) }
        .getOrDefault(emptyMap())
}

private fun saveSyncAnchors(map: Map<String, BookSyncAnchor>) {
    runCatching { PlatformBridge.saveString(PREF_KEY_SYNC_ANCHORS, AppJson.encodeToString(map)) }
}

private fun currentLocalEpochDay(): Long {
    // Local Beijing/UTC+8 friendly day bucket (millisecond / 86_400_000)
    return (PlatformBridge.currentTimeMillis() + 8L * 3_600_000L) / 86_400_000L
}

@Composable
fun MiuixReaderApp() {
    var settings by remember { mutableStateOf(loadPersistedSettings()) }
    var progressMap by remember { mutableStateOf(loadPersistedProgressMap()) }
    var bookFlags by remember { mutableStateOf(loadBookFlags()) }
    var deletedIds by remember { mutableStateOf(loadDeletedIds()) }
    var restoredAndroidBooks by remember { mutableStateOf(loadRestoredAndroidBooks()) }
    var persistedOnlineBooks by remember { mutableStateOf(loadPersistedOnlineBooks()) }
    var bookSources by remember { mutableStateOf(BookSourceEngine.loadSavedSources()) }

    fun hydrateBook(book: LocalBook): LocalBook {
        val saved = progressMap[book.id]
        val flags = bookFlags[book.id]
        return book.copy(
            durChapterIndex = saved?.durChapterIndex ?: book.durChapterIndex,
            durChapterPos = saved?.durChapterPos ?: book.durChapterPos,
            durChapterTitle = saved?.durChapterTitle ?: book.durChapterTitle,
            durChapterTime = saved?.durChapterTime ?: book.durChapterTime,
            isPinned = flags?.isPinned ?: book.isPinned,
            isFavorite = flags?.isFavorite ?: book.isFavorite,
            readTimeMillis = maxOf(book.readTimeMillis, flags?.readTimeMillis ?: 0L),
        )
    }

    var books by remember {
        mutableStateOf(
            (
                persistedOnlineBooks.map { it.toLocalBook() } +
                    restoredAndroidBooks.map { it.toLocalBook() } +
                    SampleBooks.builtInSamples()
                )
                .filter { it.id !in deletedIds }
                .map { hydrateBook(it) },
        )
    }

    // HyperOS / Miuix nonlinear book open/close animation state + LIVE unscaled cover rects
    var targetOpenBookId by remember { mutableStateOf<String?>(null) }
    var presentedBookId by remember { mutableStateOf<String?>(null) }
    var isOpeningAnim by remember { mutableStateOf(false) }
    var launchCoverRect by remember { mutableStateOf<Rect?>(null) }
    val liveCoverRects = remember { mutableMapOf<String, Rect>() }
    val bookOpenAnim = remember { Animatable(0f) }

    // Interactive prompt when tapping a restored Android backup book whose raw file isn't on iPhone yet
    var pendingCloudBook by remember { mutableStateOf<LocalBook?>(null) }
    var cloudBindStatus by remember { mutableStateOf<String?>(null) }
    var cloudBindBusy by remember { mutableStateOf(false) }
    var pendingSearchBindBook by remember { mutableStateOf<LocalBook?>(null) }
    var discoverAutoSearchKeyword by remember { mutableStateOf<String?>(null) }
    var discoverAutoSearchToken by remember { mutableIntStateOf(0) }

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showBookSourceManagerPage by remember { mutableStateOf(false) }
    var showTtsManagerPage by remember { mutableStateOf(false) }
    var showLaunchSplash by remember { mutableStateOf(true) }
    var ttsConfig by remember { mutableStateOf(MultiTtsEngine.loadConfig()) }
    var importedTtsSpeakers by remember { mutableStateOf(MultiTtsEngine.loadImportedSpeakers()) }
    var systemTtsSpeakers by remember { mutableStateOf(MultiTtsEngine.loadSystemSpeakers()) }
    var ttsReplaceRules by remember { mutableStateOf(MultiTtsEngine.loadReplaceRules()) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var webDavStatusSummary by remember { mutableStateOf<String?>(null) }
    var isWebDavSyncing by remember { mutableStateOf(false) }
    var dirtySyncBookIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var dailyReadMinutes by remember { mutableStateOf(loadDailyReadMinutes()) }
    var syncAnchors by remember { mutableStateOf(loadSyncAnchors()) }

    val appScope = rememberCoroutineScope()

    fun cachedChaptersForBook(book: LocalBook): List<BookChapter>? {
        if (book.isOnlineBook) {
            val key = BookSourceEngine.cacheKeyFor(book.originSourceUrl.orEmpty(), book.onlineBookUrl.orEmpty())
            return BookSourceEngine.loadCachedToc(key)?.map { oc ->
                BookChapter(index = oc.index, title = oc.title, startOffset = 0, endOffset = 0)
            }
        }
        return BookContentCache.get(book.id, book.tocRuleId)?.parseResult?.chapters
    }

    /**
     * Guarantees local TXT/EPUB chapters are loaded & cached before WebDAV comparison/upload,
     * eliminating the cold-open / background-sync race where `localChapters == null` skipped calibration!
     */
    suspend fun ensureChaptersForSync(book: LocalBook): List<BookChapter>? {
        cachedChaptersForBook(book)?.let { return it }
        if (!book.isOnlineBook && book.filePath != null && (book.format == BookFormat.TXT || book.format == BookFormat.EPUB)) {
            return withContext(Dispatchers.Default) {
                runCatching { BookContentCache.loadAndCacheBlocking(book, book.tocRuleId).parseResult.chapters }.getOrNull()
            }
        }
        return null
    }

    fun isExactAndroidTxtBook(book: LocalBook): Boolean =
        book.format == BookFormat.TXT && !book.isOnlineBook && book.filePath != null

    fun validSyncOffsetFor(book: LocalBook, chapters: List<BookChapter>?): Int {
        val anchor = syncAnchors[book.id] ?: return 0
        if (chapters != null && anchor.localTotalChapters > 0 && anchor.localTotalChapters != chapters.size) {
            // TOC chapter count changed (e.g. upgraded to exact Android TXT rule) — drop stale offset!
            return 0
        }
        return anchor.indexOffset
    }

    fun updateSyncAnchor(bookId: String, anchor: BookSyncAnchor) {
        val next = syncAnchors + (bookId to anchor)
        syncAnchors = next
        saveSyncAnchors(next)
    }

    fun recordCalibratedOffset(
        bookId: String,
        offset: Int,
        remoteIdx: Int? = null,
        remoteTitle: String? = null,
        localTotalChapters: Int? = null,
    ) {
        val prev = syncAnchors[bookId]
        updateSyncAnchor(
            bookId,
            BookSyncAnchor(
                remoteChapterIndex = remoteIdx ?: prev?.remoteChapterIndex ?: 0,
                remoteChapterTitle = remoteTitle ?: prev?.remoteChapterTitle.orEmpty(),
                indexOffset = offset,
                localTotalChapters = localTotalChapters ?: prev?.localTotalChapters ?: 0,
                calibrated = true,
            ),
        )
    }

    // Dismiss Folio animated splash smoothly once choreographed reveal & sheen finish
    LaunchedEffect(Unit) {
        delay(1080L)
        showLaunchSplash = false
    }

    // Active reading timer: accumulates real daily reading minutes + per-book readTimeMillis for visual stats!
    LaunchedEffect(presentedBookId) {
        val openId = presentedBookId ?: return@LaunchedEffect
        while (true) {
            delay(60_000L)
            val today = currentLocalEpochDay()
            val nextDaily = dailyReadMinutes + (today to ((dailyReadMinutes[today] ?: 0) + 1))
            dailyReadMinutes = nextDaily
            saveDailyReadMinutes(nextDaily)
            val curFlags = bookFlags[openId] ?: BookUserFlags()
            val nextReadMs = curFlags.readTimeMillis + 60_000L
            val nextFlags = bookFlags + (openId to curFlags.copy(readTimeMillis = nextReadMs))
            bookFlags = nextFlags
            saveBookFlags(nextFlags)
            books = books.map { b ->
                if (b.id == openId) b.copy(readTimeMillis = maxOf(b.readTimeMillis + 60_000L, nextReadMs)) else b
            }
        }
    }

    fun applyRemoteProgress(
        bookId: String,
        remote: LegadoBookProgress,
        matchedName: String? = null,
        matchedAuthor: String? = null,
        preCalibratedOffset: Int? = null,
    ) {
        val currentBook = books.firstOrNull { it.id == bookId }
        val chapters = currentBook?.let { cachedChaptersForBook(it) }
        val existingOffset = preCalibratedOffset ?: currentBook?.let { validSyncOffsetFor(it, chapters) } ?: 0

        val resolvedIdx: Int
        if (!chapters.isNullOrEmpty()) {
            val hintLocalIdx = (remote.durChapterIndex - existingOffset).coerceIn(0, chapters.lastIndex)
            val match = ChapterTitleMatcher.resolveChapterIndexWithConfidence(
                chapters = chapters,
                fallbackIndex = hintLocalIdx,
                targetTitle = remote.durChapterTitle,
            )
            resolvedIdx = match.index
            if (match.matchedByTitle) {
                val rawMeasured = remote.durChapterIndex - match.index
                val safeOffset = when {
                    preCalibratedOffset != null -> preCalibratedOffset
                    currentBook != null && isExactAndroidTxtBook(currentBook) && rawMeasured > 0 -> 0
                    remote.client == "folio-ios" -> existingOffset
                    else -> rawMeasured
                }
                recordCalibratedOffset(
                    bookId = bookId,
                    offset = safeOffset,
                    remoteIdx = remote.durChapterIndex,
                    remoteTitle = remote.durChapterTitle.orEmpty(),
                    localTotalChapters = chapters.size,
                )
            } else if (preCalibratedOffset != null) {
                recordCalibratedOffset(
                    bookId = bookId,
                    offset = preCalibratedOffset,
                    remoteIdx = remote.durChapterIndex,
                    remoteTitle = remote.durChapterTitle.orEmpty(),
                    localTotalChapters = chapters.size,
                )
            }
        } else {
            resolvedIdx = (remote.durChapterIndex - existingOffset).coerceAtLeast(0)
            // Chapters aren't loaded yet: save Android's raw remote index & title so TxtReaderScreen
            // calibrates `remoteIdx - resolvedLocalIdx` the instant this book is opened!
            updateSyncAnchor(
                bookId,
                BookSyncAnchor(
                    remoteChapterIndex = remote.durChapterIndex,
                    remoteChapterTitle = remote.durChapterTitle.orEmpty(),
                    indexOffset = existingOffset,
                    calibrated = preCalibratedOffset != null,
                ),
            )
        }
        val resolvedTitle = chapters?.getOrNull(resolvedIdx)?.title
            ?: remote.durChapterTitle
            ?: currentBook?.durChapterTitle.orEmpty()

        val savedRemote = remote.copy(
            durChapterIndex = resolvedIdx,
            durChapterTitle = resolvedTitle.ifBlank { remote.durChapterTitle },
        )
        val nextMap = progressMap + (bookId to savedRemote)
        progressMap = nextMap
        savePersistedProgressMap(nextMap)
        books = books.map { item ->
            if (item.id == bookId) {
                item.copy(
                    name = matchedName?.takeIf { it.isNotBlank() } ?: item.name,
                    author = matchedAuthor?.takeIf { it.isNotBlank() } ?: item.author,
                    durChapterIndex = resolvedIdx,
                    durChapterPos = remote.durChapterPos,
                    durChapterTitle = resolvedTitle,
                    totalChapters = chapters?.size ?: item.totalChapters,
                    durChapterTime = remote.durChapterTime,
                    syncedFromWebDav = true,
                )
            } else {
                item
            }
        }
    }

    fun applyAndroidBackup(payload: BackupRestorePayload, includeOnlineBooks: Boolean = false): String {
        val readTimeByTitle = payload.readRecords
            .groupBy { BookFilenameParser.normalizedTitleKey(it.bookName) }
            .mapValues { (_, list) -> list.sumOf { it.readTime } }

        // 0. Auto-import Android `bookSource.json` FIRST so all backup online books bind directly to their exact Android source!
        var importedSourcesCount = 0
        val activeSources = if (payload.bookSources.isNotEmpty()) {
            val merged = BookSourceEngine.mergeSources(bookSources, payload.bookSources)
            importedSourcesCount = payload.bookSources.size
            bookSources = merged
            BookSourceEngine.saveSources(merged)
            merged
        } else {
            bookSources
        }

        val updatedProgress = progressMap.toMutableMap()
        val updatedFlags = bookFlags.toMutableMap()
        val updatedAnchors = syncAnchors.toMutableMap()
        var matchedBooksCount = 0

        // 1. Update existing real local/online books on iPhone (preserving exact Android source & coverUrl!)
        val realLocalKeys = mutableSetOf<String>()
        val updatedExistingBooks = books.map { local ->
            if (local.sampleContent != null) return@map local
            val localKey = BookFilenameParser.normalizedTitleKey(local.name)
            if (!local.isCloudPlaceholder && localKey.isNotEmpty()) {
                realLocalKeys.add(localKey)
            }
            val match = payload.localBookEntries.firstOrNull {
                BookFilenameParser.normalizedTitleKey(it.name) == localKey
            } ?: payload.allBookshelfEntries.firstOrNull {
                val key = BookFilenameParser.normalizedTitleKey(it.name)
                key.isNotEmpty() && (key == localKey || localKey.startsWith(key) || key.startsWith(localKey))
            }
            val syncedReadTime = readTimeByTitle[localKey] ?: local.readTimeMillis

            if (match != null) {
                if (!local.isCloudPlaceholder) matchedBooksCount++
                val takeRemote = match.durChapterTime >= local.durChapterTime ||
                    (local.durChapterIndex == 0 && match.durChapterIndex > 0)
                val finalIdx = if (takeRemote) match.durChapterIndex else local.durChapterIndex
                val finalPos = if (takeRemote) match.durChapterPos else local.durChapterPos
                val finalTitle = if (takeRemote) (match.durChapterTitle ?: local.durChapterTitle) else local.durChapterTitle
                val finalTime = maxOf(match.durChapterTime, local.durChapterTime)
                val finalTotal = maxOf(local.totalChapters, match.totalChapterNum.coerceAtLeast(1))
                val finalName = match.name.ifBlank { local.name }
                val finalAuthor = match.author.ifBlank { local.author }
                val finalReadTime = maxOf(local.readTimeMillis, syncedReadTime)
                val matchedSrc = if (match.origin != LegadoBook.ORIGIN_LOCAL_BOOK) {
                    BookSourceEngine.findMatchingSource(activeSources, match.origin, match.originName)
                } else {
                    null
                }

                updatedProgress[local.id] = LegadoBookProgress(
                    name = finalName,
                    author = finalAuthor,
                    durChapterIndex = finalIdx,
                    durChapterPos = finalPos,
                    durChapterTime = finalTime,
                    durChapterTitle = finalTitle.ifBlank { null },
                )
                if (!match.durChapterTitle.isNullOrBlank()) {
                    updatedAnchors[local.id] = BookSyncAnchor(
                        remoteChapterIndex = match.durChapterIndex,
                        remoteChapterTitle = match.durChapterTitle,
                        indexOffset = updatedAnchors[local.id]?.indexOffset ?: 0,
                        calibrated = false,
                    )
                }
                val curFlags = updatedFlags[local.id] ?: BookUserFlags()
                updatedFlags[local.id] = curFlags.copy(readTimeMillis = finalReadTime)

                local.copy(
                    name = finalName,
                    author = finalAuthor,
                    durChapterIndex = finalIdx,
                    durChapterPos = finalPos,
                    durChapterTitle = finalTitle,
                    totalChapters = finalTotal,
                    durChapterTime = finalTime,
                    readTimeMillis = finalReadTime,
                    originSourceUrl = if (local.isOnlineBook) {
                        matchedSrc?.bookSourceUrl ?: match.origin.takeIf { it != LegadoBook.ORIGIN_LOCAL_BOOK && it.isNotBlank() } ?: local.originSourceUrl
                    } else {
                        local.originSourceUrl
                    },
                    originSourceName = if (local.isOnlineBook) {
                        matchedSrc?.bookSourceName ?: match.originName.ifBlank { local.originSourceName }
                    } else {
                        local.originSourceName
                    },
                    onlineTocUrl = match.tocUrl?.takeIf { it.isNotBlank() } ?: local.onlineTocUrl,
                    coverUrl = match.coverUrl?.takeIf { it.isNotBlank() } ?: local.coverUrl,
                    syncedFromWebDav = true,
                )
            } else if (syncedReadTime > local.readTimeMillis) {
                val curFlags = updatedFlags[local.id] ?: BookUserFlags()
                updatedFlags[local.id] = curFlags.copy(readTimeMillis = syncedReadTime)
                local.copy(readTimeMillis = syncedReadTime)
            } else {
                local
            }
        }

        // 2. Restore missing Android bookshelf books directly onto the iOS bookshelf with exact Android source!
        val entriesToRestore = if (includeOnlineBooks) {
            payload.allBookshelfEntries
        } else {
            payload.localBookEntries.ifEmpty { payload.allBookshelfEntries }
        }
        val restoredById = restoredAndroidBooks.associateBy { it.id }.toMutableMap()
        val onlineById = persistedOnlineBooks.associateBy { it.id }.toMutableMap()
        val existingIds = updatedExistingBooks.map { it.id }.toMutableSet()
        val upgradedPlaceholderIds = mutableSetOf<String>()
        val addedBooks = mutableListOf<LocalBook>()
        var upgradedCount = 0
        var nextDeleted = deletedIds

        entriesToRestore.forEachIndexed { idx, entry ->
            val rawName = entry.name.trim()
            if (rawName.isBlank()) return@forEachIndexed
            val key = BookFilenameParser.normalizedTitleKey(rawName)
            if (key.isEmpty() || key in realLocalKeys) return@forEachIndexed

            val isAndroidOnline = entry.origin != LegadoBook.ORIGIN_LOCAL_BOOK &&
                entry.origin.isNotBlank() &&
                entry.bookUrl.isNotBlank() &&
                !entry.bookUrl.startsWith("content://", ignoreCase = true) &&
                !entry.bookUrl.startsWith("file://", ignoreCase = true) &&
                !entry.bookUrl.startsWith("/")

            val readTime = readTimeByTitle[key] ?: 0L

            if (isAndroidOnline) {
                // Directly bind to the exact Android book source (normalizing trailing slashes / scheme / name)
                val exactSource = BookSourceEngine.findMatchingSource(activeSources, entry.origin, entry.originName)
                val boundSourceUrl = exactSource?.bookSourceUrl ?: entry.origin
                val boundSourceName = exactSource?.bookSourceName ?: entry.originName
                val id = "online-${BookSourceEngine.cacheKeyFor(boundSourceUrl, entry.bookUrl)}"
                if (id in nextDeleted) nextDeleted = nextDeleted - id

                // Upgrade any stale blue "android-$key" placeholder previously restored before v1.2.0!
                val legacyPlaceholderId = "android-$key"
                val legacyPlaceholder = updatedExistingBooks.firstOrNull { it.id == legacyPlaceholderId && it.isCloudPlaceholder }
                if (legacyPlaceholder != null) {
                    upgradedPlaceholderIds.add(legacyPlaceholderId)
                    restoredById.remove(legacyPlaceholderId)
                    upgradedCount++
                }

                val existingOnline = onlineById[id]
                val tint = legacyPlaceholder?.coverTintHex
                    ?: existingOnline?.coverTintHex
                    ?: CoverPalettePool[(updatedExistingBooks.size + idx) % CoverPalettePool.size]
                val record = PersistedOnlineBook(
                    id = id,
                    name = rawName,
                    author = entry.author.trim(),
                    originSourceUrl = boundSourceUrl,
                    originSourceName = boundSourceName,
                    onlineBookUrl = entry.bookUrl,
                    onlineTocUrl = entry.tocUrl?.takeIf { it.isNotBlank() } ?: existingOnline?.onlineTocUrl,
                    coverUrl = entry.coverUrl?.takeIf { it.isNotBlank() } ?: existingOnline?.coverUrl,
                    coverTintHex = tint,
                    durChapterIndex = entry.durChapterIndex,
                    durChapterPos = entry.durChapterPos,
                    durChapterTitle = entry.durChapterTitle.orEmpty(),
                    totalChapters = entry.totalChapterNum.coerceAtLeast(1),
                    durChapterTime = maxOf(entry.durChapterTime, legacyPlaceholder?.durChapterTime ?: 0L),
                    readTimeMillis = maxOf(readTime, legacyPlaceholder?.readTimeMillis ?: 0L, existingOnline?.readTimeMillis ?: 0L),
                )
                onlineById[id] = record
                updatedProgress[id] = LegadoBookProgress(
                    name = record.name,
                    author = record.author,
                    durChapterIndex = record.durChapterIndex,
                    durChapterPos = record.durChapterPos,
                    durChapterTime = record.durChapterTime,
                    durChapterTitle = record.durChapterTitle.ifBlank { null },
                )
                if (!entry.durChapterTitle.isNullOrBlank()) {
                    updatedAnchors[id] = BookSyncAnchor(
                        remoteChapterIndex = entry.durChapterIndex,
                        remoteChapterTitle = entry.durChapterTitle,
                        indexOffset = updatedAnchors[id]?.indexOffset ?: 0,
                        calibrated = false,
                    )
                }
                val curFlags = updatedFlags[id] ?: updatedFlags[legacyPlaceholderId] ?: BookUserFlags()
                updatedFlags[id] = curFlags.copy(readTimeMillis = record.readTimeMillis)
                if (id !in existingIds) {
                    existingIds.add(id)
                    addedBooks.add(hydrateBook(record.toLocalBook()))
                }
                return@forEachIndexed
            }

            val id = "android-$key"
            if (id in nextDeleted) {
                nextDeleted = nextDeleted - id
            }
            val lowerUrl = entry.bookUrl.lowercase()
            val inferredFormat = when {
                lowerUrl.endsWith(".epub") -> BookFormat.EPUB
                lowerUrl.endsWith(".pdf") -> BookFormat.PDF
                else -> BookFormat.TXT
            }
            val existingSaved = restoredById[id]
            val tint = existingSaved?.coverTintHex
                ?: CoverPalettePool[(updatedExistingBooks.size + idx) % CoverPalettePool.size]

            val restoredRecord = RestoredAndroidBook(
                id = id,
                name = rawName,
                author = entry.author.trim(),
                formatName = inferredFormat.name,
                coverTintHex = tint,
                durChapterIndex = entry.durChapterIndex,
                durChapterPos = entry.durChapterPos,
                durChapterTitle = entry.durChapterTitle.orEmpty(),
                totalChapters = entry.totalChapterNum.coerceAtLeast(1),
                durChapterTime = entry.durChapterTime,
                readTimeMillis = maxOf(readTime, existingSaved?.readTimeMillis ?: 0L),
            )
            restoredById[id] = restoredRecord
            updatedProgress[id] = LegadoBookProgress(
                name = restoredRecord.name,
                author = restoredRecord.author,
                durChapterIndex = restoredRecord.durChapterIndex,
                durChapterPos = restoredRecord.durChapterPos,
                durChapterTime = restoredRecord.durChapterTime,
                durChapterTitle = restoredRecord.durChapterTitle.ifBlank { null },
            )
            val curFlags = updatedFlags[id] ?: BookUserFlags()
            updatedFlags[id] = curFlags.copy(readTimeMillis = restoredRecord.readTimeMillis)

            if (id !in existingIds) {
                existingIds.add(id)
                addedBooks.add(hydrateBook(restoredRecord.toLocalBook()))
            }
        }

        if (nextDeleted != deletedIds) {
            deletedIds = nextDeleted
            saveDeletedIds(nextDeleted)
        }
        val persistedRestored = restoredById.values.toList()
        restoredAndroidBooks = persistedRestored
        saveRestoredAndroidBooks(persistedRestored)
        val persistedOnlineList = onlineById.values.toList()
        persistedOnlineBooks = persistedOnlineList
        savePersistedOnlineBooks(persistedOnlineList)
        progressMap = updatedProgress
        savePersistedProgressMap(updatedProgress)
        bookFlags = updatedFlags
        saveBookFlags(updatedFlags)
        syncAnchors = updatedAnchors
        saveSyncAnchors(updatedAnchors)

        books = addedBooks + updatedExistingBooks.filterNot { it.id in upgradedPlaceholderIds }
        val totalMin = (payload.readRecords.sumOf { it.readTime } / 60_000L).coerceAtLeast(0L)
        val sourceNote = if (importedSourcesCount > 0) "、导入 $importedSourcesCount 个书源" else ""
        val upgradeNote = if (upgradedCount > 0) "、升级 $upgradedCount 本为在线直读" else ""
        val msg = "已恢复 ${payload.backupFileName}：新增 ${addedBooks.size} 本$upgradeNote、同步 ${matchedBooksCount} 本本地进度$sourceNote（累计 ${totalMin} 分钟）"
        webDavStatusSummary = msg
        statusMessage = msg
        return msg
    }

    fun triggerSingleBookWebDavSync(book: LocalBook, silent: Boolean = false) {
        if (book.sampleContent != null) return
        val cfg = settings.toWebDavConfig()
        if (!cfg.isConfigured) {
            if (!silent) statusMessage = "请先在「设置 -> 同步与备份」配置 WebDAV"
            return
        }
        appScope.launch {
            if (!silent) statusMessage = "正在同步《${book.name}》进度…"
            val latestBook = books.firstOrNull { it.id == book.id } ?: book
            val chapters = ensureChaptersForSync(latestBook)
            val offset = validSyncOffsetFor(latestBook, chapters)
            // If TOC rule upgraded (e.g. 727 -> 724) and local book's durChapterTitle now sits at a new index,
            // align latestBook's local index by title BEFORE comparing/uploading so we never upload a stale 727-era index!
            val alignedBook = if (!chapters.isNullOrEmpty() && latestBook.durChapterTitle.isNotBlank()) {
                val m = ChapterTitleMatcher.resolveChapterIndexWithConfidence(
                    chapters = chapters,
                    fallbackIndex = latestBook.durChapterIndex.coerceIn(0, chapters.lastIndex),
                    targetTitle = latestBook.durChapterTitle,
                )
                if (m.matchedByTitle && m.index != latestBook.durChapterIndex) {
                    val fixed = latestBook.copy(durChapterIndex = m.index, totalChapters = chapters.size)
                    books = books.map { if (it.id == fixed.id) fixed else it }
                    fixed
                } else {
                    latestBook
                }
            } else {
                latestBook
            }
            when (
                val res = WebDavSyncEngine.syncBookProgress(
                    config = cfg,
                    book = alignedBook,
                    androidIndexOffset = offset,
                    localChapters = chapters,
                    isExactAndroidTxtToc = isExactAndroidTxtBook(alignedBook),
                )
            ) {
                is SingleSyncResult.Pulled -> {
                    dirtySyncBookIds = dirtySyncBookIds - alignedBook.id
                    applyRemoteProgress(
                        bookId = alignedBook.id,
                        remote = res.progress,
                        matchedName = res.matchedName,
                        matchedAuthor = res.matchedAuthor,
                        preCalibratedOffset = res.calibratedOffset,
                    )
                    if (!silent) statusMessage = "已拉取云端最新进度：${res.progress.durChapterTitle ?: "第 ${res.progress.durChapterIndex + 1} 章"}"
                }

                is SingleSyncResult.Pushed -> {
                    dirtySyncBookIds = dirtySyncBookIds - alignedBook.id
                    res.calibratedOffset?.let {
                        recordCalibratedOffset(alignedBook.id, it, localTotalChapters = chapters?.size)
                    }
                    if (!silent) statusMessage = "已上传进度至云端：${alignedBook.name}"
                }

                is SingleSyncResult.UpToDate -> {
                    dirtySyncBookIds = dirtySyncBookIds - alignedBook.id
                    res.calibratedOffset?.let {
                        recordCalibratedOffset(alignedBook.id, it, localTotalChapters = chapters?.size)
                    }
                    if (!silent) statusMessage = "云端与本地进度已一致：${alignedBook.name}"
                }

                is SingleSyncResult.Error -> {
                    if (!silent) statusMessage = res.message
                }
            }
        }
    }

    fun triggerSelectiveWebDavSync(selectedIds: Set<String>?, silent: Boolean = false) {
        val cfg = settings.toWebDavConfig()
        if (!cfg.isConfigured) {
            if (!silent) webDavStatusSummary = "请先配置 WebDAV 账号与密码"
            return
        }
        if (isWebDavSyncing) return
        val shelfBooksOnly = books.filter { it.sampleContent == null }
        val targetSet = selectedIds?.intersect(shelfBooksOnly.map { it.id }.toSet())
        if (targetSet != null && targetSet.isEmpty()) {
            if (!silent) webDavStatusSummary = "没有需要同步的书籍"
            return
        }
        isWebDavSyncing = true
        if (!silent) {
            webDavStatusSummary = if (targetSet == null) {
                "正在同步书架全部 ${shelfBooksOnly.size} 本书籍进度…"
            } else {
                "正在同步选定的 ${targetSet.size} 本书籍进度…"
            }
        }
        appScope.launch {
            // Ensure local chapters are loaded & pre-align any book whose TOC count changed before syncing!
            val alignedTargets = shelfBooksOnly.map { b ->
                if (targetSet != null && b.id !in targetSet) return@map b
                val chs = ensureChaptersForSync(b)
                if (!chs.isNullOrEmpty() && b.durChapterTitle.isNotBlank()) {
                    val m = ChapterTitleMatcher.resolveChapterIndexWithConfidence(
                        chapters = chs,
                        fallbackIndex = b.durChapterIndex.coerceIn(0, chs.lastIndex),
                        targetTitle = b.durChapterTitle,
                    )
                    if (m.matchedByTitle && m.index != b.durChapterIndex) {
                        b.copy(durChapterIndex = m.index, totalChapters = chs.size)
                    } else {
                        b
                    }
                } else {
                    b
                }
            }
            val summary = WebDavSyncEngine.syncSelectedBooks(
                config = cfg,
                books = alignedTargets,
                selectedIds = targetSet,
                offsetProvider = { b -> validSyncOffsetFor(b, cachedChaptersForBook(b)) },
                chaptersProvider = { b -> ensureChaptersForSync(b) },
                exactTxtProvider = { b -> isExactAndroidTxtBook(b) },
            )
            summary.calibratedOffsets.forEach { (bookId, measuredOffset) ->
                val chSize = alignedTargets.firstOrNull { it.id == bookId }?.let { cachedChaptersForBook(it)?.size }
                recordCalibratedOffset(bookId, measuredOffset, localTotalChapters = chSize)
            }
            summary.pulled.forEach { (bookId, pulled) ->
                applyRemoteProgress(
                    bookId = bookId,
                    remote = pulled.progress,
                    matchedName = pulled.matchedName,
                    matchedAuthor = pulled.matchedAuthor,
                    preCalibratedOffset = pulled.calibratedOffset,
                )
            }
            if (summary.syncedIds.isNotEmpty()) {
                dirtySyncBookIds = dirtySyncBookIds - summary.syncedIds
            }
            isWebDavSyncing = false
            if (!silent) {
                webDavStatusSummary = if (summary.errorMessage != null && summary.pulled.isEmpty() && summary.pushedCount == 0) {
                    summary.errorMessage
                } else {
                    "同步完成：拉取 ${summary.pulled.size} 本 · 上传 ${summary.pushedCount} 本 · 已最新 ${summary.upToDateCount} 本"
                }
            }
        }
    }

    // Active iOS lifecycle hook: sync bookshelf (dirty-only or all) immediately on Home / Lock Screen / App Switcher!
    DisposableEffect(Unit) {
        PlatformBridge.setAppBackgroundListener {
            if (!settings.webDavAutoSyncProgress || !settings.autoSyncOnAppBackground) return@setAppBackgroundListener
            val cfg = settings.toWebDavConfig()
            if (!cfg.isConfigured) return@setAppBackgroundListener
            val shelfIds = books.filter { it.sampleContent == null }.map { it.id }.toSet()
            val candidateIds = if (settings.autoSyncDirtyOnly) {
                val activeDirty = dirtySyncBookIds.toMutableSet()
                presentedBookId?.let { activeDirty.add(it) }
                activeDirty.intersect(shelfIds)
            } else {
                shelfIds
            }
            if (candidateIds.isNotEmpty()) {
                triggerSelectiveWebDavSync(selectedIds = candidateIds, silent = true)
            }
        }
        onDispose {
            PlatformBridge.setAppBackgroundListener(null)
        }
    }

    // Idle background preload of top 2 local TXT/EPUB + top 2 online books (TOC + surrounding chapters)!
    LaunchedEffect(books, bookSources, presentedBookId) {
        if (presentedBookId != null) return@LaunchedEffect
        delay(450)
        val localCandidates = books
            .filter { (it.format == BookFormat.TXT || it.format == BookFormat.EPUB) && it.filePath != null }
            .sortedByDescending { if (it.isPinned) Long.MAX_VALUE else it.durChapterTime }
            .take(2)
        withContext(Dispatchers.Default) {
            for (candidate in localCandidates) {
                if (BookContentCache.get(candidate.id, candidate.tocRuleId) == null) {
                    runCatching { BookContentCache.loadAndCacheBlocking(candidate, candidate.tocRuleId) }
                }
            }
        }

        // Polite surrounding-chapter prewarm for the #1 most recent online shelf book (avoids IP rate limits!)
        if (bookSources.isNotEmpty()) {
            val onlineCandidate = books
                .filter { it.isOnlineBook }
                .sortedByDescending { if (it.isPinned) Long.MAX_VALUE else it.durChapterTime }
                .firstOrNull()
            if (onlineCandidate != null && presentedBookId == null) {
                val src = BookSourceEngine.findMatchingSource(
                    bookSources,
                    onlineCandidate.originSourceUrl,
                    onlineCandidate.originSourceName,
                )
                if (src != null) {
                    runCatching { BookSourceEngine.preloadSurroundingOnlineChapters(src, onlineCandidate) }
                }
            }
        }
    }

    LaunchedEffect(targetOpenBookId) {
        val speedScale = settings.bookAnimSpeedScale.coerceIn(0.5f, 2.0f)
        val speedSq = speedScale * speedScale
        if (targetOpenBookId != null) {
            val openingId = targetOpenBookId
            presentedBookId = openingId
            isOpeningAnim = true
            bookOpenAnim.snapTo(0f)
            // Kick off non-blocking WebDAV pull right away so synced progress arrives smoothly!
            if (settings.webDavAutoSyncProgress && settings.toWebDavConfig().isConfigured) {
                books.firstOrNull { it.id == openingId && it.sampleContent == null }?.let { b ->
                    triggerSingleBookWebDavSync(b, silent = true)
                }
            }
            // Yield 1 frame so Reader mounts cleanly at p=0f before slowed graceful HyperOS launch spring!
            withFrameNanos {}
            bookOpenAnim.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.93f,
                    stiffness = 48f * speedSq,
                    visibilityThreshold = 0.0005f,
                ),
            )
            isOpeningAnim = false
        } else if (presentedBookId != null) {
            val closingId = presentedBookId
            isOpeningAnim = false
            // Snapshot LIVE cover slot rect BEFORE closing! If reading moved this book to Slot #0,
            // it glides straight into Slot #0 instead of its stale pre-open position (ZERO flash!).
            if (closingId != null) {
                liveCoverRects[closingId]?.takeIf {
                    it.width > 1f && it.height > 1f && it.bottom > 0f
                }?.let { freshRect ->
                    launchCoverRect = freshRect
                }
            }
            // Slowed, unhurried HyperOS close curve scaled by user's bookAnimSpeedScale!
            bookOpenAnim.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = 0.93f,
                    stiffness = 62f * speedSq,
                    visibilityThreshold = 0.0005f,
                ),
            )
            presentedBookId = null

            // Active non-blocking WebDAV auto-sync on book exit (respecting autoSyncOnBookExit & autoSyncDirtyOnly!)
            if (settings.webDavAutoSyncProgress && settings.autoSyncOnBookExit && settings.toWebDavConfig().isConfigured) {
                val shouldSync = !settings.autoSyncDirtyOnly || (closingId != null && closingId in dirtySyncBookIds)
                if (shouldSync) {
                    books.firstOrNull { it.id == closingId && it.sampleContent == null }?.let { b ->
                        triggerSingleBookWebDavSync(b, silent = true)
                    }
                }
            }
        }
    }

    fun updateSettings(next: ReaderSettings) {
        settings = next
        savePersistedSettings(next)
    }

    fun updateBookFlags(bookId: String, transform: (BookUserFlags) -> BookUserFlags) {
        val updated = transform(bookFlags[bookId] ?: BookUserFlags())
        val nextFlags = bookFlags + (bookId to updated)
        bookFlags = nextFlags
        saveBookFlags(nextFlags)
        books = books.map { item ->
            if (item.id == bookId) {
                item.copy(isPinned = updated.isPinned, isFavorite = updated.isFavorite)
            } else {
                item
            }
        }
    }

    fun deleteBook(book: LocalBook) {
        book.filePath?.let { PlatformBridge.deleteLocalFile(it) }
        val nextDeleted = deletedIds + book.id
        deletedIds = nextDeleted
        saveDeletedIds(nextDeleted)
        if (book.isCloudPlaceholder) {
            val nextRestored = restoredAndroidBooks.filterNot { it.id == book.id }
            restoredAndroidBooks = nextRestored
            saveRestoredAndroidBooks(nextRestored)
        }
        if (book.isOnlineBook) {
            val nextOnline = persistedOnlineBooks.filterNot { it.id == book.id }
            persistedOnlineBooks = nextOnline
            savePersistedOnlineBooks(nextOnline)
        }
        books = books.filterNot { it.id == book.id }
        statusMessage = "已删除：${book.name}"
    }

    fun addOnlineBookToShelf(hit: OnlineSearchBook, openImmediately: Boolean) {
        val id = "online-${BookSourceEngine.cacheKeyFor(hit.sourceUrl, hit.bookUrl)}"
        if (id in deletedIds) {
            val nextDeleted = deletedIds - id
            deletedIds = nextDeleted
            saveDeletedIds(nextDeleted)
        }
        val hitKey = BookFilenameParser.normalizedTitleKey(hit.name)
        val matchedPlaceholder = pendingSearchBindBook ?: books.firstOrNull { b ->
            b.isCloudPlaceholder &&
                BookFilenameParser.normalizedTitleKey(b.name).let { pk ->
                    pk.isNotEmpty() && (pk == hitKey || hitKey.startsWith(pk) || pk.startsWith(hitKey))
                }
        }
        pendingSearchBindBook = null

        val existing = books.firstOrNull { it.id == id }
            ?: books.firstOrNull { b ->
                b.isOnlineBook &&
                    hitKey.isNotEmpty() &&
                    BookFilenameParser.normalizedTitleKey(b.name) == hitKey
            }
        val targetBook = if (existing != null) {
            if (existing.originSourceUrl != hit.sourceUrl || existing.onlineBookUrl != hit.bookUrl) {
                val updatedRecord = PersistedOnlineBook(
                    id = existing.id,
                    name = existing.name,
                    author = hit.author.ifBlank { existing.author },
                    originSourceUrl = hit.sourceUrl,
                    originSourceName = hit.sourceName,
                    onlineBookUrl = hit.bookUrl,
                    onlineTocUrl = hit.tocUrl,
                    coverUrl = hit.coverUrl?.takeIf { it.isNotBlank() } ?: existing.coverUrl,
                    coverTintHex = existing.coverTintHex,
                    durChapterIndex = existing.durChapterIndex,
                    durChapterPos = existing.durChapterPos,
                    durChapterTitle = existing.durChapterTitle,
                    totalChapters = existing.totalChapters,
                    durChapterTime = existing.durChapterTime,
                    readTimeMillis = existing.readTimeMillis,
                )
                val nextOnline = persistedOnlineBooks.filterNot { it.id == existing.id } + updatedRecord
                persistedOnlineBooks = nextOnline
                savePersistedOnlineBooks(nextOnline)
                val updatedBook = existing.copy(
                    author = updatedRecord.author,
                    originSourceUrl = hit.sourceUrl,
                    originSourceName = hit.sourceName,
                    onlineBookUrl = hit.bookUrl,
                    onlineTocUrl = hit.tocUrl,
                    coverUrl = updatedRecord.coverUrl,
                )
                books = books.map { if (it.id == existing.id) updatedBook else it }
                updatedBook
            } else {
                existing
            }
        } else {
            val tint = matchedPlaceholder?.coverTintHex ?: CoverPalettePool[books.size % CoverPalettePool.size]
            val record = PersistedOnlineBook(
                id = id,
                name = hit.name,
                author = hit.author.ifBlank { matchedPlaceholder?.author.orEmpty() },
                originSourceUrl = hit.sourceUrl,
                originSourceName = hit.sourceName,
                onlineBookUrl = hit.bookUrl,
                onlineTocUrl = hit.tocUrl,
                coverUrl = hit.coverUrl,
                coverTintHex = tint,
                durChapterIndex = matchedPlaceholder?.durChapterIndex ?: 0,
                durChapterPos = matchedPlaceholder?.durChapterPos ?: 0,
                durChapterTitle = matchedPlaceholder?.durChapterTitle?.takeIf { it.isNotBlank() } ?: hit.lastChapter,
                totalChapters = matchedPlaceholder?.totalChapters ?: 1,
                durChapterTime = matchedPlaceholder?.durChapterTime ?: 0L,
                readTimeMillis = matchedPlaceholder?.readTimeMillis ?: 0L,
            )
            val nextOnline = persistedOnlineBooks.filterNot { it.id == id } + record
            persistedOnlineBooks = nextOnline
            savePersistedOnlineBooks(nextOnline)

            if (matchedPlaceholder != null) {
                val nextRestored = restoredAndroidBooks.filterNot { it.id == matchedPlaceholder.id }
                restoredAndroidBooks = nextRestored
                saveRestoredAndroidBooks(nextRestored)
                val nextProgress = progressMap + (
                    id to LegadoBookProgress(
                        name = record.name,
                        author = record.author,
                        durChapterIndex = record.durChapterIndex,
                        durChapterPos = record.durChapterPos,
                        durChapterTime = record.durChapterTime,
                        durChapterTitle = record.durChapterTitle.ifBlank { null },
                    )
                    )
                progressMap = nextProgress
                savePersistedProgressMap(nextProgress)
                val nextFlags = bookFlags + (
                    id to BookUserFlags(
                        isPinned = matchedPlaceholder.isPinned,
                        isFavorite = matchedPlaceholder.isFavorite,
                        readTimeMillis = record.readTimeMillis,
                    )
                    )
                bookFlags = nextFlags
                saveBookFlags(nextFlags)
            }

            val created = hydrateBook(record.toLocalBook())
            books = listOf(created) + books.filterNot { matchedPlaceholder != null && it.id == matchedPlaceholder.id }
            created
        }
        statusMessage = if (matchedPlaceholder != null) {
            "已绑定在线书源并继承进度：${targetBook.name}"
        } else {
            "已加入书架：${targetBook.name}"
        }
        if (openImmediately) {
            selectedTab = 0
            launchCoverRect = liveCoverRects[targetBook.id] ?: matchedPlaceholder?.let { liveCoverRects[it.id] }
            targetOpenBookId = targetBook.id
        }
    }

    fun switchBookOnlineSource(book: LocalBook, hit: OnlineSearchBook) {
        val nextRecord = PersistedOnlineBook(
            id = book.id,
            name = book.name,
            author = hit.author.ifBlank { book.author },
            originSourceUrl = hit.sourceUrl,
            originSourceName = hit.sourceName,
            onlineBookUrl = hit.bookUrl,
            onlineTocUrl = hit.tocUrl,
            coverUrl = hit.coverUrl?.takeIf { it.isNotBlank() } ?: book.coverUrl,
            coverTintHex = book.coverTintHex,
            durChapterIndex = book.durChapterIndex,
            durChapterPos = book.durChapterPos,
            durChapterTitle = book.durChapterTitle,
            totalChapters = book.totalChapters,
            durChapterTime = book.durChapterTime,
            readTimeMillis = book.readTimeMillis,
        )
        val nextOnline = persistedOnlineBooks.filterNot { it.id == book.id } + nextRecord
        persistedOnlineBooks = nextOnline
        savePersistedOnlineBooks(nextOnline)

        books = books.map { item ->
            if (item.id == book.id) {
                item.copy(
                    author = nextRecord.author,
                    filePath = null,
                    originSourceUrl = hit.sourceUrl,
                    originSourceName = hit.sourceName,
                    onlineBookUrl = hit.bookUrl,
                    onlineTocUrl = hit.tocUrl,
                    coverUrl = nextRecord.coverUrl,
                    isCloudPlaceholder = false,
                )
            } else {
                item
            }
        }
        statusMessage = "已切换书源：${hit.sourceName}"
    }

    fun mergeImportedFiles(
        files: List<ImportedBookFile>,
        forceBindPlaceholder: LocalBook? = null,
    ): LocalBook? {
        if (files.isEmpty()) return null
        val existingPaths = books.mapNotNull { it.filePath }.toSet()
        val placeholdersToRemove = mutableSetOf<String>()
        var updatedProgress = progressMap
        var updatedFlags = bookFlags
        var lastAdded: LocalBook? = null

        val additions = files
            .filter { it.filePath !in existingPaths }
            .mapIndexed { idx, file ->
                val parsed = BookFilenameParser.parseFromFileName(file.fileName)
                val epubMeta = if (file.format == BookFormat.EPUB) {
                    PlatformBridge.readLocalFileBytes(file.filePath)?.let { bytes ->
                        runCatching { EpubParser.extractMetadataAndCover(bytes) }.getOrNull()
                    }
                } else {
                    null
                }
                val resolvedTitle = parsed.title.ifBlank { epubMeta?.title.orEmpty() }.ifBlank { file.fileName }
                val resolvedAuthor = parsed.author.ifBlank { epubMeta?.author.orEmpty() }
                val id = "local-${file.fileName}"
                if (id in deletedIds) {
                    deletedIds = deletedIds - id
                    saveDeletedIds(deletedIds)
                }
                val fileKey = BookFilenameParser.normalizedTitleKey(resolvedTitle)
                val matchedPlaceholder = forceBindPlaceholder ?: books.firstOrNull { b ->
                    b.isCloudPlaceholder &&
                        BookFilenameParser.normalizedTitleKey(b.name).let { pk ->
                            pk.isNotEmpty() && (pk == fileKey || fileKey.startsWith(pk) || pk.startsWith(fileKey))
                        }
                }
                if (matchedPlaceholder != null) {
                    placeholdersToRemove.add(matchedPlaceholder.id)
                }
                val rawBook = LocalBook(
                    id = id,
                    name = matchedPlaceholder?.name?.ifBlank { resolvedTitle } ?: resolvedTitle,
                    author = matchedPlaceholder?.author?.ifBlank { resolvedAuthor } ?: resolvedAuthor,
                    format = file.format,
                    filePath = file.filePath,
                    coverTintHex = matchedPlaceholder?.coverTintHex
                        ?: CoverPalettePool[(books.size + idx) % CoverPalettePool.size],
                    durChapterIndex = matchedPlaceholder?.durChapterIndex ?: 0,
                    durChapterPos = matchedPlaceholder?.durChapterPos ?: 0,
                    durChapterTitle = matchedPlaceholder?.durChapterTitle.orEmpty(),
                    totalChapters = matchedPlaceholder?.totalChapters ?: 1,
                    durChapterTime = matchedPlaceholder?.durChapterTime?.takeIf { it > 0L } ?: 0L,
                    readTimeMillis = matchedPlaceholder?.readTimeMillis ?: 0L,
                    isPinned = matchedPlaceholder?.isPinned ?: false,
                    isFavorite = matchedPlaceholder?.isFavorite ?: false,
                    syncedFromWebDav = matchedPlaceholder != null,
                )
                val hydrated = hydrateBook(rawBook)
                if (matchedPlaceholder != null) {
                    updatedProgress = updatedProgress + (
                        id to LegadoBookProgress(
                            name = hydrated.name,
                            author = hydrated.author,
                            durChapterIndex = hydrated.durChapterIndex,
                            durChapterPos = hydrated.durChapterPos,
                            durChapterTime = hydrated.durChapterTime,
                            durChapterTitle = hydrated.durChapterTitle.ifBlank { null },
                        )
                        )
                    updatedFlags = updatedFlags + (
                        id to BookUserFlags(
                            isPinned = hydrated.isPinned,
                            isFavorite = hydrated.isFavorite,
                            readTimeMillis = hydrated.readTimeMillis,
                        )
                        )
                }
                lastAdded = hydrated
                hydrated
            }

        if (placeholdersToRemove.isNotEmpty()) {
            val nextRestored = restoredAndroidBooks.filterNot { it.id in placeholdersToRemove }
            restoredAndroidBooks = nextRestored
            saveRestoredAndroidBooks(nextRestored)
            progressMap = updatedProgress
            savePersistedProgressMap(updatedProgress)
            bookFlags = updatedFlags
            saveBookFlags(updatedFlags)
        }

        if (additions.isNotEmpty()) {
            books = additions + books.filterNot { it.id in placeholdersToRemove }
        }
        return lastAdded
    }

    LaunchedEffect(Unit) {
        mergeImportedFiles(PlatformBridge.scanSandboxBooks())
    }

    DisposableEffect(Unit) {
        PlatformBridge.setOpenInListener { imported ->
            mergeImportedFiles(listOf(imported))
            statusMessage = "已通过系统分享导入：${imported.fileName}"
        }
        onDispose {
            PlatformBridge.setOpenInListener(null)
        }
    }

    val glassAppearance = remember(
        settings.glassHighlightAngleDeg,
        settings.glassHighlightWidthDp,
        settings.glassOpacity,
        settings.glassBlurRadiusDp,
    ) {
        GlassAppearanceConfig(
            highlightAngleDeg = settings.glassHighlightAngleDeg,
            highlightWidthDp = settings.glassHighlightWidthDp,
            opacity = settings.glassOpacity,
            blurRadiusDp = settings.glassBlurRadiusDp,
        )
    }

    MiuixReaderTheme(settings = settings) {
        CompositionLocalProvider(LocalGlassAppearance provides glassAppearance) {
            val isAppDark = MiuixTheme.colorScheme.background.red < 0.3f
            LaunchedEffect(targetOpenBookId, isAppDark) {
                if (targetOpenBookId == null) {
                    PlatformBridge.updateStatusBarStyle(darkIcons = !isAppDark)
                }
            }

            Scaffold(modifier = Modifier.fillMaxSize()) { _ ->
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MiuixTheme.colorScheme.background),
                ) {
                    val isLandscape16x9 = maxWidth > maxHeight
                    val density = LocalDensity.current
                    val rootWidthPx = with(density) { maxWidth.toPx() }
                    val rootHeightPx = with(density) { maxHeight.toPx() }
                    val presentedBook = books.firstOrNull { it.id == presentedBookId }

                    val navItems = remember {
                        listOf(
                            CapsuleNavItem("书架", MiuixReaderIcons.Bookshelf),
                            CapsuleNavItem("发现", MiuixReaderIcons.Search),
                            CapsuleNavItem("统计", MiuixReaderIcons.Stats),
                            CapsuleNavItem("设置", MiuixReaderIcons.Settings),
                        )
                    }
                    val bottomBarBackdrop = rememberLayerBackdrop()

                    // Layer 1: Home (Bookshelf / Stats / Settings) — HyperOS smooth scale recede (1.0 -> 0.91)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val p = bookOpenAnim.value.coerceIn(0f, 1f)
                                if (p > 0.001f && p < 0.998f) {
                                    val bgCurve = if (targetOpenBookId == null) {
                                        1f - HyperOsMotion.HyperOsClosePos.transform(1f - p)
                                    } else {
                                        HyperOsMotion.EaseOutQuint.transform(p)
                                    }
                                    val bgScale = lerp(1.0f, 0.91f, bgCurve)
                                    scaleX = bgScale
                                    scaleY = bgScale
                                    alpha = 1f
                                } else if (p >= 0.998f) {
                                    // Keep scale at exact 1f while hidden so Bookshelf layout reports unscaled cover rects!
                                    scaleX = 1f
                                    scaleY = 1f
                                    alpha = 0f
                                } else {
                                    scaleX = 1f
                                    scaleY = 1f
                                    alpha = 1f
                                }
                            },
                    ) {
                        val tabContent: @Composable (Modifier) -> Unit = { contentMod ->
                            AnimatedContent(
                                targetState = selectedTab,
                                transitionSpec = {
                                    val dir = if (targetState > initialState) 1 else -1
                                    (fadeIn(tween(240, easing = HyperOsMotion.EaseOutQuint)) +
                                        slideInHorizontally(tween(280, easing = HyperOsMotion.EaseOutQuint)) { dir * it / 8 })
                                        .togetherWith(
                                            fadeOut(tween(150)) +
                                                slideOutHorizontally(tween(200)) { -dir * it / 12 },
                                        )
                                },
                                label = "mainTabTransition",
                                modifier = contentMod,
                            ) { tab ->
                                when (tab) {
                                    0 -> BookshelfScreen(
                                        books = books,
                                        bookSources = bookSources,
                                        isLandscape16x9 = isLandscape16x9,
                                        gridLayout = settings.gridLayout,
                                        sortMode = settings.bookshelfSortMode,
                                        blurEnabled = settings.enableSoftGlowBlur,
                                        statusMessage = statusMessage,
                                        sharedBackdrop = null,
                                        hiddenBookId = presentedBookId,
                                        onBookCoverRectChanged = { id, rect ->
                                            val p = bookOpenAnim.value
                                            // Record ONLY unscaled resting cover rects (p≈0 or p≈1)!
                                            if (p <= 0.002f || p >= 0.996f) {
                                                liveCoverRects[id] = rect
                                            }
                                        },
                                        onToggleLayout = {
                                            updateSettings(settings.copy(gridLayout = !settings.gridLayout))
                                        },
                                        onChangeSortMode = { mode ->
                                            updateSettings(settings.copy(bookshelfSortMode = mode))
                                        },
                                        onImportBook = {
                                            PlatformBridge.pickLocalBook { imported ->
                                                if (imported != null) {
                                                    mergeImportedFiles(listOf(imported))
                                                    statusMessage = "已导入：${imported.fileName}"
                                                }
                                            }
                                        },
                                        onOpenBook = { book, coverRect ->
                                            // Prevent click-through onto Bookshelf while another book is opening/loading!
                                            if (targetOpenBookId != null || presentedBookId != null) return@BookshelfScreen
                                            statusMessage = null
                                            if (book.isCloudPlaceholder) {
                                                cloudBindStatus = null
                                                cloudBindBusy = false
                                                pendingCloudBook = book
                                            } else {
                                                launchCoverRect = coverRect ?: liveCoverRects[book.id]
                                                targetOpenBookId = book.id
                                            }
                                        },
                                        onTogglePin = { book ->
                                            updateBookFlags(book.id) { it.copy(isPinned = !it.isPinned) }
                                            statusMessage = if (book.isPinned) "已取消置顶：${book.name}" else "已置顶：${book.name}"
                                        },
                                        onToggleFavorite = { book ->
                                            updateBookFlags(book.id) { it.copy(isFavorite = !it.isFavorite) }
                                            statusMessage = if (book.isFavorite) "已取消收藏：${book.name}" else "已加入收藏：${book.name}"
                                        },
                                        onSyncBookWebDav = { book ->
                                            triggerSingleBookWebDavSync(book, silent = false)
                                        },
                                        onUploadBookWebDav = { book ->
                                            val cfg = settings.toWebDavConfig()
                                            if (!cfg.isConfigured) {
                                                statusMessage = "请先在「设置 -> 同步与备份」配置 WebDAV"
                                            } else {
                                                appScope.launch {
                                                    statusMessage = "正在上传《${book.name}》至云端 books/…"
                                                    val res = WebDavSyncEngine.uploadLocalBook(cfg, book)
                                                    statusMessage = res.fold(
                                                        onSuccess = { it },
                                                        onFailure = { it.message ?: "上传失败" },
                                                    )
                                                }
                                            }
                                        },
                                        onPickCustomCover = { book ->
                                            PlatformBridge.pickCoverImage { bytes ->
                                                if (bytes != null) {
                                                    val decoded = BookCoverCache.setCustomCoverBytes(book.id, bytes)
                                                    statusMessage = if (decoded != null) {
                                                        "已更新自定义封面：${book.name}"
                                                    } else {
                                                        "所选图片无法解码，请换一张图片重试"
                                                    }
                                                }
                                            }
                                        },
                                        onUseSourceCover = { book ->
                                            appScope.launch {
                                                statusMessage = "正在获取书源封面：${book.name}…"
                                                BookCoverCache.clearCustomCover(book.id)
                                                var targetCoverUrl = BookCoverCache.normalizeCoverUrl(book.coverUrl)
                                                if (targetCoverUrl == null && book.isOnlineBook) {
                                                    val src = BookSourceEngine.findMatchingSource(
                                                        bookSources,
                                                        book.originSourceUrl,
                                                        book.originSourceName,
                                                    )
                                                    if (src != null && !book.onlineBookUrl.isNullOrBlank()) {
                                                        val info = BookSourceEngine.fetchBookInfo(
                                                            src,
                                                            OnlineSearchBook(
                                                                sourceUrl = src.bookSourceUrl,
                                                                sourceName = src.bookSourceName,
                                                                name = book.name,
                                                                author = book.author,
                                                                bookUrl = book.onlineBookUrl,
                                                                tocUrl = book.onlineTocUrl,
                                                            ),
                                                        ).getOrNull()
                                                        targetCoverUrl = BookCoverCache.normalizeCoverUrl(info?.coverUrl)
                                                    }
                                                }
                                                if (targetCoverUrl == null) {
                                                    statusMessage = "当前书源未提供封面地址，可尝试「搜索在线封面」或从相册自选"
                                                } else {
                                                    val bytes = BookCoverCache.downloadRemoteCoverBytes(
                                                        url = targetCoverUrl,
                                                        referer = book.originSourceUrl,
                                                    )
                                                    val decoded = if (bytes != null) {
                                                        BookCoverCache.setCustomCoverBytes(book.id, bytes)
                                                    } else {
                                                        BookCoverCache.loadRemoteCover(
                                                            url = targetCoverUrl,
                                                            referer = book.originSourceUrl,
                                                            forceRetry = true,
                                                        )
                                                    }
                                                    if (decoded != null) {
                                                        books = books.map { b ->
                                                            if (b.id == book.id) b.copy(coverUrl = targetCoverUrl) else b
                                                        }
                                                        persistedOnlineBooks = persistedOnlineBooks.map { r ->
                                                            if (r.id == book.id) r.copy(coverUrl = targetCoverUrl) else r
                                                        }
                                                        savePersistedOnlineBooks(persistedOnlineBooks)
                                                        BookCoverCache.invalidateBook(book.id)
                                                        statusMessage = "已应用书源封面：${book.name}"
                                                    } else {
                                                        statusMessage = "书源封面图片下载失败，可尝试「搜索在线封面」"
                                                    }
                                                }
                                            }
                                        },
                                        onApplyOnlineCover = { book, rawCoverUrl, sourceUrl ->
                                            appScope.launch {
                                                statusMessage = "正在应用在线封面：${book.name}…"
                                                val normalized = BookCoverCache.normalizeCoverUrl(rawCoverUrl)
                                                val bytes = normalized?.let {
                                                    BookCoverCache.downloadRemoteCoverBytes(it, referer = sourceUrl)
                                                }
                                                val decoded = bytes?.let { BookCoverCache.setCustomCoverBytes(book.id, it) }
                                                if (decoded != null) {
                                                    books = books.map { b ->
                                                        if (b.id == book.id) b.copy(coverUrl = normalized) else b
                                                    }
                                                    if (book.isOnlineBook) {
                                                        persistedOnlineBooks = persistedOnlineBooks.map { r ->
                                                            if (r.id == book.id) r.copy(coverUrl = normalized) else r
                                                        }
                                                        savePersistedOnlineBooks(persistedOnlineBooks)
                                                    }
                                                    statusMessage = "已替换在线封面：${book.name}"
                                                } else {
                                                    statusMessage = "该封面下载失败，请换一张封面重试"
                                                }
                                            }
                                        },
                                        onResetCover = { book ->
                                            BookCoverCache.clearCustomCover(book.id)
                                            if (!book.coverUrl.isNullOrBlank()) {
                                                books = books.map { b -> if (b.id == book.id) b.copy(coverUrl = null) else b }
                                                persistedOnlineBooks = persistedOnlineBooks.map { r ->
                                                    if (r.id == book.id) r.copy(coverUrl = null) else r
                                                }
                                                savePersistedOnlineBooks(persistedOnlineBooks)
                                            }
                                            BookCoverCache.invalidateBook(book.id)
                                            statusMessage = "已恢复默认精装封面：${book.name}"
                                        },
                                        onDeleteBook = { book ->
                                            deleteBook(book)
                                        },
                                    )

                                    1 -> DiscoverScreen(
                                        sources = bookSources,
                                        shelfBooks = books,
                                        settings = settings,
                                        isLandscape16x9 = isLandscape16x9,
                                        sharedBackdrop = null,
                                        autoSearchKeyword = discoverAutoSearchKeyword,
                                        autoSearchToken = discoverAutoSearchToken,
                                        bindingCloudBookName = pendingSearchBindBook?.name,
                                        onClearBindMode = { pendingSearchBindBook = null },
                                        onNavigateToSourceSettings = {
                                            showBookSourceManagerPage = true
                                        },
                                        onAddOnlineBookToShelf = { hit, openNow ->
                                            addOnlineBookToShelf(hit, openImmediately = openNow)
                                        },
                                        onRemoveBookFromShelf = { book ->
                                            deleteBook(book)
                                        },
                                    )

                                    2 -> StatsScreen(
                                        books = books,
                                        dailyReadMinutes = dailyReadMinutes,
                                        blurEnabled = settings.enableSoftGlowBlur,
                                        isLandscape16x9 = isLandscape16x9,
                                        sharedBackdrop = null,
                                    )

                                    else -> SettingsScreen(
                                        settings = settings,
                                        books = books,
                                        dirtyBookIds = dirtySyncBookIds,
                                        sources = bookSources,
                                        isLandscape16x9 = isLandscape16x9,
                                        sharedBackdrop = null,
                                        webDavStatusSummary = webDavStatusSummary,
                                        isWebDavSyncing = isWebDavSyncing,
                                        onUpdateSettings = { updateSettings(it) },
                                        onSyncWebDavBooks = { selectedIds ->
                                            triggerSelectiveWebDavSync(selectedIds = selectedIds, silent = false)
                                        },
                                        onOpenBookSourceManager = {
                                            showBookSourceManagerPage = true
                                        },
                                        ttsSummary = run {
                                            val active = MultiTtsEngine.resolveSpeaker(
                                                ttsConfig.narratorSpeakerId,
                                                importedTtsSpeakers,
                                                systemTtsSpeakers,
                                            )
                                            if (importedTtsSpeakers.isEmpty()) {
                                                "旁白：${active.name} · 支持导入 MultiTTS 配置"
                                            } else {
                                                "已导入 ${importedTtsSpeakers.size} 个音色 · 当前：${active.name}"
                                            }
                                        },
                                        onOpenTtsManager = {
                                            systemTtsSpeakers = MultiTtsEngine.loadSystemSpeakers()
                                            showTtsManagerPage = true
                                        },
                                        onAndroidBackupRestored = { payload, includeOnline ->
                                            applyAndroidBackup(payload, includeOnlineBooks = includeOnline)
                                        },
                                        onNavigateToBookshelf = {
                                            selectedTab = 0
                                        },
                                        onRemoteBookDownloaded = { imported ->
                                            mergeImportedFiles(listOf(imported))
                                            statusMessage = "已从 WebDAV 下载：${imported.fileName}"
                                        },
                                        onRescanSandbox = {
                                            val scanned = PlatformBridge.scanSandboxBooks()
                                            mergeImportedFiles(scanned)
                                            statusMessage = "扫描完成，共发现 ${scanned.size} 个本地文件"
                                            selectedTab = 0
                                        },
                                    )
                                }
                            }
                        }

                        // Item 6: Nonlinear HyperOS push/pop transition between Main Tabs and full-screen BookSource Manager
                        AnimatedContent(
                            targetState = showBookSourceManagerPage,
                            transitionSpec = {
                                if (targetState) {
                                    (slideInHorizontally(tween(320, easing = HyperOsMotion.EaseOutQuint)) { it } +
                                        fadeIn(tween(240, easing = HyperOsMotion.EaseOutQuint)))
                                        .togetherWith(
                                            slideOutHorizontally(tween(280, easing = HyperOsMotion.EaseOutQuint)) { -it / 5 } +
                                                scaleOut(tween(280, easing = HyperOsMotion.EaseOutQuint), targetScale = 0.94f) +
                                                fadeOut(tween(220)),
                                        )
                                } else {
                                    (slideInHorizontally(tween(300, easing = HyperOsMotion.EaseOutQuint)) { -it / 5 } +
                                        scaleIn(tween(300, easing = HyperOsMotion.EaseOutQuint), initialScale = 0.94f) +
                                        fadeIn(tween(240, easing = HyperOsMotion.EaseOutQuint)))
                                        .togetherWith(
                                            slideOutHorizontally(tween(280, easing = HyperOsMotion.EaseOutQuint)) { it } +
                                                fadeOut(tween(200)),
                                        )
                                }
                            },
                            label = "bookSourceManagerPageTransition",
                            modifier = Modifier.fillMaxSize(),
                        ) { inSourceManager ->
                            if (inSourceManager) {
                                BookSourceManagerScreen(
                                    sources = bookSources,
                                    settings = settings,
                                    isLandscape16x9 = isLandscape16x9,
                                    onImportSources = { incoming, originLabel ->
                                        val merged = BookSourceEngine.mergeSources(bookSources, incoming)
                                        bookSources = merged
                                        BookSourceEngine.saveSources(merged)
                                        statusMessage = "已从 $originLabel 导入 ${incoming.size} 个书源"
                                    },
                                    onUpdateSources = { next ->
                                        bookSources = next
                                        BookSourceEngine.saveSources(next)
                                    },
                                    onBack = { showBookSourceManagerPage = false },
                                )
                            } else if (isLandscape16x9) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .windowInsetsPadding(WindowInsets.safeDrawing),
                                ) {
                                    HyperOsGlassSideRail(
                                        items = navItems,
                                        selectedIndex = selectedTab,
                                        backdrop = bottomBarBackdrop,
                                        blurEnabled = settings.enableSoftGlowBlur,
                                        onSelect = { selectedTab = it },
                                    )
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .layerBackdrop(bottomBarBackdrop)
                                            .background(MiuixTheme.colorScheme.background),
                                    ) {
                                        tabContent(Modifier.fillMaxSize())
                                    }
                                }
                            } else {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    // Direct sibling backdrop locks bottom-bar blur 1:1 with live scrolling content
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .layerBackdrop(bottomBarBackdrop)
                                            .background(MiuixTheme.colorScheme.background),
                                    ) {
                                        tabContent(Modifier.fillMaxSize())
                                    }
                                    MiuixFloatingCapsuleBottomBar(
                                        items = navItems,
                                        selectedIndex = selectedTab,
                                        backdrop = bottomBarBackdrop,
                                        blurEnabled = settings.enableSoftGlowBlur,
                                        onSelect = { selectedTab = it },
                                        modifier = Modifier.align(Alignment.BottomCenter),
                                    )
                                }
                            }
                        }
                    }

                    // Layer 2 & 3: HyperOS 3 Downsampled Backdrop Blur Scrim + Smooth Non-Ghosting Book Mask
                    if (presentedBook != null) {
                        val clipPathObj = remember { Path() }
                        val fallbackW = rootWidthPx * 0.28f
                        val fallbackH = fallbackW / 0.69f
                        val startRect = launchCoverRect ?: Rect(
                            left = (rootWidthPx - fallbackW) / 2f,
                            top = (rootHeightPx - fallbackH) / 2f,
                            right = (rootWidthPx + fallbackW) / 2f,
                            bottom = (rootHeightPx + fallbackH) / 2f,
                        )
                        val isClosing = targetOpenBookId == null
                        val showTransitionBackdrop by remember {
                            derivedStateOf { bookOpenAnim.value in 0.005f..0.995f }
                        }
                        val showCoverOverlay by remember {
                            derivedStateOf { bookOpenAnim.value < 0.84f }
                        }

                        // Full-screen touch barrier prevents taps during opening/loading from leaking to Bookshelf!
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(presentedBook.id) {
                                    awaitPointerEventScope {
                                        while (true) {
                                            awaitPointerEvent().changes.forEach { it.consume() }
                                        }
                                    }
                                },
                        )

                        // HyperOS 3 1/8x Downsampled Pyramid Background Blur (64x fewer pixels than full-res BlurEffect!)
                        if (showTransitionBackdrop) {
                            val scrimColors = BlurDefaults.blurColors(
                                blendColors = listOf(BlendColorEntry(Color.Black.copy(alpha = 0.28f))),
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        alpha = bookOpenAnim.value.coerceIn(0f, 1f)
                                    }
                                    .then(
                                        if (settings.enableSoftGlowBlur) {
                                            Modifier.textureBlur(
                                                backdrop = bottomBarBackdrop,
                                                shape = RectangleShape,
                                                blurRadius = 24f,
                                                colors = scrimColors,
                                            )
                                        } else {
                                            Modifier.background(Color.Black.copy(alpha = 0.34f))
                                        },
                                    ),
                            )
                        }

                        // Reader with Clean Flat HyperOS 3 Nonlinear Mask (3D tilt removed per Item 3!)
                        val paperBg = settings.palette.background
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .drawWithContent {
                                    val rawP = bookOpenAnim.value
                                    val clampedP = rawP.coerceIn(0f, 1f)
                                    if (clampedP >= 0.998f && !isClosing) {
                                        drawContent()
                                        return@drawWithContent
                                    }

                                    val frame = computeHyperOsCardFrame(
                                        rawP = rawP,
                                        isClosing = isClosing,
                                        startRect = startRect,
                                        screenW = size.width,
                                        screenH = size.height,
                                        densityPx = this.density,
                                    )

                                    clipPathObj.rewind()
                                    clipPathObj.addRoundRect(
                                        RoundRect(
                                            left = frame.left,
                                            top = frame.top,
                                            right = frame.left + frame.width,
                                            bottom = frame.top + frame.height,
                                            cornerRadius = CornerRadius(frame.cornerPx, frame.cornerPx),
                                        ),
                                    )

                                    clipPath(clipPathObj) {
                                        // Solid paper foundation prevents any background bleed during crossfade
                                        drawRect(color = paperBg)
                                        // During close, skip drawing scaled miniature text once cover is 100% solid (Frames 223-227)!
                                        if (!isClosing || clampedP > 0.26f) {
                                            val sx = (frame.width / size.width.coerceAtLeast(1f)).coerceAtLeast(0.05f)
                                            val sy = (frame.height / size.height.coerceAtLeast(1f)).coerceAtLeast(0.05f)
                                            withTransform({
                                                translate(left = frame.left, top = frame.top)
                                                scale(scaleX = sx, scaleY = sy, pivot = Offset.Zero)
                                            }) {
                                                this@drawWithContent.drawContent()
                                            }
                                        }
                                    }
                                },
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        val p = bookOpenAnim.value.coerceIn(0f, 1f)
                                        alpha = if (isClosing) {
                                            // Frame 220..223: crisp while card is large, fades cleanly out over p=0.56..0.28!
                                            ((p - 0.28f) / 0.28f).coerceIn(0f, 1f)
                                        } else {
                                            // Unhurried graceful emergence matching 2x slower open curve
                                            ((p - 0.12f) / 0.34f).coerceIn(0f, 1f)
                                        }
                                    },
                            ) {
                                if (presentedBook.format == BookFormat.PDF && presentedBook.filePath != null) {
                                    PdfReaderScreen(
                                        book = presentedBook,
                                        settings = settings,
                                        isLandscape16x9 = isLandscape16x9,
                                        deferLoading = isOpeningAnim,
                                        isClosing = isClosing,
                                        onProgressChanged = { pageIdx, totalPages, pageLabel ->
                                            val now = PlatformBridge.currentTimeMillis()
                                            dirtySyncBookIds = dirtySyncBookIds + presentedBook.id
                                            val updatedProgress = LegadoBookProgress(
                                                name = presentedBook.name,
                                                author = presentedBook.author,
                                                durChapterIndex = pageIdx,
                                                durChapterPos = 0,
                                                durChapterTime = now,
                                                durChapterTitle = pageLabel,
                                            )
                                            val nextMap = progressMap + (presentedBook.id to updatedProgress)
                                            progressMap = nextMap
                                            savePersistedProgressMap(nextMap)

                                            books = books.map { item ->
                                                if (item.id == presentedBook.id) {
                                                    item.copy(
                                                        durChapterIndex = pageIdx,
                                                        durChapterPos = 0,
                                                        durChapterTitle = pageLabel,
                                                        totalChapters = totalPages,
                                                        durChapterTime = now,
                                                    )
                                                } else {
                                                    item
                                                }
                                            }
                                        },
                                        onBack = { targetOpenBookId = null },
                                    )
                                } else {
                                    val bookAnchor = syncAnchors[presentedBook.id]
                                    TxtReaderScreen(
                                        book = presentedBook,
                                        settings = settings,
                                        isLandscape16x9 = isLandscape16x9,
                                        deferLoading = isOpeningAnim,
                                        onlineBookSource = BookSourceEngine.findMatchingSource(
                                            bookSources,
                                            presentedBook.originSourceUrl,
                                            presentedBook.originSourceName,
                                        ),
                                        allBookSources = bookSources,
                                        androidIndexOffset = bookAnchor?.indexOffset ?: 0,
                                        pendingSyncAnchorRemoteIndex = bookAnchor?.takeIf { !it.calibrated }?.remoteChapterIndex,
                                        pendingSyncAnchorRemoteTitle = bookAnchor?.takeIf { !it.calibrated }?.remoteChapterTitle,
                                        onSyncAnchorCalibrated = { remoteIdx, resolvedLocalIdx, matchedTitle ->
                                            recordCalibratedOffset(
                                                bookId = presentedBook.id,
                                                offset = remoteIdx - resolvedLocalIdx,
                                                remoteIdx = remoteIdx,
                                                remoteTitle = matchedTitle,
                                            )
                                        },
                                        ttsConfig = ttsConfig,
                                        importedTtsSpeakers = importedTtsSpeakers,
                                        systemTtsSpeakers = systemTtsSpeakers,
                                        ttsReplaceRules = ttsReplaceRules,
                                        onUpdateTtsConfig = { nextTts ->
                                            ttsConfig = nextTts
                                            MultiTtsEngine.saveConfig(nextTts)
                                        },
                                        onOpenTtsManager = {
                                            systemTtsSpeakers = MultiTtsEngine.loadSystemSpeakers()
                                            showTtsManagerPage = true
                                        },
                                        onSwitchOnlineSource = { hit ->
                                            val oldOffset = syncAnchors[presentedBook.id]?.indexOffset ?: 0
                                            val wireIdx = (presentedBook.durChapterIndex + oldOffset).coerceAtLeast(0)
                                            if (presentedBook.durChapterTitle.isNotBlank()) {
                                                updateSyncAnchor(
                                                    presentedBook.id,
                                                    BookSyncAnchor(
                                                        remoteChapterIndex = wireIdx,
                                                        remoteChapterTitle = presentedBook.durChapterTitle,
                                                        indexOffset = 0,
                                                        calibrated = false,
                                                    ),
                                                )
                                            }
                                            switchBookOnlineSource(presentedBook, hit)
                                        },
                                        onUpdateSettings = { updateSettings(it) },
                                        onProgressChanged = { chIdx, charOffset, chTitle, total, userMoved ->
                                            val latestBook = books.firstOrNull { it.id == presentedBook.id } ?: presentedBook
                                            if (userMoved) {
                                                dirtySyncBookIds = dirtySyncBookIds + presentedBook.id
                                                val now = PlatformBridge.currentTimeMillis()
                                                val updatedProgress = LegadoBookProgress(
                                                    name = latestBook.name,
                                                    author = latestBook.author,
                                                    durChapterIndex = chIdx,
                                                    durChapterPos = charOffset,
                                                    durChapterTime = now,
                                                    durChapterTitle = chTitle,
                                                )
                                                val nextMap = progressMap + (presentedBook.id to updatedProgress)
                                                progressMap = nextMap
                                                savePersistedProgressMap(nextMap)

                                                books = books.map { item ->
                                                    if (item.id == presentedBook.id) {
                                                        item.copy(
                                                            durChapterIndex = chIdx,
                                                            durChapterPos = charOffset,
                                                            durChapterTitle = chTitle,
                                                            totalChapters = total,
                                                            durChapterTime = now,
                                                            syncedFromWebDav = false,
                                                        )
                                                    } else {
                                                        item
                                                    }
                                                }
                                            } else {
                                                // Initial mount: update totalChapters & resolved title/index WITHOUT
                                                // bumping durChapterTime so unread books never block WebDAV cloud pulls!
                                                books = books.map { item ->
                                                    if (item.id == presentedBook.id) {
                                                        item.copy(
                                                            durChapterIndex = chIdx,
                                                            durChapterTitle = chTitle.ifBlank { item.durChapterTitle },
                                                            totalChapters = total,
                                                        )
                                                    } else {
                                                        item
                                                    }
                                                }
                                            }
                                        },
                                        onBack = { targetOpenBookId = null },
                                    )
                                }
                            }
                        }

                        // Solid Matte Flying Book Cover: pixel-locked flat glide matching Reader Mask frame!
                        if (showCoverOverlay) {
                            val startW = startRect.width.coerceAtLeast(48f)
                            val startH = startRect.height.coerceAtLeast(64f)
                            val startWidthDp = with(density) { startW.toDp() }
                            val startHeightDp = with(density) { startH.toDp() }
                            FlyingBookCoverCard(
                                book = presentedBook,
                                modifier = Modifier
                                    .size(width = startWidthDp, height = startHeightDp)
                                    .graphicsLayer {
                                        val rawP = bookOpenAnim.value
                                        val clampedP = rawP.coerceIn(0f, 1f)
                                        val frame = computeHyperOsCardFrame(
                                            rawP = rawP,
                                            isClosing = isClosing,
                                            startRect = startRect,
                                            screenW = rootWidthPx,
                                            screenH = rootHeightPx,
                                            densityPx = this.density,
                                        )
                                        transformOrigin = TransformOrigin(0f, 0f)
                                        translationX = frame.left
                                        translationY = frame.top
                                        scaleX = frame.width / startW
                                        scaleY = frame.height / startH
                                        alpha = if (isClosing) {
                                            // Frame 221..223: fades IN smoothly over p=0.54..0.28, 100% SOLID for final glide!
                                            ((0.54f - clampedP) / 0.26f).coerceIn(0f, 1f)
                                        } else {
                                            // Unhurried smooth fade-out matching 2x slower open curve
                                            ((0.38f - clampedP) / 0.38f).coerceIn(0f, 1f)
                                        }
                                    },
                            )
                        }
                    }

                    // Interactive Bind Sheet when tapping a restored Android Backup cloud book on Bookshelf
                    val activeCloudBook = pendingCloudBook
                    OverlayBottomSheet(
                        show = activeCloudBook != null,
                        title = activeCloudBook?.name ?: "云端备份书籍",
                        insideMargin = DpSize(16.dp, 0.dp),
                        defaultWindowInsetsPadding = false,
                        onDismissRequest = {
                            if (!cloudBindBusy) pendingCloudBook = null
                        },
                    ) {
                        if (activeCloudBook != null) {
                            val pct = (activeCloudBook.progressPercent * 100).toInt()
                            Column(
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 32.dp),
                            ) {
                                Text(
                                    text = buildString {
                                        if (activeCloudBook.author.isNotBlank()) append("作者：${activeCloudBook.author} · ")
                                        append(activeCloudBook.durChapterTitle.ifBlank { "第 ${activeCloudBook.durChapterIndex + 1} 章" })
                                        if (pct > 0) append(" ($pct%)")
                                    },
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MiuixTheme.colorScheme.primary,
                                )
                                Text(
                                    text = "该书籍为安卓本地备份占位（无本地原文件）。你可以直接用已导入的书源搜索源网站在线续读，或从「文件」导入 TXT/EPUB，均会自动保留你的安卓进度。",
                                    fontSize = 12.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                                if (!cloudBindStatus.isNullOrBlank()) {
                                    Text(
                                        text = cloudBindStatus!!,
                                        fontSize = 12.sp,
                                        color = MiuixTheme.colorScheme.onSurface,
                                    )
                                }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(0xFF10B981))
                                        .hyperOsPressScale(hapticOnTap = true) {
                                            if (cloudBindBusy) return@hyperOsPressScale
                                            pendingSearchBindBook = activeCloudBook
                                            discoverAutoSearchKeyword = activeCloudBook.name
                                            discoverAutoSearchToken++
                                            pendingCloudBook = null
                                            selectedTab = 1
                                        }
                                        .padding(vertical = 13.dp),
                                ) {
                                    Text(
                                        text = "用书源搜原网站在线读（继承进度）",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White,
                                    )
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(MiuixTheme.colorScheme.surfaceContainer)
                                            .hyperOsPressScale(hapticOnTap = true) {
                                                if (cloudBindBusy) return@hyperOsPressScale
                                                val cfg = settings.toWebDavConfig()
                                                if (!cfg.isConfigured) {
                                                    cloudBindStatus = "请先在「设置 -> WebDAV」配置账号密码"
                                                    return@hyperOsPressScale
                                                }
                                                cloudBindBusy = true
                                                cloudBindStatus = "正在检索 WebDAV books/ 目录…"
                                                appScope.launch {
                                                    val listRes = WebDavSyncEngine.listRemoteBooks(cfg)
                                                    val targetKey = BookFilenameParser.normalizedTitleKey(activeCloudBook.name)
                                                    val remoteMatch = listRes.getOrNull()?.firstOrNull { r ->
                                                        val rk = BookFilenameParser.normalizedTitleKey(r.fileName)
                                                        rk.isNotEmpty() && (rk == targetKey || rk.startsWith(targetKey) || targetKey.startsWith(rk))
                                                    }
                                                    if (remoteMatch == null) {
                                                        cloudBindBusy = false
                                                        cloudBindStatus = "云端 books/ 暂未找到匹配原文件，请点击右侧从本机「文件」导入"
                                                    } else {
                                                        cloudBindStatus = "找到云端原文件 ${remoteMatch.fileName}，正在下载…"
                                                        val dl = WebDavSyncEngine.downloadRemoteBook(cfg, remoteMatch)
                                                        cloudBindBusy = false
                                                        dl.fold(
                                                            onSuccess = { imported ->
                                                                val bound = mergeImportedFiles(listOf(imported), forceBindPlaceholder = activeCloudBook)
                                                                pendingCloudBook = null
                                                                if (bound != null) {
                                                                    statusMessage = "已下载并续接进度：${bound.name}"
                                                                    launchCoverRect = liveCoverRects[activeCloudBook.id]
                                                                    targetOpenBookId = bound.id
                                                                }
                                                            },
                                                            onFailure = { err ->
                                                                cloudBindStatus = err.message ?: "下载失败"
                                                            },
                                                        )
                                                    }
                                                }
                                            }
                                            .padding(vertical = 13.dp),
                                    ) {
                                        Text(
                                            text = if (cloudBindBusy) "检索中…" else "检查云端 books/",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = MiuixTheme.colorScheme.onSurface,
                                        )
                                    }

                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .weight(1.25f)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(MiuixTheme.colorScheme.primary)
                                            .hyperOsPressScale(hapticOnTap = true) {
                                                if (cloudBindBusy) return@hyperOsPressScale
                                                val placeholder = activeCloudBook
                                                PlatformBridge.pickLocalBook { imported ->
                                                    if (imported != null) {
                                                        val bound = mergeImportedFiles(
                                                            listOf(imported),
                                                            forceBindPlaceholder = placeholder,
                                                        )
                                                        pendingCloudBook = null
                                                        if (bound != null) {
                                                            statusMessage = "已绑定安卓进度：${bound.name}"
                                                            launchCoverRect = liveCoverRects[placeholder.id]
                                                            targetOpenBookId = bound.id
                                                        }
                                                    }
                                                }
                                            }
                                            .padding(vertical = 13.dp),
                                    ) {
                                        Text(
                                            text = "从「文件」导入并续读",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MiuixTheme.colorScheme.onPrimary,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Full-screen MultiTTS Manager Overlay (accessible seamlessly from both Settings & Reader!)
                    AnimatedVisibility(
                        visible = showTtsManagerPage,
                        enter = slideInHorizontally(tween(320, easing = HyperOsMotion.EaseOutQuint)) { it } +
                            fadeIn(tween(220, easing = HyperOsMotion.EaseOutQuint)),
                        exit = slideOutHorizontally(tween(280, easing = HyperOsMotion.EaseOutQuint)) { it } +
                            fadeOut(tween(180)),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        TtsManagerScreen(
                            ttsConfig = ttsConfig,
                            importedSpeakers = importedTtsSpeakers,
                            systemSpeakers = systemTtsSpeakers,
                            replaceRules = ttsReplaceRules,
                            readerSettings = settings,
                            isLandscape16x9 = isLandscape16x9,
                            onUpdateConfig = { next ->
                                ttsConfig = next
                                MultiTtsEngine.saveConfig(next)
                            },
                            onUpdateImportedSpeakers = { next ->
                                importedTtsSpeakers = next
                                MultiTtsEngine.saveImportedSpeakers(next)
                            },
                            onUpdateReplaceRules = { next ->
                                ttsReplaceRules = next
                                MultiTtsEngine.saveReplaceRules(next)
                            },
                            onBack = { showTtsManagerPage = false },
                        )
                    }

                    // Item 5: Folio Branded Animated Launch Splash Overlay
                    FolioLaunchSplashOverlay(
                        visible = showLaunchSplash,
                        isDark = isAppDark,
                    )
                }
            }
        }
    }
}

private data class HyperOsCardFrame(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val cornerPx: Float,
)

/**
 * Shared frame-by-frame calibrated HyperOS 3 open/close geometry solver (30fps video audited):
 * - Open: explosive fast-out launch, position leads size slightly, mid-flight squircle corner swell -> 0dp.
 * - Close: immediate rounded-card detachment (~32dp), height contracts faster than width early on,
 *   then decelerates smoothly into the exact live cover slot with a tiny ~1% micro-cushion.
 */
private fun computeHyperOsCardFrame(
    rawP: Float,
    isClosing: Boolean,
    startRect: Rect,
    screenW: Float,
    screenH: Float,
    densityPx: Float,
): HyperOsCardFrame {
    val clampedP = rawP.coerceIn(0f, 1f)
    // Gentle micro-cushion settle when spring crosses 0 (max 1.2% compression, ZERO fussy bounce!)
    val settleScale = if (rawP < 0f) {
        (1f + rawP * 0.35f).coerceIn(0.985f, 1f)
    } else {
        1f
    }

    val startW = startRect.width.coerceAtLeast(48f)
    val startH = startRect.height.coerceAtLeast(64f)

    val wFrac: Float
    val hFrac: Float
    val posFrac: Float
    val cornerDp: Float

    if (isClosing) {
        val c = 1f - clampedP // 0f at full screen -> 1f at settled cover
        wFrac = 1f - HyperOsMotion.HyperOsCloseWidth.transform(c)
        hFrac = 1f - HyperOsMotion.HyperOsCloseHeight.transform(c)
        posFrac = 1f - HyperOsMotion.HyperOsClosePos.transform(c)
        // Frame 217..226: jumps immediately to generous ~32dp rounded card, tapers smoothly to 13dp cover!
        val flightBoost = sin(c.toDouble() * PI).toFloat() * 22f
        cornerDp = lerp(0f, 13f, c) + flightBoost
    } else {
        wFrac = HyperOsMotion.HyperOsLaunchWidth.transform(clampedP)
        hFrac = HyperOsMotion.HyperOsLaunchHeight.transform(clampedP)
        posFrac = HyperOsMotion.HyperOsLaunchPos.transform(clampedP)
        // Frame 165..171: swells up to ~30dp HyperOS squircle mid-flight, resolves cleanly to 0dp full-screen
        val flightBoost = sin(clampedP.toDouble() * PI).toFloat() * 18f
        cornerDp = lerp(13f, 0f, clampedP) + flightBoost
    }

    val curW = lerp(startW, screenW, wFrac) * settleScale
    val curH = lerp(startH, screenH, hFrac) * settleScale
    val curCx = lerp(startRect.center.x, screenW / 2f, posFrac)
    val curCy = lerp(startRect.center.y, screenH / 2f, posFrac)

    return HyperOsCardFrame(
        left = curCx - curW / 2f,
        top = curCy - curH / 2f,
        width = curW,
        height = curH,
        cornerPx = (cornerDp * densityPx).coerceAtLeast(0f),
    )
}

/**
 * Clean matte Bookshelf cover replica (no top highlight border) used during HyperOS open/close.
 */
@Composable
private fun FlyingBookCoverCard(
    book: LocalBook,
    modifier: Modifier = Modifier,
) {
    val (coverTopColor, coverBottomColor) = remember(book.coverTintHex, book.id) {
        refinedCoverColors(book.coverTintHex, book.id)
    }
    val coverShape = RoundedCornerShape(13.dp)
    val coverVer = BookCoverCache.version
    val coverBitmap = remember(book.id, coverVer) { BookCoverCache.getBitmap(book.id) }
    Box(
        modifier = modifier
            .clip(coverShape)
            .background(
                Brush.linearGradient(
                    listOf(coverTopColor, coverBottomColor),
                ),
            ),
    ) {
        if (coverBitmap == null) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(start = 7.dp)
                    .width(1.dp)
                    .background(Color.White.copy(alpha = 0.10f)),
            )
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(start = 8.dp)
                    .width(1.dp)
                    .background(Color.Black.copy(alpha = 0.16f)),
            )
        }
        if (coverBitmap != null) {
            Image(
                bitmap = coverBitmap,
                contentDescription = book.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Black.copy(alpha = 0.12f),
                            0.55f to Color.Transparent,
                            1.0f to Color.Black.copy(alpha = 0.52f),
                        ),
                    ),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.align(Alignment.TopStart),
            ) {
                if (book.isPinned) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.Black.copy(alpha = 0.36f))
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = "顶",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                    }
                }
                if (book.isFavorite) {
                    Icon(
                        imageVector = MiuixReaderIcons.StarFilled,
                        contentDescription = "已收藏",
                        tint = Color(0xFFFFD166),
                        modifier = Modifier.size(13.dp),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        when {
                            book.isCloudPlaceholder -> Color(0xFF0A84FF).copy(alpha = 0.78f)
                            book.isOnlineBook -> Color(0xFF10B981).copy(alpha = 0.82f)
                            else -> Color.Black.copy(alpha = 0.34f)
                        },
                    )
                    .padding(horizontal = 5.dp, vertical = 2.dp),
            ) {
                Text(
                    text = when {
                        book.isCloudPlaceholder -> "云端"
                        book.isOnlineBook -> "在线"
                        else -> book.format.badge
                    },
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
            }

            if (coverBitmap == null) {
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(top = 12.dp, bottom = 16.dp),
                ) {
                    Text(
                        text = book.name,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (book.author.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = book.author,
                            fontSize = 10.sp,
                            color = Color.White.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            val pct = (book.progressPercent * 100).toInt()
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.30f))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = if (pct > 0) "$pct%" else "未读",
                        fontSize = 9.sp,
                        color = Color.White,
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.28f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(book.progressPercent.coerceIn(0f, 1f))
                            .height(2.5.dp)
                            .background(Color.White.copy(alpha = 0.92f)),
                    )
                }
            }
        }
    }
}

@Composable
private fun HyperOsGlassSideRail(
    items: List<CapsuleNavItem>,
    selectedIndex: Int,
    backdrop: LayerBackdrop?,
    blurEnabled: Boolean,
    onSelect: (Int) -> Unit,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxHeight()
            .padding(start = 8.dp, top = 10.dp, bottom = 10.dp)
            .width(72.dp)
            .miuixSoftGlowSurface(
                backdrop = backdrop,
                shape = RoundedCornerShape(22.dp),
                blurEnabled = blurEnabled,
                elevation = 10.dp,
                highlightSize = GlassHighlightSize.BIG,
            )
            .padding(horizontal = 6.dp, vertical = 10.dp),
    ) {
        items.forEachIndexed { index, item ->
            val selected = index == selectedIndex
            val tint = if (selected) {
                MiuixTheme.colorScheme.primary
            } else {
                MiuixTheme.colorScheme.onSurfaceVariantSummary
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (selected) MiuixTheme.colorScheme.primary.copy(alpha = 0.14f)
                        else Color.Transparent,
                    )
                    .clickable {
                        if (index != selectedIndex) {
                            PlatformBridge.hapticLight()
                            onSelect(index)
                        }
                    }
                    .padding(vertical = 10.dp),
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = item.label,
                    tint = tint,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = item.label,
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = tint,
                )
            }
        }
    }
}

/**
 * Redesigned Folio Editorial Launch Splash Screen:
 * - Zero-flicker color continuity from iOS `LaunchBg`
 * - Multi-layered silk atmospheric glow + concentric unfurling book-page arcs
 * - Symmetrically fanning translucent paper leaves framing the curled-page Folio emblem
 * - Staggered HyperOS choreography: spring emblem bloom -> diagonal glass light sweep ->
 *   blur-to-sharp Folio wordmark reveal -> expanding hairline rule -> smooth blur-lift exit.
 */
@Composable
private fun FolioLaunchSplashOverlay(
    visible: Boolean,
    isDark: Boolean,
) {
    val markBitmap = remember {
        PlatformBridge.loadBundledResourceBytes("folio_mark", "png")
            ?.let { PlatformBridge.decodeImageBitmap(it) }
    }
    val logoBitmap = remember {
        PlatformBridge.loadBundledResourceBytes("folio_logo", "png")
            ?.let { PlatformBridge.decodeImageBitmap(it) }
    }

    val emblemProgress = remember { Animatable(0f) }
    val leafUnfurlProgress = remember { Animatable(0f) }
    val wordmarkProgress = remember { Animatable(0f) }
    val shimmerProgress = remember { Animatable(-0.45f) }
    val footerProgress = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        launch {
            emblemProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.78f, stiffness = 250f),
            )
        }
        launch {
            delay(60L)
            leafUnfurlProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(560, easing = HyperOsMotion.EaseOutQuint),
            )
        }
        launch {
            delay(130L)
            wordmarkProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(460, easing = HyperOsMotion.EaseOutQuint),
            )
        }
        launch {
            delay(230L)
            shimmerProgress.animateTo(
                targetValue = 1.45f,
                animationSpec = tween(580, easing = HyperOsMotion.EaseOutQuint),
            )
        }
        launch {
            delay(250L)
            footerProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(420, easing = HyperOsMotion.EaseOutQuint),
            )
        }
    }

    val exitProgress by animateFloatAsState(
        targetValue = if (visible) 0f else 1f,
        animationSpec = tween(460, easing = HyperOsMotion.EaseOutQuint),
        label = "folioSplashExitProgress",
    )

    AnimatedVisibility(
        visible = visible,
        exit = fadeOut(tween(460, easing = HyperOsMotion.EaseOutQuint)),
    ) {
        val density = LocalDensity.current
        // First-frame exact match to LaunchBg.colorset (#F6F9FF light / #121724 dark)
        val bgTop = if (isDark) Color(0xFF121724) else Color(0xFFF6F9FF)
        val bgMid = if (isDark) Color(0xFF0E1320) else Color(0xFFF1F6FF)
        val bgBottom = if (isDark) Color(0xFF0A0E18) else Color(0xFFE7F0FF)
        val accentBlue = if (isDark) Color(0xFF74A2FA) else Color(0xFF5D8CEB)
        val accentSky = if (isDark) Color(0xFF4774D4) else Color(0xFF9AC0FF)
        val pageCardBg = if (isDark) Color(0xFF1C253A) else Color(0xFFFFFFFF)
        val pageCardStroke = if (isDark) Color(0xFF8BB4FF).copy(alpha = 0.22f) else Color(0xFF6B99EA).copy(alpha = 0.20f)
        val subtitleColor = if (isDark) Color(0xFFABC0E6).copy(alpha = 0.78f) else Color(0xFF536E9E).copy(alpha = 0.80f)
        val footerColor = if (isDark) Color(0xFF889FC8).copy(alpha = 0.48f) else Color(0xFF6C84B2).copy(alpha = 0.56f)

        val emblemP = emblemProgress.value
        val leafP = leafUnfurlProgress.value
        val wordP = wordmarkProgress.value
        val shimmerP = shimmerProgress.value
        val footP = footerProgress.value

        val exitBlurPx = exitProgress * 16f
        val exitLiftPx = with(density) { (-14f * exitProgress).dp.toPx() }
        val exitScale = lerp(1f, 1.055f, exitProgress)

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(bgTop, bgMid, bgBottom)))
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent().changes.forEach { it.consume() }
                        }
                    }
                },
        ) {
            val isCompactHeight = maxHeight < 460.dp

            // Layer 1: Atmospheric radial glows + architectural expanding page-turn hairline arcs
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width * 0.5f
                val cy = size.height * (if (isCompactHeight) 0.46f else 0.44f)
                val minDim = size.minDimension

                // Primary soft periwinkle halo blooming behind the Folio mark
                val glowRadius = minDim * lerp(0.36f, 0.58f, leafP)
                drawCircle(
                    brush = Brush.radialGradient(
                        0.0f to accentBlue.copy(alpha = (if (isDark) 0.24f else 0.20f) * leafP),
                        0.52f to accentSky.copy(alpha = (if (isDark) 0.08f else 0.09f) * leafP),
                        1.0f to Color.Transparent,
                        center = Offset(cx, cy),
                        radius = glowRadius.coerceAtLeast(1f),
                    ),
                    radius = glowRadius,
                    center = Offset(cx, cy),
                )

                // Secondary subtle lower-right cool reflection
                val secondaryCenter = Offset(size.width * 0.82f, size.height * 0.84f)
                val secondaryRadius = minDim * 0.48f
                drawCircle(
                    brush = Brush.radialGradient(
                        0.0f to accentSky.copy(alpha = (if (isDark) 0.12f else 0.14f) * footP),
                        1.0f to Color.Transparent,
                        center = secondaryCenter,
                        radius = secondaryRadius.coerceAtLeast(1f),
                    ),
                    radius = secondaryRadius,
                    center = secondaryCenter,
                )

                // Concentric editorial book-page hairline arcs gently sweeping open
                val arcRadii = floatArrayOf(72.dp.toPx(), 108.dp.toPx(), 148.dp.toPx())
                val arcAlphas = floatArrayOf(0.20f, 0.12f, 0.065f)
                val strokePx = 1.dp.toPx()
                arcRadii.forEachIndexed { idx, baseR ->
                    val r = baseR * lerp(0.86f, 1.0f, leafP)
                    val sweep = lerp(120f, 250f, leafP)
                    val startAngle = -215f + idx * 14f
                    drawArc(
                        color = accentBlue.copy(alpha = arcAlphas[idx] * leafP),
                        startAngle = startAngle,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = Offset(cx - r, cy - r),
                        size = Size(r * 2f, r * 2f),
                        style = Stroke(width = strokePx, cap = StrokeCap.Round),
                    )
                }
            }

            // Layer 2: Choreographed Centerpiece (Fanning Pages + Curled-Page Emblem + Folio Wordmark)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(bottom = if (isCompactHeight) 0.dp else 28.dp)
                    .graphicsLayer {
                        translationY = exitLiftPx
                        scaleX = exitScale
                        scaleY = exitScale
                        if (exitBlurPx > 0.5f) {
                            renderEffect = BlurEffect(exitBlurPx, exitBlurPx, TileMode.Clamp)
                        }
                    },
            ) {
                val emblemSize = if (isCompactHeight) 72.dp else 86.dp
                val emblemCorner = if (isCompactHeight) 19.dp else 23.dp
                val emblemScale = lerp(0.84f, 1f, emblemP)
                val emblemLiftPx = with(density) { (16f * (1f - emblemP)).dp.toPx() }
                val emblemAlpha = lerp(0.25f, 1f, emblemP.coerceIn(0f, 1f))

                // Emblem Stage with fanning translucent paper leaves behind the curled-page icon
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(width = emblemSize + 44.dp, height = emblemSize + 18.dp)
                        .graphicsLayer {
                            translationY = emblemLiftPx
                            scaleX = emblemScale
                            scaleY = emblemScale
                            alpha = emblemAlpha
                        },
                ) {
                    val leafW = emblemSize * 0.78f
                    val leafH = emblemSize * 0.90f
                    val leafShape = RoundedCornerShape(16.dp)
                    val fanShiftPx = with(density) { (15f * leafP).dp.toPx() }
                    val fanAngle = 11f * leafP

                    // Left unfurling paper leaf
                    Box(
                        modifier = Modifier
                            .size(width = leafW, height = leafH)
                            .graphicsLayer {
                                translationX = -fanShiftPx
                                translationY = 3.dp.toPx()
                                rotationZ = -fanAngle
                                alpha = (if (isDark) 0.62f else 0.78f) * leafP
                            }
                            .clip(leafShape)
                            .background(pageCardBg.copy(alpha = if (isDark) 0.75f else 0.90f))
                            .border(0.8.dp, pageCardStroke, leafShape),
                    )

                    // Right unfurling paper leaf
                    Box(
                        modifier = Modifier
                            .size(width = leafW, height = leafH)
                            .graphicsLayer {
                                translationX = fanShiftPx
                                translationY = 3.dp.toPx()
                                rotationZ = fanAngle
                                alpha = (if (isDark) 0.62f else 0.78f) * leafP
                            }
                            .clip(leafShape)
                            .background(pageCardBg.copy(alpha = if (isDark) 0.75f else 0.90f))
                            .border(0.8.dp, pageCardStroke, leafShape),
                    )

                    // Hero Folio Curled-Page Squircle Icon + Silk Diagonal Sheen
                    val iconShape = RoundedCornerShape(emblemCorner)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(emblemSize)
                            .shadow(
                                elevation = if (isDark) 20.dp else 18.dp,
                                shape = iconShape,
                                ambientColor = accentBlue.copy(alpha = if (isDark) 0.45f else 0.34f),
                                spotColor = accentBlue.copy(alpha = if (isDark) 0.45f else 0.34f),
                            )
                            .clip(iconShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFF9DC0E9), Color(0xFF7CA4E6)),
                                ),
                            )
                            .drawWithContent {
                                drawContent()
                                // Silky diagonal specular sweep gliding across the icon surface
                                val sweepCenterX = size.width * shimmerP
                                val band = size.width * 0.46f
                                drawRect(
                                    brush = Brush.linearGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            Color.White.copy(alpha = if (isDark) 0.24f else 0.36f),
                                            Color.Transparent,
                                        ),
                                        start = Offset(sweepCenterX - band, 0f),
                                        end = Offset(sweepCenterX + band, size.height),
                                    ),
                                )
                            }
                            .border(
                                width = 0.9.dp,
                                brush = Brush.linearGradient(
                                    listOf(
                                        Color.White.copy(alpha = if (isDark) 0.36f else 0.72f),
                                        Color.White.copy(alpha = 0.06f),
                                    ),
                                ),
                                shape = iconShape,
                            ),
                    ) {
                        if (markBitmap != null) {
                            Image(
                                bitmap = markBitmap,
                                contentDescription = "Folio",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        scaleX = 1.03f
                                        scaleY = 1.03f
                                    },
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(if (isCompactHeight) 14.dp else 22.dp))

                // Staggered Wordmark Reveal (rises into sharp focus)
                val wordBlurPx = (1f - wordP).coerceIn(0f, 1f) * 6f
                val wordLiftPx = with(density) { (12f * (1f - wordP)).dp.toPx() }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.graphicsLayer {
                        translationY = wordLiftPx
                        alpha = wordP.coerceIn(0f, 1f)
                        if (wordBlurPx > 0.4f) {
                            renderEffect = BlurEffect(wordBlurPx, wordBlurPx, TileMode.Clamp)
                        }
                    },
                ) {
                    if (logoBitmap != null) {
                        Image(
                            bitmap = logoBitmap,
                            contentDescription = "Folio",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .width(if (isCompactHeight) 128.dp else 148.dp)
                                .height(if (isCompactHeight) 44.dp else 50.dp),
                        )
                    } else {
                        Text(
                            text = "Folio",
                            fontSize = 36.sp,
                            fontWeight = FontWeight.Bold,
                            color = accentBlue,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(if (isCompactHeight) 8.dp else 12.dp))

                // Expanding minimalist editorial accent bar
                Box(
                    modifier = Modifier
                        .width((26f * footP).coerceAtLeast(1f).dp)
                        .height(2.dp)
                        .clip(CircleShape)
                        .background(accentBlue.copy(alpha = 0.55f * footP)),
                )

                Spacer(modifier = Modifier.height(if (isCompactHeight) 8.dp else 12.dp))

                Text(
                    text = "轻盈阅读 · 自由书架",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 2.6.sp,
                    color = subtitleColor,
                    modifier = Modifier.graphicsLayer {
                        translationY = with(density) { (6f * (1f - footP)).dp.toPx() }
                        alpha = footP.coerceIn(0f, 1f)
                    },
                )
            }

            // Layer 3: Minimal Bottom Brand Anchor (portrait / spacious viewports)
            if (!isCompactHeight) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(bottom = 20.dp)
                        .graphicsLayer {
                            alpha = (footP * (1f - exitProgress)).coerceIn(0f, 1f)
                        },
                ) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(accentBlue.copy(alpha = 0.55f)),
                    )
                    Text(
                        text = "FOLIO · 阅见自由",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 2.4.sp,
                        color = footerColor,
                    )
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(accentBlue.copy(alpha = 0.55f)),
                    )
                }
            }
        }
    }
}
