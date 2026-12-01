package io.miuixreader.engine.txt

import io.miuixreader.model.BookChapter
import io.miuixreader.model.LegadoTxtTocRule

/**
 * Port of Legado / HapeLee/legado-with-MD3 TXT TOC regex splitting engine.
 * Keeping the same rule set ensures `durChapterIndex` and `durChapterPos` stay aligned
 * with Android backups synced over WebDAV.
 */
object LegadoTxtTocEngine {

    val defaultRules: List<LegadoTxtTocRule> = listOf(
        LegadoTxtTocRule(
            id = 1L,
            name = "目录(去空白) 第X章/节/卷/回",
            rule = """(?m)^[ \t\u3000]{0,4}(?:序章|楔子|正文(?!完|结)|终章|后记|尾声|番外|第[\s]{0,4}[\d〇零一二两三四五六七八九十百千万壹贰叁肆伍陆柒捌玖拾佰仟]+[\s]{0,4}(?:章|节(?!课)|卷|集(?![合和])|部(?![分门])|篇(?!张)|回)).{0,32}$""",
            example = "第一章 启程",
        ),
        LegadoTxtTocRule(
            id = 2L,
            name = "卷 + 章节复合标题",
            rule = """(?m)^[ \t\u3000]{0,4}(?:(?:第[0-9一二三四五六七八九十百]+[卷部]|卷[0-9一二三四五六七八九十百]+)[ \t]*)?(?:第[0-9〇零一二两三四五六七八九十百千万]+[章回节]).{0,36}$""",
            example = "第一卷 第一章 初遇",
        ),
        LegadoTxtTocRule(
            id = 3L,
            name = "纯数字/序数标题 (1. / 001 / Chapter 1)",
            rule = """(?m)^[ \t\u3000]{0,4}(?:(?:Chapter|Section|CHAPTER)\s*\d+|\d{1,4}[\.、\s]\s*\S).{0,36}$""",
            example = "Chapter 1 / 1. 引言",
        ),
        LegadoTxtTocRule(
            id = 4L,
            name = "中文序数标题 (一、 / 二、)",
            rule = """(?m)^[ \t\u3000]{0,4}[一二三四五六七八九十百千万]+[、\.．]\s*\S.{0,30}$""",
            example = "一、楔子",
        ),
    )

    data class ParseResult(
        val chapters: List<BookChapter>,
        val matchedRule: LegadoTxtTocRule?,
    )

    fun splitChapters(
        text: String,
        preferredRuleId: Long = -1L,
        customRules: List<LegadoTxtTocRule> = defaultRules,
    ): ParseResult {
        if (text.isBlank()) {
            return ParseResult(
                chapters = listOf(BookChapter(0, "正文", 0, text.length)),
                matchedRule = null,
            )
        }

        val enabledRules = customRules.filter { it.enable }
        val chosenRule: LegadoTxtTocRule?
        val matches: List<MatchResult>

        val explicitRule = enabledRules.firstOrNull { it.id == preferredRuleId }
        if (explicitRule != null) {
            chosenRule = explicitRule
            matches = safeFindAll(explicitRule.rule, text)
        } else {
            // Prioritize canonical Legado `第X章` rules (id 1..2) when they clearly match (>= 3 chapters)
            // so numbered lists (`1.`) or Chinese ordinals (`一、`) in body prose never inflate chapter counts!
            var bestRule: LegadoTxtTocRule? = null
            var bestMatches: List<MatchResult> = emptyList()
            val primaryRules = enabledRules.filter { it.id == 1L || it.id == 2L }
            for (rule in primaryRules) {
                val found = safeFindAll(rule.rule, text)
                if (found.size > bestMatches.size) {
                    bestRule = rule
                    bestMatches = found
                }
            }
            if (bestMatches.size < 3) {
                for (rule in enabledRules) {
                    if (rule in primaryRules) continue
                    val found = safeFindAll(rule.rule, text)
                    if (found.size > bestMatches.size) {
                        bestRule = rule
                        bestMatches = found
                    }
                }
            }
            chosenRule = bestRule
            matches = bestMatches
        }

        if (matches.isEmpty()) {
            return ParseResult(
                chapters = fallbackChunkSplit(text),
                matchedRule = null,
            )
        }

        val chapters = mutableListOf<BookChapter>()
        var chapterIdx = 0

        // Preserve preface if significant content precedes the first chapter heading
        val firstStart = matches.first().range.first
        if (firstStart > 40 && text.substring(0, firstStart).isNotBlank()) {
            chapters += BookChapter(
                index = chapterIdx++,
                title = "前言",
                startOffset = 0,
                endOffset = firstStart,
            )
        }

        matches.forEachIndexed { idx, match ->
            val start = match.range.first
            val end = if (idx + 1 < matches.size) matches[idx + 1].range.first else text.length
            val title = match.value.trim().ifBlank { "第 ${chapterIdx + 1} 章" }
            chapters += BookChapter(
                index = chapterIdx++,
                title = title,
                startOffset = start,
                endOffset = end,
            )
        }

        return ParseResult(chapters = chapters, matchedRule = chosenRule)
    }

    fun sliceChapterText(fullText: String, chapter: BookChapter): String {
        val safeStart = chapter.startOffset.coerceIn(0, fullText.length)
        val safeEnd = chapter.endOffset.coerceIn(safeStart, fullText.length)
        return fullText.substring(safeStart, safeEnd).trim()
    }

    /**
     * Fallback chapter matching strategy inspired by Legado/KOReader sync:
     * prefer exact title match if chapter counts drifted across devices.
     */
    fun resolveSyncedChapterIndex(
        chapters: List<BookChapter>,
        durChapterIndex: Int,
        durChapterTitle: String?,
    ): Int {
        if (chapters.isEmpty()) return 0
        if (!durChapterTitle.isNullOrBlank()) {
            val exact = chapters.indexOfFirst { it.title.trim() == durChapterTitle.trim() }
            if (exact >= 0) return exact
        }
        return durChapterIndex.coerceIn(0, chapters.lastIndex)
    }

    private fun safeFindAll(pattern: String, text: String): List<MatchResult> =
        runCatching { Regex(pattern).findAll(text).toList() }.getOrDefault(emptyList())

    private fun fallbackChunkSplit(text: String, chunkSize: Int = 5000): List<BookChapter> {
        val result = mutableListOf<BookChapter>()
        var start = 0
        var idx = 0
        while (start < text.length) {
            var end = (start + chunkSize).coerceAtMost(text.length)
            if (end < text.length) {
                val newline = text.indexOf('\n', end)
                if (newline in end..(end + 300)) {
                    end = newline + 1
                }
            }
            result += BookChapter(
                index = idx,
                title = "第 ${idx + 1} 节",
                startOffset = start,
                endOffset = end,
            )
            start = end
            idx++
        }
        return result
    }
}
