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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.miuixreader.engine.reader.ReaderTapZoneMode
import io.miuixreader.engine.reader.ReaderTransitionMode
import io.miuixreader.engine.sync.BackupRestorePayload
import io.miuixreader.engine.sync.RemoteBackupZip
import io.miuixreader.engine.sync.RemoteWebDavBook
import io.miuixreader.engine.sync.WebDavConfig
import io.miuixreader.engine.sync.WebDavSyncEngine
import io.miuixreader.engine.sync.toWebDavConfig
import io.miuixreader.engine.txt.LegadoTxtTocEngine
import io.miuixreader.model.LocalBook
import io.miuixreader.platform.ImportedBookFile
import io.miuixreader.platform.PlatformBridge
import io.miuixreader.ui.miuix.MiuixGlassDropdownPreference
import io.miuixreader.ui.miuix.MiuixMorphingTopBar
import io.miuixreader.ui.miuix.MiuixSegmentedTabs
import io.miuixreader.ui.miuix.hyperOsPressScale
import io.miuixreader.ui.theme.ReaderSettings
import io.miuixreader.ui.theme.ReadingPalette
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SliderPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

@Composable
fun StatsScreen(
    books: List<LocalBook>,
    blurEnabled: Boolean,
    isLandscape16x9: Boolean,
    sharedBackdrop: LayerBackdrop?,
    modifier: Modifier = Modifier,
) {
    val totalMinutes = (books.sumOf { it.readTimeMillis } / 60_000L).coerceAtLeast(0L)
    val readingCount = books.count { it.durChapterIndex > 0 || it.durChapterPos > 0 }
    val scrollState = rememberScrollState()
    val backdrop = sharedBackdrop ?: rememberLayerBackdrop()
    val density = LocalDensity.current
    val collapseRangePx = with(density) { 48.dp.toPx() }
    val statusBarTopDp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    val collapseFraction by remember {
        derivedStateOf { (scrollState.value / collapseRangePx).coerceIn(0f, 1f) }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop)
                .background(MiuixTheme.colorScheme.background),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(
                        start = 12.dp,
                        end = 12.dp,
                        top = statusBarTopDp + 94.dp,
                        bottom = if (isLandscape16x9) 24.dp else 110.dp,
                    ),
            ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                StatTile(
                    title = "本地藏书",
                    value = "${books.size}",
                    unit = "本",
                    modifier = Modifier.weight(1f),
                )
                StatTile(
                    title = "正在阅读",
                    value = "$readingCount",
                    unit = "本",
                    modifier = Modifier.weight(1f),
                )
                StatTile(
                    title = "累计时长",
                    value = "$totalMinutes",
                    unit = "分钟",
                    modifier = Modifier.weight(1f),
                )
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Legado WebDAV 互通同步已就绪",
                        style = MiuixTheme.textStyles.title3,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "本地阅读进度已通过 iOS NSUserDefaults 持久化，并支持与 HapeLee/legado-with-MD3 互通同步 bookProgress/<书名>_<作者>.json 及 books/ 云端书籍，不会覆盖安卓在线书源。",
                        fontSize = 13.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
            }
        }

        Box(modifier = Modifier.align(Alignment.TopCenter)) {
            MiuixMorphingTopBar(
                title = "阅读统计",
                collapseFraction = collapseFraction,
                isScrolling = scrollState.isScrollInProgress,
                backdrop = backdrop,
                blurEnabled = blurEnabled,
            )
        }
    }
}

@Composable
private fun StatTile(
    title: String,
    value: String,
    unit: String,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = title,
                fontSize = 11.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = MiuixTheme.colorScheme.primary,
            )
            Text(
                text = unit,
                fontSize = 11.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

@Composable
fun SettingsScreen(
    settings: ReaderSettings,
    isLandscape16x9: Boolean,
    sharedBackdrop: LayerBackdrop?,
    webDavStatusSummary: String?,
    isWebDavSyncing: Boolean,
    onUpdateSettings: (ReaderSettings) -> Unit,
    onSyncAllWebDav: () -> Unit,
    onAndroidBackupRestored: (BackupRestorePayload, Boolean) -> String,
    onNavigateToBookshelf: () -> Unit,
    onRemoteBookDownloaded: (ImportedBookFile) -> Unit,
    onRescanSandbox: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()
    val backdrop = sharedBackdrop ?: rememberLayerBackdrop()
    val density = LocalDensity.current
    val collapseRangePx = with(density) { 48.dp.toPx() }
    val statusBarTopDp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottomDp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val scope = rememberCoroutineScope()

    var showAppearanceSheet by remember { mutableStateOf(false) }
    var showMotionSheet by remember { mutableStateOf(false) }
    var showWebDavConfigSheet by remember { mutableStateOf(false) }
    var showCloudHubSheet by remember { mutableStateOf(false) }
    var cloudHubTab by remember { mutableStateOf(0) }

    val collapseFraction by remember {
        derivedStateOf { (scrollState.value / collapseRangePx).coerceIn(0f, 1f) }
    }

    fun formatSpeed(v: Float): String {
        val tenths = (v * 10f).roundToInt()
        return "${tenths / 10}.${tenths % 10}×"
    }

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop)
                .background(MiuixTheme.colorScheme.background),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(
                        start = 12.dp,
                        end = 12.dp,
                        top = statusBarTopDp + 94.dp,
                        bottom = if (isLandscape16x9) 24.dp else 110.dp,
                    ),
            ) {
            SectionLabel("外观与交互动效")
            Card(modifier = Modifier.fillMaxWidth()) {
                Column {
                    val darkLabel = when {
                        settings.followSystemDark -> "跟随系统"
                        settings.forceDarkMode -> "深色"
                        else -> "浅色"
                    }
                    val blurLabel = if (settings.enableSoftGlowBlur) {
                        "模糊 ${settings.glassBlurRadiusDp.roundToInt()}dp · 透明 ${(settings.glassOpacity * 100).roundToInt()}%"
                    } else {
                        "柔光已关闭"
                    }
                    ArrowPreference(
                        title = "外观与 Miuix 高级材质",
                        summary = "$darkLabel · ${if (settings.gridLayout) "封面网格" else "紧凑列表"} · $blurLabel",
                        onClick = {
                            PlatformBridge.hapticLight()
                            showAppearanceSheet = true
                        },
                    )
                    ArrowPreference(
                        title = "开关书动效与翻页手感",
                        summary = "开合速率 ${formatSpeed(settings.bookAnimSpeedScale)} · ${settings.transitionMode.displayName} (${(settings.parallaxFraction * 100).roundToInt()}%) · ${settings.tapZoneMode.displayName}",
                        onClick = {
                            PlatformBridge.hapticLight()
                            showMotionSheet = true
                        },
                    )
                    MiuixGlassDropdownPreference(
                        title = "默认阅读纸张主题",
                        summary = settings.palette.displayName,
                        items = ReadingPalette.entries.map { it.displayName },
                        selectedIndex = ReadingPalette.entries.indexOf(settings.palette),
                        backdrop = backdrop,
                        blurEnabled = settings.enableSoftGlowBlur,
                        onSelectedIndexChange = { idx ->
                            onUpdateSettings(
                                settings.copy(palette = ReadingPalette.fromIndex(idx)),
                            )
                        },
                    )
                }
            }

            SectionLabel("云同步与安卓备份（Legado WebDAV）")
            Card(modifier = Modifier.fillMaxWidth()) {
                Column {
                    val configured = settings.toWebDavConfig().isConfigured
                    ArrowPreference(
                        title = "WebDAV 账号与自动同步",
                        summary = if (configured) {
                            "${settings.webDavAccount} (/${settings.webDavSubDir.ifBlank { "" }}) · 自动同步${if (settings.webDavAutoSyncProgress) "已开" else "已关"}"
                        } else {
                            "未配置 · 点击填入坚果云 / Nextcloud / Alist 地址与应用密码"
                        },
                        onClick = {
                            PlatformBridge.hapticLight()
                            showWebDavConfigSheet = true
                        },
                    )
                    ArrowPreference(
                        title = if (isWebDavSyncing) "正在同步全部书籍进度…" else "立即双向同步全部进度",
                        summary = webDavStatusSummary ?: "按章节标题与时间戳智能匹配 TXT / EPUB 云端进度",
                        onClick = {
                            if (!isWebDavSyncing) {
                                PlatformBridge.hapticLight()
                                onSyncAllWebDav()
                            }
                        },
                    )
                    ArrowPreference(
                        title = "安卓备份恢复与云端书库",
                        summary = "只读恢复 backup*.zip 书架进度 · 浏览下载 books/ 原文件",
                        onClick = {
                            PlatformBridge.hapticLight()
                            showCloudHubSheet = true
                        },
                    )
                }
            }

            SectionLabel("本地书库与关于")
            Card(modifier = Modifier.fillMaxWidth()) {
                Column {
                    ArrowPreference(
                        title = "重新扫描本地书库目录",
                        summary = "扫描「文件 App -> 我的 iPhone -> Miuix Reader -> books」",
                        onClick = onRescanSandbox,
                    )
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                        Text(
                            text = "Miuix Reader · iOS 16 (v1.4.0 全功能体验优化版)",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "聚合去重搜书、半幅详情弹窗、阅读页快捷换源、目录滑块与精装莫兰迪封面；支持 TXT / EPUB / PDFKit 与 JavaScriptCore 书源运行时。",
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }
            }
        }

        Box(modifier = Modifier.align(Alignment.TopCenter)) {
            MiuixMorphingTopBar(
                title = "设置",
                collapseFraction = collapseFraction,
                isScrolling = scrollState.isScrollInProgress,
                backdrop = backdrop,
                blurEnabled = settings.enableSoftGlowBlur,
            )
        }

        // Sub-sheet 1: Appearance & Miuix Glass Materials
        OverlayBottomSheet(
            show = showAppearanceSheet,
            title = "外观与 Miuix 高级材质",
            insideMargin = DpSize(16.dp, 0.dp),
            defaultWindowInsetsPadding = false,
            onDismissRequest = { showAppearanceSheet = false },
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(if (isLandscape16x9) 0.82f else 0.72f)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = navBarBottomDp + 24.dp),
            ) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        SwitchPreference(
                            title = "跟随系统深色模式",
                            summary = "自动切换 HyperOS 浅色与深色皮肤",
                            checked = settings.followSystemDark,
                            onCheckedChange = {
                                onUpdateSettings(settings.copy(followSystemDark = it))
                            },
                        )
                        if (!settings.followSystemDark) {
                            SwitchPreference(
                                title = "深色模式",
                                summary = "手动启用暗色界面",
                                checked = settings.forceDarkMode,
                                onCheckedChange = {
                                    onUpdateSettings(settings.copy(forceDarkMode = it))
                                },
                            )
                        }
                        SwitchPreference(
                            title = "书架默认封面网格",
                            summary = "SE 3 竖屏 3 列 / 横屏 16:9 5 列自适应",
                            checked = settings.gridLayout,
                            onCheckedChange = {
                                onUpdateSettings(settings.copy(gridLayout = it))
                            },
                        )
                    }
                }

                Card(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        SwitchPreference(
                            title = "Miuix 柔光毛玻璃与顶栏模糊渐变",
                            summary = "1/2~1/16 降采样金字塔 Metal 高斯模糊与双峰高光",
                            checked = settings.enableSoftGlowBlur,
                            onCheckedChange = {
                                onUpdateSettings(settings.copy(enableSoftGlowBlur = it))
                            },
                        )
                        SliderPreference(
                            value = settings.glassOpacity,
                            onValueChange = {
                                onUpdateSettings(settings.copy(glassOpacity = (it * 100f).roundToInt() / 100f))
                            },
                            title = "全局高级材质不透明度",
                            summary = "调节顶栏、底栏、按钮与阅读 HUD（不含列表弹窗）",
                            valueText = "${(settings.glassOpacity * 100).roundToInt()}%",
                            valueRange = 0.15f..0.90f,
                            enabled = settings.enableSoftGlowBlur,
                        )
                        SliderPreference(
                            value = settings.glassBlurRadiusDp,
                            onValueChange = {
                                onUpdateSettings(settings.copy(glassBlurRadiusDp = it.roundToInt().toFloat()))
                            },
                            title = "全局高级材质模糊半径",
                            summary = "调节全局背景模糊强度（不含列表弹窗）",
                            valueText = "${settings.glassBlurRadiusDp.roundToInt()} dp",
                            valueRange = 8f..48f,
                            enabled = settings.enableSoftGlowBlur,
                        )
                        SliderPreference(
                            value = settings.glassHighlightAngleDeg,
                            onValueChange = {
                                onUpdateSettings(settings.copy(glassHighlightAngleDeg = (it / 5f).roundToInt() * 5f))
                            },
                            title = "材质高光角度",
                            summary = "默认 45° 为左上—右下对角双峰高光",
                            valueText = "${settings.glassHighlightAngleDeg.roundToInt()}°",
                            valueRange = 0f..180f,
                        )
                        SliderPreference(
                            value = settings.glassHighlightWidthDp,
                            onValueChange = {
                                onUpdateSettings(settings.copy(glassHighlightWidthDp = (it * 10f).roundToInt() / 10f))
                            },
                            title = "材质高光粗细",
                            summary = "调节玻璃边缘镜面高光描边宽度",
                            valueText = "${settings.glassHighlightWidthDp} dp",
                            valueRange = 0.4f..2.4f,
                        )
                    }
                }
            }
        }

        // Sub-sheet 2: Book Open/Close Speed & Page Turn Motion
        OverlayBottomSheet(
            show = showMotionSheet,
            title = "开关书动效与翻页手感",
            insideMargin = DpSize(16.dp, 0.dp),
            defaultWindowInsetsPadding = false,
            onDismissRequest = { showMotionSheet = false },
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(if (isLandscape16x9) 0.80f else 0.64f)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = navBarBottomDp + 24.dp),
            ) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        SliderPreference(
                            value = settings.bookAnimSpeedScale,
                            onValueChange = { v ->
                                val rounded = (v * 10f).roundToInt() / 10f
                                onUpdateSettings(settings.copy(bookAnimSpeedScale = rounded.coerceIn(0.5f, 2.0f)))
                            },
                            title = "书籍打开 / 关闭动画速率",
                            summary = "1.0× 为舒缓优雅默认速率，向左更慢、向右更快",
                            valueText = formatSpeed(settings.bookAnimSpeedScale),
                            valueRange = 0.5f..2.0f,
                        )
                        MiuixGlassDropdownPreference(
                            title = "默认翻页动画",
                            summary = settings.transitionMode.description,
                            items = ReaderTransitionMode.entries.map { it.displayName },
                            selectedIndex = ReaderTransitionMode.entries.indexOf(settings.transitionMode),
                            backdrop = backdrop,
                            blurEnabled = settings.enableSoftGlowBlur,
                            onSelectedIndexChange = { idx ->
                                onUpdateSettings(
                                    settings.copy(transitionMode = ReaderTransitionMode.fromIndex(idx)),
                                )
                            },
                        )
                        SliderPreference(
                            value = settings.parallaxFraction,
                            onValueChange = {
                                onUpdateSettings(settings.copy(parallaxFraction = (it * 100f).roundToInt() / 100f))
                            },
                            title = "视差翻页底层位移比例",
                            summary = "参考 HapeLee/legado-with-MD3 默认 22%",
                            valueText = "${(settings.parallaxFraction * 100).roundToInt()}%",
                            valueRange = 0.10f..0.45f,
                        )
                        MiuixGlassDropdownPreference(
                            title = "点击翻页热区",
                            summary = settings.tapZoneMode.description,
                            items = ReaderTapZoneMode.entries.map { it.displayName },
                            selectedIndex = ReaderTapZoneMode.entries.indexOf(settings.tapZoneMode),
                            backdrop = backdrop,
                            blurEnabled = settings.enableSoftGlowBlur,
                            onSelectedIndexChange = { idx ->
                                onUpdateSettings(
                                    settings.copy(tapZoneMode = ReaderTapZoneMode.fromIndex(idx)),
                                )
                            },
                        )
                    }
                }
            }
        }

        // Sub-sheet 3: WebDAV Configuration, Connection Test & Auto-Sync Toggle
        OverlayBottomSheet(
            show = showWebDavConfigSheet,
            title = "WebDAV 账号与同步策略",
            insideMargin = DpSize(16.dp, 0.dp),
            defaultWindowInsetsPadding = false,
            onDismissRequest = { showWebDavConfigSheet = false },
        ) {
            var urlInput by remember(showWebDavConfigSheet) { mutableStateOf(settings.webDavServerUrl) }
            var subDirInput by remember(showWebDavConfigSheet) { mutableStateOf(settings.webDavSubDir) }
            var accountInput by remember(showWebDavConfigSheet) { mutableStateOf(settings.webDavAccount) }
            var passwordInput by remember(showWebDavConfigSheet) { mutableStateOf(settings.webDavPassword) }
            var showPassword by remember { mutableStateOf(false) }
            var testResultText by remember(showWebDavConfigSheet) { mutableStateOf<String?>(null) }
            var testing by remember { mutableStateOf(false) }

            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = navBarBottomDp + 24.dp),
            ) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    SwitchPreference(
                        title = "打开与退出书籍时自动同步进度",
                        summary = "仅同步 bookProgress/*.json，严格不覆盖安卓在线书源",
                        checked = settings.webDavAutoSyncProgress,
                        onCheckedChange = {
                            onUpdateSettings(settings.copy(webDavAutoSyncProgress = it))
                        },
                    )
                }

                WebDavInputField(
                    label = "服务器地址（坚果云默认 https://dav.jianguoyun.com/dav/）",
                    value = urlInput,
                    placeholder = "https://dav.jianguoyun.com/dav/",
                    onValueChange = { urlInput = it },
                )
                WebDavInputField(
                    label = "同步子目录（与 Legado 保持一致，通常为 legado）",
                    value = subDirInput,
                    placeholder = "legado",
                    onValueChange = { subDirInput = it },
                )
                WebDavInputField(
                    label = "账号 / 邮箱",
                    value = accountInput,
                    placeholder = "输入 WebDAV 账号",
                    onValueChange = { accountInput = it },
                )
                WebDavInputField(
                    label = "应用密码 / Token（坚果云请在网页端安全选项生成）",
                    value = passwordInput,
                    placeholder = "输入应用专用密码",
                    isPassword = !showPassword,
                    trailingLabel = if (showPassword) "隐藏" else "显示",
                    onTrailingClick = { showPassword = !showPassword },
                    onValueChange = { passwordInput = it },
                )

                if (!testResultText.isNullOrBlank()) {
                    Text(
                        text = testResultText!!,
                        fontSize = 12.sp,
                        color = if (testResultText!!.startsWith("连接成功")) {
                            MiuixTheme.colorScheme.primary
                        } else {
                            MiuixTheme.colorScheme.onSurfaceVariantSummary
                        },
                        modifier = Modifier.padding(horizontal = 4.dp),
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
                                onUpdateSettings(
                                    settings.copy(
                                        webDavServerUrl = urlInput.trim().ifBlank { "https://dav.jianguoyun.com/dav/" },
                                        webDavSubDir = subDirInput.trim(),
                                        webDavAccount = accountInput.trim(),
                                        webDavPassword = passwordInput,
                                    ),
                                )
                                showWebDavConfigSheet = false
                            }
                            .padding(vertical = 13.dp),
                    ) {
                        Text(
                            text = "仅保存",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                    }

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1.3f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MiuixTheme.colorScheme.primary)
                            .hyperOsPressScale(hapticOnTap = true) {
                                if (testing) return@hyperOsPressScale
                                val cfg = WebDavConfig(
                                    serverUrl = urlInput.trim().ifBlank { "https://dav.jianguoyun.com/dav/" },
                                    subDir = subDirInput.trim(),
                                    account = accountInput.trim(),
                                    password = passwordInput,
                                )
                                onUpdateSettings(
                                    settings.copy(
                                        webDavServerUrl = cfg.serverUrl,
                                        webDavSubDir = cfg.subDir,
                                        webDavAccount = cfg.account,
                                        webDavPassword = cfg.password,
                                    ),
                                )
                                testing = true
                                testResultText = "正在连接并扫描安卓备份与云端进度…"
                                scope.launch {
                                    val res = WebDavSyncEngine.testAndPrepare(cfg)
                                    testing = false
                                    testResultText = res.fold(
                                        onSuccess = { it },
                                        onFailure = { it.message ?: "连接失败" },
                                    )
                                }
                            }
                            .padding(vertical = 13.dp),
                    ) {
                        Text(
                            text = if (testing) "测试中…" else "保存并测试连接",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.onPrimary,
                        )
                    }
                }
            }
        }

        // Sub-sheet 4: Unified Cloud Hub (Tab 0: Android backup*.zip restore | Tab 1: WebDAV books/ browser)
        OverlayBottomSheet(
            show = showCloudHubSheet,
            title = "安卓备份与云端书库",
            insideMargin = DpSize(16.dp, 0.dp),
            defaultWindowInsetsPadding = false,
            onDismissRequest = { showCloudHubSheet = false },
        ) {
            var loadingBackups by remember(showCloudHubSheet) { mutableStateOf(true) }
            var backupZips by remember(showCloudHubSheet) { mutableStateOf<List<RemoteBackupZip>>(emptyList()) }
            var backupStatus by remember(showCloudHubSheet) { mutableStateOf("正在扫描云端 backup*.zip 备份…") }
            var restoringName by remember { mutableStateOf<String?>(null) }
            var restoredPayload by remember(showCloudHubSheet) { mutableStateOf<BackupRestorePayload?>(null) }

            var loadingBooks by remember(showCloudHubSheet) { mutableStateOf(true) }
            var remoteBooks by remember(showCloudHubSheet) { mutableStateOf<List<RemoteWebDavBook>>(emptyList()) }
            var cloudBookStatus by remember(showCloudHubSheet) { mutableStateOf("正在读取云端 books/ 目录…") }
            var downloadingName by remember { mutableStateOf<String?>(null) }

            LaunchedEffect(showCloudHubSheet, cloudHubTab) {
                if (!showCloudHubSheet) return@LaunchedEffect
                if (cloudHubTab == 0) {
                    loadingBackups = true
                    val res = WebDavSyncEngine.listBackupZips(settings.toWebDavConfig())
                    loadingBackups = false
                    res.fold(
                        onSuccess = { list ->
                            backupZips = list
                            backupStatus = if (list.isEmpty()) {
                                "未在 ${settings.toWebDavConfig().rootUrl()} 下发现 backup*.zip 备份文件"
                            } else {
                                "发现 ${list.size} 份安卓备份（最新：${list.first().fileName}），点击即可只读恢复"
                            }
                        },
                        onFailure = { err ->
                            backupZips = emptyList()
                            backupStatus = err.message ?: "扫描失败，请先检查 WebDAV 配置"
                        },
                    )
                } else {
                    loadingBooks = true
                    val res = WebDavSyncEngine.listRemoteBooks(settings.toWebDavConfig())
                    loadingBooks = false
                    res.fold(
                        onSuccess = { list ->
                            remoteBooks = list
                            cloudBookStatus = if (list.isEmpty()) {
                                "云端 books/ 暂无原文件（安卓自动备份仅传 backup*.zip；可在安卓端长按本地书上传至 WebDAV，或通过「文件」导入后自动继承进度）"
                            } else {
                                "共发现 ${list.size} 本云端原文件，点击下载到本地书架"
                            }
                        },
                        onFailure = { err ->
                            remoteBooks = emptyList()
                            cloudBookStatus = err.message ?: "读取失败，请先检查 WebDAV 配置"
                        },
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(if (isLandscape16x9) 0.80f else 0.70f),
            ) {
                MiuixSegmentedTabs(
                    tabs = listOf("安卓备份 (zip)", "云端书库 (books/)"),
                    selectedIndex = cloudHubTab,
                    onSelected = { cloudHubTab = it },
                    modifier = Modifier.padding(bottom = 10.dp),
                )

                if (cloudHubTab == 0) {
                    Text(
                        text = backupStatus,
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(bottom = 10.dp),
                    )
                    val payload = restoredPayload
                    if (payload != null) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MiuixTheme.colorScheme.primary)
                                    .hyperOsPressScale(hapticOnTap = true) {
                                        showCloudHubSheet = false
                                        onNavigateToBookshelf()
                                    }
                                    .padding(vertical = 10.dp),
                            ) {
                                Text(
                                    text = "前往书架查看",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MiuixTheme.colorScheme.onPrimary,
                                )
                            }
                            if (payload.allBookshelfEntries.size > payload.localBookEntries.size) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1.25f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MiuixTheme.colorScheme.surfaceContainer)
                                        .hyperOsPressScale(hapticOnTap = true) {
                                            backupStatus = onAndroidBackupRestored(payload, true)
                                        }
                                        .padding(vertical = 10.dp),
                                ) {
                                    Text(
                                        text = "同步全部 ${payload.allBookshelfEntries.size} 本",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MiuixTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                        ) {
                            Text(
                                text = "安卓本地书 (${payload.localBookEntries.size} 本) · 总计 ${payload.allBookshelfEntries.size} 本",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "返回列表",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.primary,
                                modifier = Modifier
                                    .clickable { restoredPayload = null }
                                    .padding(start = 10.dp, top = 2.dp, bottom = 2.dp),
                            )
                        }
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = navBarBottomDp + 24.dp),
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                        ) {
                            val displayEntries = payload.localBookEntries.ifEmpty { payload.allBookshelfEntries }
                            items(displayEntries.size, key = { idx -> "${idx}_${displayEntries[idx].bookUrl}" }) { idx ->
                                val entry = displayEntries[idx]
                                Card(modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(3.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 11.dp),
                                    ) {
                                        Text(
                                            text = entry.name.ifBlank { "未命名书籍" },
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = MiuixTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val subLine = buildString {
                                            if (entry.author.isNotBlank()) append(entry.author)
                                            val ch = entry.durChapterTitle?.takeIf { it.isNotBlank() }
                                                ?: "第 ${entry.durChapterIndex + 1} 章"
                                            if (isNotEmpty()) append(" · ")
                                            append(ch)
                                        }
                                        Text(
                                            text = subLine,
                                            fontSize = 12.sp,
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    } else if (!loadingBackups && backupZips.isNotEmpty()) {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = navBarBottomDp + 24.dp),
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                        ) {
                            items(backupZips.size, key = { idx -> backupZips[idx].fileName }) { idx ->
                                val zip = backupZips[idx]
                                val isBusy = restoringName == zip.fileName
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .hyperOsPressScale(pressedScale = 0.98f, hapticOnTap = true) {
                                            if (restoringName != null) return@hyperOsPressScale
                                            restoringName = zip.fileName
                                            backupStatus = "正在下载并解压 ${zip.fileName}…"
                                            scope.launch {
                                                val res = WebDavSyncEngine.restoreFromBackupZip(
                                                    settings.toWebDavConfig(),
                                                    zip,
                                                )
                                                restoringName = null
                                                res.fold(
                                                    onSuccess = { loaded ->
                                                        val summary = onAndroidBackupRestored(loaded, true)
                                                        backupStatus = summary
                                                        restoredPayload = loaded
                                                    },
                                                    onFailure = { err ->
                                                        backupStatus = err.message ?: "恢复失败"
                                                    },
                                                )
                                            }
                                        },
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 13.dp),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Text(
                                                text = zip.fileName,
                                                fontSize = 14.sp,
                                                color = MiuixTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (idx == 0) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.14f))
                                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                                ) {
                                                    Text(
                                                        text = "最新",
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MiuixTheme.colorScheme.primary,
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            text = if (isBusy) "解压中…" else "恢复",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = MiuixTheme.colorScheme.primary,
                                            modifier = Modifier.padding(start = 10.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Text(
                        text = cloudBookStatus,
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(bottom = 10.dp),
                    )
                    if (!loadingBooks && remoteBooks.isNotEmpty()) {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = navBarBottomDp + 24.dp),
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                        ) {
                            items(remoteBooks, key = { it.fileName }) { entry ->
                                val isBusy = downloadingName == entry.fileName
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .hyperOsPressScale(pressedScale = 0.98f, hapticOnTap = true) {
                                            if (downloadingName != null) return@hyperOsPressScale
                                            downloadingName = entry.fileName
                                            cloudBookStatus = "正在下载：${entry.fileName}…"
                                            scope.launch {
                                                val dl = WebDavSyncEngine.downloadRemoteBook(
                                                    settings.toWebDavConfig(),
                                                    entry,
                                                )
                                                downloadingName = null
                                                dl.fold(
                                                    onSuccess = { imported ->
                                                        onRemoteBookDownloaded(imported)
                                                        cloudBookStatus = "已下载并导入书架：${imported.fileName}"
                                                    },
                                                    onFailure = { err ->
                                                        cloudBookStatus = err.message ?: "下载失败"
                                                    },
                                                )
                                            }
                                        },
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 13.dp),
                                    ) {
                                        Text(
                                            text = entry.fileName,
                                            fontSize = 14.sp,
                                            color = MiuixTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            text = if (isBusy) "下载中…" else "下载",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = MiuixTheme.colorScheme.primary,
                                            modifier = Modifier.padding(start = 10.dp),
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

@Composable
private fun WebDavInputField(
    label: String,
    value: String,
    placeholder: String,
    isPassword: Boolean = false,
    trailingLabel: String? = null,
    onTrailingClick: (() -> Unit)? = null,
    onValueChange: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(
            text = label,
            fontSize = 12.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(13.dp))
                .background(MiuixTheme.colorScheme.surfaceContainer)
                .padding(horizontal = 12.dp, vertical = 12.dp),
        ) {
            Box(modifier = Modifier.weight(1f)) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        fontSize = 14.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.7f),
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
                    textStyle = TextStyle(
                        fontSize = 14.sp,
                        color = MiuixTheme.colorScheme.onSurface,
                    ),
                    cursorBrush = SolidColor(MiuixTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (trailingLabel != null && onTrailingClick != null) {
                Text(
                    text = trailingLabel,
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.primary,
                    modifier = Modifier
                        .clickable(onClick = onTrailingClick)
                        .padding(start = 10.dp),
                )
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
    )
}
