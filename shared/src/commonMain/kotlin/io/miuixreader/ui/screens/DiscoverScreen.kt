package io.miuixreader.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.miuixreader.engine.source.BookSourceEngine
import io.miuixreader.engine.sync.BookFilenameParser
import io.miuixreader.engine.sync.WebDavSyncEngine
import io.miuixreader.engine.sync.toWebDavConfig
import io.miuixreader.model.LegadoBookSource
import io.miuixreader.model.LocalBook
import io.miuixreader.model.OnlineChapter
import io.miuixreader.model.OnlineSearchBook
import io.miuixreader.platform.PlatformBridge
import io.miuixreader.ui.icons.MiuixReaderIcons
import io.miuixreader.ui.miuix.MiuixGlassHighlightButton
import io.miuixreader.ui.miuix.MiuixMorphingTopBar
import io.miuixreader.ui.miuix.hyperOsPressScale
import io.miuixreader.ui.miuix.refinedCoverColors
import io.miuixreader.ui.theme.ReaderSettings
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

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
 * Aggregates hits of the same book across multiple Legado book sources into one unified card,
 * matching Android legado-with-MD3 search deduplication & source-count ranking.
 */
private fun aggregateSearchResults(
    raw: List<OnlineSearchBook>,
    query: String,
    exactOnly: Boolean,
    sortBySourceCount: Boolean,
): List<AggregatedSearchBook> {
    if (raw.isEmpty()) return emptyList()

    val qTrim = query.trim()
    val qKey = BookFilenameParser.normalizedTitleKey(qTrim)

    // Merge hits by normalized title + normalized author (merging blank-author hits into same-title bucket)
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
                    // Promote blank-author group into this named-author group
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
        // Prefer origin with richer metadata as primary
        val sortedOrigins = origins.sortedWith(
            compareByDescending<OnlineSearchBook> { it.intro.length.coerceAtMost(80) }
                .thenByDescending { it.lastChapter.isNotBlank() }
                .thenByDescending { !it.coverUrl.isNullOrBlank() },
        )
        val bestName = sortedOrigins.first().name.trim()
        val bestAuthor = sortedOrigins.firstOrNull { it.author.isNotBlank() }?.author?.trim().orEmpty()
        val bestKind = sortedOrigins.firstOrNull { it.kind.isNotBlank() }?.kind?.trim().orEmpty()
        val bestLastChapter = sortedOrigins.firstOrNull { it.lastChapter.isNotBlank() }?.lastChapter?.trim().orEmpty()
        val bestIntro = sortedOrigins.maxByOrNull { it.intro.length }?.intro?.trim().orEmpty()
        val bestCover = sortedOrigins.firstOrNull { !it.coverUrl.isNullOrBlank() }?.coverUrl

        AggregatedSearchBook(
            key = key,
            name = bestName,
            author = bestAuthor,
            kind = bestKind,
            lastChapter = bestLastChapter,
            intro = bestIntro,
            coverUrl = bestCover,
            origins = sortedOrigins,
        )
    }

    return if (sortBySourceCount) {
        aggregated.sortedWith(
            compareByDescending<AggregatedSearchBook> {
                val tk = BookFilenameParser.normalizedTitleKey(it.name)
                qKey.isNotEmpty() && tk == qKey
            }.thenByDescending {
                val tk = BookFilenameParser.normalizedTitleKey(it.name)
                qKey.isNotEmpty() && tk.contains(qKey)
            }.thenByDescending { it.origins.size }
                .thenByDescending { it.intro.isNotBlank() },
        )
    } else {
        aggregated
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
    onImportSources: (List<LegadoBookSource>, String) -> Unit,
    onToggleSourceEnabled: (String, Boolean) -> Unit,
    onDeleteSource: (String) -> Unit,
    onClearAllSources: () -> Unit,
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

    var searching by remember { mutableStateOf(false) }
    var rawSearchResults by remember { mutableStateOf<List<OnlineSearchBook>>(emptyList()) }
    var searchHint by remember { mutableStateOf<String?>(null) }
    var activeSearchJob by remember { mutableStateOf<Job?>(null) }
    var lastAutoSearchToken by rememberSaveable { mutableStateOf(0) }

    var showSourceManager by remember { mutableStateOf(false) }
    var selectedAggBook by remember { mutableStateOf<AggregatedSearchBook?>(null) }

    val readySourcesCount = remember(sources) {
        sources.count { it.enabled && it.isTextSource && !it.searchUrl.isNullOrBlank() }
    }
    val jsSourcesCount = remember(sources) {
        sources.count { it.enabled && it.isTextSource && it.usesJsScripting }
    }

    val aggregatedResults = remember(rawSearchResults, lastSubmittedQuery, exactSearchOnly, sortBySourceCount) {
        aggregateSearchResults(
            raw = rawSearchResults,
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
            searchHint = "尚未导入或启用书源，请点击右上角管理按钮从坚果云备份一键导入"
            return
        }
        PlatformBridge.hapticLight()
        activeSearchJob?.cancel()
        rawSearchResults = emptyList()
        searching = true
        searchHint = "正在并行检索 $readySourcesCount 个书源（含 $jsSourcesCount 个 JS 书源）…"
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
                        val uniqueCount = aggregateSearchResults(
                            raw = collected,
                            query = q,
                            exactOnly = exactSearchOnly,
                            sortBySourceCount = false,
                        ).size
                        searchHint = "正在聚合书源… 已合并 $uniqueCount 本书（共 ${collected.size} 个来源）"
                    }
                },
            )
            searching = false
            val finalUnique = aggregateSearchResults(
                raw = collected,
                query = q,
                exactOnly = exactSearchOnly,
                sortBySourceCount = false,
            ).size
            searchHint = if (collected.isEmpty()) {
                "未搜到《$q》，可换关键词或在书源管理中导入更多书源"
            } else {
                "搜索完成：已去重聚合 $finalUnique 本书（共 ${collected.size} 源），点击查看详情"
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
                // Legado Search Bar
                item(key = "__search_bar__") {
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
                                .clip(RoundedCornerShape(16.dp))
                                .background(MiuixTheme.colorScheme.surface)
                                .padding(horizontal = 12.dp, vertical = 12.dp),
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
                                        text = "输入书名或作者全网搜书…",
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
                            if (searchQuery.isNotEmpty()) {
                                Text(
                                    text = "清除",
                                    fontSize = 11.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    modifier = Modifier
                                        .clickable {
                                            searchQuery = ""
                                            rawSearchResults = emptyList()
                                            searchHint = null
                                            activeSearchJob?.cancel()
                                            searching = false
                                        }
                                        .padding(horizontal = 4.dp),
                                )
                            }
                        }

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(MiuixTheme.colorScheme.primary)
                                .hyperOsPressScale(hapticOnTap = false) {
                                    if (searching) {
                                        activeSearchJob?.cancel()
                                        searching = false
                                        searchHint = "已停止搜索（已聚合 ${aggregatedResults.size} 本）"
                                    } else {
                                        triggerSearch()
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        ) {
                            Text(
                                text = if (searching) "停止" else "搜索",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MiuixTheme.colorScheme.onPrimary,
                            )
                        }
                    }
                }

                // Legado Search Options Strip: Exact Search + Sort by Source Count + Count Badge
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
                            onClick = {
                                PlatformBridge.hapticLight()
                                exactSearchOnly = !exactSearchOnly
                            },
                        )
                        SearchFilterChip(
                            label = "按来源数排序",
                            selected = sortBySourceCount,
                            onClick = {
                                PlatformBridge.hapticLight()
                                sortBySourceCount = !sortBySourceCount
                            },
                        )
                        SearchFilterChip(
                            label = "书源管理 (${sources.size})",
                            selected = false,
                            onClick = {
                                PlatformBridge.hapticLight()
                                showSourceManager = true
                            },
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
                                    text = "正在为《$bindingCloudBookName》匹配在线书源（选定后自动继承安卓进度）",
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

                // Search History Section (shown when idle with no results yet, matching Legado SearchActivity)
                if (aggregatedResults.isEmpty() && !searching && searchHistory.isNotEmpty()) {
                    item(key = "__search_history__") {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = "搜索历史",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MiuixTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "清空历史",
                                        fontSize = 12.sp,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        modifier = Modifier
                                            .clickable {
                                                PlatformBridge.hapticLight()
                                                searchHistory = emptyList()
                                                saveSearchHistory(emptyList())
                                            }
                                            .padding(horizontal = 4.dp, vertical = 2.dp),
                                    )
                                }
                                searchHistory.chunked(3).forEach { rowKeywords ->
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        rowKeywords.forEach { kw ->
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(MiuixTheme.colorScheme.surfaceContainer)
                                                    .hyperOsPressScale(pressedScale = 0.95f, hapticOnTap = true) {
                                                        triggerSearch(kw)
                                                    }
                                                    .padding(horizontal = 8.dp, vertical = 7.dp),
                                            ) {
                                                Text(
                                                    text = kw,
                                                    fontSize = 12.sp,
                                                    color = MiuixTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                        repeat(3 - rowKeywords.size) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Source Quick Status Banner
                item(key = "__source_banner__") {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .hyperOsPressScale(pressedScale = 0.985f, hapticOnTap = true) {
                                showSourceManager = true
                            },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (sources.isEmpty()) {
                                        "尚未导入 Legado 书源"
                                    } else if (aggregatedResults.isNotEmpty()) {
                                        "已聚合 ${aggregatedResults.size} 本书 · 覆盖 ${rawSearchResults.size} 个书源结果"
                                    } else {
                                        "已导入 ${sources.size} 个书源 · 就绪 $readySourcesCount 个（含 JS $jsSourcesCount 个）"
                                    },
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MiuixTheme.colorScheme.onSurface,
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = searchHint ?: if (sources.isEmpty()) {
                                        "点击此处或右上角，一键从坚果云安卓备份导入 bookSource.json"
                                    } else {
                                        "支持多源同书自动聚合去重 · 点击搜索结果进入书籍详情页"
                                    },
                                    fontSize = 11.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = "书源",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MiuixTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 10.dp),
                            )
                        }
                    }
                }

                // Aggregated Deduplicated Search Results (One Card Per Unique Book!)
                items(aggregatedResults, key = { it.key }) { agg ->
                    val onShelf = remember(shelfBooks, agg.name, agg.author) {
                        findMatchingShelfBook(shelfBooks, agg.name, agg.author) != null
                    }
                    val (coverTop, coverBottom) = remember(agg.key) {
                        refinedCoverColors(0L, agg.name)
                    }
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .hyperOsPressScale(pressedScale = 0.985f, hapticOnTap = true) {
                                // Item 3: Always open Book Detail Sheet, never jump straight to Reader!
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
                            // Luxury Morandi Cloth Mini Cover
                            Box(
                                modifier = Modifier
                                    .size(width = 52.dp, height = 74.dp)
                                    .shadow(4.dp, RoundedCornerShape(8.dp))
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Brush.linearGradient(listOf(coverTop, coverBottom))),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .padding(start = 5.dp)
                                        .width(1.dp)
                                        .background(Color.White.copy(alpha = 0.12f)),
                                )
                                Text(
                                    text = agg.name,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White.copy(alpha = 0.92f),
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .padding(start = 8.dp, end = 4.dp),
                                )
                            }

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

        // Top Miuix Dual-Fade Bar
        Box(modifier = Modifier.align(Alignment.TopCenter)) {
            MiuixMorphingTopBar(
                title = "搜索发现",
                subtitle = "Legado 多源聚合搜书 · JavaScriptCore",
                collapseFraction = collapseFraction,
                isScrolling = listState.isScrollInProgress,
                backdrop = backdrop,
                blurEnabled = settings.enableSoftGlowBlur,
                actions = {
                    MiuixGlassHighlightButton(
                        icon = MiuixReaderIcons.SortMenu,
                        contentDescription = "书源管理",
                        backdrop = backdrop,
                        blurEnabled = settings.enableSoftGlowBlur,
                        highlighted = false,
                        onClick = { showSourceManager = true },
                    )
                },
            )
        }

        // Item 4: Android Legado-inspired Half-Sheet Book Detail Panel (with Shelf / TOC / Switch Source / Refresh)
        val detailAgg = selectedAggBook
        OverlayBottomSheet(
            show = detailAgg != null,
            title = when {
                detailAgg == null -> "书籍详情"
                else -> detailAgg.name
            },
            insideMargin = DpSize(16.dp, 0.dp),
            defaultWindowInsetsPadding = false,
            onDismissRequest = { selectedAggBook = null },
        ) {
            if (detailAgg != null) {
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
                val (coverTop, coverBottom) = remember(detailAgg.key) {
                    refinedCoverColors(shelfMatch?.coverTintHex ?: 0L, detailAgg.name)
                }

                // Fetch fresh BookInfo whenever origin or refresh changes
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

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(if (isLandscape16x9) 0.84f else 0.72f),
                ) {
                    when (detailView) {
                        DetailSheetView.DETAIL -> {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState()),
                            ) {
                                // Header: Luxury Hardcover + Title / Author / Active Source / Kind Pill (Ref: Image 3)
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    verticalAlignment = Alignment.Top,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(width = 74.dp, height = 104.dp)
                                            .shadow(6.dp, RoundedCornerShape(11.dp))
                                            .clip(RoundedCornerShape(11.dp))
                                            .background(Brush.linearGradient(listOf(coverTop, coverBottom))),
                                    ) {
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
                                                .padding(start = 11.dp, end = 7.dp, top = 10.dp, bottom = 8.dp),
                                        ) {
                                            Text(
                                                text = detailAgg.name,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                                maxLines = 3,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = enriched.author.ifBlank { detailAgg.author },
                                                fontSize = 9.sp,
                                                color = Color.White.copy(alpha = 0.78f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }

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
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                kindDisplay.split(',', '，', ' ', '|')
                                                    .map { it.trim() }
                                                    .filter { it.isNotBlank() }
                                                    .take(3)
                                                    .forEach { tag ->
                                                        Box(
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(7.dp))
                                                                .background(MiuixTheme.colorScheme.surfaceContainer)
                                                                .padding(horizontal = 8.dp, vertical = 3.dp),
                                                        ) {
                                                            Text(
                                                                text = tag,
                                                                fontSize = 11.sp,
                                                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                                            )
                                                        }
                                                    }
                                            }
                                        }
                                    }
                                }

                                // 4 Legado Action Tiles Row (Ref: Image 3)
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    DetailActionTile(
                                        icon = if (shelfMatch != null) MiuixReaderIcons.Check else MiuixReaderIcons.Bookshelf,
                                        label = if (shelfMatch != null) "已在书架" else "加入书架",
                                        highlighted = shelfMatch != null,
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
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            detailView = DetailSheetView.SOURCES
                                        },
                                    )
                                    DetailActionTile(
                                        icon = MiuixReaderIcons.Refresh,
                                        label = if (loadingInfo) "刷新中" else "刷新",
                                        highlighted = false,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            refreshNonce++
                                            detailToc = emptyList()
                                            ensureTocLoaded(forceRefresh = true)
                                        },
                                    )
                                }

                                // Reading Progress & Latest Chapter Block (Ref: Image 3)
                                Card(modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(5.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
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

                            // Bottom Primary Reading CTA (Ref: Image 3)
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
                            var detailTocSlider by remember(detailToc.size) { mutableFloatStateOf(0f) }
                            LaunchedEffect(detailTocListState.firstVisibleItemIndex) {
                                if (detailToc.isNotEmpty()) {
                                    detailTocSlider = detailTocListState.firstVisibleItemIndex
                                        .coerceIn(0, detailToc.lastIndex)
                                        .toFloat()
                                }
                            }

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
                                        .background(MiuixTheme.colorScheme.surfaceContainer)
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

                            LazyColumn(
                                state = detailTocListState,
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                contentPadding = PaddingValues(bottom = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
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

                            if (detailToc.size > 1) {
                                val maxIdx = (detailToc.size - 1).coerceAtLeast(1).toFloat()
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp, bottom = navBarBottomDp + 18.dp),
                                ) {
                                    Slider(
                                        value = detailTocSlider.coerceIn(0f, maxIdx),
                                        onValueChange = { v ->
                                            detailTocSlider = v
                                            val target = v.roundToInt().coerceIn(0, detailToc.lastIndex)
                                            scope.launch { detailTocListState.scrollToItem(target) }
                                        },
                                        valueRange = 0f..maxIdx,
                                    )
                                }
                            } else {
                                Spacer(modifier = Modifier.height(navBarBottomDp + 18.dp))
                            }
                        }

                        DetailSheetView.SOURCES -> {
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
                                        .background(MiuixTheme.colorScheme.surfaceContainer)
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
                                items(detailAgg.origins.indices.toList(), key = { idx ->
                                    val o = detailAgg.origins[idx]
                                    "${o.sourceUrl}|${o.bookUrl}"
                                }) { idx ->
                                    val origin = detailAgg.origins[idx]
                                    val selected = idx == activeOriginIdx
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .hyperOsPressScale(pressedScale = 0.98f, hapticOnTap = true) {
                                                activeOriginIdx = idx
                                                detailToc = emptyList()
                                                detailView = DetailSheetView.DETAIL
                                            },
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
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
                                                                .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.14f))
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

        // BookSource Manager OverlayBottomSheet
        OverlayBottomSheet(
            show = showSourceManager,
            title = "书源管理 (${sources.size})",
            insideMargin = DpSize(16.dp, 0.dp),
            defaultWindowInsetsPadding = false,
            onDismissRequest = { showSourceManager = false },
        ) {
            var managerStatus by remember(showSourceManager) { mutableStateOf<String?>(null) }
            var busyImporting by remember { mutableStateOf(false) }
            var showUrlInput by remember { mutableStateOf(false) }
            var urlText by remember { mutableStateOf("") }
            var filterText by remember { mutableStateOf("") }

            val filteredSources = remember(sources, filterText) {
                val q = filterText.trim()
                if (q.isEmpty()) sources
                else sources.filter {
                    it.bookSourceName.contains(q, ignoreCase = true) ||
                        it.bookSourceGroup.orEmpty().contains(q, ignoreCase = true) ||
                        it.bookSourceUrl.contains(q, ignoreCase = true)
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(if (isLandscape16x9) 0.84f else 0.76f),
            ) {
                // 3-Button Import Strip
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    ImportActionPill(
                        label = if (busyImporting) "导入中…" else "坚果云备份",
                        primary = true,
                        modifier = Modifier.weight(1.2f),
                        onClick = {
                            if (busyImporting) return@ImportActionPill
                            val cfg = settings.toWebDavConfig()
                            if (!cfg.isConfigured) {
                                managerStatus = "请先在「设置 -> WebDAV 账号与自动同步」配置坚果云"
                                return@ImportActionPill
                            }
                            busyImporting = true
                            managerStatus = "正在从最新安卓备份提取 bookSource.json…"
                            scope.launch {
                                val res = WebDavSyncEngine.importBookSourcesFromLatestBackup(cfg)
                                busyImporting = false
                                res.fold(
                                    onSuccess = { (fileName, imported) ->
                                        onImportSources(imported, fileName)
                                        val ready = imported.count { it.isTextSource && !it.searchUrl.isNullOrBlank() }
                                        managerStatus = "已从 $fileName 导入 ${imported.size} 个书源（可搜索 $ready 个）"
                                    },
                                    onFailure = { err ->
                                        managerStatus = err.message ?: "导入失败"
                                    },
                                )
                            }
                        },
                    )
                    ImportActionPill(
                        label = "网络链接",
                        primary = false,
                        modifier = Modifier.weight(1f),
                        onClick = { showUrlInput = !showUrlInput },
                    )
                    ImportActionPill(
                        label = "本地 JSON",
                        primary = false,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            if (busyImporting) return@ImportActionPill
                            PlatformBridge.pickTextDocument { raw ->
                                if (raw != null) {
                                    val parsed = BookSourceEngine.parseBookSourcesJson(raw)
                                    if (parsed.isEmpty()) {
                                        managerStatus = "所选文件未解析到有效 Legado 书源 JSON"
                                    } else {
                                        onImportSources(parsed, "本地文件")
                                        val ready = parsed.count { it.isTextSource && !it.searchUrl.isNullOrBlank() }
                                        managerStatus = "已导入 ${parsed.size} 个书源（可搜索 $ready 个）"
                                    }
                                }
                            }
                        },
                    )
                }

                if (showUrlInput) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MiuixTheme.colorScheme.surfaceContainer)
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                        ) {
                            if (urlText.isEmpty()) {
                                Text(
                                    text = "粘贴书源 JSON 订阅链接…",
                                    fontSize = 13.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                            BasicTextField(
                                value = urlText,
                                onValueChange = { urlText = it },
                                singleLine = true,
                                textStyle = TextStyle(fontSize = 13.sp, color = MiuixTheme.colorScheme.onSurface),
                                cursorBrush = SolidColor(MiuixTheme.colorScheme.primary),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        ImportActionPill(
                            label = "拉取",
                            primary = true,
                            onClick = {
                                if (busyImporting || urlText.isBlank()) return@ImportActionPill
                                busyImporting = true
                                managerStatus = "正在拉取网络书源…"
                                scope.launch {
                                    val res = BookSourceEngine.importFromUrl(urlText)
                                    busyImporting = false
                                    res.fold(
                                        onSuccess = { imported ->
                                            onImportSources(imported, "网络链接")
                                            showUrlInput = false
                                            urlText = ""
                                            managerStatus = "已从链接导入 ${imported.size} 个书源"
                                        },
                                        onFailure = { err ->
                                            managerStatus = err.message ?: "拉取失败"
                                        },
                                    )
                                }
                            },
                        )
                    }
                }

                if (!managerStatus.isNullOrBlank()) {
                    Text(
                        text = managerStatus!!,
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.primary,
                    )
                }

                // Filter & Clear row
                if (sources.isNotEmpty()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MiuixTheme.colorScheme.surfaceContainer)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            if (filterText.isEmpty()) {
                                Text(
                                    text = "筛选书源名 / 分组…",
                                    fontSize = 12.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                            BasicTextField(
                                value = filterText,
                                onValueChange = { filterText = it },
                                singleLine = true,
                                textStyle = TextStyle(fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurface),
                                cursorBrush = SolidColor(MiuixTheme.colorScheme.primary),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        Text(
                            text = "清空",
                            fontSize = 12.sp,
                            color = Color(0xFFEF4444),
                            modifier = Modifier
                                .clickable {
                                    PlatformBridge.hapticMedium()
                                    onClearAllSources()
                                    managerStatus = "已清空全部书源"
                                }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                        )
                    }
                }

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = navBarBottomDp + 24.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                ) {
                    items(filteredSources, key = { it.bookSourceUrl }) { src ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = src.bookSourceName,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = MiuixTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(5.dp))
                                                .background(
                                                    if (src.usesJsScripting) Color(0xFF8B5CF6).copy(alpha = 0.16f)
                                                    else MiuixTheme.colorScheme.primary.copy(alpha = 0.14f),
                                                )
                                                .padding(horizontal = 5.dp, vertical = 1.dp),
                                        ) {
                                            Text(
                                                text = if (src.usesJsScripting) "JS" else "规则",
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (src.usesJsScripting) Color(0xFF7C3AED) else MiuixTheme.colorScheme.primary,
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = buildString {
                                            src.bookSourceGroup?.takeIf { it.isNotBlank() }?.let { append("[$it] ") }
                                            append(src.bookSourceUrl)
                                        },
                                        fontSize = 11.sp,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "删",
                                    fontSize = 12.sp,
                                    color = Color(0xFFEF4444).copy(alpha = 0.8f),
                                    modifier = Modifier
                                        .clickable { onDeleteSource(src.bookSourceUrl) }
                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                )
                                Switch(
                                    checked = src.enabled,
                                    onCheckedChange = { onToggleSourceEnabled(src.bookSourceUrl, it) },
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
private fun SearchFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val bg = if (selected) {
        MiuixTheme.colorScheme.primary.copy(alpha = 0.16f)
    } else {
        MiuixTheme.colorScheme.surface
    }
    val fg = if (selected) {
        MiuixTheme.colorScheme.primary
    } else {
        MiuixTheme.colorScheme.onSurfaceVariantSummary
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(
                width = 0.8.dp,
                color = if (selected) MiuixTheme.colorScheme.primary.copy(alpha = 0.45f)
                else MiuixTheme.colorScheme.outline.copy(alpha = 0.25f),
                shape = RoundedCornerShape(12.dp),
            )
            .hyperOsPressScale(pressedScale = 0.95f, hapticOnTap = false, onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp),
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = fg,
        )
    }
}

@Composable
private fun DetailActionTile(
    icon: ImageVector,
    label: String,
    highlighted: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val bg = if (highlighted) {
        MiuixTheme.colorScheme.primary.copy(alpha = 0.14f)
    } else {
        MiuixTheme.colorScheme.surfaceContainer
    }
    val fg = if (highlighted) {
        MiuixTheme.colorScheme.primary
    } else {
        MiuixTheme.colorScheme.onSurface
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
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

@Composable
private fun ImportActionPill(
    label: String,
    primary: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (primary) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.surfaceContainer,
            )
            .hyperOsPressScale(pressedScale = 0.94f, hapticOnTap = true, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Medium,
            color = if (primary) MiuixTheme.colorScheme.onPrimary else MiuixTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
