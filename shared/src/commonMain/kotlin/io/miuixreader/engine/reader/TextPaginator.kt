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
    val text: String,
    val startCharOffset: Int,
)

data class PaginationSpec(
    val widthPx: Int,
    val heightPx: Int,
    val fontSizeSp: Float,
    val lineHeightMultiplier: Float,
    val letterSpacingSp: Float,
    val paragraphSpacingLines: Int,
    val firstLineIndent: Boolean,
    val boldText: Boolean,
)

/**
 * Deterministic Compose TextMeasurer paginator for local TXT chapters.
 * Slices a chapter into exact screen-fitting pages so Parallax / Cover / Slide / Fade
 * page-turn transitions render authentic discrete book sheets with zero layout jump.
 */
object TextPaginator {

    fun formatChapterBody(
        rawChapterText: String,
        chapterTitle: String,
        firstLineIndent: Boolean,
        extraParagraphGap: Boolean,
    ): String {
        val lines = rawChapterText.replace("\r\n", "\n").split('\n')
        val sb = StringBuilder()
        var skippedHeading = false
        val normalizedTitle = chapterTitle.trim()

        for (rawLine in lines) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) continue
            if (!skippedHeading && normalizedTitle.isNotEmpty() && trimmed == normalizedTitle) {
                skippedHeading = true
                continue
            }
            if (sb.isNotEmpty()) {
                sb.append('\n')
                if (extraParagraphGap) sb.append('\n')
            }
            if (firstLineIndent && !trimmed.startsWith("\u3000\u3000")) {
                sb.append("\u3000\u3000")
            }
            sb.append(trimmed)
        }
        return sb.toString().ifBlank { rawChapterText.trim() }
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
        if (spec.widthPx <= 40 || spec.heightPx <= 60) {
            return listOf(
                PaginatedPage(
                    chapterIndex = chapterIndex,
                    chapterTitle = chapterTitle,
                    pageIndexInChapter = 0,
                    totalPagesInChapter = 1,
                    isFirstPageOfChapter = true,
                    text = rawChapterText.trim(),
                    startCharOffset = 0,
                ),
            )
        }

        val formatted = formatChapterBody(
            rawChapterText = rawChapterText,
            chapterTitle = chapterTitle,
            firstLineIndent = spec.firstLineIndent,
            extraParagraphGap = spec.paragraphSpacingLines > 0,
        )

        if (formatted.isEmpty()) {
            return listOf(
                PaginatedPage(
                    chapterIndex = chapterIndex,
                    chapterTitle = chapterTitle,
                    pageIndexInChapter = 0,
                    totalPagesInChapter = 1,
                    isFirstPageOfChapter = true,
                    text = "",
                    startCharOffset = 0,
                ),
            )
        }

        // Measure in manageable chunks (<= 12,000 chars) to keep TextMeasurer snappy on long chapters
        val slices = mutableListOf<Pair<Int, String>>()
        var cursor = 0
        val totalLen = formatted.length

        while (cursor < totalLen) {
            val isFirst = slices.isEmpty()
            val availableHeight = if (isFirst) {
                (spec.heightPx - firstPageHeaderReservePx).coerceAtLeast(spec.heightPx / 2)
            } else {
                spec.heightPx
            }

            // Upper-bound slice size per page to avoid measuring 50KB when a page holds ~600 chars
            val windowEnd = (cursor + 2400).coerceAtMost(totalLen)
            val candidate = formatted.substring(cursor, windowEnd)

            val layout = textMeasurer.measure(
                text = AnnotatedString(candidate),
                style = bodyStyle,
                constraints = Constraints(maxWidth = spec.widthPx),
            )

            var lastFittingLine = 0
            for (line in 0 until layout.lineCount) {
                if (layout.getLineBottom(line) <= availableHeight.toFloat()) {
                    lastFittingLine = line
                } else {
                    break
                }
            }

            val endInCandidate = layout.getLineEnd(lastFittingLine, visibleEnd = false)
                .coerceAtLeast(1)
                .coerceAtMost(candidate.length)

            val pageText = candidate.substring(0, endInCandidate).trimEnd('\n')
            slices += cursor to pageText
            cursor += endInCandidate

            // Skip leading blank newlines at the top of the next page
            while (cursor < totalLen && formatted[cursor] == '\n') {
                cursor++
            }
        }

        val totalPages = slices.size.coerceAtLeast(1)
        return slices.mapIndexed { pageIdx, (offset, pageText) ->
            PaginatedPage(
                chapterIndex = chapterIndex,
                chapterTitle = chapterTitle,
                pageIndexInChapter = pageIdx,
                totalPagesInChapter = totalPages,
                isFirstPageOfChapter = pageIdx == 0,
                text = pageText,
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
