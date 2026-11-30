@file:OptIn(ExperimentalFoundationApi::class)

package io.miuixreader.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.miuixreader.engine.reader.BookCoverCache
import io.miuixreader.model.BookFormat
import io.miuixreader.model.LocalBook
import io.miuixreader.platform.PlatformBridge
import io.miuixreader.ui.icons.MiuixReaderIcons
import io.miuixreader.ui.miuix.HyperOsMotion
import io.miuixreader.ui.miuix.MiuixGlassHighlightButton
import io.miuixreader.ui.miuix.MiuixGlassListPopup
import io.miuixreader.ui.miuix.MiuixMorphingTopBar
import io.miuixreader.ui.miuix.MiuixSegmentedTabs
import io.miuixreader.ui.miuix.refinedCoverColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.PopupPositionProvider
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun BookshelfScreen(
    books: List<LocalBook>,
    isLandscape16x9: Boolean,
    gridLayout: Boolean,
    sortMode: Int,
    blurEnabled: Boolean,
    statusMessage: String?,
    sharedBackdrop: LayerBackdrop?,
    hiddenBookId: String? = null,
    onBookCoverRectChanged: (String, Rect) -> Unit = { _, _ -> },
    onToggleLayout: () -> Unit,
    onChangeSortMode: (Int) -> Unit,
    onImportBook: () -> Unit,
    onOpenBook: (LocalBook, Rect?) -> Unit,
    onTogglePin: (LocalBook) -> Unit,
    onToggleFavorite: (LocalBook) -> Unit,
    onSyncBookWebDav: (LocalBook) -> Unit,
    onUploadBookWebDav: (LocalBook) -> Unit,
    onPickCustomCover: (LocalBook) -> Unit = {},
    onUseSourceCover: (LocalBook) -> Unit = {},
    onResetCover: (LocalBook) -> Unit = {},
    onDeleteBook: (LocalBook) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tabs = listOf("全部", "收藏", "在读", "未读")
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showSortPopup by remember { mutableStateOf(false) }
    var longPressedBook by remember { mutableStateOf<LocalBook?>(null) }
    var showCoverSubMenu by remember { mutableStateOf(false) }

    val localBackdrop = sharedBackdrop ?: rememberLayerBackdrop()
    val density = LocalDensity.current
    val collapseRangePx = with(density) { 42.dp.toPx() }
    val statusBarTopDp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottomDp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val gridState = rememberLazyGridState()
    val listState = rememberLazyListState()

    val rawCollapseFraction by remember(gridLayout) {
        derivedStateOf {
            val firstIdx = if (gridLayout) gridState.firstVisibleItemIndex else listState.firstVisibleItemIndex
            val offsetPx = if (gridLayout) gridState.firstVisibleItemScrollOffset else listState.firstVisibleItemScrollOffset
            if (firstIdx > 0) 1f else (offsetPx / collapseRangePx).coerceIn(0f, 1f)
        }
    }

    val isScrolling by remember(gridLayout) {
        derivedStateOf { if (gridLayout) gridState.isScrollInProgress else listState.isScrollInProgress }
    }
    var settledSnap by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(isScrolling, rawCollapseFraction) {
        if (isScrolling) {
            settledSnap = null
        } else if (rawCollapseFraction in 0.05f..0.95f) {
            settledSnap = if (rawCollapseFraction >= 0.36f) 1f else 0f
        } else {
            settledSnap = null
        }
    }
    val effectiveCollapseFraction = settledSnap ?: rawCollapseFraction

    val sortedBooks = remember(books, sortMode) {
        val base = when (sortMode) {
            1 -> books.sortedBy { it.name.lowercase() }
            2 -> books.sortedByDescending { it.progressPercent }
            else -> books.sortedByDescending { it.durChapterTime }
        }
        base.sortedByDescending { it.isPinned }
    }

    fun filterForTab(tab: Int): List<LocalBook> = when (tab) {
        1 -> sortedBooks.filter { it.isFavorite }
        2 -> sortedBooks.filter { it.durChapterIndex > 0 || it.durChapterPos > 0 }
        3 -> sortedBooks.filter { it.durChapterIndex == 0 && it.durChapterPos == 0 }
        else -> sortedBooks
    }

    val topContentPadding = statusBarTopDp + 104.dp
    val bottomContentPadding = if (isLandscape16x9) 64.dp else 180.dp

    Box(modifier = modifier.fillMaxSize()) {
        // Opaque background INSIDE layerBackdrop guarantees true progressive Gaussian blur with zero color blocks
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(localBackdrop)
                .background(MiuixTheme.colorScheme.background),
        ) {
            if (gridLayout) {
                val columns = if (isLandscape16x9) 5 else 3
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(columns),
                    contentPadding = PaddingValues(
                        start = 12.dp,
                        end = 12.dp,
                        top = topContentPadding,
                        bottom = bottomContentPadding,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(11.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    item(key = "__tabs__", span = { GridItemSpan(maxLineSpan) }) {
                        MiuixSegmentedTabs(
                            tabs = tabs,
                            selectedIndex = selectedTab,
                            onSelected = { selectedTab = it },
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }

                    item(key = "__grid_body__", span = { GridItemSpan(maxLineSpan) }) {
                        AnimatedContent(
                            targetState = selectedTab,
                            transitionSpec = {
                                val dir = if (targetState > initialState) 1 else -1
                                (slideInHorizontally(tween(280, easing = HyperOsMotion.EaseOutQuint)) { dir * it / 3 } +
                                    fadeIn(tween(220, easing = HyperOsMotion.EaseOutQuint)))
                                    .togetherWith(
                                        slideOutHorizontally(tween(220, easing = HyperOsMotion.EaseOutQuint)) { -dir * it / 4 } +
                                            fadeOut(tween(150)),
                                    )
                            },
                            label = "bookshelfCategorySlide",
                        ) { tab ->
                            val tabBooks = filterForTab(tab)
                            if (tabBooks.isEmpty()) {
                                EmptyBookshelfCard(tab)
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                    tabBooks.chunked(columns).forEach { rowBooks ->
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(11.dp),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            rowBooks.forEach { book ->
                                                BookGridItem(
                                                    book = book,
                                                    isCoverHidden = book.id == hiddenBookId,
                                                    onCoverRectChanged = { rect -> onBookCoverRectChanged(book.id, rect) },
                                                    onClick = { coverRect -> onOpenBook(book, coverRect) },
                                                    onLongClick = {
                                                        PlatformBridge.hapticMedium()
                                                        longPressedBook = book
                                                    },
                                                    modifier = Modifier.weight(1f),
                                                )
                                            }
                                            repeat(columns - rowBooks.size) {
                                                Spacer(modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(
                        start = 12.dp,
                        end = 12.dp,
                        top = topContentPadding,
                        bottom = bottomContentPadding,
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    item(key = "__tabs__") {
                        MiuixSegmentedTabs(
                            tabs = tabs,
                            selectedIndex = selectedTab,
                            onSelected = { selectedTab = it },
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }

                    item(key = "__list_body__") {
                        AnimatedContent(
                            targetState = selectedTab,
                            transitionSpec = {
                                val dir = if (targetState > initialState) 1 else -1
                                (slideInHorizontally(tween(280, easing = HyperOsMotion.EaseOutQuint)) { dir * it / 3 } +
                                    fadeIn(tween(220, easing = HyperOsMotion.EaseOutQuint)))
                                    .togetherWith(
                                        slideOutHorizontally(tween(220, easing = HyperOsMotion.EaseOutQuint)) { -dir * it / 4 } +
                                            fadeOut(tween(150)),
                                    )
                            },
                            label = "bookshelfListCategorySlide",
                        ) { tab ->
                            val tabBooks = filterForTab(tab)
                            if (tabBooks.isEmpty()) {
                                EmptyBookshelfCard(tab)
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    tabBooks.forEach { book ->
                                        BookListItem(
                                            book = book,
                                            isCoverHidden = book.id == hiddenBookId,
                                            onCoverRectChanged = { rect -> onBookCoverRectChanged(book.id, rect) },
                                            onClick = { coverRect -> onOpenBook(book, coverRect) },
                                            onLongClick = {
                                                PlatformBridge.hapticMedium()
                                                longPressedBook = book
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Velocity-Responsive Morphing Top Bar with High-Contrast Glass Highlight Buttons & Glass Sort Popup
        Box(modifier = Modifier.align(Alignment.TopCenter)) {
            MiuixMorphingTopBar(
                title = "书架",
                subtitle = if (statusMessage.isNullOrBlank()) "本地藏书 · 共 ${books.size} 本" else statusMessage,
                collapseFraction = effectiveCollapseFraction,
                isScrolling = isScrolling,
                backdrop = localBackdrop,
                blurEnabled = blurEnabled,
                actions = {
                    Box {
                        MiuixGlassHighlightButton(
                            icon = MiuixReaderIcons.SortMenu,
                            contentDescription = "排序与视图",
                            backdrop = localBackdrop,
                            blurEnabled = blurEnabled,
                            highlighted = false,
                            onClick = { showSortPopup = !showSortPopup },
                        )
                        val menuOptions = listOf(
                            "按最近阅读排序",
                            "按书名排序",
                            "按阅读进度排序",
                            if (gridLayout) "切换为紧凑列表" else "切换为封面网格",
                        )
                        MiuixGlassListPopup(
                            show = showSortPopup,
                            items = menuOptions,
                            selectedIndex = sortMode,
                            backdrop = localBackdrop,
                            blurEnabled = blurEnabled,
                            alignment = PopupPositionProvider.Align.TopEnd,
                            onDismissRequest = { showSortPopup = false },
                            onSelect = { idx ->
                                if (idx == 3) onToggleLayout() else onChangeSortMode(idx)
                            },
                        )
                    }

                    MiuixGlassHighlightButton(
                        icon = MiuixReaderIcons.Plus,
                        contentDescription = "导入本地书籍",
                        backdrop = localBackdrop,
                        blurEnabled = blurEnabled,
                        highlighted = false,
                        onClick = {
                            showSortPopup = false
                            onImportBook()
                        },
                    )
                },
            )
        }

        // Long-Press Book Action Sheet with smooth AnimatedContent sub-page for Cover Settings
        val targetBook = longPressedBook
        OverlayBottomSheet(
            show = targetBook != null,
            title = if (showCoverSubMenu) "封面设置 · ${targetBook?.name.orEmpty()}" else (targetBook?.name ?: "书籍操作"),
            insideMargin = DpSize(16.dp, 0.dp),
            defaultWindowInsetsPadding = false,
            onDismissRequest = {
                longPressedBook = null
                showCoverSubMenu = false
            },
        ) {
            if (targetBook != null) {
                AnimatedContent(
                    targetState = showCoverSubMenu,
                    transitionSpec = {
                        val dir = if (targetState) 1 else -1
                        (slideInHorizontally(tween(260, easing = HyperOsMotion.EaseOutQuint)) { dir * it / 3 } +
                            fadeIn(tween(220, easing = HyperOsMotion.EaseOutQuint)))
                            .togetherWith(
                                slideOutHorizontally(tween(200, easing = HyperOsMotion.EaseOutQuint)) { -dir * it / 4 } +
                                    fadeOut(tween(150)),
                            )
                    },
                    label = "bookActionSubMenu",
                ) { inCoverMenu ->
                    if (!inCoverMenu) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = navBarBottomDp + 24.dp),
                        ) {
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column {
                                    ArrowPreference(
                                        title = if (targetBook.isPinned) "取消置顶" else "置顶书籍",
                                        summary = if (targetBook.isPinned) "恢复按当前排序规则排列" else "将本书固定在书架最前方",
                                        onClick = {
                                            PlatformBridge.hapticLight()
                                            onTogglePin(targetBook)
                                            longPressedBook = null
                                        },
                                    )
                                    ArrowPreference(
                                        title = if (targetBook.isFavorite) "取消收藏" else "加入收藏",
                                        summary = if (targetBook.isFavorite) "从「收藏」分组移除" else "标记星标并在「收藏」分类中快速访问",
                                        onClick = {
                                            PlatformBridge.hapticLight()
                                            onToggleFavorite(targetBook)
                                            longPressedBook = null
                                        },
                                    )
                                    ArrowPreference(
                                        title = "封面设置",
                                        summary = "使用书源封面、从相册自选图片或恢复精装封面",
                                        onClick = {
                                            PlatformBridge.hapticLight()
                                            showCoverSubMenu = true
                                        },
                                    )
                                    ArrowPreference(
                                        title = "主动同步进度",
                                        summary = "双向比对云端进度并更新至最新章节",
                                        onClick = {
                                            PlatformBridge.hapticLight()
                                            onSyncBookWebDav(targetBook)
                                            longPressedBook = null
                                        },
                                    )
                                    if (targetBook.filePath != null) {
                                        ArrowPreference(
                                            title = "上传本书到云端 books/",
                                            summary = "备份本地书籍文件至 WebDAV 目录",
                                            onClick = {
                                                PlatformBridge.hapticLight()
                                                onUploadBookWebDav(targetBook)
                                                longPressedBook = null
                                            },
                                        )
                                    }
                                }
                            }

                            Card(modifier = Modifier.fillMaxWidth()) {
                                ArrowPreference(
                                    title = "删除书籍",
                                    summary = if (targetBook.filePath != null) "移出书架并删除本地沙盒原文件" else "从书架移除本书",
                                    onClick = {
                                        PlatformBridge.hapticMedium()
                                        onDeleteBook(targetBook)
                                        longPressedBook = null
                                    },
                                )
                            }
                        }
                    } else {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = navBarBottomDp + 24.dp),
                        ) {
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column {
                                    ArrowPreference(
                                        title = "使用书源封面",
                                        summary = if (!targetBook.coverUrl.isNullOrBlank()) {
                                            "拉取并应用当前书源提供的封面图片"
                                        } else {
                                            "自动从书源拉取本书封面并应用"
                                        },
                                        onClick = {
                                            PlatformBridge.hapticLight()
                                            onUseSourceCover(targetBook)
                                            showCoverSubMenu = false
                                            longPressedBook = null
                                        },
                                    )
                                    ArrowPreference(
                                        title = "从相册选择自定义封面",
                                        summary = "打开系统相册选取任意图片设为封面",
                                        onClick = {
                                            PlatformBridge.hapticLight()
                                            onPickCustomCover(targetBook)
                                            showCoverSubMenu = false
                                            longPressedBook = null
                                        },
                                    )
                                    ArrowPreference(
                                        title = "恢复默认精装封面",
                                        summary = "清除自定义图片，恢复莫兰迪精装封面",
                                        onClick = {
                                            PlatformBridge.hapticLight()
                                            onResetCover(targetBook)
                                            showCoverSubMenu = false
                                            longPressedBook = null
                                        },
                                    )
                                }
                            }
                            Card(modifier = Modifier.fillMaxWidth()) {
                                ArrowPreference(
                                    title = "返回上一级",
                                    summary = "回到书籍操作菜单",
                                    onClick = {
                                        PlatformBridge.hapticLight()
                                        showCoverSubMenu = false
                                    },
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
private fun EmptyBookshelfCard(tab: Int) {
    val msg = when (tab) {
        1 -> "长按任意书籍封面即可加入收藏"
        2 -> "开始阅读任意书籍后会出现在这里"
        3 -> "所有书籍都已翻阅过"
        else -> "点击右上角「+」导入本地 TXT / EPUB"
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 56.dp),
    ) {
        Card {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 22.dp),
            ) {
                Text(
                    text = "暂无书籍",
                    style = MiuixTheme.textStyles.title3,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = msg,
                    fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}

@Composable
private fun BookGridItem(
    book: LocalBook,
    isCoverHidden: Boolean,
    onCoverRectChanged: (Rect) -> Unit,
    onClick: (Rect?) -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (coverTopColor, coverBottomColor) = remember(book.coverTintHex, book.id) {
        refinedCoverColors(book.coverTintHex, book.id)
    }
    val coverShape = RoundedCornerShape(13.dp)
    var coverBounds by remember { mutableStateOf<Rect?>(null) }
    val coverVer = BookCoverCache.version
    var coverBitmap by remember(book.id, book.filePath, book.coverUrl, coverVer) {
        mutableStateOf<ImageBitmap?>(BookCoverCache.getBitmap(book.id))
    }
    LaunchedEffect(book.id, book.filePath, book.coverUrl, coverVer) {
        val (checked, cached) = BookCoverCache.getIfChecked(book.id)
        if (checked) {
            coverBitmap = cached
        } else {
            coverBitmap = BookCoverCache.loadBookCover(book)
        }
    }

    Column(
        modifier = modifier
            .combinedClickable(
                onClick = {
                    PlatformBridge.hapticLight()
                    onClick(coverBounds)
                },
                onLongClick = onLongClick,
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.69f)
                .onGloballyPositioned { coords ->
                    val rect = coords.boundsInWindow()
                    if (rect.width > 1f && rect.height > 1f) {
                        coverBounds = rect
                        onCoverRectChanged(rect)
                    }
                }
                .graphicsLayer {
                    alpha = if (isCoverHidden) 0f else 1f
                }
                .shadow(
                    elevation = 7.dp,
                    shape = coverShape,
                    ambientColor = Color.Black.copy(alpha = 0.24f),
                    spotColor = Color.Black.copy(alpha = 0.24f),
                )
                .clip(coverShape)
                .background(
                    Brush.linearGradient(
                        listOf(coverTopColor, coverBottomColor),
                    ),
                ),
        ) {
            if (coverBitmap == null) {
                // Subtle hardcover linen book-spine crease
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
                    bitmap = coverBitmap!!,
                    contentDescription = book.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                // Subtle bottom scrim keeps progress pill crisp over bright cover art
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
                            .background(Color.Black.copy(alpha = 0.32f))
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

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = book.name,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = book.durChapterTitle.ifBlank { "共 ${book.totalChapters} 章" },
            fontSize = 10.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun BookListItem(
    book: LocalBook,
    isCoverHidden: Boolean,
    onCoverRectChanged: (Rect) -> Unit,
    onClick: (Rect?) -> Unit,
    onLongClick: () -> Unit,
) {
    val (coverTopColor, coverBottomColor) = remember(book.coverTintHex, book.id) {
        refinedCoverColors(book.coverTintHex, book.id)
    }
    var thumbBounds by remember { mutableStateOf<Rect?>(null) }
    val coverVer = BookCoverCache.version
    var coverBitmap by remember(book.id, book.filePath, book.coverUrl, coverVer) {
        mutableStateOf<ImageBitmap?>(BookCoverCache.getBitmap(book.id))
    }
    LaunchedEffect(book.id, book.filePath, book.coverUrl, coverVer) {
        val (checked, cached) = BookCoverCache.getIfChecked(book.id)
        if (checked) {
            coverBitmap = cached
        } else {
            coverBitmap = BookCoverCache.loadBookCover(book)
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = {
                    PlatformBridge.hapticLight()
                    onClick(thumbBounds)
                },
                onLongClick = onLongClick,
            ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(width = 48.dp, height = 68.dp)
                    .onGloballyPositioned { coords ->
                        val rect = coords.boundsInWindow()
                        if (rect.width > 1f && rect.height > 1f) {
                            thumbBounds = rect
                            onCoverRectChanged(rect)
                        }
                    }
                    .graphicsLayer {
                        alpha = if (isCoverHidden) 0f else 1f
                    }
                    .shadow(4.dp, RoundedCornerShape(9.dp))
                    .clip(RoundedCornerShape(9.dp))
                    .background(Brush.linearGradient(listOf(coverTopColor, coverBottomColor))),
            ) {
                if (coverBitmap != null) {
                    Image(
                        bitmap = coverBitmap!!,
                        contentDescription = book.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text(
                        text = when {
                            book.isCloudPlaceholder -> "云端"
                            book.isOnlineBook -> "在线"
                            else -> book.format.badge
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    if (book.isPinned) {
                        Text(
                            text = "[顶]",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MiuixTheme.colorScheme.primary,
                        )
                    }
                    Text(
                        text = book.name,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (book.isFavorite) {
                        Icon(
                            imageVector = MiuixReaderIcons.StarFilled,
                            contentDescription = "已收藏",
                            tint = Color(0xFFF59E0B),
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "${book.author.ifBlank { "本地导入" }} · 共 ${book.totalChapters} 章",
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = book.durChapterTitle.ifBlank { "尚未开始阅读" },
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
