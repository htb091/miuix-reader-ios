package io.miuixreader.engine.source

import io.miuixreader.platform.PlatformBridge
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Pure-Kotlin + Apple JavaScriptCore Legado 3.0 `AnalyzeRule` evaluator (S1 + S2):
 * - JSONPath (`$.data.list[*]`, `$..name`, `@json:...`)
 * - Legado CSS / Shorthand (`class.box@tag.li.0@tag.a@href`, `#content@textNodes`, `div.item > a@text`)
 * - Basic XPath (`//div[@id='content']//text()`, `//ul[@class='list']/li/a/@href`)
 * - Embedded JavaScript (`<js>...</js>` and `@js:...`) executed via Apple JavaScriptCore (`LegadoJsRuntime`)
 * - Combinators (`||` first non-empty, `&&` concat all) & Regex (`##pattern##replacement`)
 */
object AnalyzeRule {

    private val lenientJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }
    private val JS_TAG_REGEX = Regex("""<js>(.*?)</js>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

    sealed interface RuleContent {
        data class Html(val element: HtmlElement) : RuleContent
        data class JsonNode(val element: JsonElement) : RuleContent
        data class Text(val text: String) : RuleContent
    }

    fun parseRoot(rawText: String): RuleContent {
        val trimmed = rawText.trim()
        if ((trimmed.startsWith("{") && trimmed.endsWith("}")) ||
            (trimmed.startsWith("[") && trimmed.endsWith("]"))
        ) {
            val parsed = runCatching { lenientJson.parseToJsonElement(trimmed) }.getOrNull()
            if (parsed != null) return RuleContent.JsonNode(parsed)
        }
        return RuleContent.Html(HtmlDomParser.parse(rawText))
    }

    fun getElements(
        content: RuleContent,
        rawRule: String?,
        baseUrl: String = "",
        sourceUrl: String = baseUrl,
    ): List<RuleContent> {
        val fullRule = rawRule?.trim().orEmpty()
        if (fullRule.isEmpty()) return emptyList()

        // S2: Support `<js>...</js>` & `@js:...` returning JSON arrays or transformed HTML!
        val (preRule, jsScript) = splitRuleAndJs(fullRule)
        if (jsScript != null) {
            val seedText = if (preRule.isBlank()) {
                contentToRawString(content)
            } else {
                val preEls = getElements(content, preRule, baseUrl, sourceUrl)
                if (preEls.size == 1) {
                    contentToRawString(preEls.first())
                } else {
                    preEls.joinToString("\n") { contentToRawString(it) }
                }
            }
            val jsOut = runJs(jsScript, seedText, baseUrl, sourceUrl) ?: return emptyList()
            val parsed = parseRoot(jsOut)
            return when (parsed) {
                is RuleContent.JsonNode -> when (val el = parsed.element) {
                    is JsonArray -> el.map { RuleContent.JsonNode(it) }
                    else -> listOf(parsed)
                }
                else -> listOf(parsed)
            }
        }

        val rule = preRule
        if (rule.isEmpty()) return emptyList()

        // Support `||` fallback branches
        if ("||" in rule) {
            for (branch in rule.split("||")) {
                val res = getElements(content, branch, baseUrl, sourceUrl)
                if (res.isNotEmpty()) return res
            }
            return emptyList()
        }
        // Support `&&` union branches
        if ("&&" in rule) {
            val out = mutableListOf<RuleContent>()
            for (branch in rule.split("&&")) {
                out.addAll(getElements(content, branch, baseUrl, sourceUrl))
            }
            return out
        }

        // Handle leading `-` (reverse order) and `+` (explicit forward order) from Legado rules
        val reverse = rule.startsWith("-")
        val cleanRule = when {
            reverse -> rule.substring(1).trim()
            rule.startsWith("+") -> rule.substring(1).trim()
            else -> rule
        }

        val elements: List<RuleContent> = when {
            cleanRule.startsWith("@json:", ignoreCase = true) ||
                cleanRule.startsWith("$.") ||
                cleanRule.startsWith("$[") ||
                content is RuleContent.JsonNode -> {
                val jsonRoot = when (content) {
                    is RuleContent.JsonNode -> content.element
                    is RuleContent.Text -> runCatching { lenientJson.parseToJsonElement(content.text) }.getOrNull()
                    is RuleContent.Html -> runCatching { lenientJson.parseToJsonElement(content.element.text()) }.getOrNull()
                }
                if (jsonRoot != null) {
                    val expr = cleanRule.removePrefix("@json:").removePrefix("@JSON:").trim()
                    evalJsonPath(jsonRoot, expr).map { RuleContent.JsonNode(it) }
                } else {
                    emptyList()
                }
            }

            cleanRule.startsWith("@XPath:", ignoreCase = true) || cleanRule.startsWith("//") -> {
                val htmlEl = toHtmlElement(content) ?: return emptyList()
                val xpath = cleanRule.removePrefix("@XPath:").removePrefix("@xpath:").trim()
                evalSimpleXPathElements(htmlEl, xpath).map { RuleContent.Html(it) }
            }

            else -> {
                val htmlEl = toHtmlElement(content) ?: return emptyList()
                val cssRule = cleanRule.removePrefix("@css:").removePrefix("@CSS:").trim()
                evalLegadoElementChain(listOf(htmlEl), cssRule).map { RuleContent.Html(it) }
            }
        }

        return if (reverse) elements.reversed() else elements
    }

    fun getString(
        content: RuleContent,
        rawRule: String?,
        baseUrl: String = "",
        isUrl: Boolean = false,
        preserveLineBreaks: Boolean = false,
        sourceUrl: String = baseUrl,
    ): String {
        val fullRule = rawRule?.trim().orEmpty()
        if (fullRule.isEmpty()) return ""

        // S2: Support `<js>...</js>` & `@js:...` transformations!
        val (preRule, jsScript) = splitRuleAndJs(fullRule)
        if (jsScript != null) {
            val seedText = if (preRule.isBlank()) {
                contentToRawString(content)
            } else {
                getString(content, preRule, baseUrl, isUrl = false, preserveLineBreaks = preserveLineBreaks, sourceUrl = sourceUrl)
            }
            val jsOut = runJs(jsScript, seedText, baseUrl, sourceUrl).orEmpty().trim()
            return if (isUrl && jsOut.isNotBlank()) AnalyzeUrl.resolveUrl(baseUrl, jsOut) else jsOut
        }

        val rule = preRule
        if (rule.isEmpty()) return ""

        // Support Legado `{{rule}}` inline template interpolation (e.g., `https://api.xxx/book/{{$.id}}` or `{{@@class.a@text}}`)
        if ("{{" in rule && "}}" in rule && !rule.startsWith("@json:", ignoreCase = true)) {
            val interpolated = Regex("""\{\{(.*?)\}\}""", RegexOption.DOT_MATCHES_ALL).replace(rule) { m ->
                val inner = m.groupValues[1].trim().removePrefix("@@").trim()
                if (inner.isEmpty()) "" else getString(content, inner, baseUrl, isUrl = false, preserveLineBreaks = false, sourceUrl = sourceUrl)
            }.trim()
            return if (isUrl && interpolated.isNotBlank()) AnalyzeUrl.resolveUrl(baseUrl, interpolated) else interpolated
        }

        // Fallback combinator `||`
        if ("||" in rule) {
            for (branch in rule.split("||")) {
                val res = getString(content, branch, baseUrl, isUrl, preserveLineBreaks, sourceUrl)
                if (res.isNotBlank()) return res
            }
            return ""
        }
        // Concatenation combinator `&&`
        if ("&&" in rule) {
            val parts = rule.split("&&")
                .map { getString(content, it, baseUrl, isUrl = false, preserveLineBreaks = preserveLineBreaks, sourceUrl = sourceUrl) }
                .filter { it.isNotBlank() }
            val joined = parts.joinToString(if (preserveLineBreaks) "\n" else " ")
            return if (isUrl && joined.isNotBlank()) AnalyzeUrl.resolveUrl(baseUrl, joined) else joined
        }

        // Split trailing Legado regex replacement `##pattern##replacement` (or `##pattern`)
        val (coreRule, regexPattern, regexReplace, replaceFirstOnly) = splitRegexSuffix(rule)

        val rawValue = evaluateCoreString(content, coreRule, preserveLineBreaks)
        val processed = if (!regexPattern.isNullOrEmpty()) {
            applyLegadoRegex(rawValue, regexPattern, regexReplace.orEmpty(), replaceFirstOnly)
        } else {
            rawValue
        }.trim()

        return if (isUrl && processed.isNotBlank()) {
            AnalyzeUrl.resolveUrl(baseUrl, processed)
        } else {
            processed
        }
    }

    private fun evaluateCoreString(
        content: RuleContent,
        rule: String,
        preserveLineBreaks: Boolean,
    ): String {
        if (rule.isEmpty()) {
            return when (content) {
                is RuleContent.Html -> if (preserveLineBreaks) content.element.textNodesLines() else content.element.text()
                is RuleContent.JsonNode -> jsonToPlainString(content.element)
                is RuleContent.Text -> content.text
            }
        }

        // JSONPath
        if (rule.startsWith("@json:", ignoreCase = true) ||
            rule.startsWith("$.") ||
            rule.startsWith("$[") ||
            (content is RuleContent.JsonNode && !rule.startsWith("@css:", ignoreCase = true))
        ) {
            val jsonRoot = when (content) {
                is RuleContent.JsonNode -> content.element
                is RuleContent.Text -> runCatching { lenientJson.parseToJsonElement(content.text) }.getOrNull()
                is RuleContent.Html -> runCatching { lenientJson.parseToJsonElement(content.element.text()) }.getOrNull()
            } ?: return ""
            val expr = rule.removePrefix("@json:").removePrefix("@JSON:").trim()
            val hits = evalJsonPath(jsonRoot, expr)
            return hits.mapNotNull { jsonToPlainString(it).takeIf { s -> s.isNotBlank() } }
                .joinToString(if (preserveLineBreaks) "\n" else " ")
        }

        // Basic XPath
        if (rule.startsWith("@XPath:", ignoreCase = true) || rule.startsWith("//") || rule.startsWith("./")) {
            val htmlEl = toHtmlElement(content) ?: return ""
            val xpath = rule.removePrefix("@XPath:").removePrefix("@xpath:").trim()
            return evalSimpleXPathString(htmlEl, xpath, preserveLineBreaks)
        }

        // Standard / Legado CSS chain with `@`
        val htmlEl = toHtmlElement(content) ?: return ""
        val clean = rule.removePrefix("@css:").removePrefix("@CSS:").trim()
        val segments = clean.split('@').map { it.trim() }.filter { it.isNotEmpty() }
        if (segments.isEmpty()) return ""

        val last = segments.last()
        val isExtractor = isTerminalExtractor(last)
        val elementSegments = if (isExtractor) segments.dropLast(1) else segments
        val matchedElements = if (elementSegments.isEmpty()) {
            listOf(htmlEl)
        } else {
            evalLegadoElementChain(listOf(htmlEl), elementSegments.joinToString("@"))
        }
        if (matchedElements.isEmpty()) return ""

        val extractor = if (isExtractor) last.lowercase() else if (preserveLineBreaks) "textnodes" else "text"
        return extractFromElements(matchedElements, extractor, preserveLineBreaks)
    }

    private fun isTerminalExtractor(seg: String): Boolean {
        val lower = seg.lowercase()
        return lower in setOf(
            "text", "textnodes", "owntext", "html", "all",
            "href", "src", "data-src", "data-original", "alt", "title", "content", "value",
        )
    }

    private fun extractFromElements(
        elements: List<HtmlElement>,
        extractor: String,
        preserveLineBreaks: Boolean,
    ): String {
        val parts = elements.mapNotNull { el ->
            when (extractor) {
                "text" -> if (preserveLineBreaks) el.textNodesLines() else el.text()
                "textnodes" -> el.textNodesLines()
                "owntext" -> el.ownText()
                "html" -> el.innerHtml()
                "all" -> el.outerHtml()
                "src" -> {
                    // Automatically resolve lazy-loaded book covers (`data-original`, `data-src`, `data-lazy-src`, `data-echo`)
                    val primarySrc = el.attr("src").trim()
                    val isPlaceholder = primarySrc.isEmpty() ||
                        primarySrc.startsWith("data:image", ignoreCase = true) ||
                        primarySrc.contains("loading", ignoreCase = true) ||
                        primarySrc.contains("lazyload", ignoreCase = true) ||
                        primarySrc.contains("default", ignoreCase = true)
                    if (!isPlaceholder) {
                        primarySrc
                    } else {
                        listOf("data-original", "data-src", "data-lazy-src", "data-echo", "_src", "data-url")
                            .firstNotNullOfOrNull { attrName ->
                                el.attr(attrName).trim().takeIf { it.isNotBlank() && !it.startsWith("data:image", ignoreCase = true) }
                            } ?: primarySrc
                    }
                }
                else -> el.attr(extractor)
            }.takeIf { it.isNotBlank() }
        }
        return if (extractor in setOf("href", "src", "data-src", "data-original")) {
            parts.firstOrNull().orEmpty()
        } else {
            parts.joinToString(if (preserveLineBreaks) "\n" else " ")
        }
    }

    /**
     * Evaluates Legado's `@`-chained element selector steps:
     * - `class.foo.0` / `id.content` / `tag.li!0` / `children` / `text.下一章`
     * - Standard CSS selector (`div.list > ul li`)
     * - Index/slice filters: `.0`, `.-1`, `!0`, `!0:2`, `[0:5]`
     */
    private fun evalLegadoElementChain(
        initial: List<HtmlElement>,
        chain: String,
    ): List<HtmlElement> {
        var current = initial
        val steps = chain.split('@').map { it.trim() }.filter { it.isNotEmpty() }
        for (rawStep in steps) {
            if (current.isEmpty()) break

            // Split exclusion `!0:2` or index suffix
            val exclIdx = rawStep.indexOf('!')
            val stepBody = if (exclIdx >= 0) rawStep.substring(0, exclIdx).trim() else rawStep
            val exclSpec = if (exclIdx >= 0) rawStep.substring(exclIdx + 1).trim() else null

            val selected = selectSingleLegadoStep(current, stepBody)
            current = if (exclSpec != null) {
                applyExclusionSlice(selected, exclSpec)
            } else {
                selected
            }
        }
        return current
    }

    private fun selectSingleLegadoStep(
        roots: List<HtmlElement>,
        step: String,
    ): List<HtmlElement> {
        if (step.isEmpty()) return roots
        if (step.equals("children", ignoreCase = true)) {
            return roots.flatMap { it.elementChildren }
        }

        // Legado prefix shorthand: `class.xxx.0`, `id.xxx`, `tag.a.0`, `text.下一章`
        val prefixMatch = Regex("""^(class|id|tag|text)\.(.+)$""", RegexOption.IGNORE_CASE).find(step)
        if (prefixMatch != null) {
            val kind = prefixMatch.groupValues[1].lowercase()
            val remainder = prefixMatch.groupValues[2]
            val (value, indexFilter) = splitTrailingIndex(remainder)

            val found = LinkedHashSet<HtmlElement>()
            for (r in roots) {
                val pool = if (kind == "id" && r.id() == value) listOf(r) + r.descendants() else r.descendants()
                for (el in pool) {
                    val ok = when (kind) {
                        "class" -> value.split(' ').filter { it.isNotEmpty() }.all { el.hasClass(it) }
                        "id" -> el.id() == value
                        "tag" -> el.tag == value.lowercase()
                        "text" -> el.text().contains(value, ignoreCase = true)
                        else -> false
                    }
                    if (ok) found.add(el)
                }
            }
            return applyIndexFilter(found.toList(), indexFilter)
        }

        // Standard CSS selector with optional Legado trailing `.0` / `.-1` index!
        val trailingNum = Regex("""^(.+?)\.(-?\d+)$""").find(step)
        if (trailingNum != null) {
            val css = trailingNum.groupValues[1].trim()
            val idx = trailingNum.groupValues[2].toIntOrNull()
            val list = HtmlDomParser.selectCss(roots, css)
            return applyIndexFilter(list, idx?.toString())
        }

        return HtmlDomParser.selectCss(roots, step)
    }

    private fun splitTrailingIndex(raw: String): Pair<String, String?> {
        val lastDot = raw.lastIndexOf('.')
        if (lastDot > 0) {
            val tail = raw.substring(lastDot + 1)
            if (tail.matches(Regex("""-?\d+(?::-?\d+)?"""))) {
                return raw.substring(0, lastDot) to tail
            }
        }
        return raw to null
    }

    private fun applyIndexFilter(list: List<HtmlElement>, spec: String?): List<HtmlElement> {
        if (spec.isNullOrBlank() || list.isEmpty()) return list
        if (':' in spec) {
            val parts = spec.split(':')
            val rawStart = parts.getOrNull(0)?.toIntOrNull() ?: 0
            val rawEnd = parts.getOrNull(1)?.toIntOrNull() ?: (list.size - 1)
            val s = normalizeIdx(rawStart, list.size)
            val e = normalizeIdx(rawEnd, list.size)
            return if (s <= e) list.subList(s, (e + 1).coerceAtMost(list.size)) else emptyList()
        }
        val rawIdx = spec.toIntOrNull() ?: return list
        val actual = if (rawIdx < 0) list.size + rawIdx else rawIdx
        return if (actual in list.indices) listOf(list[actual]) else emptyList()
    }

    private fun applyExclusionSlice(list: List<HtmlElement>, spec: String): List<HtmlElement> {
        if (list.isEmpty()) return emptyList()
        val excluded = HashSet<Int>()
        for (token in spec.split(':')) {
            val idx = token.trim().toIntOrNull() ?: continue
            val actual = if (idx < 0) list.size + idx else idx
            if (actual in list.indices) excluded.add(actual)
        }
        return list.filterIndexed { i, _ -> i !in excluded }
    }

    private fun normalizeIdx(raw: Int, size: Int): Int {
        val idx = if (raw < 0) size + raw else raw
        return idx.coerceIn(0, (size - 1).coerceAtLeast(0))
    }

    // --- Minimal XPath bridge (covers 90%+ of Legado XPath book sources!) ---

    private fun evalSimpleXPathElements(root: HtmlElement, xpath: String): List<HtmlElement> {
        val css = xpathToCss(xpath) ?: return emptyList()
        return HtmlDomParser.selectCss(listOf(root), css)
    }

    private fun evalSimpleXPathString(root: HtmlElement, xpath: String, preserveLineBreaks: Boolean): String {
        val clean = xpath.trim()
        val attrMatch = Regex("""^(.*)/@([a-zA-Z0-9_-]+)$""").find(clean)
        if (attrMatch != null) {
            val elemPart = attrMatch.groupValues[1].trim()
            val attrName = attrMatch.groupValues[2].lowercase()
            val nodes = if (elemPart.isEmpty() || elemPart == ".") listOf(root) else evalSimpleXPathElements(root, elemPart)
            return nodes.firstNotNullOfOrNull { it.attr(attrName).takeIf { s -> s.isNotBlank() } }.orEmpty()
        }
        val textMatch = Regex("""^(.*?)//?text\(\)$""").find(clean)
        val elemPart = textMatch?.groupValues?.get(1)?.trim() ?: clean
        val nodes = if (elemPart.isEmpty() || elemPart == ".") listOf(root) else evalSimpleXPathElements(root, elemPart)
        return nodes.mapNotNull { el ->
            (if (preserveLineBreaks) el.textNodesLines() else el.text()).takeIf { it.isNotBlank() }
        }.joinToString(if (preserveLineBreaks) "\n" else " ")
    }

    private fun xpathToCss(xpath: String): String? {
        var s = xpath.trim().removePrefix(".")
        if (s.isEmpty()) return null
        // Translate `//tag[@id='x']` -> `tag#x`, `[@class='y']` -> `[class*='y']`, `//` -> ` `, `/` -> ` > `
        s = s.replace(Regex("""\[@id\s*=\s*['"]([^'"]+)['"]\]"""), "#$1")
        s = s.replace(Regex("""\[contains\(@class\s*,\s*['"]([^'"]+)['"]\)\]"""), "[class*=\"$1\"]")
        s = s.replace(Regex("""\[@class\s*=\s*['"]([^'"]+)['"]\]"""), "[class*=\"$1\"]")
        s = s.replace(Regex("""\[@([a-zA-Z0-9_-]+)\s*=\s*['"]([^'"]+)['"]\]"""), "[$1=\"$2\"]")
        s = s.replace(Regex("""\[(\d+)\]"""), ":nth-child($1)")
        s = s.replace("//", " ")
        s = s.replace("/", " > ")
        return s.trim().removePrefix(">").trim()
    }

    // --- Pure-Kotlin JSONPath evaluator ---

    private fun evalJsonPath(root: JsonElement, rawExpr: String): List<JsonElement> {
        var expr = rawExpr.trim()
        if (expr.isEmpty() || expr == "$") return listOf(root)
        if (expr.startsWith("$.")) expr = expr.substring(2)
        else if (expr.startsWith("$")) expr = expr.substring(1)

        var current: List<JsonElement> = listOf(root)
        val tokens = tokenizeJsonPath(expr)
        for (tok in tokens) {
            if (current.isEmpty()) break
            val next = mutableListOf<JsonElement>()
            when {
                tok == "*" -> {
                    for (el in current) {
                        when (el) {
                            is JsonArray -> next.addAll(el)
                            is JsonObject -> next.addAll(el.values)
                            else -> Unit
                        }
                    }
                }
                tok.startsWith("..") -> {
                    val key = tok.substring(2)
                    for (el in current) collectRecursiveJsonKey(el, key, next)
                }
                tok.startsWith("[") && tok.endsWith("]") -> {
                    val inner = tok.substring(1, tok.length - 1).trim()
                    for (el in current) {
                        if (inner == "*") {
                            if (el is JsonArray) next.addAll(el)
                            else if (el is JsonObject) next.addAll(el.values)
                        } else {
                            val idx = inner.toIntOrNull()
                            if (idx != null && el is JsonArray) {
                                val actual = if (idx < 0) el.size + idx else idx
                                if (actual in el.indices) next.add(el[actual])
                            } else if (el is JsonObject) {
                                val key = inner.trim('\'', '"')
                                el[key]?.let { next.add(it) }
                            }
                        }
                    }
                }
                else -> {
                    for (el in current) {
                        when (el) {
                            is JsonObject -> el[tok]?.let { next.add(it) }
                            is JsonArray -> el.forEach { item ->
                                if (item is JsonObject) item[tok]?.let { next.add(it) }
                            }
                            else -> Unit
                        }
                    }
                }
            }
            current = next
        }
        return current
    }

    private fun collectRecursiveJsonKey(el: JsonElement, key: String, out: MutableList<JsonElement>) {
        when (el) {
            is JsonObject -> {
                el[key]?.let { out.add(it) }
                el.values.forEach { collectRecursiveJsonKey(it, key, out) }
            }
            is JsonArray -> el.forEach { collectRecursiveJsonKey(it, key, out) }
            else -> Unit
        }
    }

    private fun tokenizeJsonPath(expr: String): List<String> {
        val out = mutableListOf<String>()
        var i = 0
        val n = expr.length
        while (i < n) {
            when {
                expr.startsWith("..", i) -> {
                    val start = i
                    i += 2
                    while (i < n && expr[i] != '.' && expr[i] != '[') i++
                    out.add(expr.substring(start, i))
                }
                expr[i] == '.' -> i++
                expr[i] == '[' -> {
                    val end = expr.indexOf(']', i)
                    if (end < 0) break
                    out.add(expr.substring(i, end + 1))
                    i = end + 1
                }
                else -> {
                    val start = i
                    while (i < n && expr[i] != '.' && expr[i] != '[') i++
                    val part = expr.substring(start, i).trim()
                    if (part.isNotEmpty()) out.add(part)
                }
            }
        }
        return out
    }

    private fun jsonToPlainString(el: JsonElement): String = when (el) {
        is JsonPrimitive -> el.contentOrNull.orEmpty()
        is JsonArray -> el.mapNotNull { jsonToPlainString(it).takeIf { s -> s.isNotBlank() } }.joinToString("\n")
        else -> el.toString()
    }

    // --- Regex suffix & JS stripping helpers ---

    private data class SplitRegexRule(
        val core: String,
        val pattern: String?,
        val replacement: String?,
        val firstOnly: Boolean,
    )

    private fun splitRegexSuffix(rule: String): SplitRegexRule {
        val idx = rule.indexOf("##")
        if (idx < 0) return SplitRegexRule(rule, null, null, false)
        val core = rule.substring(0, idx).trim()
        val rest = rule.substring(idx + 2)
        val parts = rest.split("##")
        val pattern = parts.getOrNull(0)
        val replacement = parts.getOrNull(1) ?: ""
        val firstOnly = parts.size >= 3
        return SplitRegexRule(core, pattern, replacement, firstOnly)
    }

    private fun applyLegadoRegex(text: String, pattern: String, replacement: String, firstOnly: Boolean): String {
        val regex = runCatching { Regex(pattern) }.getOrNull() ?: return text
        return runCatching {
            if (firstOnly) regex.replaceFirst(text, replacement) else regex.replace(text, replacement)
        }.getOrDefault(text)
    }

    private fun splitRuleAndJs(rule: String): Pair<String, String?> {
        val tagMatch = JS_TAG_REGEX.find(rule)
        if (tagMatch != null) {
            val pre = rule.substring(0, tagMatch.range.first).trim()
            val script = tagMatch.groupValues[1].trim()
            return pre to script.takeIf { it.isNotEmpty() }
        }
        val atIdx = rule.indexOf("@js:", ignoreCase = true)
        if (atIdx >= 0) {
            val pre = rule.substring(0, atIdx).trim()
            val script = rule.substring(atIdx + 4).trim()
            return pre to script.takeIf { it.isNotEmpty() }
        }
        return rule to null
    }

    private fun runJs(
        script: String,
        seedResult: String,
        baseUrl: String,
        sourceUrl: String,
    ): String? = PlatformBridge.evaluateLegadoJs(
        script = script,
        result = seedResult,
        baseUrl = baseUrl,
        sourceUrl = sourceUrl,
        key = "",
        page = 1,
        ruleLookup = { contentStr, subRule ->
            getString(
                content = parseRoot(contentStr),
                rawRule = subRule,
                baseUrl = baseUrl,
                isUrl = false,
                preserveLineBreaks = true,
                sourceUrl = sourceUrl,
            )
        },
    )

    private fun contentToRawString(content: RuleContent): String = when (content) {
        is RuleContent.Html -> content.element.outerHtml()
        is RuleContent.JsonNode -> content.element.toString()
        is RuleContent.Text -> content.text
    }

    private fun toHtmlElement(content: RuleContent): HtmlElement? = when (content) {
        is RuleContent.Html -> content.element
        is RuleContent.Text -> HtmlDomParser.parse(content.text)
        is RuleContent.JsonNode -> null
    }
}
