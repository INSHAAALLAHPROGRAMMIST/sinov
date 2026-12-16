package uz.sinov.ilova.quiz

import uz.sinov.ilova.data.Question
import uz.sinov.ilova.data.SCALES
import uz.sinov.ilova.data.Type
import java.util.Locale

/** Javobni tekşiriş va baho. Android'ga boğliq emas. */
object Grading {
    private val apostrophes = Regex("[ʻʼʹ‘’‛´`ˈ]")
    private val spaces = Regex("[\\s\\u00A0]+")

    /**
     * Yozma javoblarni solişhtiriş uçun: katta-kiçik harf, apostrof turi, eski va yangi alifbo (o' = ö, g' = ğ,
     * sh = ş, ch = ç), ortiqça probel va oxirdagi tiniş belgisi farq qilmaydi.
     */
    fun normalize(value: String): String = value
        .lowercase(Locale.ROOT)
        .replace(apostrophes, "'")
        .replace("o'", "ö")
        .replace("g'", "ğ")
        .replace("sh", "ş")
        .replace("ch", "ç")
        .replace(spaces, " ")
        .trim()
        .trimEnd('.', '!', '?', ';', ',')
        .trim()

    private fun number(value: String) = value.replace(spaces, "").replace(',', '.').toBigDecimalOrNull()

    fun sameText(expected: String, actual: String): Boolean {
        val a = number(expected)
        val b = number(actual)
        return if (a != null && b != null) a.compareTo(b) == 0 else normalize(expected) == normalize(actual)
    }

    fun isCorrect(question: Question, answer: List<String>?): Boolean {
        if (answer.isNullOrEmpty()) return false
        return when (question.type) {
            Type.SINGLE -> answer.single() == question.correct
            Type.MULTI -> answer.toSet() == question.corrects.toSet()
            Type.TEXT -> question.corrects.any { sameText(it, answer.first()) }
            Type.ORDER -> answer == question.corrects
            Type.MATCH -> answer == question.matches
        }
    }

    /** 5 ballik baho; şkala tanlanmagan bölsa null. */
    fun mark(percent: Int, scale: Int): Int? {
        val (five, four, three) = SCALES.getOrNull(scale) ?: return null
        return when {
            percent >= five -> 5
            percent >= four -> 4
            percent >= three -> 3
            else -> 2
        }
    }
}
