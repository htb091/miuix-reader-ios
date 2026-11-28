package io.miuixreader.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.miuixreader.engine.txt.LegadoTxtTocEngine
import io.miuixreader.model.BookFormat
import io.miuixreader.model.LocalBook
import io.miuixreader.platform.PlatformBridge
import io.miuixreader.ui.theme.ReaderSettings
import io.miuixreader.ui.theme.ReadingPalette
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun TxtReaderScreen(
    book: LocalBook,
    settings: ReaderSettings,
    isLandscape16x9: Boolean,
    onUpdateSettings: (ReaderSettings) -> Unit,
    onProgressChanged: (chapterIndex: Int, chapterTitle: String, totalChapters: Int) -> Unit,
    onBack: () -> Unit,
) {
    val fullText = remember(book.id, book.filePath) {
        when {
            book.sampleContent != null -> book.sampleContent
            book.format == BookFormat.TXT && book.filePath != null ->
                PlatformBridge.readTxtFile(book.filePath)
                    ?: "无法解码该 TXT 文件，请确认文件存在且编码受支持。"
            else ->
                "当前文件格式为 ${book.format.badge}。\n\nM1 阶段已打通 TXT 阅读引擎与 iOS 16 文件导入；EPUB / PDF 原生引擎（Readium Swift Toolkit）将在 M3 阶段接入。"
        }
    }

    var selectedRuleId by remember(book.id) { mutableStateOf(book.tocRuleId) }
    val parseResult = remember(fullText, selectedRuleId) {
        LegadoTxtTocEngine.splitChapters(fullText, preferredRuleId = selectedRuleId)
    }
    val chapters = parseResult.chapters

    var currentChapterIdx by remember(book.id) {
        mutableIntStateOf(book.durChapterIndex.coerceIn(0, (chapters.size - 1).coerceAtLeast(0)))
    }
    var showHud by remember { mutableStateOf(false) }
    var showToc by remember { mutableStateOf(false) }
    var showTypography by remember { mutableStateOf(false) }

    val scrollState = rememberScrollState()
    val currentChapter = chapters.getOrNull(currentChapterIdx)
    val chapterBody = remember(fullText, currentChapter) {
        if (currentChapter != null) {
            LegadoTxtTocEngine.sliceChapterText(fullText, currentChapter)
        } else {
            fullText
        }
    }

    LaunchedEffect(currentChapterIdx, chapters.size) {
        scrollState.scrollTo(0)
        onProgressChanged(
            currentChapterIdx,
            chapters.getOrNull(currentChapterIdx)?.title ?: "",
            chapters.size,
        )
    }

    val palette = settings.palette
    val hudContainerColor = if (palette.isDark) {
        Color(0xE61F1F23)
    } else {
        Color(0xEBFFFFFF)
    }
    val hudTextColor = if (palette.isDark) Color(0xFFF2F2F7) else Color(0xFF1C1C1E)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        // Reading Canvas optimized for 4.7" 16:9 portrait & landscape comfortable line width
        Column(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {
                    if (showToc || showTypography) {
                        showToc = false
                        showTypography = false
                    } else {
                        showHud = !showHud
                    }
                },
        ) {
            // Ultra-thin HyperOS reader header (18dp)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                Text(
                    text = currentChapter?.title ?: book.name,
                    fontSize = 11.sp,
                    color = palette.secondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "${currentChapterIdx + 1} / ${chapters.size}",
                    fontSize = 11.sp,
                    color = palette.secondaryText,
                )
            }

            // Main text viewport
            Box(
                contentAlignment = Alignment.TopCenter,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .padding(horizontal = if (isLandscape16x9) 28.dp else 18.dp, vertical = 8.dp),
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = if (isLandscape16x9) 580.dp else 480.dp)
                        .fillMaxWidth(),
                ) {
                    Text(
                        text = chapterBody,
                        fontSize = settings.fontSizeSp.sp,
                        lineHeight = (settings.fontSizeSp * settings.lineHeightMultiplier).sp,
                        color = palette.textColor,
                    )
                    Spacer(modifier = Modifier.height(28.dp))

                    // End-of-chapter quick navigation buttons
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        ChapterNavChip(
                            label = "上一章",
                            enabled = currentChapterIdx > 0,
                            palette = palette,
                            modifier = Modifier.weight(1f),
                            onClick = { if (currentChapterIdx > 0) currentChapterIdx-- },
                        )
                        ChapterNavChip(
                            label = "下一章",
                            enabled = currentChapterIdx < chapters.lastIndex,
                            palette = palette,
                            modifier = Modifier.weight(1f),
                            onClick = { if (currentChapterIdx < chapters.lastIndex) currentChapterIdx++ },
                        )
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }

            // Ultra-thin footer
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                Text(
                    text = book.name,
                    fontSize = 10.sp,
                    color = palette.secondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                val progressPct = if (chapters.isEmpty()) 0 else ((currentChapterIdx + 1) * 100 / chapters.size)
                Text(
                    text = "$progressPct% · 点击屏幕中央呼出菜单",
                    fontSize = 10.sp,
                    color = palette.secondaryText,
                )
            }
        }

        // Top Floating HyperOS HUD Bar
        AnimatedVisibility(
            visible = showHud,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(hudContainerColor)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Text(
                    text = "‹ 返回",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = MiuixTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onBack)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = book.name,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = hudTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = parseResult.matchedRule?.name ?: "智能分节模式",
                        fontSize = 10.sp,
                        color = hudTextColor.copy(alpha = 0.65f),
                        maxLines = 1,
                    )
                }
            }
        }

        // Bottom Floating HyperOS HUD Bar
        AnimatedVisibility(
            visible = showHud && !showToc && !showTypography,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(hudContainerColor)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    HudButton("上一章", enabled = currentChapterIdx > 0, textColor = hudTextColor) {
                        if (currentChapterIdx > 0) currentChapterIdx--
                    }
                    Text(
                        text = "第 ${currentChapterIdx + 1} / ${chapters.size} 章",
                        fontSize = 12.sp,
                        color = hudTextColor.copy(alpha = 0.8f),
                    )
                    HudButton("下一章", enabled = currentChapterIdx < chapters.lastIndex, textColor = hudTextColor) {
                        if (currentChapterIdx < chapters.lastIndex) currentChapterIdx++
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.SpaceAround,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    HudButton("目录", textColor = hudTextColor) { showToc = true }
                    HudButton("排版与主题", textColor = hudTextColor) { showTypography = true }
                    HudButton(
                        label = if (palette.isDark) "日间" else "夜间",
                        textColor = hudTextColor,
                    ) {
                        val next = if (palette.isDark) ReadingPalette.WARM_SEPIA else ReadingPalette.NIGHT_GRAY
                        onUpdateSettings(settings.copy(palette = next))
                    }
                }
            }
        }

        // Typography & Theme Sheet Overlay
        AnimatedVisibility(
            visible = showTypography,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "排版与配色",
                            style = MiuixTheme.textStyles.title3,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "完成",
                            fontSize = 13.sp,
                            color = MiuixTheme.colorScheme.primary,
                            modifier = Modifier.clickable { showTypography = false },
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))

                    // Font size controls
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "字号 ${settings.fontSizeSp.toInt()}sp",
                            fontSize = 13.sp,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            HudButton("A-", textColor = MiuixTheme.colorScheme.onSurface) {
                                onUpdateSettings(
                                    settings.copy(fontSizeSp = (settings.fontSizeSp - 1f).coerceAtLeast(13f)),
                                )
                            }
                            HudButton("A+", textColor = MiuixTheme.colorScheme.onSurface) {
                                onUpdateSettings(
                                    settings.copy(fontSizeSp = (settings.fontSizeSp + 1f).coerceAtMost(28f)),
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "阅读主题",
                        fontSize = 13.sp,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        ReadingPalette.entries.forEach { option ->
                            val selected = option == settings.palette
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.clickable {
                                    onUpdateSettings(settings.copy(palette = option))
                                },
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(option.background)
                                        .border(
                                            width = if (selected) 2.5.dp else 1.dp,
                                            color = if (selected) {
                                                MiuixTheme.colorScheme.primary
                                            } else {
                                                MiuixTheme.colorScheme.outline
                                            },
                                            shape = CircleShape,
                                        ),
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = option.displayName.take(2),
                                    fontSize = 10.sp,
                                    color = if (selected) {
                                        MiuixTheme.colorScheme.primary
                                    } else {
                                        MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Chapter TOC Overlay (Bottom sheet in 9:16 portrait, side panel in 16:9 landscape)
        AnimatedVisibility(
            visible = showToc,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(if (isLandscape16x9) Alignment.CenterEnd else Alignment.BottomCenter),
        ) {
            Card(
                modifier = if (isLandscape16x9) {
                    Modifier
                        .fillMaxHeight()
                        .width(300.dp)
                        .padding(10.dp)
                } else {
                    Modifier
                        .fillMaxWidth()
                        .height(420.dp)
                        .padding(10.dp)
                },
            ) {
                Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "目录 (${chapters.size} 章)",
                            style = MiuixTheme.textStyles.title3,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "关闭",
                            fontSize = 13.sp,
                            color = MiuixTheme.colorScheme.primary,
                            modifier = Modifier.clickable { showToc = false },
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        items(chapters, key = { it.index }) { chapter ->
                            val isCurrent = chapter.index == currentChapterIdx
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (isCurrent) {
                                            MiuixTheme.colorScheme.primary.copy(alpha = 0.12f)
                                        } else {
                                            Color.Transparent
                                        },
                                    )
                                    .clickable {
                                        currentChapterIdx = chapter.index
                                        showToc = false
                                        showHud = false
                                    }
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                            ) {
                                Text(
                                    text = chapter.title,
                                    fontSize = 13.sp,
                                    fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isCurrent) {
                                        MiuixTheme.colorScheme.primary
                                    } else {
                                        MiuixTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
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
private fun ChapterNavChip(
    label: String,
    enabled: Boolean,
    palette: ReadingPalette,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(palette.secondaryText.copy(alpha = if (enabled) 0.14f else 0.06f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 10.dp),
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            color = if (enabled) palette.textColor else palette.secondaryText.copy(alpha = 0.5f),
        )
    }
}

@Composable
private fun HudButton(
    label: String,
    enabled: Boolean = true,
    textColor: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(textColor.copy(alpha = 0.08f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = if (enabled) textColor else textColor.copy(alpha = 0.35f),
        )
    }
}
