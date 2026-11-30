package io.miuixreader.engine.source

import io.miuixreader.platform.PlatformBridge
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

data class AnalyzedHttpRequest(
    val url: String,
    val method: String = "GET",
    val headers: Map<String, String> = emptyMap(),
    val body: String? = null,
    val charset: String? = null,
)

/**
 * Parses Legado 3.0 URL specs including `<js>...</js>`, `@js:...`, `{{jsExpr}}`, and
 * `url,{"method":"POST","body":"...","charset":"gbk","headers":{...}}` powered by Apple JavaScriptCore.
 */
object AnalyzeUrl {

    private val lenientJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }
    private val JS_TAG_REGEX = Regex("""<js>(.*?)</js>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val MUSTACHE_REGEX = Regex("""\{\{(.*?)\}\}""", RegexOption.DOT_MATCHES_ALL)
    private val PAGE_COND_REGEX = Regex("""<([^<>]*,[^<>]*)>""")
    private val INLINE_HEADER_REGEX = Regex("""^@Header:\s*(\{.*?\})\s*""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

    fun buildRequest(
        ruleUrl: String,
        baseUrl: String,
        sourceHeaderJson: String? = null,
        key: String? = null,
        page: Int = 1,
        sourceUrl: String = baseUrl,
    ): AnalyzedHttpRequest? {
        var working = ruleUrl.trim()
        if (working.isEmpty()) return null

        // 1. Evaluate top-level `@js:` or `<js>...</js>` URL generators via JavaScriptCore!
        if (working.startsWith("@js:", ignoreCase = true)) {
            val script = working.substring(4).trim()
            working = PlatformBridge.evaluateLegadoJs(
                script = script,
                result = "",
                baseUrl = baseUrl,
                sourceUrl = sourceUrl,
                key = key.orEmpty(),
                page = page,
            )?.trim().orEmpty()
        } else if (JS_TAG_REGEX.containsMatchIn(working)) {
            working = JS_TAG_REGEX.replace(working) { m ->
                PlatformBridge.evaluateLegadoJs(
                    script = m.groupValues[1],
                    result = "",
                    baseUrl = baseUrl,
                    sourceUrl = sourceUrl,
                    key = key.orEmpty(),
                    page = page,
                )?.trim().orEmpty()
            }.trim()
        } else {
            val trailingJsIdx = working.indexOf("@js:", ignoreCase = true)
            if (trailingJsIdx > 0) {
                val prefix = working.substring(0, trailingJsIdx).trim()
                val script = working.substring(trailingJsIdx + 4).trim()
                working = PlatformBridge.evaluateLegadoJs(
                    script = script,
                    result = prefix,
                    baseUrl = baseUrl,
                    sourceUrl = sourceUrl,
                    key = key.orEmpty(),
                    page = page,
                )?.trim().orEmpty()
            }
        }
        if (working.isEmpty()) return null

        val headers = LinkedHashMap<String, String>()
        parseJsonHeaderMap(sourceHeaderJson)?.let { headers.putAll(it) }

        // Support Legado inline `@Header:{...}` prefix before URL
        INLINE_HEADER_REGEX.find(working)?.let { m ->
            parseJsonHeaderMap(m.groupValues[1])?.let { headers.putAll(it) }
            working = working.substring(m.range.last + 1).trim()
        }

        // Split `url,{optionsJson}` if trailing JSON option block exists
        val splitIdx = findOptionsSplitIndex(working)
        val rawUrlPart = if (splitIdx >= 0) working.substring(0, splitIdx).trim() else working
        val rawOptionsPart = if (splitIdx >= 0) working.substring(splitIdx + 1).trim() else null

        var method = "GET"
        var rawBody: String? = null
        var charset: String? = null

        if (!rawOptionsPart.isNullOrBlank()) {
            val optObj = runCatching { lenientJson.parseToJsonElement(rawOptionsPart).jsonObject }.getOrNull()
            if (optObj != null) {
                optObj["method"]?.let { (it as? JsonPrimitive)?.contentOrNull }?.takeIf { it.isNotBlank() }?.let {
                    method = it.uppercase()
                }
                optObj["charset"]?.let { (it as? JsonPrimitive)?.contentOrNull }?.takeIf { it.isNotBlank() }?.let {
                    charset = it
                }
                optObj["body"]?.let { el ->
                    rawBody = when (el) {
                        is JsonPrimitive -> el.contentOrNull
                        else -> el.toString()
                    }
                }
                optObj["headers"]?.let { hEl ->
                    when (hEl) {
                        is JsonObject -> hEl.forEach { (k, v) ->
                            (v as? JsonPrimitive)?.contentOrNull?.let { headers[k] = it }
                        }
                        is JsonPrimitive -> parseJsonHeaderMap(hEl.contentOrNull)?.let { headers.putAll(it) }
                        else -> Unit
                    }
                }
            }
        }

        // Support GBK/GB2312 percent-encoding for legacy Chinese novel search endpoints via JavaScriptCore!
        val encodedKey = if (key != null) {
            if (charset?.contains("gb", ignoreCase = true) == true) {
                PlatformBridge.evaluateLegadoJs(
                    script = "java.encodeURI(key, 'gbk')",
                    result = "",
                    baseUrl = baseUrl,
                    sourceUrl = sourceUrl,
                    key = key,
                    page = page,
                )?.takeIf { it.isNotBlank() } ?: encodeQueryComponent(key)
            } else {
                encodeQueryComponent(key)
            }
        } else {
            ""
        }
        val substitutedUrl = substitutePlaceholders(
            template = expandPageConditionals(rawUrlPart, page),
            encodedKey = encodedKey,
            rawKey = key.orEmpty(),
            page = page,
            encodeKey = true,
            baseUrl = baseUrl,
            sourceUrl = sourceUrl,
        )
        val finalUrl = resolveUrl(baseUrl, substitutedUrl)
        if (!finalUrl.startsWith("http://", ignoreCase = true) && !finalUrl.startsWith("https://", ignoreCase = true)) {
            return null
        }

        val finalBody = rawBody?.let { b ->
            val isJsonBody = b.trimStart().startsWith("{") || b.trimStart().startsWith("[")
            substitutePlaceholders(
                template = b,
                encodedKey = encodedKey,
                rawKey = key.orEmpty(),
                page = page,
                encodeKey = !isJsonBody,
                baseUrl = baseUrl,
                sourceUrl = sourceUrl,
            )
        }
        if (finalBody != null && headers.keys.none { it.equals("Content-Type", ignoreCase = true) }) {
            headers["Content-Type"] = if (finalBody.trimStart().startsWith("{") || finalBody.trimStart().startsWith("[")) {
                "application/json; charset=utf-8"
            } else {
                "application/x-www-form-urlencoded; charset=utf-8"
            }
        }

        return AnalyzedHttpRequest(
            url = finalUrl,
            method = method,
            headers = headers,
            body = finalBody,
            charset = charset,
        )
    }

    fun resolveUrl(baseUrl: String, relative: String): String {
        val rel = relative.trim()
        if (rel.isEmpty()) return baseUrl.trim()
        if (rel.startsWith("http://", ignoreCase = true) || rel.startsWith("https://", ignoreCase = true)) {
            return rel
        }
        val cleanBase = baseUrl.trim()
        val schemeEnd = cleanBase.indexOf("://")
        if (schemeEnd < 0) return rel
        val scheme = cleanBase.substring(0, schemeEnd)
        if (rel.startsWith("//")) return "$scheme:$rel"

        val afterScheme = cleanBase.substring(schemeEnd + 3)
        val hostEnd = afterScheme.indexOf('/').let { if (it < 0) afterScheme.length else it }
        val origin = "$scheme://${afterScheme.substring(0, hostEnd)}"

        if (rel.startsWith("/")) {
            return origin + rel
        }
        val basePath = if (hostEnd < afterScheme.length) {
            afterScheme.substring(hostEnd).substringBefore('?').substringBefore('#')
        } else {
            "/"
        }
        val baseDir = basePath.substringBeforeLast('/', "") + "/"
        val combined = baseDir + rel
        val segments = ArrayDeque<String>()
        val pathPart = combined.substringBefore('?').substringBefore('#')
        val querySuffix = combined.removePrefix(pathPart)
        for (seg in pathPart.split('/')) {
            when (seg) {
                "", "." -> Unit
                ".." -> if (segments.isNotEmpty()) segments.removeLast()
                else -> segments.addLast(seg)
            }
        }
        return "$origin/${segments.joinToString("/")}$querySuffix"
    }

    private fun expandPageConditionals(template: String, page: Int): String {
        if ('<' !in template || ',' !in template) return template
        return PAGE_COND_REGEX.replace(template) { m ->
            val options = m.groupValues[1].split(',')
            val idx = (page - 1).coerceAtLeast(0)
            options.getOrElse(idx) { options.lastOrNull().orEmpty() }
        }
    }

    private fun substitutePlaceholders(
        template: String,
        encodedKey: String,
        rawKey: String,
        page: Int,
        encodeKey: Boolean,
        baseUrl: String,
        sourceUrl: String,
    ): String {
        val keyVal = if (encodeKey) encodedKey else rawKey
        var out = template
            .replace("{{key}}", keyVal)
            .replace("{{page}}", page.toString())
            .replace("searchKey", keyVal)
            .replace("searchPage", page.toString())
        // Evaluate remaining `{{jsExpression}}` blocks via JavaScriptCore (e.g. `{{(page-1)*20}}`, `{{java.md5Encode(key)}}`)
        if (MUSTACHE_REGEX.containsMatchIn(out)) {
            out = MUSTACHE_REGEX.replace(out) { m ->
                val expr = m.groupValues[1].trim()
                if (expr.isEmpty()) "" else {
                    PlatformBridge.evaluateLegadoJs(
                        script = expr,
                        result = "",
                        baseUrl = baseUrl,
                        sourceUrl = sourceUrl,
                        key = rawKey,
                        page = page,
                    )?.trim().orEmpty()
                }
            }
        }
        return out
    }

    private fun findOptionsSplitIndex(input: String): Int {
        // Look for `,{` near the end of URL spec (ignoring commas inside `{...}`)
        val braceIdx = input.indexOf(",{")
        if (braceIdx >= 0 && input.trimEnd().endsWith("}")) {
            return braceIdx
        }
        return -1
    }

    private fun parseJsonHeaderMap(raw: String?): Map<String, String>? {
        val s = raw?.trim() ?: return null
        if (!s.startsWith("{")) return null
        val obj = runCatching { lenientJson.parseToJsonElement(s).jsonObject }.getOrNull() ?: return null
        val map = LinkedHashMap<String, String>()
        obj.forEach { (k, v) ->
            (v as? JsonPrimitive)?.contentOrNull?.let { map[k] = it }
        }
        return map
    }

    private const val HEX = "0123456789ABCDEF"

    private fun encodeQueryComponent(value: String): String {
        val bytes = value.encodeToByteArray()
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            val c = b.toInt() and 0xFF
            val ok = (c in 'A'.code..'Z'.code) ||
                (c in 'a'.code..'z'.code) ||
                (c in '0'.code..'9'.code) ||
                c == '-'.code || c == '_'.code || c == '.'.code || c == '~'.code
            if (ok) {
                sb.append(c.toChar())
            } else {
                sb.append('%').append(HEX[c ushr 4]).append(HEX[c and 0x0F])
            }
        }
        return sb.toString()
    }
}
