package uz.sinov.ilova.data

data class Question(
    val text: String,
    val correct: String,
    val wrong: List<String> = emptyList(),
    val note: String = "",
)

data class Settings(
    /** 0 — hamma savollar */
    val count: Int = 0,
    /** 0 — vaqt çeklanmagan */
    val seconds: Int = 0,
    val shuffleQuestions: Boolean = true,
    val showAnswers: Boolean = true,
)

data class LastResult(val correct: Int, val total: Int, val seconds: Int)

data class QuizSet(
    val id: String,
    val title: String,
    val questions: List<Question>,
    val createdAt: Long,
    val settings: Settings = Settings(),
    val last: LastResult? = null,
)

data class ParseResult(
    val questions: List<Question>,
    /** Ötkazib yuborilgan joylar, foydalanuvçiga körsatiladi */
    val skipped: List<String> = emptyList(),
)
