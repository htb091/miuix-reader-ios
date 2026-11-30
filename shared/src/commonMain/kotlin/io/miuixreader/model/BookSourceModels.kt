package io.miuixreader.model

import kotlinx.serialization.Serializable

/**
 * Mirrors HapeLee/legado-with-MD3 (Legado 3.0) `bookSource.json` schema.
 * All fields have safe defaults so partial/legacy/custom JSON sources deserialize cleanly.
 */
@Serializable
data class LegadoBookSource(
    val bookSourceUrl: String = "",
    val bookSourceName: String = "",
    val bookSourceGroup: String? = null,
    val bookSourceType: Int = 0, // 0=Text, 1=Audio, 2=Image, 3=File
    val bookUrlPattern: String? = null,
    val customOrder: Int = 0,
    val enabled: Boolean = true,
    val enabledExplore: Boolean = true,
    val enabledCookieJar: Boolean? = true,
    val header: String? = null,
    val searchUrl: String? = null,
    val exploreUrl: String? = null,
    val weight: Int = 0,
    val respondTime: Long = 180000L,
    val bookSourceComment: String? = null,
    val ruleSearch: LegadoSearchRule? = null,
    val ruleExplore: LegadoExploreRule? = null,
    val ruleBookInfo: LegadoBookInfoRule? = null,
    val ruleToc: LegadoTocRule? = null,
    val ruleContent: LegadoContentRule? = null,
) {
    /**
     * Quick heuristic indicating whether this source's search/toc/content relies on `<js>` / `@js:`
     * scripting (scheduled for S2 JavaScriptCore engine) vs pure declarative rules (S1 ready).
     */
    val usesJsScripting: Boolean
        get() {
            val parts = listOfNotNull(
                searchUrl,
                ruleSearch?.bookList,
                ruleSearch?.name,
                ruleSearch?.bookUrl,
                ruleToc?.chapterList,
                ruleToc?.chapterUrl,
                ruleContent?.content,
            )
            return parts.any { p ->
                p.contains("<js>", ignoreCase = true) || p.contains("@js:", ignoreCase = true)
            }
        }

    val isTextSource: Boolean
        get() = bookSourceType == 0
}

@Serializable
data class LegadoSearchRule(
    val bookList: String? = null,
    val name: String? = null,
    val author: String? = null,
    val intro: String? = null,
    val kind: String? = null,
    val lastChapter: String? = null,
    val bookUrl: String? = null,
    val coverUrl: String? = null,
    val wordCount: String? = null,
    val checkKeyWord: String? = null,
)

@Serializable
data class LegadoExploreRule(
    val bookList: String? = null,
    val name: String? = null,
    val author: String? = null,
    val intro: String? = null,
    val kind: String? = null,
    val lastChapter: String? = null,
    val bookUrl: String? = null,
    val coverUrl: String? = null,
    val wordCount: String? = null,
)

@Serializable
data class LegadoBookInfoRule(
    val init: String? = null,
    val name: String? = null,
    val author: String? = null,
    val intro: String? = null,
    val kind: String? = null,
    val lastChapter: String? = null,
    val coverUrl: String? = null,
    val tocUrl: String? = null,
    val wordCount: String? = null,
)

@Serializable
data class LegadoTocRule(
    val chapterList: String? = null,
    val chapterName: String? = null,
    val chapterUrl: String? = null,
    val nextTocUrl: String? = null,
    val isVolume: String? = null,
    val isVip: String? = null,
    val updateTime: String? = null,
)

@Serializable
data class LegadoContentRule(
    val content: String? = null,
    val nextContentUrl: String? = null,
    val replaceRegex: String? = null,
    val title: String? = null,
    val webJs: String? = null,
)

@Serializable
data class OnlineSearchBook(
    val sourceUrl: String,
    val sourceName: String,
    val bookUrl: String,
    val name: String,
    val author: String = "",
    val kind: String = "",
    val lastChapter: String = "",
    val intro: String = "",
    val coverUrl: String? = null,
    val tocUrl: String? = null,
)

@Serializable
data class OnlineChapter(
    val index: Int,
    val title: String,
    val url: String,
)
