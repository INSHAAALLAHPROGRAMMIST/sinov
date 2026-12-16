package uz.sinov.ilova.quiz

import uz.sinov.ilova.data.Question
import uz.sinov.ilova.data.Settings
import uz.sinov.ilova.data.Type
import java.util.Locale
import kotlin.math.abs
import kotlin.random.Random

/** [options] — ekranda körsatiladigan, aralaştirilgan variantlar (yozma savolda böş). */
data class Item(val question: Question, val options: List<String>)

/**
 * Bitta test holati. Har amal yangi nusxa qaytaradi.
 *
 * Mashqda ([showAnswers]) javob bir marta qabul qilinadi va darhol tekşiriladi. Imtihonda javobni
 * özgartiriş, savolni ötkazib yuboriş va (savolga vaqt qöyilmagan bölsa) orqaga qaytiş mumkin.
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
    /** Savol raqami -> berilgan javob; null — vaqt tugagan */
    val answers: Map<Int, List<String>?> = emptyMap(),
    val questionMillisLeft: Long = secondsPerQuestion * 1000L,
    val elapsedMillis: Long = 0,
    val finished: Boolean = false,
    /** Butun testga soniya; 0 — çeklanmagan */
    val limitSeconds: Int = 0,
) {
    val current: Item get() = items[index]
    val answered: Boolean get() = index in answers
    /** Mashqda javob berilgan savol özgarmaydi va töğrisi körsatiladi. */
    val revealed: Boolean get() = showAnswers && answered
    val canGoBack: Boolean get() = !showAnswers && secondsPerQuestion == 0
    val answeredCount: Int get() = answers.size
    val unansweredCount: Int get() = items.size - answers.size

    fun isCorrect(i: Int): Boolean = Grading.isCorrect(items[i].question, answers[i])

    /** Natijaga kiradigan savollar: mashqda javob berilganlari, imtihonda hammasi. */
    private val scored: List<Int> get() = if (showAnswers) answers.keys.sorted() else items.indices.toList()

    val scoredCount: Int get() = scored.size
    val correctCount: Int get() = scored.count(::isCorrect)
    val percent: Int get() = if (scoredCount == 0) 0 else correctCount * 100 / scoredCount
    val totalSeconds: Int get() = (elapsedMillis / 1000).toInt()
    val secondsLeft: Int get() = ((limitSeconds * 1000L - elapsedMillis + 999) / 1000).toInt().coerceAtLeast(0)
    val mistakes: List<Int> get() = scored.filterNot(::isCorrect)

    fun tick(millis: Long): Session {
        if (finished || millis <= 0) return this
        val limit = limitSeconds * 1000L
        val elapsed = elapsedMillis + millis
        if (limit > 0 && elapsed >= limit) return copy(elapsedMillis = limit, finished = true)
        val timed = secondsPerQuestion > 0 && !revealed
        val left = if (timed) (questionMillisLeft - millis).coerceAtLeast(0) else questionMillisLeft
        val next = copy(elapsedMillis = elapsed, questionMillisLeft = left)
        if (!timed || left > 0L) return next
        // Imtihonda tanlab qöyilgan javob hisobga olinadi va keyingi savolga ötiladi
        val closed = if (next.answered) next else next.copy(answers = next.answers + (next.index to null))
        return if (showAnswers) closed else closed.advance()
    }

    /** Imtihonda [value] böş bölsa, javob öçiriladi. */
    fun answer(value: List<String>?): Session {
        if (finished || revealed) return this
        if (!showAnswers && value != null && value.all { it.isBlank() }) return copy(answers = answers - index)
        return copy(answers = answers + (index to value))
    }

    /** Oxirgi savoldan keyin test yakunlanadi. Mashqda javobsiz ötib bölmaydi. */
    fun advance(): Session = when {
        finished || (showAnswers && !answered) -> this
        index == items.lastIndex -> copy(finished = true)
        else -> copy(index = index + 1, questionMillisLeft = secondsPerQuestion * 1000L)
    }

    fun goTo(target: Int): Session =
        if (finished || !canGoBack || target !in items.indices) this else copy(index = target)

    /** Oxirigaça yetmasdan yakunlaş. */
    fun finish(): Session = if (finished) this else copy(finished = true)

    /** Töğri javob berilganlar röyxatdan çiqadi, xatolar qöşiladi. */
    fun updatedWeak(previous: List<String>): List<String> {
        val result = LinkedHashSet(previous)
        for (i in scored) {
            val key = items[i].question.key
            if (isCorrect(i)) result.remove(key) else result.add(key)
        }
        return result.toList()
    }

    /** Mavzu -> (töğri, jami); mavzusiz savollar kirmaydi. */
    fun byTopic(): Map<String, Pair<Int, Int>> = scored
        .filter { items[it].question.topic.isNotEmpty() }
        .groupBy { items[it].question.topic }
        .mapValues { (_, list) -> list.count(::isCorrect) to list.size }

    /** Natijaga kirgan savollar va ularning töğri-xatoligi: statistika uçun. */
    fun outcomes(): List<Pair<String, Boolean>> = scored.map { items[it].question.key to isCorrect(it) }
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
        return pool.filter { it.type == Type.SINGLE }
            .map { it.correct }
            .distinctBy(::key)
            .filter { key(it) !in excluded }
            .shuffled(random)
            .sortedBy { abs(it.split(' ').size - words) * 10 + abs(it.length - question.correct.length) / 4 }
            .take(3)
            .map { if (capital) it.replaceFirstChar { c -> c.uppercaseChar() } else it }
    }

    fun options(question: Question, pool: List<Question>, random: Random): List<String> = when (question.type) {
        Type.SINGLE -> {
            val wrong = question.wrong.ifEmpty { autoWrong(question, pool, random) }
            (listOf(question.correct) + wrong).shuffled(random)
        }
        Type.MULTI -> (question.corrects + question.wrong).shuffled(random)
        Type.TEXT -> emptyList()
        Type.ORDER -> {
            val mixed = question.corrects.shuffled(random)
            // Boşlanğiç tartib töğri javobning özi bölib qolmasin
            if (mixed == question.corrects) mixed.drop(1) + mixed.take(1) else mixed
        }
        Type.MATCH -> (question.matches + question.wrong).distinct().shuffled(random)
    }

    private fun playable(item: Item): Boolean = when (item.question.type) {
        // Bitta variantli savol test bölolmaydi
        Type.SINGLE, Type.MULTI -> item.options.size > 1
        Type.TEXT -> true
        Type.ORDER -> item.question.corrects.distinct().size > 1
        Type.MATCH -> item.question.corrects.size > 1 && item.question.matches.size == item.question.corrects.size
    }

    /** Sozlamadagi mavzu va darajaga mos savollar. */
    fun filter(questions: List<Question>, settings: Settings): List<Question> {
        val topics = settings.topics.toSet()
        return questions.filter {
            (topics.isEmpty() || it.topic in topics) && (settings.level == 0 || it.level == settings.level)
        }
    }

    /** [count] ta savolni mavzulardan navbatma-navbat oladi, tartib [list] dagiday qoladi. */
    private fun balanced(list: List<Item>, count: Int): List<Item> {
        if (count <= 0 || list.size <= count) return list
        val groups = list.indices.groupBy { list[it].question.topic }.values.map { ArrayDeque(it) }
        val picked = sortedSetOf<Int>()
        while (picked.size < count) {
            for (group in groups) {
                if (picked.size < count) group.removeFirstOrNull()?.let { picked.add(it) }
            }
        }
        return picked.map { list[it] }
    }

    fun start(
        setId: String,
        questions: List<Question>,
        pool: List<Question>,
        settings: Settings,
        mistakeRound: Boolean = false,
        random: Random = Random.Default,
    ): Session? {
        val filtered = filter(questions, settings)
        val ordered = if (settings.shuffleQuestions) filtered.shuffled(random) else filtered
        val items = balanced(
            ordered.map { Item(it, options(it, pool, random)) }.filter(::playable),
            settings.count,
        )
        if (items.isEmpty()) return null
        return Session(
            setId = setId,
            items = items,
            secondsPerQuestion = settings.seconds,
            showAnswers = settings.showAnswers,
            mistakeRound = mistakeRound,
            limitSeconds = settings.minutes * 60,
        )
    }
}
