package uz.sinov.ilova.data

import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.charset.Charset
import java.util.Locale
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

/** Matni foydalanuvçiga özgarişsiz körsatiladigan xato. */
class ImportException(message: String) : IllegalArgumentException(message)

private const val UNSUPPORTED =
    "Bu fayl turi öqilmaydi. Word (.docx), Excel (.xlsx), CSV yoki matn faylini tanlang."

/** Word (.docx), Excel (.xlsx), CSV va oddiy matn fayllarini öqiydi. */
object FileReader {
    const val MAX_BYTES = 20 * 1024 * 1024

    fun parse(name: String, bytes: ByteArray): ParseResult {
        val lower = name.lowercase(Locale.ROOT)
        if (bytes.size >= 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) {
            val entries = unzip(bytes)
            return when {
                "word/document.xml" in entries -> fromDocx(entries.getValue("word/document.xml"))
                entries.keys.any { it.startsWith("xl/worksheets/") } -> Parsers.fromRows(xlsxRows(entries))
                else -> throw ImportException(UNSUPPORTED)
            }
        }
        if (bytes.size >= 2 && bytes[0] == 0xD0.toByte() && bytes[1] == 0xCF.toByte()) {
            throw ImportException("Bu eski .doc yoki .xls format. Faylni .docx yoki .xlsx qilib saqlang.")
        }
        if (String(bytes, 0, minOf(bytes.size, 4), Charsets.US_ASCII) == "%PDF") {
            throw ImportException(UNSUPPORTED)
        }
        val text = decode(bytes)
        // Matn faylida nol belgi bölmaydi: rasm, arxiv va şunga öxşaşlar
        if (0.toChar() in text) throw ImportException(UNSUPPORTED)
        return if (lower.endsWith(".csv")) Parsers.fromRows(Parsers.csvRows(text)) else Parsers.fromText(text)
    }

    /** Oddiy matn fayli bölsa matni, aks holda (Word, Excel, rasm va h.k.) null. */
    fun plainText(bytes: ByteArray): String? {
        val start = String(bytes, 0, minOf(bytes.size, 4), Charsets.ISO_8859_1)
        if (start.startsWith("PK") || start.startsWith("%PDF") || start.startsWith("ÐÏ")) return null
        return decode(bytes).takeIf { 0.toChar() !in it }
    }

    /** Oqimni çegara bilan öqiydi: juda katta fayl xotirani töldirmasin. */
    fun readLimited(input: InputStream, limit: Int = MAX_BYTES): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            if (out.size() + n > limit) throw ImportException("Fayl juda katta (20 MB dan oşmasin).")
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    }

    private fun decode(bytes: ByteArray): String {
        // Windows'dagi "Unicode" matn fayli UTF-16 böladi
        if (bytes.size >= 2) {
            val first = bytes[0].toInt() and 0xFF
            val second = bytes[1].toInt() and 0xFF
            if ((first == 0xFF && second == 0xFE) || (first == 0xFE && second == 0xFF)) {
                return String(bytes, Charsets.UTF_16)
            }
        }
        val utf8 = String(bytes, Charsets.UTF_8)
        val broken = 0xFFFD.toChar()
        return if (broken in utf8) String(bytes, Charset.forName("windows-1251")) else utf8
    }

    private fun unzip(bytes: ByteArray): Map<String, ByteArray> {
        val entries = mutableMapOf<String, ByteArray>()
        var total = 0
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name
                val wanted = name == "word/document.xml" ||
                    name == "xl/sharedStrings.xml" ||
                    (name.startsWith("xl/worksheets/") && name.endsWith(".xml"))
                if (!wanted) continue
                val data = readLimited(zip, MAX_BYTES - total)
                total += data.size
                entries[name] = data
            }
        }
        return entries
    }

    private fun xml(bytes: ByteArray): Element {
        val head = String(bytes, 0, minOf(bytes.size, 2048), Charsets.UTF_8)
        if ("<!DOCTYPE" in head) throw ImportException(UNSUPPORTED)
        val builder = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        return builder.parse(ByteArrayInputStream(bytes)).documentElement
    }

    private val Element.local: String get() = tagName.substringAfter(':')

    private fun Element.elements(): List<Element> {
        val nodes = childNodes
        return (0 until nodes.length).mapNotNull { nodes.item(it) as? Element }
    }

    /** Berilgan nomli eng yaqin avlodlar (sdt kabi oraliq qobiqlar içidan ham). */
    private fun Element.find(name: String): List<Element> =
        elements().flatMap { if (it.local == name) listOf(it) else it.find(name) }

    private fun fromDocx(document: ByteArray): ParseResult {
        val root = xml(document)
        val tables = root.find("tbl")
        if (tables.isEmpty()) {
            return Parsers.fromText(root.find("p").joinToString("\n") { paragraphText(it) })
        }
        val questions = mutableListOf<Question>()
        val skipped = mutableListOf<String>()
        val notes = mutableListOf<String>()
        for (table in tables) {
            val rows = table.find("tr").map { row ->
                row.find("tc").map { cell -> cell.find("p").joinToString(" ") { paragraphText(it) } }
            }
            val result = Parsers.fromRows(rows)
            questions += result.questions
            skipped += result.skipped
            notes += result.notes
        }
        return ParseResult(questions, skipped, notes.distinct())
    }

    private fun paragraphText(paragraph: Element): String {
        val out = StringBuilder()
        fun walk(element: Element) {
            when (element.local) {
                // Format sozlamalari va eski nusxa (Fallback) matnga kirmaydi
                "pPr", "rPr", "Fallback" -> return
                "t" -> out.append(element.textContent)
                "tab", "br", "cr" -> out.append(' ')
                else -> element.elements().forEach(::walk)
            }
        }
        walk(paragraph)
        return out.toString()
    }

    private fun xlsxRows(entries: Map<String, ByteArray>): List<List<String>> {
        fun allText(element: Element): String = when (element.local) {
            "t" -> element.textContent
            "rPh" -> ""
            else -> element.elements().joinToString("") { allText(it) }
        }

        val shared = entries["xl/sharedStrings.xml"]?.let { xml(it).find("si").map(::allText) } ?: emptyList()
        val sheetName = Regex("xl/worksheets/sheet(\\d+)\\.xml")
        val sheet = entries.keys
            .mapNotNull { name -> sheetName.matchEntire(name)?.let { name to it.groupValues[1].toInt() } }
            .minByOrNull { it.second }
            ?.first
            ?: throw ImportException("Excel faylida varaq topilmadi.")

        return xml(entries.getValue(sheet)).find("row").map { row ->
            val cells = mutableMapOf<Int, String>()
            var next = 0
            for (cell in row.find("c")) {
                val column = columnIndex(cell.getAttribute("r")) ?: next
                next = column + 1
                val raw = cell.find("v").firstOrNull()?.textContent.orEmpty()
                cells[column] = when (cell.getAttribute("t")) {
                    "s" -> raw.toIntOrNull()?.let { shared.getOrNull(it) }.orEmpty()
                    "inlineStr" -> cell.find("is").joinToString("") { allText(it) }
                    "b" -> if (raw == "1") "TRUE" else "FALSE"
                    else -> raw
                }
            }
            val width = (cells.keys.maxOrNull() ?: -1) + 1
            List(width) { cells[it].orEmpty() }
        }
    }

    /** "C7" -> 2 */
    private fun columnIndex(reference: String): Int? {
        var value = 0
        for (c in reference) {
            if (c !in 'A'..'Z') break
            value = value * 26 + (c - 'A' + 1)
            if (value > 200) return null
        }
        return if (value == 0) null else value - 1
    }
}
