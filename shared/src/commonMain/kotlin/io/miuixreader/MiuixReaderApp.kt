package io.miuixreader

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.miuixreader.model.LegadoBookProgress
import io.miuixreader.model.LocalBook
import io.miuixreader.platform.ImportedBookFile
import io.miuixreader.platform.PlatformBridge
import io.miuixreader.ui.icons.MiuixReaderIcons
import io.miuixreader.ui.miuix.CapsuleNavItem
import io.miuixreader.ui.miuix.HyperOsMotion
import io.miuixreader.ui.miuix.MiuixFloatingCapsuleBottomBar
import io.miuixreader.ui.miuix.miuixSoftGlowSurface
import io.miuixreader.ui.sample.SampleBooks
import io.miuixreader.ui.screens.BookshelfScreen
import io.miuixreader.ui.screens.SettingsScreen
import io.miuixreader.ui.screens.StatsScreen
import io.miuixreader.ui.screens.TxtReaderScreen
import io.miuixreader.ui.theme.MiuixReaderTheme
import io.miuixreader.ui.theme.ReaderSettings
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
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
    var activeBookId by remember { mutableStateOf<String?>(null) }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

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
                val cleanTitle = file.fileName.substringBeforeLast('.')
                val id = "local-${file.fileName}"
                // Re-importing a previously deleted file restores it cleanly
                if (id in deletedIds) {
                    deletedIds = deletedIds - id
                    saveDeletedIds(deletedIds)
                }
                val rawBook = LocalBook(
                    id = id,
                    name = cleanTitle,
                    author = "本地文件",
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

    MiuixReaderTheme(settings = settings) {
        val isAppDark = MiuixTheme.colorScheme.background.red < 0.3f
        LaunchedEffect(activeBookId, isAppDark) {
            if (activeBookId == null) {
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
                val activeBook = books.firstOrNull { it.id == activeBookId }

                AnimatedContent(
                    targetState = activeBook,
                    contentKey = { it?.id ?: "__HOME__" },
                    transitionSpec = {
                        if (targetState != null) {
                            (fadeIn(tween(260, easing = HyperOsMotion.EaseOutQuint)) +
                                scaleIn(
                                    initialScale = 0.94f,
                                    animationSpec = tween(300, easing = HyperOsMotion.EaseOutQuint),
                                ))
                                .togetherWith(
                                    fadeOut(tween(200)) +
                                        scaleOut(targetScale = 0.97f, animationSpec = tween(220)),
                                )
                        } else {
                            (fadeIn(tween(260, easing = HyperOsMotion.EaseOutQuint)) +
                                scaleIn(
                                    initialScale = 0.97f,
                                    animationSpec = tween(280, easing = HyperOsMotion.EaseOutQuint),
                                ))
                                .togetherWith(
                                    fadeOut(tween(200)) +
                                        slideOutHorizontally(tween(240, easing = HyperOsMotion.EaseOutQuint)) { it / 6 },
                                )
                        }
                    },
                    label = "rootReaderNavigation",
                ) { currentOpenBook ->
                    if (currentOpenBook != null) {
                        TxtReaderScreen(
                            book = currentOpenBook,
                            settings = settings,
                            isLandscape16x9 = isLandscape16x9,
                            onUpdateSettings = { updateSettings(it) },
                            onProgressChanged = { chIdx, charOffset, chTitle, total ->
                                val now = PlatformBridge.currentTimeMillis()
                                val updatedProgress = LegadoBookProgress(
                                    name = currentOpenBook.name,
                                    author = currentOpenBook.author,
                                    durChapterIndex = chIdx,
                                    durChapterPos = charOffset,
                                    durChapterTime = now,
                                    durChapterTitle = chTitle,
                                )
                                val nextMap = progressMap + (currentOpenBook.id to updatedProgress)
                                progressMap = nextMap
                                savePersistedProgressMap(nextMap)

                                books = books.map { item ->
                                    if (item.id == currentOpenBook.id) {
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
                            onBack = { activeBookId = null },
                        )
                    } else {
                        val navItems = remember {
                            listOf(
                                CapsuleNavItem("书架", MiuixReaderIcons.Bookshelf),
                                CapsuleNavItem("统计", MiuixReaderIcons.Stats),
                                CapsuleNavItem("设置", MiuixReaderIcons.Settings),
                            )
                        }
                        val sharedBackdrop = rememberLayerBackdrop()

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
                                        onOpenBook = { book ->
                                            statusMessage = null
                                            activeBookId = book.id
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
                                            // Interface hook reserved for M4 dav4kmp <-> legado-with-MD3 WebDAV sync
                                            val remoteFile = book.toLegadoProgress().remoteFileName()
                                            statusMessage = "WebDAV 同步接口已就绪 ($remoteFile)，将在 M4 实装"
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
                                        onUpdateSettings = { updateSettings(it) },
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
                blurRadius = 18f,
                blurEnabled = blurEnabled,
                elevation = 10.dp,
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
