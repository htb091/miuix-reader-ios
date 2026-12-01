package io.miuixreader.engine.sync

import io.miuixreader.model.BookChapter
import kotlin.math.abs

/**
 * Resolves cross-device Legado chapter progress accurately across TXT & EPUB files even when
 * front-matter / cover / volume / TOC chapter counts differ between Android and iOS
 * (e.g., Android's index 494 = "第495章" vs iOS's index 494 = "第491章").
 */
object ChapterTitleMatcher {

    private val CHAPTER_NUM_PREFIX = Regex(
        """^\s*(?:第\s*([0-9]+|[〇零一二两三四五六七八九十百千万]+)\s*[章回节卷集部篇]|(?:Chapter|Ch\.?)\s*([0-9]+)|([0-9]{1,5})(?:\s*[、.．:\s-]))""",
        RegexOption.IGNORE_CASE,
    )
    private val PUNCT_SPACE_REGEX = Regex("""[\s\u3000·•\-—–_.,，。:：!！?？'"“”‘’()（）\[\]【】《》]+""")

    data class ChapterMatchResult(
        val index: Int,
        val matchedByTitle: Boolean,
    )

    fun resolveChapterIndex(
        chapters: List<BookChapter>,
        fallbackIndex: Int,
        targetTitle: String?,
    ): Int = resolveChapterIndexWithConfidence(chapters, fallbackIndex, targetTitle).index

    fun resolveChapterIndexWithConfidence(
        chapters: List<BookChapter>,
        fallbackIndex: Int,
        targetTitle: String?,
    ): ChapterMatchResult {
        if (chapters.isEmpty()) return ChapterMatchResult(0, matchedByTitle = false)
        val clampedFallback = fallbackIndex.coerceIn(0, chapters.lastIndex)
        val cleanTarget = targetTitle?.trim().orEmpty()
        if (cleanTarget.isEmpty()) return ChapterMatchResult(clampedFallback, matchedByTitle = false)

        val targetNorm = normalize(cleanTarget)
        val targetNum = extractChapterNumber(cleanTarget)
        val targetSub = extractSubtitle(cleanTarget)

        // 1. Check if fallbackIndex ALREADY matches targetTitle (fast path!)
        val fallbackChapter = chapters[clampedFallback]
        if (matchesTitleOrNumber(fallbackChapter.title, targetNorm, targetNum, targetSub)) {
            return ChapterMatchResult(clampedFallback, matchedByTitle = true)
        }

        // 2. Exact normalized title match across the entire book (closest to fallbackIndex if duplicates)
        val exactMatches = chapters.indices.filter { idx ->
            normalize(chapters[idx].title) == targetNorm && targetNorm.isNotEmpty()
        }
        if (exactMatches.isNotEmpty()) {
            val best = exactMatches.minByOrNull { abs(it - clampedFallback) } ?: exactMatches.first()
            return ChapterMatchResult(best, matchedByTitle = true)
        }

        // 3. Match by extracted chapter number (supports both "第495章" and "第四百九十五章"!)
        if (targetNum != null) {
            val numberMatches = chapters.indices.filter { idx ->
                extractChapterNumber(chapters[idx].title) == targetNum
            }
            if (numberMatches.isNotEmpty()) {
                // If subtitle is available, prefer the candidate whose subtitle also matches!
                if (targetSub.length >= 2) {
                    val numAndSub = numberMatches.firstOrNull { idx ->
                        val candSub = extractSubtitle(chapters[idx].title)
                        candSub.isNotEmpty() && (candSub == targetSub || candSub.contains(targetSub) || targetSub.contains(candSub))
                    }
                    if (numAndSub != null) return ChapterMatchResult(numAndSub, matchedByTitle = true)
                }
                val best = numberMatches.minByOrNull { abs(it - clampedFallback) } ?: numberMatches.first()
                return ChapterMatchResult(best, matchedByTitle = true)
            }
        }

        // 4. Match by subtitle body (e.g., Android "第495章 周离醒醒" vs EPUB "周离醒醒")
        if (targetSub.length >= 2) {
            val subMatches = chapters.indices.filter { idx ->
                val candNorm = normalize(chapters[idx].title)
                val candSub = extractSubtitle(chapters[idx].title)
                (candSub.length >= 2 && (candSub == targetSub || candSub.contains(targetSub) || targetSub.contains(candSub))) ||
                    (candNorm.length >= 2 && (candNorm.contains(targetSub) || targetSub.contains(candNorm)))
            }
            if (subMatches.isNotEmpty()) {
                val best = subMatches.minByOrNull { abs(it - clampedFallback) } ?: subMatches.first()
                return ChapterMatchResult(best, matchedByTitle = true)
            }
        }

        return ChapterMatchResult(clampedFallback, matchedByTitle = false)
    }

    private fun matchesTitleOrNumber(
        candidateTitle: String,
        targetNorm: String,
        targetNum: Int?,
        targetSub: String,
    ): Boolean {
        val candNorm = normalize(candidateTitle)
        if (targetNorm.isNotEmpty() && candNorm == targetNorm) return true
        val candNum = extractChapterNumber(candidateTitle)
        if (targetNum != null && candNum != null) {
            return targetNum == candNum
        }
        if (targetSub.length >= 2) {
            val candSub = extractSubtitle(candidateTitle)
            if (candSub.length >= 2 && (candSub == targetSub || candSub.contains(targetSub) || targetSub.contains(candSub))) {
                return true
            }
        }
        return false
    }

    private fun normalize(text: String): String =
        text.replace(PUNCT_SPACE_REGEX, "").lowercase()

    private fun extractSubtitle(title: String): String {
        val stripped = title.replace(CHAPTER_NUM_PREFIX, "").trim()
        return normalize(stripped)
    }

    fun extractChapterNumber(title: String): Int? {
        val m = CHAPTER_NUM_PREFIX.find(title) ?: return null
        val raw = m.groupValues[1].ifEmpty { m.groupValues[2].ifEmpty { m.groupValues[3] } }
        if (raw.isEmpty()) return null
        raw.toIntOrNull()?.let { return it }
        return parseChineseNumber(raw)
    }

    private fun parseChineseNumber(raw: String): Int? {
        val digits = mapOf(
            '零' to 0, '〇' to 0,
            '一' to 1, '二' to 2, '两' to 2, '三' to 3, '四' to 4,
            '五' to 5, '六' to 6, '七' to 7, '八' to 8, '九' to 9,
        )
        val units = mapOf('十' to 10, '百' to 100, '千' to 1000, '万' to 10000)

        // Handle pure positional digits like "四九五" -> 495
        if (raw.all { it in digits }) {
            var acc = 0
            for (ch in raw) acc = acc * 10 + (digits[ch] ?: 0)
            return acc
        }

        var total = 0
        var section = 0
        var current = 0
        var valid = false

        for (ch in raw) {
            val d = digits[ch]
            if (d != null) {
                current = d
                valid = true
                continue
            }
            val u = units[ch]
            if (u != null) {
                valid = true
                if (u == 10000) {
                    section = (section + current) * u
                    total += section
                    section = 0
                    current = 0
                } else {
                    val mult = if (current == 0 && u == 10 && section == 0) 1 else current
                    section += mult * u
                    current = 0
                }
            } else {
                return null
            }
        }
        return if (valid) total + section + current else null
    }
}
