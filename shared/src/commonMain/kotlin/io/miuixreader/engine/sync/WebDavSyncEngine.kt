package io.miuixreader.engine.sync

import io.miuixreader.engine.source.BookSourceEngine
import io.miuixreader.model.BookChapter
import io.miuixreader.model.LegadoBook
import io.miuixreader.model.LegadoBookProgress
import io.miuixreader.model.LegadoBookSource
import io.miuixreader.model.LegadoReadRecord
import io.miuixreader.model.LocalBook
import io.miuixreader.platform.ImportedBookFile
import io.miuixreader.platform.PlatformBridge
import io.miuixreader.platform.WebDavHttpResponse
import io.miuixreader.ui.theme.ReaderSettings
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.coroutines.resume

data class WebDavConfig(
    val serverUrl: String,
    val subDir: String,
    val account: String,
    val password: String,
) {
    val isConfigured: Boolean
        get() = serverUrl.isNotBlank() && account.isNotBlank() && password.isNotBlank()

    fun baseServerUrl(): String =
        serverUrl.trim().ifBlank { "https://dav.jianguoyun.com/dav/" }
            .let { if (it.endsWith("/")) it else "$it/" }

    fun rootUrl(): String {
        val base = baseServerUrl()
        val cleanDir = subDir.trim().trim('/')
        return if (cleanDir.isEmpty()) base else "$base${encodePathSegment(cleanDir)}/"
    }

    fun bookProgressDirUrl(): String = "${rootUrl()}bookProgress/"
    fun booksDirUrl(): String = "${rootUrl()}books/"

    fun authHeader(): String = "Basic " + base64Encode("$account:$password".encodeToByteArray())
}

fun ReaderSettings.toWebDavConfig(): WebDavConfig = WebDavConfig(
    serverUrl = webDavServerUrl,
    subDir = webDavSubDir,
    account = webDavAccount,
    password = webDavPassword,
)

sealed interface SingleSyncResult {
    data class Pulled(
        val progress: LegadoBookProgress,
        val matchedName: String? = null,
        val matchedAuthor: String? = null,
        val calibratedOffset: Int? = null,
    ) : SingleSyncResult

    data class Pushed(
        val progress: LegadoBookProgress,
        val calibratedOffset: Int? = null,
    ) : SingleSyncResult

    data class UpToDate(
        val calibratedOffset: Int? = null,
    ) : SingleSyncResult

    data class Error(val message: String) : SingleSyncResult
}

data class BatchSyncResult(
    val pulled: Map<String, SingleSyncResult.Pulled>,
    val pushedCount: Int,
    val upToDateCount: Int,
    val failedCount: Int,
    val syncedIds: Set<String> = emptySet(),
    val calibratedOffsets: Map<String, Int> = emptyMap(),
    val errorMessage: String? = null,
)

data class RemoteWebDavBook(
    val fileName: String,
    val downloadUrl: String,
)

data class RemoteBackupZip(
    val fileName: String,
    val downloadUrl: String,
)

data class BackupRestorePayload(
    val backupFileName: String,
    val allBookshelfEntries: List<LegadoBook>,
    val localBookEntries: List<LegadoBook>,
    val readRecords: List<LegadoReadRecord>,
    val bookSources: List<LegadoBookSource> = emptyList(),
)

/**
 * Native iOS WebDAV Sync Engine 100% compatible with HapeLee/legado-with-MD3:
 * - Lists & restores Android `backupYYYY-MM-DD.zip` (bookshelf.json + readRecord.json) read-only.
 * - Smart-matches `bookProgress/<name>_<author>.json` across both exact & normalized titles
 *   (so iOS files like "这只妖怪不太冷 作者：金色茉莉花.txt" sync directly with Android's
 *   `这只妖怪不太冷_金色茉莉花.json` instead of creating duplicate `_本地文件.json` files!).
 * - Supports uploading/downloading raw book files in `<subDir>/books/`.
 * - Strictly NEVER overwrites Android `backup*.zip`, `bookshelf.json`, or `bookSource.json`.
 */
object WebDavSyncEngine {

    private val syncJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    private suspend fun request(
        method: String,
        url: String,
        config: WebDavConfig,
        body: ByteArray? = null,
        contentType: String? = null,
        extraHeaders: Map<String, String> = emptyMap(),
    ): WebDavHttpResponse = suspendCancellableCoroutine { cont ->
        PlatformBridge.webDavRequest(
            method = method,
            urlString = url,
            authHeader = config.authHeader(),
            body = body,
            contentType = contentType,
            extraHeaders = extraHeaders,
            onResult = { resp ->
                if (cont.isActive) cont.resume(resp)
            },
        )
    }

    /**
     * Tests WebDAV credentials and ensures `<subDir>/`, `bookProgress/`, and `books/` exist.
     */
    suspend fun testAndPrepare(config: WebDavConfig): Result<String> {
        if (!config.isConfigured) {
            return Result.failure(IllegalStateException("请先填写 WebDAV 服务器、账号与应用密码"))
        }
        val check = request(
            method = "PROPFIND",
            url = config.baseServerUrl(),
            config = config,
            extraHeaders = mapOf("Depth" to "0"),
        )
        if (check.errorMessage != null) {
            return Result.failure(IllegalStateException("网络请求失败：${check.errorMessage}"))
        }
        if (check.statusCode == 401 || check.statusCode == 403) {
            return Result.failure(IllegalStateException("账号或应用密码认证失败 (HTTP ${check.statusCode})"))
        }
        if (check.statusCode !in 200..299 && check.statusCode != 404 && check.statusCode != 405) {
            return Result.failure(IllegalStateException("WebDAV 服务响应异常 (HTTP ${check.statusCode})"))
        }

        ensureDir(config.rootUrl(), config)
        ensureDir(config.bookProgressDirUrl(), config)
        ensureDir(config.booksDirUrl(), config)

        val backups = listBackupZips(config).getOrDefault(emptyList())
        val progressFiles = listProgressFileNames(config.bookProgressDirUrl(), config)
        return Result.success(
            "连接成功！发现 ${backups.size} 份安卓备份、${progressFiles.size} 条云端进度 (${config.rootUrl()})",
        )
    }

    private suspend fun ensureDir(dirUrl: String, config: WebDavConfig) {
        val resp = request(method = "MKCOL", url = dirUrl, config = config)
        if (resp.statusCode == 409) {
            request(method = "MKCOL", url = config.rootUrl(), config = config)
            request(method = "MKCOL", url = dirUrl, config = config)
        }
    }

    fun progressFileName(name: String, author: String): String {
        val cleanAuthor = if (author == "本地文件") "" else author
        val raw = "${name}_${cleanAuthor}"
        val sanitized = raw.replace(Regex("""[\\/:*?"<>|#%&]"""), "_")
        return "$sanitized.json"
    }

    private suspend fun listProgressFileNames(dirUrl: String, config: WebDavConfig): List<String> {
        val resp = request(
            method = "PROPFIND",
            url = dirUrl,
            config = config,
            extraHeaders = mapOf("Depth" to "1"),
        )
        if (resp.statusCode !in 200..299) return emptyList()
        val xml = resp.body?.decodeToString().orEmpty()
        return extractHrefNames(xml).filter { it.endsWith(".json", ignoreCase = true) }
    }

    /**
     * Finds the best-matching cloud bookProgress JSON filename for a local book:
     * 1. Exact `<name>_<author>.json`
     * 2. Normalized title match against Android's `<cloudName>_<cloudAuthor>.json`
     */
    private fun findBestRemoteProgressFile(
        book: LocalBook,
        remoteFiles: List<String>,
    ): String? {
        val exact = progressFileName(book.name, book.author)
        remoteFiles.firstOrNull { it == exact }?.let { return it }

        val bookTitleKey = BookFilenameParser.normalizedTitleKey(book.name)
        if (bookTitleKey.isEmpty()) return null

        // Prefer non-"本地文件" cloud entries with the same normalized title & non-empty author
        val candidates = remoteFiles.filter { fileName ->
            val stem = fileName.removeSuffix(".json")
            val cloudTitle = stem.substringBeforeLast('_', stem)
            val cloudAuthor = stem.substringAfterLast('_', "")
            if (cloudAuthor == "本地文件") return@filter false
            val cloudKey = BookFilenameParser.normalizedTitleKey(cloudTitle)
            cloudKey.isNotEmpty() && (cloudKey == bookTitleKey || bookTitleKey.startsWith(cloudKey) || cloudKey.startsWith(bookTitleKey))
        }
        if (candidates.isEmpty()) return null
        // Prefer exact normalized match with real author
        return candidates.maxByOrNull { fileName ->
            val stem = fileName.removeSuffix(".json")
            val cloudTitle = stem.substringBeforeLast('_', stem)
            val cloudAuthor = stem.substringAfterLast('_', "")
            var score = 0
            if (BookFilenameParser.normalizedTitleKey(cloudTitle) == bookTitleKey) score += 10
            if (cloudAuthor.isNotBlank()) score += 5
            if (book.author.isNotBlank() && book.author != "本地文件" && cloudAuthor.equals(book.author, ignoreCase = true)) score += 20
            score
        }
    }

    /**
     * Bidirectional timestamp-based single-book progress sync with smart Android filename matching
     * and automatic Android <-> iOS chapter-index offset calibration (so Android Legado's
     * index-only `AppWebDav.downloadAllBookProgress()` never jumps ahead or behind when local/online
     * TOC chapter counts differ slightly between iOS and Android!).
     */
    suspend fun syncBookProgress(
        config: WebDavConfig,
        book: LocalBook,
        cachedRemoteFiles: List<String>? = null,
        androidIndexOffset: Int = 0,
        localChapters: List<BookChapter>? = null,
        isExactAndroidTxtToc: Boolean = false,
    ): SingleSyncResult {
        if (!config.isConfigured) {
            return SingleSyncResult.Error("尚未配置 WebDAV 账号密码，请前往「设置」配置")
        }
        val remoteFiles = cachedRemoteFiles ?: listProgressFileNames(config.bookProgressDirUrl(), config)
        val matchedFile = findBestRemoteProgressFile(book, remoteFiles)
        val targetFileName = matchedFile ?: progressFileName(book.name, book.author)
        val url = config.bookProgressDirUrl() + encodePathSegment(targetFileName)

        val getResp = request(method = "GET", url = url, config = config)
        if (getResp.errorMessage != null) {
            return SingleSyncResult.Error("同步失败：${getResp.errorMessage}")
        }
        if (getResp.statusCode == 401 || getResp.statusCode == 403) {
            return SingleSyncResult.Error("WebDAV 认证失败 (HTTP ${getResp.statusCode})")
        }

        val remoteProgress: LegadoBookProgress? = if (getResp.statusCode in 200..299 && getResp.body != null) {
            val rawJson = getResp.body.decodeToString().trim()
            if (rawJson.startsWith("{")) {
                runCatching { syncJson.decodeFromString<LegadoBookProgress>(rawJson) }.getOrNull()
            } else {
                null
            }
        } else {
            null
        }

        // Self-calibrate `remoteIdx - localIdx` whenever remote has a chapter title and iOS has the TOC!
        // Guard against poisoned legacy iOS uploads: for exact-Android-parity TXT TOCs, never learn a
        // bogus positive offset (`remoteIdx > localIdx`) from an old drifted cloud file — heal it instead!
        var calibratedOffset: Int? = null
        var healPoisonedCloud = false
        val effectiveOffset = if (
            remoteProgress != null &&
            !remoteProgress.durChapterTitle.isNullOrBlank() &&
            !localChapters.isNullOrEmpty()
        ) {
            val hintLocalIdx = (remoteProgress.durChapterIndex - androidIndexOffset)
                .coerceIn(0, localChapters.lastIndex)
            val match = ChapterTitleMatcher.resolveChapterIndexWithConfidence(
                chapters = localChapters,
                fallbackIndex = hintLocalIdx,
                targetTitle = remoteProgress.durChapterTitle,
            )
            if (match.matchedByTitle) {
                val measured = remoteProgress.durChapterIndex - match.index
                when {
                    isExactAndroidTxtToc && measured > 0 -> {
                        // Cloud JSON still holds an old inflated iOS index (e.g. 556 instead of Android's 553).
                        // Keep offset=0 and repair WebDAV back to the true Android-exact index when iOS is at/past this chapter!
                        calibratedOffset = 0
                        if (book.durChapterIndex >= match.index) {
                            healPoisonedCloud = true
                        }
                        0
                    }

                    remoteProgress.client == "folio-ios" && measured != androidIndexOffset -> {
                        // Ignore self-written offset drift; keep existing calibrated offset
                        androidIndexOffset
                    }

                    else -> {
                        calibratedOffset = measured
                        measured
                    }
                }
            } else {
                androidIndexOffset
            }
        } else {
            androidIndexOffset
        }

        val cleanLocalAuthor = if (book.author == "本地文件") "" else book.author
        // Convert iOS local chapter index to Android's exact TOC index space before comparing or uploading!
        val wireChapterIndex = (book.durChapterIndex + effectiveOffset).coerceAtLeast(0)
        val localProgress = book.toLegadoProgress().copy(
            name = remoteProgress?.name?.takeIf { it.isNotBlank() } ?: book.name,
            author = remoteProgress?.author?.takeIf { it.isNotBlank() } ?: cleanLocalAuthor,
            durChapterIndex = wireChapterIndex,
            client = "folio-ios",
        )

        val localIsUnread = book.durChapterIndex == 0 && book.durChapterPos == 0
        val remoteHasProgress = remoteProgress != null && (
            remoteProgress.durChapterIndex > 0 ||
                remoteProgress.durChapterPos > 0 ||
                !remoteProgress.durChapterTitle.isNullOrBlank()
            )

        if (remoteProgress != null && !healPoisonedCloud) {
            // CRITICAL: Never let an unread local book (e.g. freshly imported EPUB/TXT) overwrite
            // real Android cloud progress! Always pull remote progress when local is unread.
            val remoteIsNewer = when {
                localIsUnread && remoteHasProgress -> true
                remoteProgress.durChapterTime > localProgress.durChapterTime -> true
                remoteProgress.durChapterTime < localProgress.durChapterTime -> false
                remoteProgress.durChapterIndex != localProgress.durChapterIndex ->
                    remoteProgress.durChapterIndex > localProgress.durChapterIndex
                else -> remoteProgress.durChapterPos > localProgress.durChapterPos
            }
            val samePosition = remoteProgress.durChapterIndex == localProgress.durChapterIndex &&
                remoteProgress.durChapterPos == localProgress.durChapterPos &&
                (remoteProgress.durChapterTitle.isNullOrBlank() || remoteProgress.durChapterTitle == localProgress.durChapterTitle)

            if (samePosition && remoteProgress.durChapterTime >= localProgress.durChapterTime) {
                return SingleSyncResult.UpToDate(calibratedOffset = calibratedOffset)
            }
            if (remoteIsNewer) {
                return SingleSyncResult.Pulled(
                    progress = remoteProgress,
                    matchedName = remoteProgress.name.takeIf { it.isNotBlank() },
                    matchedAuthor = remoteProgress.author.takeIf { it.isNotBlank() },
                    calibratedOffset = calibratedOffset,
                )
            }
        } else if (remoteProgress == null && localIsUnread && book.durChapterTime == 0L) {
            // Unread local book with no cloud entry yet: don't pollute WebDAV with empty 0-progress JSON!
            return SingleSyncResult.UpToDate(calibratedOffset = calibratedOffset)
        }

        if (getResp.statusCode == 404) {
            ensureDir(config.rootUrl(), config)
            ensureDir(config.bookProgressDirUrl(), config)
        }
        val payload = syncJson.encodeToString(localProgress).encodeToByteArray()
        val putResp = request(
            method = "PUT",
            url = url,
            config = config,
            body = payload,
            contentType = "application/json; charset=utf-8",
        )
        return if (putResp.statusCode in 200..299) {
            SingleSyncResult.Pushed(localProgress, calibratedOffset = calibratedOffset)
        } else {
            SingleSyncResult.Error("上传进度失败 (HTTP ${putResp.statusCode})")
        }
    }

    suspend fun syncAllBooks(
        config: WebDavConfig,
        books: List<LocalBook>,
        offsetProvider: (LocalBook) -> Int = { 0 },
        chaptersProvider: suspend (LocalBook) -> List<BookChapter>? = { null },
        exactTxtProvider: (LocalBook) -> Boolean = { false },
    ): BatchSyncResult = syncSelectedBooks(
        config = config,
        books = books,
        selectedIds = null,
        offsetProvider = offsetProvider,
        chaptersProvider = chaptersProvider,
        exactTxtProvider = exactTxtProvider,
    )

    /**
     * Syncs only bookshelf books (skipping built-in sample books); if `selectedIds` is non-null,
     * syncs strictly that user-selected or dirty subset.
     */
    suspend fun syncSelectedBooks(
        config: WebDavConfig,
        books: List<LocalBook>,
        selectedIds: Set<String>? = null,
        offsetProvider: (LocalBook) -> Int = { 0 },
        chaptersProvider: suspend (LocalBook) -> List<BookChapter>? = { null },
        exactTxtProvider: (LocalBook) -> Boolean = { false },
    ): BatchSyncResult {
        if (!config.isConfigured) {
            return BatchSyncResult(emptyMap(), 0, 0, 0, emptySet(), emptyMap(), "尚未配置 WebDAV")
        }
        val targets = books.filter { book ->
            book.sampleContent == null && (selectedIds == null || book.id in selectedIds)
        }
        if (targets.isEmpty()) {
            return BatchSyncResult(emptyMap(), 0, 0, 0, emptySet(), emptyMap(), null)
        }
        val prep = testAndPrepare(config)
        if (prep.isFailure) {
            return BatchSyncResult(emptyMap(), 0, 0, targets.size, emptySet(), emptyMap(), prep.exceptionOrNull()?.message)
        }

        // Single PROPFIND for all cloud progress files so matching is fast & fuzzy-capable!
        val remoteFiles = listProgressFileNames(config.bookProgressDirUrl(), config)

        val pulled = mutableMapOf<String, SingleSyncResult.Pulled>()
        val syncedIds = mutableSetOf<String>()
        val calibratedOffsets = mutableMapOf<String, Int>()
        var pushed = 0
        var upToDate = 0
        var failed = 0
        var firstError: String? = null

        for (book in targets) {
            when (
                val res = syncBookProgress(
                    config = config,
                    book = book,
                    cachedRemoteFiles = remoteFiles,
                    androidIndexOffset = offsetProvider(book),
                    localChapters = chaptersProvider(book),
                    isExactAndroidTxtToc = exactTxtProvider(book),
                )
            ) {
                is SingleSyncResult.Pulled -> {
                    pulled[book.id] = res
                    syncedIds.add(book.id)
                    res.calibratedOffset?.let { calibratedOffsets[book.id] = it }
                }
                is SingleSyncResult.Pushed -> {
                    pushed++
                    syncedIds.add(book.id)
                    res.calibratedOffset?.let { calibratedOffsets[book.id] = it }
                }
                is SingleSyncResult.UpToDate -> {
                    upToDate++
                    syncedIds.add(book.id)
                    res.calibratedOffset?.let { calibratedOffsets[book.id] = it }
                }
                is SingleSyncResult.Error -> {
                    failed++
                    if (firstError == null) firstError = res.message
                }
            }
        }
        return BatchSyncResult(
            pulled = pulled,
            pushedCount = pushed,
            upToDateCount = upToDate,
            failedCount = failed,
            syncedIds = syncedIds,
            calibratedOffsets = calibratedOffsets,
            errorMessage = firstError,
        )
    }

    /**
     * Lists Android Legado `backupYYYY-MM-DD.zip` archives in `<subDir>/` (sorted newest first).
     */
    suspend fun listBackupZips(config: WebDavConfig): Result<List<RemoteBackupZip>> {
        if (!config.isConfigured) {
            return Result.failure(IllegalStateException("尚未配置 WebDAV 账号密码"))
        }
        val resp = request(
            method = "PROPFIND",
            url = config.rootUrl(),
            config = config,
            extraHeaders = mapOf("Depth" to "1"),
        )
        if (resp.errorMessage != null) {
            return Result.failure(IllegalStateException("读取云端目录失败：${resp.errorMessage}"))
        }
        if (resp.statusCode == 401 || resp.statusCode == 403) {
            return Result.failure(IllegalStateException("WebDAV 认证失败 (HTTP ${resp.statusCode})"))
        }
        if (resp.statusCode !in 200..299) {
            return Result.failure(IllegalStateException("无法读取备份目录 (HTTP ${resp.statusCode})"))
        }
        val xml = resp.body?.decodeToString().orEmpty()
        val zips = extractHrefNames(xml)
            .filter { it.startsWith("backup", ignoreCase = true) && it.endsWith(".zip", ignoreCase = true) }
            .distinct()
            .sortedDescending()
            .map { name ->
                RemoteBackupZip(
                    fileName = name,
                    downloadUrl = config.rootUrl() + encodePathSegment(name),
                )
            }
        return Result.success(zips)
    }

    /**
     * Downloads and selectively extracts `bookshelf.json` & `readRecord.json` from an Android
     * Legado `backup*.zip` archive (read-only — never writes back to or alters Android backups).
     */
    suspend fun restoreFromBackupZip(
        config: WebDavConfig,
        backup: RemoteBackupZip,
    ): Result<BackupRestorePayload> {
        val resp = request(method = "GET", url = backup.downloadUrl, config = config)
        if (resp.errorMessage != null) {
            return Result.failure(IllegalStateException("下载备份失败：${resp.errorMessage}"))
        }
        if (resp.statusCode !in 200..299 || resp.body == null) {
            return Result.failure(IllegalStateException("下载备份失败 (HTTP ${resp.statusCode})"))
        }
        val extracted = runCatching {
            MiniZipReader.extractEntries(resp.body, setOf("bookshelf.json", "readRecord.json", "bookSource.json"))
        }.getOrElse { err ->
            return Result.failure(IllegalStateException("解压备份失败：${err.message}"))
        }

        val bookshelfBytes = extracted["bookshelf.json"]
        val readRecordBytes = extracted["readRecord.json"]
        val bookSourceBytes = extracted["bookSource.json"]

        val allBooks: List<LegadoBook> = bookshelfBytes?.let { bytes ->
            runCatching { syncJson.decodeFromString<List<LegadoBook>>(bytes.decodeToString()) }
                .getOrDefault(emptyList())
        }.orEmpty()

        val localBooks = allBooks.filter { it.origin == LegadoBook.ORIGIN_LOCAL_BOOK }

        val readRecords: List<LegadoReadRecord> = readRecordBytes?.let { bytes ->
            runCatching { syncJson.decodeFromString<List<LegadoReadRecord>>(bytes.decodeToString()) }
                .getOrDefault(emptyList())
        }.orEmpty()

        val bookSources: List<LegadoBookSource> = bookSourceBytes?.let { bytes ->
            runCatching { BookSourceEngine.parseBookSourcesJson(bytes.decodeToString()) }
                .getOrDefault(emptyList())
        }.orEmpty()

        return Result.success(
            BackupRestorePayload(
                backupFileName = backup.fileName,
                allBookshelfEntries = allBooks,
                localBookEntries = localBooks,
                readRecords = readRecords,
                bookSources = bookSources,
            ),
        )
    }

    /**
     * Convenience read-only helper: downloads the latest Android `backup*.zip` and extracts `bookSource.json`.
     */
    suspend fun importBookSourcesFromLatestBackup(config: WebDavConfig): Result<Pair<String, List<LegadoBookSource>>> {
        val zips = listBackupZips(config).getOrElse { return Result.failure(it) }
        val latest = zips.firstOrNull()
            ?: return Result.failure(IllegalStateException("云端目录 ${config.rootUrl()} 未发现安卓 backup*.zip 备份"))
        val resp = request(method = "GET", url = latest.downloadUrl, config = config)
        if (resp.errorMessage != null) {
            return Result.failure(IllegalStateException("下载备份失败：${resp.errorMessage}"))
        }
        if (resp.statusCode !in 200..299 || resp.body == null) {
            return Result.failure(IllegalStateException("下载备份失败 (HTTP ${resp.statusCode})"))
        }
        val extracted = runCatching {
            MiniZipReader.extractEntries(resp.body, setOf("bookSource.json"))
        }.getOrElse { err ->
            return Result.failure(IllegalStateException("解压失败：${err.message}"))
        }
        val bsBytes = extracted["bookSource.json"]
            ?: return Result.failure(IllegalStateException("最新备份 ${latest.fileName} 中不包含 bookSource.json"))
        val sources = BookSourceEngine.parseBookSourcesJson(bsBytes.decodeToString())
        return Result.success(latest.fileName to sources)
    }

    /**
     * Lists TXT / EPUB / PDF book files available in Legado's `<subDir>/books/` WebDAV folder.
     */
    suspend fun listRemoteBooks(config: WebDavConfig): Result<List<RemoteWebDavBook>> {
        if (!config.isConfigured) {
            return Result.failure(IllegalStateException("尚未配置 WebDAV 账号密码"))
        }
        ensureDir(config.rootUrl(), config)
        ensureDir(config.booksDirUrl(), config)

        val resp = request(
            method = "PROPFIND",
            url = config.booksDirUrl(),
            config = config,
            extraHeaders = mapOf("Depth" to "1"),
        )
        if (resp.errorMessage != null) {
            return Result.failure(IllegalStateException("读取云端书库失败：${resp.errorMessage}"))
        }
        if (resp.statusCode !in 200..299) {
            return Result.failure(IllegalStateException("无法读取云端 books 目录 (HTTP ${resp.statusCode})"))
        }
        val xml = resp.body?.decodeToString().orEmpty()
        val found = extractHrefNames(xml)
            .filter { name ->
                val lower = name.lowercase()
                lower.endsWith(".txt") || lower.endsWith(".epub") || lower.endsWith(".pdf")
            }
            .distinct()
            .sortedBy { it.lowercase() }
            .map { name ->
                RemoteWebDavBook(
                    fileName = name,
                    downloadUrl = config.booksDirUrl() + encodePathSegment(name),
                )
            }
        return Result.success(found)
    }

    suspend fun downloadRemoteBook(config: WebDavConfig, remote: RemoteWebDavBook): Result<ImportedBookFile> {
        val resp = request(method = "GET", url = remote.downloadUrl, config = config)
        if (resp.errorMessage != null) {
            return Result.failure(IllegalStateException("下载失败：${resp.errorMessage}"))
        }
        if (resp.statusCode !in 200..299 || resp.body == null) {
            return Result.failure(IllegalStateException("下载失败 (HTTP ${resp.statusCode})"))
        }
        val saved = PlatformBridge.writeLocalBookFile(remote.fileName, resp.body)
            ?: return Result.failure(IllegalStateException("写入本地沙盒目录失败"))
        return Result.success(saved)
    }

    suspend fun uploadLocalBook(config: WebDavConfig, book: LocalBook): Result<String> {
        val path = book.filePath ?: return Result.failure(IllegalStateException("内置示例书无需上传"))
        val bytes = PlatformBridge.readLocalFileBytes(path)
            ?: return Result.failure(IllegalStateException("读取本地书籍文件失败"))
        ensureDir(config.rootUrl(), config)
        ensureDir(config.booksDirUrl(), config)
        val fileName = path.substringAfterLast('/')
        val url = config.booksDirUrl() + encodePathSegment(fileName)
        val resp = request(
            method = "PUT",
            url = url,
            config = config,
            body = bytes,
            contentType = "application/octet-stream",
        )
        return if (resp.statusCode in 200..299) {
            Result.success("已上传至云端 books/$fileName")
        } else {
            Result.failure(IllegalStateException("上传书籍失败 (HTTP ${resp.statusCode})"))
        }
    }

    private fun extractHrefNames(xml: String): List<String> {
        val hrefRegex = Regex(
            """<(?:[a-zA-Z0-9_-]+:)?href[^>]*>([^<]+)</(?:[a-zA-Z0-9_-]+:)?href>""",
            RegexOption.IGNORE_CASE,
        )
        val out = mutableListOf<String>()
        for (match in hrefRegex.findAll(xml)) {
            val rawHref = match.groupValues[1].trim()
            if (rawHref.endsWith("/")) continue
            val segment = rawHref.substringAfterLast('/')
            if (segment.isBlank()) continue
            out.add(decodePercentEncoded(segment))
        }
        return out
    }
}

private val Base64Table = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

private fun base64Encode(input: ByteArray): String {
    val sb = StringBuilder(((input.size + 2) / 3) * 4)
    var i = 0
    while (i < input.size) {
        val b0 = input[i].toInt() and 0xFF
        val hasB1 = i + 1 < input.size
        val hasB2 = i + 2 < input.size
        val b1 = if (hasB1) input[i + 1].toInt() and 0xFF else 0
        val b2 = if (hasB2) input[i + 2].toInt() and 0xFF else 0

        sb.append(Base64Table[b0 ushr 2])
        sb.append(Base64Table[((b0 and 0x03) shl 4) or (b1 ushr 4)])
        sb.append(if (hasB1) Base64Table[((b1 and 0x0F) shl 2) or (b2 ushr 6)] else '=')
        sb.append(if (hasB2) Base64Table[b2 and 0x3F] else '=')
        i += 3
    }
    return sb.toString()
}

private const val HexChars = "0123456789ABCDEF"

private fun encodePathSegment(segment: String): String {
    val bytes = segment.encodeToByteArray()
    val sb = StringBuilder(bytes.size * 2)
    for (b in bytes) {
        val c = b.toInt() and 0xFF
        val unreserved = (c in 'A'.code..'Z'.code) ||
            (c in 'a'.code..'z'.code) ||
            (c in '0'.code..'9'.code) ||
            c == '-'.code || c == '_'.code || c == '.'.code || c == '~'.code
        if (unreserved) {
            sb.append(c.toChar())
        } else {
            sb.append('%')
            sb.append(HexChars[c ushr 4])
            sb.append(HexChars[c and 0x0F])
        }
    }
    return sb.toString()
}

private fun decodePercentEncoded(input: String): String {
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
        val chBytes = input[i].toString().encodeToByteArray()
        for (b in chBytes) out.add(b)
        i++
    }
    return out.toByteArray().decodeToString()
}
