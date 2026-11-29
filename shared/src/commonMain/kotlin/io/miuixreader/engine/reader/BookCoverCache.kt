package io.miuixreader.engine.reader

import androidx.compose.ui.graphics.ImageBitmap
import io.miuixreader.engine.epub.EpubParser
import io.miuixreader.model.BookFormat
import io.miuixreader.model.LocalBook
import io.miuixreader.platform.PlatformBridge

/**
 * Lightweight in-memory cover bitmap cache for EPUB embedded covers and PDF Page-1 thumbnails.
 * Caches null misses too so coverless books never re-scan disk on recomposition.
 */
object BookCoverCache {
    private val cache = LinkedHashMap<String, ImageBitmap?>()

    fun getIfChecked(bookId: String): Pair<Boolean, ImageBitmap?> =
        if (bookId in cache) true to cache[bookId] else false to null

    fun getBitmap(bookId: String): ImageBitmap? = cache[bookId]

    fun loadOrGetBlocking(book: LocalBook): ImageBitmap? {
        if (book.id in cache) return cache[book.id]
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
