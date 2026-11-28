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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import io.miuixreader.model.LegadoBookProgress
import io.miuixreader.model.LocalBook
import io.miuixreader.platform.ImportedBookFile
import io.miuixreader.platform.PlatformBridge
import io.miuixreader.ui.icons.MiuixReaderIcons
import io.miuixreader.ui.miuix.CapsuleNavItem
import io.miuixreader.ui.miuix.GlassHighlightSize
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

    // HyperOS nonlinear book open/close animation state
    var targetOpenBookId by remember { mutableStateOf<String?>(null) }
    var presentedBookId by remember { mutableStateOf<String?>(null) }
    var launchCoverRect by remember { mutableStateOf<Rect?>(null) }
    val bookOpenAnim = remember { Animatable(0f) }

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(targetOpenBookId) {
        if (targetOpenBookId != null) {
            presentedBookId = targetOpenBookId
            bookOpenAnim.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.85f, stiffness = 285f),
            )
        } else if (presentedBookId != null) {
            bookOpenAnim.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 0.88f, stiffness = 390f),
            )
            presentedBookId = null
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
                val cleanTitle = file.fileName.substringBeforeLast('.')
                val id = "local-${file.fileName}"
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

                // Layer 1: Home (Bookshelf / Stats / Settings) with HyperOS launcher recede + blur during book launch/close
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val p = bookOpenAnim.value.coerceIn(0f, 1f)
                            if (p > 0.001f && p < 0.998f) {
                                val bgScale = lerp(1.0f, 0.91f, p)
                                scaleX = bgScale
                                scaleY = bgScale
                                if (settings.enableSoftGlowBlur) {
                                    val blurPx = (p * 12f * this.density).coerceAtLeast(0f)
                                    renderEffect = if (blurPx > 0.5f) {
                                        BlurEffect(blurPx, blurPx, TileMode.Clamp)
                                    } else {
                                        null
                                    }
                                }
                            } else if (p >= 0.998f) {
                                // Completely covered by opaque reader — disable blur effect for pure 60fps reading
                                renderEffect = null
                                alpha = 0f
                            } else {
                                renderEffect = null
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

                // Layer 2: Subtle depth dimming scrim over Bookshelf during open/close transition
                if (presentedBook != null) {
                    val clipPathObj = remember { Path() }
                    val coverTint = Color(presentedBook.coverTintHex)

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val p = bookOpenAnim.value.coerceIn(0f, 1f)
                                alpha = if (p < 0.998f) p * 0.34f else 0f
                            }
                            .background(Color.Black),
                    )

                    // Layer 3: Reader with HyperOS Nonlinear Rounded-Rect Mask Reveal / Collapse from Cover Bounds
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .drawWithContent {
                                val p = bookOpenAnim.value.coerceIn(0f, 1f)
                                if (p >= 0.998f) {
                                    // Fully open: zero clipping/transform overhead for native 60fps reading
                                    drawContent()
                                    return@drawWithContent
                                }
                                if (p <= 0.002f) return@drawWithContent

                                val fallbackW = rootWidthPx * 0.28f
                                val fallbackH = fallbackW / 0.69f
                                val startRect = launchCoverRect ?: Rect(
                                    left = (rootWidthPx - fallbackW) / 2f,
                                    top = (rootHeightPx - fallbackH) / 2f,
                                    right = (rootWidthPx + fallbackW) / 2f,
                                    bottom = (rootHeightPx + fallbackH) / 2f,
                                )

                                // Dual curves: position leads slightly ahead of size for organic HyperOS app launch arc
                                val posP = HyperOsMotion.AppLaunchPosEasing.transform(p)
                                val curW = lerp(startRect.width.coerceAtLeast(48f), size.width, p)
                                val curH = lerp(startRect.height.coerceAtLeast(64f), size.height, p)
                                val curCx = lerp(startRect.center.x, size.width / 2f, posP)
                                val curCy = lerp(startRect.center.y, size.height / 2f, posP)
                                val curLeft = curCx - curW / 2f
                                val curTop = curCy - curH / 2f
                                val curCorner = lerp(13.dp.toPx(), 0f, p)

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
                                    // Smoothly scale reader content into the expanding mask window
                                    val sx = (curW / size.width.coerceAtLeast(1f)).coerceAtLeast(0.05f)
                                    val sy = (curH / size.height.coerceAtLeast(1f)).coerceAtLeast(0.05f)
                                    withTransform({
                                        translate(left = curLeft, top = curTop)
                                        scale(scaleX = sx, scaleY = sy, pivot = Offset.Zero)
                                    }) {
                                        this@drawWithContent.drawContent()
                                    }

                                    // Brief cover-color morph veil at start of open / end of close
                                    val veilAlpha = ((1f - p / 0.36f).coerceIn(0f, 1f)) * 0.88f
                                    if (veilAlpha > 0.01f) {
                                        drawRect(
                                            color = coverTint.copy(alpha = veilAlpha),
                                            topLeft = Offset(curLeft, curTop),
                                            size = Size(curW, curH),
                                        )
                                    }
                                }
                            },
                    ) {
                        TxtReaderScreen(
                            book = presentedBook,
                            settings = settings,
                            isLandscape16x9 = isLandscape16x9,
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
                blurRadius = 22f,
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
