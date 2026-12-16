package uz.sinov.ilova

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.sinov.ilova.data.Parsers
import uz.sinov.ilova.data.Printout
import uz.sinov.ilova.data.Question
import uz.sinov.ilova.data.Settings
import uz.sinov.ilova.data.Store
import uz.sinov.ilova.data.Type
import uz.sinov.ilova.quiz.Grading
import uz.sinov.ilova.quiz.QuizBuilder
import java.nio.file.Files
import kotlin.random.Random

class FeaturesTest {
    private val multi = Question("m", "a", listOf("c"), type = Type.MULTI, more = listOf("b"))
    private val written = Question("t", "Toşkent", type = Type.TEXT, more = listOf("3,5"))
    private val order = Question("o", "1", type = Type.ORDER, more = listOf("2", "3"))
    private val match = Question("j", "x", type = Type.MATCH, more = listOf("y"), matches = listOf("X", "Y"))
    private val single = listOf(
        Question("a", "1", listOf("x", "y")),
        Question("b", "2", listOf("x", "y")),
        Question("c", "3", listOf("x", "y")),
    )

    private fun exam(questions: List<Question>, settings: Settings = Settings()) = QuizBuilder.start(
        "id",
        questions,
        questions,
        settings.copy(shuffleQuestions = false, showAnswers = false),
        random = Random(1),
    )!!

    @Test
    fun writtenAnswersIgnoreAlphabetApostropheAndNumberFormat() {
        assertTrue(Grading.sameText("O'zbekiston", "  özbekiston. "))
        assertTrue(Grading.sameText("Gʻalaba", "ğalaba"))
        assertTrue(Grading.sameText("Toshkent", "Toşkent"))
        assertTrue(Grading.sameText("3,5", "3.50"))
        assertFalse(Grading.sameText("Toshkent", "Samarqand"))
        assertFalse(Grading.sameText("35", "3,5"))
    }

    @Test
    fun eachTypeIsGraded() {
        assertTrue(Grading.isCorrect(multi, listOf("b", "a")))
        assertFalse(Grading.isCorrect(multi, listOf("a")))
        assertFalse(Grading.isCorrect(multi, listOf("a", "b", "c")))
        assertTrue(Grading.isCorrect(written, listOf("toshkent")))
        assertTrue(Grading.isCorrect(written, listOf("3.5")))
        assertTrue(Grading.isCorrect(order, listOf("1", "2", "3")))
        assertFalse(Grading.isCorrect(order, listOf("2", "1", "3")))
        assertTrue(Grading.isCorrect(match, listOf("X", "Y")))
        assertFalse(Grading.isCorrect(match, listOf("X", "")))
        assertFalse(Grading.isCorrect(match, null))
    }

    @Test
    fun marksFollowChosenScale() {
        assertEquals(5, Grading.mark(86, 0))
        assertEquals(4, Grading.mark(85, 0))
        assertEquals(3, Grading.mark(56, 0))
        assertEquals(2, Grading.mark(55, 0))
        assertEquals(4, Grading.mark(86, 1))
        assertNull(Grading.mark(100, 2))
    }

    @Test
    fun allTypesSurviveTextRoundTrip() {
        val questions = listOf(
            multi.copy(topic = "Bir", level = 3),
            written.copy(topic = "Bir"),
            order,
            match.copy(wrong = listOf("Z"), note = "izoh"),
        )

        val result = Parsers.fromText(Parsers.toText(questions))

        assertEquals(emptyList<String>(), result.skipped)
        assertEquals(questions, result.questions)
    }

    @Test
    fun tableColumnsSetTypeTopicAndLevel() {
        val result = Parsers.fromRows(
            listOf(
                listOf("Savol", "Javob", "V1", "Tur", "Mavzu", "Qiyinlik"),
                listOf("m", "a; b", "c", "bir neça", "Bir", "qiyin"),
                listOf("j", "x | X; y | Y", "", "moslik", "", ""),
                listOf("s", "ha", "yöq", "", "Ikki", "1"),
                listOf("z", "1", "", "nomalum", "", ""),
            ),
        )

        assertEquals(
            listOf(
                multi.copy(topic = "Bir", level = 3),
                match,
                Question("s", "ha", listOf("yöq"), topic = "Ikki", level = 1),
            ),
            result.questions,
        )
        assertEquals(1, result.skipped.size)
    }

    @Test
    fun numberedTestFromTextbookGetsMarkers() {
        val source = """
            1-mavzu yuzasidan test
            1. Kompyuterning asosiy qurilmasi
            qaysi?
            A) printer B) protsessor C) skaner
            Javob: B
            2) Eng kiçik axborot birligi
            А) bayt
            *В) bit
        """.trimIndent()

        val marked = Parsers.mark(source)

        assertEquals(
            "# Kompyuterning asosiy qurilmasi qaysi?\n- printer\n+ protsessor\n- skaner\n\n" +
                "# Eng kiçik axborot birligi\n- bayt\n+ bit",
            marked,
        )
        assertEquals(2, Parsers.fromText(marked).questions.size)
    }

    @Test
    fun plainProseIsNotTouchedByMarking() {
        val source = "Birinçi qator.\n1. Band\n2. Yana band"

        assertEquals(source, Parsers.mark(source))
    }

    @Test
    fun prefixReplacesMarkerOnCursorLine() {
        val text = "savol\n- javob\n"

        assertEquals("# savol\n- javob\n" to 7, Parsers.prefixLines(text, 2, 2, "#"))
        assertEquals("savol\n+ javob\n", Parsers.prefixLines(text, 8, 8, "+").first)
    }

    @Test
    fun examAllowsChangingSkippingAndGoingBack() {
        var session = exam(single).answer(listOf("x")).answer(listOf("1")).advance().advance()
        assertEquals(2, session.index)

        session = session.goTo(1).answer(listOf("x"))
        session = session.finish()

        assertEquals(1, session.correctCount)
        assertEquals(3, session.scoredCount)
        assertEquals(33, session.percent)
        assertEquals(listOf(1, 2), session.mistakes)
    }

    @Test
    fun totalTimeLimitEndsExam() {
        val session = exam(single, Settings(minutes = 1)).answer(listOf("1")).tick(59_000)
        assertFalse(session.finished)
        assertEquals(1, session.secondsLeft)

        val done = session.tick(5_000)

        assertTrue(done.finished)
        assertEquals(60, done.totalSeconds)
    }

    @Test
    fun questionTimeKeepsSelectedAnswerAndForbidsReturn() {
        val session = exam(single, Settings(seconds = 10)).answer(listOf("1")).tick(10_000)

        assertEquals(1, session.index)
        assertTrue(session.isCorrect(0))
        assertEquals(1, session.goTo(0).index)
    }

    @Test
    fun countIsSharedBetweenTopicsAndFilterApplies() {
        val questions = (1..6).map { Question("a$it", "$it", listOf("x"), topic = "A") } +
            (1..2).map { Question("b$it", "$it", listOf("x"), topic = "B", level = 3) }

        val four = exam(questions, Settings(count = 4)).items.map { it.question.topic }
        val hard = exam(questions, Settings(level = 3)).items.map { it.question.topic }

        assertEquals(listOf("A", "A", "B", "B"), four)
        assertEquals(listOf("B", "B"), hard)
    }

    @Test
    fun orderQuestionNeverStartsSolved() {
        repeat(30) { seed ->
            assertFalse(QuizBuilder.options(order, emptyList(), Random(seed)) == order.corrects)
        }
    }

    @Test
    fun printedKeyPointsAtCorrectOption() {
        val printout = Printout.of("T", listOf(single[0]), Random(3))

        val option = printout.questions.first { it.text.endsWith(") 1") }.text.trim().substringBefore(')')

        assertEquals("1. $option", printout.key.last().text)
    }

    @Test
    fun filesSavedByPreviousVersionStillOpen() {
        val dir = Files.createTempDirectory("sinov-eski").toFile()
        dir.resolve("id.json").writeText(
            """{"id":"id","title":"T","createdAt":1,"count":0,"seconds":0,"shuffle":true,"showAnswers":true,
            "questions":[{"text":"a","correct":"1","wrong":["x"],"note":""}],
            "last":{"correct":1,"total":1,"seconds":4}}""",
        )
        dir.resolve("sessions").mkdirs()
        dir.resolve("sessions/id.json").writeText(
            """{"setId":"id","items":[{"text":"a","correct":"1","wrong":["x"],"note":"","options":["x","1"]}],
            "seconds":0,"showAnswers":true,"index":0,"answers":[{"i":0,"a":"1"}],"left":0,"elapsed":10}""",
        )
        val store = Store(dir)

        val set = store.loadAll().single()
        val session = store.loadSessions().getValue("id")

        assertEquals(listOf(Question("a", "1", listOf("x"))), set.questions)
        assertEquals(1, set.last!!.correct)
        assertEquals(mapOf(0 to listOf("1")), session.answers)
        assertEquals(1, session.correctCount)
        dir.deleteRecursively()
    }
}
