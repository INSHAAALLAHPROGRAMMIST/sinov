package uz.sinov.ilova.quiz

import uz.sinov.ilova.data.Question
import uz.sinov.ilova.data.Settings
import java.util.Locale
import kotlin.math.abs
import kotlin.random.Random

data class Item(val question: Question, val options: List<String>)

/** Bitta imtihon holati. Har amal yangi nusxa qaytaradi. */
data class Session(
    val setId: String,
    val items: List<Item>,
    val secondsPerQuestion: Int,
    val showAnswers: Boolean,
    val startedAt: Long,
    val questionStartedAt: Long,
    val index: Int = 0,
    /** Savol raqami -> tanlangan variant; null — vaqt tugagan */
    val answers: Map<Int, String?> = emptyMap(),
    val finishedAt: Long? = null,
) {
    val current: Item get() = items[index]
    val answered: Boolean get() = index in answers
    val finished: Boolean get() = finishedAt != null
    val correctCount: Int get() = items.indices.count { answers[it] == items[it].question.correct }
    val percent: Int get() = if (items.isEmpty()) 0 else correctCount * 100 / items.size
    val totalSeconds: Int get() = (((finishedAt ?: startedAt) - startedAt) / 1000).toInt()
    val mistakes: List<Int> get() = items.indices.filter { answers[it] != items[it].question.correct }

    fun remainingMillis(now: Long): Long =
        (questionStartedAt + secondsPerQuestion * 1000L - now).coerceAtLeast(0)

    /** Javob bir marta qabul qilinadi. Javob körsatilmaydigan rejimda darrov keyingisiga ötadi. */
    fun answer(option: String?, now: Long): Session {
        if (finished || answered) return this
        val next = copy(answers = answers + (index to option))
        return if (showAnswers) next else next.advance(now)
    }

    fun advance(now: Long): Session = when {
        finished || !answered -> this
        index == items.lastIndex -> copy(finishedAt = now)
        else -> copy(index = index + 1, questionStartedAt = now)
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
        now: Long,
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
            startedAt = now,
            questionStartedAt = now,
        )
    }
}
