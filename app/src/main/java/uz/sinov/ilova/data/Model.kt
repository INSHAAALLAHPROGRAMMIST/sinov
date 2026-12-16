package uz.sinov.ilova.data

enum class Type(val label: String) {
    SINGLE("Bitta javob"),
    MULTI("Bir neça javob"),
    TEXT("Yozma javob"),
    ORDER("Tartiblaş"),
    MATCH("Moslaştiriş"),
}

val LEVELS = listOf("Belgilanmagan", "Oson", "Örta", "Qiyin")

data class Question(
    val text: String,
    val correct: String,
    val wrong: List<String> = emptyList(),
    val note: String = "",
    val type: Type = Type.SINGLE,
    /**
     * [correct] dan keyingilari. MULTI: qolgan töğri javoblar; TEXT: yana qabul qilinadigan javoblar;
     * ORDER: töğri tartibdagi 2-element va keyingilar; MATCH: qolgan çap tomonlar.
     */
    val more: List<String> = emptyList(),
    /** MATCH: [corrects] bilan bir xil tartibdagi öng tomonlar. [wrong] — ortiqça öng variantlar. */
    val matches: List<String> = emptyList(),
    val topic: String = "",
    /** [LEVELS] indeksi: 0 — belgilanmagan */
    val level: Int = 0,
) {
    val corrects: List<String> get() = listOf(correct) + more

    /** Savol tahrirlansa kalit ham özgaradi va u xatolar röyxatidan çiqadi. */
    val key: String
        get() = if (more.isEmpty() && matches.isEmpty()) {
            "$text\n$correct"
        } else {
            "$text\n${corrects.joinToString("\n")}\n${matches.joinToString("\n")}"
        }

    /** Töğri javobning foydalanuvçiga körsatiladigan körinişi. */
    val answerText: String get() = describe(corrects, matches)

    /** Berilgan javobni (yoki töğrisini) savol turiga mos matnga aylantiradi. */
    fun describe(answer: List<String>, pairs: List<String> = answer): String = when (type) {
        Type.SINGLE -> answer.firstOrNull().orEmpty()
        Type.MULTI -> answer.joinToString("; ")
        Type.TEXT -> answer.joinToString(" yoki ")
        Type.ORDER -> answer.mapIndexed { i, item -> "${i + 1}) $item" }.joinToString("  ")
        Type.MATCH -> corrects.mapIndexed { i, left -> "$left → ${pairs.getOrNull(i)?.ifEmpty { "?" } ?: "?"}" }
            .joinToString("; ")
    }
}

data class Settings(
    /** 0 — hamma savollar */
    val count: Int = 0,
    /** Har savolga soniya; 0 — çeklanmagan */
    val seconds: Int = 0,
    val shuffleQuestions: Boolean = true,
    /** true — mashq (javob darhol körinadi), false — imtihon (natija oxirida) */
    val showAnswers: Boolean = true,
    /** Butun testga daqiqa; 0 — çeklanmagan */
    val minutes: Int = 0,
    /** Böş — hamma mavzular */
    val topics: List<String> = emptyList(),
    /** 0 — hamma darajalar */
    val level: Int = 0,
    /** Baholaş şkalasi: [SCALES] indeksi */
    val scale: Int = 0,
    /** Imtihon paytida ekran rasmini taqiqlaş */
    val secure: Boolean = false,
)

/** 5, 4 va 3 baho uçun eng kiçik foizlar. Oxirgisi — baho qöyilmaydi. */
val SCALES: List<Triple<Int, Int, Int>?> = listOf(Triple(86, 71, 56), Triple(90, 75, 60), null)

data class LastResult(
    val correct: Int,
    val total: Int,
    val seconds: Int,
    /** Tugatilgan vaqt, millisoniya; 0 — nomalum (eski versiyada saqlangan) */
    val at: Long = 0,
    val exam: Boolean = false,
) {
    val percent: Int get() = if (total == 0) 0 else correct * 100 / total
}

/** Bitta savol neça marta soralgani va neça marta xato qilingani. */
data class Stat(val asked: Int, val wrong: Int)

data class QuizSet(
    val id: String,
    val title: String,
    val questions: List<Question>,
    val createdAt: Long,
    val settings: Settings = Settings(),
    val last: LastResult? = null,
    /** Oxirgi marta xato javob berilgan savollarning kalitlari */
    val weak: List<String> = emptyList(),
    /** Yangisi oxirida; eng köpi [HISTORY_LIMIT] ta */
    val history: List<LastResult> = emptyList(),
    val stats: Map<String, Stat> = emptyMap(),
) {
    val weakQuestions: List<Question>
        get() = weak.toSet().let { keys -> questions.filter { it.key in keys } }

    val topics: List<String>
        get() = questions.map { it.topic }.filter { it.isNotEmpty() }.distinct()

    companion object {
        const val HISTORY_LIMIT = 50
    }
}

data class ParseResult(
    val questions: List<Question>,
    /** Ötkazib yuborilgan joylar, foydalanuvçiga körsatiladi */
    val skipped: List<String> = emptyList(),
    /** Fayl qanday talqin qilingani haqida eslatmalar */
    val notes: List<String> = emptyList(),
)
