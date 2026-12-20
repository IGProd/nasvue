package com.igprod.solaris.feature.storage.editor

/*
 * Lexers for the files that are not programs: markup (with the scripts and styles of a web page), style
 * sheets, data and configuration files, Markdown, patches, logs, Dockerfiles, Makefiles and tables.
 */

/** HTML and XML: tags, attributes and their values, comments, entities; in HTML, `<script>` and `<style>` in their own colours. */
internal class MarkupSyntax(name: String, private val script: Syntax?, private val style: Syntax?) : Syntax(name) {

    override fun line(text: CharSequence, start: Int, end: Int, state: Int, out: Spans): Int {
        var i = start
        var st = state
        while (i < end) {
            when {
                st >= STYLE -> {
                    val close = text.find("</style", i, end, ignoreCase = true)
                    val sub = style?.line(text, i, if (close < 0) end else close, st - STYLE, out) ?: 0
                    if (close < 0) return STYLE + sub
                    i = close
                    st = TEXT
                }
                st >= SCRIPT -> {
                    val close = text.find("</script", i, end, ignoreCase = true)
                    val sub = script?.line(text, i, if (close < 0) end else close, st - SCRIPT, out) ?: 0
                    if (close < 0) return SCRIPT + sub
                    i = close
                    st = TEXT
                }
                st == COMMENT -> {
                    val close = text.find("-->", i, end)
                    if (close < 0) {
                        out.add(i, end, Token.Comment)
                        return COMMENT
                    }
                    out.add(i, close + 3, Token.Comment)
                    i = close + 3
                    st = TEXT
                }
                st == CDATA -> {
                    val close = text.find("]]>", i, end)
                    if (close < 0) {
                        out.add(i, end, Token.Str)
                        return CDATA
                    }
                    out.add(i, close + 3, Token.Str)
                    i = close + 3
                    st = TEXT
                }
                st == DECLARATION -> {
                    val close = text.find(">", i, end)
                    if (close < 0) {
                        out.add(i, end, Token.Annotation)
                        return DECLARATION
                    }
                    out.add(i, close + 1, Token.Annotation)
                    i = close + 1
                    st = TEXT
                }
                st != TEXT -> {
                    val (next, nextState) = tag(text, i, end, st, out)
                    i = next
                    st = nextState
                }
                else -> {
                    val c = text[i]
                    when {
                        text.startsWithAt("<!--", i, end) -> st = COMMENT
                        text.startsWithAt("<![CDATA[", i, end) -> st = CDATA
                        text.startsWithAt("<!", i, end) || text.startsWithAt("<?", i, end) -> st = DECLARATION
                        c == '<' && i + 1 < end && (isWordStart(text[i + 1]) || text[i + 1] == '/') -> {
                            val closing = text[i + 1] == '/'
                            val nameStart = if (closing) i + 2 else i + 1
                            val nameEnd = text.wordEnd(nameStart, end, "-:.")
                            out.add(i, nameStart, Token.Operator)
                            out.add(nameStart, nameEnd, Token.Tag)
                            val tagName = text.subSequence(nameStart, nameEnd).toString().lowercase()
                            st = when {
                                !closing && script != null && tagName == "script" -> SCRIPT_TAG
                                !closing && style != null && tagName == "style" -> STYLE_TAG
                                else -> TAG
                            }
                            i = nameEnd
                        }
                        c == '&' -> {
                            val semi = text.find(";", i + 1, minOf(end, i + ENTITY_MAX))
                            if (semi > i + 1) {
                                out.add(i, semi + 1, Token.Constant)
                                i = semi + 1
                            } else {
                                i++
                            }
                        }
                        else -> i++
                    }
                }
            }
        }
        return st
    }

    /** One step inside a tag: an attribute, its value, or the tag's end. */
    private fun tag(text: CharSequence, at: Int, end: Int, state: Int, out: Spans): Pair<Int, Int> {
        val base = when (state) {
            in SCRIPT_TAG..SCRIPT_TAG + 2 -> SCRIPT_TAG
            in STYLE_TAG..STYLE_TAG + 2 -> STYLE_TAG
            else -> TAG
        }
        if (state == base + 1 || state == base + 2) {
            val close = text.find(if (state == base + 1) "\"" else "'", at, end)
            if (close < 0) {
                out.add(at, end, Token.Str)
                return end to state
            }
            out.add(at, close + 1, Token.Str)
            return close + 1 to base
        }
        val c = text[at]
        return when {
            c == '>' -> {
                out.add(at, at + 1, Token.Operator)
                at + 1 to when (base) {
                    SCRIPT_TAG -> SCRIPT
                    STYLE_TAG -> STYLE
                    else -> TEXT
                }
            }
            text.startsWithAt("/>", at, end) || text.startsWithAt("?>", at, end) -> {
                out.add(at, at + 2, Token.Operator)
                at + 2 to TEXT
            }
            c == '"' || c == '\'' -> {
                val close = text.find(c.toString(), at + 1, end)
                if (close < 0) {
                    out.add(at, end, Token.Str)
                    end to base + if (c == '"') 1 else 2
                } else {
                    out.add(at, close + 1, Token.Str)
                    close + 1 to base
                }
            }
            c == '=' -> {
                out.add(at, at + 1, Token.Operator)
                at + 1 to base
            }
            isWordStart(c) || c == ':' || c == '@' || c == '#' -> {
                val stop = text.wordEnd(at + 1, end, "-:.@")
                out.add(at, stop, Token.Attribute)
                stop to base
            }
            else -> at + 1 to base
        }
    }

    private companion object {
        const val TEXT = 0
        const val COMMENT = 1
        const val CDATA = 2
        const val DECLARATION = 3
        const val TAG = 4
        const val SCRIPT_TAG = 7
        const val STYLE_TAG = 10
        const val SCRIPT = 1_000
        const val STYLE = 100_000
        const val ENTITY_MAX = 12
    }
}

/** Style sheets (CSS, SCSS, Less): selectors, properties, values, colours, units, at-rules. */
internal class CssSyntax(name: String, private val scss: Boolean) : Syntax(name) {

    // State: the depth of braces, times two, plus one inside a comment.
    override fun line(text: CharSequence, start: Int, end: Int, state: Int, out: Spans): Int {
        var depth = state shr 1
        var i = start
        if (state and 1 == 1) {
            val close = text.find("*/", i, end)
            if (close < 0) {
                out.add(i, end, Token.Comment)
                return state
            }
            out.add(i, close + 2, Token.Comment)
            i = close + 2
        }
        var inValue = false
        while (i < end) {
            val c = text[i]
            when {
                text.startsWithAt("/*", i, end) -> {
                    val close = text.find("*/", i + 2, end)
                    if (close < 0) {
                        out.add(i, end, Token.Comment)
                        return (depth shl 1) or 1
                    }
                    out.add(i, close + 2, Token.Comment)
                    i = close + 2
                }
                scss && text.startsWithAt("//", i, end) -> {
                    out.add(i, end, Token.Comment)
                    return depth shl 1
                }
                c == '{' || c == '}' || c == ';' -> {
                    if (c == '{') depth++
                    if (c == '}') depth = maxOf(0, depth - 1)
                    inValue = false
                    out.add(i, i + 1, Token.Operator)
                    i++
                }
                c == '"' || c == '\'' -> {
                    val close = text.closing(c.toString(), i + 1, end)
                    val stop = if (close < 0) end else close + 1
                    out.add(i, stop, Token.Str)
                    i = stop
                }
                c == '@' -> {
                    val stop = text.wordEnd(i + 1, end, "-")
                    out.add(i, stop, Token.Keyword)
                    i = stop
                }
                (c == '$' && scss) || (c == '-' && text.startsWithAt("--", i, end) && !inValue && depth > 0) -> {
                    val stop = text.wordEnd(i + 1, end, "-")
                    out.add(i, stop, Token.Variable)
                    i = stop
                }
                inValue -> i = value(text, i, end, out)
                depth > 0 && !selectorAhead(text, i, end) -> {
                    when {
                        isWordStart(c) || c == '-' -> {
                            val stop = text.wordEnd(i + 1, end, "-")
                            out.add(i, stop, Token.Property)
                            i = stop
                        }
                        c == ':' -> {
                            inValue = true
                            out.add(i, i + 1, Token.Operator)
                            i++
                        }
                        else -> i++
                    }
                }
                else -> i = selector(text, i, end, out)
            }
        }
        return depth shl 1
    }

    /** In a block, a part that reaches `{` before `;` or `}` is the selector of a rule inside it. */
    private fun selectorAhead(text: CharSequence, from: Int, end: Int): Boolean {
        var k = from
        while (k < end) {
            when (text[k]) {
                '{' -> return true
                ';', '}' -> return false
            }
            k++
        }
        return false
    }

    private fun selector(text: CharSequence, at: Int, end: Int, out: Spans): Int {
        val c = text[at]
        return when {
            c == '.' || c == '#' -> {
                val stop = text.wordEnd(at + 1, end, "-")
                out.add(at, stop, if (c == '.') Token.Type else Token.Constant)
                stop
            }
            c == ':' -> {
                val from = if (text.startsWithAt("::", at, end)) at + 2 else at + 1
                val stop = text.wordEnd(from, end, "-")
                out.add(at, stop, Token.Keyword)
                stop
            }
            c == '[' -> {
                val close = text.find("]", at, end)
                val stop = if (close < 0) end else close + 1
                out.add(at, stop, Token.Attribute)
                stop
            }
            isWordStart(c) || c == '*' -> {
                val stop = text.wordEnd(at + 1, end, "-")
                out.add(at, stop, Token.Tag)
                stop
            }
            c in ">+~,&" -> {
                out.add(at, at + 1, Token.Operator)
                at + 1
            }
            else -> at + 1
        }
    }

    private fun value(text: CharSequence, at: Int, end: Int, out: Spans): Int {
        val c = text[at]
        return when {
            c == '#' -> {
                val stop = text.wordEnd(at + 1, end)
                out.add(at, stop, Token.Constant)
                stop
            }
            c.isDigit() || ((c == '.' || c == '-') && at + 1 < end && text[at + 1].isDigit()) -> {
                val stop = text.numberEnd(if (c.isDigit()) at else at + 1, end)
                out.add(at, stop, Token.Number)
                stop
            }
            c == '!' -> {
                val stop = text.wordEnd(at + 1, end)
                out.add(at, stop, Token.Keyword)
                stop
            }
            text.startsWithAt("--", at, end) -> {
                val stop = text.wordEnd(at + 2, end, "-")
                out.add(at, stop, Token.Variable)
                stop
            }
            isWordStart(c) || c == '-' -> {
                val stop = text.wordEnd(at + 1, end, "-")
                out.add(at, stop, if (text.nextNonSpace(stop, end) == '(') Token.Function else Token.Constant)
                stop
            }
            else -> at + 1
        }
    }
}

/** JSON, with comments (JSONC): keys apart from string values, numbers, true, false and null. */
internal object JsonSyntax : Syntax("JSON") {

    override fun line(text: CharSequence, start: Int, end: Int, state: Int, out: Spans): Int {
        var i = start
        if (state == 1) {
            val close = text.find("*/", i, end)
            if (close < 0) {
                out.add(i, end, Token.Comment)
                return 1
            }
            out.add(i, close + 2, Token.Comment)
            i = close + 2
        }
        while (i < end) {
            val c = text[i]
            when {
                c == '"' -> {
                    val close = text.closing("\"", i + 1, end)
                    val stop = if (close < 0) end else close + 1
                    out.add(i, stop, if (text.nextNonSpace(stop, end) == ':') Token.Property else Token.Str)
                    i = stop
                }
                c.isDigit() || (c == '-' && i + 1 < end && text[i + 1].isDigit()) -> {
                    val stop = text.numberEnd(if (c == '-') i + 1 else i, end)
                    out.add(i, stop, Token.Number)
                    i = stop
                }
                text.startsWithAt("//", i, end) -> {
                    out.add(i, end, Token.Comment)
                    return 0
                }
                text.startsWithAt("/*", i, end) -> {
                    val close = text.find("*/", i + 2, end)
                    if (close < 0) {
                        out.add(i, end, Token.Comment)
                        return 1
                    }
                    out.add(i, close + 2, Token.Comment)
                    i = close + 2
                }
                isWordStart(c) -> {
                    val stop = text.wordEnd(i, end)
                    val word = text.subSequence(i, stop).toString()
                    if (word == "true" || word == "false" || word == "null") out.add(i, stop, Token.Constant)
                    i = stop
                }
                c in "{}[],:" -> {
                    out.add(i, i + 1, Token.Operator)
                    i++
                }
                else -> i++
            }
        }
        return 0
    }
}

private val YamlConstants = setOf("true", "false", "yes", "no", "on", "off", "null", "~")
private val YamlNumber = Regex("[-+]?(?:\\d[\\d_]*(?:\\.\\d+)?(?:[eE][-+]?\\d+)?|0x[0-9a-fA-F]+|0o[0-7]+|\\.inf|\\.nan)")

/** YAML (Docker Compose, Home Assistant, Kubernetes…): keys, values, lists, anchors, tags, comments, block texts. */
internal object YamlSyntax : Syntax("YAML") {

    /** A block text (`|` or `>`) continues while lines are indented more than its key: the state is that indentation plus this. */
    private const val BLOCK = 1_000

    override fun line(text: CharSequence, start: Int, end: Int, state: Int, out: Spans): Int {
        var i = text.skipSpaces(start, end)
        val indent = i - start
        if (state >= BLOCK) {
            if (i >= end) return state
            if (indent > state - BLOCK) {
                out.add(i, end, Token.Str)
                return state
            }
        }
        if (i >= end) return 0
        if (text[i] == '#') {
            out.add(i, end, Token.Comment)
            return 0
        }
        if (i == start && (text.startsWithAt("---", i, end) || text.startsWithAt("...", i, end))) {
            out.add(i, i + 3, Token.Keyword)
            i += 3
        }
        while (i < end && text[i] == '-' && (i + 1 == end || text[i + 1] == ' ')) {
            out.add(i, i + 1, Token.Operator)
            i = text.skipSpaces(i + 1, end)
        }
        val colon = keyColon(text, i, end)
        if (colon >= 0) {
            out.add(i, colon, Token.Property)
            out.add(colon, colon + 1, Token.Operator)
            i = colon + 1
        }
        return if (value(text, i, end, out)) BLOCK + indent else 0
    }

    /** The `:` that ends a key starting at [from], or -1 when the line holds no key there. */
    private fun keyColon(text: CharSequence, from: Int, end: Int): Int {
        if (from >= end) return -1
        val first = text[from]
        if (first == '"' || first == '\'') {
            val close = text.closing(first.toString(), from + 1, end)
            val after = close + 1
            return if (close >= 0 && after < end && text[after] == ':' && (after + 1 == end || text[after + 1] == ' ')) after else -1
        }
        if (first in "[{&*!|>%@`#") return -1
        var k = from
        while (k < end) {
            val c = text[k]
            if (c == ':' && (k + 1 == end || text[k + 1] == ' ' || text[k + 1] == '\t')) return k
            if (c == '#' && text[k - 1] == ' ') return -1
            k++
        }
        return -1
    }

    /** Colours a value; true when it opens a block text. */
    private fun value(text: CharSequence, from: Int, end: Int, out: Spans): Boolean {
        val i = text.skipSpaces(from, end)
        if (i >= end) return false
        val c = text[i]
        when {
            c == '#' -> out.add(i, end, Token.Comment)
            c == '|' || c == '>' -> {
                val stop = text.wordEnd(i + 1, end, "+-")
                out.add(i, stop, Token.Operator)
                comment(text, stop, end, out)
                return true
            }
            c == '&' || c == '*' || c == '!' -> {
                val stop = text.wordEnd(i + 1, end, "-.!/:")
                out.add(i, stop, Token.Annotation)
                return value(text, stop, end, out)
            }
            c == '"' || c == '\'' -> {
                val close = text.closing(c.toString(), i + 1, end, escapes = c == '"')
                val stop = if (close < 0) end else close + 1
                out.add(i, stop, Token.Str)
                comment(text, stop, end, out)
            }
            c == '[' || c == '{' -> flow(text, i, end, out)
            else -> {
                val hash = text.find(" #", i, end)
                var stop = if (hash < 0) end else hash
                while (stop > i && (text[stop - 1] == ' ' || text[stop - 1] == '\t')) stop--
                val word = text.subSequence(i, stop).toString()
                val token = when {
                    word.lowercase() in YamlConstants -> Token.Constant
                    YamlNumber.matches(word) -> Token.Number
                    else -> Token.Str
                }
                out.add(i, stop, token)
                if (hash >= 0) out.add(hash + 1, end, Token.Comment)
            }
        }
        return false
    }

    /** `[a, b]` and `{a: 1}` written on one line. */
    private fun flow(text: CharSequence, from: Int, end: Int, out: Spans) {
        var i = from
        while (i < end) {
            val c = text[i]
            when {
                c in "[]{},:" -> {
                    out.add(i, i + 1, Token.Operator)
                    i++
                }
                c == '"' || c == '\'' -> {
                    val close = text.closing(c.toString(), i + 1, end)
                    val stop = if (close < 0) end else close + 1
                    out.add(i, stop, Token.Str)
                    i = stop
                }
                c == '#' && text[i - 1] == ' ' -> {
                    out.add(i, end, Token.Comment)
                    return
                }
                c == ' ' -> i++
                else -> {
                    var stop = i
                    while (stop < end && text[stop] !in "[]{},:" ) stop++
                    while (stop > i && text[stop - 1] == ' ') stop--
                    val word = text.subSequence(i, stop).toString()
                    out.add(i, stop, if (word.lowercase() in YamlConstants) Token.Constant else if (YamlNumber.matches(word)) Token.Number else Token.Str)
                    i = maxOf(stop, i + 1)
                }
            }
        }
    }

    private fun comment(text: CharSequence, from: Int, end: Int, out: Spans) {
        val hash = text.find("#", from, end)
        if (hash >= 0) out.add(hash, end, Token.Comment)
    }
}

/**
 * Settings files: INI, TOML, `.properties`, `.env`, systemd units, git config. With [directives] (nginx,
 * Apache and other `.conf` files), a line without `=` starts with the setting's name.
 */
internal class IniSyntax(name: String, private val directives: Boolean = false) : Syntax(name) {

    override fun line(text: CharSequence, start: Int, end: Int, state: Int, out: Spans): Int {
        var i = text.skipSpaces(start, end)
        if (i >= end) return 0
        val c = text[i]
        if (c == '#' || c == ';' || text.startsWithAt("//", i, end)) {
            out.add(i, end, Token.Comment)
            return 0
        }
        if (c == '[' || (directives && c == '<')) {
            val close = text.find(if (c == '[') "]" else ">", i, end)
            val stop = if (close < 0) end else close + 1
            out.add(i, stop, Token.Section)
            value(text, stop, end, out)
            return 0
        }
        if (text.startsWithAt("export ", i, end)) {
            out.add(i, i + 6, Token.Keyword)
            i = text.skipSpaces(i + 6, end)
        }
        val separator = separator(text, i, end)
        if (separator >= 0) {
            var keyEnd = separator
            while (keyEnd > i && (text[keyEnd - 1] == ' ' || text[keyEnd - 1] == '\t')) keyEnd--
            out.add(i, keyEnd, Token.Property)
            out.add(separator, separator + 1, Token.Operator)
            value(text, separator + 1, end, out)
        } else if (directives) {
            val stop = text.wordEnd(i, end, "-.")
            out.add(i, stop, Token.Keyword)
            value(text, stop, end, out)
        } else {
            value(text, i, end, out)
        }
        return 0
    }

    /**
     * The `=` (or `:` outside `.conf` files) after a setting's name, or -1. A name may hold spaces
     * (Samba's `server string = …`), but not the quotes, slashes or `$` of a directive's values.
     */
    private fun separator(text: CharSequence, from: Int, end: Int): Int {
        var k = from
        while (k < end) {
            val c = text[k]
            if (c == '=' || (!directives && c == ':')) {
                val key = text.subSequence(from, k).trim()
                return if (key.isNotEmpty() && key.all { isWordPart(it) || it in nameChars }) k else -1
            }
            k++
        }
        return -1
    }

    private val nameChars = if (directives) "-. \t" else "-. \t\"'@/[]"

    private fun value(text: CharSequence, from: Int, end: Int, out: Spans) {
        var i = from
        while (i < end) {
            val c = text[i]
            when {
                c == '"' || c == '\'' -> {
                    val close = text.closing(c.toString(), i + 1, end)
                    val stop = if (close < 0) end else close + 1
                    out.add(i, stop, Token.Str)
                    i = stop
                }
                c == '$' -> {
                    val stop = when {
                        i + 1 < end && text[i + 1] == '{' -> text.find("}", i, end).let { if (it < 0) end else it + 1 }
                        else -> text.wordEnd(i + 1, end)
                    }
                    out.add(i, maxOf(stop, i + 1), Token.Variable)
                    i = maxOf(stop, i + 1)
                }
                (c == '#' || c == ';') && i > from && (text[i - 1] == ' ' || text[i - 1] == '\t') && !(directives && c == ';') -> {
                    out.add(i, end, Token.Comment)
                    return
                }
                c in "{};" -> {
                    out.add(i, i + 1, Token.Operator)
                    i++
                }
                c.isDigit() && (i == from || !isWordPart(text[i - 1])) -> {
                    val stop = text.numberEnd(i, end)
                    if (stop == end || !isWordPart(text[stop])) out.add(i, stop, Token.Number)
                    i = stop
                }
                isWordStart(c) -> {
                    val stop = text.wordEnd(i, end)
                    val word = text.subSequence(i, stop).toString().lowercase()
                    if (word in IniConstants) out.add(i, stop, Token.Constant)
                    i = stop
                }
                else -> i++
            }
        }
    }

    private companion object {
        val IniConstants = setOf("true", "false", "yes", "no", "on", "off", "null", "none", "enabled", "disabled")
    }
}

/** Markdown: headings, emphasis, code, links, lists, quotes, tables, and fenced code blocks. */
internal object MarkdownSyntax : Syntax("Markdown") {

    private const val FENCE = 1

    override fun line(text: CharSequence, start: Int, end: Int, state: Int, out: Spans): Int {
        var i = text.skipSpaces(start, end)
        val fence = text.startsWithAt("```", i, end) || text.startsWithAt("~~~", i, end)
        if (state == FENCE || fence) {
            out.add(start, end, Token.Code)
            return if (state == FENCE && fence) 0 else FENCE
        }
        if (i >= end) return 0
        val c = text[i]
        if (c == '#') {
            var k = i
            while (k < end && text[k] == '#') k++
            if (k - i <= HEADING_MAX && (k == end || text[k] == ' ')) {
                out.add(i, end, Token.Heading)
                return 0
            }
        }
        if (c == '>') {
            out.add(i, end, Token.Quote)
            return 0
        }
        if (c in "-*_" && text.subSequence(i, end).count { it == c } >= 3 && text.subSequence(i, end).all { it == c || it == ' ' }) {
            out.add(i, end, Token.Operator)
            return 0
        }
        if (c in "-*+" && i + 1 < end && text[i + 1] == ' ') {
            out.add(i, i + 1, Token.Operator)
            i += 2
        } else if (c.isDigit()) {
            var k = i
            while (k < end && text[k].isDigit()) k++
            if (k + 1 < end && (text[k] == '.' || text[k] == ')') && text[k + 1] == ' ') {
                out.add(i, k + 1, Token.Operator)
                i = k + 2
            }
        }
        inline(text, i, end, out)
        return 0
    }

    private fun inline(text: CharSequence, from: Int, end: Int, out: Spans) {
        var i = from
        while (i < end) {
            val c = text[i]
            when {
                c == '`' -> {
                    val close = text.find("`", i + 1, end)
                    if (close > i) {
                        out.add(i, close + 1, Token.Code)
                        i = close + 1
                    } else {
                        i++
                    }
                }
                (c == '*' || c == '_') && i + 1 < end && text[i + 1] == c -> {
                    val close = text.find("$c$c", i + 2, end)
                    if (close > i + 2) {
                        out.add(i, close + 2, Token.Strong)
                        i = close + 2
                    } else {
                        i += 2
                    }
                }
                (c == '*' || (c == '_' && (i == from || !isWordPart(text[i - 1])))) && i + 1 < end && text[i + 1] != ' ' -> {
                    val close = text.find(c.toString(), i + 1, end)
                    if (close > i + 1) {
                        out.add(i, close + 1, Token.Emphasis)
                        i = close + 1
                    } else {
                        i++
                    }
                }
                c == '[' -> {
                    val close = text.find("]", i + 1, end)
                    val paren = if (close > i && close + 1 < end && text[close + 1] == '(') text.find(")", close + 2, end) else -1
                    if (paren > 0) {
                        out.add(i, close + 1, Token.Link)
                        out.add(close + 1, paren + 1, Token.Str)
                        i = paren + 1
                    } else {
                        i++
                    }
                }
                c == '<' && i + 1 < end && (isWordStart(text[i + 1]) || text[i + 1] == '/') -> {
                    val close = text.find(">", i, end)
                    if (close > 0) {
                        out.add(i, close + 1, if (text.startsWithAt("<http", i, end)) Token.Link else Token.Tag)
                        i = close + 1
                    } else {
                        i++
                    }
                }
                c == '|' -> {
                    out.add(i, i + 1, Token.Operator)
                    i++
                }
                else -> i++
            }
        }
    }

    private const val HEADING_MAX = 6
}

/** Patches and diffs: added and removed lines, file headers, hunks. */
internal object DiffSyntax : Syntax("Diff") {
    override fun line(text: CharSequence, start: Int, end: Int, state: Int, out: Spans): Int {
        if (start >= end) return 0
        val token = when {
            text.startsWithAt("diff ", start, end) || text.startsWithAt("index ", start, end) ||
                text.startsWithAt("+++", start, end) || text.startsWithAt("---", start, end) -> Token.Keyword
            text.startsWithAt("@@", start, end) -> Token.Hunk
            text[start] == '+' -> Token.Added
            text[start] == '-' -> Token.Removed
            else -> null
        }
        token?.let { out.add(start, end, it) }
        return 0
    }
}

/** Log files: times, levels (errors in red, warnings in amber), quoted text, tags in brackets, key=value pairs, numbers. */
internal object LogSyntax : Syntax("Log") {

    private val Times = Regex(
        "\\d{4}-\\d{2}-\\d{2}[T ]\\d{2}:\\d{2}:\\d{2}(?:[.,]\\d+)?(?:Z|[+-]\\d{2}:?\\d{2})?" +
            "|\\b(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)\\s+\\d{1,2}\\s+\\d{2}:\\d{2}:\\d{2}\\b" +
            "|\\d{4}/\\d{2}/\\d{2}(?:[ T]\\d{2}:\\d{2}:\\d{2})?|\\b\\d{2}:\\d{2}:\\d{2}(?:[.,]\\d+)?\\b",
    )
    private val Levels = Regex(
        "\\b(?:(FATAL|PANIC|EMERG|ALERT|CRIT|CRITICAL|ERROR|ERR|FAIL|FAILED|FAILURE|EXCEPTION|SEVERE)|(WARN|WARNING)|(INFO|NOTICE)|(DEBUG|TRACE|VERBOSE))\\b",
        RegexOption.IGNORE_CASE,
    )
    private val Quoted = Regex("\"[^\"]*\"")
    private val Bracketed = Regex("\\[[^\\]\\[]{1,48}\\]")
    private val Keys = Regex("\\b[A-Za-z_][\\w.-]*(?==)")
    private val Numbers = Regex("\\b\\d+(?:\\.\\d+)*\\b")

    override fun line(text: CharSequence, start: Int, end: Int, state: Int, out: Spans): Int {
        if (start >= end) return 0
        val line = text.subSequence(start, end)
        val taken = BooleanArray(line.length)
        fun mark(range: IntRange, token: Token) {
            if (range.any { taken[it] }) return
            range.forEach { taken[it] = true }
            out.add(start + range.first, start + range.last + 1, token)
        }
        Times.findAll(line).forEach { mark(it.range, Token.Time) }
        Levels.findAll(line).forEach { match ->
            val token = when {
                match.groups[1] != null -> Token.Error
                match.groups[2] != null -> Token.Warning
                match.groups[3] != null -> Token.Info
                else -> Token.Debug
            }
            mark(match.range, token)
        }
        Quoted.findAll(line).forEach { mark(it.range, Token.Str) }
        Bracketed.findAll(line).forEach { mark(it.range, Token.Annotation) }
        Keys.findAll(line).forEach { mark(it.range, Token.Property) }
        Numbers.findAll(line).forEach { mark(it.range, Token.Number) }
        return 0
    }
}

/** Dockerfiles: instructions, then their arguments coloured as shell commands, over continued lines. */
internal class DockerfileSyntax(private val shell: Syntax) : Syntax("Dockerfile") {

    private val instructions = setOf(
        "FROM", "RUN", "CMD", "LABEL", "MAINTAINER", "EXPOSE", "ENV", "ADD", "COPY", "ENTRYPOINT", "VOLUME", "USER",
        "WORKDIR", "ARG", "ONBUILD", "STOPSIGNAL", "HEALTHCHECK", "SHELL", "AS",
    )

    // State: the shell's state times two, plus one when the line before ended with a backslash.
    override fun line(text: CharSequence, start: Int, end: Int, state: Int, out: Spans): Int {
        var i = text.skipSpaces(start, end)
        if (state and 1 == 0) {
            if (i < end && text[i] == '#') {
                out.add(i, end, Token.Comment)
                return 0
            }
            val stop = text.wordEnd(i, end)
            if (text.subSequence(i, stop).toString().uppercase() in instructions) {
                out.add(i, stop, Token.Keyword)
                i = stop
            }
        }
        val shellState = shell.line(text, i, end, state shr 1, out)
        var last = end - 1
        while (last >= start && (text[last] == ' ' || text[last] == '\t')) last--
        val continued = last >= start && text[last] == '\\'
        return (shellState shl 1) or (if (continued) 1 else 0)
    }
}

/** Makefiles: targets, variables and their uses, directives, and recipes coloured as shell commands. */
internal class MakefileSyntax(private val shell: Syntax) : Syntax("Makefile") {

    private val directives = setOf(
        "include", "-include", "sinclude", "ifeq", "ifneq", "ifdef", "ifndef", "else", "endif", "define", "endef",
        "export", "unexport", "override", "vpath", ".PHONY", ".DEFAULT_GOAL",
    )

    override fun line(text: CharSequence, start: Int, end: Int, state: Int, out: Spans): Int {
        if (start < end && text[start] == '\t') {
            shell.line(text, start, end, 0, out)
            uses(text, start, end, out)
            return 0
        }
        val i = text.skipSpaces(start, end)
        if (i >= end) return 0
        if (text[i] == '#') {
            out.add(i, end, Token.Comment)
            return 0
        }
        val wordStop = text.wordEnd(i, end, "-./%")
        if (text.subSequence(i, wordStop).toString() in directives) {
            out.add(i, wordStop, Token.Keyword)
            uses(text, wordStop, end, out)
            return 0
        }
        val equals = text.find("=", i, end)
        val colon = text.find(":", i, end)
        when {
            equals > i && (colon < 0 || equals <= colon + 1) -> {
                var operator = equals
                while (operator > i && text[operator - 1] in ":?+!") operator--
                var keyEnd = operator
                while (keyEnd > i && text[keyEnd - 1] == ' ') keyEnd--
                out.add(i, keyEnd, Token.Property)
                out.add(operator, equals + 1, Token.Operator)
                uses(text, equals + 1, end, out)
            }
            colon > i -> {
                out.add(i, colon, Token.Function)
                out.add(colon, colon + 1, Token.Operator)
                uses(text, colon + 1, end, out)
            }
            else -> uses(text, i, end, out)
        }
        return 0
    }

    /** `$(VAR)`, `${VAR}` and the automatic variables (`$@`, `$<`, `$^`…), and a comment at the end. */
    private fun uses(text: CharSequence, from: Int, end: Int, out: Spans) {
        var i = from
        while (i < end) {
            val c = text[i]
            when {
                c == '$' && i + 1 < end && (text[i + 1] == '(' || text[i + 1] == '{') -> {
                    val close = text.find(if (text[i + 1] == '(') ")" else "}", i, end)
                    val stop = if (close < 0) end else close + 1
                    out.add(i, stop, Token.Variable)
                    i = stop
                }
                c == '$' && i + 1 < end && text[i + 1] in "@<^*?%+|" -> {
                    out.add(i, i + 2, Token.Variable)
                    i += 2
                }
                c == '#' && (i == from || text[i - 1] == ' ') -> {
                    out.add(i, end, Token.Comment)
                    return
                }
                else -> i++
            }
        }
    }
}

/** Tables (CSV, TSV): each column in its own colour, quoted fields over several lines included. */
internal class CsvSyntax(private val separator: Char) : Syntax("CSV") {

    private val colours = arrayOf(Token.Function, Token.Str, Token.Annotation, Token.Type, Token.Keyword, Token.Number)

    // State: 0 at the start of a row; 1 plus the column inside a quoted field that goes on to the next line.
    override fun line(text: CharSequence, start: Int, end: Int, state: Int, out: Spans): Int {
        var column = if (state > 0) state - 1 else 0
        var quoted = state > 0
        var i = start
        var fieldStart = start
        while (i < end) {
            val c = text[i]
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < end && text[i + 1] == '"') {
                        i += 2
                        continue
                    }
                    quoted = false
                }
                i++
                continue
            }
            when (c) {
                '"' -> quoted = true
                separator -> {
                    out.add(fieldStart, i, colours[column % colours.size])
                    column++
                    fieldStart = i + 1
                }
            }
            i++
        }
        out.add(fieldStart, end, colours[column % colours.size])
        return if (quoted) 1 + column else 0
    }
}
