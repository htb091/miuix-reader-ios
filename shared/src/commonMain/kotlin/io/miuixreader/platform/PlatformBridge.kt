package io.miuixreader.platform

import androidx.compose.ui.graphics.ImageBitmap
import io.miuixreader.model.BookFormat

data class ImportedBookFile(
    val fileName: String,
    val filePath: String,
    val format: BookFormat,
    val textPreview: String? = null,
)

data class WebDavHttpResponse(
    val statusCode: Int,
    val body: ByteArray? = null,
    val errorMessage: String? = null,
)

data class PdfOutlineEntry(
    val title: String,
    val pageIndex: Int,
    val depth: Int = 0,
)

data class PdfDocumentInfo(
    val pageCount: Int,
    val outline: List<PdfOutlineEntry>,
)

expect object PlatformBridge {
    fun pickLocalBook(onPicked: (ImportedBookFile?) -> Unit)
    fun scanSandboxBooks(): List<ImportedBookFile>
    fun readTxtFile(filePath: String): String?
    fun readLocalFileBytes(filePath: String): ByteArray?
    fun writeLocalBookFile(fileName: String, bytes: ByteArray): ImportedBookFile?
    fun deleteLocalFile(filePath: String): Boolean
    fun importExternalUrl(urlString: String): ImportedBookFile?
    fun setOpenInListener(listener: ((ImportedBookFile) -> Unit)?)
    fun updateStatusBarStyle(darkIcons: Boolean)
    fun hapticLight()
    fun hapticMedium()
    fun saveString(key: String, value: String)
    fun loadString(key: String): String?
    fun currentTimeMillis(): Long
    fun decodeImageBitmap(bytes: ByteArray): ImageBitmap?
    fun renderPdfCoverThumbnail(filePath: String, maxWidthPx: Int = 300): ByteArray?
    fun inspectPdfDocument(filePath: String): PdfDocumentInfo?
    fun webDavRequest(
        method: String,
        urlString: String,
        authHeader: String,
        body: ByteArray? = null,
        contentType: String? = null,
        extraHeaders: Map<String, String> = emptyMap(),
        onResult: (WebDavHttpResponse) -> Unit,
    )
}
