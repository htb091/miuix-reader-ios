package io.miuixreader.engine.epub

import io.miuixreader.engine.sync.MiniZipReader
import io.miuixreader.model.BookChapter

data class EpubQuickMeta(
    val title: String?,
    val author: String?,
    val coverBytes: ByteArray?,
)

data class EpubParsedBook(
    val title: String?,
    val author: String?,
    val fullText: String,
    val chapters: List<BookChapter>,
    val coverBytes: ByteArray?,
)

private data class OpfManifestItem(
    val id: String,
    val href: String,
    val mediaType: String,
    val properties: String,
)

private data class ParsedOpf(
    val opfDir: String,
    val title: String?,
    val author: String?,
    val manifestById: Map<String, OpfManifestItem>,
    val spineIdRefs: List<String>,
    val spineTocId: String?,
    val coverMetaId: String?,
)

/**
 * Pure-Kotlin EPUB 2 & EPUB 3 parser powered by [MiniZipReader]:
 * - Parses `META-INF/container.xml` -> `.opf` metadata, cover image, manifest & spine.
 * - Supports both EPUB 2 `toc.ncx` and EPUB 3 `nav.xhtml` table of contents.
 * - Converts XHTML chapter documents to clean structured paragraphs & feeds directly
 *   into Miuix Reader's 60fps Parallax/Cover/Slide/Fade pagination engine & WebDAV sync.
 */
object EpubParser {

    fun extractMetadataAndCover(epubBytes: ByteArray): EpubQuickMeta? {
        val opf = locateAndParseOpf(epubBytes) ?: return null
        val coverPath = findCoverPath(opf)
        val coverBytes = coverPath?.let { MiniZipReader.extractSinglePath(epubBytes, it) }
        return EpubQuickMeta(
            title = opf.title,
            author = opf.author,
            coverBytes = coverBytes,
        )
    }

    fun parseEpub(epubBytes: ByteArray): EpubParsedBook? {
        val opf = locateAndParseOpf(epubBytes) ?: return null

        // Resolve ordered spine XHTML paths
        val spinePaths = opf.spineIdRefs.mapNotNull { idRef ->
            opf.manifestById[idRef]?.let { item ->
                resolveRelativePath(opf.opfDir, decodePercentPath(item.href))
            }
        }
        if (spinePaths.isEmpty()) return null

        // Identify NCX (EPUB 2) and NAV (EPUB 3) paths + optional cover image
        val ncxPath = findNcxPath(opf)
        val navPath = findNavPath(opf)
        val coverPath = findCoverPath(opf)

        val wantedPaths = LinkedHashSet<String>(spinePaths.size + 3)
        wantedPaths.addAll(spinePaths)
        if (ncxPath != null) wantedPaths.add(ncxPath)
        if (navPath != null) wantedPaths.add(navPath)
        if (coverPath != null) wantedPaths.add(coverPath)

        // Single Central Directory scan extracts all spine XHTML + TOC + cover!
        val extracted = MiniZipReader.extractByExactPaths(epubBytes, wantedPaths)

        // Build href -> chapter title lookup from EPUB 3 NAV and EPUB 2 NCX
        val tocTitleByPath = HashMap<String, String>()
        if (ncxPath != null) {
            val ncxDir = parentDir(ncxPath)
            extracted[ncxPath]?.decodeToString()?.let { ncxXml ->
                parseNcxTitles(ncxXml, ncxDir, tocTitleByPath)
            }
        }
        if (navPath != null) {
            val navDir = parentDir(navPath)
            extracted[navPath]?.decodeToString()?.let { navHtml ->
                parseNavTitles(navHtml, navDir, tocTitleByPath)
            }
        }

        val fullBuilder = StringBuilder(256 * 1024)
        val chapters = mutableListOf<BookChapter>()

        for (spinePath in spinePaths) {
            val rawBytes = extracted[spinePath] ?: continue
            val html = rawBytes.decodeToString()
            val converted = htmlToReadableText(html)
            val normKey = spinePath.lowercase()
            val chapterTitle = tocTitleByPath[normKey]
                ?.takeIf { it.isNotBlank() }
                ?: converted.headingTitle?.takeIf { it.isNotBlank() }
                ?: if (chapters.isEmpty()) "封面" else "第 ${chapters.size + 1} 章"
            // Preserve image-only spine entries (e.g., cover.xhtml) so EPUB chapter indices stay 1:1 with Android Legado!
            val bodyText = converted.bodyText.ifBlank {
                if (chapters.isEmpty() || tocTitleByPath[normKey] != null) chapterTitle else ""
            }
            if (bodyText.isBlank()) continue

            if (fullBuilder.isNotEmpty()) {
                fullBuilder.append("\n\n")
            }
            val startOffset = fullBuilder.length
            // Ensure chapter begins cleanly with its title if not already duplicated on line 1
            val firstLine = bodyText.lineSequence().firstOrNull()?.trim().orEmpty()
            if (firstLine.isNotEmpty() &&
                !firstLine.equals(chapterTitle, ignoreCase = true) &&
                !firstLine.startsWith(chapterTitle)
            ) {
                fullBuilder.append(chapterTitle).append("\n\n")
            }
            fullBuilder.append(bodyText)
            val endOffset = fullBuilder.length

            chapters.add(
                BookChapter(
                    index = chapters.size,
                    title = chapterTitle,
                    startOffset = startOffset,
                    endOffset = endOffset,
                ),
            )
        }

        if (chapters.isEmpty()) {
            return null
        }

        return EpubParsedBook(
            title = opf.title,
            author = opf.author,
            fullText = fullBuilder.toString(),
            chapters = chapters,
            coverBytes = coverPath?.let { extracted[it] },
        )
    }

    private fun locateAndParseOpf(epubBytes: ByteArray): ParsedOpf? {
        val containerBytes = MiniZipReader.extractSinglePath(epubBytes, "META-INF/container.xml")
        var opfPath = containerBytes?.decodeToString()?.let { xml ->
            Regex("""full-path\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                .find(xml)?.groupValues?.getOrNull(1)
        }
        if (opfPath.isNullOrBlank()) {
            opfPath = MiniZipReader.listEntryNames(epubBytes)
                .firstOrNull { it.endsWith(".opf", ignoreCase = true) }
        }
        if (opfPath.isNullOrBlank()) return null

        val opfBytes = MiniZipReader.extractSinglePath(epubBytes, opfPath) ?: return null
        val opfXml = opfBytes.decodeToString()
        val opfDir = parentDir(opfPath)

        val title = Regex("""<(?:[a-zA-Z0-9_-]+:)?title[^>]*>(.*?)</(?:[a-zA-Z0-9_-]+:)?title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(opfXml)?.groupValues?.getOrNull(1)?.let { decodeEntities(stripTags(it)).trim() }
            ?.takeIf { it.isNotBlank() }

        val author = Regex("""<(?:[a-zA-Z0-9_-]+:)?creator[^>]*>(.*?)</(?:[a-zA-Z0-9_-]+:)?creator>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(opfXml)?.groupValues?.getOrNull(1)?.let { decodeEntities(stripTags(it)).trim() }
            ?.takeIf { it.isNotBlank() }

        var coverMetaId: String? = null
        val metaRegex = Regex("""<meta\b([^>]*)/?>""", RegexOption.IGNORE_CASE)
        for (m in metaRegex.findAll(opfXml)) {
            val attrs = m.groupValues[1]
            val name = extractAttr(attrs, "name")
            if (name.equals("cover", ignoreCase = true)) {
                coverMetaId = extractAttr(attrs, "content")
                if (!coverMetaId.isNullOrBlank()) break
            }
        }

        val manifestById = LinkedHashMap<String, OpfManifestItem>()
        val itemRegex = Regex("""<item\b([^>]*)/?>""", RegexOption.IGNORE_CASE)
        for (m in itemRegex.findAll(opfXml)) {
            val attrs = m.groupValues[1]
            val id = extractAttr(attrs, "id") ?: continue
            val href = extractAttr(attrs, "href") ?: continue
            val mediaType = extractAttr(attrs, "media-type").orEmpty()
            val props = extractAttr(attrs, "properties").orEmpty()
            manifestById[id] = OpfManifestItem(
                id = id,
                href = href,
                mediaType = mediaType,
                properties = props,
            )
        }

        val spineTagAttrs = Regex("""<spine\b([^>]*)>""", RegexOption.IGNORE_CASE)
            .find(opfXml)?.groupValues?.getOrNull(1).orEmpty()
        val spineTocId = extractAttr(spineTagAttrs, "toc")

        val spineSection = Regex("""<spine\b[^>]*>(.*?)</spine>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(opfXml)?.groupValues?.getOrNull(1).orEmpty()

        val spineIdRefs = mutableListOf<String>()
        val itemRefRegex = Regex("""<itemref\b([^>]*)/?>""", RegexOption.IGNORE_CASE)
        for (m in itemRefRegex.findAll(spineSection)) {
            val attrs = m.groupValues[1]
            val linear = extractAttr(attrs, "linear")
            if (linear.equals("no", ignoreCase = true)) continue
            val idref = extractAttr(attrs, "idref") ?: continue
            spineIdRefs.add(idref)
        }

        return ParsedOpf(
            opfDir = opfDir,
            title = title,
            author = author,
            manifestById = manifestById,
            spineIdRefs = spineIdRefs,
            spineTocId = spineTocId,
            coverMetaId = coverMetaId,
        )
    }

    private fun findCoverPath(opf: ParsedOpf): String? {
        val coverItem = opf.coverMetaId?.let { opf.manifestById[it] }
            ?: opf.manifestById.values.firstOrNull { item ->
                item.properties.split(' ').any { it.equals("cover-image", ignoreCase = true) }
            }
            ?: opf.manifestById.values.firstOrNull { item ->
                item.mediaType.startsWith("image/", ignoreCase = true) &&
                    (item.id.contains("cover", ignoreCase = true) || item.href.contains("cover", ignoreCase = true))
            }
        return coverItem?.let { resolveRelativePath(opf.opfDir, decodePercentPath(it.href)) }
    }

    private fun findNcxPath(opf: ParsedOpf): String? {
        val ncxItem = opf.spineTocId?.let { opf.manifestById[it] }
            ?: opf.manifestById.values.firstOrNull {
                it.mediaType.equals("application/x-dtbncx+xml", ignoreCase = true) ||
                    it.href.endsWith(".ncx", ignoreCase = true)
            }
        return ncxItem?.let { resolveRelativePath(opf.opfDir, decodePercentPath(it.href)) }
    }

    private fun findNavPath(opf: ParsedOpf): String? {
        val navItem = opf.manifestById.values.firstOrNull { item ->
            item.properties.split(' ').any { it.equals("nav", ignoreCase = true) }
        }
        return navItem?.let { resolveRelativePath(opf.opfDir, decodePercentPath(it.href)) }
    }

    private fun parseNcxTitles(ncxXml: String, ncxDir: String, out: MutableMap<String, String>) {
        val navPointRegex = Regex(
            """<navLabel[^>]*>.*?<text[^>]*>(.*?)</text>.*?</navLabel>\s*<content\b([^>]*)/?>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
        )
        for (m in navPointRegex.findAll(ncxXml)) {
            val label = decodeEntities(stripTags(m.groupValues[1])).replace(Regex("""\s+"""), " ").trim()
            val src = extractAttr(m.groupValues[2], "src") ?: continue
            val cleanSrc = decodePercentPath(src.substringBefore('#'))
            if (label.isBlank() || cleanSrc.isBlank()) continue
            val fullPath = resolveRelativePath(ncxDir, cleanSrc).lowercase()
            if (fullPath !in out) {
                out[fullPath] = label
            }
        }
    }

    private fun parseNavTitles(navHtml: String, navDir: String, out: MutableMap<String, String>) {
        val tocNavBody = Regex(
            """<nav\b[^>]*epub:type\s*=\s*["'][^"']*toc[^"']*["'][^>]*>(.*?)</nav>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
        ).find(navHtml)?.groupValues?.getOrNull(1) ?: navHtml

        val linkRegex = Regex(
            """<a\b([^>]*)>(.*?)</a>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
        )
        for (m in linkRegex.findAll(tocNavBody)) {
            val href = extractAttr(m.groupValues[1], "href") ?: continue
            val label = decodeEntities(stripTags(m.groupValues[2])).replace(Regex("""\s+"""), " ").trim()
            val cleanHref = decodePercentPath(href.substringBefore('#'))
            if (label.isBlank() || cleanHref.isBlank()) continue
            val fullPath = resolveRelativePath(navDir, cleanHref).lowercase()
            if (fullPath !in out) {
                out[fullPath] = label
            }
        }
    }

    private data class ConvertedHtml(
        val headingTitle: String?,
        val bodyText: String,
    )

    private val HEAD_REGEX = Regex("""<head\b[^>]*>.*?</head>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val STYLE_REGEX = Regex("""<style\b[^>]*>.*?</style>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val SCRIPT_REGEX = Regex("""<script\b[^>]*>.*?</script>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val SVG_REGEX = Regex("""<svg\b[^>]*>.*?</svg>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val COMMENT_REGEX = Regex("""<!--.*?-->""", RegexOption.DOT_MATCHES_ALL)
    private val HEADING_EXTRACT_REGEX = Regex("""<h[1-3]\b[^>]*>(.*?)</h[1-3]>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val BLOCK_BREAK_REGEX = Regex(
        """<(?:br|hr)\b[^>]*/?>|</(?:p|div|h[1-6]|li|blockquote|tr|section|article)>""",
        RegexOption.IGNORE_CASE,
    )
    private val ANY_TAG_REGEX = Regex("""<[^>]+>""")

    private fun htmlToReadableText(rawHtml: String): ConvertedHtml {
        val headingTitle = HEADING_EXTRACT_REGEX.find(rawHtml)?.groupValues?.getOrNull(1)
            ?.let { decodeEntities(stripTags(it)).replace(Regex("""\s+"""), " ").trim() }
            ?.takeIf { it.length in 1..60 }

        var cleaned = rawHtml
            .replace(COMMENT_REGEX, "")
            .replace(HEAD_REGEX, "")
            .replace(STYLE_REGEX, "")
            .replace(SCRIPT_REGEX, "")
            .replace(SVG_REGEX, "")
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .replace(BLOCK_BREAK_REGEX, "\n")
            .replace(ANY_TAG_REGEX, "")

        cleaned = decodeEntities(cleaned)

        val paragraphs = cleaned.lineSequence()
            .map { line ->
                line.replace('\u00A0', ' ')
                    .replace('\u3000', ' ')
                    .trim()
            }
            .filter { it.isNotEmpty() }
            .toList()

        return ConvertedHtml(
            headingTitle = headingTitle,
            bodyText = paragraphs.joinToString("\n"),
        )
    }

    private fun stripTags(input: String): String = input.replace(ANY_TAG_REGEX, "")

    private fun extractAttr(attrs: String, name: String): String? {
        val regex = Regex("""\b$name\s*=\s*(?:"([^"]*)"|'([^']*)')""", RegexOption.IGNORE_CASE)
        val match = regex.find(attrs) ?: return null
        return match.groupValues[1].ifEmpty { match.groupValues[2] }
    }

    private fun parentDir(path: String): String {
        val normalized = path.replace('\\', '/').trimStart('/')
        val slash = normalized.lastIndexOf('/')
        return if (slash >= 0) normalized.substring(0, slash + 1) else ""
    }

    private fun resolveRelativePath(baseDir: String, relativeHref: String): String {
        val combined = if (relativeHref.startsWith("/")) {
            relativeHref.trimStart('/')
        } else {
            baseDir + relativeHref
        }
        val stack = ArrayDeque<String>()
        for (part in combined.replace('\\', '/').split('/')) {
            when (part) {
                "", "." -> Unit
                ".." -> if (stack.isNotEmpty()) stack.removeLast()
                else -> stack.addLast(part)
            }
        }
        return stack.joinToString("/")
    }

    private fun decodePercentPath(input: String): String {
        if ('%' !in input) return input
        val out = ArrayList<Byte>(input.length)
        var i = 0
        while (i < input.length) {
            if (input[i] == '%' && i + 2 < input.length) {
                val hi = input[i + 1].digitToIntOrNull(16)
                val lo = input[i + 2].digitToIntOrNull(16)
                if (hi != null && lo != null) {
                    out.add(((hi shl 4) or lo).toByte())
                    i += 3
                    continue
                }
            }
            val b = input[i].toString().encodeToByteArray()
            for (byte in b) out.add(byte)
            i++
        }
        return out.toByteArray().decodeToString()
    }

    private val NUMERIC_ENTITY_REGEX = Regex("""&#(x?[0-9a-fA-F]+);""")

    private fun decodeEntities(text: String): String {
        if ('&' !in text) return text
        val named = text
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&#39;", "'")
            .replace("&mdash;", "—")
            .replace("&ndash;", "–")
            .replace("&hellip;", "…")
            .replace("&ldquo;", "“")
            .replace("&rdquo;", "”")
            .replace("&lsquo;", "‘")
            .replace("&rsquo;", "’")
            .replace("&middot;", "·")
            .replace("&copy;", "©")
        return NUMERIC_ENTITY_REGEX.replace(named) { m ->
            val raw = m.groupValues[1]
            val cp = if (raw.startsWith("x", ignoreCase = true)) {
                raw.substring(1).toIntOrNull(16)
            } else {
                raw.toIntOrNull(10)
            }
            if (cp != null && cp in 1..0xFFFF) cp.toChar().toString() else ""
        }
    }
}
