package io.miuixreader.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Hardware-accelerated native PDF reader view (backed by Apple PDFKit `PDFView` on iOS 16+).
 */
@Composable
expect fun PlatformPdfView(
    filePath: String,
    targetPageIndex: Int,
    pageJumpToken: Int,
    horizontalPaging: Boolean,
    isDarkTheme: Boolean,
    onPageChanged: (pageIndex: Int, totalPages: Int) -> Unit,
    onSingleTap: () -> Unit,
    modifier: Modifier = Modifier,
)
