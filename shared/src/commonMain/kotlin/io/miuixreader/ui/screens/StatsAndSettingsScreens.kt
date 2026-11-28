package io.miuixreader.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.miuixreader.engine.txt.LegadoTxtTocEngine
import io.miuixreader.model.LocalBook
import io.miuixreader.ui.theme.ReaderSettings
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun StatsScreen(
    books: List<LocalBook>,
    modifier: Modifier = Modifier,
) {
    val totalMinutes = (books.sumOf { it.readTimeMillis } / 60_000L).coerceAtLeast(0L)
    val readingCount = books.count { it.durChapterIndex > 0 || it.durChapterPos > 0 }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.background),
    ) {
        SmallTopAppBar(title = "阅读统计")

        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 10.dp),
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
                        text = "数据结构已对齐 HapeLee/legado-with-MD3 的 readRecord.json 与 bookProgress 协议，M4 阶段接入 WebDAV 后可自动汇总安卓与 iPhone SE 3 双端阅读记录。",
                        fontSize = 13.sp,
                        color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f),
                    )
                }
            }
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
                color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f),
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
                color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f),
            )
        }
    }
}

@Composable
fun SettingsScreen(
    settings: ReaderSettings,
    onUpdateSettings: (ReaderSettings) -> Unit,
    onRescanSandbox: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.background),
    ) {
        SmallTopAppBar(title = "设置")

        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            SectionLabel("外观与 SE 3 16:9 适配")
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
                        summary = "竖屏 9:16 3列 / 横屏 16:9 5列自适应",
                        checked = settings.gridLayout,
                        onCheckedChange = {
                            onUpdateSettings(settings.copy(gridLayout = it))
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
                        summary = "已内置 ${LegadoTxtTocEngine.defaultRules.size} 套经典正则规则，确保与安卓端章节索引一致",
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
                        text = "Miuix Reader · iOS 16 (M1 底座)",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "基于 compose-miuix-ui/miuix 0.9.4 + Kotlin Multiplatform 构建，专为 iPhone SE 3 16:9 与巨魔（TrollStore）永久侧载优化。",
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f),
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f),
        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
    )
}
