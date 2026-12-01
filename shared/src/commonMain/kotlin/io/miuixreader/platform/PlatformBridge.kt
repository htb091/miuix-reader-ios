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

data class HttpTextResponse(
    val statusCode: Int,
    val finalUrl: String = "",
    val bodyText: String = "",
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
    fun loadBundledResourceBytes(name: String, ext: String = "png"): ByteArray?
    fun renderPdfCoverThumbnail(filePath: String, maxWidthPx: Int = 300): ByteArray?
    fun inspectPdfDocument(filePath: String): PdfDocumentInfo?
    fun pickTextDocument(onPicked: (String?) -> Unit)
    fun pickBinaryDocument(onPicked: (fileName: String?, bytes: ByteArray?) -> Unit)
    fun pickCoverImage(onPicked: (ByteArray?) -> Unit)
    fun saveAppDataFile(relativePath: String, content: String): Boolean
    fun readAppDataFile(relativePath: String): String?
    fun saveAppDataBytes(relativePath: String, bytes: ByteArray): Boolean
    fun readAppDataBytes(relativePath: String): ByteArray?
    fun deleteAppDataFile(relativePath: String): Boolean
    fun setAppBackgroundListener(listener: (() -> Unit)?)
    fun listSystemTtsVoicesJson(): String
    fun ttsSpeakSystem(
        text: String,
        voiceId: String,
        rate: Float,
        pitch: Float,
        volume: Float,
        onDone: (Boolean) -> Unit,
    )
    fun ttsPlayAudioBytes(
        audioBytes: ByteArray,
        rate: Float,
        volume: Float,
        onDone: (Boolean) -> Unit,
    )
    fun ttsPause()
    fun ttsResume()
    fun ttsStop()
    fun ttsUpdateNowPlaying(title: String, subtitle: String, isPlaying: Boolean)
    fun setTtsRemoteCommandListener(listener: ((String) -> Unit)?)
    fun httpRequestBytes(
        method: String,
        urlString: String,
        headers: Map<String, String> = emptyMap(),
        body: String? = null,
        timeoutSeconds: Double = 15.0,
        onResult: (WebDavHttpResponse) -> Unit,
    )
    fun httpGetBytes(
        urlString: String,
        headers: Map<String, String> = emptyMap(),
        timeoutSeconds: Double = 12.0,
        onResult: (ByteArray?) -> Unit,
    )
    fun evaluateLegadoJs(
        script: String,
        result: String,
        baseUrl: String,
        sourceUrl: String,
        key: String = "",
        page: Int = 1,
        ruleLookup: (String, String) -> String = { _, _ -> "" },
    ): String?
    fun httpRequest(
        method: String,
        urlString: String,
        headers: Map<String, String> = emptyMap(),
        body: String? = null,
        charsetHint: String? = null,
        timeoutSeconds: Double = 15.0,
        onResult: (HttpTextResponse) -> Unit,
    )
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
