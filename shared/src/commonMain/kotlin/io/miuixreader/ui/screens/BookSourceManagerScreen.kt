@file:OptIn(ExperimentalFoundationApi::class)

package io.miuixreader.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.miuixreader.engine.source.BookSourceEngine
import io.miuixreader.engine.sync.WebDavSyncEngine
import io.miuixreader.engine.sync.toWebDavConfig
import io.miuixreader.model.LegadoBookSource
import io.miuixreader.platform.PlatformBridge
import io.miuixreader.ui.icons.MiuixReaderIcons
import io.miuixreader.ui.miuix.GlassHighlightSize
import io.miuixreader.ui.miuix.HyperOsMotion
import io.miuixreader.ui.miuix.MiuixGlassHighlightButton
import io.miuixreader.ui.miuix.MiuixMorphingTopBar
import io.miuixreader.ui.miuix.hyperOsPressScale
import io.miuixreader.ui.miuix.miuixSoftGlowSurface
import io.miuixreader.ui.theme.ReaderSettings
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme

private fun sourceTypeLabel(type: Int): String = when (type) {
    0 -> "文本"
    1 -> "音频"
    2 -> "漫画"
    3 -> "文件"
    else -> "其他"
}

/**
 * Full-screen Android Legado-parity BookSource Manager:
 * - Filter by keyword, enabled/disabled, JS/rule, source type, or dynamic `bookSourceGroup`.
 * - Multi-select batch toolbar: Select All / Invert / Batch Enable / Batch Disable / Pin Top / Batch Delete.
 * - One-tap import from Jianguoyun backup, remote URL, or local JSON file + live source test.
 */
@Composable
fun BookSourceManagerScreen(
    sources: List<LegadoBookSource>,
    settings: ReaderSettings,
    isLandscape16x9: Boolean,
    onImportSources: (List<LegadoBookSource>, String) -> Unit,
    onUpdateSources: (List<LegadoBookSource>) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val backdrop = rememberLayerBackdrop()
    val density = LocalDensity.current
    val collapseRangePx = with(density) { 42.dp.toPx() }
    val statusBarTopDp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottomDp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val scope = rememberCoroutineScope()

    var filterQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("ALL") } // ALL, ENABLED, DISABLED, JS, or "GRP:<name>"
    var showImportPanel by remember { mutableStateOf(sources.isEmpty()) }
    var showUrlInput by remember { mutableStateOf(false) }
    var urlInput by remember { mutableStateOf("") }
    var busyImporting by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    // Batch selection state
    var selectionMode by remember { mutableStateOf(false) }
    var selectedUrls by remember { mutableStateOf<Set<String>>(emptySet()) }

    // Live source search test status per URL
    val testStatusMap = remember { mutableStateMapOf<String, String>() }

    val allGroups = remember(sources) {
        sources.flatMap { src ->
            src.bookSourceGroup.orEmpty()
                .split(',', '，', ';', '；')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
        }.distinct().sorted()
    }

    val filteredSources = remember(sources, filterQuery, selectedFilter) {
        val q = filterQuery.trim()
        sources.filter { src ->
            val filterOk = when {
                selectedFilter == "ENABLED" -> src.enabled
                selectedFilter == "DISABLED" -> !src.enabled
                selectedFilter == "JS" -> src.usesJsScripting
                selectedFilter.startsWith("GRP:") -> {
                    val grp = selectedFilter.removePrefix("GRP:")
                    src.bookSourceGroup.orEmpty().split(',', '，', ';', '；').any { it.trim() == grp }
                }
                else -> true
            }
            if (!filterOk) return@filter false
            if (q.isEmpty()) return@filter true
            src.bookSourceName.contains(q, ignoreCase = true) ||
                src.bookSourceGroup.orEmpty().contains(q, ignoreCase = true) ||
                src.bookSourceUrl.contains(q, ignoreCase = true) ||
                src.bookSourceComment.orEmpty().contains(q, ignoreCase = true)
        }
    }

    val collapseFraction by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / collapseRangePx).coerceIn(0f, 1f)
        }
    }

    val enabledCount = remember(sources) { sources.count { it.enabled } }

    Box(modifier = modifier.fillMaxSize()) {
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
                    bottom = if (selectionMode) navBarBottomDp + 108.dp else navBarBottomDp + 36.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(9.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                // Search Filter Bar
                item(key = "__bs_search__") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(15.dp))
                            .background(MiuixTheme.colorScheme.surface)
                            .padding(horizontal = 12.dp, vertical = 11.dp),
                    ) {
                        Icon(
                            imageVector = MiuixReaderIcons.Search,
                            contentDescription = null,
                            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.size(17.dp),
                        )
                        Box(modifier = Modifier.weight(1f)) {
                            if (filterQuery.isEmpty()) {
                                Text(
                                    text = "筛选书源名、分组或网址…",
                                    fontSize = 14.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                            BasicTextField(
                                value = filterQuery,
                                onValueChange = { filterQuery = it },
                                singleLine = true,
                                textStyle = TextStyle(fontSize = 14.sp, color = MiuixTheme.colorScheme.onSurface),
                                cursorBrush = SolidColor(MiuixTheme.colorScheme.primary),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (filterQuery.isNotEmpty()) {
                            Text(
                                text = "清除",
                                fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier.clickable { filterQuery = "" },
                            )
                        }
                    }
                }

                // Expandable Import Panel
                if (showImportPanel) {
                    item(key = "__bs_import__") {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(14.dp),
                            ) {
                                Text(
                                    text = "导入 Legado 书源",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MiuixTheme.colorScheme.onSurface,
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    SourceActionPill(
                                        label = if (busyImporting) "导入中…" else "坚果云备份",
                                        primary = true,
                                        modifier = Modifier.weight(1.2f),
                                        onClick = {
                                            if (busyImporting) return@SourceActionPill
                                            val cfg = settings.toWebDavConfig()
                                            if (!cfg.isConfigured) {
                                                statusBanner = "请先在「设置 -> 同步与备份」配置 WebDAV 账号"
                                                return@SourceActionPill
                                            }
                                            busyImporting = true
                                            statusBanner = "正在从最新安卓备份提取 bookSource.json…"
                                            scope.launch {
                                                val res = WebDavSyncEngine.importBookSourcesFromLatestBackup(cfg)
                                                busyImporting = false
                                                res.fold(
                                                    onSuccess = { (fileName, imported) ->
                                                        onImportSources(imported, fileName)
                                                        statusBanner = "已从 $fileName 导入 ${imported.size} 个书源"
                                                    },
                                                    onFailure = { err ->
                                                        statusBanner = err.message ?: "导入失败"
                                                    },
                                                )
                                            }
                                        },
                                    )
                                    SourceActionPill(
                                        label = "网络链接",
                                        primary = false,
                                        modifier = Modifier.weight(1f),
                                        onClick = { showUrlInput = !showUrlInput },
                                    )
                                    SourceActionPill(
                                        label = "本地 JSON",
                                        primary = false,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            if (busyImporting) return@SourceActionPill
                                            PlatformBridge.pickTextDocument { raw ->
                                                if (raw != null) {
                                                    val parsed = BookSourceEngine.parseBookSourcesJson(raw)
                                                    if (parsed.isEmpty()) {
                                                        statusBanner = "所选文件未解析到有效 Legado 书源 JSON"
                                                    } else {
                                                        onImportSources(parsed, "本地文件")
                                                        statusBanner = "已导入 ${parsed.size} 个书源"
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
                                            if (urlInput.isEmpty()) {
                                                Text(
                                                    text = "粘贴书源 JSON 订阅链接…",
                                                    fontSize = 13.sp,
                                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                                )
                                            }
                                            BasicTextField(
                                                value = urlInput,
                                                onValueChange = { urlInput = it },
                                                singleLine = true,
                                                textStyle = TextStyle(fontSize = 13.sp, color = MiuixTheme.colorScheme.onSurface),
                                                cursorBrush = SolidColor(MiuixTheme.colorScheme.primary),
                                                modifier = Modifier.fillMaxWidth(),
                                            )
                                        }
                                        SourceActionPill(
                                            label = "拉取",
                                            primary = true,
                                            onClick = {
                                                if (busyImporting || urlInput.isBlank()) return@SourceActionPill
                                                busyImporting = true
                                                statusBanner = "正在拉取网络书源…"
                                                scope.launch {
                                                    val res = BookSourceEngine.importFromUrl(urlInput)
                                                    busyImporting = false
                                                    res.fold(
                                                        onSuccess = { imported ->
                                                            onImportSources(imported, "网络链接")
                                                            urlInput = ""
                                                            showUrlInput = false
                                                            statusBanner = "已从链接导入 ${imported.size} 个书源"
                                                        },
                                                        onFailure = { err ->
                                                            statusBanner = err.message ?: "拉取失败"
                                                        },
                                                    )
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Filter & Group Chips (Android Legado parity)
                item(key = "__bs_groups__") {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                    ) {
                        GroupFilterChip("全部 (${sources.size})", selectedFilter == "ALL") { selectedFilter = "ALL" }
                        GroupFilterChip("已启用 ($enabledCount)", selectedFilter == "ENABLED") { selectedFilter = "ENABLED" }
                        GroupFilterChip("已禁用 (${sources.size - enabledCount})", selectedFilter == "DISABLED") { selectedFilter = "DISABLED" }
                        GroupFilterChip("JS 书源", selectedFilter == "JS") { selectedFilter = "JS" }
                        allGroups.take(18).forEach { grp ->
                            val key = "GRP:$grp"
                            GroupFilterChip(grp, selectedFilter == key) { selectedFilter = key }
                        }
                    }
                }

                // Status Feedback Banner
                if (!statusBanner.isNullOrBlank()) {
                    item(key = "__bs_status__") {
                        Text(
                            text = statusBanner!!,
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                }

                // Empty State
                if (filteredSources.isEmpty()) {
                    item(key = "__bs_empty__") {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.fillMaxWidth().padding(28.dp),
                            ) {
                                Text(
                                    text = if (sources.isEmpty()) "暂无书源" else "当前筛选下无匹配书源",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MiuixTheme.colorScheme.onSurface,
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "点击右上角「+」从坚果云备份、网络链接或本地 JSON 导入",
                                    fontSize = 12.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        }
                    }
                }

                // Source List Items
                items(filteredSources, key = { it.bookSourceUrl }) { src ->
                    val isChecked = src.bookSourceUrl in selectedUrls
                    val testMsg = testStatusMap[src.bookSourceUrl]
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClick = {
                                    if (selectionMode) {
                                        PlatformBridge.hapticLight()
                                        selectedUrls = if (isChecked) {
                                            selectedUrls - src.bookSourceUrl
                                        } else {
                                            selectedUrls + src.bookSourceUrl
                                        }
                                    }
                                },
                                onLongClick = {
                                    PlatformBridge.hapticMedium()
                                    selectionMode = true
                                    selectedUrls = selectedUrls + src.bookSourceUrl
                                },
                            ),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                        ) {
                            if (selectionMode) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(
                                            if (isChecked) MiuixTheme.colorScheme.primary
                                            else MiuixTheme.colorScheme.surfaceContainer,
                                        )
                                        .border(
                                            1.dp,
                                            if (isChecked) MiuixTheme.colorScheme.primary
                                            else MiuixTheme.colorScheme.outline.copy(alpha = 0.45f),
                                            RoundedCornerShape(6.dp),
                                        ),
                                ) {
                                    if (isChecked) {
                                        Icon(
                                            imageVector = MiuixReaderIcons.Check,
                                            contentDescription = null,
                                            tint = MiuixTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(13.dp),
                                        )
                                    }
                                }
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Text(
                                        text = src.bookSourceName.ifBlank { src.bookSourceUrl },
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MiuixTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    SourceMetaBadge(
                                        text = sourceTypeLabel(src.bookSourceType),
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    )
                                    SourceMetaBadge(
                                        text = if (src.usesJsScripting) "JS" else "规则",
                                        color = if (src.usesJsScripting) Color(0xFF7C3AED) else MiuixTheme.colorScheme.primary,
                                    )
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
                                if (!testMsg.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = testMsg,
                                        fontSize = 11.sp,
                                        color = if (testMsg.startsWith("✓")) Color(0xFF10B981) else Color(0xFFEF4444),
                                    )
                                }
                            }

                            if (!selectionMode) {
                                Text(
                                    text = "测试",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MiuixTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.12f))
                                        .clickable {
                                            PlatformBridge.hapticLight()
                                            testStatusMap[src.bookSourceUrl] = "测试中…"
                                            scope.launch {
                                                val res = BookSourceEngine.testSourceSearch(src)
                                                testStatusMap[src.bookSourceUrl] = res.fold(
                                                    onSuccess = { n ->
                                                        if (n > 0) "✓ 搜索正常（命中 $n 本）" else "✗ 未搜到结果"
                                                    },
                                                    onFailure = { err -> "✗ ${err.message ?: "请求失败"}" },
                                                )
                                            }
                                        }
                                        .padding(horizontal = 8.dp, vertical = 5.dp),
                                )
                                Switch(
                                    checked = src.enabled,
                                    onCheckedChange = { on ->
                                        val next = sources.map {
                                            if (it.bookSourceUrl == src.bookSourceUrl) it.copy(enabled = on) else it
                                        }
                                        onUpdateSources(next)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Top Bar with Back Button, Multi-Select Toggle & Import Toggle
        Box(modifier = Modifier.align(Alignment.TopCenter)) {
            MiuixMorphingTopBar(
                title = "书源管理",
                subtitle = "共 ${sources.size} 个 · 已启用 $enabledCount 个",
                collapseFraction = collapseFraction,
                isScrolling = listState.isScrollInProgress,
                backdrop = backdrop,
                blurEnabled = settings.enableSoftGlowBlur,
                actions = {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .height(34.dp)
                            .clip(RoundedCornerShape(17.dp))
                            .background(
                                if (selectionMode) MiuixTheme.colorScheme.primary
                                else MiuixTheme.colorScheme.surface.copy(alpha = 0.85f),
                            )
                            .hyperOsPressScale(pressedScale = 0.92f, hapticOnTap = true) {
                                selectionMode = !selectionMode
                                if (!selectionMode) selectedUrls = emptySet()
                            }
                            .padding(horizontal = 12.dp),
                    ) {
                        Text(
                            text = if (selectionMode) "完成" else "多选",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selectionMode) MiuixTheme.colorScheme.onPrimary else MiuixTheme.colorScheme.onSurface,
                        )
                    }
                    MiuixGlassHighlightButton(
                        icon = MiuixReaderIcons.Plus,
                        contentDescription = "导入书源",
                        backdrop = backdrop,
                        blurEnabled = settings.enableSoftGlowBlur,
                        highlighted = showImportPanel,
                        onClick = { showImportPanel = !showImportPanel },
                    )
                    MiuixGlassHighlightButton(
                        icon = MiuixReaderIcons.BackChevron,
                        contentDescription = "返回设置",
                        backdrop = backdrop,
                        blurEnabled = settings.enableSoftGlowBlur,
                        highlighted = false,
                        onClick = onBack,
                    )
                },
            )
        }

        // Floating Miuix Batch Selection Action Bar (Android Legado Select All / Invert / Enable / Disable / Pin / Delete)
        AnimatedVisibility(
            visible = selectionMode,
            enter = fadeIn(tween(200)) + slideInVertically(tween(260, easing = HyperOsMotion.EaseOutQuint)) { it },
            exit = fadeOut(tween(150)) + slideOutVertically(tween(200)) { it },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 12.dp, vertical = navBarBottomDp + 14.dp),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .miuixSoftGlowSurface(
                        backdrop = backdrop,
                        shape = RoundedCornerShape(22.dp),
                        blurEnabled = settings.enableSoftGlowBlur,
                        elevation = 14.dp,
                        highlightSize = GlassHighlightSize.BIG,
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "已选 ${selectedUrls.size} / ${filteredSources.size}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "全选",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.primary,
                            modifier = Modifier.clickable {
                                PlatformBridge.hapticLight()
                                selectedUrls = filteredSources.map { it.bookSourceUrl }.toSet()
                            },
                        )
                        Text(
                            text = "反选",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = MiuixTheme.colorScheme.primary,
                            modifier = Modifier.clickable {
                                PlatformBridge.hapticLight()
                                val currentFiltered = filteredSources.map { it.bookSourceUrl }.toSet()
                                selectedUrls = currentFiltered - selectedUrls
                            },
                        )
                        Text(
                            text = "清空选择",
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.clickable {
                                PlatformBridge.hapticLight()
                                selectedUrls = emptySet()
                            },
                        )
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    BatchPill("启用", enabled = selectedUrls.isNotEmpty(), modifier = Modifier.weight(1f)) {
                        val next = sources.map {
                            if (it.bookSourceUrl in selectedUrls) it.copy(enabled = true) else it
                        }
                        onUpdateSources(next)
                        statusBanner = "已批量启用 ${selectedUrls.size} 个书源"
                    }
                    BatchPill("禁用", enabled = selectedUrls.isNotEmpty(), modifier = Modifier.weight(1f)) {
                        val next = sources.map {
                            if (it.bookSourceUrl in selectedUrls) it.copy(enabled = false) else it
                        }
                        onUpdateSources(next)
                        statusBanner = "已批量禁用 ${selectedUrls.size} 个书源"
                    }
                    BatchPill("置顶", enabled = selectedUrls.isNotEmpty(), modifier = Modifier.weight(1f)) {
                        val minOrder = (sources.minOfOrNull { it.customOrder } ?: 0) - selectedUrls.size - 1
                        var cursor = minOrder
                        val next = sources.map {
                            if (it.bookSourceUrl in selectedUrls) it.copy(customOrder = cursor++) else it
                        }.sortedBy { it.customOrder }
                        onUpdateSources(next)
                        statusBanner = "已将 ${selectedUrls.size} 个书源置顶"
                    }
                    BatchPill(
                        label = "删除",
                        enabled = selectedUrls.isNotEmpty(),
                        danger = true,
                        modifier = Modifier.weight(1f),
                    ) {
                        val delCount = selectedUrls.size
                        val next = sources.filterNot { it.bookSourceUrl in selectedUrls }
                        onUpdateSources(next)
                        selectedUrls = emptySet()
                        statusBanner = "已批量删除 $delCount 个书源"
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) MiuixTheme.colorScheme.primary.copy(alpha = 0.16f)
                else MiuixTheme.colorScheme.surface,
            )
            .border(
                width = 0.8.dp,
                color = if (selected) MiuixTheme.colorScheme.primary.copy(alpha = 0.45f)
                else MiuixTheme.colorScheme.outline.copy(alpha = 0.22f),
                shape = RoundedCornerShape(12.dp),
            )
            .hyperOsPressScale(pressedScale = 0.94f, hapticOnTap = true, onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp),
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}

@Composable
private fun SourceMetaBadge(
    text: String,
    color: Color,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 5.dp, vertical = 1.dp),
    ) {
        Text(
            text = text,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            color = color,
        )
    }
}

@Composable
private fun SourceActionPill(
    label: String,
    primary: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (primary) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.surfaceContainer)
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

@Composable
private fun BatchPill(
    label: String,
    enabled: Boolean,
    danger: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val fg = when {
        !enabled -> MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.4f)
        danger -> Color(0xFFEF4444)
        else -> MiuixTheme.colorScheme.onSurface
    }
    val bg = when {
        !enabled -> MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.5f)
        danger -> Color(0xFFEF4444).copy(alpha = 0.14f)
        else -> MiuixTheme.colorScheme.surfaceContainer
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(RoundedCornerShape(11.dp))
            .background(bg)
            .then(
                if (enabled) {
                    Modifier.hyperOsPressScale(pressedScale = 0.93f, hapticOnTap = true, onClick = onClick)
                } else {
                    Modifier
                },
            )
            .padding(vertical = 8.dp),
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = fg,
        )
    }
}
