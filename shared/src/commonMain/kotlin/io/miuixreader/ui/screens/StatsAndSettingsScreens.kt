package io.miuixreader.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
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
import io.miuixreader.engine.source.BookSourceEngine
import io.miuixreader.engine.sync.BackupRestorePayload
import io.miuixreader.engine.sync.RemoteBackupZip
import io.miuixreader.engine.sync.RemoteWebDavBook
import io.miuixreader.engine.sync.WebDavConfig
import io.miuixreader.engine.sync.WebDavSyncEngine
import io.miuixreader.engine.sync.toWebDavConfig
import io.miuixreader.model.BookFormat
import io.miuixreader.model.LegadoBookSource
import io.miuixreader.model.LocalBook
import io.miuixreader.platform.ImportedBookFile
import io.miuixreader.platform.PlatformBridge
import io.miuixreader.ui.icons.MiuixReaderIcons
import io.miuixreader.ui.miuix.HyperOsMotion
import io.miuixreader.ui.miuix.MiuixGlassDropdownPreference
import io.miuixreader.ui.miuix.MiuixMorphingTopBar
import io.miuixreader.ui.miuix.MiuixSegmentedTabs
import io.miuixreader.ui.miuix.hyperOsPressScale
import io.miuixreader.ui.theme.ReaderSettings
import io.miuixreader.ui.theme.ReadingPalette
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Switch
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

private enum class SyncSheetPage {
    OVERVIEW,
    MANUAL_SYNC,
    ACCOUNT_CONFIG,
    CLOUD_HUB,
}

@Composable
fun StatsScreen(
    books: List<LocalBook>,
    dailyReadMinutes: Map<Long, Int> = emptyMap(),
    blurEnabled: Boolean,
    isLandscape16x9: Boolean,
    sharedBackdrop: LayerBackdrop?,
    modifier: Modifier = Modifier,
) {
    val realBooks = remember(books) { books.filter { it.sampleContent == null } }
    val displayBooks = remember(books, realBooks) { if (realBooks.isNotEmpty()) realBooks else books }
    val totalMinutes = remember(displayBooks) {
        (displayBooks.sumOf { it.readTimeMillis } / 60_000L).coerceAtLeast(0L)
    }
    val finishedCount = remember(displayBooks) {
        displayBooks.count { it.totalChapters > 1 && it.progressPercent >= 0.99f }
    }
    val readingCount = remember(displayBooks) {
        displayBooks.count { (it.durChapterIndex > 0 || it.durChapterPos > 0) && !(it.totalChapters > 1 && it.progressPercent >= 0.99f) }
    }
    val unreadCount = (displayBooks.size - finishedCount - readingCount).coerceAtLeast(0)

    // Build last 7 days buckets (local UTC+8 day epoch)
    val todayEpoch = remember { (PlatformBridge.currentTimeMillis() + 8L * 3_600_000L) / 86_400_000L }
    val last7Days = remember(dailyReadMinutes, todayEpoch) {
        val weekdayLabels = listOf("四", "五", "六", "日", "一", "二", "三") // 1970-01-01 was Thursday
        (6 downTo 0).map { offset ->
            val day = todayEpoch - offset
            val mins = dailyReadMinutes[day] ?: 0
            val label = if (offset == 0) "今日" else "周${weekdayLabels[((day % 7 + 7) % 7).toInt()]}"
            Triple(day, label, mins)
        }
    }
    val weekTotalMins = remember(last7Days) { last7Days.sumOf { it.third } }

    // Format / source breakdown
    val onlineCount = remember(displayBooks) { displayBooks.count { it.isOnlineBook } }
    val localTxtCount = remember(displayBooks) { displayBooks.count { !it.isOnlineBook && !it.isCloudPlaceholder && it.format == BookFormat.TXT } }
    val epubCount = remember(displayBooks) { displayBooks.count { !it.isCloudPlaceholder && it.format == BookFormat.EPUB } }
    val pdfCount = remember(displayBooks) { displayBooks.count { !it.isCloudPlaceholder && it.format == BookFormat.PDF } }
    val cloudCount = remember(displayBooks) { displayBooks.count { it.isCloudPlaceholder } }

    val topActiveBooks = remember(displayBooks) {
        displayBooks
            .filter { it.durChapterIndex > 0 || it.durChapterPos > 0 || it.readTimeMillis > 0L }
            .sortedByDescending { maxOf(it.durChapterTime, it.readTimeMillis) }
            .take(5)
    }

    val scrollState = rememberScrollState()
    val backdrop = sharedBackdrop ?: rememberLayerBackdrop()
    val density = LocalDensity.current
    val collapseRangePx = with(density) { 48.dp.toPx() }
    val statusBarTopDp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    val collapseFraction by remember {
        derivedStateOf { (scrollState.value / collapseRangePx).coerceIn(0f, 1f) }
    }

    val primaryColor = MiuixTheme.colorScheme.primary
    val emeraldColor = Color(0xFF10B981)
    val amberColor = Color(0xFFF59E0B)
    val violetColor = Color(0xFF8B5CF6)
    val mutedColor = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.28f)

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
                        bottom = if (isLandscape16x9) 24.dp else 120.dp,
                    ),
            ) {
                // Top KPI Summary Row
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    StatTile(
                        title = "书架藏书",
                        value = "${displayBooks.size}",
                        unit = "本",
                        modifier = Modifier.weight(1f),
                    )
                    val timeValue = if (totalMinutes >= 60) {
                        val h = (totalMinutes / 6L) / 10.0
                        "$h"
                    } else {
                        "$totalMinutes"
                    }
                    StatTile(
                        title = "累计阅读",
                        value = timeValue,
                        unit = if (totalMinutes >= 60) "小时" else "分钟",
                        modifier = Modifier.weight(1f),
                    )
                    StatTile(
                        title = "在读 / 完读",
                        value = "$readingCount/$finishedCount",
                        unit = "本",
                        modifier = Modifier.weight(1f),
                    )
                }

                // Chart 1: 7-Day Daily Reading Bar Chart
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(16.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column {
                                Text(
                                    text = "近 7 天阅读时长",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MiuixTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "日均 ${weekTotalMins / 7} 分钟 · 本周累计 $weekTotalMins 分钟",
                                    fontSize = 11.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(primaryColor.copy(alpha = 0.14f))
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = "今日 ${last7Days.lastOrNull()?.third ?: 0}m",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = primaryColor,
                                )
                            }
                        }

                        val maxBarVal = remember(last7Days) {
                            (last7Days.maxOfOrNull { it.third } ?: 0).coerceAtLeast(30)
                        }
                        val guideColor = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                        val barBgColor = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.06f)

                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(118.dp),
                        ) {
                            val count = last7Days.size
                            val slotW = size.width / count
                            val barW = (slotW * 0.42f).coerceIn(14f, 34f)
                            val topPad = 14f
                            val chartH = (size.height - topPad - 6f).coerceAtLeast(10f)

                            // Dashed mid & top reference lines
                            val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                            drawLine(
                                color = guideColor,
                                start = Offset(0f, topPad + chartH * 0.5f),
                                end = Offset(size.width, topPad + chartH * 0.5f),
                                strokeWidth = 1.5f,
                                pathEffect = dash,
                            )
                            drawLine(
                                color = guideColor,
                                start = Offset(0f, topPad + chartH),
                                end = Offset(size.width, topPad + chartH),
                                strokeWidth = 1.5f,
                            )

                            last7Days.forEachIndexed { idx, (_, _, mins) ->
                                val cx = slotW * idx + slotW / 2f
                                val left = cx - barW / 2f
                                // Subtle track background
                                drawRoundRect(
                                    color = barBgColor,
                                    topLeft = Offset(left, topPad),
                                    size = Size(barW, chartH),
                                    cornerRadius = CornerRadius(barW / 2f, barW / 2f),
                                )
                                if (mins > 0) {
                                    val ratio = (mins.toFloat() / maxBarVal.toFloat()).coerceIn(0.08f, 1f)
                                    val h = chartH * ratio
                                    val isToday = idx == count - 1
                                    val brush = if (isToday) {
                                        Brush.verticalGradient(listOf(primaryColor, primaryColor.copy(alpha = 0.72f)))
                                    } else {
                                        Brush.verticalGradient(listOf(primaryColor.copy(alpha = 0.65f), primaryColor.copy(alpha = 0.35f)))
                                    }
                                    drawRoundRect(
                                        brush = brush,
                                        topLeft = Offset(left, topPad + chartH - h),
                                        size = Size(barW, h),
                                        cornerRadius = CornerRadius(barW / 2f, barW / 2f),
                                    )
                                }
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth()) {
                            last7Days.forEachIndexed { idx, (_, label, mins) ->
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(
                                        text = if (mins > 0) "${mins}m" else "-",
                                        fontSize = 10.sp,
                                        fontWeight = if (idx == last7Days.lastIndex) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (mins > 0) primaryColor else MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.55f),
                                    )
                                    Text(
                                        text = label,
                                        fontSize = 10.sp,
                                        fontWeight = if (idx == last7Days.lastIndex) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (idx == last7Days.lastIndex) {
                                            MiuixTheme.colorScheme.onSurface
                                        } else {
                                            MiuixTheme.colorScheme.onSurfaceVariantSummary
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                // Chart 2: Reading Status Donut Ring + Legend
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(16.dp),
                    ) {
                        Text(
                            text = "阅读状态分布",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            val totalSafe = displayBooks.size.coerceAtLeast(1).toFloat()
                            val readingSweep = (readingCount / totalSafe) * 360f
                            val finishedSweep = (finishedCount / totalSafe) * 360f
                            val unreadSweep = (360f - readingSweep - finishedSweep).coerceAtLeast(0f)

                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.size(104.dp),
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val strokeW = 14.dp.toPx()
                                    val pad = strokeW / 2f
                                    val arcSize = Size(size.width - strokeW, size.height - strokeW)
                                    val topLeft = Offset(pad, pad)
                                    drawArc(
                                        color = mutedColor,
                                        startAngle = -90f,
                                        sweepAngle = 360f,
                                        useCenter = false,
                                        topLeft = topLeft,
                                        size = arcSize,
                                        style = Stroke(width = strokeW),
                                    )
                                    var angle = -90f
                                    if (readingSweep > 0.5f) {
                                        drawArc(
                                            color = primaryColor,
                                            startAngle = angle,
                                            sweepAngle = (readingSweep - 2f).coerceAtLeast(1f),
                                            useCenter = false,
                                            topLeft = topLeft,
                                            size = arcSize,
                                            style = Stroke(width = strokeW, cap = StrokeCap.Round),
                                        )
                                        angle += readingSweep
                                    }
                                    if (finishedSweep > 0.5f) {
                                        drawArc(
                                            color = emeraldColor,
                                            startAngle = angle,
                                            sweepAngle = (finishedSweep - 2f).coerceAtLeast(1f),
                                            useCenter = false,
                                            topLeft = topLeft,
                                            size = arcSize,
                                            style = Stroke(width = strokeW, cap = StrokeCap.Round),
                                        )
                                        angle += finishedSweep
                                    }
                                    if (unreadSweep > 0.5f && (readingCount > 0 || finishedCount > 0)) {
                                        drawArc(
                                            color = mutedColor,
                                            startAngle = angle,
                                            sweepAngle = unreadSweep,
                                            useCenter = false,
                                            topLeft = topLeft,
                                            size = arcSize,
                                            style = Stroke(width = strokeW),
                                        )
                                    }
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = "${displayBooks.size}",
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MiuixTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "总计",
                                        fontSize = 10.sp,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    )
                                }
                            }

                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                LegendRow(
                                    color = primaryColor,
                                    label = "正在阅读",
                                    count = readingCount,
                                    percent = ((readingCount * 100f) / totalSafe).roundToInt(),
                                )
                                LegendRow(
                                    color = emeraldColor,
                                    label = "已读完",
                                    count = finishedCount,
                                    percent = ((finishedCount * 100f) / totalSafe).roundToInt(),
                                )
                                LegendRow(
                                    color = mutedColor,
                                    label = "尚未开读",
                                    count = unreadCount,
                                    percent = ((unreadCount * 100f) / totalSafe).roundToInt(),
                                )
                            }
                        }
                    }
                }

                // Chart 3: Library Source & Format Stacked Bar
                val formatSegments = remember(onlineCount, localTxtCount, epubCount, pdfCount, cloudCount) {
                    listOf(
                        Triple("在线书源", onlineCount, emeraldColor),
                        Triple("本地 TXT", localTxtCount, primaryColor),
                        Triple("EPUB", epubCount, violetColor),
                        Triple("PDF", pdfCount, amberColor),
                        Triple("云端占位", cloudCount, Color(0xFF64748B)),
                    ).filter { it.second > 0 }
                }
                if (formatSegments.isNotEmpty()) {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(16.dp),
                        ) {
                            Text(
                                text = "藏书来源与格式构成",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                            val segTotal = formatSegments.sumOf { it.second }.coerceAtLeast(1).toFloat()
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(5.dp)),
                            ) {
                                formatSegments.forEach { (_, count, color) ->
                                    Box(
                                        modifier = Modifier
                                            .weight((count / segTotal).coerceAtLeast(0.05f))
                                            .fillMaxHeight()
                                            .background(color),
                                    )
                                }
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                formatSegments.forEach { (label, count, color) ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(color),
                                        )
                                        Text(
                                            text = "$label $count",
                                            fontSize = 11.sp,
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Chart 4: Active Reading Progress Bars (TOP 5)
                if (topActiveBooks.isNotEmpty()) {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(16.dp),
                        ) {
                            Text(
                                text = "在读进度排行",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                            topActiveBooks.forEach { book ->
                                val pct = (book.progressPercent * 100).roundToInt().coerceIn(0, 100)
                                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            text = book.name,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = MiuixTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            text = "$pct%",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = primaryColor,
                                            modifier = Modifier.padding(start = 8.dp),
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth((book.progressPercent).coerceIn(0.03f, 1f))
                                                .fillMaxHeight()
                                                .clip(RoundedCornerShape(3.dp))
                                                .background(
                                                    Brush.horizontalGradient(
                                                        listOf(primaryColor, primaryColor.copy(alpha = 0.72f)),
                                                    ),
                                                ),
                                        )
                                    }
                                    Text(
                                        text = book.durChapterTitle.ifBlank { "第 ${book.durChapterIndex + 1} / ${book.totalChapters} 章" },
                                        fontSize = 11.sp,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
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
private fun LegendRow(
    color: Color,
    label: String,
    count: Int,
    percent: Int,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(color),
            )
            Text(
                text = label,
                fontSize = 13.sp,
                color = MiuixTheme.colorScheme.onSurface,
            )
        }
        Text(
            text = "$count 本 ($percent%)",
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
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
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = MiuixTheme.colorScheme.primary,
                maxLines = 1,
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
    books: List<LocalBook> = emptyList(),
    dirtyBookIds: Set<String> = emptySet(),
    sources: List<LegadoBookSource> = emptyList(),
    openSourceManagerToken: Int = 0,
    isLandscape16x9: Boolean,
    sharedBackdrop: LayerBackdrop?,
    webDavStatusSummary: String?,
    isWebDavSyncing: Boolean,
    onUpdateSettings: (ReaderSettings) -> Unit,
    onSyncWebDavBooks: (Set<String>?) -> Unit,
    onImportSources: (List<LegadoBookSource>, String) -> Unit = { _, _ -> },
    onToggleSourceEnabled: (String, Boolean) -> Unit = { _, _ -> },
    onDeleteSource: (String) -> Unit = {},
    onClearAllSources: () -> Unit = {},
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
    var showSyncSheet by remember { mutableStateOf(false) }
    var syncSheetPage by remember { mutableStateOf(SyncSheetPage.OVERVIEW) }
    var showSourceManagerSheet by remember { mutableStateOf(false) }
    var lastOpenSourceToken by remember { mutableIntStateOf(0) }

    LaunchedEffect(openSourceManagerToken) {
        if (openSourceManagerToken > 0 && openSourceManagerToken != lastOpenSourceToken) {
            lastOpenSourceToken = openSourceManagerToken
            showSourceManagerSheet = true
        }
    }

    val collapseFraction by remember {
        derivedStateOf { (scrollState.value / collapseRangePx).coerceIn(0f, 1f) }
    }

    fun formatSpeed(v: Float): String {
        val tenths = (v * 10f).roundToInt()
        return "${tenths / 10}.${tenths % 10}×"
    }

    val shelfSyncableBooks = remember(books) { books.filter { it.sampleContent == null } }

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
                        bottom = if (isLandscape16x9) 24.dp else 120.dp,
                    ),
            ) {
                // Item 14: Clean, concise Settings categories & summaries
                SectionLabel("外观与阅读")
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        ArrowPreference(
                            title = "外观设置",
                            summary = "深浅模式、书架视图与毛玻璃材质",
                            onClick = {
                                PlatformBridge.hapticLight()
                                showAppearanceSheet = true
                            },
                        )
                        ArrowPreference(
                            title = "动效与翻页",
                            summary = "开合书动效、翻页动画与热区",
                            onClick = {
                                PlatformBridge.hapticLight()
                                showMotionSheet = true
                            },
                        )
                        MiuixGlassDropdownPreference(
                            title = "默认阅读主题",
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

                SectionLabel("同步与书源")
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        val cfg = settings.toWebDavConfig()
                        ArrowPreference(
                            title = "同步与备份",
                            summary = if (cfg.isConfigured) {
                                "WebDAV 进度同步、自动策略与安卓备份"
                            } else {
                                "配置 WebDAV 账号以互通安卓进度与备份"
                            },
                            onClick = {
                                PlatformBridge.hapticLight()
                                syncSheetPage = SyncSheetPage.OVERVIEW
                                showSyncSheet = true
                            },
                        )
                        ArrowPreference(
                            title = "书源管理",
                            summary = if (sources.isEmpty()) {
                                "导入与管理 Legado 在线书源"
                            } else {
                                "已导入 ${sources.size} 个书源 · 支持导入与开关管理"
                            },
                            onClick = {
                                PlatformBridge.hapticLight()
                                showSourceManagerSheet = true
                            },
                        )
                    }
                }

                SectionLabel("书库与关于")
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        ArrowPreference(
                            title = "扫描本地书库",
                            summary = "刷新「文件 -> Miuix Reader -> books」目录",
                            onClick = onRescanSandbox,
                        )
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                            Text(
                                text = "Miuix Reader · iOS 16 (v1.5.1)",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "支持 TXT / EPUB / PDFKit 与 Legado 书源、WebDAV 互通及图形化统计。",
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

        // Sub-sheet 1: Appearance Settings
        OverlayBottomSheet(
            show = showAppearanceSheet,
            title = "外观设置",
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
                            summary = "自动切换浅色与深色皮肤",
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
                            summary = "竖屏 3 列 / 横屏 5 列自适应",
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
                            title = "柔光毛玻璃与顶栏模糊",
                            summary = "Metal 高斯模糊与对角高光",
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
                            title = "材质不透明度",
                            valueText = "${(settings.glassOpacity * 100).roundToInt()}%",
                            valueRange = 0.15f..0.90f,
                            enabled = settings.enableSoftGlowBlur,
                        )
                        SliderPreference(
                            value = settings.glassBlurRadiusDp,
                            onValueChange = {
                                onUpdateSettings(settings.copy(glassBlurRadiusDp = it.roundToInt().toFloat()))
                            },
                            title = "模糊半径",
                            valueText = "${settings.glassBlurRadiusDp.roundToInt()} dp",
                            valueRange = 8f..48f,
                            enabled = settings.enableSoftGlowBlur,
                        )
                        SliderPreference(
                            value = settings.glassHighlightAngleDeg,
                            onValueChange = {
                                onUpdateSettings(settings.copy(glassHighlightAngleDeg = (it / 5f).roundToInt() * 5f))
                            },
                            title = "高光角度",
                            valueText = "${settings.glassHighlightAngleDeg.roundToInt()}°",
                            valueRange = 0f..180f,
                        )
                        SliderPreference(
                            value = settings.glassHighlightWidthDp,
                            onValueChange = {
                                onUpdateSettings(settings.copy(glassHighlightWidthDp = (it * 10f).roundToInt() / 10f))
                            },
                            title = "高光描边宽度",
                            valueText = "${settings.glassHighlightWidthDp} dp",
                            valueRange = 0.4f..2.4f,
                        )
                    }
                }
            }
        }

        // Sub-sheet 2: Motion & Page Turn
        OverlayBottomSheet(
            show = showMotionSheet,
            title = "动效与翻页",
            insideMargin = DpSize(16.dp, 0.dp),
            defaultWindowInsetsPadding = false,
            onDismissRequest = { showMotionSheet = false },
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(if (isLandscape16x9) 0.80f else 0.66f)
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
                            title = "书籍开合动画速率",
                            summary = "向左更舒缓，向右更利落",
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
                            title = "视差底层位移比例",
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

        // Sub-sheet 3: Unified Sync & Backup Hub (Items 9, 10, 15) with Smooth Nonlinear Transitions
        OverlayBottomSheet(
            show = showSyncSheet,
            title = when (syncSheetPage) {
                SyncSheetPage.OVERVIEW -> "同步与备份"
                SyncSheetPage.MANUAL_SYNC -> "手动同步进度"
                SyncSheetPage.ACCOUNT_CONFIG -> "WebDAV 账号配置"
                SyncSheetPage.CLOUD_HUB -> "安卓备份与云端书库"
            },
            insideMargin = DpSize(16.dp, 0.dp),
            defaultWindowInsetsPadding = false,
            onDismissRequest = { showSyncSheet = false },
        ) {
            var cloudHubTab by remember(showSyncSheet) { mutableIntStateOf(0) }
            var selectedSyncIds by remember(showSyncSheet, shelfSyncableBooks) {
                mutableStateOf(shelfSyncableBooks.map { it.id }.toSet())
            }

            AnimatedContent(
                targetState = syncSheetPage,
                transitionSpec = {
                    val deeper = targetState != SyncSheetPage.OVERVIEW
                    val dir = if (deeper) 1 else -1
                    (slideInHorizontally(tween(260, easing = HyperOsMotion.EaseOutQuint)) { dir * it / 3 } +
                        fadeIn(tween(220, easing = HyperOsMotion.EaseOutQuint)) +
                        scaleIn(tween(260, easing = HyperOsMotion.EaseOutQuint), initialScale = 0.98f))
                        .togetherWith(
                            slideOutHorizontally(tween(200, easing = HyperOsMotion.EaseOutQuint)) { -dir * it / 4 } +
                                fadeOut(tween(150)),
                        )
                },
                label = "syncSheetTransition",
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(if (isLandscape16x9) 0.84f else 0.74f),
            ) { page ->
                when (page) {
                    SyncSheetPage.OVERVIEW -> {
                        val cfg = settings.toWebDavConfig()
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(bottom = navBarBottomDp + 24.dp),
                        ) {
                            if (!webDavStatusSummary.isNullOrBlank()) {
                                Card(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = webDavStatusSummary,
                                        fontSize = 12.sp,
                                        color = MiuixTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                                    )
                                }
                            }

                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column {
                                    ArrowPreference(
                                        title = if (isWebDavSyncing) "正在同步进度…" else "手动同步进度",
                                        summary = "可选同步全部书架书籍或自选指定书籍",
                                        onClick = {
                                            PlatformBridge.hapticLight()
                                            syncSheetPage = SyncSheetPage.MANUAL_SYNC
                                        },
                                    )
                                    ArrowPreference(
                                        title = "WebDAV 账号配置",
                                        summary = if (cfg.isConfigured) {
                                            "已配置：${cfg.account}"
                                        } else {
                                            "填写坚果云或自建 WebDAV 账号密码"
                                        },
                                        onClick = {
                                            PlatformBridge.hapticLight()
                                            syncSheetPage = SyncSheetPage.ACCOUNT_CONFIG
                                        },
                                    )
                                    ArrowPreference(
                                        title = "安卓备份与云端书库",
                                        summary = "恢复安卓书架、书源与下载 books/ 原文件",
                                        onClick = {
                                            PlatformBridge.hapticLight()
                                            syncSheetPage = SyncSheetPage.CLOUD_HUB
                                        },
                                    )
                                }
                            }

                            // Item 15: Granular Active Auto-Sync Controls (Bookshelf-only!)
                            SectionLabel("自动同步策略（仅同步书架内书籍）")
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column {
                                    SwitchPreference(
                                        title = "开启自动进度同步",
                                        summary = "打开书籍时自动拉取云端最新进度",
                                        checked = settings.webDavAutoSyncProgress,
                                        onCheckedChange = {
                                            onUpdateSettings(settings.copy(webDavAutoSyncProgress = it))
                                        },
                                    )
                                    SwitchPreference(
                                        title = "退出书籍时自动同步",
                                        summary = "返回书架时立即上传最新阅读进度",
                                        checked = settings.autoSyncOnBookExit,
                                        enabled = settings.webDavAutoSyncProgress,
                                        onCheckedChange = {
                                            onUpdateSettings(settings.copy(autoSyncOnBookExit = it))
                                        },
                                    )
                                    SwitchPreference(
                                        title = "返回桌面 / 锁屏时自动同步",
                                        summary = "应用切后台或熄屏时自动触发同步",
                                        checked = settings.autoSyncOnAppBackground,
                                        enabled = settings.webDavAutoSyncProgress,
                                        onCheckedChange = {
                                            onUpdateSettings(settings.copy(autoSyncOnAppBackground = it))
                                        },
                                    )
                                    SwitchPreference(
                                        title = "仅同步有进度变化的书籍",
                                        summary = "跳过未翻页书籍，省电省流量",
                                        checked = settings.autoSyncDirtyOnly,
                                        enabled = settings.webDavAutoSyncProgress,
                                        onCheckedChange = {
                                            onUpdateSettings(settings.copy(autoSyncDirtyOnly = it))
                                        },
                                    )
                                }
                            }
                        }
                    }

                    SyncSheetPage.MANUAL_SYNC -> {
                        val validDirty = remember(dirtyBookIds, shelfSyncableBooks) {
                            dirtyBookIds.intersect(shelfSyncableBooks.map { it.id }.toSet())
                        }
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            SheetBackBar(
                                title = "返回同步与备份",
                                trailing = "共 ${shelfSyncableBooks.size} 本书架书籍",
                                onBack = { syncSheetPage = SyncSheetPage.OVERVIEW },
                            )

                            // Quick Sync Modes Row
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                ImportActionPill(
                                    label = if (isWebDavSyncing) "同步中…" else "同步全部 (${shelfSyncableBooks.size})",
                                    primary = true,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        if (!isWebDavSyncing) {
                                            onSyncWebDavBooks(null)
                                            syncSheetPage = SyncSheetPage.OVERVIEW
                                        }
                                    },
                                )
                                ImportActionPill(
                                    label = "仅同步变动 (${validDirty.size})",
                                    primary = false,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        if (!isWebDavSyncing && validDirty.isNotEmpty()) {
                                            onSyncWebDavBooks(validDirty)
                                            syncSheetPage = SyncSheetPage.OVERVIEW
                                        }
                                    },
                                )
                            }

                            // Selection Toolbar
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = "或自选特定书籍（已选 ${selectedSyncIds.size} 本）",
                                    fontSize = 12.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text(
                                        text = "全选",
                                        fontSize = 12.sp,
                                        color = MiuixTheme.colorScheme.primary,
                                        modifier = Modifier.clickable {
                                            PlatformBridge.hapticLight()
                                            selectedSyncIds = shelfSyncableBooks.map { it.id }.toSet()
                                        },
                                    )
                                    Text(
                                        text = "清空",
                                        fontSize = 12.sp,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        modifier = Modifier.clickable {
                                            PlatformBridge.hapticLight()
                                            selectedSyncIds = emptySet()
                                        },
                                    )
                                }
                            }

                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                contentPadding = PaddingValues(bottom = 10.dp),
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                            ) {
                                items(shelfSyncableBooks, key = { it.id }) { book ->
                                    val checked = book.id in selectedSyncIds
                                    val isDirty = book.id in validDirty
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .hyperOsPressScale(pressedScale = 0.985f, hapticOnTap = true) {
                                                selectedSyncIds = if (checked) {
                                                    selectedSyncIds - book.id
                                                } else {
                                                    selectedSyncIds + book.id
                                                }
                                            },
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .size(20.dp)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(
                                                        if (checked) MiuixTheme.colorScheme.primary
                                                        else MiuixTheme.colorScheme.surfaceContainer,
                                                    )
                                                    .border(
                                                        1.dp,
                                                        if (checked) MiuixTheme.colorScheme.primary
                                                        else MiuixTheme.colorScheme.outline.copy(alpha = 0.4f),
                                                        RoundedCornerShape(6.dp),
                                                    ),
                                            ) {
                                                if (checked) {
                                                    Icon(
                                                        imageVector = MiuixReaderIcons.Check,
                                                        contentDescription = null,
                                                        tint = MiuixTheme.colorScheme.onPrimary,
                                                        modifier = Modifier.size(13.dp),
                                                    )
                                                }
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    Text(
                                                        text = book.name,
                                                        fontSize = 14.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        color = MiuixTheme.colorScheme.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f, fill = false),
                                                    )
                                                    if (isDirty) {
                                                        Box(
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(5.dp))
                                                                .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.14f))
                                                                .padding(horizontal = 5.dp, vertical = 1.dp),
                                                        ) {
                                                            Text(
                                                                text = "有变动",
                                                                fontSize = 9.sp,
                                                                fontWeight = FontWeight.SemiBold,
                                                                color = MiuixTheme.colorScheme.primary,
                                                            )
                                                        }
                                                    }
                                                }
                                                Text(
                                                    text = book.durChapterTitle.ifBlank { "第 ${book.durChapterIndex + 1} 章" },
                                                    fontSize = 11.sp,
                                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = navBarBottomDp + 18.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (selectedSyncIds.isNotEmpty()) MiuixTheme.colorScheme.primary
                                        else MiuixTheme.colorScheme.surfaceContainer,
                                    )
                                    .hyperOsPressScale(hapticOnTap = true) {
                                        if (selectedSyncIds.isNotEmpty() && !isWebDavSyncing) {
                                            onSyncWebDavBooks(selectedSyncIds)
                                            syncSheetPage = SyncSheetPage.OVERVIEW
                                        }
                                    }
                                    .padding(vertical = 13.dp),
                            ) {
                                Text(
                                    text = "同步已选书籍 (${selectedSyncIds.size} 本)",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selectedSyncIds.isNotEmpty()) {
                                        MiuixTheme.colorScheme.onPrimary
                                    } else {
                                        MiuixTheme.colorScheme.onSurfaceVariantSummary
                                    },
                                )
                            }
                        }
                    }

                    SyncSheetPage.ACCOUNT_CONFIG -> {
                        var urlInput by remember(showSyncSheet) { mutableStateOf(settings.webDavServerUrl) }
                        var subDirInput by remember(showSyncSheet) { mutableStateOf(settings.webDavSubDir) }
                        var accountInput by remember(showSyncSheet) { mutableStateOf(settings.webDavAccount) }
                        var passwordInput by remember(showSyncSheet) { mutableStateOf(settings.webDavPassword) }
                        var showPassword by remember { mutableStateOf(false) }
                        var testResultText by remember(showSyncSheet) { mutableStateOf<String?>(null) }
                        var testing by remember { mutableStateOf(false) }

                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(bottom = navBarBottomDp + 24.dp),
                        ) {
                            SheetBackBar(
                                title = "返回同步与备份",
                                onBack = { syncSheetPage = SyncSheetPage.OVERVIEW },
                            )
                            WebDavInputField(
                                label = "服务器地址（坚果云默认 https://dav.jianguoyun.com/dav/）",
                                value = urlInput,
                                placeholder = "https://dav.jianguoyun.com/dav/",
                                onValueChange = { urlInput = it },
                            )
                            WebDavInputField(
                                label = "同步子目录（通常为 legado）",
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
                                label = "应用密码 / Token",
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
                                            syncSheetPage = SyncSheetPage.OVERVIEW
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
                                            testResultText = "正在连接并扫描云端目录…"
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

                    SyncSheetPage.CLOUD_HUB -> {
                        var loadingBackups by remember(showSyncSheet) { mutableStateOf(true) }
                        var backupZips by remember(showSyncSheet) { mutableStateOf<List<RemoteBackupZip>>(emptyList()) }
                        var backupStatus by remember(showSyncSheet) { mutableStateOf("正在扫描云端 backup*.zip 备份…") }
                        var restoringName by remember { mutableStateOf<String?>(null) }
                        var restoredPayload by remember(showSyncSheet) { mutableStateOf<BackupRestorePayload?>(null) }

                        var loadingBooks by remember(showSyncSheet) { mutableStateOf(true) }
                        var remoteBooks by remember(showSyncSheet) { mutableStateOf<List<RemoteWebDavBook>>(emptyList()) }
                        var cloudBookStatus by remember(showSyncSheet) { mutableStateOf("正在读取云端 books/ 目录…") }
                        var downloadingName by remember { mutableStateOf<String?>(null) }

                        LaunchedEffect(page, cloudHubTab) {
                            if (cloudHubTab == 0) {
                                loadingBackups = true
                                val res = WebDavSyncEngine.listBackupZips(settings.toWebDavConfig())
                                loadingBackups = false
                                res.fold(
                                    onSuccess = { list ->
                                        backupZips = list
                                        backupStatus = if (list.isEmpty()) {
                                            "未在 ${settings.toWebDavConfig().rootUrl()} 下发现安卓备份"
                                        } else {
                                            "发现 ${list.size} 份安卓备份，点击即可自动绑定原书源并恢复书架"
                                        }
                                    },
                                    onFailure = { err ->
                                        backupZips = emptyList()
                                        backupStatus = err.message ?: "扫描失败，请检查 WebDAV 配置"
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
                                            "云端 books/ 暂无原文件"
                                        } else {
                                            "共发现 ${list.size} 本云端原文件，点击下载到本地书架"
                                        }
                                    },
                                    onFailure = { err ->
                                        remoteBooks = emptyList()
                                        cloudBookStatus = err.message ?: "读取失败，请检查 WebDAV 配置"
                                    },
                                )
                            }
                        }

                        Column(modifier = Modifier.fillMaxSize()) {
                            SheetBackBar(
                                title = "返回同步与备份",
                                onBack = { syncSheetPage = SyncSheetPage.OVERVIEW },
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            MiuixSegmentedTabs(
                                tabs = listOf("安卓备份 (zip)", "云端书库 (books/)"),
                                selectedIndex = cloudHubTab,
                                onSelected = { cloudHubTab = it },
                                modifier = Modifier.padding(bottom = 10.dp),
                            )

                            AnimatedContent(
                                targetState = cloudHubTab,
                                transitionSpec = {
                                    val dir = if (targetState > initialState) 1 else -1
                                    (slideInHorizontally(tween(240, easing = HyperOsMotion.EaseOutQuint)) { dir * it / 3 } +
                                        fadeIn(tween(200)))
                                        .togetherWith(
                                            slideOutHorizontally(tween(180)) { -dir * it / 4 } +
                                                fadeOut(tween(140)),
                                        )
                                },
                                label = "cloudHubTabTransition",
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                            ) { activeTab ->
                                if (activeTab == 0) {
                                    Column(modifier = Modifier.fillMaxSize()) {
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
                                                ImportActionPill(
                                                    label = "前往书架查看",
                                                    primary = true,
                                                    modifier = Modifier.weight(1f),
                                                    onClick = {
                                                        showSyncSheet = false
                                                        onNavigateToBookshelf()
                                                    },
                                                )
                                                ImportActionPill(
                                                    label = "返回备份列表",
                                                    primary = false,
                                                    modifier = Modifier.weight(1f),
                                                    onClick = { restoredPayload = null },
                                                )
                                            }
                                            LazyColumn(
                                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                                contentPadding = PaddingValues(bottom = navBarBottomDp + 24.dp),
                                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                            ) {
                                                val entries = payload.allBookshelfEntries
                                                items(entries.size, key = { idx -> "${idx}_${entries[idx].bookUrl}" }) { idx ->
                                                    val entry = entries[idx]
                                                    Card(modifier = Modifier.fillMaxWidth()) {
                                                        Column(
                                                            verticalArrangement = Arrangement.spacedBy(3.dp),
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .padding(horizontal = 14.dp, vertical = 10.dp),
                                                        ) {
                                                            Text(
                                                                text = entry.name.ifBlank { "未命名书籍" },
                                                                fontSize = 14.sp,
                                                                fontWeight = FontWeight.Medium,
                                                                color = MiuixTheme.colorScheme.onSurface,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                            )
                                                            Text(
                                                                text = buildString {
                                                                    if (entry.originName.isNotBlank()) append("[${entry.originName}] ")
                                                                    append(entry.durChapterTitle?.takeIf { it.isNotBlank() } ?: "第 ${entry.durChapterIndex + 1} 章")
                                                                },
                                                                fontSize = 11.sp,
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
                                                                backupStatus = "正在下载并恢复 ${zip.fileName}…"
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
                                                                text = if (isBusy) "恢复中…" else "恢复",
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
                                } else {
                                    Column(modifier = Modifier.fillMaxSize()) {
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
                }
            }
        }

        // Sub-sheet 4 (Item 11): BookSource Manager relocated into Settings!
        OverlayBottomSheet(
            show = showSourceManagerSheet,
            title = "书源管理 (${sources.size})",
            insideMargin = DpSize(16.dp, 0.dp),
            defaultWindowInsetsPadding = false,
            onDismissRequest = { showSourceManagerSheet = false },
        ) {
            var managerStatus by remember(showSourceManagerSheet) { mutableStateOf<String?>(null) }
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
                                managerStatus = "请先在「同步与备份 -> WebDAV 账号配置」填写坚果云信息"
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
private fun SheetBackBar(
    title: String,
    trailing: String? = null,
    onBack: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(MiuixTheme.colorScheme.surfaceContainer)
                .hyperOsPressScale(pressedScale = 0.95f, hapticOnTap = true, onClick = onBack)
                .padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
            Icon(
                imageVector = MiuixReaderIcons.BackChevron,
                contentDescription = title,
                tint = MiuixTheme.colorScheme.onSurface,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = title,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onSurface,
            )
        }
        if (!trailing.isNullOrBlank()) {
            Text(
                text = trailing,
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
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
