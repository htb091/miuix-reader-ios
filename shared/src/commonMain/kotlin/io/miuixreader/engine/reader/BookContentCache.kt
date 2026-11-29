package io.miuixreader.engine.reader

import io.miuixreader.engine.epub.EpubParser
import io.miuixreader.engine.txt.LegadoTxtTocEngine
import io.miuixreader.model.BookFormat
import io.miuixreader.model.LegadoTxtTocRule
import io.miuixreader.model.LocalBook
import io.miuixreader.platform.PlatformBridge

data class CachedBookContent(
    val bookId: String,
    val tocRuleId: Long,
    val fullText: String,
    val parseResult: LegadoTxtTocEngine.ParseResult,
)

/**
 * Lightweight in-memory LRU cache for preloaded TXT & EPUB text and parsed chapters.
 * Keeps recent books 0ms-instant on tap so HyperOS open animations run at locked 60fps.
 */
object BookContentCache {
    private const val MAX_ENTRIES = 3
    private val entries = LinkedHashMap<String, CachedBookContent>()

    fun get(bookId: String, tocRuleId: Long): CachedBookContent? {
        val hit = entries[bookId] ?: return null
        if (hit.tocRuleId != tocRuleId) return null
        entries.remove(bookId)
        entries[bookId] = hit
        return hit
    }

    fun put(content: CachedBookContent) {
        entries.remove(content.bookId)
        entries[content.bookId] = content
        while (entries.size > MAX_ENTRIES) {
            val oldestKey = entries.keys.firstOrNull() ?: break
            entries.remove(oldestKey)
        }
    }

    fun loadAndCacheBlocking(book: LocalBook, ruleId: Long = book.tocRuleId): CachedBookContent {
        get(book.id, ruleId)?.let { return it }

        if (book.format == BookFormat.EPUB && book.filePath != null) {
            val rawBytes = PlatformBridge.readLocalFileBytes(book.filePath)
            val parsedEpub = rawBytes?.let { runCatching { EpubParser.parseEpub(it) }.getOrNull() }
            if (parsedEpub != null && parsedEpub.chapters.isNotEmpty()) {
                val result = LegadoTxtTocEngine.ParseResult(
                    chapters = parsedEpub.chapters,
                    matchedRule = LegadoTxtTocRule(
                        id = -100L,
                        name = "EPUB 原生目录 (${parsedEpub.chapters.size} 章)",
                        rule = "OPF Spine + NCX/NAV",
                    ),
                )
                return CachedBookContent(
                    bookId = book.id,
                    tocRuleId = ruleId,
                    fullText = parsedEpub.fullText,
                    parseResult = result,
                ).also { put(it) }
            }
            val fallbackText = "无法解析该 EPUB 文件（可能已加密 DRM 或文件损坏），请确认文件完整无加密。"
            val fallbackParse = LegadoTxtTocEngine.splitChapters(fallbackText, preferredRuleId = ruleId)
            return CachedBookContent(
                bookId = book.id,
                tocRuleId = ruleId,
                fullText = fallbackText,
                parseResult = fallbackParse,
            ).also { put(it) }
        }

        val text = when {
            book.sampleContent != null -> book.sampleContent
            book.format == BookFormat.TXT && book.filePath != null ->
                PlatformBridge.readTxtFile(book.filePath)
                    ?: "无法解码该 TXT 文件，请确认文件存在且编码受支持。"
            else ->
                "当前文件格式为 ${book.format.badge}。"
        }
        val parsed = LegadoTxtTocEngine.splitChapters(text, preferredRuleId = ruleId)
        return CachedBookContent(
            bookId = book.id,
            tocRuleId = ruleId,
            fullText = text,
            parseResult = parsed,
        ).also { put(it) }
    }
}
