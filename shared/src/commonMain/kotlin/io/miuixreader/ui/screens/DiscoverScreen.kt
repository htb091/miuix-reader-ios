package io.miuixreader.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.miuixreader.engine.source.BookSourceEngine
import io.miuixreader.engine.sync.WebDavSyncEngine
import io.miuixreader.engine.sync.toWebDavConfig
import io.miuixreader.model.LegadoBookSource
import io.miuixreader.model.OnlineSearchBook
import io.miuixreader.platform.PlatformBridge
import io.miuixreader.ui.icons.MiuixReaderIcons
import io.miuixreader.ui.miuix.MiuixGlassHighlightButton
import io.miuixreader.ui.miuix.MiuixMorphingTopBar
import io.miuixreader.ui.miuix.hyperOsPressScale
import io.miuixreader.ui.theme.ReaderSettings
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun DiscoverScreen(
    sources: List<LegadoBookSource>,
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
    var searching by remember { mutableStateOf(false) }
    var searchResults by remember { mutableStateOf<List<OnlineSearchBook>>(emptyList()) }
    var searchHint by remember { mutableStateOf<String?>(null) }
    var activeSearchJob by remember { mutableStateOf<Job?>(null) }
    var lastAutoSearchToken by rememberSaveable { mutableStateOf(0) }

    var showSourceManager by remember { mutableStateOf(false) }
    var selectedBook by remember { mutableStateOf<OnlineSearchBook?>(null) }

    val readySourcesCount = remember(sources) {
        sources.count { it.enabled && it.isTextSource && !it.searchUrl.isNullOrBlank() }
    }
    val jsSourcesCount = remember(sources) {
        sources.count { it.enabled && it.isTextSource && it.usesJsScripting }
    }

    val collapseFraction by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / collapseRangePx).coerceIn(0f, 1f)
        }
    }

    fun triggerSearch(overrideQuery: String? = null) {
        val q = (overrideQuery ?: searchQuery).trim()
        if (q.isEmpty()) return
        if (readySourcesCount == 0) {
            searchHint = "尚未导入或启用书源，请点击右上角管理按钮从坚果云备份一键导入"
            return
        }
        PlatformBridge.hapticLight()
        activeSearchJob?.cancel()
        searchResults = emptyList()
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
                        searchResults = collected.toList()
                        searchHint = "正在搜索… 已找到 ${collected.size} 条结果"
                    }
                },
            )
            searching = false
            searchHint = if (collected.isEmpty()) {
                "未搜到《$q》，可换关键词或在书源管理中导入更多书源"
            } else {
                "搜索完成，共找到 ${collected.size} 条结果（点击任意条目加入书架或在线阅读）"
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
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                start = 12.dp,
                end = 12.dp,
                top = statusBarTopDp + 104.dp,
                bottom = if (isLandscape16x9) 32.dp else 130.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop)
                .background(MiuixTheme.colorScheme.background),
        ) {
            // Search Bar Card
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
                                    searchHint = "已停止搜索（共 ${searchResults.size} 条结果）"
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
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (sources.isEmpty()) {
                                    "尚未导入 Legado 书源"
                                } else {
                                    "已导入 ${sources.size} 个书源 · S2 引擎就绪 $readySourcesCount 个（含 JS $jsSourcesCount 个）"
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
                                    "已启用 Apple JavaScriptCore 原生 JS 引擎 + CSS / JSONPath / XPath / 正则解析"
                                },
                                fontSize = 11.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = "管理",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = MiuixTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 10.dp),
                        )
                    }
                }
            }

            // Streaming Search Results
            items(searchResults, key = { "${it.sourceUrl}|${it.bookUrl}" }) { item ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .hyperOsPressScale(pressedScale = 0.985f, hapticOnTap = true) {
                            selectedBook = item
                        },
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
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
                                text = item.name,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MiuixTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Box(
                                modifier = Modifier
                                    .padding(start = 8.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.12f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = item.sourceName,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MiuixTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        val metaLine = buildString {
                            if (item.author.isNotBlank()) append(item.author)
                            if (item.kind.isNotBlank()) {
                                if (isNotEmpty()) append(" · ")
                                append(item.kind)
                            }
                            if (item.lastChapter.isNotBlank()) {
                                if (isNotEmpty()) append(" · ")
                                append(item.lastChapter)
                            }
                        }
                        if (metaLine.isNotBlank()) {
                            Text(
                                text = metaLine,
                                fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (item.intro.isNotBlank()) {
                            Text(
                                text = item.intro.replace('\n', ' '),
                                fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.85f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        // Top Miuix Dual-Fade Bar
        Box(modifier = Modifier.align(Alignment.TopCenter)) {
            MiuixMorphingTopBar(
                title = "发现",
                subtitle = "Legado 在线书源引擎 · S2 JavaScriptCore",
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
                        highlighted = sources.isEmpty(),
                        onClick = { showSourceManager = true },
                    )
                },
            )
        }

        // Book Detail & Add-to-Shelf OverlayBottomSheet
        val detailTarget = selectedBook
        OverlayBottomSheet(
            show = detailTarget != null,
            title = detailTarget?.name ?: "书籍详情",
            insideMargin = DpSize(16.dp, 0.dp),
            defaultWindowInsetsPadding = false,
            onDismissRequest = { selectedBook = null },
        ) {
            if (detailTarget != null) {
                var enriched by remember(detailTarget.bookUrl) { mutableStateOf(detailTarget) }
                var loadingInfo by remember(detailTarget.bookUrl) { mutableStateOf(true) }

                LaunchedEffect(detailTarget.bookUrl) {
                    val src = sources.firstOrNull { it.bookSourceUrl == detailTarget.sourceUrl }
                    if (src != null) {
                        val res = BookSourceEngine.fetchBookInfo(src, detailTarget)
                        res.getOrNull()?.let { enriched = it }
                    }
                    loadingInfo = false
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = navBarBottomDp + 24.dp),
                ) {
                    Text(
                        text = buildString {
                            append("来源：${enriched.sourceName}")
                            if (enriched.author.isNotBlank()) append(" · 作者：${enriched.author}")
                        },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.primary,
                    )
                    if (enriched.lastChapter.isNotBlank()) {
                        Text(
                            text = "最新章节：${enriched.lastChapter}",
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = when {
                            enriched.intro.isNotBlank() -> enriched.intro
                            loadingInfo -> "正在获取书籍简介与目录地址…"
                            else -> "暂无简介，点击下方即可加入书架或开始在线阅读。"
                        },
                        fontSize = 13.sp,
                        color = MiuixTheme.colorScheme.onSurface,
                        maxLines = 6,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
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
                                    onAddOnlineBookToShelf(enriched, false)
                                    selectedBook = null
                                }
                                .padding(vertical = 13.dp),
                        ) {
                            Text(
                                text = "加入书架",
                                fontSize = 14.sp,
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
                                    onAddOnlineBookToShelf(enriched, true)
                                    selectedBook = null
                                }
                                .padding(vertical = 13.dp),
                        ) {
                            Text(
                                text = "立即在线阅读",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MiuixTheme.colorScheme.onPrimary,
                            )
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
                                        val ready = imported.count { !it.usesJsScripting && it.isTextSource }
                                        managerStatus = "已从 $fileName 导入 ${imported.size} 个书源（S1 规则就绪 $ready 个）"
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
                                        val ready = parsed.count { !it.usesJsScripting && it.isTextSource }
                                        managerStatus = "已导入 ${parsed.size} 个书源（S1 规则就绪 $ready 个）"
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
