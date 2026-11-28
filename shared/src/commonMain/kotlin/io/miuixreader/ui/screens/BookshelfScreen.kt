package io.miuixreader.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.miuixreader.model.LocalBook
import io.miuixreader.ui.miuix.HyperOsMotion
import io.miuixreader.ui.miuix.MiuixAnchoredPopupMenu
import io.miuixreader.ui.miuix.MiuixProgressiveTopBar
import io.miuixreader.ui.miuix.hyperOsPressScale
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.TabRow
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.rememberTopAppBarState
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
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
    onToggleLayout: () -> Unit,
    onChangeSortMode: (Int) -> Unit,
    onImportBook: () -> Unit,
    onOpenBook: (LocalBook) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tabs = listOf("全部 (${books.size})", "在读", "未读")
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showSortPopup by remember { mutableStateOf(false) }

    val topBarState = rememberTopAppBarState()
    val scrollBehavior = MiuixScrollBehavior(topBarState)
    val localBackdrop = sharedBackdrop ?: rememberLayerBackdrop()

    val sortedBooks = remember(books, sortMode) {
        when (sortMode) {
            1 -> books.sortedBy { it.name.lowercase() }
            2 -> books.sortedByDescending { it.progressPercent }
            else -> books.sortedByDescending { it.durChapterTime }
        }
    }

    val filteredBooks = remember(sortedBooks, selectedTab) {
        when (selectedTab) {
            1 -> sortedBooks.filter { it.durChapterIndex > 0 || it.durChapterPos > 0 }
            2 -> sortedBooks.filter { it.durChapterIndex == 0 && it.durChapterPos == 0 }
            else -> sortedBooks
        }
    }

    val topContentPadding = if (isLandscape16x9) 96.dp else 132.dp
    val bottomContentPadding = if (isLandscape16x9) 24.dp else 94.dp

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.background)
            .nestedScroll(scrollBehavior.nestedScrollConnection),
    ) {
        // Scrollable content captured into LayerBackdrop for real Miuix progressive top/bottom blur
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(localBackdrop),
        ) {
            AnimatedContent(
                targetState = Pair(selectedTab, gridLayout),
                transitionSpec = {
                    (fadeIn(tween(220, easing = HyperOsMotion.EaseOutQuint)) +
                        slideInVertically(tween(240, easing = HyperOsMotion.EaseOutQuint)) { it / 20 })
                        .togetherWith(fadeOut(tween(150)))
                },
                label = "bookshelfTabTransition",
            ) { (_, isGrid) ->
                if (filteredBooks.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = topContentPadding, bottom = bottomContentPadding, start = 24.dp, end = 24.dp),
                        contentAlignment = Alignment.Center,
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
                                    text = "点击右上角「+ 导入」选取本地 TXT / EPUB",
                                    fontSize = 13.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        }
                    }
                } else if (isGrid) {
                    val columns = if (isLandscape16x9) 5 else 3
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(columns),
                        contentPadding = PaddingValues(
                            start = 12.dp,
                            end = 12.dp,
                            top = topContentPadding,
                            bottom = bottomContentPadding,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(11.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(filteredBooks, key = { it.id }) { book ->
                            BookGridItem(
                                book = book,
                                onClick = { onOpenBook(book) },
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(
                            start = 12.dp,
                            end = 12.dp,
                            top = topContentPadding,
                            bottom = bottomContentPadding,
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(filteredBooks, key = { it.id }) { book ->
                            BookListItem(
                                book = book,
                                onClick = { onOpenBook(book) },
                            )
                        }
                    }
                }
            }
        }

        // Miuix Progressive Blur Collapsing Top Bar + Companion Tabs
        Column(modifier = Modifier.align(Alignment.TopCenter)) {
            MiuixProgressiveTopBar(
                title = "书架",
                subtitle = if (statusMessage.isNullOrBlank()) "本地藏书 · SE 3" else statusMessage,
                backdrop = localBackdrop,
                scrollBehavior = scrollBehavior,
                blurEnabled = blurEnabled,
                actions = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(end = 12.dp),
                    ) {
                        TopBarActionPill(
                            label = if (gridLayout) "排序" else "列表",
                            onClick = { showSortPopup = !showSortPopup },
                        )
                        TopBarActionPill(
                            label = "+ 导入",
                            highlighted = true,
                            onClick = {
                                showSortPopup = false
                                onImportBook()
                            },
                        )
                    }
                },
                bottomContent = {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        TabRow(
                            tabs = tabs,
                            selectedTabIndex = selectedTab,
                            onTabSelected = { selectedTab = it },
                        )
                    }
                },
            )
        }

        // Dismiss scrim when anchored popup is open
        if (showSortPopup) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { showSortPopup = false },
            )
        }

        // Miuix Anchored Popup List for sort & layout toggle
        MiuixAnchoredPopupMenu(
            expanded = showSortPopup,
            items = listOf(
                "按最近阅读排序",
                "按书名排序",
                "按阅读进度排序",
                if (gridLayout) "切换为紧凑列表视图" else "切换为 3 列封面网格",
            ),
            selectedIndex = sortMode,
            backdrop = localBackdrop,
            blurEnabled = blurEnabled,
            onDismiss = { showSortPopup = false },
            onSelect = { idx ->
                if (idx == 3) {
                    onToggleLayout()
                } else {
                    onChangeSortMode(idx)
                }
            },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 68.dp, end = 14.dp),
        )
    }
}

@Composable
private fun TopBarActionPill(
    label: String,
    highlighted: Boolean = false,
    onClick: () -> Unit,
) {
    val bg = if (highlighted) {
        MiuixTheme.colorScheme.primary
    } else {
        MiuixTheme.colorScheme.surfaceContainer
    }
    val fg = if (highlighted) {
        MiuixTheme.colorScheme.onPrimary
    } else {
        MiuixTheme.colorScheme.onSurface
    }
    Box(
        modifier = Modifier
            .hyperOsPressScale(pressedScale = 0.93f, onClick = onClick)
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = fg,
        )
    }
}

@Composable
private fun BookGridItem(
    book: LocalBook,
    onClick: () -> Unit,
) {
    val baseTint = Color(book.coverTintHex)
    val coverShape = RoundedCornerShape(13.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .hyperOsPressScale(pressedScale = 0.955f, onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.69f)
                .shadow(
                    elevation = 8.dp,
                    shape = coverShape,
                    ambientColor = baseTint.copy(alpha = 0.35f),
                    spotColor = Color.Black.copy(alpha = 0.25f),
                )
                .clip(coverShape)
                .background(
                    Brush.linearGradient(
                        listOf(
                            baseTint,
                            baseTint.copy(alpha = 0.86f),
                            baseTint.copy(alpha = 0.72f),
                        ),
                    ),
                )
                .border(
                    width = 0.75.dp,
                    brush = Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.36f), Color.Transparent),
                    ),
                    shape = coverShape,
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

            // Progress capsule + subtle bottom progress track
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
    onClick: () -> Unit,
) {
    val baseTint = Color(book.coverTintHex)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .hyperOsPressScale(pressedScale = 0.975f, onClick = onClick),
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
                    .shadow(4.dp, RoundedCornerShape(9.dp))
                    .clip(RoundedCornerShape(9.dp))
                    .background(baseTint),
            ) {
                Text(
                    text = book.format.badge,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = book.name,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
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
