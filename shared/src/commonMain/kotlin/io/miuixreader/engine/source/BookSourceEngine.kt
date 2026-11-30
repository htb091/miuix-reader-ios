package io.miuixreader.engine.source

import io.miuixreader.model.LegadoBookSource
import io.miuixreader.model.OnlineChapter
import io.miuixreader.model.OnlineSearchBook
import io.miuixreader.platform.HttpTextResponse
import io.miuixreader.platform.PlatformBridge
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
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
     * Searches enabled text sources concurrently (bounded to 6 simultaneous connections for SE 3 battery/network hygiene).
     */
    suspend fun searchAllSources(
        sources: List<LegadoBookSource>,
        keyword: String,
        onBatchResult: (List<OnlineSearchBook>) -> Unit,
    ): List<OnlineSearchBook> = coroutineScope {
        val query = keyword.trim()
        if (query.isEmpty()) return@coroutineScope emptyList()

        val searchable = sources.filter {
            it.enabled && it.isTextSource && !it.searchUrl.isNullOrBlank() && !it.usesJsScripting
        }.take(45)

        val semaphore = Semaphore(6)
        val jobs = searchable.map { source ->
            async {
                semaphore.withPermit {
                    val found = searchSingleSource(source, query)
                    if (found.isNotEmpty()) {
                        onBatchResult(found)
                    }
                    found
                }
            }
        }
        jobs.awaitAll().flatten()
    }

    suspend fun searchSingleSource(
        source: LegadoBookSource,
        keyword: String,
        page: Int = 1,
    ): List<OnlineSearchBook> {
        val searchUrlRule = source.searchUrl ?: return emptyList()
        val ruleSearch = source.ruleSearch ?: return emptyList()
        val req = AnalyzeUrl.buildRequest(
            ruleUrl = searchUrlRule,
            baseUrl = source.bookSourceUrl,
            sourceHeaderJson = source.header,
            key = keyword,
            page = page,
        ) ?: return emptyList()

        val resp = fetch(req, timeoutSec = 10.0)
        if (resp.statusCode !in 200..299 || resp.bodyText.isBlank()) return emptyList()

        val base = resp.finalUrl.ifBlank { req.url }
        val root = AnalyzeRule.parseRoot(resp.bodyText)
        val items = AnalyzeRule.getElements(root, ruleSearch.bookList)

        val out = mutableListOf<OnlineSearchBook>()
        for (item in items.take(25)) {
            val name = AnalyzeRule.getString(item, ruleSearch.name, base)
            if (name.isBlank()) continue
            val bookUrl = AnalyzeRule.getString(item, ruleSearch.bookUrl, base, isUrl = true)
                .ifBlank { base }
            val author = AnalyzeRule.getString(item, ruleSearch.author, base)
            val kind = AnalyzeRule.getString(item, ruleSearch.kind, base)
            val lastChapter = AnalyzeRule.getString(item, ruleSearch.lastChapter, base)
            val intro = AnalyzeRule.getString(item, ruleSearch.intro, base, preserveLineBreaks = true)
            val cover = AnalyzeRule.getString(item, ruleSearch.coverUrl, base, isUrl = true)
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
        return out
    }

    suspend fun fetchBookInfo(
        source: LegadoBookSource,
        book: OnlineSearchBook,
    ): Result<OnlineSearchBook> {
        val req = AnalyzeUrl.buildRequest(
            ruleUrl = book.bookUrl,
            baseUrl = source.bookSourceUrl,
            sourceHeaderJson = source.header,
        ) ?: return Result.success(book)

        val resp = fetch(req, timeoutSec = 12.0)
        if (resp.errorMessage != null) return Result.failure(IllegalStateException(resp.errorMessage))
        if (resp.statusCode !in 200..299 || resp.bodyText.isBlank()) {
            return Result.failure(IllegalStateException("获取详情失败 (HTTP ${resp.statusCode})"))
        }
        val base = resp.finalUrl.ifBlank { req.url }
        val infoRule = source.ruleBookInfo ?: return Result.success(book.copy(tocUrl = base))
        val root = AnalyzeRule.parseRoot(resp.bodyText)

        val name = AnalyzeRule.getString(root, infoRule.name, base).ifBlank { book.name }
        val author = AnalyzeRule.getString(root, infoRule.author, base).ifBlank { book.author }
        val intro = AnalyzeRule.getString(root, infoRule.intro, base, preserveLineBreaks = true)
            .ifBlank { book.intro }
        val kind = AnalyzeRule.getString(root, infoRule.kind, base).ifBlank { book.kind }
        val lastChapter = AnalyzeRule.getString(root, infoRule.lastChapter, base).ifBlank { book.lastChapter }
        val coverUrl = AnalyzeRule.getString(root, infoRule.coverUrl, base, isUrl = true)
            .takeIf { it.isNotBlank() } ?: book.coverUrl
        val tocUrl = AnalyzeRule.getString(root, infoRule.tocUrl, base, isUrl = true)
            .takeIf { it.isNotBlank() } ?: base

        return Result.success(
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
    ): Result<List<OnlineChapter>> {
        val tocRule = source.ruleToc
            ?: return Result.failure(IllegalStateException("该书源未配置目录规则"))

        // Resolve tocUrl via ruleBookInfo if not known yet
        var currentTocUrl = knownTocUrl?.takeIf { it.isNotBlank() } ?: bookUrl
        var preFetchedBody: HttpTextResponse? = null

        if (knownTocUrl.isNullOrBlank() && !source.ruleBookInfo?.tocUrl.isNullOrBlank()) {
            val infoReq = AnalyzeUrl.buildRequest(bookUrl, source.bookSourceUrl, source.header)
            if (infoReq != null) {
                val infoResp = fetch(infoReq, timeoutSec = 12.0)
                if (infoResp.statusCode in 200..299 && infoResp.bodyText.isNotBlank()) {
                    val base = infoResp.finalUrl.ifBlank { infoReq.url }
                    val root = AnalyzeRule.parseRoot(infoResp.bodyText)
                    val resolvedToc = AnalyzeRule.getString(root, source.ruleBookInfo?.tocUrl, base, isUrl = true)
                    if (resolvedToc.isNotBlank() && resolvedToc != base) {
                        currentTocUrl = resolvedToc
                    } else {
                        currentTocUrl = base
                        preFetchedBody = infoResp
                    }
                }
            }
        }

        val allChapters = mutableListOf<OnlineChapter>()
        val seenUrls = HashSet<String>()
        var pageCount = 0

        while (currentTocUrl.isNotBlank() && pageCount < 12) {
            pageCount++
            val resp = if (pageCount == 1 && preFetchedBody != null) {
                preFetchedBody
            } else {
                val req = AnalyzeUrl.buildRequest(currentTocUrl, source.bookSourceUrl, source.header)
                    ?: break
                fetch(req, timeoutSec = 14.0)
            }
            if (resp.statusCode !in 200..299 || resp.bodyText.isBlank()) {
                if (allChapters.isEmpty()) {
                    return Result.failure(IllegalStateException(resp.errorMessage ?: "拉取目录失败 (HTTP ${resp.statusCode})"))
                }
                break
            }
            val base = resp.finalUrl.ifBlank { currentTocUrl }
            val root = AnalyzeRule.parseRoot(resp.bodyText)
            val elements = AnalyzeRule.getElements(root, tocRule.chapterList)

            for (el in elements) {
                val chTitle = AnalyzeRule.getString(el, tocRule.chapterName, base)
                val chUrl = AnalyzeRule.getString(el, tocRule.chapterUrl, base, isUrl = true)
                if (chTitle.isBlank() || chUrl.isBlank()) continue
                if (seenUrls.add("$chTitle|$chUrl")) {
                    allChapters.add(
                        OnlineChapter(
                            index = allChapters.size,
                            title = chTitle,
                            url = chUrl,
                        ),
                    )
                }
            }

            val nextUrl = tocRule.nextTocUrl?.takeIf { it.isNotBlank() }?.let { nextRule ->
                AnalyzeRule.getString(root, nextRule, base, isUrl = true)
            }.orEmpty()
            if (nextUrl.isBlank() || nextUrl == currentTocUrl || nextUrl == base) {
                break
            }
            currentTocUrl = nextUrl
        }

        if (allChapters.isEmpty()) {
            val hint = if (source.usesJsScripting) {
                "该书源目录依赖 JS 脚本（将在下一阶段 S2 JavaScriptCore 中支持）"
            } else {
                "未能从该书源解析到目录章节，可尝试切换其他书源"
            }
            return Result.failure(IllegalStateException(hint))
        }

        if (cacheKey != null) {
            runCatching {
                PlatformBridge.saveAppDataFile("cache/$cacheKey/toc.json", sourceJson.encodeToString(allChapters))
            }
        }
        return Result.success(allChapters)
    }

    fun loadCachedToc(cacheKey: String): List<OnlineChapter>? {
        val raw = PlatformBridge.readAppDataFile("cache/$cacheKey/toc.json") ?: return null
        return runCatching { sourceJson.decodeFromString<List<OnlineChapter>>(raw) }
            .getOrNull()?.takeIf { it.isNotEmpty() }
    }

    fun loadCachedChapterText(cacheKey: String, chapterIndex: Int): String? =
        PlatformBridge.readAppDataFile("cache/$cacheKey/ch_$chapterIndex.txt")?.takeIf { it.isNotBlank() }

    suspend fun fetchChapterContent(
        source: LegadoBookSource,
        chapter: OnlineChapter,
        cacheKey: String,
    ): Result<String> {
        loadCachedChapterText(cacheKey, chapter.index)?.let { return Result.success(it) }

        val contentRule = source.ruleContent
            ?: return Result.failure(IllegalStateException("该书源未配置正文规则"))

        val pages = mutableListOf<String>()
        var currentUrl = chapter.url
        var pageNum = 0

        while (currentUrl.isNotBlank() && pageNum < 6) {
            pageNum++
            val req = AnalyzeUrl.buildRequest(currentUrl, source.bookSourceUrl, source.header) ?: break
            val resp = fetch(req, timeoutSec = 14.0)
            if (resp.statusCode !in 200..299 || resp.bodyText.isBlank()) {
                if (pages.isEmpty()) {
                    return Result.failure(IllegalStateException(resp.errorMessage ?: "正文加载失败 (HTTP ${resp.statusCode})"))
                }
                break
            }
            val base = resp.finalUrl.ifBlank { req.url }
            val root = AnalyzeRule.parseRoot(resp.bodyText)
            var text = AnalyzeRule.getString(root, contentRule.content, base, preserveLineBreaks = true)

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
                AnalyzeRule.getString(root, nextRule, base, isUrl = true)
            }.orEmpty()
            if (nextUrl.isBlank() || nextUrl == currentUrl || nextUrl == base) {
                break
            }
            currentUrl = nextUrl
        }

        val combined = pages.joinToString("\n")
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")

        if (combined.isBlank()) {
            val hint = if (source.usesJsScripting) {
                "该书源正文依赖 JS 脚本（将在 S2 阶段接入 JavaScriptCore 支持）"
            } else {
                "未解析到本章正文，请检查网络或尝试换源"
            }
            return Result.failure(IllegalStateException(hint))
        }

        runCatching {
            PlatformBridge.saveAppDataFile("cache/$cacheKey/ch_${chapter.index}.txt", combined)
        }
        return Result.success(combined)
    }

    fun cacheKeyFor(sourceUrl: String, bookUrl: String): String {
        val raw = "${sourceUrl.trim()}|${bookUrl.trim()}"
        var hash = 1125899906842597L
        for (ch in raw) hash = hash * 31L + ch.code.toLong()
        return "online_" + hash.toULong().toString(16)
    }
}
