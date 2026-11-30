package io.miuixreader.engine.source

sealed interface HtmlNode

data class HtmlTextNode(val text: String) : HtmlNode

class HtmlElement(
    val tag: String,
    val attrs: Map<String, String>,
    val parent: HtmlElement? = null,
) : HtmlNode {
    val children: MutableList<HtmlNode> = mutableListOf()

    val elementChildren: List<HtmlElement>
        get() = children.filterIsInstance<HtmlElement>()

    fun attr(name: String): String =
        attrs[name.lowercase()] ?: ""

    fun id(): String = attr("id")

    fun classList(): List<String> =
        attr("class").split(Regex("""\s+""")).filter { it.isNotEmpty() }

    fun hasClass(name: String): Boolean =
        classList().any { it.equals(name, ignoreCase = true) }

    fun ownText(): String = buildString {
        for (c in children) {
            if (c is HtmlTextNode) append(c.text)
        }
    }.trim()

    fun text(): String {
        val sb = StringBuilder()
        collectText(this, sb, preserveLineBreaks = false)
        return sb.toString().replace(Regex("""\s+"""), " ").trim()
    }

    fun textNodesLines(): String {
        val sb = StringBuilder()
        collectText(this, sb, preserveLineBreaks = true)
        return sb.toString()
            .lineSequence()
            .map { it.replace('\u00A0', ' ').replace('\u3000', ' ').trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
    }

    fun outerHtml(): String {
        val sb = StringBuilder()
        serialize(this, sb)
        return sb.toString()
    }

    fun innerHtml(): String {
        val sb = StringBuilder()
        for (c in children) {
            when (c) {
                is HtmlTextNode -> sb.append(c.text)
                is HtmlElement -> serialize(c, sb)
            }
        }
        return sb.toString()
    }

    fun descendants(): List<HtmlElement> {
        val out = ArrayList<HtmlElement>()
        fun walk(el: HtmlElement) {
            for (c in el.children) {
                if (c is HtmlElement) {
                    out.add(c)
                    walk(c)
                }
            }
        }
        walk(this)
        return out
    }

    companion object {
        private val BLOCK_TAGS = setOf(
            "p", "div", "br", "hr", "li", "tr", "h1", "h2", "h3", "h4", "h5", "h6",
            "blockquote", "section", "article", "dd", "dt", "header", "footer",
        )

        private fun collectText(el: HtmlElement, sb: StringBuilder, preserveLineBreaks: Boolean) {
            for (c in el.children) {
                when (c) {
                    is HtmlTextNode -> sb.append(c.text)
                    is HtmlElement -> {
                        if (c.tag == "script" || c.tag == "style" || c.tag == "noscript") continue
                        if (c.tag == "br" || c.tag == "hr") {
                            sb.append(if (preserveLineBreaks) "\n" else " ")
                        } else {
                            if (preserveLineBreaks && c.tag in BLOCK_TAGS && sb.isNotEmpty() && sb.last() != '\n') {
                                sb.append('\n')
                            }
                            collectText(c, sb, preserveLineBreaks)
                            if (preserveLineBreaks && c.tag in BLOCK_TAGS && sb.isNotEmpty() && sb.last() != '\n') {
                                sb.append('\n')
                            }
                        }
                    }
                }
            }
        }

        private val VOID_SERIALIZE_TAGS = setOf(
            "area", "base", "br", "col", "embed", "hr", "img", "input", "link", "meta", "param", "source", "track", "wbr",
        )

        private fun serialize(el: HtmlElement, sb: StringBuilder) {
            sb.append('<').append(el.tag)
            for ((k, v) in el.attrs) {
                sb.append(' ').append(k).append("=\"").append(v).append('"')
            }
            if (el.tag in VOID_SERIALIZE_TAGS && el.children.isEmpty()) {
                sb.append("/>")
                return
            }
            sb.append('>')
            for (c in el.children) {
                when (c) {
                    is HtmlTextNode -> sb.append(c.text)
                    is HtmlElement -> serialize(c, sb)
                }
            }
            sb.append("</").append(el.tag).append('>')
        }
    }
}

/**
 * Fast, resilient pure-Kotlin HTML DOM parser + CSS / Legado shorthand selector engine.
 * Designed for real-world messy Chinese novel web pages (unclosed tags, GBK/UTF-8 entities, scripts).
 */
object HtmlDomParser {

    private val VOID_TAGS = setOf(
        "area", "base", "br", "col", "embed", "hr", "img", "input",
        "link", "meta", "param", "source", "track", "wbr",
    )
    private val RAW_TEXT_TAGS = setOf("script", "style", "textarea", "title")
    private val AUTO_CLOSE_SIBLING_TAGS = setOf("p", "li", "dd", "dt", "tr", "td", "th", "option")

    fun parse(html: String): HtmlElement {
        val root = HtmlElement(tag = "document", attrs = emptyMap())
        val stack = ArrayDeque<HtmlElement>()
        stack.addLast(root)

        val n = html.length
        var i = 0

        while (i < n) {
            val lt = html.indexOf('<', i)
            if (lt < 0) {
                val tail = decodeHtmlEntities(html.substring(i))
                if (tail.isNotEmpty()) stack.last().children.add(HtmlTextNode(tail))
                break
            }
            if (lt > i) {
                val txt = decodeHtmlEntities(html.substring(i, lt))
                if (txt.isNotEmpty()) stack.last().children.add(HtmlTextNode(txt))
            }

            // Comment `<!-- ... -->`
            if (html.startsWith("<!--", lt)) {
                val end = html.indexOf("-->", lt + 4)
                i = if (end >= 0) end + 3 else n
                continue
            }
            // DOCTYPE / CDATA / XML processing instruction
            if (lt + 1 < n && (html[lt + 1] == '!' || html[lt + 1] == '?')) {
                val end = html.indexOf('>', lt + 2)
                i = if (end >= 0) end + 1 else n
                continue
            }

            // Closing tag `</tag>`
            if (lt + 1 < n && html[lt + 1] == '/') {
                val gt = html.indexOf('>', lt + 2)
                if (gt < 0) break
                val closeTag = html.substring(lt + 2, gt).trim().lowercase()
                // Pop back to matching tag if present in stack (keep root at index 0)
                val matchIdx = stack.indexOfLast { it.tag == closeTag }
                if (matchIdx > 0) {
                    while (stack.size > matchIdx) {
                        stack.removeLast()
                    }
                }
                i = gt + 1
                continue
            }

            // Opening tag `<tag attr="val" ...>`
            val gt = findTagEnd(html, lt + 1)
            if (gt < 0) break
            val rawTagInner = html.substring(lt + 1, gt).trim()
            val selfClosing = rawTagInner.endsWith("/")
            val tagBody = if (selfClosing) rawTagInner.dropLast(1).trim() else rawTagInner
            val spaceIdx = tagBody.indexOfFirst { it.isWhitespace() }
            val tagName = (if (spaceIdx < 0) tagBody else tagBody.substring(0, spaceIdx)).lowercase()
            if (tagName.isEmpty() || !tagName[0].isLetter()) {
                i = gt + 1
                continue
            }

            val attrs = if (spaceIdx >= 0) parseAttributes(tagBody.substring(spaceIdx + 1)) else emptyMap()

            // Auto-close unclosed sibling tags like `<li>...<li>...` or `<dd>...<dd>...`
            if (tagName in AUTO_CLOSE_SIBLING_TAGS && stack.size > 1 && stack.last().tag == tagName) {
                stack.removeLast()
            }

            val parent = stack.last()
            val el = HtmlElement(tag = tagName, attrs = attrs, parent = parent)
            parent.children.add(el)

            i = gt + 1

            if (!selfClosing && tagName !in VOID_TAGS) {
                if (tagName in RAW_TEXT_TAGS) {
                    val closeMarker = "</$tagName"
                    val closePos = html.indexOf(closeMarker, i, ignoreCase = true)
                    if (closePos >= 0) {
                        val content = html.substring(i, closePos)
                        if (content.isNotEmpty()) el.children.add(HtmlTextNode(content))
                        val closeGt = html.indexOf('>', closePos + closeMarker.length)
                        i = if (closeGt >= 0) closeGt + 1 else n
                    } else {
                        i = n
                    }
                } else {
                    stack.addLast(el)
                }
            }
        }
        return root
    }

    /**
     * Evaluates a standard CSS selector (supports `#id`, `.class`, `tag`, `tag.cls#id`, `[attr]`,
     * `[attr=val]`, `[attr*=val]`, `>` direct child, space descendant, `,` union, `:nth-child(n)`).
     */
    fun selectCss(roots: List<HtmlElement>, selector: String): List<HtmlElement> {
        val trimmed = selector.trim()
        if (trimmed.isEmpty()) return roots
        val results = LinkedHashSet<HtmlElement>()
        for (branch in splitTopLevel(trimmed, ',')) {
            val tokens = tokenizeCssCombinators(branch.trim())
            if (tokens.isEmpty()) continue
            var current = roots
            var directChild = false
            for (tok in tokens) {
                if (tok == ">") {
                    directChild = true
                    continue
                }
                val next = LinkedHashSet<HtmlElement>()
                for (node in current) {
                    val pool = if (directChild) node.elementChildren else node.descendants()
                    for (cand in pool) {
                        if (matchesSimpleSelector(cand, tok)) {
                            next.add(cand)
                        }
                    }
                }
                current = next.toList()
                directChild = false
                if (current.isEmpty()) break
            }
            results.addAll(current)
        }
        return results.toList()
    }

    private fun matchesSimpleSelector(el: HtmlElement, sel: String): Boolean {
        if (sel == "*") return true
        var rest = sel

        // Optional `:nth-child(n)` / `:first-child` / `:last-child`
        var nthWanted: Int? = null
        var firstChild = false
        var lastChild = false
        val colonIdx = rest.indexOf(':')
        if (colonIdx >= 0) {
            val pseudo = rest.substring(colonIdx + 1).lowercase()
            rest = rest.substring(0, colonIdx)
            when {
                pseudo == "first-child" -> firstChild = true
                pseudo == "last-child" -> lastChild = true
                pseudo.startsWith("nth-child(") && pseudo.endsWith(")") -> {
                    nthWanted = pseudo.removePrefix("nth-child(").removeSuffix(")").trim().toIntOrNull()
                }
                pseudo.startsWith("eq(") && pseudo.endsWith(")") -> {
                    nthWanted = pseudo.removePrefix("eq(").removeSuffix(")").trim().toIntOrNull()?.plus(1)
                }
            }
        }

        // Attribute filters `[attr]`, `[attr=val]`, `[attr*=val]`, `[attr^=val]`, `[attr$=val]`
        val attrConditions = mutableListOf<Triple<String, String, String>>()
        val attrRegex = Regex("""\[([^\]=~*^$|]+)(?:([*^$|]?=)["']?([^"'\]]*)["']?)?]""")
        for (m in attrRegex.findAll(rest)) {
            attrConditions.add(Triple(m.groupValues[1].trim().lowercase(), m.groupValues[2], m.groupValues[3]))
        }
        rest = rest.replace(attrRegex, "")

        // Parse tag, #id, .class1.class2
        var wantedTag: String? = null
        var wantedId: String? = null
        val wantedClasses = mutableListOf<String>()

        var idx = 0
        val len = rest.length
        while (idx < len) {
            when (rest[idx]) {
                '#' -> {
                    val start = idx + 1
                    idx = start
                    while (idx < len && rest[idx] != '.' && rest[idx] != '#') idx++
                    wantedId = rest.substring(start, idx)
                }
                '.' -> {
                    val start = idx + 1
                    idx = start
                    while (idx < len && rest[idx] != '.' && rest[idx] != '#') idx++
                    val cls = rest.substring(start, idx)
                    if (cls.isNotEmpty()) wantedClasses.add(cls)
                }
                else -> {
                    val start = idx
                    while (idx < len && rest[idx] != '.' && rest[idx] != '#') idx++
                    val t = rest.substring(start, idx)
                    if (t.isNotEmpty() && t != "*") wantedTag = t.lowercase()
                }
            }
        }

        if (wantedTag != null && el.tag != wantedTag) return false
        if (wantedId != null && el.id() != wantedId) return false
        for (cls in wantedClasses) {
            if (!el.hasClass(cls)) return false
        }
        for ((attrName, op, wantedVal) in attrConditions) {
            val actual = el.attrs[attrName] ?: return false
            val matched = when (op) {
                "" -> true
                "=" -> actual == wantedVal
                "*=" -> actual.contains(wantedVal, ignoreCase = true)
                "^=" -> actual.startsWith(wantedVal, ignoreCase = true)
                "$=" -> actual.endsWith(wantedVal, ignoreCase = true)
                else -> true
            }
            if (!matched) return false
        }
        if (firstChild || lastChild || nthWanted != null) {
            val siblings = el.parent?.elementChildren ?: return false
            val pos = siblings.indexOf(el)
            if (pos < 0) return false
            if (firstChild && pos != 0) return false
            if (lastChild && pos != siblings.lastIndex) return false
            if (nthWanted != null && pos + 1 != nthWanted) return false
        }
        return true
    }

    private fun tokenizeCssCombinators(input: String): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var inBracket = false
        var inQuote: Char? = null

        fun flush() {
            val s = cur.toString().trim()
            if (s.isNotEmpty()) out.add(s)
            cur.clear()
        }

        for (ch in input) {
            if (inQuote != null) {
                cur.append(ch)
                if (ch == inQuote) inQuote = null
                continue
            }
            when (ch) {
                '"', '\'' -> {
                    inQuote = ch
                    cur.append(ch)
                }
                '[' -> {
                    inBracket = true
                    cur.append(ch)
                }
                ']' -> {
                    inBracket = false
                    cur.append(ch)
                }
                '>' -> if (!inBracket) {
                    flush()
                    out.add(">")
                } else cur.append(ch)
                ' ', '\t', '\n' -> if (!inBracket) {
                    flush()
                } else cur.append(ch)
                else -> cur.append(ch)
            }
        }
        flush()
        return out
    }

    private fun splitTopLevel(input: String, delimiter: Char): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var depth = 0
        var quote: Char? = null
        for (ch in input) {
            if (quote != null) {
                cur.append(ch)
                if (ch == quote) quote = null
                continue
            }
            when (ch) {
                '"', '\'' -> { quote = ch; cur.append(ch) }
                '[', '(' -> { depth++; cur.append(ch) }
                ']', ')' -> { if (depth > 0) depth--; cur.append(ch) }
                delimiter -> if (depth == 0) {
                    out.add(cur.toString())
                    cur.clear()
                } else cur.append(ch)
                else -> cur.append(ch)
            }
        }
        out.add(cur.toString())
        return out
    }

    private fun findTagEnd(html: String, start: Int): Int {
        var quote: Char? = null
        var i = start
        while (i < html.length) {
            val c = html[i]
            if (quote != null) {
                if (c == quote) quote = null
            } else {
                when (c) {
                    '"', '\'' -> quote = c
                    '>' -> return i
                }
            }
            i++
        }
        return -1
    }

    private val ATTR_REGEX = Regex("""([a-zA-Z0-9_:\-]+)(?:\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'=<>`]+)))?""")

    private fun parseAttributes(raw: String): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        for (m in ATTR_REGEX.findAll(raw)) {
            val k = m.groupValues[1].lowercase()
            val v = m.groupValues[2].ifEmpty { m.groupValues[3].ifEmpty { m.groupValues[4] } }
            map[k] = decodeHtmlEntities(v)
        }
        return map
    }

    private val NUM_ENTITY_REGEX = Regex("""&#(x?[0-9a-fA-F]+);""")

    fun decodeHtmlEntities(text: String): String {
        if ('&' !in text) return text
        val named = text
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&#39;", "'")
            .replace("&mdash;", "—")
            .replace("&ndash;", "–")
            .replace("&hellip;", "…")
            .replace("&ldquo;", "“")
            .replace("&rdquo;", "”")
            .replace("&lsquo;", "‘")
            .replace("&rsquo;", "’")
            .replace("&middot;", "·")
        return NUM_ENTITY_REGEX.replace(named) { m ->
            val raw = m.groupValues[1]
            val cp = if (raw.startsWith("x", ignoreCase = true)) {
                raw.substring(1).toIntOrNull(16)
            } else {
                raw.toIntOrNull(10)
            }
            if (cp != null && cp in 1..0xFFFF) cp.toChar().toString() else ""
        }
    }
}
