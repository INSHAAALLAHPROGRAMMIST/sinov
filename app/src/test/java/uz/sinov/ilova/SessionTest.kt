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
    )

    private fun start(settings: Settings) =
        QuizBuilder.start("id", questions, questions, settings, now = 1_000, random = Random(1))!!

    @Test
    fun scoresAnswersAndTimeouts() {
        var session = start(Settings(shuffleQuestions = false))

        session = session.answer("1", 2_000)
        // Ikkinçi bosiş javobni özgartirmaydi
        session = session.answer("x", 2_100)
        session = session.advance(3_000)
        session = session.answer(null, 4_000).advance(6_000)

        assertTrue(session.finished)
        assertEquals(1, session.correctCount)
        assertEquals(50, session.percent)
        assertEquals(listOf(1), session.mistakes)
        assertEquals(5, session.totalSeconds)
    }

    @Test
    fun examModeAdvancesAtOnceAndCountLimits() {
        val session = start(Settings(count = 1, showAnswers = false)).answer("x", 2_000)

        assertEquals(1, session.items.size)
        assertTrue(session.finished)
    }

    @Test
    fun cannotAdvanceWithoutAnswer() {
        val session = start(Settings(seconds = 10))

        assertEquals(0, session.advance(2_000).index)
        assertEquals(7_000L, session.remainingMillis(4_000))
        assertEquals(0L, session.remainingMillis(60_000))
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

        assertNull(QuizBuilder.start("id", lonely, lonely, Settings(), now = 0))
    }

    @Test
    fun storeSavesAndLoads() {
        val dir = Files.createTempDirectory("sinov").toFile()
        val store = Store(dir)
        val set = QuizSet(
            id = "one",
            title = "Test",
            questions = questions + Question("c", "3", note = "izoh"),
            createdAt = 5,
            settings = Settings(count = 2, seconds = 30, shuffleQuestions = false, showAnswers = false),
            last = LastResult(1, 2, 3),
        )

        store.save(set)
        store.save(set.copy(title = "Yangi nom"))
        dir.resolve("broken.json").writeText("{")

        assertEquals(listOf(set.copy(title = "Yangi nom")), store.loadAll())
        store.delete("one")
        assertTrue(store.loadAll().isEmpty())
        dir.deleteRecursively()
    }
}
