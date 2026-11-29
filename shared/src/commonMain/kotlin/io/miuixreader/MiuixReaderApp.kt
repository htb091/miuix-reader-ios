package io.miuixreader

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import io.miuixreader.engine.reader.BookContentCache
import io.miuixreader.engine.sync.BackupRestorePayload
import io.miuixreader.engine.sync.BookFilenameParser
import io.miuixreader.engine.sync.SingleSyncResult
import io.miuixreader.engine.sync.WebDavSyncEngine
import io.miuixreader.engine.sync.toWebDavConfig
import io.miuixreader.model.BookFormat
import io.miuixreader.model.LegadoBookProgress
import io.miuixreader.model.LocalBook
import io.miuixreader.platform.ImportedBookFile
import io.miuixreader.platform.PlatformBridge
import io.miuixreader.ui.icons.MiuixReaderIcons
import io.miuixreader.ui.miuix.CapsuleNavItem
import io.miuixreader.ui.miuix.GlassAppearanceConfig
import io.miuixreader.ui.miuix.GlassHighlightSize
import io.miuixreader.ui.miuix.HyperOsMotion
import io.miuixreader.ui.miuix.LocalGlassAppearance
import io.miuixreader.ui.miuix.MiuixFloatingCapsuleBottomBar
import io.miuixreader.ui.miuix.miuixSoftGlowSurface
import io.miuixreader.ui.sample.SampleBooks
import io.miuixreader.ui.screens.BookshelfScreen
import io.miuixreader.ui.screens.SettingsScreen
import io.miuixreader.ui.screens.StatsScreen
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
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.blur.textureBlur
import top.yukonga.miuix.kmp.theme.MiuixTheme

private const val PREF_KEY_SETTINGS = "miuix_reader_settings_v2"
private const val PREF_KEY_PROGRESS_MAP = "miuix_reader_progress_map_v1"
private const val PREF_KEY_BOOK_FLAGS = "miuix_reader_book_flags_v1"
private const val PREF_KEY_DELETED_IDS = "miuix_reader_deleted_ids_v1"

@Serializable
private data class BookUserFlags(
    val isPinned: Boolean = false,
    val isFavorite: Boolean = false,
)

private val AppJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

private val CoverPalettePool = listOf(
    0xFF2B6DE9,
    0xFF2F855A,
    0xFF805AD5,
    0xFFDD6B20,
    0xFFD53F8C,
    0xFF319795,
)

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

@Composable
fun MiuixReaderApp() {
    var settings by remember { mutableStateOf(loadPersistedSettings()) }
    var progressMap by remember { mutableStateOf(loadPersistedProgressMap()) }
    var bookFlags by remember { mutableStateOf(loadBookFlags()) }
    var deletedIds by remember { mutableStateOf(loadDeletedIds()) }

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
        )
    }

    var books by remember {
        mutableStateOf(
            SampleBooks.builtInSamples()
                .filter { it.id !in deletedIds }
                .map { hydrateBook(it) },
        )
    }

    // HyperOS / Miuix nonlinear book open/close animation state
    var targetOpenBookId by remember { mutableStateOf<String?>(null) }
    var presentedBookId by remember { mutableStateOf<String?>(null) }
    var isOpeningAnim by remember { mutableStateOf(false) }
    var launchCoverRect by remember { mutableStateOf<Rect?>(null) }
    val bookOpenAnim = remember { Animatable(0f) }

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var webDavStatusSummary by remember { mutableStateOf<String?>(null) }
    var isWebDavSyncing by remember { mutableStateOf(false) }

    val appScope = rememberCoroutineScope()

    fun applyRemoteProgress(
        bookId: String,
        remote: LegadoBookProgress,
        matchedName: String? = null,
        matchedAuthor: String? = null,
    ) {
        val nextMap = progressMap + (bookId to remote)
        progressMap = nextMap
        savePersistedProgressMap(nextMap)
        books = books.map { item ->
            if (item.id == bookId) {
                item.copy(
                    name = matchedName?.takeIf { it.isNotBlank() } ?: item.name,
                    author = matchedAuthor?.takeIf { it.isNotBlank() } ?: item.author,
                    durChapterIndex = remote.durChapterIndex,
                    durChapterPos = remote.durChapterPos,
                    durChapterTitle = remote.durChapterTitle ?: item.durChapterTitle,
                    durChapterTime = remote.durChapterTime,
                    syncedFromWebDav = true,
                )
            } else {
                item
            }
        }
    }

    fun applyAndroidBackup(payload: BackupRestorePayload): String {
        val readTimeByTitle = payload.readRecords
            .groupBy { BookFilenameParser.normalizedTitleKey(it.bookName) }
            .mapValues { (_, list) -> list.sumOf { it.readTime } }

        val updatedProgress = progressMap.toMutableMap()
        var matchedBooksCount = 0

        val nextBooks = books.map { local ->
            if (local.sampleContent != null) return@map local
            val localKey = BookFilenameParser.normalizedTitleKey(local.name)
            // Prefer loc_book entries first, then fall back to any matching title on Android shelf
            val match = payload.localBookEntries.firstOrNull {
                BookFilenameParser.normalizedTitleKey(it.name) == localKey
            } ?: payload.allBookshelfEntries.firstOrNull {
                val key = BookFilenameParser.normalizedTitleKey(it.name)
                key.isNotEmpty() && (key == localKey || localKey.startsWith(key) || key.startsWith(localKey))
            }
            val syncedReadTime = readTimeByTitle[localKey] ?: local.readTimeMillis

            if (match != null) {
                matchedBooksCount++
                val takeRemote = match.durChapterTime >= local.durChapterTime ||
                    (local.durChapterIndex == 0 && match.durChapterIndex > 0)
                val finalIdx = if (takeRemote) match.durChapterIndex else local.durChapterIndex
                val finalPos = if (takeRemote) match.durChapterPos else local.durChapterPos
                val finalTitle = if (takeRemote) (match.durChapterTitle ?: local.durChapterTitle) else local.durChapterTitle
                val finalTime = maxOf(match.durChapterTime, local.durChapterTime)
                val finalName = match.name.ifBlank { local.name }
                val finalAuthor = match.author.ifBlank { local.author }

                updatedProgress[local.id] = LegadoBookProgress(
                    name = finalName,
                    author = finalAuthor,
                    durChapterIndex = finalIdx,
                    durChapterPos = finalPos,
                    durChapterTime = finalTime,
                    durChapterTitle = finalTitle.ifBlank { null },
                )
                local.copy(
                    name = finalName,
                    author = finalAuthor,
                    durChapterIndex = finalIdx,
                    durChapterPos = finalPos,
                    durChapterTitle = finalTitle,
                    durChapterTime = finalTime,
                    readTimeMillis = maxOf(local.readTimeMillis, syncedReadTime),
                    syncedFromWebDav = true,
                )
            } else if (syncedReadTime > local.readTimeMillis) {
                local.copy(readTimeMillis = syncedReadTime)
            } else {
                local
            }
        }

        progressMap = updatedProgress
        savePersistedProgressMap(updatedProgress)
        books = nextBooks
        val totalMin = (payload.readRecords.sumOf { it.readTime } / 60_000L).coerceAtLeast(0L)
        val msg = "已恢复 ${payload.backupFileName}：安卓书架 ${payload.allBookshelfEntries.size} 本（本地书 ${payload.localBookEntries.size} 本，累计阅读 ${totalMin} 分钟），已匹配同步本机 $matchedBooksCount 本进度！"
        webDavStatusSummary = msg
        statusMessage = msg
        return msg
    }

    fun triggerSingleBookWebDavSync(book: LocalBook, silent: Boolean = false) {
        val cfg = settings.toWebDavConfig()
        if (!cfg.isConfigured) {
            if (!silent) statusMessage = "请先在「设置 -> WebDAV」填写服务器、账号与应用密码"
            return
        }
        appScope.launch {
            if (!silent) statusMessage = "正在同步《${book.name}》进度…"
            when (val res = WebDavSyncEngine.syncBookProgress(cfg, book)) {
                is SingleSyncResult.Pulled -> {
                    applyRemoteProgress(book.id, res.progress, res.matchedName, res.matchedAuthor)
                    if (!silent) statusMessage = "已拉取云端最新进度：${res.progress.durChapterTitle ?: "第 ${res.progress.durChapterIndex + 1} 章"}"
                }

                is SingleSyncResult.Pushed -> {
                    if (!silent) statusMessage = "已上传进度至云端：${book.name}"
                }

                SingleSyncResult.UpToDate -> {
                    if (!silent) statusMessage = "云端与本地进度已一致：${book.name}"
                }

                is SingleSyncResult.Error -> {
                    if (!silent) statusMessage = res.message
                }
            }
        }
    }

    // Idle background preload of the top 2 most recently read TXT books so opening feels 0ms-instant!
    LaunchedEffect(books, presentedBookId) {
        if (presentedBookId != null) return@LaunchedEffect
        delay(450)
        val candidates = books
            .filter { it.format == BookFormat.TXT && it.filePath != null }
            .sortedByDescending { if (it.isPinned) Long.MAX_VALUE else it.durChapterTime }
            .take(2)
        withContext(Dispatchers.Default) {
            for (candidate in candidates) {
                if (BookContentCache.get(candidate.id, candidate.tocRuleId) == null) {
                    runCatching { BookContentCache.loadAndCacheBlocking(candidate, candidate.tocRuleId) }
                }
            }
        }
    }

    LaunchedEffect(targetOpenBookId) {
        if (targetOpenBookId != null) {
            val openingId = targetOpenBookId
            presentedBookId = openingId
            isOpeningAnim = true
            bookOpenAnim.snapTo(0f)
            // Yield 1 frame so Reader mounts cleanly at p=0f before the Folme spring starts!
            withFrameNanos {}
            bookOpenAnim.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.88f,
                    stiffness = 220f,
                    visibilityThreshold = 0.0005f,
                ),
            )
            isOpeningAnim = false

            // Optional non-blocking WebDAV auto-sync on book open
            if (settings.webDavAutoSyncProgress && settings.toWebDavConfig().isConfigured) {
                books.firstOrNull { it.id == openingId }?.let { b ->
                    triggerSingleBookWebDavSync(b, silent = true)
                }
            }
        } else if (presentedBookId != null) {
            val closingId = presentedBookId
            isOpeningAnim = false
            // Dignified, silky Miuix close glide (~480ms): critically cushioned without fussy bouncing!
            bookOpenAnim.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = 0.86f,
                    stiffness = 175f,
                    visibilityThreshold = 0.0005f,
                ),
            )
            presentedBookId = null

            // Optional non-blocking WebDAV auto-sync on book close
            if (settings.webDavAutoSyncProgress && settings.toWebDavConfig().isConfigured) {
                books.firstOrNull { it.id == closingId }?.let { b ->
                    triggerSingleBookWebDavSync(b, silent = true)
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
        books = books.filterNot { it.id == book.id }
        statusMessage = "已删除：${book.name}"
    }

    fun mergeImportedFiles(files: List<ImportedBookFile>) {
        if (files.isEmpty()) return
        val existingPaths = books.mapNotNull { it.filePath }.toSet()
        val additions = files
            .filter { it.filePath !in existingPaths }
            .mapIndexed { idx, file ->
                val parsed = BookFilenameParser.parseFromFileName(file.fileName)
                val id = "local-${file.fileName}"
                if (id in deletedIds) {
                    deletedIds = deletedIds - id
                    saveDeletedIds(deletedIds)
                }
                val rawBook = LocalBook(
                    id = id,
                    name = parsed.title,
                    author = parsed.author,
                    format = file.format,
                    filePath = file.filePath,
                    coverTintHex = CoverPalettePool[(books.size + idx) % CoverPalettePool.size],
                    durChapterTime = PlatformBridge.currentTimeMillis(),
                )
                hydrateBook(rawBook)
            }
        if (additions.isNotEmpty()) {
            books = additions + books
        }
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
                            CapsuleNavItem("统计", MiuixReaderIcons.Stats),
                            CapsuleNavItem("设置", MiuixReaderIcons.Settings),
                        )
                    }
                    val sharedBackdrop = rememberLayerBackdrop()

                    // Layer 1: Home (Bookshelf / Stats / Settings) — crisp GPU scale recede, ZERO full-res BlurEffect!
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val p = bookOpenAnim.value.coerceIn(0f, 1f)
                                if (p > 0.001f && p < 0.998f) {
                                    val bgScale = lerp(1.0f, 0.92f, p)
                                    scaleX = bgScale
                                    scaleY = bgScale
                                    alpha = 1f
                                } else if (p >= 0.998f) {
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
                                        isLandscape16x9 = isLandscape16x9,
                                        gridLayout = settings.gridLayout,
                                        sortMode = settings.bookshelfSortMode,
                                        blurEnabled = settings.enableSoftGlowBlur,
                                        statusMessage = statusMessage,
                                        sharedBackdrop = sharedBackdrop,
                                        hiddenBookId = presentedBookId,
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
                                            statusMessage = null
                                            launchCoverRect = coverRect
                                            targetOpenBookId = book.id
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
                                                statusMessage = "请先在「设置 -> WebDAV」配置账号密码"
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
                                        onDeleteBook = { book ->
                                            deleteBook(book)
                                        },
                                    )

                                    1 -> StatsScreen(
                                        books = books,
                                        blurEnabled = settings.enableSoftGlowBlur,
                                        isLandscape16x9 = isLandscape16x9,
                                        sharedBackdrop = sharedBackdrop,
                                    )

                                    else -> SettingsScreen(
                                        settings = settings,
                                        isLandscape16x9 = isLandscape16x9,
                                        sharedBackdrop = sharedBackdrop,
                                        webDavStatusSummary = webDavStatusSummary,
                                        isWebDavSyncing = isWebDavSyncing,
                                        onUpdateSettings = { updateSettings(it) },
                                        onSyncAllWebDav = {
                                            val cfg = settings.toWebDavConfig()
                                            if (!cfg.isConfigured) {
                                                webDavStatusSummary = "请先点击上方完成 WebDAV 账号配置"
                                                return@SettingsScreen
                                            }
                                            isWebDavSyncing = true
                                            webDavStatusSummary = "正在智能匹配并同步书籍进度…"
                                            appScope.launch {
                                                val summary = WebDavSyncEngine.syncAllBooks(cfg, books)
                                                summary.pulled.forEach { (bookId, pulled) ->
                                                    applyRemoteProgress(
                                                        bookId = bookId,
                                                        remote = pulled.progress,
                                                        matchedName = pulled.matchedName,
                                                        matchedAuthor = pulled.matchedAuthor,
                                                    )
                                                }
                                                isWebDavSyncing = false
                                                webDavStatusSummary = if (summary.errorMessage != null && summary.pulled.isEmpty() && summary.pushedCount == 0) {
                                                    summary.errorMessage
                                                } else {
                                                    "同步完成：拉取 ${summary.pulled.size} 本 · 上传 ${summary.pushedCount} 本 · 已最新 ${summary.upToDateCount} 本"
                                                }
                                            }
                                        },
                                        onAndroidBackupRestored = { payload ->
                                            applyAndroidBackup(payload)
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

                        if (isLandscape16x9) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .windowInsetsPadding(WindowInsets.safeDrawing),
                            ) {
                                HyperOsGlassSideRail(
                                    items = navItems,
                                    selectedIndex = selectedTab,
                                    backdrop = sharedBackdrop,
                                    blurEnabled = settings.enableSoftGlowBlur,
                                    onSelect = { selectedTab = it },
                                )
                                tabContent(Modifier.weight(1f).fillMaxHeight())
                            }
                        } else {
                            Box(modifier = Modifier.fillMaxSize()) {
                                tabContent(Modifier.fillMaxSize())
                                MiuixFloatingCapsuleBottomBar(
                                    items = navItems,
                                    selectedIndex = selectedTab,
                                    backdrop = sharedBackdrop,
                                    blurEnabled = settings.enableSoftGlowBlur,
                                    onSelect = { selectedTab = it },
                                    modifier = Modifier.align(Alignment.BottomCenter),
                                )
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
                                                backdrop = sharedBackdrop,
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

                        // Reader with HyperOS Nonlinear Mask & Clean Early Content Fade-Out (ZERO miniature text ghosting!)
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

                                    // Gentle single-cushion settle (max ~1.8% compression, zero jittery bounce!)
                                    val settleScale = if (rawP < 0f) {
                                        (1f + rawP * 0.55f).coerceIn(0.975f, 1f)
                                    } else {
                                        1f
                                    }
                                    val posP = HyperOsMotion.AppLaunchPosEasing.transform(clampedP)
                                    val curW = lerp(startRect.width.coerceAtLeast(48f), size.width, clampedP) * settleScale
                                    val curH = lerp(startRect.height.coerceAtLeast(64f), size.height, clampedP) * settleScale
                                    val curCx = lerp(startRect.center.x, size.width / 2f, posP)
                                    val curCy = lerp(startRect.center.y, size.height / 2f, posP)
                                    val curLeft = curCx - curW / 2f
                                    val curTop = curCy - curH / 2f
                                    val curCorner = lerp(13.dp.toPx(), 0f, clampedP)

                                    clipPathObj.rewind()
                                    clipPathObj.addRoundRect(
                                        RoundRect(
                                            left = curLeft,
                                            top = curTop,
                                            right = curLeft + curW,
                                            bottom = curTop + curH,
                                            cornerRadius = CornerRadius(curCorner, curCorner),
                                        ),
                                    )

                                    clipPath(clipPathObj) {
                                        // Solid paper foundation prevents any background bleed during crossfade
                                        drawRect(color = paperBg)
                                        // During close, skip drawing scaled miniature text once cover is fully solid!
                                        if (!isClosing || clampedP > 0.34f) {
                                            val sx = (curW / size.width.coerceAtLeast(1f)).coerceAtLeast(0.05f)
                                            val sy = (curH / size.height.coerceAtLeast(1f)).coerceAtLeast(0.05f)
                                            withTransform({
                                                translate(left = curLeft, top = curTop)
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
                                            // Fade book text out early (1.0 -> 0.0 over p=0.78..0.36) so ZERO miniature text ghosting!
                                            ((p - 0.36f) / 0.42f).coerceIn(0f, 1f)
                                        } else {
                                            // Fade book text cleanly in as cover unfolds
                                            ((p - 0.12f) / 0.36f).coerceIn(0f, 1f)
                                        }
                                    },
                            ) {
                                TxtReaderScreen(
                                    book = presentedBook,
                                    settings = settings,
                                    isLandscape16x9 = isLandscape16x9,
                                    deferLoading = isOpeningAnim,
                                    onUpdateSettings = { updateSettings(it) },
                                    onProgressChanged = { chIdx, charOffset, chTitle, total ->
                                        val now = PlatformBridge.currentTimeMillis()
                                        val updatedProgress = LegadoBookProgress(
                                            name = presentedBook.name,
                                            author = presentedBook.author,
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
                                                )
                                            } else {
                                                item
                                            }
                                        }
                                    },
                                    onBack = { targetOpenBookId = null },
                                )
                            }
                        }

                        // Solid Matte Flying Book Cover: takes over cleanly to 100% opaque by p=0.44 on close!
                        if (showCoverOverlay) {
                            val startWidthDp = with(density) { startRect.width.coerceAtLeast(48f).toDp() }
                            val startHeightDp = with(density) { startRect.height.coerceAtLeast(64f).toDp() }
                            FlyingBookCoverCard(
                                book = presentedBook,
                                modifier = Modifier
                                    .size(width = startWidthDp, height = startHeightDp)
                                    .graphicsLayer {
                                        val rawP = bookOpenAnim.value
                                        val clampedP = rawP.coerceIn(0f, 1f)
                                        val settleScale = if (rawP < 0f) {
                                            (1f + rawP * 0.55f).coerceIn(0.975f, 1f)
                                        } else {
                                            1f
                                        }
                                        val posP = HyperOsMotion.AppLaunchPosEasing.transform(clampedP)
                                        val curW = lerp(startRect.width.coerceAtLeast(48f), rootWidthPx, clampedP) * settleScale
                                        val curH = lerp(startRect.height.coerceAtLeast(64f), rootHeightPx, clampedP) * settleScale
                                        val curCx = lerp(startRect.center.x, rootWidthPx / 2f, posP)
                                        val curCy = lerp(startRect.center.y, rootHeightPx / 2f, posP)
                                        transformOrigin = TransformOrigin(0f, 0f)
                                        translationX = curCx - curW / 2f
                                        translationY = curCy - curH / 2f
                                        scaleX = curW / startRect.width.coerceAtLeast(48f)
                                        scaleY = curH / startRect.height.coerceAtLeast(64f)
                                        alpha = if (isClosing) {
                                            // Reaches 100% SOLID opaque by p=0.44 so second half of glide is pure clean cover!
                                            ((0.80f - clampedP) / 0.36f).coerceIn(0f, 1f)
                                        } else {
                                            ((0.40f - clampedP) / 0.40f).coerceIn(0f, 1f)
                                        }
                                    },
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Clean matte Bookshelf cover replica (no top highlight border) used during HyperOS open/close.
 */
@Composable
private fun FlyingBookCoverCard(
    book: LocalBook,
    modifier: Modifier = Modifier,
) {
    val baseTint = Color(book.coverTintHex)
    val coverShape = RoundedCornerShape(13.dp)
    Box(
        modifier = modifier
            .clip(coverShape)
            .background(
                Brush.linearGradient(
                    listOf(
                        baseTint,
                        baseTint.copy(alpha = 0.88f),
                        baseTint.copy(alpha = 0.76f),
                    ),
                ),
            )
            .padding(8.dp),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .clip(RoundedCornerShape(6.dp))
                .background(Color.Black.copy(alpha = 0.24f))
                .padding(horizontal = 5.dp, vertical = 2.dp),
        ) {
            Text(
                text = book.format.badge,
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
        }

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

        val pct = (book.progressPercent * 100).toInt()
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(),
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.24f))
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
                    .background(Color.White.copy(alpha = 0.22f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(book.progressPercent.coerceIn(0f, 1f))
                        .height(2.5.dp)
                        .background(Color.White.copy(alpha = 0.9f)),
                )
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
