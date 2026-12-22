package io.miuixreader.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.miuixreader.model.LocalBook
import io.miuixreader.platform.PdfDocumentInfo
import io.miuixreader.platform.PlatformBridge
import io.miuixreader.platform.PlatformPdfView
import io.miuixreader.ui.icons.MiuixReaderIcons
import io.miuixreader.ui.miuix.GlassHighlightSize
import io.miuixreader.ui.miuix.HyperOsMotion
import io.miuixreader.ui.miuix.hyperOsPressScale
import io.miuixreader.ui.miuix.miuixSoftGlowSurface
import io.miuixreader.ui.theme.ReaderSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

/**
 * Native iOS PDFKit Reader Screen wrapped in Miuix Reader's signature floating frosted glass HUD.
 * Defers mounting `UIKitView(PDFView)` until HyperOS book open animation finishes (and hides it
 * during close) so the rounded-mask launch/close animation stays locked at 60fps with zero clip glitches.
 */
@Composable
fun PdfReaderScreen(
    book: LocalBook,
    settings: ReaderSettings,
    isLandscape16x9: Boolean,
    deferLoading: Boolean = false,
    isClosing: Boolean = false,
    onProgressChanged: (pageIndex: Int, totalPages: Int, pageLabel: String) -> Unit,
    onBack: () -> Unit,
) {
    val filePath = book.filePath
    val statusBarTopDp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottomDp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    var showHud by remember { mutableStateOf(true) }
    var showTocSheet by remember { mutableStateOf(false) }
    var horizontalPaging by remember { mutableStateOf(false) }
    var darkCanvas by remember { mutableStateOf(settings.palette.isDark) }

    var currentPage by remember(book.id) { mutableIntStateOf(book.durChapterIndex.coerceAtLeast(0)) }
    var totalPages by remember(book.id) { mutableIntStateOf(book.totalChapters.coerceAtLeast(1)) }
    var targetPage by remember(book.id) { mutableIntStateOf(book.durChapterIndex.coerceAtLeast(0)) }
    var jumpToken by remember(book.id) { mutableIntStateOf(0) }
    var docInfo by remember(book.id) { mutableStateOf<PdfDocumentInfo?>(null) }

    val hudBackdrop = rememberLayerBackdrop()
    val bgColor = if (darkCanvas) Color(0xFF141518) else Color(0xFFF2F0EA)
    val hudTint = if (darkCanvas) Color(0xFF1F2127) else Color(0xFFFCFCFE)
    val hudFg = if (darkCanvas) Color(0xFFF3F4F8) else Color(0xFF1C1D22)
    val hudSub = if (darkCanvas) Color(0xFF9EA3B0) else Color(0xFF6B707B)

    LaunchedEffect(darkCanvas) {
        PlatformBridge.updateStatusBarStyle(darkIcons = !darkCanvas)
    }

    LaunchedEffect(book.id, filePath) {
        if (filePath != null) {
            val info = withContext(Dispatchers.Default) {
                PlatformBridge.inspectPdfDocument(filePath)
            }
            if (info != null) {
                docInfo = info
                totalPages = info.pageCount.coerceAtLeast(1)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor),
    ) {
        if (filePath != null && !deferLoading && !isClosing) {
            PlatformPdfView(
                filePath = filePath,
                targetPageIndex = targetPage,
                pageJumpToken = jumpToken,
                horizontalPaging = horizontalPaging,
                isDarkTheme = darkCanvas,
                onPageChanged = { pageIdx, count ->
                    currentPage = pageIdx
                    totalPages = count.coerceAtLeast(1)
                    onProgressChanged(pageIdx, count.coerceAtLeast(1), "第 ${pageIdx + 1} / $count 页")
                },
                onSingleTap = {
                    showHud = !showHud
                },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            // Smooth placeholder during HyperOS open/close mask glide
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(bgColor),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (!isClosing) {
                        InfiniteProgressIndicator(
                            color = MiuixTheme.colorScheme.primary,
                            size = 28.dp,
                            strokeWidth = 2.6.dp,
                            orbitingDotSize = 2.6.dp,
                        )
                    }
                    Text(
                        text = book.name,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = hudFg,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 32.dp),
                    )
                    Text(
                        text = "PDFKit 矢量引擎加载中…",
                        fontSize = 12.sp,
                        color = hudSub,
                    )
                }
            }
        }

        // Top Miuix Floating Glass HUD (Circular Back + Title Capsule)
        AnimatedVisibility(
            visible = showHud && !deferLoading && !isClosing,
            enter = fadeIn(tween(180)) + slideInVertically(tween(240, easing = HyperOsMotion.EaseOutQuint)) { -it / 2 },
            exit = fadeOut(tween(150)) + slideOutVertically(tween(200)) { -it / 2 },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(top = statusBarTopDp + 8.dp, start = 12.dp, end = 12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(44.dp)
                        .hyperOsPressScale(pressedScale = 0.90f, hapticOnTap = true, onClick = onBack)
                        .miuixSoftGlowSurface(
                            backdrop = hudBackdrop,
                            shape = CircleShape,
                            isDark = darkCanvas,
                            tintColor = hudTint,
                            blurEnabled = false,
                            elevation = 8.dp,
                            highlightSize = GlassHighlightSize.SMALL,
                            tintAlphaOverride = if (darkCanvas) 0.88f else 0.92f,
                        ),
                ) {
                    Icon(
                        imageVector = MiuixReaderIcons.BackChevron,
                        contentDescription = "返回书架",
                        tint = hudFg,
                        modifier = Modifier.size(20.dp),
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .miuixSoftGlowSurface(
                            backdrop = hudBackdrop,
                            shape = RoundedCornerShape(22.dp),
                            isDark = darkCanvas,
                            tintColor = hudTint,
                            blurEnabled = false,
                            elevation = 8.dp,
                            highlightSize = GlassHighlightSize.MIDDLE,
                            tintAlphaOverride = if (darkCanvas) 0.88f else 0.92f,
                        )
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                ) {
                    Text(
                        text = book.name,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = hudFg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "第 ${currentPage + 1} / $totalPages 页 · ${if (horizontalPaging) "横向翻页" else "连续滚动"}",
                        fontSize = 11.sp,
                        color = hudSub,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Bottom Miuix Floating Glass HUD (Page Scrubber + TOC / Direction / Theme)
        AnimatedVisibility(
            visible = showHud && !deferLoading && !isClosing,
            enter = fadeIn(tween(180)) + slideInVertically(tween(240, easing = HyperOsMotion.EaseOutQuint)) { it / 2 },
            exit = fadeOut(tween(150)) + slideOutVertically(tween(200)) { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, bottom = navBarBottomDp + 12.dp),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .miuixSoftGlowSurface(
                        backdrop = hudBackdrop,
                        shape = RoundedCornerShape(24.dp),
                        isDark = darkCanvas,
                        tintColor = hudTint,
                        blurEnabled = false,
                        elevation = 10.dp,
                        highlightSize = GlassHighlightSize.BIG,
                        tintAlphaOverride = if (darkCanvas) 0.90f else 0.94f,
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "${currentPage + 1}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = hudFg,
                    )
                    Slider(
                        value = currentPage.toFloat().coerceIn(0f, (totalPages - 1).coerceAtLeast(1).toFloat()),
                        onValueChange = { v ->
                            val nextIdx = v.roundToInt().coerceIn(0, (totalPages - 1).coerceAtLeast(0))
                            if (nextIdx != currentPage) {
                                currentPage = nextIdx
                                targetPage = nextIdx
                                jumpToken++
                            }
                        },
                        valueRange = 0f..(totalPages - 1).coerceAtLeast(1).toFloat(),
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "$totalPages",
                        fontSize = 12.sp,
                        color = hudSub,
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    PdfHudActionPill(
                        label = "目录",
                        fg = hudFg,
                        onClick = {
                            PlatformBridge.hapticLight()
                            showTocSheet = true
                        },
                    )
                    PdfHudActionPill(
                        label = if (horizontalPaging) "切为竖滚" else "切为横翻",
                        fg = hudFg,
                        onClick = {
                            PlatformBridge.hapticLight()
                            horizontalPaging = !horizontalPaging
                        },
                    )
                    PdfHudActionPill(
                        label = if (darkCanvas) "浅色底" else "深色底",
                        fg = hudFg,
                        onClick = {
                            PlatformBridge.hapticLight()
                            darkCanvas = !darkCanvas
                        },
                    )
                }
            }
        }

        // PDF Outline / Quick Page Jump Sheet
        OverlayBottomSheet(
            show = showTocSheet,
            title = "PDF 目录 · 共 $totalPages 页",
            insideMargin = DpSize(16.dp, 0.dp),
            defaultWindowInsetsPadding = false,
            onDismissRequest = { showTocSheet = false },
        ) {
            val outline = docInfo?.outline.orEmpty()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(if (isLandscape16x9) 0.78f else 0.64f),
            ) {
                if (outline.isNotEmpty()) {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(bottom = navBarBottomDp + 24.dp),
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    ) {
                        items(outline.size, key = { idx -> "${idx}_${outline[idx].pageIndex}" }) { idx ->
                            val item = outline[idx]
                            val isCurrent = item.pageIndex == currentPage
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (isCurrent) MiuixTheme.colorScheme.primary.copy(alpha = 0.12f)
                                        else Color.Transparent,
                                    )
                                    .clickable {
                                        PlatformBridge.hapticLight()
                                        currentPage = item.pageIndex
                                        targetPage = item.pageIndex
                                        jumpToken++
                                        showTocSheet = false
                                    }
                                    .padding(
                                        start = (12 + item.depth * 14).dp,
                                        end = 12.dp,
                                        top = 11.dp,
                                        bottom = 11.dp,
                                    ),
                            ) {
                                Text(
                                    text = item.title,
                                    fontSize = 14.sp,
                                    fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isCurrent) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "P.${item.pageIndex + 1}",
                                    fontSize = 12.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = "该 PDF 未内嵌书签大纲，可点击下方页码快速跳转：",
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(bottom = 10.dp),
                    )
                    val step = when {
                        totalPages <= 30 -> 1
                        totalPages <= 150 -> 5
                        else -> 10
                    }
                    val pageIndices = remember(totalPages, step) {
                        (0 until totalPages step step).toList()
                    }
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(bottom = navBarBottomDp + 24.dp),
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    ) {
                        items(pageIndices, key = { it }) { pageIdx ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        PlatformBridge.hapticLight()
                                        currentPage = pageIdx
                                        targetPage = pageIdx
                                        jumpToken++
                                        showTocSheet = false
                                    },
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                ) {
                                    Text(
                                        text = "第 ${pageIdx + 1} 页",
                                        fontSize = 14.sp,
                                        color = if (pageIdx == currentPage) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "${(((pageIdx + 1).toFloat() / totalPages) * 100).roundToInt()}%",
                                        fontSize = 12.sp,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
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
private fun PdfHudActionPill(
    label: String,
    fg: Color,
    onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(fg.copy(alpha = 0.08f))
            .hyperOsPressScale(pressedScale = 0.92f, hapticOnTap = false, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = fg,
        )
    }
}
