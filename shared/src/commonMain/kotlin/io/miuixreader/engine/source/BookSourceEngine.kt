package io.miuixreader.engine.source

import io.miuixreader.engine.sync.ChapterTitleMatcher
import io.miuixreader.model.BookChapter
import io.miuixreader.model.LegadoBookSource
import io.miuixreader.model.LocalBook
import io.miuixreader.model.OnlineChapter
import io.miuixreader.model.OnlineSearchBook
import io.miuixreader.platform.HttpTextResponse
import io.miuixreader.platform.PlatformBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.coroutines.resume

/**
 * Core Legado 3.0 Online BookSource Engine (S1):
 * - Imports & persists `bookSource.json` cleanly in `Documents/miuix_data/bookSources.json`.
 * - Bounded-concurrency multi-source search with streaming results.
 * - Fetches book info, chapter TOC (with multi-page `nextTocUrl`), and chapter body
 *   (with multi-page `nextContentUrl`, `replaceRegex`, and local disk chapter cache!).
 */
object BookSourceEngine {

    private const val SOURCES_FILE = "bookSources.json"

    private val sourceJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    private suspend fun fetch(req: AnalyzedHttpRequest, timeoutSec: Double = 14.0): HttpTextResponse =
        suspendCancellableCoroutine { cont ->
            PlatformBridge.httpRequest(
                method = req.method,
                urlString = req.url,
                headers = req.headers,
                body = req.body,
                charsetHint = req.charset,
                timeoutSeconds = timeoutSec,
                onResult = { resp ->
                    if (cont.isActive) cont.resume(resp)
                },
            )
        }

    fun loadSavedSources(): List<LegadoBookSource> {
        val raw = PlatformBridge.readAppDataFile(SOURCES_FILE) ?: return emptyList()
        return parseBookSourcesJson(raw)
    }

    fun saveSources(sources: List<LegadoBookSource>) {
        runCatching {
            PlatformBridge.saveAppDataFile(SOURCES_FILE, sourceJson.encodeToString(sources))
        }
    }

    fun parseBookSourcesJson(rawJson: String): List<LegadoBookSource> {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) return emptyList()
        if (trimmed.startsWith("[")) {
            return runCatching { sourceJson.decodeFromString<List<LegadoBookSource>>(trimmed) }
                .getOrDefault(emptyList())
                .filter { it.bookSourceUrl.isNotBlank() && it.bookSourceName.isNotBlank() }
        }
        if (trimmed.startsWith("{")) {
            val single = runCatching { sourceJson.decodeFromString<LegadoBookSource>(trimmed) }.getOrNull()
            return if (single != null && single.bookSourceUrl.isNotBlank()) listOf(single) else emptyList()
        }
        return emptyList()
    }

    fun mergeSources(
        existing: List<LegadoBookSource>,
        incoming: List<LegadoBookSource>,
    ): List<LegadoBookSource> {
        val map = LinkedHashMap<String, LegadoBookSource>(existing.size + incoming.size)
        for (s in existing) map[s.bookSourceUrl] = s
        for (s in incoming) map[s.bookSourceUrl] = s
        return map.values.toList()
    }

    private fun normalizeSourceUrlKey(url: String?): String {
        val trimmed = url?.trim().orEmpty()
        if (trimmed.isEmpty()) return ""
        return trimmed
            .substringBefore('#')
            .removePrefix("https://")
            .removePrefix("http://")
            .trimEnd('/')
            .lowercase()
    }

    private fun extractRootHost(url: String?): String {
        val norm = normalizeSourceUrlKey(url)
        if (norm.isEmpty()) return ""
        val host = norm.substringBefore('/').substringBefore(':')
        return host.removePrefix("www.").removePrefix("m.")
    }

    /**
     * Resolves an Android backup book's original `origin` / `originName` to the exact imported
     * `LegadoBookSource` (tolerant of http/https, trailing slash, fragment tags, or www/m subdomain).
     */
    fun findMatchingSource(
        sources: List<LegadoBookSource>,
        originUrl: String?,
        originName: String? = null,
    ): LegadoBookSource? {
        if (sources.isEmpty()) return null
        val rawUrl = originUrl?.trim().orEmpty()
        if (rawUrl.isNotEmpty()) {
            // 1. Exact URL match
            sources.firstOrNull { it.bookSourceUrl == rawUrl }?.let { return it }
            // 2. Normalized scheme/slash-insensitive URL match
            val targetNorm = normalizeSourceUrlKey(rawUrl)
            if (targetNorm.isNotEmpty()) {
                sources.firstOrNull { normalizeSourceUrlKey(it.bookSourceUrl) == targetNorm }?.let { return it }
            }
            // 3. Root host match
            val targetHost = extractRootHost(rawUrl)
            if (targetHost.isNotEmpty()) {
                sources.firstOrNull { extractRootHost(it.bookSourceUrl) == targetHost }?.let { return it }
            }
        }
        // 4. Exact originName match fallback
        val cleanName = originName?.trim().orEmpty()
        if (cleanName.isNotEmpty()) {
            sources.firstOrNull { it.bookSourceName.equals(cleanName, ignoreCase = true) }?.let { return it }
        }
        return null
    }

    /**
     * Polite background preloader for the most recent online shelf book: warms TOC + current & next
     * chapter on disk with 350ms spacing so shared Wi-Fi IPs never trigger site rate limits!
     */
    suspend fun preloadSurroundingOnlineChapters(
        source: LegadoBookSource,
        book: LocalBook,
    ) {
        val bookUrl = book.onlineBookUrl?.takeIf { it.isNotBlank() } ?: return
        val cacheKey = cacheKeyFor(book.originSourceUrl ?: source.bookSourceUrl, bookUrl)
        val toc = loadCachedToc(cacheKey)?.takeIf { it.isNotEmpty() }
            ?: fetchToc(
                source = source,
                bookUrl = bookUrl,
                knownTocUrl = book.onlineTocUrl,
                cacheKey = cacheKey,
            ).getOrNull().orEmpty()
        if (toc.isEmpty()) return

        val mapped = toc.map { BookChapter(it.index, it.title, 0, 0) }
        val targetIdx = ChapterTitleMatcher.resolveChapterIndex(
            chapters = mapped,
            fallbackIndex = book.durChapterIndex,
            targetTitle = book.durChapterTitle,
        )
        val indices = listOf(targetIdx, targetIdx + 1)
            .filter { it in toc.indices }
            .distinct()

        for (idx in indices) {
            if (loadCachedChapterText(cacheKey, idx) != null) continue
            runCatching { fetchChapterContent(source, toc[idx], cacheKey) }
            delay(350L)
        }
    }

    suspend fun importFromUrl(url: String): Result<List<LegadoBookSource>> {
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("http://", ignoreCase = true) && !cleanUrl.startsWith("https://", ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("请输入有效的 http:// 或 https:// 书源链接"))
        }
        val resp = fetch(AnalyzedHttpRequest(url = cleanUrl), timeoutSec = 20.0)
        if (resp.errorMessage != null) {
            return Result.failure(IllegalStateException("拉取失败：${resp.errorMessage}"))
        }
        if (resp.statusCode !in 200..299) {
            return Result.failure(IllegalStateException("拉取失败 (HTTP ${resp.statusCode})"))
        }
        val parsed = parseBookSourcesJson(resp.bodyText)
        return if (parsed.isEmpty()) {
            Result.failure(IllegalStateException("未在链接内容中解析到有效 Legado 书源 JSON"))
        } else {
            Result.success(parsed)
        }
    }

    /**
     * Searches enabled text sources concurrently (ordered by Legado `customOrder`, bounded to 6 simultaneous connections).
     */
    suspend fun searchAllSources(
        sources: List<LegadoBookSource>,
        keyword: String,
        onBatchResult: (List<OnlineSearchBook>) -> Unit,
        onProgress: (completed: Int, total: Int) -> Unit = { _, _ -> },
    ): List<OnlineSearchBook> = coroutineScope {
        val query = keyword.trim()
        if (query.isEmpty()) return@coroutineScope emptyList()

        // Follow Android Legado order: enabled text sources sorted by customOrder ascending
        val searchable = sources.filter {
            it.enabled && it.isTextSource && !it.searchUrl.isNullOrBlank()
        }.sortedBy { it.customOrder }.take(55)
        val total = searchable.size
        var completedCount = 0

        val semaphore = Semaphore(6)
        val jobs = searchable.map { source ->
            async(Dispatchers.Default) {
                semaphore.withPermit {
                    val found = searchSingleSource(source, query)
                    withContext(Dispatchers.Main) {
                        completedCount++
                        onProgress(completedCount, total)
                        if (found.isNotEmpty()) {
                            onBatchResult(found)
                        }
                    }
                    found
                }
            }
        }
        jobs.awaitAll().flatten()
    }

    suspend fun testSourceSearch(
        source: LegadoBookSource,
        keyword: String = "我的",
    ): Result<Int> = runCatching {
        val hits = searchSingleSource(source, keyword)
        hits.size
    }

    suspend fun searchSingleSource(
        source: LegadoBookSource,
        keyword: String,
        page: Int = 1,
    ): List<OnlineSearchBook> = withContext(Dispatchers.Default) {
        val searchUrlRule = source.searchUrl ?: return@withContext emptyList()
        val ruleSearch = source.ruleSearch ?: return@withContext emptyList()
        val req = AnalyzeUrl.buildRequest(
            ruleUrl = searchUrlRule,
            baseUrl = source.bookSourceUrl,
            sourceHeaderJson = source.header,
            key = keyword,
            page = page,
            sourceUrl = source.bookSourceUrl,
        ) ?: return@withContext emptyList()

        val resp = fetch(req, timeoutSec = 10.0)
        if (resp.statusCode !in 200..299 || resp.bodyText.isBlank()) return@withContext emptyList()

        val base = resp.finalUrl.ifBlank { req.url }
        val root = AnalyzeRule.parseRoot(resp.bodyText)
        val items = AnalyzeRule.getElements(root, ruleSearch.bookList, base, source.bookSourceUrl)

        val out = mutableListOf<OnlineSearchBook>()
        for (item in items.take(25)) {
            val name = AnalyzeRule.getString(item, ruleSearch.name, base, sourceUrl = source.bookSourceUrl)
            if (name.isBlank()) continue
            val bookUrl = AnalyzeRule.getString(item, ruleSearch.bookUrl, base, isUrl = true, sourceUrl = source.bookSourceUrl)
                .ifBlank { base }
            val author = AnalyzeRule.getString(item, ruleSearch.author, base, sourceUrl = source.bookSourceUrl)
            val kind = AnalyzeRule.getString(item, ruleSearch.kind, base, sourceUrl = source.bookSourceUrl)
            val lastChapter = AnalyzeRule.getString(item, ruleSearch.lastChapter, base, sourceUrl = source.bookSourceUrl)
            val intro = AnalyzeRule.getString(item, ruleSearch.intro, base, preserveLineBreaks = true, sourceUrl = source.bookSourceUrl)
            val cover = AnalyzeRule.getString(item, ruleSearch.coverUrl, base, isUrl = true, sourceUrl = source.bookSourceUrl)
                .takeIf { it.isNotBlank() }

            out.add(
                OnlineSearchBook(
                    sourceUrl = source.bookSourceUrl,
                    sourceName = source.bookSourceName,
                    bookUrl = bookUrl,
                    name = name,
                    author = author,
                    kind = kind,
                    lastChapter = lastChapter,
                    intro = intro,
                    coverUrl = cover,
                ),
            )
        }
        out
    }

    suspend fun fetchBookInfo(
        source: LegadoBookSource,
        book: OnlineSearchBook,
    ): Result<OnlineSearchBook> = withContext(Dispatchers.Default) {
        val req = AnalyzeUrl.buildRequest(
            ruleUrl = book.bookUrl,
            baseUrl = source.bookSourceUrl,
            sourceHeaderJson = source.header,
            sourceUrl = source.bookSourceUrl,
        ) ?: return@withContext Result.success(book)

        val resp = fetch(req, timeoutSec = 12.0)
        if (resp.errorMessage != null) return@withContext Result.failure(IllegalStateException(resp.errorMessage))
        if (resp.statusCode !in 200..299 || resp.bodyText.isBlank()) {
            return@withContext Result.failure(IllegalStateException("获取详情失败 (HTTP ${resp.statusCode})"))
        }
        val base = resp.finalUrl.ifBlank { req.url }
        val infoRule = source.ruleBookInfo ?: return@withContext Result.success(book.copy(tocUrl = base))
        var root = AnalyzeRule.parseRoot(resp.bodyText)
        if (!infoRule.init.isNullOrBlank()) {
            val initOut = AnalyzeRule.getString(root, infoRule.init, base, sourceUrl = source.bookSourceUrl)
            if (initOut.isNotBlank()) root = AnalyzeRule.parseRoot(initOut)
        }

        val name = AnalyzeRule.getString(root, infoRule.name, base, sourceUrl = source.bookSourceUrl).ifBlank { book.name }
        val author = AnalyzeRule.getString(root, infoRule.author, base, sourceUrl = source.bookSourceUrl).ifBlank { book.author }
        val intro = AnalyzeRule.getString(root, infoRule.intro, base, preserveLineBreaks = true, sourceUrl = source.bookSourceUrl)
            .ifBlank { book.intro }
        val kind = AnalyzeRule.getString(root, infoRule.kind, base, sourceUrl = source.bookSourceUrl).ifBlank { book.kind }
        val lastChapter = AnalyzeRule.getString(root, infoRule.lastChapter, base, sourceUrl = source.bookSourceUrl).ifBlank { book.lastChapter }
        val coverUrl = AnalyzeRule.getString(root, infoRule.coverUrl, base, isUrl = true, sourceUrl = source.bookSourceUrl)
            .takeIf { it.isNotBlank() } ?: book.coverUrl
        val tocUrl = AnalyzeRule.getString(root, infoRule.tocUrl, base, isUrl = true, sourceUrl = source.bookSourceUrl)
            .takeIf { it.isNotBlank() } ?: base

        Result.success(
            book.copy(
                name = name,
                author = author,
                intro = intro,
                kind = kind,
                lastChapter = lastChapter,
                coverUrl = coverUrl,
                tocUrl = tocUrl,
            ),
        )
    }

    suspend fun fetchToc(
        source: LegadoBookSource,
        bookUrl: String,
        knownTocUrl: String? = null,
        cacheKey: String? = null,
    ): Result<List<OnlineChapter>> = withContext(Dispatchers.Default) {
        val tocRule = source.ruleToc
            ?: return@withContext Result.failure(IllegalStateException("该书源未配置目录规则"))

        // Resolve tocUrl via ruleBookInfo if not known yet
        var currentTocUrl = knownTocUrl?.takeIf { it.isNotBlank() } ?: bookUrl
        var preFetchedBody: HttpTextResponse? = null

        if (knownTocUrl.isNullOrBlank() && !source.ruleBookInfo?.tocUrl.isNullOrBlank()) {
            val infoReq = AnalyzeUrl.buildRequest(bookUrl, source.bookSourceUrl, source.header, sourceUrl = source.bookSourceUrl)
            if (infoReq != null) {
                val infoResp = fetch(infoReq, timeoutSec = 12.0)
                if (infoResp.statusCode in 200..299 && infoResp.bodyText.isNotBlank()) {
                    val base = infoResp.finalUrl.ifBlank { infoReq.url }
                    val root = AnalyzeRule.parseRoot(infoResp.bodyText)
                    val resolvedToc = AnalyzeRule.getString(root, source.ruleBookInfo?.tocUrl, base, isUrl = true, sourceUrl = source.bookSourceUrl)
                    if (resolvedToc.isNotBlank() && resolvedToc != base) {
                        currentTocUrl = resolvedToc
                    } else {
                        currentTocUrl = base
                        preFetchedBody = infoResp
                    }
                }
            }
        }

        val rawListRule = tocRule.chapterList?.trim().orEmpty()
        val reverseList = rawListRule.startsWith("-")
        val cleanListRule = when {
            reverseList -> rawListRule.substring(1).trim()
            rawListRule.startsWith("+") -> rawListRule.substring(1).trim()
            else -> rawListRule
        }

        val rawChapters = mutableListOf<Pair<String, String>>()
        val visitedPages = HashSet<String>()
        var pageCount = 0

        while (currentTocUrl.isNotBlank() && pageCount < 80) {
            if (!visitedPages.add(currentTocUrl)) break
            pageCount++
            val resp = if (pageCount == 1 && preFetchedBody != null) {
                preFetchedBody
            } else {
                val req = AnalyzeUrl.buildRequest(currentTocUrl, source.bookSourceUrl, source.header, sourceUrl = source.bookSourceUrl)
                    ?: break
                fetch(req, timeoutSec = 14.0)
            }
            if (resp.statusCode !in 200..299 || resp.bodyText.isBlank()) {
                if (rawChapters.isEmpty()) {
                    return@withContext Result.failure(IllegalStateException(resp.errorMessage ?: "拉取目录失败 (HTTP ${resp.statusCode})"))
                }
                break
            }
            val base = resp.finalUrl.ifBlank { currentTocUrl }
            val root = AnalyzeRule.parseRoot(resp.bodyText)
            val elements = AnalyzeRule.getElements(root, cleanListRule, base, source.bookSourceUrl)

            for (el in elements) {
                val chTitle = AnalyzeRule.getString(el, tocRule.chapterName, base, sourceUrl = source.bookSourceUrl)
                val chUrl = AnalyzeRule.getString(el, tocRule.chapterUrl, base, isUrl = true, sourceUrl = source.bookSourceUrl)
                if (chTitle.isBlank() || chUrl.isBlank()) continue
                rawChapters.add(chTitle to chUrl)
            }

            val nextUrl = tocRule.nextTocUrl?.takeIf { it.isNotBlank() }?.let { nextRule ->
                AnalyzeRule.getString(root, nextRule, base, isUrl = true, sourceUrl = source.bookSourceUrl)
            }.orEmpty()
            if (nextUrl.isBlank() || nextUrl == currentTocUrl || nextUrl == base || nextUrl in visitedPages) {
                break
            }
            currentTocUrl = nextUrl
        }

        if (rawChapters.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("未能从该书源解析到目录章节，可检查书源有效性或换源重试"))
        }

        // Exact Android Legado `BookChapterList.kt` dedupe & ordering:
        // Reverse -> dedupe by chapter URL (keeps LAST occurrence, automatically stripping top "最新12章" duplicates!) -> Reverse back!
        val orderedPairs = if (!reverseList) rawChapters.asReversed() else rawChapters
        val dedupedByUrl = LinkedHashMap<String, Pair<String, String>>(orderedPairs.size)
        for (pair in orderedPairs) {
            if (pair.second !in dedupedByUrl) {
                dedupedByUrl[pair.second] = pair
            }
        }
        val finalPairs = dedupedByUrl.values.toList().asReversed()
        val allChapters = finalPairs.mapIndexed { index, (title, url) ->
            OnlineChapter(
                index = index,
                title = title,
                url = url,
            )
        }

        if (cacheKey != null) {
            runCatching {
                PlatformBridge.saveAppDataFile("cache/$cacheKey/toc.json", sourceJson.encodeToString(allChapters))
            }
        }
        Result.success(allChapters)
    }

    fun loadCachedToc(cacheKey: String): List<OnlineChapter>? {
        val raw = PlatformBridge.readAppDataFile("cache/$cacheKey/toc.json") ?: return null
        return runCatching { sourceJson.decodeFromString<List<OnlineChapter>>(raw) }
            .getOrNull()?.takeIf { it.isNotEmpty() }
    }

    fun loadCachedChapterText(cacheKey: String, chapterIndex: Int): String? =
        PlatformBridge.readAppDataFile("cache/$cacheKey/ch_$chapterIndex.txt")
            ?.takeIf { it.isNotBlank() }
            ?.let { cleanChapterHtmlToText(it) }
            ?.takeIf { it.isNotBlank() }

    fun deleteCachedChapterText(cacheKey: String, chapterIndex: Int) {
        PlatformBridge.deleteAppDataFile("cache/$cacheKey/ch_$chapterIndex.txt")
    }

    fun deleteCachedToc(cacheKey: String) {
        PlatformBridge.deleteAppDataFile("cache/$cacheKey/toc.json")
    }

    /**
     * Sanitizes raw chapter output from `@html`, `@textNodes`, or JS sources (aligned with Legado's
     * `HtmlFormatter` + `ContentProcessor`): strips `<br></br>`, `<script>`, malformed URL tags like
     * `<http://... 39="">`, scraped site UI boilerplate, and decodes all HTML entities cleanly.
     */
    fun cleanChapterHtmlToText(raw: String): String {
        if (raw.isBlank()) return ""
        var text = raw
            .replace("\r\n", "\n")
            .replace('\r', '\n')

        // 1. Strip script / style / select / comment / noscript blocks completely
        text = text
            .replace(Regex("""<!--.*?-->""", RegexOption.DOT_MATCHES_ALL), "")
            .replace(Regex("""<script\b[^>]*>.*?</script>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("""<style\b[^>]*>.*?</style>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("""<noscript\b[^>]*>.*?</noscript>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("""<select\b[^>]*>.*?</select>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")

        // 2. Convert line-break & block tags (`<br>`, `</br>`, `<br/>`, `<p>`, `</div>`, etc.) to newlines
        text = text.replace(
            Regex("""</?\s*(?:br|hr)\b[^>]*/?>|</?(?:p|div|h[1-6]|li|blockquote|tr|section|article)\b[^>]*>""", RegexOption.IGNORE_CASE),
            "\n",
        )

        // 3. Strip any remaining HTML tags or malformed angle-bracket URLs like `<http://www.39txt.com/... 39="">`
        text = text.replace(Regex("""<[^>]{1,400}>"""), "")

        // 4. Decode HTML entities (also handles double-encoded `&amp;nbsp;` / `&lt;br&gt;`)
        text = HtmlDomParser.decodeHtmlEntities(text)
        if ('<' in text && Regex("""</?(?:br|p|div)\b""", RegexOption.IGNORE_CASE).containsMatchIn(text)) {
            text = text
                .replace(Regex("""</?\s*(?:br|hr)\b[^>]*/?>|</?(?:p|div)\b[^>]*>""", RegexOption.IGNORE_CASE), "\n")
                .replace(Regex("""<[^>]{1,400}>"""), "")
            text = HtmlDomParser.decodeHtmlEntities(text)
        }

        // 5. Remove common scraped site JS-boilerplate tokens (e.g., piaotian `getmode;`, `selectcolors;`, `gundong;getfont;`)
        val siteNoiseRegex = Regex(
            """\b(?:getmode|selectcolors|gundong|getfont|show_style|readx)\s*;?""",
            RegexOption.IGNORE_CASE,
        )
        val noiseLineRegex = Regex(
            """^(?:选择背景颜|选择字体大小|最新章节[,，\s]*正文|正文$|手机阅读|请记住本书首发域名|天才一秒记住|笔趣阁|飘天文学)""",
        )

        return text.lineSequence()
            .map { line ->
                line.replace('\u00A0', ' ')
                    .replace('\u3000', ' ')
                    .replace(siteNoiseRegex, "")
                    .replace(Regex("""[ \t]{2,}"""), " ")
                    .trim()
            }
            .filter { line ->
                line.isNotEmpty() &&
                    !(line.length < 40 && noiseLineRegex.containsMatchIn(line))
            }
            .joinToString("\n")
    }

    suspend fun fetchChapterContent(
        source: LegadoBookSource,
        chapter: OnlineChapter,
        cacheKey: String,
    ): Result<String> = withContext(Dispatchers.Default) {
        loadCachedChapterText(cacheKey, chapter.index)?.let { return@withContext Result.success(it) }

        val contentRule = source.ruleContent
            ?: return@withContext Result.failure(IllegalStateException("该书源未配置正文规则"))

        val pages = mutableListOf<String>()
        var currentUrl = chapter.url
        var pageNum = 0

        while (currentUrl.isNotBlank() && pageNum < 6) {
            pageNum++
            val req = AnalyzeUrl.buildRequest(currentUrl, source.bookSourceUrl, source.header, sourceUrl = source.bookSourceUrl) ?: break
            val resp = fetch(req, timeoutSec = 14.0)
            if (resp.statusCode !in 200..299 || resp.bodyText.isBlank()) {
                if (pages.isEmpty()) {
                    return@withContext Result.failure(IllegalStateException(resp.errorMessage ?: "正文加载失败 (HTTP ${resp.statusCode})"))
                }
                break
            }
            val base = resp.finalUrl.ifBlank { req.url }
            val root = AnalyzeRule.parseRoot(resp.bodyText)
            var text = AnalyzeRule.getString(root, contentRule.content, base, preserveLineBreaks = true, sourceUrl = source.bookSourceUrl)

            // Apply optional replaceRegex cleaning rule
            val replaceRule = contentRule.replaceRegex?.trim()
            if (!replaceRule.isNullOrBlank()) {
                val parts = replaceRule.removePrefix("##").split("##")
                val pat = parts.getOrNull(0).orEmpty()
                val rep = parts.getOrNull(1).orEmpty()
                if (pat.isNotEmpty()) {
                    runCatching { text = Regex(pat).replace(text, rep) }
                }
            }

            if (text.isNotBlank()) {
                pages.add(text.trim())
            }

            val nextUrl = contentRule.nextContentUrl?.takeIf { it.isNotBlank() }?.let { nextRule ->
                AnalyzeRule.getString(root, nextRule, base, isUrl = true, sourceUrl = source.bookSourceUrl)
            }.orEmpty()
            if (nextUrl.isBlank() || nextUrl == currentUrl || nextUrl == base) {
                break
            }
            currentUrl = nextUrl
        }

        val combined = cleanChapterHtmlToText(pages.joinToString("\n"))

        if (combined.isBlank()) {
            return@withContext Result.failure(IllegalStateException("未解析到本章正文，请检查网络或尝试换源"))
        }

        runCatching {
            PlatformBridge.saveAppDataFile("cache/$cacheKey/ch_${chapter.index}.txt", combined)
        }
        Result.success(combined)
    }

    fun cacheKeyFor(sourceUrl: String, bookUrl: String): String {
        val raw = "${sourceUrl.trim()}|${bookUrl.trim()}"
        var hash = 1125899906842597L
        for (ch in raw) hash = hash * 31L + ch.code.toLong()
        return "online_" + hash.toULong().toString(16)
    }
}
