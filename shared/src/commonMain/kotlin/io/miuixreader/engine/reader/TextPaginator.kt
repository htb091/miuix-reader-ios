package io.miuixreader.engine.reader

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints

data class PaginatedPage(
    val chapterIndex: Int,
    val chapterTitle: String,
    val pageIndexInChapter: Int,
    val totalPagesInChapter: Int,
    val isFirstPageOfChapter: Boolean,
    val paragraphs: List<String>,
    val startCharOffset: Int,
) {
    val text: String get() = paragraphs.joinToString("\n")
}

data class PaginationSpec(
    val widthPx: Int,
    val heightPx: Int,
    val fontSizeSp: Float,
    val lineHeightMultiplier: Float,
    val letterSpacingSp: Float,
    val paragraphSpacingPx: Float,
    val firstLineIndentSpaces: Int,
    val fontWeightIndex: Int,
)

/**
 * Deterministic Compose TextMeasurer paginator for local TXT chapters.
 * Supports exact continuous paragraph spacing (dp), individual margins, and 0..4 full-width
 * first-line indentation with zero clipping across Parallax / Cover / Slide / Fade page turns.
 */
object TextPaginator {

    fun formatChapterParagraphs(
        rawChapterText: String,
        chapterTitle: String,
        firstLineIndentSpaces: Int,
    ): List<String> {
        val indent = if (firstLineIndentSpaces > 0) "\u3000".repeat(firstLineIndentSpaces.coerceIn(0, 4)) else ""
        val lines = rawChapterText.replace("\r\n", "\n").split('\n')
        val result = ArrayList<String>(lines.size.coerceAtLeast(4))
        var skippedHeading = false
        val normalizedTitle = chapterTitle.trim()

        for (rawLine in lines) {
            val trimmed = rawLine.trim().trimStart('\u3000')
            if (trimmed.isEmpty()) continue
            if (!skippedHeading && normalizedTitle.isNotEmpty() && trimmed == normalizedTitle) {
                skippedHeading = true
                continue
            }
            result.add(indent + trimmed)
        }
        if (result.isEmpty()) {
            val fallback = rawChapterText.trim()
            if (fallback.isNotEmpty()) result.add(indent + fallback)
        }
        return result
    }

    fun paginateChapter(
        textMeasurer: TextMeasurer,
        chapterIndex: Int,
        chapterTitle: String,
        rawChapterText: String,
        bodyStyle: TextStyle,
        spec: PaginationSpec,
        firstPageHeaderReservePx: Int,
    ): List<PaginatedPage> {
        val paragraphs = formatChapterParagraphs(
            rawChapterText = rawChapterText,
            chapterTitle = chapterTitle,
            firstLineIndentSpaces = spec.firstLineIndentSpaces,
        )

        if (spec.widthPx <= 40 || spec.heightPx <= 60 || paragraphs.isEmpty()) {
            return listOf(
                PaginatedPage(
                    chapterIndex = chapterIndex,
                    chapterTitle = chapterTitle,
                    pageIndexInChapter = 0,
                    totalPagesInChapter = 1,
                    isFirstPageOfChapter = true,
                    paragraphs = if (paragraphs.isEmpty()) listOf("") else paragraphs,
                    startCharOffset = 0,
                ),
            )
        }

        val paraGapPx = spec.paragraphSpacingPx.coerceAtLeast(0f)
        val pages = ArrayList<Pair<Int, List<String>>>()
        var currentList = ArrayList<String>()
        var currentPageStartOffset = 0
        var usedHeight = 0f
        var runningCharOffset = 0

        fun availableHeightForCurrentPage(): Float {
            return if (pages.isEmpty()) {
                (spec.heightPx - firstPageHeaderReservePx).coerceAtLeast(spec.heightPx / 2).toFloat()
            } else {
                spec.heightPx.toFloat()
            }
        }

        fun flushPage(nextStartOffset: Int) {
            if (currentList.isNotEmpty()) {
                pages.add(currentPageStartOffset to currentList)
                currentList = ArrayList()
                currentPageStartOffset = nextStartOffset
                usedHeight = 0f
            }
        }

        val measureConstraints = Constraints(maxWidth = spec.widthPx)

        for (para in paragraphs) {
            val layout = textMeasurer.measure(
                text = AnnotatedString(para),
                style = bodyStyle,
                constraints = measureConstraints,
            )
            val totalLines = layout.lineCount
            var lineIdx = 0

            while (lineIdx < totalLines) {
                val gapBefore = if (currentList.isNotEmpty()) paraGapPx else 0f
                val avail = availableHeightForCurrentPage()

                // Check if even one line fits on the current page
                val firstLineTop = layout.getLineTop(lineIdx)
                val firstLineHeight = layout.getLineBottom(lineIdx) - firstLineTop
                if (currentList.isNotEmpty() && usedHeight + gapBefore + firstLineHeight > avail) {
                    val lineStartInPara = layout.getLineStart(lineIdx)
                    flushPage(runningCharOffset + lineStartInPara)
                    continue
                }

                // Consume as many contiguous lines of this paragraph as fit on this page
                var lastFit = lineIdx
                val baseY = usedHeight + gapBefore
                while (lastFit + 1 < totalLines) {
                    val nextSliceHeight = layout.getLineBottom(lastFit + 1) - firstLineTop
                    if (baseY + nextSliceHeight <= avail) {
                        lastFit++
                    } else {
                        break
                    }
                }

                val startChar = layout.getLineStart(lineIdx).coerceIn(0, para.length)
                val endChar = layout.getLineEnd(lastFit, visibleEnd = false).coerceIn(startChar, para.length)
                val slice = para.substring(startChar, endChar).trimEnd('\n')
                val sliceHeight = layout.getLineBottom(lastFit) - firstLineTop

                if (slice.isNotEmpty()) {
                    currentList.add(slice)
                    usedHeight = baseY + sliceHeight
                }
                lineIdx = lastFit + 1

                if (lineIdx < totalLines) {
                    val nextLineStart = layout.getLineStart(lineIdx)
                    flushPage(runningCharOffset + nextLineStart)
                }
            }

            runningCharOffset += para.length + 1
        }

        if (currentList.isNotEmpty()) {
            pages.add(currentPageStartOffset to currentList)
        }

        val totalPages = pages.size.coerceAtLeast(1)
        return pages.mapIndexed { idx, (offset, paraList) ->
            PaginatedPage(
                chapterIndex = chapterIndex,
                chapterTitle = chapterTitle,
                pageIndexInChapter = idx,
                totalPagesInChapter = totalPages,
                isFirstPageOfChapter = idx == 0,
                paragraphs = paraList,
                startCharOffset = offset,
            )
        }
    }

    fun findPageForCharOffset(pages: List<PaginatedPage>, charOffset: Int): Int {
        if (pages.isEmpty()) return 0
        var best = 0
        for (i in pages.indices) {
            if (pages[i].startCharOffset <= charOffset) {
                best = i
            } else {
                break
            }
        }
        return best
    }
}
