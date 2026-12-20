package com.igprod.solaris.feature.storage.editor

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration

/*
 * The editor's colours: a page, its text and line numbers, and a colour for each kind of word, one set
 * for the day and one for the night, chosen to read well together and to keep their contrast on the page.
 */

/** The colours of the editor in one theme. */
internal class EditorColours(
    val page: Color,
    val text: Color,
    val lineNumber: Color,
    val currentLineNumber: Color,
    val gutter: Color,
    val match: Color,
    val currentMatch: Color,
    private val styles: Array<SpanStyle>,
) {
    operator fun get(token: Token): SpanStyle = styles[token.ordinal]
}

internal val DayColours = EditorColours(
    page = Color(0xFFFFFDF9),
    text = Color(0xFF24292F),
    lineNumber = Color(0xFFA8A29E),
    currentLineNumber = Color(0xFF44403C),
    gutter = Color(0xFFF7F3EE),
    match = Color(0x66FACC15),
    currentMatch = Color(0xAAF59E0B),
    styles = styles(dark = false),
)

internal val NightColours = EditorColours(
    page = Color(0xFF16171B),
    text = Color(0xFFE4E4E7),
    lineNumber = Color(0xFF5B5E66),
    currentLineNumber = Color(0xFFC9CBD1),
    gutter = Color(0xFF1B1C21),
    match = Color(0x55CA8A04),
    currentMatch = Color(0x99F59E0B),
    styles = styles(dark = true),
)

private fun styles(dark: Boolean): Array<SpanStyle> {
    fun c(day: Long, night: Long) = Color(if (dark) night else day)
    return Token.entries.map { token ->
        when (token) {
            Token.Keyword -> SpanStyle(color = c(0xFF8839EF, 0xFFC4A7FF))
            Token.Type -> SpanStyle(color = c(0xFF0E7490, 0xFF67E8F9))
            Token.Str -> SpanStyle(color = c(0xFF16803C, 0xFF9BE39F))
            Token.Number -> SpanStyle(color = c(0xFFC2410C, 0xFFFDBA74))
            Token.Comment -> SpanStyle(color = c(0xFF78716C, 0xFF7F8590), fontStyle = FontStyle.Italic)
            Token.Function -> SpanStyle(color = c(0xFF1D4ED8, 0xFF8DB8FF))
            Token.Annotation -> SpanStyle(color = c(0xFFA16207, 0xFFF5C35B))
            Token.Constant -> SpanStyle(color = c(0xFFBE185D, 0xFFF9A8D4))
            Token.Operator -> SpanStyle(color = c(0xFF57534E, 0xFFAEB4BF))
            Token.Tag -> SpanStyle(color = c(0xFFB91C1C, 0xFFFF9B9B))
            Token.Attribute -> SpanStyle(color = c(0xFFA16207, 0xFFF5C35B))
            Token.Property -> SpanStyle(color = c(0xFF0369A1, 0xFF7DD3FC))
            Token.Variable -> SpanStyle(color = c(0xFFBE123C, 0xFFFDA4AF))
            Token.Heading -> SpanStyle(color = c(0xFF1D4ED8, 0xFF8DB8FF), fontWeight = FontWeight.Bold)
            Token.Strong -> SpanStyle(fontWeight = FontWeight.Bold)
            Token.Emphasis -> SpanStyle(fontStyle = FontStyle.Italic)
            Token.Code -> SpanStyle(color = c(0xFF0F766E, 0xFF5EEAD4))
            Token.Link -> SpanStyle(color = c(0xFF2563EB, 0xFF93C5FD), textDecoration = TextDecoration.Underline)
            Token.Quote -> SpanStyle(color = c(0xFF78716C, 0xFF9CA3AF), fontStyle = FontStyle.Italic)
            Token.Added -> SpanStyle(color = c(0xFF166534, 0xFF9BE39F), background = c(0x1F22C55E, 0x2622C55E))
            Token.Removed -> SpanStyle(color = c(0xFF991B1B, 0xFFFFA3A3), background = c(0x1FEF4444, 0x29EF4444))
            Token.Hunk -> SpanStyle(color = c(0xFF8839EF, 0xFFC4A7FF), fontWeight = FontWeight.Bold)
            Token.Error -> SpanStyle(color = c(0xFFDC2626, 0xFFF87171), fontWeight = FontWeight.Bold)
            Token.Warning -> SpanStyle(color = c(0xFFB45309, 0xFFFBBF24), fontWeight = FontWeight.Bold)
            Token.Info -> SpanStyle(color = c(0xFF2563EB, 0xFF60A5FA))
            Token.Debug -> SpanStyle(color = c(0xFF78716C, 0xFF8B93A1))
            Token.Time -> SpanStyle(color = c(0xFF0E7490, 0xFF67E8F9))
            Token.Section -> SpanStyle(color = c(0xFF8839EF, 0xFFC4A7FF), fontWeight = FontWeight.Bold)
        }
    }.toTypedArray()
}
