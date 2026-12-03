package org.jisr.app.importer

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A file turned into text, ready to be saved. [warning] is shown to the user after the import. */
data class Imported(val title: String, val text: String, val warning: String?)

class ImportException(message: String) : Exception(message)

/** Plain text files: UTF-8 normally, with the old Arabic Windows encoding as a fallback. */
object PlainText {
    fun decode(bytes: ByteArray): String {
        var start = 0
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) start = 3
        val body = ByteBuffer.wrap(bytes, start, bytes.size - start)
        return try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(body).toString()
        } catch (e: Exception) {
            String(bytes, start, bytes.size - start, Charset.forName("windows-1256"))
        }
    }
}

/** Reads the words out of a Word file's document.xml (no formatting). */
object DocxText {
    private val token = Regex(
        """<w:t(?:\s[^>]*)?>([\s\S]*?)</w:t>|</w:p>|<w:br(?:\s[^>]*)?/?>|<w:tab(?:\s[^>]*)?/?>"""
    )
    private val entity = Regex("&(#x[0-9a-fA-F]+|#[0-9]+|lt|gt|quot|apos|amp);")

    fun extract(xml: String): String {
        val out = StringBuilder()
        for (m in token.findAll(xml)) {
            val text = m.groups[1]?.value
            when {
                text != null -> out.append(unescape(text))
                m.value.startsWith("</w:p") || m.value.startsWith("<w:br") -> out.append('\n')
                else -> out.append(' ')
            }
        }
        return out.toString().replace(Regex("\n{3,}"), "\n\n").trim()
    }

    private fun unescape(s: String): String = entity.replace(s) { m ->
        when (val name = m.groupValues[1]) {
            "lt" -> "<"
            "gt" -> ">"
            "quot" -> "\""
            "apos" -> "'"
            "amp" -> "&"
            else -> {
                val code = if (name.startsWith("#x")) name.substring(2).toInt(16) else name.substring(1).toInt()
                String(Character.toChars(code))
            }
        }
    }
}

/** PDFs hard-wrap every line; join those lines back into paragraphs so reading is not chopped up. */
object PdfTextTidy {
    fun tidy(raw: String): String =
        raw.replace("\r\n", "\n")
            .split(Regex("\n\\s*\n"))
            .map { paragraph -> paragraph.lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" ") }
            .filter { it.isNotEmpty() }
            .joinToString("\n\n")
}

object TextImporter {
    private const val DOCX_MIME = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    private const val MAX_BYTES = 30L * 1024 * 1024

    const val PDF_WARNING =
        "This text came from a PDF and may have faults: Arabic letters or words can come out in the " +
            "wrong order, line breaks may be wrong, and page numbers or headings may be mixed in. " +
            "Read it through, or compare it with the PDF, before you rely on it. " +
            "The title starts with “PDF (unchecked)” so you can tell it apart."

    suspend fun fromUri(context: Context, uri: Uri): Imported = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        var name = ""
        var size = -1L
        resolver.query(uri, null, null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                c.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let { name = c.getString(it).orEmpty() }
                c.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 }?.let { size = c.getLong(it) }
            }
        }
        if (size > MAX_BYTES) throw ImportException("That file is too large to import.")
        val mime = resolver.getType(uri).orEmpty()
        val lower = name.lowercase()
        val base = name.substringBeforeLast('.', name).ifBlank { "Imported text" }

        fun open() = resolver.openInputStream(uri) ?: throw ImportException("Could not open the file.")

        when {
            lower.endsWith(".pdf") || mime == "application/pdf" -> {
                PDFBoxResourceLoader.init(context.applicationContext)
                val raw = try {
                    open().use { stream ->
                        PDDocument.load(stream).use { doc ->
                            if (doc.isEncrypted) throw ImportException("This PDF is password-protected.")
                            PDFTextStripper().getText(doc)
                        }
                    }
                } catch (e: ImportException) {
                    throw e
                } catch (e: Exception) {
                    throw ImportException("Could not read this PDF: ${e.message ?: e.javaClass.simpleName}")
                }
                val text = PdfTextTidy.tidy(raw)
                if (text.isBlank()) {
                    throw ImportException(
                        "No text was found in this PDF. It may be a scan (a picture of text), which Jisr cannot read."
                    )
                }
                Imported("PDF (unchecked): $base", text, PDF_WARNING)
            }

            lower.endsWith(".docx") || mime == DOCX_MIME -> {
                val xml = open().use { stream ->
                    ZipInputStream(stream).use { zip ->
                        var entry = zip.nextEntry
                        while (entry != null && entry.name != "word/document.xml") entry = zip.nextEntry
                        if (entry == null) throw ImportException("This does not look like a Word (.docx) file.")
                        zip.readBytes().toString(Charsets.UTF_8)
                    }
                }
                val text = DocxText.extract(xml)
                if (text.isBlank()) throw ImportException("No text was found in this Word file.")
                Imported(base, text, null)
            }

            lower.endsWith(".txt") || lower.endsWith(".md") || lower.endsWith(".markdown") ||
                lower.endsWith(".text") || mime.startsWith("text/") -> {
                val text = PlainText.decode(open().use { it.readBytes() }).replace("\r\n", "\n").trim()
                if (text.isBlank()) throw ImportException("The file is empty.")
                Imported(base, text, null)
            }

            else -> throw ImportException("Jisr can import .txt, .md, .docx and .pdf files.")
        }
    }
}
