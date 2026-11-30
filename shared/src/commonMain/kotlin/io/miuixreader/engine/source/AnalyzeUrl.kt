package io.miuixreader.engine.source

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
 * Parses Legado 3.0 URL specs (e.g. `https://host/search?q={{key}}&p={{page}},{"method":"POST","body":"...","charset":"gbk","headers":{...}}`)
 * and resolves relative links cleanly against `baseUrl`.
 */
object AnalyzeUrl {

    private val lenientJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun buildRequest(
        ruleUrl: String,
        baseUrl: String,
        sourceHeaderJson: String? = null,
        key: String? = null,
        page: Int = 1,
    ): AnalyzedHttpRequest? {
        val trimmed = ruleUrl.trim()
        if (trimmed.isEmpty()) return null
        // Skip JS-only dynamic URL rules in S1 (S2 JavaScriptCore will execute these!)
        if (trimmed.startsWith("@js:", ignoreCase = true) || trimmed.startsWith("<js>", ignoreCase = true)) {
            return null
        }

        // Split `url,{optionsJson}` if trailing JSON option block exists
        val splitIdx = findOptionsSplitIndex(trimmed)
        val rawUrlPart = if (splitIdx >= 0) trimmed.substring(0, splitIdx).trim() else trimmed
        val rawOptionsPart = if (splitIdx >= 0) trimmed.substring(splitIdx + 1).trim() else null

        var method = "GET"
        var rawBody: String? = null
        var charset: String? = null
        val headers = LinkedHashMap<String, String>()

        parseJsonHeaderMap(sourceHeaderJson)?.let { headers.putAll(it) }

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

        val encodedKey = if (key != null) encodeQueryComponent(key) else ""
        val substitutedUrl = substitutePlaceholders(rawUrlPart, encodedKey, key.orEmpty(), page, encodeKey = true)
        val finalUrl = resolveUrl(baseUrl, substitutedUrl)
        if (!finalUrl.startsWith("http://", ignoreCase = true) && !finalUrl.startsWith("https://", ignoreCase = true)) {
            return null
        }

        val finalBody = rawBody?.let { b ->
            val isJsonBody = b.trimStart().startsWith("{") || b.trimStart().startsWith("[")
            substitutePlaceholders(b, encodedKey, key.orEmpty(), page, encodeKey = !isJsonBody)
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

    private fun substitutePlaceholders(
        template: String,
        encodedKey: String,
        rawKey: String,
        page: Int,
        encodeKey: Boolean,
    ): String {
        val keyVal = if (encodeKey) encodedKey else rawKey
        return template
            .replace("{{key}}", keyVal)
            .replace("{{page}}", page.toString())
            .replace("searchKey", keyVal)
            .replace("searchPage", page.toString())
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
