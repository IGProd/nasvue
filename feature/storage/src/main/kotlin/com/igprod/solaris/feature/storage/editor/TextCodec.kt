package com.igprod.solaris.feature.storage.editor

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets

/*
 * The bytes of a text file and back: its encoding (UTF-8, with or without its mark, UTF-16 with its
 * mark, or Latin-1 when the bytes are not UTF-8) and its line endings are kept, so a save changes
 * only what the owner changed. A file with a NUL byte and no UTF-16 mark is not text.
 */

internal enum class TextEncoding(val label: String, val charset: Charset, private val mark: IntArray) {
    Utf8("UTF-8", StandardCharsets.UTF_8, intArrayOf()),
    Utf8Bom("UTF-8 BOM", StandardCharsets.UTF_8, intArrayOf(0xEF, 0xBB, 0xBF)),
    Utf16Le("UTF-16 LE", StandardCharsets.UTF_16LE, intArrayOf(0xFF, 0xFE)),
    Utf16Be("UTF-16 BE", StandardCharsets.UTF_16BE, intArrayOf(0xFE, 0xFF)),
    Latin1("ISO-8859-1", StandardCharsets.ISO_8859_1, intArrayOf());

    val bom: ByteArray get() = ByteArray(mark.size) { mark[it].toByte() }

    fun startsWithBom(bytes: ByteArray): Boolean =
        mark.isNotEmpty() && bytes.size >= mark.size && mark.indices.all { bytes[it].toInt() and 0xFF == mark[it] }
}

internal enum class LineEnding(val text: String, val label: String) {
    Lf("\n", "LF"),
    CrLf("\r\n", "CRLF"),
    Cr("\r", "CR"),
}

/** A file's text with `\n` line breaks, and how its bytes were written. */
internal class TextFile(val text: String, val encoding: TextEncoding, val lineEnding: LineEnding)

internal object TextCodec {

    /** The text of [bytes], or null when they are not text. */
    fun decode(bytes: ByteArray): TextFile? {
        val encoding = when {
            TextEncoding.Utf8Bom.startsWithBom(bytes) -> TextEncoding.Utf8Bom
            TextEncoding.Utf16Le.startsWithBom(bytes) -> TextEncoding.Utf16Le
            TextEncoding.Utf16Be.startsWithBom(bytes) -> TextEncoding.Utf16Be
            bytes.any { it == 0.toByte() } -> return null
            isUtf8(bytes) -> TextEncoding.Utf8
            else -> TextEncoding.Latin1
        }
        val start = encoding.bom.size
        val raw = String(bytes, start, bytes.size - start, encoding.charset)
        val lineEnding = when {
            raw.contains("\r\n") -> LineEnding.CrLf
            raw.contains('\r') -> LineEnding.Cr
            else -> LineEnding.Lf
        }
        val text = if (lineEnding == LineEnding.Lf) raw else raw.replace("\r\n", "\n").replace('\r', '\n')
        return TextFile(text, encoding, lineEnding)
    }

    /** The bytes of [text] in [encoding] with [lineEnding]. */
    fun encode(text: String, encoding: TextEncoding, lineEnding: LineEnding): ByteArray {
        val lines = if (lineEnding == LineEnding.Lf) text else text.replace("\n", lineEnding.text)
        return encoding.bom + lines.toByteArray(encoding.charset)
    }

    /** [encoding], or UTF-8 when [text] holds a character it cannot write (an emoji typed in a Latin-1 file). */
    fun encodingFor(text: String, encoding: TextEncoding): TextEncoding =
        if (encoding == TextEncoding.Latin1 && !encoding.charset.newEncoder().canEncode(text)) TextEncoding.Utf8 else encoding

    private fun isUtf8(bytes: ByteArray): Boolean = try {
        StandardCharsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
        true
    } catch (_: CharacterCodingException) {
        false
    }
}
