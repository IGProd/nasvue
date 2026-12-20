package com.igprod.solaris.feature.storage.editor

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TextCodecTest {

    private fun roundTrip(bytes: ByteArray): ByteArray {
        val file = TextCodec.decode(bytes)!!
        return TextCodec.encode(file.text, file.encoding, file.lineEnding)
    }

    @Test
    fun utf8KeepsItsBytes() {
        val bytes = "café ✓\nnext\n".toByteArray(Charsets.UTF_8)
        val file = TextCodec.decode(bytes)!!
        assertEquals(TextEncoding.Utf8, file.encoding)
        assertEquals(LineEnding.Lf, file.lineEnding)
        assertArrayEquals(bytes, roundTrip(bytes))
    }

    @Test
    fun windowsLineEndingsAndMarkAreKept() {
        val bytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "a\r\nb\r\n".toByteArray()
        val file = TextCodec.decode(bytes)!!
        assertEquals(TextEncoding.Utf8Bom, file.encoding)
        assertEquals(LineEnding.CrLf, file.lineEnding)
        assertEquals("a\nb\n", file.text)
        assertArrayEquals(bytes, roundTrip(bytes))
    }

    @Test
    fun utf16WithMark() {
        val bytes = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + "hé\r\n".toByteArray(Charsets.UTF_16LE)
        val file = TextCodec.decode(bytes)!!
        assertEquals(TextEncoding.Utf16Le, file.encoding)
        assertEquals("hé\n", file.text)
        assertArrayEquals(bytes, roundTrip(bytes))
    }

    @Test
    fun latin1WhenNotUtf8() {
        val bytes = byteArrayOf('c'.code.toByte(), 0xE9.toByte(), '\n'.code.toByte())
        val file = TextCodec.decode(bytes)!!
        assertEquals(TextEncoding.Latin1, file.encoding)
        assertEquals("cé\n", file.text)
        assertArrayEquals(bytes, roundTrip(bytes))
        assertEquals(TextEncoding.Utf8, TextCodec.encodingFor("cé ✓", TextEncoding.Latin1))
    }

    @Test
    fun aNulByteIsNotText() {
        assertNull(TextCodec.decode(byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 0, 1)))
    }
}
