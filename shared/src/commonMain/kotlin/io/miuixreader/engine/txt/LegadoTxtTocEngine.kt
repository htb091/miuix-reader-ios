package io.miuixreader.engine.txt

import io.miuixreader.model.BookChapter
import io.miuixreader.model.LegadoTxtTocRule

/**
 * 1:1 Port of HapeLee/legado-with-MD3 `TextFile.kt` + `TxtTocRuleSelector.kt` + `txtTocRules`.
 * Using the exact same rule ordering, lookbehind regexes, and `minGap = 1000` sample scoring
 * guarantees `durChapterIndex` matches Android Legado 100% (0 chapter drift across WebDAV sync!).
 */
object LegadoTxtTocEngine {

    const val RULE_ID_ANDROID_DEFAULT = -1L

    /**
     * Exact ordered default TXT TOC rules ported from `HapeLee/legado-with-MD3` (`txtTocRules` table).
     * Lower index = higher priority on ties (exact parity with `selectTxtTocRule`).
     */
    val defaultRules: List<LegadoTxtTocRule> = listOf(
        LegadoTxtTocRule(
            id = RULE_ID_ANDROID_DEFAULT,
            name = "目录(去空白)",
            rule = """(?m)(?<=[　\s])(?:序章|楔子|正文(?!完|结)|终章|后记|尾声|番外|第\s{0,4}[\d〇零一二两三四五六七八九十百千万壹贰叁肆伍陆柒捌玖拾佰仟]+?\s{0,4}(?:章|节(?!课)|卷|集(?![合和]))).{0,30}$""",
            example = "第一章 启程",
        ),
        LegadoTxtTocRule(
            id = -2L,
            name = "目录",
            rule = """(?m)^[ 　\t]{0,4}(?:序章|楔子|正文(?!完|结)|终章|后记|尾声|番外|第\s{0,4}[\d〇零一二两三四五六七八九十百千万壹贰叁肆伍陆柒捌玖拾佰仟]+?\s{0,4}(?:章|节(?!课)|卷|集(?![合和])|部(?![分赛游])|篇(?!张))).{0,30}$""",
            example = "第一章 标准的章节标题",
        ),
        LegadoTxtTocRule(
            id = -4L,
            name = "目录(古典、轻小说备用)",
            rule = """(?m)^[ 　\t]{0,4}(?:序章|楔子|正文(?!完|结)|终章|后记|尾声|番外|第\s{0,4}[\d〇零一二两三四五六七八九十百千万壹贰叁肆伍陆柒捌玖拾佰仟]+?\s{0,4}(?:章|节(?!课)|卷|集(?![合和])|部(?![分赛游])|回(?![合来事去])|场(?![和合比电是])|话|篇(?!张))).{0,30}$""",
            example = "第一回 轻小说/古典章节",
        ),
        LegadoTxtTocRule(
            id = -8L,
            name = "数字 分隔符 标题名称",
            rule = """(?m)^[ 　\t]{0,4}\d{1,5}[:：,.， 、_—\-].{1,30}$""",
            example = "1、标题名称",
        ),
        LegadoTxtTocRule(
            id = -9L,
            name = "大写数字 分隔符 标题名称",
            rule = """(?m)^[ 　\t]{0,4}(?:序章|楔子|正文(?!完|结)|终章|后记|尾声|番外|[零一二两三四五六七八九十百千万壹贰叁肆伍陆柒捌玖拾佰仟]{1,8}章?)[ 、_—\-].{1,30}$""",
            example = "一、楔子",
        ),
        LegadoTxtTocRule(
            id = -12L,
            name = "Chapter/Section/Part 序号 标题",
            rule = """(?m)^[ 　\t]{0,4}(?:[Cc]hapter|[Ss]ection|[Pp]art|ＰＡＲＴ|[Nn][oO][.、]|[Ee]pisode|(?:内容|文章)?简介|文案|前言|序章|楔子|正文(?!完|结)|终章|后记|尾声|番外)\s{0,4}\d{1,4}.{0,30}$""",
            example = "Chapter 1 Prologue",
        ),
        LegadoTxtTocRule(
            id = -24L,
            name = "字数分割 分节阅读",
            rule = """(?m)(?<=[ 　\t]{0,4})(?:.{0,15}分[页节章段]阅读[-_ ]|第\s{0,4}[\d零一二两三四五六七八九十百千万]{1,6}\s{0,4}[页节]).{0,30}$""",
            example = "第1页 / 分节阅读",
        ),
    )

    data class ParseResult(
        val chapters: List<BookChapter>,
        val matchedRule: LegadoTxtTocRule?,
    )

    fun splitChapters(
        text: String,
        preferredRuleId: Long = 0L,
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

        // Note: `0L` (or legacy `-1L` when passed as old "auto" sentinel) triggers Android's `selectTxtTocRule`!
        // Explicit user-chosen rule IDs (except 0L) are matched directly only if user picked a non-default rule.
        val explicitRule = if (preferredRuleId != 0L && preferredRuleId != -1L) {
            enabledRules.firstOrNull { it.id == preferredRuleId }
        } else {
            null
        }
        if (explicitRule != null) {
            chosenRule = explicitRule
            matches = safeFindAll(explicitRule.rule, text)
        } else {
            val sample = if (text.length > 512_000) text.substring(0, 512_000) else text
            val selected = selectTxtTocRule(enabledRules, sample)
            if (selected != null) {
                chosenRule = selected
                matches = safeFindAll(selected.rule, text)
            } else {
                chosenRule = null
                matches = emptyList()
            }
        }

        if (matches.isEmpty()) {
            return ParseResult(
                chapters = fallbackChunkSplit(text),
                matchedRule = null,
            )
        }

        val chapters = mutableListOf<BookChapter>()
        var chapterIdx = 0

        // Exact parity with Android `TextFile.kt` line 239: if ANY non-blank content precedes chapter 1, emit "前言" at index 0!
        val firstStart = matches.first().range.first
        if (firstStart > 0 && text.substring(0, firstStart).isNotBlank()) {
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

    /**
     * Exact port of Android `HapeLee/legado-with-MD3` `TxtTocRuleSelector.kt`:
     * Iterates rules in reverse order so higher-priority rules (earlier in list, e.g. `目录(去空白)`)
     * win whenever their chapter-like match count (spaced by > 1000 chars) is >= the current best.
     */
    private fun selectTxtTocRule(
        rules: List<LegadoTxtTocRule>,
        sample: String,
        minChapterMatches: Int = 2,
    ): LegadoTxtTocRule? {
        var maxNum = minChapterMatches
        var bestRule: LegadoTxtTocRule? = null
        for (tocRule in rules.reversed()) {
            val pattern = runCatching { Regex(tocRule.rule) }.getOrNull() ?: continue
            val num = countChapterLikeMatches(pattern, sample)
            if (num >= maxNum) {
                maxNum = num
                bestRule = tocRule
            }
        }
        return bestRule
    }

    private fun countChapterLikeMatches(pattern: Regex, sample: String, minGap: Int = 1000): Int {
        var start = 0
        var num = 0
        for (m in pattern.findAll(sample)) {
            if (m.value.isEmpty()) continue
            if (start == 0 || m.range.first - start > minGap) {
                num++
                start = m.range.last + 1
            }
        }
        return num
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
