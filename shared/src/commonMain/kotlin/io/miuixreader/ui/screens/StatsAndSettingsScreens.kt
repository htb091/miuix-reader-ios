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
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop)
                .background(MiuixTheme.colorScheme.background)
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

    var showWebDavConfigSheet by remember { mutableStateOf(false) }
    var showBackupRestoreSheet by remember { mutableStateOf(false) }
    var showCloudBooksSheet by remember { mutableStateOf(false) }

    val collapseFraction by remember {
        derivedStateOf { (scrollState.value / collapseRangePx).coerceIn(0f, 1f) }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop)
                .background(MiuixTheme.colorScheme.background)
                .verticalScroll(scrollState)
                .padding(
                    start = 12.dp,
                    end = 12.dp,
                    top = statusBarTopDp + 94.dp,
                    bottom = if (isLandscape16x9) 24.dp else 110.dp,
                ),
        ) {
            SectionLabel("Miuix 柔光材质与外观")
            Card(modifier = Modifier.fillMaxWidth()) {
                Column {
                    SwitchPreference(
                        title = "Miuix 柔光毛玻璃与顶栏模糊渐变",
                        summary = "启用 1/2~1/16 降采样金字塔 Metal 高斯模糊与双峰高光",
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
                        summary = "调节顶栏、底栏、按钮与阅读 HUD 透明度（不含列表弹窗）",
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
                        summary = "默认 45° 为 Miuix 左上—右下对角双峰高光",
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

            SectionLabel("翻页动效与阅读默认预设")
            Card(modifier = Modifier.fillMaxWidth()) {
                Column {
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
                }
            }

            SectionLabel("WebDAV 同步（HapeLee/legado-with-MD3 互通）")
            Card(modifier = Modifier.fillMaxWidth()) {
                Column {
                    val configured = settings.toWebDavConfig().isConfigured
                    ArrowPreference(
                        title = "WebDAV 服务器与账号配置",
                        summary = if (configured) {
                            "${settings.toWebDavConfig().rootUrl()} · 账号：${settings.webDavAccount}"
                        } else {
                            "未配置 · 点击填入坚果云 / Nextcloud / Alist 地址与应用密码"
                        },
                        onClick = { showWebDavConfigSheet = true },
                    )
                    ArrowPreference(
                        title = "从安卓 Legado 备份恢复（backup*.zip）",
                        summary = "只读解压云端最新 backupYYYY-MM-DD.zip，同步本地书进度与阅读时长",
                        onClick = {
                            PlatformBridge.hapticLight()
                            showBackupRestoreSheet = true
                        },
                    )
                    ArrowPreference(
                        title = if (isWebDavSyncing) "正在同步全部书籍进度…" else "立即双向同步全部进度",
                        summary = webDavStatusSummary ?: "智能匹配 bookProgress/<书名>_<作者>.json，按时间戳自动合并",
                        onClick = {
                            if (!isWebDavSyncing) {
                                PlatformBridge.hapticLight()
                                onSyncAllWebDav()
                            }
                        },
                    )
                    ArrowPreference(
                        title = "浏览并拉取云端书库（books/）",
                        summary = "从 Legado WebDAV 的 books/ 目录下载 TXT / EPUB / PDF 原文件",
                        onClick = {
                            PlatformBridge.hapticLight()
                            showCloudBooksSheet = true
                        },
                    )
                    SwitchPreference(
                        title = "打开与退出书籍时自动同步进度",
                        summary = "仅同步 bookProgress/*.json，严格不覆盖安卓在线书源",
                        checked = settings.webDavAutoSyncProgress,
                        onCheckedChange = {
                            onUpdateSettings(settings.copy(webDavAutoSyncProgress = it))
                        },
                    )
                }
            }

            SectionLabel("本地书库与分章规则")
            Card(modifier = Modifier.fillMaxWidth()) {
                Column {
                    ArrowPreference(
                        title = "重新扫描本地书籍目录",
                        summary = "扫描「文件 App -> 我的 iPhone -> Miuix Reader -> books」",
                        onClick = onRescanSandbox,
                    )
                    ArrowPreference(
                        title = "TXT 目录分章规则（Legado 兼容）",
                        summary = "已内置 ${LegadoTxtTocEngine.defaultRules.size} 套经典正则，阅读页内可随时切换",
                        onClick = {},
                    )
                }
            }

            SectionLabel("关于")
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Miuix Reader · iOS 16 (v1.0.0 原生 EPUB / PDF 引擎版)",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "全格式支持 TXT / EPUB 2&3（OPF 封面与目录解析、60fps 视差翻页与完整排版控制）及原生 Apple PDFKit 矢量 PDF 阅读，完美兼容安卓 Legado WebDAV 进度互通。",
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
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

        // WebDAV Configuration & Connection Test OverlayBottomSheet
        OverlayBottomSheet(
            show = showWebDavConfigSheet,
            title = "WebDAV 服务器配置",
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
                                testResultText = "正在连接并初始化 bookProgress/ 与 books/ 目录…"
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

        // Android Legado Backup Restore OverlayBottomSheet (`<subDir>/backupYYYY-MM-DD.zip`)
        OverlayBottomSheet(
            show = showBackupRestoreSheet,
            title = "安卓 Legado 云端备份",
            insideMargin = DpSize(16.dp, 0.dp),
            defaultWindowInsetsPadding = false,
            onDismissRequest = { showBackupRestoreSheet = false },
        ) {
            var loadingBackups by remember(showBackupRestoreSheet) { mutableStateOf(true) }
            var backupZips by remember(showBackupRestoreSheet) { mutableStateOf<List<RemoteBackupZip>>(emptyList()) }
            var backupStatus by remember(showBackupRestoreSheet) { mutableStateOf("正在扫描云端 backup*.zip 备份…") }
            var restoringName by remember { mutableStateOf<String?>(null) }
            var restoredPayload by remember(showBackupRestoreSheet) { mutableStateOf<BackupRestorePayload?>(null) }

            LaunchedEffect(showBackupRestoreSheet) {
                if (!showBackupRestoreSheet) return@LaunchedEffect
                loadingBackups = true
                restoredPayload = null
                val res = WebDavSyncEngine.listBackupZips(settings.toWebDavConfig())
                loadingBackups = false
                res.fold(
                    onSuccess = { list ->
                        backupZips = list
                        backupStatus = if (list.isEmpty()) {
                            "未在 ${settings.toWebDavConfig().rootUrl()} 下发现 backup*.zip 备份文件（请确认子目录填写为 legado 且已在安卓端备份）"
                        } else {
                            "发现 ${list.size} 份安卓备份（最新：${list.first().fileName}），点击即可只读恢复本地书进度与阅读时长"
                        }
                    },
                    onFailure = { err ->
                        backupZips = emptyList()
                        backupStatus = err.message ?: "扫描失败，请先检查 WebDAV 配置"
                    },
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(if (isLandscape16x9) 0.80f else 0.68f),
            ) {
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
                                    showBackupRestoreSheet = false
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
                            text = "备份内安卓本地书 (${payload.localBookEntries.size} 本) · 书架总计 ${payload.allBookshelfEntries.size} 本",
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
                                                    val summary = onAndroidBackupRestored(loaded, false)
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
            }
        }

        // Cloud Books Browser OverlayBottomSheet (`<subDir>/books/`)
        OverlayBottomSheet(
            show = showCloudBooksSheet,
            title = "云端书库（WebDAV books/）",
            insideMargin = DpSize(16.dp, 0.dp),
            defaultWindowInsetsPadding = false,
            onDismissRequest = { showCloudBooksSheet = false },
        ) {
            var loadingList by remember(showCloudBooksSheet) { mutableStateOf(true) }
            var remoteBooks by remember(showCloudBooksSheet) { mutableStateOf<List<RemoteWebDavBook>>(emptyList()) }
            var cloudStatus by remember(showCloudBooksSheet) { mutableStateOf("正在读取云端目录…") }
            var downloadingName by remember { mutableStateOf<String?>(null) }

            LaunchedEffect(showCloudBooksSheet) {
                if (!showCloudBooksSheet) return@LaunchedEffect
                loadingList = true
                val res = WebDavSyncEngine.listRemoteBooks(settings.toWebDavConfig())
                loadingList = false
                res.fold(
                    onSuccess = { list ->
                        remoteBooks = list
                        cloudStatus = if (list.isEmpty()) {
                            "云端 books/ 目录暂无 TXT / EPUB / PDF 原文件。提示：安卓 Legado 自动备份只上传 backup*.zip（不含原文件）；如需传输原文件，请在安卓端长按本地书上传至 WebDAV，或在上方「从安卓 Legado 备份恢复」同步进度。"
                        } else {
                            "共发现 ${list.size} 本云端书籍，点击下载到本地书架"
                        }
                    },
                    onFailure = { err ->
                        remoteBooks = emptyList()
                        cloudStatus = err.message ?: "读取失败，请先检查 WebDAV 配置"
                    },
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(if (isLandscape16x9) 0.78f else 0.64f),
            ) {
                Text(
                    text = cloudStatus,
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(bottom = 10.dp),
                )
                if (!loadingList && remoteBooks.isNotEmpty()) {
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
                                        cloudStatus = "正在下载：${entry.fileName}…"
                                        scope.launch {
                                            val dl = WebDavSyncEngine.downloadRemoteBook(
                                                settings.toWebDavConfig(),
                                                entry,
                                            )
                                            downloadingName = null
                                            dl.fold(
                                                onSuccess = { imported ->
                                                    onRemoteBookDownloaded(imported)
                                                    cloudStatus = "已下载并导入书架：${imported.fileName}"
                                                },
                                                onFailure = { err ->
                                                    cloudStatus = err.message ?: "下载失败"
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
