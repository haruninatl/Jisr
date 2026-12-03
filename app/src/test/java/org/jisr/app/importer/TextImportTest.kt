package org.jisr.app.importer

import org.junit.Assert.assertEquals
import org.junit.Test

class TextImportTest {

    private fun ar(vararg cps: Int) = cps.map { it.toChar() }.joinToString("")
    private val salam = ar(0x0633, 0x0644, 0x0627, 0x0645)

    @Test
    fun docx_paragraphsRunsAndEntities() {
        val xml = "<w:body><w:p><w:r><w:t>Hello </w:t></w:r><w:r><w:t xml:space=\"preserve\">&amp; world</w:t></w:r></w:p>" +
            "<w:p><w:r><w:t>$salam</w:t></w:r><w:r><w:br/></w:r><w:r><w:t>Two</w:t></w:r></w:p>" +
            "<w:p><w:r><w:t/></w:r></w:p><w:p><w:r><w:t>&#65;&#x42;</w:t></w:r></w:p></w:body>"
        assertEquals("Hello & world\n$salam\nTwo\n\nAB", DocxText.extract(xml))
    }

    @Test
    fun docx_tabIsASpaceAndTableTagsAreNotText() {
        val xml = "<w:tbl><w:tc><w:p><w:r><w:t>A</w:t></w:r><w:r><w:tab/></w:r><w:r><w:t>B</w:t></w:r></w:p></w:tc></w:tbl>"
        assertEquals("A B", DocxText.extract(xml))
    }

    @Test
    fun plainText_utf8WithBomIsRead() {
        val bytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + salam.toByteArray(Charsets.UTF_8)
        assertEquals(salam, PlainText.decode(bytes))
    }

    @Test
    fun plainText_oldArabicEncodingIsRecognised() {
        val bytes = salam.toByteArray(java.nio.charset.Charset.forName("windows-1256"))
        assertEquals(salam, PlainText.decode(bytes))
    }

    @Test
    fun pdfLinesAreJoinedIntoParagraphs() {
        val raw = "First line of a\nparagraph that wraps.\n\nSecond paragraph\nhere.\n"
        assertEquals("First line of a paragraph that wraps.\n\nSecond paragraph here.", PdfTextTidy.tidy(raw))
    }
}
