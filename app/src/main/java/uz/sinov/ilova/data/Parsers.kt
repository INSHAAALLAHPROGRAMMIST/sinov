package uz.sinov.ilova.data

import java.util.Locale

/** Matn va jadval qatorlarini savollarga aylantiradi. Android'ga boğliq emas. */
object Parsers {
    private val spaces = Regex("\\s+")
    private val nbsp = 0x00A0.toChar()
    private val bom = 0xFEFF.toChar().toString()

    private val numberHeaders = setOf("№", "#", "n", "t/r", "no", "№ п/п")
    private val questionHeaders = setOf("questions", "question", "savol", "savollar", "вопрос", "вопросы")
    private val answerHeaders = setOf(
        "answers", "answer", "correct", "javob", "javoblar", "töğri javob",
        "to'g'ri javob", "toʻgʻri javob", "ответ", "ответы",
    )
    private val noteHeaders = setOf("izoh", "explanation", "note", "пояснение")

    fun clean(value: String): String = value.replace(nbsp, ' ').replace(spaces, " ").trim()

    private fun key(value: String) = clean(value).lowercase(Locale.ROOT)

    /** 1-ustun savol, 2-ustun töğri javob, qolganlari xato variantlar. */
    fun fromRows(rows: List<List<String>>): ParseResult {
        val table = rows.map { row -> row.map(::clean) }
        val first = table.indexOfFirst { row -> row.any { it.isNotEmpty() } }
        if (first < 0) return ParseResult(emptyList())

        val head = table[first].map(::key)
        var offset = if (
            head.firstOrNull() in numberHeaders ||
            (head.firstOrNull() == "" && head.getOrNull(1) in questionHeaders)
        ) 1 else 0
        val hasHeader = offset == 1 ||
            head.getOrNull(offset) in questionHeaders ||
            head.getOrNull(offset + 1) in answerHeaders
        val noteColumn = if (hasHeader) head.indexOfFirst { it in noteHeaders } else -1

        val notes = mutableListOf<String>()
        if (!hasHeader && looksNumbered(table.filter { row -> row.any { it.isNotEmpty() } })) {
            offset = 1
            notes += "1-ustun tartib raqami deb olindi. Notöğri bölsa, jadvalga sarlavha qatorini qöşing."
        }

        val questions = mutableListOf<Question>()
        val skipped = mutableListOf<String>()
        for (index in first until table.size) {
            if (hasHeader && index == first) continue
            val row = table[index]
            if (row.all { it.isEmpty() }) continue
            val text = row.getOrElse(offset) { "" }
            val correct = row.getOrElse(offset + 1) { "" }
            if (text.isEmpty() || correct.isEmpty()) {
                skipped += "${index + 1}-qator: savol yoki töğri javob böş"
                continue
            }
            val wrong = row.indices
                .filter { it > offset + 1 && it != noteColumn }
                .map { row[it] }
            questions += Question(
                text = text,
                correct = correct,
                wrong = distinctWrong(correct, wrong),
                note = if (noteColumn >= 0) row.getOrElse(noteColumn) { "" } else "",
            )
        }
        return ParseResult(questions, skipped, notes)
    }

    /** Birinçi ustun 1, 2, 3 ... bölib, yana kamida ikki ustun töla bölsa — bu tartib raqami. */
    private fun looksNumbered(rows: List<List<String>>): Boolean =
        rows.size >= 3 && rows.withIndex().all { (i, row) ->
            row.getOrElse(0) { "" }.trimEnd('.', ')') == "${i + 1}" &&
                row.getOrElse(1) { "" }.isNotEmpty() &&
                row.getOrElse(2) { "" }.isNotEmpty()
        }

    fun distinctWrong(correct: String, wrong: List<String>): List<String> =
        wrong.map(::clean)
            .filter { it.isNotEmpty() && key(it) != key(correct) }
            .distinctBy(::key)

    /**
     * "# savol", "+ töğri", "- xato", "= izoh" körinişidagi matn.
     * "#" bölmasa va matnda tab bölsa (jadvaldan nusxa), jadval deb öqiladi.
     */
    fun fromText(source: String): ParseResult {
        val lines = source.removePrefix(bom).lines()
        if (lines.none { it.trimStart().startsWith("#") }) {
            if (lines.any { '\t' in it }) return fromRows(lines.map { it.split('\t') })
            return ParseResult(emptyList(), listOf("Savollar \"#\" belgisi bilan boşlanişi kerak"))
        }

        val questions = mutableListOf<Question>()
        val skipped = mutableListOf<String>()
        var text = ""
        var startLine = 0
        val correct = mutableListOf<String>()
        val wrong = mutableListOf<String>()
        var note = ""

        fun flush() {
            if (startLine == 0) return
            when {
                text.isEmpty() -> skipped += "$startLine-qator: savol matni böş"
                correct.isEmpty() -> skipped += "$startLine-qator: töğri javob (+) yöq"
                correct.size > 1 -> skipped += "$startLine-qator: bittadan ortiq töğri javob (+)"
                else -> questions += Question(text, correct[0], distinctWrong(correct[0], wrong), note)
            }
        }

        for ((index, raw) in lines.withIndex()) {
            val line = clean(raw)
            if (line.isEmpty()) continue
            val rest = clean(line.substring(1))
            when {
                line.startsWith("#") -> {
                    flush()
                    text = rest
                    startLine = index + 1
                    correct.clear()
                    wrong.clear()
                    note = ""
                }
                startLine == 0 -> Unit
                line.startsWith("+") -> if (rest.isNotEmpty()) correct += rest
                // Word "-" belgisini köpinça uzun çiziqqa almaştiradi
                line.first() in "-–—" -> if (rest.isNotEmpty()) wrong += rest
                line.startsWith("=") -> note = rest
                correct.isEmpty() && wrong.isEmpty() -> text = clean("$text $line")
                else -> skipped += "${index + 1}-qator tuşunarsiz: $line"
            }
        }
        flush()
        return ParseResult(questions, skipped)
    }

    /** CSV: ajratkiç birinçi qatordan aniqlanadi, qöştirnoq içidagi matn butun qoladi. */
    fun csvRows(source: String): List<List<String>> {
        val data = source.removePrefix(bom)
        val head = data.lineSequence().firstOrNull().orEmpty()
        val delimiter = listOf('\t', ';', ',').maxByOrNull { d -> head.count { it == d } } ?: ','

        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0

        fun endCell() {
            row.add(cell.toString())
            cell.setLength(0)
        }

        fun endRow() {
            endCell()
            rows.add(row)
            row = mutableListOf()
        }

        while (i < data.length) {
            val c = data[i]
            if (quoted) {
                if (c != '"') {
                    cell.append(c)
                } else if (data.getOrNull(i + 1) == '"') {
                    cell.append('"')
                    i++
                } else {
                    quoted = false
                }
            } else {
                when (c) {
                    '"' -> if (cell.isEmpty()) quoted = true else cell.append(c)
                    delimiter -> endCell()
                    '\n' -> endRow()
                    '\r' -> Unit
                    else -> cell.append(c)
                }
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) endRow()
        return rows
    }

    /** Boşqalarga yuboriş uçun; fromText buni qayta öqiy oladi. */
    fun toText(questions: List<Question>): String = buildString {
        for (q in questions) {
            append("# ").append(clean(q.text)).append('\n')
            append("+ ").append(clean(q.correct)).append('\n')
            for (w in q.wrong) append("- ").append(clean(w)).append('\n')
            if (q.note.isNotBlank()) append("= ").append(clean(q.note)).append('\n')
            append('\n')
        }
    }
}
