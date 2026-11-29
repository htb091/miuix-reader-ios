package io.miuixreader.engine.sync

import io.miuixreader.model.LegadoBookProgress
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

    fun rootUrl(): String {
        val base = serverUrl.trim().ifBlank { "https://dav.jianguoyun.com/dav/" }
            .let { if (it.endsWith("/")) it else "$it/" }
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
    data class Pulled(val progress: LegadoBookProgress) : SingleSyncResult
    data class Pushed(val progress: LegadoBookProgress) : SingleSyncResult
    data object UpToDate : SingleSyncResult
    data class Error(val message: String) : SingleSyncResult
}

data class BatchSyncResult(
    val pulled: Map<String, LegadoBookProgress>,
    val pushedCount: Int,
    val upToDateCount: Int,
    val failedCount: Int,
    val errorMessage: String? = null,
)

data class RemoteWebDavBook(
    val fileName: String,
    val downloadUrl: String,
)

/**
 * Native iOS WebDAV Sync Engine compatible with HapeLee/legado-with-MD3:
 * - Syncs ONLY `<subDir>/bookProgress/<name>_<author>.json` (timestamp-based bidirectional merge)
 *   and optional local book files in `<subDir>/books/`.
 * - Strictly NEVER modifies Android `bookshelf.json` or `bookSource.json`.
 */
object WebDavSyncEngine {

    private val syncJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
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
        val baseUrl = config.serverUrl.trim().let { if (it.endsWith("/")) it else "$it/" }
        val check = request(
            method = "PROPFIND",
            url = baseUrl,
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

        // Create root sub-directory and standard Legado folders (405/409/201/200 all mean OK)
        ensureDir(config.rootUrl(), config)
        ensureDir(config.bookProgressDirUrl(), config)
        ensureDir(config.booksDirUrl(), config)

        return Result.success("连接成功，已就绪：${config.rootUrl()}")
    }

    private suspend fun ensureDir(dirUrl: String, config: WebDavConfig) {
        val resp = request(method = "MKCOL", url = dirUrl, config = config)
        // 201 Created, 405 Method Not Allowed (already exists), 409 Conflict (already exists/parent)
        if (resp.statusCode == 409) {
            // Try creating parent first if nested
            request(method = "MKCOL", url = config.rootUrl(), config = config)
            request(method = "MKCOL", url = dirUrl, config = config)
        }
    }

    /**
     * Exact Legado `AppWebDav.getProgressFileName` sanitization:
     * replaces reserved path characters in `<name>_<author>` and appends `.json`.
     */
    fun progressFileName(name: String, author: String): String {
        val raw = "${name}_${author}"
        val sanitized = raw.replace(Regex("""[\\/:*?"<>|#%&]"""), "_")
        return "$sanitized.json"
    }

    private fun progressFileUrl(config: WebDavConfig, name: String, author: String): String {
        val fileName = progressFileName(name, author)
        return config.bookProgressDirUrl() + encodePathSegment(fileName)
    }

    /**
     * Bidirectional timestamp-based single-book progress sync aligned with HapeLee/legado-with-MD3.
     */
    suspend fun syncBookProgress(config: WebDavConfig, book: LocalBook): SingleSyncResult {
        if (!config.isConfigured) {
            return SingleSyncResult.Error("尚未配置 WebDAV 账号密码，请前往「设置」配置")
        }
        val url = progressFileUrl(config, book.name, book.author)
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

        val localProgress = book.toLegadoProgress()

        if (remoteProgress != null) {
            val remoteIsNewer = when {
                remoteProgress.durChapterTime > localProgress.durChapterTime -> true
                remoteProgress.durChapterTime < localProgress.durChapterTime -> false
                remoteProgress.durChapterIndex != localProgress.durChapterIndex ->
                    remoteProgress.durChapterIndex > localProgress.durChapterIndex
                else -> remoteProgress.durChapterPos > localProgress.durChapterPos
            }
            val samePosition = remoteProgress.durChapterIndex == localProgress.durChapterIndex &&
                remoteProgress.durChapterPos == localProgress.durChapterPos

            if (samePosition && remoteProgress.durChapterTime >= localProgress.durChapterTime) {
                return SingleSyncResult.UpToDate
            }
            if (remoteIsNewer) {
                return SingleSyncResult.Pulled(remoteProgress)
            }
        }

        // Local is newer (or remote doesn't exist yet): ensure dir & PUT JSON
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
            SingleSyncResult.Pushed(localProgress)
        } else {
            SingleSyncResult.Error("上传进度失败 (HTTP ${putResp.statusCode})")
        }
    }

    /**
     * Syncs all books on the bookshelf bidirectionally against `<subDir>/bookProgress/`.
     */
    suspend fun syncAllBooks(config: WebDavConfig, books: List<LocalBook>): BatchSyncResult {
        if (!config.isConfigured) {
            return BatchSyncResult(emptyMap(), 0, 0, 0, "尚未配置 WebDAV")
        }
        val prep = testAndPrepare(config)
        if (prep.isFailure) {
            return BatchSyncResult(emptyMap(), 0, 0, books.size, prep.exceptionOrNull()?.message)
        }

        val pulled = mutableMapOf<String, LegadoBookProgress>()
        var pushed = 0
        var upToDate = 0
        var failed = 0
        var firstError: String? = null

        for (book in books) {
            when (val res = syncBookProgress(config, book)) {
                is SingleSyncResult.Pulled -> pulled[book.id] = res.progress
                is SingleSyncResult.Pushed -> pushed++
                SingleSyncResult.UpToDate -> upToDate++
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
            errorMessage = firstError,
        )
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

        val propfindBody = """<?xml version="1.0" encoding="utf-8"?>
<d:propfind xmlns:d="DAV:"><d:prop><d:displayname/></d:prop></d:propfind>""".encodeToByteArray()

        val resp = request(
            method = "PROPFIND",
            url = config.booksDirUrl(),
            config = config,
            body = propfindBody,
            contentType = "application/xml; charset=utf-8",
            extraHeaders = mapOf("Depth" to "1"),
        )
        if (resp.errorMessage != null) {
            return Result.failure(IllegalStateException("读取云端书库失败：${resp.errorMessage}"))
        }
        if (resp.statusCode !in 200..299) {
            return Result.failure(IllegalStateException("无法读取云端 books 目录 (HTTP ${resp.statusCode})"))
        }
        val xml = resp.body?.decodeToString().orEmpty()
        val hrefRegex = Regex("""<(?:[a-zA-Z0-9_-]+:)?href[^>]*>([^<]+)</(?:[a-zA-Z0-9_-]+:)?href>""", RegexOption.IGNORE_CASE)
        val found = mutableListOf<RemoteWebDavBook>()
        val seen = mutableSetOf<String>()

        for (match in hrefRegex.findAll(xml)) {
            val rawHref = match.groupValues[1].trim()
            if (rawHref.endsWith("/")) continue
            val segment = rawHref.substringAfterLast('/')
            val decodedName = decodePercentEncoded(segment)
            val lower = decodedName.lowercase()
            if (lower.endsWith(".txt") || lower.endsWith(".epub") || lower.endsWith(".pdf")) {
                if (seen.add(decodedName)) {
                    found.add(
                        RemoteWebDavBook(
                            fileName = decodedName,
                            downloadUrl = config.booksDirUrl() + encodePathSegment(decodedName),
                        ),
                    )
                }
            }
        }
        return Result.success(found.sortedBy { it.fileName.lowercase() })
    }

    /**
     * Downloads a book file from `<subDir>/books/` into local iOS `Documents/books/`.
     */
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

    /**
     * Uploads a local book file to Legado's `<subDir>/books/` folder.
     */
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
