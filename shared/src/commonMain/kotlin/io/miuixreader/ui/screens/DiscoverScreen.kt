@file:OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)

package io.miuixreader.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.miuixreader.engine.reader.BookCoverCache
import io.miuixreader.engine.source.BookSourceEngine
import io.miuixreader.engine.sync.BookFilenameParser
import io.miuixreader.model.LegadoBookSource
import io.miuixreader.model.LocalBook
import io.miuixreader.model.OnlineChapter
import io.miuixreader.model.OnlineSearchBook
import io.miuixreader.platform.PlatformBridge
import io.miuixreader.ui.icons.MiuixReaderIcons
import io.miuixreader.ui.miuix.HyperOsMotion
import io.miuixreader.ui.miuix.MiuixMorphingTopBar
import io.miuixreader.ui.miuix.MiuixVerticalFastScroller
import io.miuixreader.ui.miuix.hyperOsPressScale
import io.miuixreader.ui.miuix.refinedCoverColors
import io.miuixreader.ui.theme.ReaderSettings
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.theme.MiuixTheme

private const val PREF_KEY_SEARCH_HISTORY = "miuix_reader_search_history_v1"

private val DiscoverJson = Json { ignoreUnknownKeys = true }

private data class AggregatedSearchBook(
    val key: String,
    val name: String,
    val author: String,
    val kind: String,
    val lastChapter: String,
    val intro: String,
    val coverUrl: String?,
    val bestSourceOrder: Int,
    val origins: List<OnlineSearchBook>,
) {
    val primary: OnlineSearchBook get() = origins.first()
}

private enum class DetailSheetView {
    DETAIL,
    TOC,
    SOURCES,
}

private fun loadSearchHistory(): List<String> {
    val raw = PlatformBridge.loadString(PREF_KEY_SEARCH_HISTORY) ?: return emptyList()
    return runCatching { DiscoverJson.decodeFromString<List<String>>(raw) }
        .getOrDefault(emptyList())
        .filter { it.isNotBlank() }
        .take(16)
}

private fun saveSearchHistory(list: List<String>) {
    runCatching {
        PlatformBridge.saveString(PREF_KEY_SEARCH_HISTORY, DiscoverJson.encodeToString(list.take(16)))
    }
}

private fun normalizeAuthorKey(author: String): String {
    return author.trim()
        .replace(Regex("[\\s·•・\\-_()（）\\[\\]【】作者：:著]+"), "")
        .lowercase()
}

/**
 * Mirrors Android legado-with-MD3 `SearchModel` + `SearchBook` exact merge & ranking algorithm:
 * 1. Precision filter (`precisionSearch`): keeps only hits where name or author contains keyword.
 * 2. Deduplicates same book across sources by normalized `name + author` (merging blank-author hits).
 * 3. Tiered relevance score: exact name/author match (3) > prefix match (2) > contains (1) > other (0),
 *    then origin count descending, then Android `customOrder` ascending.
 */
private fun aggregateSearchResultsLegado(
    raw: List<OnlineSearchBook>,
    sourceOrderMap: Map<String, Int>,
    query: String,
    exactOnly: Boolean,
    sortBySourceCount: Boolean,
): List<AggregatedSearchBook> {
    if (raw.isEmpty()) return emptyList()

    val qTrim = query.trim()
    val qLower = qTrim.lowercase()
    val qKey = BookFilenameParser.normalizedTitleKey(qTrim)

    val groups = LinkedHashMap<String, MutableList<OnlineSearchBook>>()
    val titleToGroupKey = LinkedHashMap<String, String>()

    for (item in raw) {
        val cleanName = item.name.trim()
        if (cleanName.isEmpty()) continue
        val titleKey = BookFilenameParser.normalizedTitleKey(cleanName).ifBlank { cleanName.lowercase() }
        val authorKey = normalizeAuthorKey(item.author)

        if (exactOnly && qTrim.isNotEmpty()) {
            val matched = cleanName.contains(qTrim, ignoreCase = true) ||
                item.author.contains(qTrim, ignoreCase = true) ||
                (qKey.isNotEmpty() && titleKey.contains(qKey))
            if (!matched) continue
        }

        val groupKey = when {
            authorKey.isNotEmpty() -> {
                val exactKey = "$titleKey|$authorKey"
                val existingBlankKey = "$titleKey|"
                if (exactKey in groups) {
                    exactKey
                } else if (existingBlankKey in groups) {
                    val migrated = groups.remove(existingBlankKey) ?: mutableListOf()
                    groups[exactKey] = migrated
                    titleToGroupKey[titleKey] = exactKey
                    exactKey
                } else {
                    if (titleKey !in titleToGroupKey) {
                        titleToGroupKey[titleKey] = exactKey
                    }
                    exactKey
                }
            }

            else -> titleToGroupKey[titleKey] ?: "$titleKey|".also { titleToGroupKey[titleKey] = it }
        }

        val bucket = groups.getOrPut(groupKey) { mutableListOf() }
        val originKey = "${item.sourceUrl}|${item.bookUrl}"
        if (bucket.none { "${it.sourceUrl}|${it.bookUrl}" == originKey }) {
            bucket.add(item)
        }
    }

    val aggregated = groups.map { (key, origins) ->
        // Order origins inside one book by source customOrder first, then metadata richness
        val sortedOrigins = origins.sortedWith(
            compareBy<OnlineSearchBook> { sourceOrderMap[it.sourceUrl] ?: Int.MAX_VALUE }
                .thenByDescending { !it.coverUrl.isNullOrBlank() }
                .thenByDescending { it.intro.length.coerceAtMost(80) }
                .thenByDescending { it.lastChapter.isNotBlank() },
        )
        val bestName = sortedOrigins.first().name.trim()
        val bestAuthor = sortedOrigins.firstOrNull { it.author.isNotBlank() }?.author?.trim().orEmpty()
        val bestKind = sortedOrigins.firstOrNull { it.kind.isNotBlank() }?.kind?.trim().orEmpty()
        val bestLastChapter = sortedOrigins.firstOrNull { it.lastChapter.isNotBlank() }?.lastChapter?.trim().orEmpty()
        val bestIntro = sortedOrigins.maxByOrNull { it.intro.length }?.intro?.trim().orEmpty()
        val bestCover = sortedOrigins.firstOrNull { !it.coverUrl.isNullOrBlank() }?.coverUrl
        val bestOrder = sortedOrigins.minOfOrNull { sourceOrderMap[it.sourceUrl] ?: Int.MAX_VALUE } ?: Int.MAX_VALUE

        AggregatedSearchBook(
            key = key,
            name = bestName,
            author = bestAuthor,
            kind = bestKind,
            lastChapter = bestLastChapter,
            intro = bestIntro,
            coverUrl = bestCover,
            bestSourceOrder = bestOrder,
            origins = sortedOrigins,
        )
    }

    fun relevanceTier(book: AggregatedSearchBook): Int {
        if (qLower.isEmpty()) return 0
        val nameLower = book.name.lowercase()
        val authorLower = book.author.lowercase()
        val tk = BookFilenameParser.normalizedTitleKey(book.name)
        return when {
            nameLower == qLower || authorLower == qLower || (qKey.isNotEmpty() && tk == qKey) -> 3
            nameLower.startsWith(qLower) || authorLower.startsWith(qLower) -> 2
            nameLower.contains(qLower) || authorLower.contains(qLower) || (qKey.isNotEmpty() && tk.contains(qKey)) -> 1
            else -> 0
        }
    }

    return if (sortBySourceCount) {
        aggregated.sortedWith(
            compareByDescending<AggregatedSearchBook> { relevanceTier(it) }
                .thenByDescending { it.origins.size }
                .thenBy { it.bestSourceOrder }
                .thenByDescending { it.intro.isNotBlank() },
        )
    } else {
        aggregated.sortedWith(
            compareByDescending<AggregatedSearchBook> { relevanceTier(it) }
                .thenBy { it.bestSourceOrder },
        )
    }
}

private fun findMatchingShelfBook(
    shelfBooks: List<LocalBook>,
    bookName: String,
    author: String,
): LocalBook? {
    val targetTitle = BookFilenameParser.normalizedTitleKey(bookName)
    if (targetTitle.isBlank()) return null
    val targetAuthor = normalizeAuthorKey(author)
    return shelfBooks.firstOrNull { shelf ->
        val shelfTitle = BookFilenameParser.normalizedTitleKey(shelf.name)
        if (shelfTitle != targetTitle) {
            false
        } else {
            val shelfAuthor = normalizeAuthorKey(shelf.author)
            targetAuthor.isBlank() || shelfAuthor.isBlank() || shelfAuthor == targetAuthor
        }
    }
}

@Composable
fun DiscoverScreen(
    sources: List<LegadoBookSource>,
    shelfBooks: List<LocalBook> = emptyList(),
    settings: ReaderSettings,
    isLandscape16x9: Boolean,
    sharedBackdrop: LayerBackdrop?,
    autoSearchKeyword: String? = null,
    autoSearchToken: Int = 0,
    bindingCloudBookName: String? = null,
    onClearBindMode: () -> Unit = {},
    onNavigateToSourceSettings: () -> Unit = {},
    onAddOnlineBookToShelf: (OnlineSearchBook, Boolean) -> Unit,
    onRemoveBookFromShelf: (LocalBook) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val backdrop = sharedBackdrop ?: rememberLayerBackdrop()
    val density = LocalDensity.current
    val collapseRangePx = with(density) { 42.dp.toPx() }
    val statusBarTopDp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottomDp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val scope = rememberCoroutineScope()

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var lastSubmittedQuery by rememberSaveable { mutableStateOf("") }
    var exactSearchOnly by rememberSaveable { mutableStateOf(false) }
    var sortBySourceCount by rememberSaveable { mutableStateOf(true) }
    var searchHistory by remember { mutableStateOf(loadSearchHistory()) }
    var editingHistory by remember { mutableStateOf(false) }
    val isDark = MiuixTheme.colorScheme.background.red < 0.3f

    var searching by remember { mutableStateOf(false) }
    var searchedSourceCount by remember { mutableIntStateOf(0) }
    var totalSearchSourceCount by remember { mutableIntStateOf(0) }
    var rawSearchResults by remember { mutableStateOf<List<OnlineSearchBook>>(emptyList()) }
    var searchHint by remember { mutableStateOf<String?>(null) }
    var activeSearchJob by remember { mutableStateOf<Job?>(null) }
    var lastAutoSearchToken by rememberSaveable { mutableIntStateOf(0) }

    var selectedAggBook by remember { mutableStateOf<AggregatedSearchBook?>(null) }

    val sourceOrderMap = remember(sources) {
        sources.associate { it.bookSourceUrl to it.customOrder }
    }
    val readySourcesCount = remember(sources) {
        sources.count { it.enabled && it.isTextSource && !it.searchUrl.isNullOrBlank() }
    }

    val aggregatedResults = remember(rawSearchResults, sourceOrderMap, lastSubmittedQuery, exactSearchOnly, sortBySourceCount) {
        aggregateSearchResultsLegado(
            raw = rawSearchResults,
            sourceOrderMap = sourceOrderMap,
            query = lastSubmittedQuery,
            exactOnly = exactSearchOnly,
            sortBySourceCount = sortBySourceCount,
        )
    }

    val collapseFraction by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / collapseRangePx).coerceIn(0f, 1f)
        }
    }

    fun recordHistory(keyword: String) {
        val next = listOf(keyword) + searchHistory.filterNot { it.equals(keyword, ignoreCase = true) }
        val trimmed = next.take(16)
        searchHistory = trimmed
        saveSearchHistory(trimmed)
    }

    fun triggerSearch(overrideQuery: String? = null) {
        val q = (overrideQuery ?: searchQuery).trim()
        if (q.isEmpty()) return
        searchQuery = q
        lastSubmittedQuery = q
        recordHistory(q)
        if (readySourcesCount == 0) {
            searchHint = "尚未导入或启用书源，请前往「设置 -> 书源管理」导入书源"
            return
        }
        PlatformBridge.hapticLight()
        activeSearchJob?.cancel()
        rawSearchResults = emptyList()
        searchedSourceCount = 0
        totalSearchSourceCount = readySourcesCount.coerceAtMost(55)
        searching = true
        searchHint = "正在检索书源 (0 / $totalSearchSourceCount)…"
        activeSearchJob = scope.launch {
            val seen = LinkedHashSet<String>()
            val collected = mutableListOf<OnlineSearchBook>()
            BookSourceEngine.searchAllSources(
                sources = sources,
                keyword = q,
                onBatchResult = { batch ->
                    var added = false
                    for (item in batch) {
                        val key = "${item.sourceUrl}|${item.bookUrl}"
                        if (seen.add(key)) {
                            collected.add(item)
                            added = true
                        }
                    }
                    if (added) {
                        rawSearchResults = collected.toList()
                    }
                },
                onProgress = { done, total ->
                    searchedSourceCount = done
                    totalSearchSourceCount = total
                    val unique = aggregateSearchResultsLegado(
                        raw = collected,
                        sourceOrderMap = sourceOrderMap,
                        query = q,
                        exactOnly = exactSearchOnly,
                        sortBySourceCount = false,
                    ).size
                    searchHint = "已搜 $done / $total 源 · 聚合 $unique 本书"
                },
            )
            searching = false
            val finalUnique = aggregateSearchResultsLegado(
                raw = collected,
                sourceOrderMap = sourceOrderMap,
                query = q,
                exactOnly = exactSearchOnly,
                sortBySourceCount = false,
            ).size
            searchHint = if (collected.isEmpty()) {
                "未搜到《$q》，可换关键词或在「设置 -> 书源管理」导入更多书源"
            } else {
                "搜索完成：共聚合 $finalUnique 本书（来自 ${collected.size} 条书源结果）"
            }
        }
    }

    LaunchedEffect(autoSearchToken, autoSearchKeyword) {
        if (autoSearchToken > 0 && autoSearchToken != lastAutoSearchToken && !autoSearchKeyword.isNullOrBlank()) {
            lastAutoSearchToken = autoSearchToken
            searchQuery = autoSearchKeyword
            triggerSearch(autoSearchKeyword)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Non-scrolling outer backdrop wrapper locks top-bar blur 1:1 with scrolled list
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop)
                .background(MiuixTheme.colorScheme.background),
        ) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(
                    start = 12.dp,
                    end = 12.dp,
                    top = statusBarTopDp + 104.dp,
                    bottom = if (isLandscape16x9) 32.dp else 130.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                // Refined Legado Search Bar (matched 46dp height, IME Search action, tactile clear pill)
                item(key = "__search_bar__") {
                    val searchFieldBg = if (isDark) Color(0xFF1F222A) else Color.White
                    val searchFieldBorder = if (isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.07f)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .clip(RoundedCornerShape(15.dp))
                                .background(searchFieldBg)
                                .border(0.8.dp, searchFieldBorder, RoundedCornerShape(15.dp))
                                .padding(horizontal = 13.dp),
                        ) {
                            Icon(
                                imageVector = MiuixReaderIcons.Search,
                                contentDescription = null,
                                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier.size(17.dp),
                            )
                            Box(
                                contentAlignment = Alignment.CenterStart,
                                modifier = Modifier.weight(1f),
                            ) {
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = "搜索书名或作者…",
                                        fontSize = 14.sp,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.78f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(onSearch = { triggerSearch() }),
                                    textStyle = TextStyle(
                                        fontSize = 14.sp,
                                        color = MiuixTheme.colorScheme.onSurface,
                                    ),
                                    cursorBrush = SolidColor(MiuixTheme.colorScheme.primary),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            if (searchQuery.isNotEmpty()) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(MiuixTheme.colorScheme.onSurface.copy(alpha = if (isDark) 0.16f else 0.10f))
                                        .clickable {
                                            PlatformBridge.hapticLight()
                                            searchQuery = ""
                                            rawSearchResults = emptyList()
                                            searchHint = null
                                            activeSearchJob?.cancel()
                                            searching = false
                                        },
                                ) {
                                    Text(
                                        text = "×",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    )
                                }
                            }
                        }

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .height(46.dp)
                                .clip(RoundedCornerShape(15.dp))
                                .background(
                                    if (searching) Color(0xFFE05252) else MiuixTheme.colorScheme.primary,
                                )
                                .hyperOsPressScale(pressedScale = 0.94f, hapticOnTap = false) {
                                    if (searching) {
                                        PlatformBridge.hapticLight()
                                        activeSearchJob?.cancel()
                                        searching = false
                                        searchHint = "已停止搜索（已聚合 ${aggregatedResults.size} 本）"
                                    } else {
                                        triggerSearch()
                                    }
                                }
                                .padding(horizontal = 18.dp),
                        ) {
                            Text(
                                text = if (searching) "停止" else "搜索",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                            )
                        }
                    }
                }

                // Legado Search Filter & Sort Controls + Source Status Shortcut
                item(key = "__search_filters__") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                    ) {
                        SearchFilterChip(
                            label = "精确搜索",
                            selected = exactSearchOnly,
                            isDark = isDark,
                            onClick = {
                                PlatformBridge.hapticLight()
                                exactSearchOnly = !exactSearchOnly
                            },
                        )
                        SearchFilterChip(
                            label = "按来源数排序",
                            selected = sortBySourceCount,
                            isDark = isDark,
                            onClick = {
                                PlatformBridge.hapticLight()
                                sortBySourceCount = !sortBySourceCount
                            },
                        )
                        SearchFilterChip(
                            label = if (sources.isEmpty()) "导入书源 ▸" else "书源管理 ($readySourcesCount)",
                            selected = sources.isEmpty(),
                            isDark = isDark,
                            onClick = {
                                PlatformBridge.hapticLight()
                                onNavigateToSourceSettings()
                            },
                        )
                    }
                }

                // Streaming Search Progress Card with Miuix InfiniteProgressIndicator
                if (searching && totalSearchSourceCount > 0) {
                    item(key = "__search_progress__") {
                        val frac = (searchedSourceCount.toFloat() / totalSearchSourceCount.coerceAtLeast(1)).coerceIn(0.04f, 1f)
                        Column(
                            verticalArrangement = Arrangement.spacedBy(7.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isDark) Color(0xFF1C1F26) else Color.White)
                                .border(
                                    0.8.dp,
                                    if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f),
                                    RoundedCornerShape(14.dp),
                                )
                                .padding(horizontal = 13.dp, vertical = 10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                InfiniteProgressIndicator(
                                    color = MiuixTheme.colorScheme.primary,
                                    size = 15.dp,
                                    strokeWidth = 1.8.dp,
                                    orbitingDotSize = 1.8.dp,
                                )
                                Text(
                                    text = searchHint ?: "正在检索书源…",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MiuixTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = "${(frac * 100).toInt()}%",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MiuixTheme.colorScheme.primary,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.5.dp)
                                    .clip(CircleShape)
                                    .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.10f)),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(frac)
                                        .fillMaxHeight()
                                        .clip(CircleShape)
                                        .background(MiuixTheme.colorScheme.primary),
                                )
                            }
                        }
                    }
                } else if (!searchHint.isNullOrBlank()) {
                    item(key = "__search_hint__") {
                        Text(
                            text = searchHint!!,
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                }

                // Bind-mode banner when upgrading a cloud placeholder book via source search
                if (!bindingCloudBookName.isNullOrBlank()) {
                    item(key = "__bind_banner__") {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                            ) {
                                Text(
                                    text = "正在为《$bindingCloudBookName》匹配在线书源（选定后自动继承进度）",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color(0xFF10B981),
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = "取消",
                                    fontSize = 12.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    modifier = Modifier
                                        .clickable { onClearBindMode() }
                                        .padding(start = 10.dp),
                                )
                            }
                        }
                    }
                }

                // Empty-Source Guidance Card (redirects to Settings -> 书源管理)
                if (sources.isEmpty()) {
                    item(key = "__no_sources_card__") {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .hyperOsPressScale(pressedScale = 0.985f, hapticOnTap = true) {
                                    onNavigateToSourceSettings()
                                },
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 14.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "尚未导入书源",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MiuixTheme.colorScheme.onSurface,
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = "书源管理已移至「设置」，点击前往从坚果云备份或链接导入",
                                        fontSize = 12.sp,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    )
                                }
                                Text(
                                    text = "前往设置",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MiuixTheme.colorScheme.primary,
                                    modifier = Modifier.padding(start = 10.dp),
                                )
                            }
                        }
                    }
                }

                // Search History Section: Dynamic-Width Rounded-Rectangle Chip Controls in FlowRow
                if (aggregatedResults.isEmpty() && !searching && searchHistory.isNotEmpty()) {
                    item(key = "__search_history__") {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 14.dp),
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
                                        Text(
                                            text = "搜索历史",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MiuixTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = "${searchHistory.size}",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.8f),
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Text(
                                            text = if (editingHistory) "完成" else "管理",
                                            fontSize = 12.sp,
                                            fontWeight = if (editingHistory) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (editingHistory) MiuixTheme.colorScheme.primary
                                            else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                            modifier = Modifier
                                                .clickable {
                                                    PlatformBridge.hapticLight()
                                                    editingHistory = !editingHistory
                                                }
                                                .padding(horizontal = 4.dp, vertical = 2.dp),
                                        )
                                        Text(
                                            text = "清空",
                                            fontSize = 12.sp,
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                            modifier = Modifier
                                                .clickable {
                                                    PlatformBridge.hapticLight()
                                                    editingHistory = false
                                                    searchHistory = emptyList()
                                                    saveSearchHistory(emptyList())
                                                }
                                                .padding(horizontal = 4.dp, vertical = 2.dp),
                                        )
                                    }
                                }

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    searchHistory.forEach { kw ->
                                        SearchHistoryChip(
                                            keyword = kw,
                                            isDark = isDark,
                                            editing = editingHistory,
                                            onClick = {
                                                if (editingHistory) {
                                                    val next = searchHistory.filterNot { it == kw }
                                                    searchHistory = next
                                                    saveSearchHistory(next)
                                                    if (next.isEmpty()) editingHistory = false
                                                } else {
                                                    triggerSearch(kw)
                                                }
                                            },
                                            onLongClick = {
                                                PlatformBridge.hapticMedium()
                                                editingHistory = true
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else if (aggregatedResults.isEmpty() && !searching && searchHistory.isEmpty() && sources.isNotEmpty() && searchHint.isNullOrBlank()) {
                    item(key = "__search_empty_idle__") {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 56.dp, bottom = 24.dp),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(15.dp))
                                    .background(MiuixTheme.colorScheme.primary.copy(alpha = if (isDark) 0.16f else 0.10f)),
                            ) {
                                Icon(
                                    imageVector = MiuixReaderIcons.Search,
                                    contentDescription = null,
                                    tint = MiuixTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Text(
                                text = "全网多源聚合搜书",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "输入书名或作者，自动去重并按书源数量排序",
                                fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                    }
                }

                // Aggregated Deduplicated Search Results with Real Online Book Covers (Item 7 & Item 12)
                items(aggregatedResults, key = { it.key }) { agg ->
                    val onShelf = remember(shelfBooks, agg.name, agg.author) {
                        findMatchingShelfBook(shelfBooks, agg.name, agg.author) != null
                    }
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .hyperOsPressScale(pressedScale = 0.985f, hapticOnTap = true) {
                                selectedAggBook = agg
                            },
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                        ) {
                            OnlineBookCoverThumb(
                                name = agg.name,
                                author = agg.author,
                                coverUrl = agg.coverUrl,
                                referer = agg.primary.sourceUrl,
                                width = 56.dp,
                                height = 80.dp,
                                cornerRadius = 8.dp,
                            )

                            Column(
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = agg.name,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MiuixTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (onShelf) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(Color(0xFF10B981).copy(alpha = 0.16f))
                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                        ) {
                                            Text(
                                                text = "在书架",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color(0xFF10B981),
                                            )
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.14f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    ) {
                                        Text(
                                            text = if (agg.origins.size > 1) {
                                                "共 ${agg.origins.size} 源"
                                            } else {
                                                agg.primary.sourceName.take(8)
                                            },
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MiuixTheme.colorScheme.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }

                                val metaLine = buildString {
                                    append(agg.author.ifBlank { "未知作者" })
                                    if (agg.kind.isNotBlank()) {
                                        append(" · ")
                                        append(agg.kind)
                                    }
                                }
                                Text(
                                    text = metaLine,
                                    fontSize = 12.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )

                                if (agg.lastChapter.isNotBlank()) {
                                    Text(
                                        text = "最新 · ${agg.lastChapter}",
                                        fontSize = 11.sp,
                                        color = MiuixTheme.colorScheme.primary.copy(alpha = 0.90f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }

                                if (agg.intro.isNotBlank()) {
                                    Text(
                                        text = agg.intro.replace('\n', ' '),
                                        fontSize = 12.sp,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.86f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Top Miuix Dual-Fade Bar (Clean Search Title — BookSource Management moved to Settings)
        Box(modifier = Modifier.align(Alignment.TopCenter)) {
            MiuixMorphingTopBar(
                title = "搜索发现",
                subtitle = if (readySourcesCount > 0) "已就绪 $readySourcesCount 个书源 · 多源聚合" else "请前往「设置 -> 书源管理」导入书源",
                collapseFraction = collapseFraction,
                isScrolling = listState.isScrollInProgress,
                backdrop = backdrop,
                blurEnabled = settings.enableSoftGlowBlur,
            )
        }

        // Half-Sheet Book Detail Panel with High-Contrast Rounded-Rect Controls, Online Cover & Smooth Nonlinear Transitions
        val detailAgg = selectedAggBook
        OverlayBottomSheet(
            show = detailAgg != null,
            title = detailAgg?.name ?: "书籍详情",
            insideMargin = DpSize(16.dp, 0.dp),
            defaultWindowInsetsPadding = false,
            onDismissRequest = { selectedAggBook = null },
        ) {
            if (detailAgg != null) {
                val isDark = MiuixTheme.colorScheme.background.red < 0.3f
                var activeOriginIdx by remember(detailAgg.key) { mutableIntStateOf(0) }
                val activeOrigin = detailAgg.origins.getOrElse(activeOriginIdx) { detailAgg.primary }
                var enriched by remember(detailAgg.key, activeOrigin.bookUrl, activeOrigin.sourceUrl) {
                    mutableStateOf(activeOrigin)
                }
                var loadingInfo by remember(detailAgg.key, activeOrigin.bookUrl, activeOrigin.sourceUrl) {
                    mutableStateOf(true)
                }
                var refreshNonce by remember(detailAgg.key) { mutableIntStateOf(0) }
                var detailView by remember(detailAgg.key) { mutableStateOf(DetailSheetView.DETAIL) }

                var detailToc by remember(detailAgg.key, activeOrigin.bookUrl, activeOrigin.sourceUrl) {
                    mutableStateOf<List<OnlineChapter>>(emptyList())
                }
                var tocLoading by remember(detailAgg.key, activeOrigin.bookUrl, activeOrigin.sourceUrl) {
                    mutableStateOf(false)
                }
                var tocError by remember(detailAgg.key, activeOrigin.bookUrl, activeOrigin.sourceUrl) {
                    mutableStateOf<String?>(null)
                }

                val shelfMatch = remember(shelfBooks, detailAgg.name, detailAgg.author) {
                    findMatchingShelfBook(shelfBooks, detailAgg.name, detailAgg.author)
                }

                LaunchedEffect(activeOrigin.sourceUrl, activeOrigin.bookUrl, refreshNonce) {
                    loadingInfo = true
                    val src = sources.firstOrNull { it.bookSourceUrl == activeOrigin.sourceUrl }
                    if (src != null) {
                        val res = BookSourceEngine.fetchBookInfo(src, activeOrigin)
                        res.getOrNull()?.let { fetched ->
                            enriched = fetched.copy(
                                author = fetched.author.ifBlank { detailAgg.author },
                                kind = fetched.kind.ifBlank { detailAgg.kind },
                                lastChapter = fetched.lastChapter.ifBlank { detailAgg.lastChapter },
                                intro = fetched.intro.ifBlank { detailAgg.intro },
                                coverUrl = fetched.coverUrl?.takeIf { it.isNotBlank() } ?: detailAgg.coverUrl,
                            )
                        }
                    }
                    loadingInfo = false
                }

                fun ensureTocLoaded(forceRefresh: Boolean = false) {
                    if (tocLoading) return
                    if (!forceRefresh && detailToc.isNotEmpty()) return
                    val src = sources.firstOrNull { it.bookSourceUrl == enriched.sourceUrl }
                    if (src == null) {
                        tocError = "未找到对应书源配置"
                        return
                    }
                    tocLoading = true
                    tocError = null
                    scope.launch {
                        val cacheKey = BookSourceEngine.cacheKeyFor(enriched.sourceUrl, enriched.bookUrl)
                        val res = BookSourceEngine.fetchToc(
                            source = src,
                            bookUrl = enriched.bookUrl,
                            knownTocUrl = enriched.tocUrl,
                            cacheKey = cacheKey,
                        )
                        tocLoading = false
                        res.fold(
                            onSuccess = { chapters ->
                                detailToc = chapters
                                if (chapters.isEmpty()) tocError = "目录为空，可点击「换源」尝试其他来源"
                            },
                            onFailure = { err ->
                                tocError = err.message ?: "加载目录失败，可尝试换源"
                            },
                        )
                    }
                }

                // Item 3: Smooth HyperOS nonlinear directional transition (NEVER hard-cut!)
                AnimatedContent(
                    targetState = detailView,
                    transitionSpec = {
                        val goingDeeper = targetState != DetailSheetView.DETAIL
                        val dir = if (goingDeeper) 1 else -1
                        (slideInHorizontally(tween(280, easing = HyperOsMotion.EaseOutQuint)) { dir * it / 3 } +
                            fadeIn(tween(220, easing = HyperOsMotion.EaseOutQuint)) +
                            scaleIn(tween(280, easing = HyperOsMotion.EaseOutQuint), initialScale = 0.97f))
                            .togetherWith(
                                slideOutHorizontally(tween(210, easing = HyperOsMotion.EaseOutQuint)) { -dir * it / 4 } +
                                    fadeOut(tween(150)),
                            )
                    },
                    label = "detailSheetTransition",
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(if (isLandscape16x9) 0.84f else 0.72f),
                ) { viewMode ->
                    Column(modifier = Modifier.fillMaxSize()) {
                        when (viewMode) {
                            DetailSheetView.DETAIL -> {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .verticalScroll(rememberScrollState()),
                                ) {
                                    // Header with real Online Book Cover + Title / Author / Source / Kind Chips
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                                        verticalAlignment = Alignment.Top,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        OnlineBookCoverThumb(
                                            name = detailAgg.name,
                                            author = enriched.author.ifBlank { detailAgg.author },
                                            coverUrl = enriched.coverUrl ?: detailAgg.coverUrl,
                                            referer = activeOrigin.sourceUrl,
                                            width = 76.dp,
                                            height = 106.dp,
                                            cornerRadius = 11.dp,
                                        )

                                        Column(
                                            verticalArrangement = Arrangement.spacedBy(5.dp),
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Text(
                                                text = detailAgg.name,
                                                fontSize = 17.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MiuixTheme.colorScheme.onSurface,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = enriched.author.ifBlank { detailAgg.author.ifBlank { "未知作者" } },
                                                fontSize = 13.sp,
                                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                modifier = Modifier.clickable {
                                                    PlatformBridge.hapticLight()
                                                    detailView = DetailSheetView.SOURCES
                                                },
                                            ) {
                                                Text(
                                                    text = enriched.sourceName.ifBlank { activeOrigin.sourceName },
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = MiuixTheme.colorScheme.primary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false),
                                                )
                                                if (detailAgg.origins.size > 1) {
                                                    Text(
                                                        text = "· 共${detailAgg.origins.size}源 ▸",
                                                        fontSize = 11.sp,
                                                        color = MiuixTheme.colorScheme.primary.copy(alpha = 0.85f),
                                                    )
                                                }
                                            }
                                            val kindDisplay = enriched.kind.ifBlank { detailAgg.kind }
                                            if (kindDisplay.isNotBlank()) {
                                                val chipBg = if (isDark) Color(0xFF2D313B) else Color(0xFFECEEF3)
                                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    kindDisplay.split(',', '，', ' ', '|')
                                                        .map { it.trim() }
                                                        .filter { it.isNotBlank() }
                                                        .take(3)
                                                        .forEach { tag ->
                                                            Box(
                                                                modifier = Modifier
                                                                    .clip(RoundedCornerShape(7.dp))
                                                                    .background(chipBg)
                                                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                                                            ) {
                                                                Text(
                                                                    text = tag,
                                                                    fontSize = 11.sp,
                                                                    color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.82f),
                                                                )
                                                            }
                                                        }
                                                }
                                            }
                                        }
                                    }

                                    // Item 2: Redesigned High-Contrast Rounded-Rectangle Action Tiles (NOT circular!)
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        DetailActionTile(
                                            icon = if (shelfMatch != null) MiuixReaderIcons.Check else MiuixReaderIcons.Bookshelf,
                                            label = if (shelfMatch != null) "已在书架" else "加入书架",
                                            highlighted = shelfMatch != null,
                                            isDark = isDark,
                                            modifier = Modifier.weight(1f),
                                            onClick = {
                                                if (shelfMatch != null) {
                                                    onRemoveBookFromShelf(shelfMatch)
                                                } else {
                                                    onAddOnlineBookToShelf(enriched, false)
                                                }
                                            },
                                        )
                                        DetailActionTile(
                                            icon = MiuixReaderIcons.TocList,
                                            label = "查看目录",
                                            highlighted = false,
                                            isDark = isDark,
                                            modifier = Modifier.weight(1f),
                                            onClick = {
                                                detailView = DetailSheetView.TOC
                                                ensureTocLoaded(forceRefresh = false)
                                            },
                                        )
                                        DetailActionTile(
                                            icon = MiuixReaderIcons.SwitchSource,
                                            label = "换源(${detailAgg.origins.size})",
                                            highlighted = false,
                                            isDark = isDark,
                                            modifier = Modifier.weight(1f),
                                            onClick = {
                                                detailView = DetailSheetView.SOURCES
                                            },
                                        )
                                        DetailActionTile(
                                            icon = MiuixReaderIcons.Refresh,
                                            label = if (loadingInfo) "刷新中" else "刷新",
                                            highlighted = false,
                                            isDark = isDark,
                                            modifier = Modifier.weight(1f),
                                            onClick = {
                                                refreshNonce++
                                                detailToc = emptyList()
                                                ensureTocLoaded(forceRefresh = true)
                                            },
                                        )
                                    }

                                    // High-Contrast Reading Progress & Chapter Summary Card
                                    val infoCardBg = if (isDark) Color(0xFF282B33) else Color.White
                                    val infoCardBorder = if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f)
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(5.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(infoCardBg)
                                            .border(0.8.dp, infoCardBorder, RoundedCornerShape(14.dp))
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                    ) {
                                        if (shelfMatch != null && (shelfMatch.durChapterIndex > 0 || shelfMatch.durChapterTitle.isNotBlank())) {
                                            Text(
                                                text = "在读 · ${shelfMatch.durChapterTitle.ifBlank { "第 ${shelfMatch.durChapterIndex + 1} 章" }}",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MiuixTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        val latestText = detailToc.lastOrNull()?.title
                                            ?: enriched.lastChapter.ifBlank { detailAgg.lastChapter }
                                        if (latestText.isNotBlank()) {
                                            Text(
                                                text = "最新 · $latestText",
                                                fontSize = 12.sp,
                                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        val chapterCountPart = when {
                                            detailToc.isNotEmpty() -> "共 ${detailToc.size} 章"
                                            shelfMatch != null && shelfMatch.totalChapters > 1 -> "共 ${shelfMatch.totalChapters} 章"
                                            else -> "点击「查看目录」加载章节"
                                        }
                                        val readPart = if (shelfMatch != null && shelfMatch.durChapterIndex > 0) {
                                            " | 已读 ${shelfMatch.durChapterIndex + 1} 章"
                                        } else {
                                            " | 共 ${detailAgg.origins.size} 个书源"
                                        }
                                        Text(
                                            text = chapterCountPart + readPart,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = MiuixTheme.colorScheme.primary,
                                        )
                                    }

                                    // Book Intro Block
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 2.dp),
                                    ) {
                                        Text(
                                            text = "内容简介",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MiuixTheme.colorScheme.onSurface,
                                        )
                                        val introText = enriched.intro.ifBlank { detailAgg.intro }
                                        Text(
                                            text = when {
                                                introText.isNotBlank() -> introText
                                                loadingInfo -> "正在从当前书源拉取书籍简介与目录信息…"
                                                else -> "当前书源暂未提供简介，可点击「换源」或直接开始阅读。"
                                            },
                                            fontSize = 13.sp,
                                            lineHeight = 20.sp,
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                }

                                // Bottom Primary Reading CTA
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 10.dp, bottom = navBarBottomDp + 22.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(MiuixTheme.colorScheme.primary)
                                        .hyperOsPressScale(pressedScale = 0.97f, hapticOnTap = true) {
                                            onAddOnlineBookToShelf(enriched, true)
                                            selectedAggBook = null
                                        }
                                        .padding(vertical = 14.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            imageVector = MiuixReaderIcons.Bookshelf,
                                            contentDescription = null,
                                            tint = MiuixTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Text(
                                            text = if (shelfMatch != null && shelfMatch.durChapterIndex > 0) {
                                                "继续阅读"
                                            } else {
                                                "开始阅读"
                                            },
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MiuixTheme.colorScheme.onPrimary,
                                        )
                                    }
                                }
                            }

                            DetailSheetView.TOC -> {
                                val detailTocListState = rememberLazyListState()
                                val backPillBg = if (isDark) Color(0xFF2D313B) else Color.White

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 10.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(backPillBg)
                                            .border(
                                                0.8.dp,
                                                if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f),
                                                RoundedCornerShape(10.dp),
                                            )
                                            .hyperOsPressScale(pressedScale = 0.95f, hapticOnTap = true) {
                                                detailView = DetailSheetView.DETAIL
                                            }
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                    ) {
                                        Icon(
                                            imageVector = MiuixReaderIcons.BackChevron,
                                            contentDescription = "返回详情",
                                            tint = MiuixTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Text(
                                            text = "返回详情",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = MiuixTheme.colorScheme.onSurface,
                                        )
                                    }
                                    Text(
                                        text = if (tocLoading) "目录加载中…" else "共 ${detailToc.size} 章 · ${enriched.sourceName}",
                                        fontSize = 12.sp,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(start = 8.dp),
                                    )
                                }

                                if (!tocError.isNullOrBlank()) {
                                    Text(
                                        text = tocError!!,
                                        fontSize = 13.sp,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        modifier = Modifier.padding(vertical = 20.dp),
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .padding(bottom = navBarBottomDp + 18.dp),
                                ) {
                                    LazyColumn(
                                        state = detailTocListState,
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                        contentPadding = PaddingValues(bottom = 12.dp, end = 16.dp),
                                        modifier = Modifier.fillMaxSize(),
                                    ) {
                                        items(detailToc, key = { it.index }) { ch ->
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable {
                                                        PlatformBridge.hapticLight()
                                                        onAddOnlineBookToShelf(enriched, true)
                                                        selectedAggBook = null
                                                    }
                                                    .padding(horizontal = 10.dp, vertical = 11.dp),
                                            ) {
                                                Text(
                                                    text = ch.title,
                                                    fontSize = 13.sp,
                                                    color = MiuixTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }

                                    MiuixVerticalFastScroller(
                                        listState = detailTocListState,
                                        itemCount = detailToc.size,
                                        previewLabelForIndex = { idx ->
                                            val ch = detailToc.getOrNull(idx)
                                            if (ch != null) "第 ${ch.index + 1} 章 · ${ch.title.take(12)}" else ""
                                        },
                                    )
                                }
                            }

                            DetailSheetView.SOURCES -> {
                                val backPillBg = if (isDark) Color(0xFF2D313B) else Color.White
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 10.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(backPillBg)
                                            .border(
                                                0.8.dp,
                                                if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f),
                                                RoundedCornerShape(10.dp),
                                            )
                                            .hyperOsPressScale(pressedScale = 0.95f, hapticOnTap = true) {
                                                detailView = DetailSheetView.DETAIL
                                            }
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                    ) {
                                        Icon(
                                            imageVector = MiuixReaderIcons.BackChevron,
                                            contentDescription = "返回详情",
                                            tint = MiuixTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Text(
                                            text = "返回详情",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = MiuixTheme.colorScheme.onSurface,
                                        )
                                    }
                                    Text(
                                        text = "选择书源（共 ${detailAgg.origins.size} 个）",
                                        fontSize = 12.sp,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    )
                                }

                                LazyColumn(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    contentPadding = PaddingValues(bottom = navBarBottomDp + 24.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth(),
                                ) {
                                    items(
                                        detailAgg.origins.indices.toList(),
                                        key = { idx ->
                                            val o = detailAgg.origins[idx]
                                            "${o.sourceUrl}|${o.bookUrl}"
                                        },
                                    ) { idx ->
                                        val origin = detailAgg.origins[idx]
                                        val selected = idx == activeOriginIdx
                                        val rowBg = if (isDark) Color(0xFF2B2F39) else Color.White
                                        val rowBorder = if (selected) {
                                            MiuixTheme.colorScheme.primary.copy(alpha = 0.55f)
                                        } else if (isDark) {
                                            Color.White.copy(alpha = 0.10f)
                                        } else {
                                            Color.Black.copy(alpha = 0.07f)
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(rowBg)
                                                .border(0.9.dp, rowBorder, RoundedCornerShape(14.dp))
                                                .hyperOsPressScale(pressedScale = 0.98f, hapticOnTap = true) {
                                                    activeOriginIdx = idx
                                                    detailToc = emptyList()
                                                    detailView = DetailSheetView.DETAIL
                                                }
                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    Text(
                                                        text = origin.sourceName.ifBlank { origin.sourceUrl },
                                                        fontSize = 14.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = if (selected) {
                                                            MiuixTheme.colorScheme.primary
                                                        } else {
                                                            MiuixTheme.colorScheme.onSurface
                                                        },
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    if (selected) {
                                                        Box(
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(6.dp))
                                                                .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.16f))
                                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                                        ) {
                                                            Text(
                                                                text = "当前",
                                                                fontSize = 10.sp,
                                                                fontWeight = FontWeight.SemiBold,
                                                                color = MiuixTheme.colorScheme.primary,
                                                            )
                                                        }
                                                    }
                                                }
                                                Spacer(modifier = Modifier.height(3.dp))
                                                Text(
                                                    text = origin.lastChapter.ifBlank { origin.bookUrl },
                                                    fontSize = 11.sp,
                                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            if (selected) {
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
            }
        }
    }
}

/**
 * Displays the online book source's real cover image (loaded asynchronously & disk/memory cached),
 * gracefully falling back to our curated opaque Morandi hardcover while loading or if unavailable.
 */
@Composable
private fun OnlineBookCoverThumb(
    name: String,
    author: String,
    coverUrl: String?,
    referer: String?,
    width: Dp,
    height: Dp,
    cornerRadius: Dp,
) {
    val (coverTop, coverBottom) = remember(name) { refinedCoverColors(0L, name) }
    var remoteBitmap by remember(coverUrl) {
        mutableStateOf<ImageBitmap?>(BookCoverCache.getCachedRemoteBitmap(coverUrl))
    }
    LaunchedEffect(coverUrl, referer) {
        if (!coverUrl.isNullOrBlank() && remoteBitmap == null) {
            remoteBitmap = BookCoverCache.loadRemoteCover(coverUrl, referer = referer)
        }
    }
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = Modifier
            .size(width = width, height = height)
            .shadow(5.dp, shape)
            .clip(shape)
            .background(Brush.linearGradient(listOf(coverTop, coverBottom))),
    ) {
        if (remoteBitmap != null) {
            Image(
                bitmap = remoteBitmap!!,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(start = 6.dp)
                    .width(1.dp)
                    .background(Color.White.copy(alpha = 0.12f)),
            )
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(start = 7.dp)
                    .width(1.dp)
                    .background(Color.Black.copy(alpha = 0.18f)),
            )
            Column(
                verticalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 7.dp),
            ) {
                Text(
                    text = name,
                    fontSize = if (width >= 70.dp) 11.sp else 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White.copy(alpha = 0.94f),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                if (width >= 70.dp && author.isNotBlank()) {
                    Text(
                        text = author,
                        fontSize = 9.sp,
                        color = Color.White.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchHistoryChip(
    keyword: String,
    isDark: Boolean,
    editing: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val shape = RoundedCornerShape(11.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = HyperOsMotion.snappySpring(),
        label = "historyChipScale",
    )
    // Distinct high-contrast rounded-rectangle surface against the Card backdrop in both themes
    val chipBg = when {
        editing -> MiuixTheme.colorScheme.primary.copy(alpha = if (isDark) 0.16f else 0.10f)
        isDark -> Color(0xFF2B2F3A)
        else -> Color(0xFFF0F3F8)
    }
    val chipBorder = when {
        editing -> MiuixTheme.colorScheme.primary.copy(alpha = 0.42f)
        isDark -> Color.White.copy(alpha = 0.11f)
        else -> Color.Black.copy(alpha = 0.07f)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .widthIn(min = 42.dp, max = 230.dp)
            .clip(shape)
            .background(chipBg)
            .border(width = 0.8.dp, color = chipBorder, shape = shape)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    PlatformBridge.hapticLight()
                    onClick()
                },
                onLongClick = onLongClick,
            )
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        Text(
            text = keyword,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (editing) {
            Text(
                text = "×",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun SearchFilterChip(
    label: String,
    selected: Boolean,
    isDark: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(11.dp)
    val bg = when {
        selected -> MiuixTheme.colorScheme.primary.copy(alpha = if (isDark) 0.22f else 0.13f)
        isDark -> Color(0xFF1F222A)
        else -> Color.White
    }
    val fg = if (selected) {
        MiuixTheme.colorScheme.primary
    } else {
        MiuixTheme.colorScheme.onSurfaceVariantSummary
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .clip(shape)
            .background(bg)
            .border(
                width = 0.8.dp,
                color = if (selected) MiuixTheme.colorScheme.primary.copy(alpha = 0.45f)
                else if (isDark) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.07f),
                shape = shape,
            )
            .hyperOsPressScale(pressedScale = 0.95f, hapticOnTap = false, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = fg,
        )
    }
}

/**
 * High-contrast rounded-rectangle action tile for the half-sheet Book Detail Panel.
 * Clearly elevated from the sheet surface in both dark and light modes (non-circular).
 */
@Composable
private fun DetailActionTile(
    icon: ImageVector,
    label: String,
    highlighted: Boolean,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(13.dp)
    val bg = when {
        highlighted -> MiuixTheme.colorScheme.primary.copy(alpha = if (isDark) 0.24f else 0.14f)
        isDark -> Color(0xFF2E323C)
        else -> Color.White
    }
    val borderColor = when {
        highlighted -> MiuixTheme.colorScheme.primary.copy(alpha = 0.55f)
        isDark -> Color.White.copy(alpha = 0.13f)
        else -> Color.Black.copy(alpha = 0.08f)
    }
    val fg = when {
        highlighted -> MiuixTheme.colorScheme.primary
        isDark -> Color(0xFFF3F5FA)
        else -> Color(0xFF1A1D24)
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
        modifier = modifier
            .shadow(
                elevation = if (isDark) 2.dp else 4.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = if (isDark) 0.35f else 0.10f),
                spotColor = Color.Black.copy(alpha = if (isDark) 0.35f else 0.10f),
            )
            .clip(shape)
            .background(bg)
            .border(width = 0.9.dp, color = borderColor, shape = shape)
            .hyperOsPressScale(pressedScale = 0.94f, hapticOnTap = true, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 11.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = fg,
            modifier = Modifier.size(19.dp),
        )
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
