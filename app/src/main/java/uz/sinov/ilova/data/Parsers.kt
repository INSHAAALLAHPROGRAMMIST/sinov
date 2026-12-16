package uz.sinov.ilova.data

import uz.sinov.ilova.quiz.Grading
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
    private val typeHeaders = setOf("tur", "turi", "type", "тип")
    private val topicHeaders = setOf("mavzu", "bölim", "bo'lim", "topic", "тема")
    private val levelHeaders = setOf("qiyinlik", "daraja", "level", "сложность")

    fun clean(value: String): String = value.replace(nbsp, ' ').replace(spaces, " ").trim()

    private fun key(value: String) = clean(value).lowercase(Locale.ROOT)

    /** "bir neça" kabi tur nomi; tanilmasa null. */
    private fun typeOf(value: String): Type? = when (Grading.normalize(value)) {
        "", "bitta", "bitta javob", "single" -> Type.SINGLE
        "bir neça", "bir neça javob", "köp", "multi" -> Type.MULTI
        "yozma", "yozma javob", "matn", "son", "text" -> Type.TEXT
        "tartib", "tartiblaş", "order" -> Type.ORDER
        "moslik", "moslaştiriş", "matç" -> Type.MATCH
        else -> null
    }

    fun levelOf(value: String): Int = when (Grading.normalize(value)) {
        "1", "oson", "easy" -> 1
        "2", "örta", "o'rta", "medium" -> 2
        "3", "qiyin", "hard" -> 3
        else -> 0
    }

    /**
     * Turiga qarab savol yasaydi. [answers] — töğri javob(lar); MATCH da har biri "çap | öng".
     * Yetarli ma'lumot bölmasa, sababini qaytaradi.
     */
    fun build(
        type: Type,
        text: String,
        answers: List<String>,
        wrong: List<String> = emptyList(),
        note: String = "",
        topic: String = "",
        level: Int = 0,
    ): Pair<Question?, String> {
        fun fail(reason: String) = null to reason
        val question = clean(text)
        if (question.isEmpty()) return fail("savol matni böş")
        val given = answers.map(::clean).filter { it.isNotEmpty() }
        if (given.isEmpty()) return fail("töğri javob yöq")
        val base = Question(question, "", note = clean(note), type = type, topic = clean(topic), level = level)
        if (type == Type.MATCH) {
            val pairs = given.map { it.split('|', limit = 2).map(::clean) }
            if (pairs.any { it.size < 2 || it[0].isEmpty() || it[1].isEmpty() }) {
                return fail("juftlik \"çap | öng\" körinişida bölsin")
            }
            if (pairs.size < 2) return fail("kamida ikkita juftlik kerak")
            val lefts = pairs.map { it[0] }
            val rights = pairs.map { it[1] }
            return base.copy(
                correct = lefts[0],
                more = lefts.drop(1),
                matches = rights,
                wrong = wrong.map(::clean).filter { it.isNotEmpty() && it !in rights }.distinct(),
            ) to ""
        }
        val corrects = if (type == Type.ORDER) given else given.distinctBy(::key)
        return when {
            type == Type.SINGLE && corrects.size > 1 -> fail("bittadan ortiq töğri javob")
            type == Type.ORDER && corrects.size < 2 -> fail("tartiblaş uçun kamida ikkita element kerak")
            else -> base.copy(
                correct = corrects[0],
                more = corrects.drop(1),
                wrong = if (type == Type.SINGLE || type == Type.MULTI) {
                    val taken = corrects.map(::key).toSet()
                    wrong.map(::clean).filter { it.isNotEmpty() && key(it) !in taken }.distinctBy(::key)
                } else {
                    emptyList()
                },
            ) to ""
        }
    }

    /**
     * 1-ustun savol, 2-ustun töğri javob, qolganlari xato variantlar. Sarlavhali jadvalda qöşimça
     * "Izoh", "Tur", "Mavzu", "Qiyinlik" ustunlari bölişi mumkin.
     */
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

        fun column(names: Set<String>) = if (hasHeader) head.indexOfFirst { it in names } else -1
        val noteColumn = column(noteHeaders)
        val typeColumn = column(typeHeaders)
        val topicColumn = column(topicHeaders)
        val levelColumn = column(levelHeaders)
        val extras = setOf(noteColumn, typeColumn, topicColumn, levelColumn)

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
            val type = typeOf(row.getOrElse(typeColumn) { "" })
            if (type == null) {
                skipped += "${index + 1}-qator: savol turi tanilmadi: ${row[typeColumn]}"
                continue
            }
            val wrong = row.indices
                .filter { it > offset + 1 && it !in extras }
                .map { row[it] }
            // Bir neça javobli turlarda ular bitta katakda nuqtali vergul bilan yoziladi
            val answers = if (type == Type.SINGLE) listOf(correct) else correct.split(';')
            val (question, reason) = build(
                type = type,
                text = text,
                answers = answers,
                wrong = wrong,
                note = row.getOrElse(noteColumn) { "" },
                topic = row.getOrElse(topicColumn) { "" },
                level = levelOf(row.getOrElse(levelColumn) { "" }),
            )
            if (question != null) questions += question else skipped += "${index + 1}-qator: $reason"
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

    /** Bitta savolning matndan yiğilayotgan bölaklari. */
    private class Draft(val line: Int, var text: String, val topic: String) {
        val plus = mutableListOf<String>()
        val written = mutableListOf<String>()
        val order = mutableListOf<String>()
        val pairs = mutableListOf<String>()
        val wrong = mutableListOf<String>()
        var note = ""
        var level = 0

        val started get() = plus.isNotEmpty() || written.isNotEmpty() || order.isNotEmpty() ||
            pairs.isNotEmpty() || wrong.isNotEmpty()
    }

    /**
     * "# savol", "+ töğri", "- xato", "= izoh" körinişidagi matn. Bir neça "+" — bir neça javobli savol.
     * "> javob" — yozma, "^ element" — tartiblaş (töğri tartibda), "~ çap | öng" — moslaştiriş.
     * "@ mavzu" keyingi savollarga, "! qiyin" joriy savolga tegişli.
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
        var topic = ""
        var draft: Draft? = null

        fun flush() {
            val d = draft ?: return
            draft = null
            val kinds = listOf(d.plus, d.written, d.order, d.pairs).count { it.isNotEmpty() }
            if (kinds > 1) {
                skipped += "${d.line}-qator: har xil javob belgilari aralaşib ketgan"
                return
            }
            val (type, answers) = when {
                d.written.isNotEmpty() -> Type.TEXT to d.written
                d.order.isNotEmpty() -> Type.ORDER to d.order
                d.pairs.isNotEmpty() -> Type.MATCH to d.pairs
                d.plus.size > 1 -> Type.MULTI to d.plus
                else -> Type.SINGLE to d.plus
            }
            val (question, reason) = build(type, d.text, answers, d.wrong, d.note, d.topic, d.level)
            if (question != null) {
                questions += question
            } else {
                val hint = if (reason == "töğri javob yöq") "töğri javob (+) yöq" else reason
                skipped += "${d.line}-qator: $hint"
            }
        }

        for ((index, raw) in lines.withIndex()) {
            val line = clean(raw)
            if (line.isEmpty()) continue
            val rest = clean(line.substring(1))
            val d = draft
            when {
                line.startsWith("#") -> {
                    flush()
                    draft = Draft(index + 1, rest, topic)
                }
                // "@ -" — bundan keyingi savollar mavzusiz
                line.startsWith("@ ") -> topic = if (rest == "-") "" else rest
                d == null -> Unit
                line.startsWith("+") -> if (rest.isNotEmpty()) d.plus += rest
                // Word "-" belgisini köpinça uzun çiziqqa almaştiradi
                line.first() in "-–—" -> if (rest.isNotEmpty()) d.wrong += rest
                line.startsWith("=") -> d.note = rest
                line.startsWith("> ") -> d.written += rest
                line.startsWith("^ ") -> d.order += rest
                line.startsWith("~ ") -> d.pairs += rest
                line.startsWith("! ") && levelOf(rest) > 0 -> d.level = levelOf(rest)
                !d.started -> d.text = clean("${d.text} $line")
                else -> skipped += "${index + 1}-qator tuşunarsiz: $line"
            }
        }
        flush()
        return ParseResult(questions, skipped)
    }

    private val numbered = Regex("^(\\d{1,4})\\s*[.)]\\s*(\\S.*)$")
    private val lettered = Regex("^([*+]?)\\s*([A-Ha-hАВСЕавсебгд])\\)\\s*(.*)$")
    private val inlineOption = Regex("(?<=\\s)(?=[*+]?[B-Hb-h]\\)\\s)")
    private val answerLine = Regex(
        "^(?:javob|to['ʻ’]g['ʻ’]ri javob|töğri javob|answer|ответ)\\s*[:\\-–]\\s*([A-Ha-hАВСЕавсебгд])\\)?\\.?$",
        RegexOption.IGNORE_CASE,
    )

    /** Kirill va lotinda bir xil körinadigan variant harflari bitta hisoblanadi. */
    private fun letter(value: String): Char = when (val c = value.first().lowercaseChar()) {
        'а' -> 'a'
        'в' -> 'b'
        'с' -> 'c'
        'е' -> 'e'
        else -> c
    }

    /**
     * Darslikdagi "1. savol / A) variant" körinişidagi matnga # va - belgilarini qöyadi. Töğri variant
     * "*" yoki "+" bilan yoki "Javob: B" qatori bilan körsatilgan bölsa, u + bölib çiqadi; aks holda
     * foydalanuvçi özi belgilaydi. Bunday tuzilma topilmasa, matn özgarmay qaytadi.
     */
    fun mark(source: String): String {
        class Block(var text: String) {
            /** harf, matn, töğrimi */
            val options = mutableListOf<Triple<Char, String, Boolean>>()
        }

        val blocks = mutableListOf<Block>()
        var optionsSeen = false
        val lines = source.removePrefix(bom).lines().map(::clean).filter { it.isNotEmpty() }
        if (lines.any { it.startsWith("#") }) return source

        for (line in lines) {
            val block = blocks.lastOrNull()
            val question = numbered.matchEntire(line)
            val answer = answerLine.matchEntire(line)
            val parts = if (lettered.matches(line)) line.split(inlineOption) else emptyList()
            when {
                question != null -> blocks += Block(question.groupValues[2])
                block == null -> Unit
                answer != null -> {
                    val wanted = letter(answer.groupValues[1])
                    val at = block.options.indexOfFirst { it.first == wanted }
                    if (at >= 0) block.options[at] = block.options[at].copy(third = true)
                }
                parts.isNotEmpty() -> for (part in parts) {
                    val option = lettered.matchEntire(part.trim()) ?: continue
                    var value = option.groupValues[3].trim()
                    var right = option.groupValues[1].isNotEmpty()
                    if (value.endsWith(" *") || value.endsWith(" +")) {
                        right = true
                        value = value.dropLast(2).trim()
                    }
                    block.options += Triple(letter(option.groupValues[2]), value, right)
                    optionsSeen = true
                }
                // PDF qator sindirgan: oxirgi variant yoki savolning davomi
                block.options.isNotEmpty() -> {
                    val last = block.options.removeAt(block.options.lastIndex)
                    block.options += last.copy(second = clean("${last.second} $line"))
                }
                else -> block.text = clean("${block.text} $line")
            }
        }
        if (!optionsSeen) return source
        return blocks.filter { it.options.isNotEmpty() }.joinToString("\n\n") { block ->
            "# ${block.text}\n" + block.options.joinToString("\n") { (_, value, right) ->
                "${if (right) "+" else "-"} $value"
            }
        }
    }

    private val marker = Regex("^\\s*(?:[#+=\\-]|[>^~](?= ))\\s*")

    /**
     * [start]..[end] belgilanmasi tegib turgan qatorlarga [sign] belgisini qöyadi (eskisi almaşadi).
     * Yangi matn va kursor joyini qaytaradi.
     */
    fun prefixLines(text: String, start: Int, end: Int, sign: String): Pair<String, Int> {
        val from = if (start == 0) 0 else text.lastIndexOf('\n', start - 1) + 1
        val to = text.indexOf('\n', maxOf(start, end)).let { if (it < 0) text.length else it }
        val changed = text.substring(from, to).split('\n').joinToString("\n") { line ->
            if (line.isBlank()) line else "$sign " + line.replaceFirst(marker, "")
        }
        return (text.substring(0, from) + changed + text.substring(to)) to from + changed.length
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
        var topic = ""
        for (q in questions) {
            // Mavzusiz savol oldingi mavzuga qöşilib ketmasligi uçun böş "@ " yoziladi
            if (q.topic != topic) {
                topic = q.topic
                append("@ ").append(clean(topic).ifEmpty { "-" }).append('\n')
            }
            append("# ").append(clean(q.text)).append('\n')
            when (q.type) {
                Type.SINGLE, Type.MULTI -> q.corrects.forEach { append("+ ").append(clean(it)).append('\n') }
                Type.TEXT -> q.corrects.forEach { append("> ").append(clean(it)).append('\n') }
                Type.ORDER -> q.corrects.forEach { append("^ ").append(clean(it)).append('\n') }
                Type.MATCH -> q.corrects.forEachIndexed { i, left ->
                    append("~ ").append(clean(left)).append(" | ").append(clean(q.matches[i])).append('\n')
                }
            }
            for (w in q.wrong) append("- ").append(clean(w)).append('\n')
            if (q.level > 0) append("! ").append(LEVELS[q.level]).append('\n')
            if (q.note.isNotBlank()) append("= ").append(clean(q.note)).append('\n')
            append('\n')
        }
    }
}
