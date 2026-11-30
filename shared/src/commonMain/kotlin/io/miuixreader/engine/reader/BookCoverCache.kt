package io.miuixreader.engine.reader

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import io.miuixreader.engine.epub.EpubParser
import io.miuixreader.model.BookFormat
import io.miuixreader.model.LocalBook
import io.miuixreader.platform.PlatformBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/**
 * Unified cover bitmap cache supporting:
 * 1. User-customized book covers (from Photos or chosen book source cover) persisted on disk.
 * 2. Online book source cover images (downloaded & disk/memory cached for Search, Detail & Bookshelf).
 * 3. Embedded EPUB covers & PDF Page-1 thumbnails.
 */
object BookCoverCache {
    private val cache = LinkedHashMap<String, ImageBitmap?>()
    private val remoteCache = LinkedHashMap<String, ImageBitmap?>()
    private const val MAX_REMOTE_MEM_ENTRIES = 120

    var version by mutableIntStateOf(0)
        private set

    private fun safeKey(raw: String): String {
        var h = 2166136261u
        for (b in raw.encodeToByteArray()) {
            h = (h xor b.toUByte().toUInt()) * 16777619u
        }
        return h.toString(16)
    }

    private fun customPath(bookId: String): String = "covers/custom_${safeKey(bookId)}.img"
    private fun remotePath(url: String): String = "covers/url_${safeKey(url)}.img"

    fun getIfChecked(bookId: String): Pair<Boolean, ImageBitmap?> =
        if (bookId in cache) true to cache[bookId] else false to null

    fun getBitmap(bookId: String): ImageBitmap? = cache[bookId]

    private fun normalizeCoverUrl(url: String?): String? {
        val raw = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return when {
            raw.startsWith("//") -> "https:$raw"
            raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true) -> raw
            else -> null
        }
    }

    fun getCachedRemoteBitmap(url: String?): ImageBitmap? {
        val clean = normalizeCoverUrl(url) ?: return null
        return remoteCache[clean]
    }

    fun hasCustomCover(bookId: String): Boolean =
        PlatformBridge.readAppDataBytes(customPath(bookId)) != null

    fun setCustomCoverBytes(bookId: String, bytes: ByteArray): ImageBitmap? {
        val decoded = PlatformBridge.decodeImageBitmap(bytes) ?: return null
        PlatformBridge.saveAppDataBytes(customPath(bookId), bytes)
        cache[bookId] = decoded
        version++
        return decoded
    }

    fun clearCustomCover(bookId: String) {
        PlatformBridge.deleteAppDataFile(customPath(bookId))
        cache.remove(bookId)
        version++
    }

    fun invalidateBook(bookId: String) {
        cache.remove(bookId)
        version++
    }

    /**
     * Downloads raw cover image bytes (trying Referer first, then fallback without Referer if CDN rejects it).
     */
    suspend fun downloadRemoteCoverBytes(url: String?, referer: String? = null): ByteArray? {
        val clean = normalizeCoverUrl(url) ?: return null
        suspend fun fetchOnce(headers: Map<String, String>): ByteArray? =
            suspendCancellableCoroutine { cont ->
                PlatformBridge.httpGetBytes(
                    urlString = clean,
                    headers = headers,
                    timeoutSeconds = 12.0,
                    onResult = { data ->
                        if (cont.isActive) cont.resume(data)
                    },
                )
            }
        val firstHeaders = if (!referer.isNullOrBlank()) mapOf("Referer" to referer) else emptyMap()
        val first = fetchOnce(firstHeaders)
        if (first != null && first.size in 128..(5 * 1024 * 1024)) return first
        if (firstHeaders.isNotEmpty()) {
            val second = fetchOnce(emptyMap())
            if (second != null && second.size in 128..(5 * 1024 * 1024)) return second
        }
        return null
    }

    /**
     * Downloads (or reads from disk/memory cache) an online book cover image.
     */
    suspend fun loadRemoteCover(
        url: String?,
        referer: String? = null,
        forceRetry: Boolean = false,
    ): ImageBitmap? {
        val clean = normalizeCoverUrl(url) ?: return null
        if (!forceRetry && clean in remoteCache) return remoteCache[clean]
        if (forceRetry) remoteCache.remove(clean)

        // 1. Check disk cache first (instant!)
        if (!forceRetry) {
            val diskDecoded = withContext(Dispatchers.Default) {
                PlatformBridge.readAppDataBytes(remotePath(clean))?.let { PlatformBridge.decodeImageBitmap(it) }
            }
            if (diskDecoded != null) {
                putRemoteMemory(clean, diskDecoded)
                return diskDecoded
            }
        }

        // 2. Fetch over HTTP (with automatic Referer-fallback retry!)
        val bytes = downloadRemoteCoverBytes(clean, referer)
        val decoded = withContext(Dispatchers.Default) {
            if (bytes != null) {
                val bmp = PlatformBridge.decodeImageBitmap(bytes)
                if (bmp != null) {
                    PlatformBridge.saveAppDataBytes(remotePath(clean), bytes)
                }
                bmp
            } else {
                null
            }
        }
        putRemoteMemory(clean, decoded)
        return decoded
    }

    private fun putRemoteMemory(url: String, bmp: ImageBitmap?) {
        if (remoteCache.size >= MAX_REMOTE_MEM_ENTRIES && url !in remoteCache) {
            val oldest = remoteCache.keys.firstOrNull()
            if (oldest != null) remoteCache.remove(oldest)
        }
        remoteCache[url] = bmp
    }

    /**
     * Loads the best cover for a shelf book:
     * Custom Cover -> Online Book Source Cover -> Embedded EPUB / PDF Cover.
     */
    suspend fun loadBookCover(book: LocalBook): ImageBitmap? {
        if (book.id in cache) return cache[book.id]

        // 1. Check user-customized cover first
        val customDecoded = withContext(Dispatchers.Default) {
            PlatformBridge.readAppDataBytes(customPath(book.id))?.let { PlatformBridge.decodeImageBitmap(it) }
        }
        if (customDecoded != null) {
            cache[book.id] = customDecoded
            return customDecoded
        }

        // 2. Check remote online book cover URL (supports https://, http://, and // protocol-relative!)
        val remoteUrl = normalizeCoverUrl(book.coverUrl)
        if (remoteUrl != null) {
            val remoteBmp = loadRemoteCover(remoteUrl, referer = book.originSourceUrl)
            if (remoteBmp != null) {
                cache[book.id] = remoteBmp
                return remoteBmp
            }
        }

        // 3. Fallback to embedded EPUB / PDF cover
        val embedded = withContext(Dispatchers.Default) { loadOrGetBlocking(book) }
        cache[book.id] = embedded
        return embedded
    }

    fun loadOrGetBlocking(book: LocalBook): ImageBitmap? {
        if (book.id in cache) return cache[book.id]

        val customBytes = PlatformBridge.readAppDataBytes(customPath(book.id))
        if (customBytes != null) {
            val decoded = PlatformBridge.decodeImageBitmap(customBytes)
            if (decoded != null) {
                cache[book.id] = decoded
                return decoded
            }
        }

        val path = book.filePath
        if (path == null || book.format == BookFormat.TXT) {
            cache[book.id] = null
            return null
        }

        val imageBytes: ByteArray? = when (book.format) {
            BookFormat.EPUB -> runCatching {
                val epubBytes = PlatformBridge.readLocalFileBytes(path) ?: return@runCatching null
                EpubParser.extractMetadataAndCover(epubBytes)?.coverBytes
            }.getOrNull()

            BookFormat.PDF -> runCatching {
                PlatformBridge.renderPdfCoverThumbnail(path, maxWidthPx = 300)
            }.getOrNull()

            BookFormat.TXT -> null
        }

        val decoded = imageBytes?.let { PlatformBridge.decodeImageBitmap(it) }
        cache[book.id] = decoded
        return decoded
    }
}
