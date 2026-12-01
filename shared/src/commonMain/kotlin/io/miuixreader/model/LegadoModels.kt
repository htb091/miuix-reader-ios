package io.miuixreader.model

import kotlinx.serialization.Serializable

/**
 * Mirrors HapeLee/legado-with-MD3 (Legado 3.0) `bookshelf.json` entry.
 * Only `origin == ORIGIN_LOCAL_BOOK` entries are managed on iOS so Android online
 * book sources and network books remain untouched during WebDAV sync.
 */
@Serializable
data class LegadoBook(
    val bookUrl: String = "",
    val tocUrl: String? = null,
    val origin: String = ORIGIN_LOCAL_BOOK,
    val originName: String = "本地书籍",
    val name: String = "",
    val author: String = "",
    val kind: String? = null,
    val coverUrl: String? = null,
    val intro: String? = null,
    val group: Long = 0L,
    val totalChapterNum: Int = 0,
    val durChapterTitle: String? = null,
    val durChapterIndex: Int = 0,
    val durChapterPos: Int = 0,
    val durChapterTime: Long = 0L,
    val latestChapterTitle: String? = null,
) {
    companion object {
        const val ORIGIN_LOCAL_BOOK = "loc_book"
    }
}

/**
 * Mirrors Legado WebDAV `bookProgress/<name>_<author>.json`.
 * Used for bidirectional progress sync without overwriting Android `bookshelf.json`.
 */
@Serializable
data class LegadoBookProgress(
    val name: String,
    val author: String = "",
    val durChapterIndex: Int = 0,
    val durChapterPos: Int = 0,
    val durChapterTime: Long = 0L,
    val durChapterTitle: String? = null,
    val client: String? = null,
) {
    fun remoteFileName(): String {
        val safeName = name.replace("/", "_")
        val safeAuthor = author.replace("/", "_")
        return "${safeName}_${safeAuthor}.json"
    }
}

/**
 * Mirrors Legado `bookGroup.json`.
 */
@Serializable
data class LegadoBookGroup(
    val groupId: Long,
    val groupName: String,
    val order: Int = 0,
    val show: Boolean = true,
)

/**
 * Mirrors Legado `bookmark.json`.
 */
@Serializable
data class LegadoBookmark(
    val time: Long,
    val bookName: String,
    val bookAuthor: String = "",
    val chapterIndex: Int,
    val chapterPos: Int,
    val chapterName: String,
    val bookText: String = "",
    val content: String = "",
)

/**
 * Mirrors Legado `txtTocRule.json`.
 */
@Serializable
data class LegadoTxtTocRule(
    val id: Long,
    val name: String,
    val rule: String,
    val example: String = "",
    val enable: Boolean = true,
)

/**
 * Mirrors Legado `readRecord.json`.
 */
@Serializable
data class LegadoReadRecord(
    val deviceId: String = "ios-se3",
    val bookName: String = "",
    val bookAuthor: String = "",
    val readTime: Long = 0L,
    val lastRead: Long = 0L,
)

enum class BookFormat(val badge: String) {
    TXT("TXT"),
    EPUB("EPUB"),
    PDF("PDF"),
}

data class BookChapter(
    val index: Int,
    val title: String,
    val startOffset: Int,
    val endOffset: Int,
)

data class LocalBook(
    val id: String,
    val name: String,
    val author: String,
    val format: BookFormat,
    val filePath: String? = null,
    val sampleContent: String? = null,
    val coverTintHex: Long = 0xFF3478F6,
    val durChapterIndex: Int = 0,
    val durChapterPos: Int = 0,
    val durChapterTitle: String = "",
    val totalChapters: Int = 1,
    val durChapterTime: Long = 0L,
    val readTimeMillis: Long = 0L,
    val tocRuleId: Long = -1L,
    val isPinned: Boolean = false,
    val isFavorite: Boolean = false,
    val syncedFromWebDav: Boolean = false,
    val isCloudPlaceholder: Boolean = false,
    val originSourceUrl: String? = null,
    val originSourceName: String = "",
    val onlineBookUrl: String? = null,
    val onlineTocUrl: String? = null,
    val coverUrl: String? = null,
) {
    val isOnlineBook: Boolean
        get() = !originSourceUrl.isNullOrBlank() && !onlineBookUrl.isNullOrBlank()

    val progressPercent: Float
        get() = if (totalChapters <= 1) {
            if (durChapterPos > 0) 0.5f else 0f
        } else {
            ((durChapterIndex + 1).toFloat() / totalChapters.toFloat()).coerceIn(0f, 1f)
        }

    fun toLegadoProgress(): LegadoBookProgress = LegadoBookProgress(
        name = name,
        author = author,
        durChapterIndex = durChapterIndex,
        durChapterPos = durChapterPos,
        durChapterTime = durChapterTime,
        durChapterTitle = durChapterTitle.ifBlank { null },
    )
}
