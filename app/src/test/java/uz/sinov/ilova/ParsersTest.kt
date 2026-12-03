package uz.sinov.ilova

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.sinov.ilova.data.FileReader
import uz.sinov.ilova.data.ImportException
import uz.sinov.ilova.data.Parsers
import uz.sinov.ilova.data.Question
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ParsersTest {

    private fun zip(vararg files: Pair<String, String>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            for ((name, content) in files) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    @Test
    fun wordTableWithHeaderSplitRunsAndNumbering() {
        // Word matnni bir neça bölakka bölib saqlaydi va tartib raqamini matnga yozmaydi
        fun cell(vararg runs: String) = "<w:tc><w:tcPr/><w:p><w:pPr><w:numPr/><w:tabs><w:tab/></w:tabs></w:pPr>" +
            runs.joinToString("") { "<w:r><w:rPr/><w:t xml:space=\"preserve\">$it</w:t></w:r>" } +
            "</w:p></w:tc>"
        val document = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
            "<w:document xmlns:w=\"urn:w\"><w:body><w:tbl><w:tblPr/>" +
            "<w:tr>" + cell("QUESTIONS") + cell("ANSWERS") + "</w:tr>" +
            "<w:tr>" + cell("I ___ from ", "Uzbekistan") + cell("am ") + "</w:tr>" +
            "<w:tr>" + cell("She ___ here") + cell("is") + cell("are") + cell("am") + cell("be") + "</w:tr>" +
            "</w:tbl><w:p/></w:body></w:document>"

        val result = FileReader.parse("a.docx", zip("word/document.xml" to document))

        assertEquals(
            listOf(
                Question("I ___ from Uzbekistan", "am"),
                Question("She ___ here", "is", listOf("are", "am", "be")),
            ),
            result.questions,
        )
        assertTrue(result.skipped.isEmpty())
    }

    @Test
    fun excelSharedStringsGapsAndNumbers() {
        val shared = "<sst><si><t>Savol</t></si><si><t>Javob</t></si>" +
            "<si><r><t>2+2</t></r><r><t> = ?</t></r></si></sst>"
        val sheet = "<worksheet><sheetData>" +
            "<row r=\"1\"><c r=\"A1\" t=\"s\"><v>0</v></c><c r=\"B1\" t=\"s\"><v>1</v></c></row>" +
            "<row r=\"2\"><c r=\"A2\" t=\"s\"><v>2</v></c><c r=\"B2\"><v>4</v></c>" +
            "<c r=\"D2\" t=\"inlineStr\"><is><t>5</t></is></c></row>" +
            "</sheetData></worksheet>"

        val result = FileReader.parse(
            "a.xlsx",
            zip("xl/sharedStrings.xml" to shared, "xl/worksheets/sheet1.xml" to sheet),
        )

        assertEquals(listOf(Question("2+2 = ?", "4", listOf("5"))), result.questions)
    }

    @Test
    fun markedText() {
        val result = Parsers.fromText(
            """
            # 2 + 2 neçaga teng?
            - 3
            + 4
            - 5
            = Qöşiş

            # Javobsiz savol
            - 1
            """.trimIndent(),
        )

        assertEquals(listOf(Question("2 + 2 neçaga teng?", "4", listOf("3", "5"), "Qöşiş")), result.questions)
        assertEquals(1, result.skipped.size)
    }

    @Test
    fun pastedTableWithTabs() {
        val result = Parsers.fromText("15\tFifteen\n45\tForty-five")

        assertEquals(listOf(Question("15", "Fifteen"), Question("45", "Forty-five")), result.questions)
    }

    @Test
    fun csvKeepsQuotedDelimiters() {
        val result = FileReader.parse("a.csv", "Savol;Javob\n\"a; b\";\"u \"\"v\"\"\";x\n".toByteArray())

        assertEquals(listOf(Question("a; b", "u \"v\"", listOf("x"))), result.questions)
    }

    @Test
    fun numberColumnAndDuplicateOptionsAreDropped() {
        val result = Parsers.fromRows(
            listOf(listOf("№", "Savol", "Javob", "V1", "V2"), listOf("1", "s", "Ha", "ha", "Yöq")),
        )

        assertEquals(listOf(Question("s", "Ha", listOf("Yöq"))), result.questions)
    }

    @Test
    fun unlabelledNumberColumnIsDetectedAndReported() {
        val result = Parsers.fromRows(
            listOf(listOf("1.", "s1", "j1"), listOf("2.", "s2", "j2"), listOf("3.", "s3", "j3")),
        )

        assertEquals(listOf(Question("s1", "j1"), Question("s2", "j2"), Question("s3", "j3")), result.questions)
        assertEquals(1, result.notes.size)
    }

    @Test
    fun numbersAsQuestionsAreNotTreatedAsNumbering() {
        val rows = listOf(listOf("15", "Fifteen"), listOf("45", "Forty-five"), listOf("99", "Ninety-nine"))

        val result = Parsers.fromRows(rows)

        assertEquals("15", result.questions.first().text)
        assertTrue(result.notes.isEmpty())
    }

    @Test
    fun pdfIsRejectedWithOwnMessage() {
        val error = assertThrows(ImportException::class.java) {
            FileReader.parse("a.pdf", "%PDF-1.7 ...".toByteArray())
        }

        assertTrue(error.message!!.startsWith("Bu fayl turi"))
    }

    @Test
    fun exportedTextReadsBack() {
        val questions = listOf(Question("s", "-5", listOf("+5", "#1"), "izoh"), Question("t", "u"))

        assertEquals(questions, Parsers.fromText(Parsers.toText(questions)).questions)
    }

    @Test
    fun oldWordFormatIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            FileReader.parse("a.doc", byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte()))
        }
    }
}
