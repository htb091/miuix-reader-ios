package io.miuixreader.engine.sync

data class ParsedBookMeta(
    val title: String,
    val author: String,
)

/**
 * Extracts clean book title and author from common Chinese local e-book filenames
 * (aligned with Legado's local book import rules) so WebDAV `bookProgress/<name>_<author>.json`
 * and `backup*.zip` match Android Legado books automatically!
 *
 * Examples:
 * - "这只妖怪不太冷 作者：金色茉莉花.txt" -> ("这只妖怪不太冷", "金色茉莉花")
 * - "暗恋·橘生淮南（全集） 作者：八月长安.txt" -> ("暗恋·橘生淮南（全集）", "八月长安")
 * - "这只妖怪不太冷 - 金色茉莉花（窄边距）.epub" -> ("这只妖怪不太冷", "金色茉莉花")
 * - "《天女绝册》1-117 作者：不回首.txt" -> ("天女绝册", "不回首")
 */
object BookFilenameParser {

    private val FILE_EXT_REGEX = Regex("""\.(?:txt|epub|pdf|azw3|mobi|zip)$""", RegexOption.IGNORE_CASE)
    private val AUTHOR_TAG_REGEX = Regex("""(?i)\s*(?:作者|著|by)\s*[:：]\s*(.+)$""")
    private val DASH_SPLIT_REGEX = Regex("""^(.+?)\s+[-—–]\s+(.+)$""")
    private val TRAILING_EDITION_TAGS = Regex("""\s*[\(（\[【][^\)）\]】]*(?:窄边距|精校|校对|完整|完结|未删减|番外|排版|高清|全本)[^\)）\]】]*[\)）\]】]""")
    private val BOOK_QUOTES_REGEX = Regex("""^《([^》]+)》\s*(.*)$""")

    fun parseFromFileName(fileName: String): ParsedBookMeta {
        val stem = fileName.replace(FILE_EXT_REGEX, "").trim()
        var titlePart = stem
        var authorPart = ""

        // 1. Check explicit "作者：xxx" / "作者: xxx"
        val authorMatch = AUTHOR_TAG_REGEX.find(titlePart)
        if (authorMatch != null) {
            authorPart = cleanAuthor(authorMatch.groupValues[1])
            titlePart = titlePart.substring(0, authorMatch.range.first).trim()
        } else {
            // 2. Check "书名 - 作者名"
            val dashMatch = DASH_SPLIT_REGEX.find(titlePart)
            if (dashMatch != null) {
                titlePart = dashMatch.groupValues[1].trim()
                authorPart = cleanAuthor(dashMatch.groupValues[2])
            }
        }

        // 3. Unwrap leading 《书名》1-117
        val quoteMatch = BOOK_QUOTES_REGEX.find(titlePart)
        if (quoteMatch != null) {
            titlePart = quoteMatch.groupValues[1].trim()
        }

        // 4. Clean edition tags from title (while preserving e.g. （全集） if part of book title)
        val cleanedTitle = titlePart
            .replace(TRAILING_EDITION_TAGS, "")
            .trim()
            .ifBlank { stem }

        return ParsedBookMeta(
            title = cleanedTitle,
            author = authorPart,
        )
    }

    private fun cleanAuthor(raw: String): String {
        return raw
            .replace(TRAILING_EDITION_TAGS, "")
            .replace(Regex("""[\(（\[【][^\)）\]】]*[\)）\]】]$"""), "")
            .trim()
    }

    /**
     * Normalized fuzzy title key for matching across Android Legado & iOS filenames
     * (e.g. "暗恋·橘生淮南（全集）" and "暗恋·橘生淮南" or "这只妖怪不太冷 - 金色茉莉花" all normalize cleanly).
     */
    fun normalizedTitleKey(title: String): String {
        val parsed = parseFromFileName(title).title
        return parsed
            .replace(Regex("""[\(（\[【][^\)）\]】]*[\)）\]】]"""), "")
            .replace(Regex("""[《》<>·•\s\-—–_.,，。:：!！?？'"]+"""), "")
            .lowercase()
    }
}
