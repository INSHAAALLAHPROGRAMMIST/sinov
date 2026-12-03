package uz.sinov.ilova.quiz

import uz.sinov.ilova.data.Question
import uz.sinov.ilova.data.Settings
import java.util.Locale
import kotlin.math.abs
import kotlin.random.Random

data class Item(val question: Question, val options: List<String>)

/**
 * Bitta imtihon holati. Har amal yangi nusxa qaytaradi.
 *
 * Vaqt devor soati bilan emas, [tick] bilan hisoblanadi: ilova fonda yoki tasdiq oynasi
 * oçiq bölsa tick kelmaydi va vaqt ketmaydi, holatni saqlab keyin davom ettirsa ham böladi.
 */
data class Session(
    val setId: String,
    val items: List<Item>,
    val secondsPerQuestion: Int,
    val showAnswers: Boolean,
    /** Faqat xatolar ustida işlaş: testning oxirgi natijasini özgartirmaydi */
    val mistakeRound: Boolean = false,
    val index: Int = 0,
    /** Savol raqami -> tanlangan variant; null — vaqt tugagan */
    val answers: Map<Int, String?> = emptyMap(),
    val questionMillisLeft: Long = secondsPerQuestion * 1000L,
    val elapsedMillis: Long = 0,
    val finished: Boolean = false,
) {
    val current: Item get() = items[index]
    val answered: Boolean get() = index in answers
    val answeredCount: Int get() = answers.size
    val unansweredCount: Int get() = items.size - answers.size
    val correctCount: Int get() = answers.count { (i, answer) -> answer == items[i].question.correct }
    val percent: Int get() = if (answers.isEmpty()) 0 else correctCount * 100 / answeredCount
    val totalSeconds: Int get() = (elapsedMillis / 1000).toInt()
    val mistakes: List<Int> get() = answers.keys.filter { answers[it] != items[it].question.correct }.sorted()

    fun tick(millis: Long): Session {
        if (finished || millis <= 0) return this
        val timed = secondsPerQuestion > 0 && !answered
        val left = if (timed) (questionMillisLeft - millis).coerceAtLeast(0) else questionMillisLeft
        val next = copy(elapsedMillis = elapsedMillis + millis, questionMillisLeft = left)
        return if (timed && left == 0L) next.answer(null) else next
    }

    /** Javob bir marta qabul qilinadi. Javob körsatilmaydigan rejimda darrov keyingisiga ötadi. */
    fun answer(option: String?): Session {
        if (finished || answered) return this
        val next = copy(answers = answers + (index to option))
        return if (showAnswers) next else next.advance()
    }

    fun advance(): Session = when {
        finished || !answered -> this
        index == items.lastIndex -> copy(finished = true)
        else -> copy(index = index + 1, questionMillisLeft = secondsPerQuestion * 1000L)
    }

    /** Oxirigaça yetmasdan yakunlaş: natija faqat javob berilgan savollar boyiça. */
    fun finish(): Session = if (finished) this else copy(finished = true)

    /** Töğri javob berilganlar röyxatdan çiqadi, xatolar qöşiladi. */
    fun updatedWeak(previous: List<String>): List<String> {
        val result = LinkedHashSet(previous)
        for ((i, answer) in answers) {
            val question = items[i].question
            if (answer == question.correct) result.remove(question.key) else result.add(question.key)
        }
        return result.toList()
    }
}

object QuizBuilder {
    private fun key(value: String) = value.trim().lowercase(Locale.ROOT)

    /**
     * pool — testning hamma savollari: varianti yöq savolga xato javoblar şulardan olinadi.
     * Matni bir xil savollarning javoblari olinmaydi ("antonim juftini toping" kabi),
     * çunki ular ham töğri bölişi mumkin.
     */
    fun autoWrong(question: Question, pool: List<Question>, random: Random): List<String> {
        val excluded = pool.filter { key(it.text) == key(question.text) }.map { key(it.correct) }.toSet() +
            key(question.correct)
        val words = question.correct.split(' ').size
        val capital = question.correct.firstOrNull()?.isUpperCase() == true
        return pool.map { it.correct }
            .distinctBy(::key)
            .filter { key(it) !in excluded }
            .shuffled(random)
            .sortedBy { abs(it.split(' ').size - words) * 10 + abs(it.length - question.correct.length) / 4 }
            .take(3)
            .map { if (capital) it.replaceFirstChar { c -> c.uppercaseChar() } else it }
    }

    fun options(question: Question, pool: List<Question>, random: Random): List<String> {
        val wrong = question.wrong.ifEmpty { autoWrong(question, pool, random) }
        return (listOf(question.correct) + wrong).shuffled(random)
    }

    fun start(
        setId: String,
        questions: List<Question>,
        pool: List<Question>,
        settings: Settings,
        mistakeRound: Boolean = false,
        random: Random = Random.Default,
    ): Session? {
        val ordered = if (settings.shuffleQuestions) questions.shuffled(random) else questions
        val items = ordered
            .map { Item(it, options(it, pool, random)) }
            // Bitta variantli savol test bölolmaydi
            .filter { it.options.size > 1 }
            .let { if (settings.count > 0) it.take(settings.count) else it }
        if (items.isEmpty()) return null
        return Session(
            setId = setId,
            items = items,
            secondsPerQuestion = settings.seconds,
            showAnswers = settings.showAnswers,
            mistakeRound = mistakeRound,
        )
    }
}
