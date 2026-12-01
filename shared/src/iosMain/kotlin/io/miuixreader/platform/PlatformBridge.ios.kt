@file:OptIn(ExperimentalForeignApi::class)

package io.miuixreader.platform

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import io.miuixreader.model.BookFormat
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import org.jetbrains.skia.Image as SkiaImage
import platform.CoreFoundation.CFStringConvertEncodingToNSStringEncoding
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSBundle
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSISOLatin1StringEncoding
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSURLSession
import platform.Foundation.NSUTF16StringEncoding
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUserDefaults
import platform.Foundation.NSUserDomainMask
import platform.Foundation.base64EncodedStringWithOptions
import platform.Foundation.create
import platform.Foundation.dataTaskWithRequest
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.setHTTPBody
import platform.Foundation.setHTTPMethod
import platform.Foundation.setValue
import platform.Foundation.timeIntervalSince1970
import platform.Foundation.writeToFile
import platform.PDFKit.PDFDocument
import platform.PDFKit.PDFOutline
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidEnterBackgroundNotification
import platform.UIKit.UIApplicationWillResignActiveNotification
import platform.UIKit.UIBackgroundTaskIdentifier
import platform.UIKit.UIBackgroundTaskInvalid
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.UIKit.UIImagePickerController
import platform.UIKit.UIImagePickerControllerDelegateProtocol
import platform.UIKit.UIImagePickerControllerOriginalImage
import platform.UIKit.UIImagePickerControllerSourceType
import platform.UIKit.UIImpactFeedbackGenerator
import platform.UIKit.UIImpactFeedbackStyle
import platform.UIKit.UINavigationControllerDelegateProtocol
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import platform.UniformTypeIdentifiers.UTType
import platform.UniformTypeIdentifiers.UTTypeData
import platform.UniformTypeIdentifiers.UTTypeJSON
import platform.UniformTypeIdentifiers.UTTypePDF
import platform.UniformTypeIdentifiers.UTTypePlainText
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import platform.posix.memcpy

actual object PlatformBridge {

    // Strong reference prevents GC while UIDocumentPickerViewController / UIImagePickerController holds a weak delegate
    private var activePickerDelegate: NSObject? = null
    private var openInListener: ((ImportedBookFile) -> Unit)? = null
    private var statusBarStyleHandler: ((Boolean) -> Unit)? = null
    private var lastDarkIcons: Boolean = true
    private var jsEvaluator: ((String, String, String, String, String, String, (String, String) -> String) -> String?)? = null
    private var bgListener: (() -> Unit)? = null
    private var bgObserversInstalled: Boolean = false
    private var lastBgFireMs: Long = 0L

    // Native Swift AVFoundation + MediaPlayer TTS bridge callbacks
    private var ttsListVoicesFn: (() -> String)? = null
    private var ttsSpeakSystemFn: ((String, String, String, String, String, (Boolean) -> Unit) -> Unit)? = null
    private var ttsPlayAudioBase64Fn: ((String, String, String, (Boolean) -> Unit) -> Unit)? = null
    private var ttsControlFn: ((String) -> Unit)? = null
    private var ttsNowPlayingFn: ((String, String, Boolean) -> Unit)? = null
    private var ttsRemoteCommandListener: ((String) -> Unit)? = null

    fun setTtsBridge(
        listVoices: () -> String,
        speakSystem: (String, String, String, String, String, (Boolean) -> Unit) -> Unit,
        playAudioBase64: (String, String, String, (Boolean) -> Unit) -> Unit,
        control: (String) -> Unit,
        updateNowPlaying: (String, String, Boolean) -> Unit,
    ) {
        ttsListVoicesFn = listVoices
        ttsSpeakSystemFn = speakSystem
        ttsPlayAudioBase64Fn = playAudioBase64
        ttsControlFn = control
        ttsNowPlayingFn = updateNowPlaying
    }

    fun notifyTtsRemoteCommand(command: String) {
        dispatch_async(dispatch_get_main_queue()) {
            ttsRemoteCommandListener?.invoke(command)
        }
    }

    actual fun setAppBackgroundListener(listener: (() -> Unit)?) {
        bgListener = listener
        if (listener != null && !bgObserversInstalled) {
            bgObserversInstalled = true
            val center = NSNotificationCenter.defaultCenter
            val trigger: () -> Unit = {
                val now = currentTimeMillis()
                // Debounce resignActive + didEnterBackground pair fired ~50ms apart
                if (now - lastBgFireMs >= 1500L) {
                    lastBgFireMs = now
                    val app = UIApplication.sharedApplication
                    var bgTaskId: UIBackgroundTaskIdentifier = UIBackgroundTaskInvalid
                    bgTaskId = app.beginBackgroundTaskWithExpirationHandler {
                        if (bgTaskId != UIBackgroundTaskInvalid) {
                            app.endBackgroundTask(bgTaskId)
                            bgTaskId = UIBackgroundTaskInvalid
                        }
                    }
                    runCatching { bgListener?.invoke() }
                    if (bgTaskId != UIBackgroundTaskInvalid) {
                        val taskToEnd = bgTaskId
                        // Give WebDAV PUT up to 10s before releasing background task
                        platform.darwin.dispatch_after(
                            platform.darwin.dispatch_time(0uL, 10_000_000_000L),
                            dispatch_get_main_queue(),
                        ) {
                            app.endBackgroundTask(taskToEnd)
                        }
                    }
                }
            }
            center.addObserverForName(
                name = UIApplicationWillResignActiveNotification,
                `object` = null,
                queue = null,
            ) { _ -> trigger() }
            center.addObserverForName(
                name = UIApplicationDidEnterBackgroundNotification,
                `object` = null,
                queue = null,
            ) { _ -> trigger() }
        }
    }

    fun setJsEvaluator(
        handler: ((String, String, String, String, String, String, (String, String) -> String) -> String?)?,
    ) {
        jsEvaluator = handler
    }

    actual fun evaluateLegadoJs(
        script: String,
        result: String,
        baseUrl: String,
        sourceUrl: String,
        key: String,
        page: Int,
        ruleLookup: (String, String) -> String,
    ): String? = runCatching {
        jsEvaluator?.invoke(script, result, baseUrl, sourceUrl, key, page.toString(), ruleLookup)
    }.getOrNull()

    fun setStatusBarStyleHandler(handler: ((Boolean) -> Unit)?) {
        statusBarStyleHandler = handler
        handler?.invoke(lastDarkIcons)
    }

    actual fun updateStatusBarStyle(darkIcons: Boolean) {
        lastDarkIcons = darkIcons
        dispatch_async(dispatch_get_main_queue()) {
            statusBarStyleHandler?.invoke(darkIcons)
        }
    }

    actual fun setOpenInListener(listener: ((ImportedBookFile) -> Unit)?) {
        openInListener = listener
    }

    fun notifyOpenInUrl(urlString: String) {
        val imported = importExternalUrl(urlString) ?: return
        openInListener?.invoke(imported)
    }

    actual fun pickLocalBook(onPicked: (ImportedBookFile?) -> Unit) {
        dispatch_async(dispatch_get_main_queue()) {
            val presenter = topViewController()
            if (presenter == null) {
                onPicked(null)
                return@dispatch_async
            }

            val types = mutableListOf<UTType>(UTTypePlainText, UTTypePDF)
            UTType.typeWithIdentifier("org.idpf.epub-container")?.let { types.add(it) }

            val picker = UIDocumentPickerViewController(
                forOpeningContentTypes = types,
                asCopy = true,
            )
            picker.allowsMultipleSelection = false

            val delegate = object : NSObject(), UIDocumentPickerDelegateProtocol {
                override fun documentPicker(
                    controller: UIDocumentPickerViewController,
                    didPickDocumentsAtURLs: List<*>,
                ) {
                    activePickerDelegate = null
                    val url = didPickDocumentsAtURLs.firstOrNull() as? NSURL
                    val imported = url?.let { copyIntoBooksDirectory(it) }
                    onPicked(imported)
                }

                override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
                    activePickerDelegate = null
                    onPicked(null)
                }
            }

            activePickerDelegate = delegate
            picker.delegate = delegate
            presenter.presentViewController(picker, animated = true, completion = null)
        }
    }

    actual fun scanSandboxBooks(): List<ImportedBookFile> {
        val booksDir = ensureBooksDirectory() ?: return emptyList()
        val fm = NSFileManager.defaultManager
        val items = fm.contentsOfDirectoryAtPath(booksDir, error = null) ?: return emptyList()

        return items.mapNotNull { entry ->
            val fileName = entry as? String ?: return@mapNotNull null
            val format = detectFormat(fileName) ?: return@mapNotNull null
            ImportedBookFile(
                fileName = fileName,
                filePath = "$booksDir/$fileName",
                format = format,
            )
        }.sortedBy { it.fileName.lowercase() }
    }

    actual fun readTxtFile(filePath: String): String? {
        val data = NSData.dataWithContentsOfFile(filePath) ?: return null
        return decodeTextData(data)
    }

    actual fun readLocalFileBytes(filePath: String): ByteArray? {
        val data = NSData.dataWithContentsOfFile(filePath) ?: return null
        return nsDataToByteArray(data)
    }

    actual fun writeLocalBookFile(fileName: String, bytes: ByteArray): ImportedBookFile? {
        val format = detectFormat(fileName) ?: return null
        val booksDir = ensureBooksDirectory() ?: return null
        val safeName = fileName.replace("/", "_").replace("\\", "_")
        val destPath = "$booksDir/$safeName"
        val nsData = byteArrayToNsData(bytes)
        val ok = nsData.writeToFile(destPath, atomically = true)
        return if (ok) {
            ImportedBookFile(
                fileName = safeName,
                filePath = destPath,
                format = format,
            )
        } else {
            null
        }
    }

    actual fun deleteLocalFile(filePath: String): Boolean {
        val fm = NSFileManager.defaultManager
        return if (fm.fileExistsAtPath(filePath)) {
            fm.removeItemAtPath(filePath, error = null)
        } else {
            false
        }
    }

    actual fun hapticLight() {
        dispatch_async(dispatch_get_main_queue()) {
            val generator = UIImpactFeedbackGenerator(style = UIImpactFeedbackStyle.UIImpactFeedbackStyleLight)
            generator.prepare()
            generator.impactOccurred()
        }
    }

    actual fun hapticMedium() {
        dispatch_async(dispatch_get_main_queue()) {
            val generator = UIImpactFeedbackGenerator(style = UIImpactFeedbackStyle.UIImpactFeedbackStyleMedium)
            generator.prepare()
            generator.impactOccurred()
        }
    }

    actual fun importExternalUrl(urlString: String): ImportedBookFile? {
        val url = NSURL.URLWithString(urlString) ?: NSURL.fileURLWithPath(urlString)
        return copyIntoBooksDirectory(url)
    }

    actual fun saveString(key: String, value: String) {
        NSUserDefaults.standardUserDefaults.setObject(value, forKey = key)
    }

    actual fun loadString(key: String): String? =
        NSUserDefaults.standardUserDefaults.stringForKey(key)

    actual fun currentTimeMillis(): Long = (NSDate().timeIntervalSince1970 * 1000.0).toLong()

    actual fun decodeImageBitmap(bytes: ByteArray): ImageBitmap? = runCatching {
        SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap()
    }.getOrNull()

    actual fun loadBundledResourceBytes(name: String, ext: String): ByteArray? = runCatching {
        val path = NSBundle.mainBundle.pathForResource(name, ofType = ext) ?: return@runCatching null
        val data = NSData.dataWithContentsOfFile(path) ?: return@runCatching null
        nsDataToByteArray(data)
    }.getOrNull()

    actual fun renderPdfCoverThumbnail(filePath: String, maxWidthPx: Int): ByteArray? = runCatching {
        val url = NSURL.fileURLWithPath(filePath)
        val doc = PDFDocument(uRL = url)
        if (doc.pageCount.toInt() <= 0) return@runCatching null
        val page = doc.pageAtIndex(0uL) ?: return@runCatching null
        val w = maxWidthPx.toDouble().coerceIn(120.0, 600.0)
        val h = w / 0.69
        // forBox = 1L corresponds to kPDFDisplayBoxCropBox
        val img = page.thumbnailOfSize(CGSizeMake(w, h), forBox = 1L)
        val jpegData = UIImageJPEGRepresentation(img, 0.82) ?: return@runCatching null
        nsDataToByteArray(jpegData)
    }.getOrNull()

    actual fun inspectPdfDocument(filePath: String): PdfDocumentInfo? = runCatching {
        val url = NSURL.fileURLWithPath(filePath)
        val doc = PDFDocument(uRL = url)
        val count = doc.pageCount.toInt()
        if (count <= 0) return@runCatching null
        val outlineEntries = mutableListOf<PdfOutlineEntry>()
        fun walk(node: PDFOutline, depth: Int) {
            val childCount = node.numberOfChildren.toInt()
            for (i in 0 until childCount) {
                if (outlineEntries.size >= 300) return
                val child = node.childAtIndex(i.toULong()) ?: continue
                val label = child.label?.trim().orEmpty()
                val destPage = child.destination?.page
                val pageIdx = if (destPage != null) doc.indexForPage(destPage).toInt() else -1
                if (label.isNotBlank() && pageIdx in 0 until count) {
                    outlineEntries.add(PdfOutlineEntry(title = label, pageIndex = pageIdx, depth = depth))
                }
                if (depth < 2) {
                    walk(child, depth + 1)
                }
            }
        }
        doc.outlineRoot?.let { walk(it, 0) }
        PdfDocumentInfo(pageCount = count, outline = outlineEntries)
    }.getOrNull()

    actual fun pickTextDocument(onPicked: (String?) -> Unit) {
        dispatch_async(dispatch_get_main_queue()) {
            val presenter = topViewController()
            if (presenter == null) {
                onPicked(null)
                return@dispatch_async
            }
            val types = listOf<UTType>(UTTypeJSON, UTTypePlainText)
            val picker = UIDocumentPickerViewController(
                forOpeningContentTypes = types,
                asCopy = true,
            )
            picker.allowsMultipleSelection = false

            val delegate = object : NSObject(), UIDocumentPickerDelegateProtocol {
                override fun documentPicker(
                    controller: UIDocumentPickerViewController,
                    didPickDocumentsAtURLs: List<*>,
                ) {
                    activePickerDelegate = null
                    val url = didPickDocumentsAtURLs.firstOrNull() as? NSURL
                    val text = url?.let { pickedUrl ->
                        val accessed = pickedUrl.startAccessingSecurityScopedResource()
                        try {
                            val p = pickedUrl.path
                            if (p != null) {
                                NSData.dataWithContentsOfFile(p)?.let { decodeTextData(it) }
                            } else {
                                null
                            }
                        } finally {
                            if (accessed) pickedUrl.stopAccessingSecurityScopedResource()
                        }
                    }
                    onPicked(text)
                }

                override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
                    activePickerDelegate = null
                    onPicked(null)
                }
            }
            activePickerDelegate = delegate
            picker.delegate = delegate
            presenter.presentViewController(picker, animated = true, completion = null)
        }
    }

    actual fun saveAppDataFile(relativePath: String, content: String): Boolean {
        val fm = NSFileManager.defaultManager
        val docsUrl = fm.URLsForDirectory(NSDocumentDirectory, inDomains = NSUserDomainMask)
            .firstOrNull() as? NSURL ?: return false
        val docsPath = docsUrl.path ?: return false
        val cleanRel = relativePath.replace('\\', '/').trimStart('/')
        val fullPath = "$docsPath/miuix_data/$cleanRel"
        val parentDir = fullPath.substringBeforeLast('/', "")
        if (parentDir.isNotEmpty() && !fm.fileExistsAtPath(parentDir)) {
            fm.createDirectoryAtPath(
                path = parentDir,
                withIntermediateDirectories = true,
                attributes = null,
                error = null,
            )
        }
        val nsData = byteArrayToNsData(content.encodeToByteArray())
        return nsData.writeToFile(fullPath, atomically = true)
    }

    actual fun readAppDataFile(relativePath: String): String? {
        val fm = NSFileManager.defaultManager
        val docsUrl = fm.URLsForDirectory(NSDocumentDirectory, inDomains = NSUserDomainMask)
            .firstOrNull() as? NSURL ?: return null
        val docsPath = docsUrl.path ?: return null
        val cleanRel = relativePath.replace('\\', '/').trimStart('/')
        val fullPath = "$docsPath/miuix_data/$cleanRel"
        val data = NSData.dataWithContentsOfFile(fullPath) ?: return null
        return decodeTextData(data)
    }

    actual fun saveAppDataBytes(relativePath: String, bytes: ByteArray): Boolean {
        val fm = NSFileManager.defaultManager
        val docsUrl = fm.URLsForDirectory(NSDocumentDirectory, inDomains = NSUserDomainMask)
            .firstOrNull() as? NSURL ?: return false
        val docsPath = docsUrl.path ?: return false
        val cleanRel = relativePath.replace('\\', '/').trimStart('/')
        val fullPath = "$docsPath/miuix_data/$cleanRel"
        val parentDir = fullPath.substringBeforeLast('/', "")
        if (parentDir.isNotEmpty() && !fm.fileExistsAtPath(parentDir)) {
            fm.createDirectoryAtPath(
                path = parentDir,
                withIntermediateDirectories = true,
                attributes = null,
                error = null,
            )
        }
        return byteArrayToNsData(bytes).writeToFile(fullPath, atomically = true)
    }

    actual fun readAppDataBytes(relativePath: String): ByteArray? {
        val fm = NSFileManager.defaultManager
        val docsUrl = fm.URLsForDirectory(NSDocumentDirectory, inDomains = NSUserDomainMask)
            .firstOrNull() as? NSURL ?: return null
        val docsPath = docsUrl.path ?: return null
        val cleanRel = relativePath.replace('\\', '/').trimStart('/')
        val fullPath = "$docsPath/miuix_data/$cleanRel"
        val data = NSData.dataWithContentsOfFile(fullPath) ?: return null
        return nsDataToByteArray(data)
    }

    actual fun deleteAppDataFile(relativePath: String): Boolean {
        val fm = NSFileManager.defaultManager
        val docsUrl = fm.URLsForDirectory(NSDocumentDirectory, inDomains = NSUserDomainMask)
            .firstOrNull() as? NSURL ?: return false
        val docsPath = docsUrl.path ?: return false
        val cleanRel = relativePath.replace('\\', '/').trimStart('/')
        val fullPath = "$docsPath/miuix_data/$cleanRel"
        return if (fm.fileExistsAtPath(fullPath)) {
            fm.removeItemAtPath(fullPath, error = null)
        } else {
            false
        }
    }

    actual fun pickCoverImage(onPicked: (ByteArray?) -> Unit) {
        dispatch_async(dispatch_get_main_queue()) {
            val presenter = topViewController()
            if (presenter == null) {
                onPicked(null)
                return@dispatch_async
            }
            val picker = UIImagePickerController()
            picker.sourceType = UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypePhotoLibrary
            picker.allowsEditing = false

            val delegate = object : NSObject(), UIImagePickerControllerDelegateProtocol, UINavigationControllerDelegateProtocol {
                override fun imagePickerController(
                    picker: UIImagePickerController,
                    didFinishPickingMediaWithInfo: Map<Any?, *>,
                ) {
                    activePickerDelegate = null
                    val img = didFinishPickingMediaWithInfo[UIImagePickerControllerOriginalImage] as? UIImage
                    val bytes = img?.let { UIImageJPEGRepresentation(it, 0.82) }?.let { nsDataToByteArray(it) }
                    picker.dismissViewControllerAnimated(true) {
                        onPicked(bytes)
                    }
                }

                override fun imagePickerControllerDidCancel(picker: UIImagePickerController) {
                    activePickerDelegate = null
                    picker.dismissViewControllerAnimated(true) {
                        onPicked(null)
                    }
                }
            }
            activePickerDelegate = delegate
            picker.delegate = delegate
            presenter.presentViewController(picker, animated = true, completion = null)
        }
    }

    actual fun httpGetBytes(
        urlString: String,
        headers: Map<String, String>,
        timeoutSeconds: Double,
        onResult: (ByteArray?) -> Unit,
    ) {
        val nsUrl = NSURL.URLWithString(urlString)
        if (nsUrl == null) {
            dispatch_async(dispatch_get_main_queue()) { onResult(null) }
            return
        }
        val request = NSMutableURLRequest.requestWithURL(nsUrl)
        request.setHTTPMethod("GET")
        request.setTimeoutInterval(timeoutSeconds.coerceIn(4.0, 20.0))
        var hasUa = false
        headers.forEach { (k, v) ->
            if (k.equals("User-Agent", ignoreCase = true)) hasUa = true
            request.setValue(v, forHTTPHeaderField = k)
        }
        if (!hasUa) {
            request.setValue(
                "Mozilla/5.0 (iPhone; CPU iPhone OS 16_6 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/16.6 Mobile/15E148 Safari/604.1",
                forHTTPHeaderField = "User-Agent",
            )
        }
        val task = NSURLSession.sharedSession.dataTaskWithRequest(request) { data, response, error ->
            val httpResp = response as? NSHTTPURLResponse
            val ok = error == null && httpResp != null && httpResp.statusCode in 200..299 && data != null && data.length > 0uL
            val bytes = if (ok && data != null) nsDataToByteArray(data) else null
            dispatch_async(dispatch_get_main_queue()) {
                onResult(bytes)
            }
        }
        task.resume()
    }

    actual fun httpRequest(
        method: String,
        urlString: String,
        headers: Map<String, String>,
        body: String?,
        charsetHint: String?,
        timeoutSeconds: Double,
        onResult: (HttpTextResponse) -> Unit,
    ) {
        val nsUrl = NSURL.URLWithString(urlString)
        if (nsUrl == null) {
            dispatch_async(dispatch_get_main_queue()) {
                onResult(HttpTextResponse(statusCode = -1, errorMessage = "无效 URL：$urlString"))
            }
            return
        }
        val request = NSMutableURLRequest.requestWithURL(nsUrl)
        request.setHTTPMethod(method.uppercase())
        request.setTimeoutInterval(timeoutSeconds.coerceIn(5.0, 30.0))

        var hasUa = false
        headers.forEach { (k, v) ->
            if (k.equals("User-Agent", ignoreCase = true)) hasUa = true
            request.setValue(v, forHTTPHeaderField = k)
        }
        if (!hasUa) {
            request.setValue(
                "Mozilla/5.0 (iPhone; CPU iPhone OS 16_6 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/16.6 Mobile/15E148 Safari/604.1",
                forHTTPHeaderField = "User-Agent",
            )
        }
        if (body != null) {
            request.setHTTPBody(byteArrayToNsData(body.encodeToByteArray()))
        }

        val task = NSURLSession.sharedSession.dataTaskWithRequest(request) { data, response, error ->
            val result = if (error != null) {
                HttpTextResponse(
                    statusCode = -1,
                    finalUrl = urlString,
                    errorMessage = error.localizedDescription,
                )
            } else {
                val httpResp = response as? NSHTTPURLResponse
                val code = httpResp?.statusCode?.toInt() ?: -1
                val finalUrl = httpResp?.URL?.absoluteString ?: urlString
                val respCharset = charsetHint ?: httpResp?.textEncodingName
                val decoded = if (data != null) {
                    decodeHttpTextData(data, respCharset)
                } else {
                    ""
                }
                HttpTextResponse(
                    statusCode = code,
                    finalUrl = finalUrl,
                    bodyText = decoded,
                )
            }
            dispatch_async(dispatch_get_main_queue()) {
                onResult(result)
            }
        }
        task.resume()
    }

    private fun decodeHttpTextData(data: NSData, charsetHint: String?): String {
        val gb18030Encoding = CFStringConvertEncodingToNSStringEncoding(0x0632u)
        val hintLower = charsetHint?.lowercase().orEmpty()
        val preferGb = hintLower.contains("gb")
        if (preferGb) {
            NSString.create(data = data, encoding = gb18030Encoding)?.let { return it.toString() }
        }
        val utf8 = NSString.create(data = data, encoding = NSUTF8StringEncoding)?.toString()
        if (utf8 != null) {
            // Inspect `<meta charset="gbk">` if UTF-8 decoded cleanly or fell back
            val head = utf8.take(1024).lowercase()
            if (head.contains("charset=gb") || head.contains("charset=\"gb") || head.contains("charset='gb")) {
                NSString.create(data = data, encoding = gb18030Encoding)?.let { return it.toString() }
            }
            return utf8
        }
        return decodeTextData(data).orEmpty()
    }

    actual fun webDavRequest(
        method: String,
        urlString: String,
        authHeader: String,
        body: ByteArray?,
        contentType: String?,
        extraHeaders: Map<String, String>,
        onResult: (WebDavHttpResponse) -> Unit,
    ) {
        val nsUrl = NSURL.URLWithString(urlString)
        if (nsUrl == null) {
            onResult(WebDavHttpResponse(statusCode = -1, errorMessage = "无效的 WebDAV 地址：$urlString"))
            return
        }
        val request = NSMutableURLRequest.requestWithURL(nsUrl)
        request.setHTTPMethod(method)
        request.setTimeoutInterval(18.0)
        if (authHeader.isNotBlank()) {
            request.setValue(authHeader, forHTTPHeaderField = "Authorization")
        }
        if (contentType != null) {
            request.setValue(contentType, forHTTPHeaderField = "Content-Type")
        }
        extraHeaders.forEach { (k, v) ->
            request.setValue(v, forHTTPHeaderField = k)
        }
        if (body != null) {
            request.setHTTPBody(byteArrayToNsData(body))
        }

        val task = NSURLSession.sharedSession.dataTaskWithRequest(request) { data, response, error ->
            val result = if (error != null) {
                WebDavHttpResponse(
                    statusCode = -1,
                    errorMessage = error.localizedDescription,
                )
            } else {
                val code = (response as? NSHTTPURLResponse)?.statusCode?.toInt() ?: -1
                val bytes = data?.let { nsDataToByteArray(it) }
                WebDavHttpResponse(statusCode = code, body = bytes)
            }
            dispatch_async(dispatch_get_main_queue()) {
                onResult(result)
            }
        }
        task.resume()
    }

    private fun byteArrayToNsData(bytes: ByteArray): NSData {
        if (bytes.isEmpty()) return NSData()
        return bytes.usePinned { pinned ->
            NSData.create(bytes = pinned.addressOf(0), length = bytes.size.toULong())
        }
    }

    private fun nsDataToByteArray(data: NSData): ByteArray {
        val len = data.length.toInt()
        if (len <= 0) return ByteArray(0)
        val out = ByteArray(len)
        out.usePinned { pinned ->
            memcpy(pinned.addressOf(0), data.bytes, len.toULong())
        }
        return out
    }

    private fun copyIntoBooksDirectory(sourceUrl: NSURL): ImportedBookFile? {
        val fileName = sourceUrl.lastPathComponent ?: return null
        val format = detectFormat(fileName) ?: return null
        val booksDir = ensureBooksDirectory() ?: return null
        val destPath = "$booksDir/$fileName"
        val destUrl = NSURL.fileURLWithPath(destPath)
        val fm = NSFileManager.defaultManager

        val accessed = sourceUrl.startAccessingSecurityScopedResource()
        return try {
            if (fm.fileExistsAtPath(destPath)) {
                fm.removeItemAtPath(destPath, error = null)
            }
            val copied = fm.copyItemAtURL(sourceUrl, toURL = destUrl, error = null)
            if (copied || fm.fileExistsAtPath(destPath)) {
                ImportedBookFile(
                    fileName = fileName,
                    filePath = destPath,
                    format = format,
                )
            } else {
                null
            }
        } finally {
            if (accessed) {
                sourceUrl.stopAccessingSecurityScopedResource()
            }
        }
    }

    actual fun pickBinaryDocument(onPicked: (fileName: String?, bytes: ByteArray?) -> Unit) {
        dispatch_async(dispatch_get_main_queue()) {
            val presenter = topViewController()
            if (presenter == null) {
                onPicked(null, null)
                return@dispatch_async
            }
            val types = listOf<UTType>(UTTypeData, UTTypeJSON, UTTypePlainText)
            val picker = UIDocumentPickerViewController(
                forOpeningContentTypes = types,
                asCopy = true,
            )
            picker.allowsMultipleSelection = false

            val delegate = object : NSObject(), UIDocumentPickerDelegateProtocol {
                override fun documentPicker(
                    controller: UIDocumentPickerViewController,
                    didPickDocumentsAtURLs: List<*>,
                ) {
                    activePickerDelegate = null
                    val url = didPickDocumentsAtURLs.firstOrNull() as? NSURL
                    if (url == null) {
                        onPicked(null, null)
                        return
                    }
                    val accessed = url.startAccessingSecurityScopedResource()
                    var pickedName: String? = null
                    var pickedBytes: ByteArray? = null
                    try {
                        val p = url.path
                        pickedName = url.lastPathComponent ?: p?.substringAfterLast('/')
                        if (p != null) {
                            pickedBytes = NSData.dataWithContentsOfFile(p)?.let { nsDataToByteArray(it) }
                        }
                    } finally {
                        if (accessed) url.stopAccessingSecurityScopedResource()
                    }
                    onPicked(pickedName, pickedBytes)
                }

                override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
                    activePickerDelegate = null
                    onPicked(null, null)
                }
            }
            activePickerDelegate = delegate
            picker.delegate = delegate
            presenter.presentViewController(picker, animated = true, completion = null)
        }
    }

    actual fun listSystemTtsVoicesJson(): String = ttsListVoicesFn?.invoke() ?: "[]"

    actual fun ttsSpeakSystem(
        text: String,
        voiceId: String,
        rate: Float,
        pitch: Float,
        volume: Float,
        onDone: (Boolean) -> Unit,
    ) {
        val fn = ttsSpeakSystemFn
        if (fn == null) {
            onDone(false)
            return
        }
        fn(text, voiceId, rate.toString(), pitch.toString(), volume.toString(), onDone)
    }

    actual fun ttsPlayAudioBytes(
        audioBytes: ByteArray,
        rate: Float,
        volume: Float,
        onDone: (Boolean) -> Unit,
    ) {
        val fn = ttsPlayAudioBase64Fn
        if (fn == null || audioBytes.isEmpty()) {
            onDone(false)
            return
        }
        val b64 = byteArrayToNsData(audioBytes).base64EncodedStringWithOptions(0uL)
        fn(b64, rate.toString(), volume.toString(), onDone)
    }

    actual fun ttsPause() {
        ttsControlFn?.invoke("pause")
    }

    actual fun ttsResume() {
        ttsControlFn?.invoke("resume")
    }

    actual fun ttsStop() {
        ttsControlFn?.invoke("stop")
    }

    actual fun ttsUpdateNowPlaying(title: String, subtitle: String, isPlaying: Boolean) {
        ttsNowPlayingFn?.invoke(title, subtitle, isPlaying)
    }

    actual fun setTtsRemoteCommandListener(listener: ((String) -> Unit)?) {
        ttsRemoteCommandListener = listener
    }

    actual fun httpRequestBytes(
        method: String,
        urlString: String,
        headers: Map<String, String>,
        body: String?,
        timeoutSeconds: Double,
        onResult: (WebDavHttpResponse) -> Unit,
    ) {
        val nsUrl = NSURL.URLWithString(urlString)
        if (nsUrl == null) {
            dispatch_async(dispatch_get_main_queue()) {
                onResult(WebDavHttpResponse(statusCode = -1, errorMessage = "无效 URL：$urlString"))
            }
            return
        }
        val request = NSMutableURLRequest.requestWithURL(nsUrl)
        request.setHTTPMethod(method.uppercase())
        request.setTimeoutInterval(timeoutSeconds.coerceIn(5.0, 30.0))
        var hasUa = false
        headers.forEach { (k, v) ->
            if (k.equals("User-Agent", ignoreCase = true)) hasUa = true
            request.setValue(v, forHTTPHeaderField = k)
        }
        if (!hasUa) {
            request.setValue(
                "Mozilla/5.0 (iPhone; CPU iPhone OS 16_6 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/16.6 Mobile/15E148 Safari/604.1",
                forHTTPHeaderField = "User-Agent",
            )
        }
        if (body != null) {
            request.setHTTPBody(byteArrayToNsData(body.encodeToByteArray()))
        }
        val task = NSURLSession.sharedSession.dataTaskWithRequest(request) { data, response, error ->
            val result = if (error != null) {
                WebDavHttpResponse(statusCode = -1, errorMessage = error.localizedDescription)
            } else {
                val httpResp = response as? NSHTTPURLResponse
                val code = httpResp?.statusCode?.toInt() ?: -1
                val bytes = if (data != null && data.length > 0uL) nsDataToByteArray(data) else null
                WebDavHttpResponse(statusCode = code, body = bytes)
            }
            dispatch_async(dispatch_get_main_queue()) {
                onResult(result)
            }
        }
        task.resume()
    }

    private fun ensureBooksDirectory(): String? {
        val fm = NSFileManager.defaultManager
        val docsUrl = fm.URLsForDirectory(NSDocumentDirectory, inDomains = NSUserDomainMask)
            .firstOrNull() as? NSURL ?: return null
        val docsPath = docsUrl.path ?: return null
        val booksPath = "$docsPath/books"
        if (!fm.fileExistsAtPath(booksPath)) {
            fm.createDirectoryAtPath(
                path = booksPath,
                withIntermediateDirectories = true,
                attributes = null,
                error = null,
            )
        }
        return booksPath
    }

    private fun detectFormat(fileName: String): BookFormat? {
        val lower = fileName.lowercase()
        return when {
            lower.endsWith(".txt") -> BookFormat.TXT
            lower.endsWith(".epub") -> BookFormat.EPUB
            lower.endsWith(".pdf") -> BookFormat.PDF
            else -> null
        }
    }

    /**
     * Decodes Chinese/UTF TXT data reliably using iOS native Foundation & CoreFoundation encodings:
     * UTF-8 -> GB18030 (superset of GBK/GB2312) -> UTF-16 -> ISO-Latin-1.
     */
    private fun decodeTextData(data: NSData): String? {
        val gb18030Encoding = CFStringConvertEncodingToNSStringEncoding(0x0632u)
        val candidates = listOf(
            NSUTF8StringEncoding,
            gb18030Encoding,
            NSUTF16StringEncoding,
            NSISOLatin1StringEncoding,
        )
        for (encoding in candidates) {
            val decoded = NSString.create(data = data, encoding = encoding)
            if (decoded != null) {
                return decoded.toString()
            }
        }
        return null
    }

    private fun topViewController(): UIViewController? {
        val scenes = UIApplication.sharedApplication.connectedScenes
        val windowScene = scenes.firstOrNull { it is UIWindowScene } as? UIWindowScene
        val keyWindow = windowScene?.windows?.firstOrNull {
            (it as? UIWindow)?.isKeyWindow() == true
        } as? UIWindow ?: (windowScene?.windows?.firstOrNull() as? UIWindow)

        var controller = keyWindow?.rootViewController
        while (controller?.presentedViewController != null) {
            controller = controller.presentedViewController
        }
        return controller
    }
}
