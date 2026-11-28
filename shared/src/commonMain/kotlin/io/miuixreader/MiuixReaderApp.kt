package io.miuixreader

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.miuixreader.model.LocalBook
import io.miuixreader.platform.ImportedBookFile
import io.miuixreader.platform.PlatformBridge
import io.miuixreader.ui.sample.SampleBooks
import io.miuixreader.ui.screens.BookshelfScreen
import io.miuixreader.ui.screens.SettingsScreen
import io.miuixreader.ui.screens.StatsScreen
import io.miuixreader.ui.screens.TxtReaderScreen
import io.miuixreader.ui.theme.MiuixReaderTheme
import io.miuixreader.ui.theme.ReaderSettings
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val CoverPalettePool = listOf(
    0xFF2B6DE9,
    0xFF2F855A,
    0xFF805AD5,
    0xFFDD6B20,
    0xFFD53F8C,
    0xFF319795,
)

@Composable
fun MiuixReaderApp() {
    var settings by remember { mutableStateOf(ReaderSettings()) }
    var books by remember { mutableStateOf(SampleBooks.builtInSamples()) }
    var activeBookId by remember { mutableStateOf<String?>(null) }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    fun mergeImportedFiles(files: List<ImportedBookFile>) {
        if (files.isEmpty()) return
        val existingPaths = books.mapNotNull { it.filePath }.toSet()
        val additions = files
            .filter { it.filePath !in existingPaths }
            .mapIndexed { idx, file ->
                val cleanTitle = file.fileName.substringBeforeLast('.')
                LocalBook(
                    id = "local-${file.filePath.hashCode()}",
                    name = cleanTitle,
                    author = "本地文件",
                    format = file.format,
                    filePath = file.filePath,
                    coverTintHex = CoverPalettePool[(books.size + idx) % CoverPalettePool.size],
                    durChapterTime = PlatformBridge.currentTimeMillis(),
                )
            }
        if (additions.isNotEmpty()) {
            books = additions + books
        }
    }

    LaunchedEffect(Unit) {
        mergeImportedFiles(PlatformBridge.scanSandboxBooks())
    }

    DisposableEffect(Unit) {
        PlatformBridge.setOpenInListener { imported ->
            mergeImportedFiles(listOf(imported))
            statusMessage = "已通过系统分享导入：${imported.fileName}"
        }
        onDispose {
            PlatformBridge.setOpenInListener(null)
        }
    }

    MiuixReaderTheme(settings = settings) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(MiuixTheme.colorScheme.background),
        ) {
            // SE 3 portrait: 375x667pt (ratio ~0.56); landscape 16:9: 667x375pt (ratio ~1.78)
            val isLandscape16x9 = maxWidth > maxHeight
            val activeBook = books.firstOrNull { it.id == activeBookId }

            if (activeBook != null) {
                TxtReaderScreen(
                    book = activeBook,
                    settings = settings,
                    isLandscape16x9 = isLandscape16x9,
                    onUpdateSettings = { settings = it },
                    onProgressChanged = { chIdx, chTitle, total ->
                        books = books.map { item ->
                            if (item.id == activeBook.id) {
                                item.copy(
                                    durChapterIndex = chIdx,
                                    durChapterTitle = chTitle,
                                    totalChapters = total,
                                    durChapterTime = PlatformBridge.currentTimeMillis(),
                                )
                            } else {
                                item
                            }
                        }
                    },
                    onBack = { activeBookId = null },
                )
            } else {
                val navItems = listOf(
                    "书架" to "书",
                    "统计" to "记",
                    "设置" to "设",
                )

                val pageContent: @Composable (Modifier) -> Unit = { contentMod ->
                    when (selectedTab) {
                        0 -> BookshelfScreen(
                            books = books,
                            isLandscape16x9 = isLandscape16x9,
                            gridLayout = settings.gridLayout,
                            statusMessage = statusMessage,
                            onToggleLayout = {
                                settings = settings.copy(gridLayout = !settings.gridLayout)
                            },
                            onImportBook = {
                                PlatformBridge.pickLocalBook { imported ->
                                    if (imported != null) {
                                        mergeImportedFiles(listOf(imported))
                                        statusMessage = "已导入：${imported.fileName}"
                                    }
                                }
                            },
                            onOpenBook = { book ->
                                statusMessage = null
                                activeBookId = book.id
                            },
                            modifier = contentMod,
                        )

                        1 -> StatsScreen(
                            books = books,
                            modifier = contentMod,
                        )

                        else -> SettingsScreen(
                            settings = settings,
                            onUpdateSettings = { settings = it },
                            onRescanSandbox = {
                                val scanned = PlatformBridge.scanSandboxBooks()
                                mergeImportedFiles(scanned)
                                statusMessage = "扫描完成，共发现 ${scanned.size} 个本地文件"
                                selectedTab = 0
                            },
                            modifier = contentMod,
                        )
                    }
                }

                if (isLandscape16x9) {
                    // 16:9 Landscape: Left HyperOS Navigation Rail saves vertical height
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.safeDrawing),
                    ) {
                        HyperOsSideRail(
                            items = navItems,
                            selectedIndex = selectedTab,
                            onSelect = { selectedTab = it },
                        )
                        pageContent(Modifier.weight(1f).fillMaxHeight())
                    }
                } else {
                    // SE 3 9:16 Portrait: Compact bottom HyperOS Navigation Bar
                    Scaffold(
                        bottomBar = {
                            HyperOsBottomBar(
                                items = navItems,
                                selectedIndex = selectedTab,
                                onSelect = { selectedTab = it },
                            )
                        },
                    ) { innerPadding ->
                        pageContent(Modifier.fillMaxSize().padding(innerPadding))
                    }
                }
            }
        }
    }
}

@Composable
private fun HyperOsBottomBar(
    items: List<Pair<String, String>>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(MiuixTheme.colorScheme.surface)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        items.forEachIndexed { index, (label, glyph) ->
            val selected = index == selectedIndex
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (selected) MiuixTheme.colorScheme.primary.copy(alpha = 0.12f)
                        else Color.Transparent,
                    )
                    .clickable { onSelect(index) }
                    .padding(vertical = 6.dp),
            ) {
                Text(
                    text = glyph,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) {
                        MiuixTheme.colorScheme.primary
                    } else {
                        MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                    },
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = label,
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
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

@Composable
private fun HyperOsSideRail(
    items: List<Pair<String, String>>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxHeight()
            .width(76.dp)
            .background(MiuixTheme.colorScheme.surface)
            .padding(horizontal = 8.dp, vertical = 12.dp),
    ) {
        items.forEachIndexed { index, (label, glyph) ->
            val selected = index == selectedIndex
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (selected) MiuixTheme.colorScheme.primary.copy(alpha = 0.14f)
                        else Color.Transparent,
                    )
                    .clickable { onSelect(index) }
                    .padding(vertical = 10.dp),
            ) {
                Text(
                    text = glyph,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) {
                        MiuixTheme.colorScheme.primary
                    } else {
                        MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                    },
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = label,
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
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
