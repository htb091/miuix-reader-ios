package io.miuixreader.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.miuixreader.engine.reader.ReaderTapZoneMode
import io.miuixreader.engine.reader.ReaderTransitionMode
import io.miuixreader.engine.txt.LegadoTxtTocEngine
import io.miuixreader.model.LocalBook
import io.miuixreader.ui.miuix.MiuixGlassDropdownPreference
import io.miuixreader.ui.miuix.MiuixMorphingTopBar
import io.miuixreader.ui.theme.ReaderSettings
import io.miuixreader.ui.theme.ReadingPalette
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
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
                        text = "Legado 阅读记录兼容",
                        style = MiuixTheme.textStyles.title3,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "本地进度与偏好已通过 iOS NSUserDefaults 持久化保存，数据结构对齐 HapeLee/legado-with-MD3 的 readRecord.json 与 bookProgress 协议，M4 阶段接入 WebDAV 后即可双端同步。",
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
    onUpdateSettings: (ReaderSettings) -> Unit,
    onRescanSandbox: () -> Unit,
    modifier: Modifier = Modifier,
) {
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
            SectionLabel("Miuix 柔光材质与外观")
            Card(modifier = Modifier.fillMaxWidth()) {
                Column {
                    SwitchPreference(
                        title = "Miuix 柔光毛玻璃与顶栏模糊渐变",
                        summary = "启用真实 Metal 渐进高斯模糊与左上—右下对角 3D 高光",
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

            SectionLabel("WebDAV 同步（HapeLee/legado-with-MD3 互通）")
            Card(modifier = Modifier.fillMaxWidth()) {
                Column {
                    ArrowPreference(
                        title = "WebDAV 服务器（M4 接入 dav4kmp）",
                        summary = "${settings.webDavServerUrl} · 仅同步 loc_book 与 bookProgress/*.json",
                        onClick = {},
                    )
                    SwitchPreference(
                        title = "打开书籍时自动检查云端进度",
                        summary = "按 durChapterTime 时间戳比对，不覆盖安卓在线书源",
                        checked = settings.webDavAutoSyncProgress,
                        onCheckedChange = {
                            onUpdateSettings(settings.copy(webDavAutoSyncProgress = it))
                        },
                    )
                }
            }

            SectionLabel("关于")
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Miuix Reader · iOS 16 (v0.6.0 精雕动效版)",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "原版 Miuix 纵向展开玻璃弹窗、左上—右下双峰高光与全局材质自定义、60fps 异步书籍开关回弹遮罩，专为 iPhone SE 3 深度打磨。",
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
