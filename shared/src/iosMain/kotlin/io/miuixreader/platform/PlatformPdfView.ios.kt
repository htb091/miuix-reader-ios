@file:OptIn(ExperimentalForeignApi::class)

package io.miuixreader.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitView
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCAction
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSURL
import platform.PDFKit.PDFDocument
import platform.PDFKit.PDFView
import platform.UIKit.UIColor
import platform.UIKit.UITapGestureRecognizer
import platform.darwin.NSObject
import platform.objc.sel_registerName

private class PdfViewControllerState(
    var lastFilePath: String = "",
    var lastHorizontal: Boolean? = null,
    var lastJumpToken: Int = -1,
    var observerToken: Any? = null,
    var tapTarget: PdfTapTarget? = null,
)

private class PdfTapTarget(
    private val onTapProvider: () -> Unit,
) : NSObject() {
    @ObjCAction
    fun handleSingleTap() {
        onTapProvider()
    }
}

@Composable
actual fun PlatformPdfView(
    filePath: String,
    targetPageIndex: Int,
    pageJumpToken: Int,
    horizontalPaging: Boolean,
    isDarkTheme: Boolean,
    onPageChanged: (pageIndex: Int, totalPages: Int) -> Unit,
    onSingleTap: () -> Unit,
    modifier: Modifier,
) {
    val latestOnPageChanged = rememberUpdatedState(onPageChanged)
    val latestOnSingleTap = rememberUpdatedState(onSingleTap)
    val holder = remember { PdfViewControllerState() }

    DisposableEffect(Unit) {
        onDispose {
            holder.observerToken?.let { token ->
                NSNotificationCenter.defaultCenter.removeObserver(token)
            }
            holder.observerToken = null
            holder.tapTarget = null
        }
    }

    UIKitView(
        modifier = modifier,
        factory = {
            val pdfView = PDFView().apply {
                autoScales = true
                displaysPageBreaks = true
                backgroundColor = if (isDarkTheme) {
                    UIColor.colorWithWhite(0.08, 1.0)
                } else {
                    UIColor.colorWithRed(0.95, 0.94, 0.91, 1.0)
                }
            }

            // Single-tap recognizer toggles Miuix floating HUD without blocking PDF links or pinch-zoom
            val tapTarget = PdfTapTarget { latestOnSingleTap.value() }
            holder.tapTarget = tapTarget
            val tapRecognizer = UITapGestureRecognizer(
                target = tapTarget,
                action = sel_registerName("handleSingleTap"),
            ).apply {
                numberOfTapsRequired = 1uL
                cancelsTouchesInView = false
            }
            pdfView.addGestureRecognizer(tapRecognizer)

            // Observe native PDFKit page changes
            holder.observerToken = NSNotificationCenter.defaultCenter.addObserverForName(
                name = "PDFViewPageChanged",
                `object` = pdfView,
                queue = NSOperationQueue.mainQueue,
            ) { _ ->
                val doc = pdfView.document ?: return@addObserverForName
                val total = doc.pageCount.toInt()
                val curPage = pdfView.currentPage ?: return@addObserverForName
                val idx = doc.indexForPage(curPage).toInt()
                if (total > 0 && idx in 0 until total) {
                    latestOnPageChanged.value(idx, total)
                }
            }

            pdfView
        },
        update = { pdfView ->
            pdfView.backgroundColor = if (isDarkTheme) {
                UIColor.colorWithWhite(0.08, 1.0)
            } else {
                UIColor.colorWithRed(0.95, 0.94, 0.91, 1.0)
            }

            if (holder.lastFilePath != filePath) {
                holder.lastFilePath = filePath
                val doc = PDFDocument(uRL = NSURL.fileURLWithPath(filePath))
                pdfView.document = doc
                val total = doc.pageCount.toInt()
                if (total > 0) {
                    val safeIdx = targetPageIndex.coerceIn(0, total - 1)
                    doc.pageAtIndex(safeIdx.toULong())?.let { pdfView.goToPage(it) }
                    latestOnPageChanged.value(safeIdx, total)
                }
                holder.lastJumpToken = pageJumpToken
            }

            if (holder.lastHorizontal != horizontalPaging) {
                holder.lastHorizontal = horizontalPaging
                // 0L = kPDFDisplaySinglePage, 1L = kPDFDisplaySinglePageContinuous
                pdfView.displayMode = if (horizontalPaging) 0L else 1L
                // 1L = kPDFDisplayDirectionHorizontal, 0L = kPDFDisplayDirectionVertical
                pdfView.displayDirection = if (horizontalPaging) 1L else 0L
                pdfView.usePageViewController(horizontalPaging, withViewOptions = null)
                pdfView.autoScales = true
            }

            if (holder.lastJumpToken != pageJumpToken) {
                holder.lastJumpToken = pageJumpToken
                val doc = pdfView.document
                val total = doc?.pageCount?.toInt() ?: 0
                if (doc != null && total > 0) {
                    val safeIdx = targetPageIndex.coerceIn(0, total - 1)
                    doc.pageAtIndex(safeIdx.toULong())?.let { pdfView.goToPage(it) }
                }
            }
        },
        onRelease = {
            holder.observerToken?.let { token ->
                NSNotificationCenter.defaultCenter.removeObserver(token)
            }
            holder.observerToken = null
            holder.tapTarget = null
        },
    )
}
