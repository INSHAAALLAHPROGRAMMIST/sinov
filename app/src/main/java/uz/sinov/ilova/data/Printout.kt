package uz.sinov.ilova.data

import uz.sinov.ilova.quiz.QuizBuilder
import kotlin.random.Random

/** Qoğozga çiqariladigan bitta abzas. [heading] — qalin, [gap] — oldidan böş joy. */
data class Line(val text: String, val heading: Boolean = false, val gap: Boolean = false)

/** Test varaqasi: savollar va variantlar, keyin alohida sahifadagi javoblar kaliti. */
data class Printout(val questions: List<Line>, val key: List<Line>) {
    companion object {
        private val letters = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"

        private fun mark(i: Int) = letters.getOrNull(i)?.toString() ?: "${i + 1}"

        fun of(title: String, questions: List<Question>, random: Random = Random.Default): Printout {
            val sheet = mutableListOf(
                Line(title, heading = true),
                Line("F.I.Sh.: ______________________    Sana: ____________", gap = true),
            )
            val key = mutableListOf(Line("Javoblar kaliti: $title", heading = true))
            var number = 0
            for (question in questions) {
                val options = QuizBuilder.options(question, questions, random)
                number++
                sheet += Line("$number. ${question.text}", gap = true)
                val answer = when (question.type) {
                    Type.SINGLE, Type.MULTI -> {
                        options.forEachIndexed { i, o -> sheet += Line("    ${mark(i)}) $o") }
                        options.indices.filter { options[it] in question.corrects }.joinToString(", ", transform = ::mark)
                    }
                    Type.TEXT -> {
                        sheet += Line("    Javob: ______________________")
                        question.answerText
                    }
                    Type.ORDER -> {
                        options.forEachIndexed { i, o -> sheet += Line("    ${mark(i)}) $o") }
                        sheet += Line("    Töğri tartib: ______________________")
                        question.corrects.joinToString(" – ") { mark(options.indexOf(it)) }
                    }
                    Type.MATCH -> {
                        question.corrects.forEachIndexed { i, left -> sheet += Line("    ${i + 1}) $left  ______") }
                        options.forEachIndexed { i, o -> sheet += Line("        ${mark(i)}) $o") }
                        question.matches.mapIndexed { i, right -> "${i + 1}-${mark(options.indexOf(right))}" }
                            .joinToString(", ")
                    }
                }
                key += Line("$number. $answer")
            }
            return Printout(sheet, key)
        }
    }
}
