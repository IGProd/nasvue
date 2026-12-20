package com.igprod.solaris.feature.storage.editor

/*
 * The editor's colouring: a lexer per kind of file that reads one line at a time and hands the next line
 * what it left open (a comment, a string, a tag…), so a page of a large file is coloured without the
 * lines before it, and the whole text of a small one in a single pass.
 */

/** What a piece of text is, for its colour. */
internal enum class Token {
    Keyword, Type, Str, Number, Comment, Function, Annotation, Constant, Operator, Tag, Attribute, Property,
    Variable, Heading, Strong, Emphasis, Code, Link, Quote, Added, Removed, Hunk, Error, Warning, Info, Debug, Time, Section,
}

/** Coloured ranges of a text: start, end and token, three numbers each. */
internal class Spans {
    var size = 0
        private set
    private var data = IntArray(3 * 64)

    fun add(start: Int, end: Int, token: Token) {
        if (end <= start) return
        if (3 * size + 3 > data.size) data = data.copyOf(data.size * 2)
        data[3 * size] = start
        data[3 * size + 1] = end
        data[3 * size + 2] = token.ordinal
        size++
    }

    fun start(index: Int): Int = data[3 * index]
    fun end(index: Int): Int = data[3 * index + 1]
    fun token(index: Int): Token = Tokens[data[3 * index + 2]]

    fun clear() {
        size = 0
    }

    private companion object {
        val Tokens = Token.entries.toTypedArray()
    }
}

internal abstract class Syntax(val name: String) {
    /**
     * Colours text[start, end) — a line without its line break, or a part of one — into [out], from
     * [state], what the line before left open (0: nothing); returns what this line leaves open.
     */
    abstract fun line(text: CharSequence, start: Int, end: Int, state: Int, out: Spans): Int
}

/** Colours all of [text], line after line, into [out]. */
internal fun Syntax.colour(text: CharSequence, out: Spans) {
    var state = 0
    var start = 0
    val length = text.length
    while (true) {
        var end = start
        while (end < length && text[end] != '\n') end++
        state = line(text, start, end, state, out)
        if (end >= length) break
        start = end + 1
    }
}

/** A text without colours. */
internal object PlainSyntax : Syntax("Text") {
    override fun line(text: CharSequence, start: Int, end: Int, state: Int, out: Spans): Int = 0
}

internal fun CharSequence.startsWithAt(prefix: String, at: Int, end: Int, ignoreCase: Boolean = false): Boolean {
    if (at < 0 || at + prefix.length > end) return false
    for (k in prefix.indices) {
        val a = this[at + k]
        val b = prefix[k]
        if (a != b && !(ignoreCase && a.equals(b, ignoreCase = true))) return false
    }
    return true
}

/** Where [needle] starts in [from, end), or -1. */
internal fun CharSequence.find(needle: String, from: Int, end: Int, ignoreCase: Boolean = false): Int {
    var i = from
    while (i + needle.length <= end) {
        if (startsWithAt(needle, i, end, ignoreCase)) return i
        i++
    }
    return -1
}

/** Where [delimiter] closes a string that started before [from], skipping characters after a backslash; -1 when the line ends first. */
internal fun CharSequence.closing(delimiter: String, from: Int, end: Int, escapes: Boolean = true): Int {
    var i = from
    while (i < end) {
        if (escapes && this[i] == '\\') {
            i += 2
            continue
        }
        if (startsWithAt(delimiter, i, end)) return i
        i++
    }
    return -1
}

internal fun isWordStart(c: Char): Boolean = c.isLetter() || c == '_'

internal fun isWordPart(c: Char): Boolean = c.isLetterOrDigit() || c == '_'

internal fun CharSequence.wordEnd(from: Int, end: Int, extra: String = ""): Int {
    var i = from
    while (i < end && (isWordPart(this[i]) || this[i] in extra)) i++
    return i
}

/** The end of a number at [from]: hex, binary or octal, decimals, an exponent, and a unit or suffix (10L, 2.5f, 12px). */
internal fun CharSequence.numberEnd(from: Int, end: Int): Int {
    var i = from
    if (i + 1 < end && this[i] == '0' && this[i + 1].lowercaseChar() in "xbo") {
        i += 2
        while (i < end && (this[i].isLetterOrDigit() || this[i] == '_')) i++
        return i
    }
    while (i < end && (this[i].isDigit() || this[i] == '_')) i++
    if (i + 1 < end && this[i] == '.' && this[i + 1].isDigit()) {
        i++
        while (i < end && (this[i].isDigit() || this[i] == '_')) i++
    }
    if (i < end && (this[i] == 'e' || this[i] == 'E')) {
        var j = i + 1
        if (j < end && (this[j] == '+' || this[j] == '-')) j++
        if (j < end && this[j].isDigit()) {
            i = j
            while (i < end && this[i].isDigit()) i++
        }
    }
    while (i < end && (this[i].isLetter() || this[i] == '%')) i++
    return i
}

/** The first character at or after [from] that is not a space or a tab, or null at the end. */
internal fun CharSequence.nextNonSpace(from: Int, end: Int): Char? {
    var i = from
    while (i < end && (this[i] == ' ' || this[i] == '\t')) i++
    return if (i < end) this[i] else null
}

internal fun CharSequence.skipSpaces(from: Int, end: Int): Int {
    var i = from
    while (i < end && (this[i] == ' ' || this[i] == '\t')) i++
    return i
}

private const val OPERATORS = "+-*/%=<>!&|^~?:;,.{}()[]@"

/**
 * Programming and scripting languages: comments, strings (some over several lines), numbers, words
 * the language keeps, types, constants and known functions, calls, annotations and variables.
 */
internal class CodeSyntax(
    name: String,
    keywords: String,
    types: String = "",
    constants: String = "",
    builtins: String = "",
    private val lineComments: List<String> = listOf("//"),
    private val block: Pair<String, String>? = "/*" to "*/",
    private val quotes: String = "\"'",
    /** Strings that may run over several lines, by their delimiter. */
    private val multiline: List<String> = emptyList(),
    private val annotation: Char? = null,
    private val variable: Char? = null,
    private val ignoreCase: Boolean = false,
    /** Words starting with a capital are types (Kotlin, Java, Swift…); in capitals only, constants. */
    private val capitalTypes: Boolean = false,
    /** `'` holds one character (C, Java, Rust): a lone one, like Rust's lifetimes, starts no string. */
    private val charQuote: Boolean = false,
    /** `#` starts a comment at the start of a word only, as in shells (`$#`, `a#b` are not comments). */
    private val hashComment: Boolean = false,
    /** C's `#include`, `#define`… lines. */
    private val preprocessor: Boolean = false,
    /** More characters words may hold (`?` and `!` in Ruby). */
    private val wordExtra: String = "",
) : Syntax(name) {

    private val keywords = words(keywords)
    private val types = words(types)
    private val constants = words(constants)
    private val builtins = words(builtins)

    private fun words(list: String): Set<String> =
        list.split(' ', '\n').filter { it.isNotEmpty() }.map { if (ignoreCase) it.lowercase() else it }.toHashSet()

    override fun line(text: CharSequence, start: Int, end: Int, state: Int, out: Spans): Int {
        var i = start
        if (state == BLOCK && block != null) {
            val close = text.find(block.second, i, end)
            if (close < 0) {
                out.add(i, end, Token.Comment)
                return BLOCK
            }
            out.add(i, close + block.second.length, Token.Comment)
            i = close + block.second.length
        } else if (state >= STRING) {
            val delimiter = multiline.getOrNull(state - STRING) ?: return 0
            val close = text.closing(delimiter, i, end)
            if (close < 0) {
                out.add(i, end, Token.Str)
                return state
            }
            out.add(i, close + delimiter.length, Token.Str)
            i = close + delimiter.length
        } else if (preprocessor) {
            val first = text.skipSpaces(i, end)
            if (first < end && text[first] == '#') {
                val directive = text.wordEnd(text.skipSpaces(first + 1, end), end)
                out.add(first, directive, Token.Annotation)
                i = directive
                val open = text.skipSpaces(i, end)
                if (open < end && text[open] == '<') {
                    val close = text.find(">", open, end)
                    if (close > 0) {
                        out.add(open, close + 1, Token.Str)
                        i = close + 1
                    }
                }
            }
        }
        while (i < end) {
            val c = text[i]
            // A block comment first: Lua's `--[[` starts like its line comments.
            if (block != null && text.startsWithAt(block.first, i, end)) {
                val close = text.find(block.second, i + block.first.length, end)
                if (close < 0) {
                    out.add(i, end, Token.Comment)
                    return BLOCK
                }
                out.add(i, close + block.second.length, Token.Comment)
                i = close + block.second.length
                continue
            }
            if (commentAt(text, i, start, end)) {
                out.add(i, end, Token.Comment)
                return 0
            }
            val opened = multiline.indexOfFirst { text.startsWithAt(it, i, end) }
            if (opened >= 0) {
                val delimiter = multiline[opened]
                val close = text.closing(delimiter, i + delimiter.length, end)
                if (close < 0) {
                    out.add(i, end, Token.Str)
                    return STRING + opened
                }
                out.add(i, close + delimiter.length, Token.Str)
                i = close + delimiter.length
                continue
            }
            if (c in quotes) {
                if (c == '\'' && charQuote) {
                    val close = text.closing("'", i + 1, minOf(end, i + CHAR_LITERAL_MAX))
                    if (close < 0) {
                        i++
                        continue
                    }
                    out.add(i, close + 1, Token.Str)
                    i = close + 1
                    continue
                }
                val close = text.closing(c.toString(), i + 1, end)
                val stop = if (close < 0) end else close + 1
                out.add(i, stop, Token.Str)
                i = stop
                continue
            }
            if (c.isDigit() && (i == start || !isWordPart(text[i - 1]))) {
                val stop = text.numberEnd(i, end)
                out.add(i, stop, Token.Number)
                i = stop
                continue
            }
            if (annotation != null && c == annotation && i + 1 < end && isWordStart(text[i + 1])) {
                val stop = text.wordEnd(i + 1, end, ".")
                out.add(i, stop, Token.Annotation)
                i = stop
                continue
            }
            if (variable != null && c == variable) {
                val stop = variableEnd(text, i, end)
                if (stop > i + 1) {
                    out.add(i, stop, Token.Variable)
                    i = stop
                    continue
                }
            }
            if (isWordStart(c)) {
                val stop = text.wordEnd(i, end, wordExtra)
                tokenOf(text, i, stop, end)?.let { out.add(i, stop, it) }
                i = stop
                continue
            }
            if (c in OPERATORS) {
                var stop = i + 1
                while (stop < end && text[stop] in OPERATORS && !commentAt(text, stop, start, end) &&
                    (block == null || !text.startsWithAt(block.first, stop, end))
                ) {
                    stop++
                }
                out.add(i, stop, Token.Operator)
                i = stop
                continue
            }
            i++
        }
        return 0
    }

    private fun commentAt(text: CharSequence, at: Int, start: Int, end: Int): Boolean = lineComments.any { mark ->
        text.startsWithAt(mark, at, end, ignoreCase) &&
            (!hashComment || mark != "#" || at == start || text[at - 1] == ' ' || text[at - 1] == '\t' || text[at - 1] == ';')
    }

    private fun tokenOf(text: CharSequence, from: Int, to: Int, end: Int): Token? {
        val raw = text.subSequence(from, to).toString()
        val word = if (ignoreCase) raw.lowercase() else raw
        return when {
            word in keywords -> Token.Keyword
            word in constants -> Token.Constant
            word in types -> Token.Type
            word in builtins -> Token.Function
            // A call before a capital: C#'s methods, Compose's functions and constructors read as calls.
            text.nextNonSpace(to, end) == '(' -> Token.Function
            capitalTypes && raw[0].isUpperCase() ->
                if (raw.length > 1 && raw.none { it.isLowerCase() }) Token.Constant else Token.Type
            else -> null
        }
    }

    /** The end of a variable at [at]: `$name`, `${…}`, `$1`, `$@` in shells and PHP; `%NAME%` in batch files. */
    private fun variableEnd(text: CharSequence, at: Int, end: Int): Int {
        val next = at + 1
        if (next >= end) return next
        if (variable == '%') {
            if (text[next].isDigit() || text[next] == '~') return next + 1
            val close = text.find("%", next, end)
            return if (close > next) close + 1 else next
        }
        return when {
            text[next] == '{' -> text.find("}", next, end).let { if (it < 0) end else it + 1 }
            isWordStart(text[next]) -> text.wordEnd(next, end)
            text[next].isDigit() || text[next] in "@#?*!$-" -> next + 1
            else -> next
        }
    }

    private companion object {
        const val BLOCK = 1
        const val STRING = 2
        const val CHAR_LITERAL_MAX = 12
    }
}
