package uz.sinov.ilova

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.sinov.ilova.data.LastResult
import uz.sinov.ilova.data.Question
import uz.sinov.ilova.data.QuizSet
import uz.sinov.ilova.data.Settings
import uz.sinov.ilova.data.Store
import uz.sinov.ilova.quiz.QuizBuilder
import java.nio.file.Files
import kotlin.random.Random

class SessionTest {
    private val questions = listOf(
        Question("a", "1", listOf("x", "y")),
        Question("b", "2", listOf("x", "y")),
        Question("c", "3", listOf("x", "y")),
    )

    private fun start(settings: Settings) =
        QuizBuilder.start("id", questions, questions, settings, random = Random(1))!!

    private val ordered = Settings(shuffleQuestions = false)

    @Test
    fun scoresAnswersAndTotalTime() {
        var session = start(ordered)

        // Ikkinçi bosiş javobni özgartirmaydi
        session = session.tick(1_000).answer(listOf("1")).answer(listOf("x")).advance()
        session = session.tick(2_000).answer(listOf("x")).advance()
        session = session.tick(2_000).answer(listOf("3")).advance()

        assertTrue(session.finished)
        assertEquals(2, session.correctCount)
        assertEquals(66, session.percent)
        assertEquals(listOf(1), session.mistakes)
        assertEquals(5, session.totalSeconds)
    }

    @Test
    fun timerRunsOnlyThroughTicksAndExpiresIntoMistake() {
        var session = start(ordered.copy(seconds = 10)).tick(4_000)
        assertEquals(6_000L, session.questionMillisLeft)

        session = session.tick(7_000)

        assertTrue(session.answered)
        assertNull(session.answers[0])
        assertEquals(listOf(0), session.mistakes)
        // Javobdan keyin savol vaqti ketmaydi, keyingi savol töliq vaqtdan boşlanadi
        assertEquals(0L, session.tick(1_000).questionMillisLeft)
        assertEquals(10_000L, session.advance().questionMillisLeft)
    }

    @Test
    fun finishingEarlyScoresOnlyAnsweredQuestions() {
        val session = start(ordered).answer(listOf("1")).advance().finish()

        assertEquals(1, session.answeredCount)
        assertEquals(2, session.unansweredCount)
        assertEquals(100, session.percent)
        assertTrue(session.mistakes.isEmpty())
    }

    @Test
    fun weakListGainsMistakesAndDropsSolved() {
        val session = start(ordered).answer(listOf("1")).advance().answer(listOf("x")).advance().finish()

        val weak = session.updatedWeak(listOf(questions[0].key, questions[2].key))

        assertEquals(listOf(questions[2].key, questions[1].key), weak)
    }

    @Test
    fun examModeFinishesAfterLastQuestionAndCountLimits() {
        val answered = start(Settings(count = 1, showAnswers = false)).answer(listOf("x"))
        assertFalse(answered.finished)
        val session = answered.advance()

        assertEquals(1, session.items.size)
        assertTrue(session.finished)
    }

    @Test
    fun cannotAdvanceWithoutAnswer() {
        assertEquals(0, start(ordered).advance().index)
    }

    @Test
    fun optionsContainCorrectAnswerOnce() {
        for (item in start(Settings()).items) {
            assertEquals(1, item.options.count { it == item.question.correct })
            assertEquals(3, item.options.size)
        }
    }

    @Test
    fun autoOptionsSkipAnswersOfSameQuestionText() {
        val pool = listOf(
            Question("Antonim juftini toping", "big-small"),
            Question("Antonim juftini toping", "old-new"),
            Question("c", "apple"),
            Question("d", "pen"),
        )

        val wrong = QuizBuilder.autoWrong(pool[0], pool, Random(1))

        assertEquals(setOf("apple", "pen"), wrong.toSet())
        assertFalse("old-new" in wrong)
    }

    @Test
    fun singleQuestionWithoutOptionsCannotStart() {
        val lonely = listOf(Question("a", "1"))

        assertNull(QuizBuilder.start("id", lonely, lonely, Settings()))
    }

    @Test
    fun storeSavesSetsAndUnfinishedSessions() {
        val dir = Files.createTempDirectory("sinov").toFile()
        val store = Store(dir)
        val set = QuizSet(
            id = "id",
            title = "Test",
            questions = questions + Question("d", "4", note = "izoh"),
            createdAt = 5,
            settings = Settings(count = 2, seconds = 30, shuffleQuestions = false, showAnswers = false),
            last = LastResult(1, 2, 3),
            weak = listOf(questions[1].key),
        )
        val session = start(ordered.copy(seconds = 20)).tick(1_500).answer(null).advance().answer(listOf("2")).tick(100)

        store.save(set)
        store.save(set.copy(title = "Yangi nom"))
        store.saveSession(session)
        dir.resolve("broken.json").writeText("{")

        assertEquals(listOf(set.copy(title = "Yangi nom")), store.loadAll())
        assertEquals(mapOf("id" to session), store.loadSessions())
        store.delete("id")
        assertTrue(store.loadAll().isEmpty())
        assertTrue(store.loadSessions().isEmpty())
        dir.deleteRecursively()
    }
}
