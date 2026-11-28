@file:OptIn(ExperimentalForeignApi::class)

package io.miuixreader.platform

import io.miuixreader.model.BookFormat
import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreFoundation.CFStringConvertEncodingToNSStringEncoding
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSISOLatin1StringEncoding
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSUTF16StringEncoding
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUserDefaults
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.timeIntervalSince1970
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIImpactFeedbackGenerator
import platform.UIKit.UIImpactFeedbackStyle
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import platform.UniformTypeIdentifiers.UTType
import platform.UniformTypeIdentifiers.UTTypePDF
import platform.UniformTypeIdentifiers.UTTypePlainText
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

actual object PlatformBridge {

    // Strong reference prevents GC while UIDocumentPickerViewController holds a weak delegate
    private var activePickerDelegate: NSObject? = null
    private var openInListener: ((ImportedBookFile) -> Unit)? = null
    private var statusBarStyleHandler: ((Boolean) -> Unit)? = null
    private var lastDarkIcons: Boolean = true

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
