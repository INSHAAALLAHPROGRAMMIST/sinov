package uz.sinov.ilova

import android.content.Context
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Dizaynni köz bilan tekşiriş uçun hamma ekranlarning rasmi: build/screens/.
 * CI ularni "ekranlar" artefakti qilib beradi. Savollar o'ylab topilgan namunalar.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class ScreensTest {

    /** Oldingi testdan qolgan fayllar activity oçilişidan oldin tozalanadi. */
    @get:Rule(order = 0)
    val clean = object : ExternalResource() {
        override fun before() {
            File(ApplicationProvider.getApplicationContext<Context>().filesDir, "tests").deleteRecursively()
        }
    }

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private val model by lazy { ViewModelProvider(rule.activity)[AppViewModel::class.java] }

    private val sample = """
        # She ____ from London
        + is
        - are
        - am
        - be
        = He, she, it bilan "is" işlatiladi.

        # Quyidagi javoblardan qaysi biri antonim (zid ma'noli) sözlar juftligini körsatadi va gapda töğri qöllangan?
        + Expensive-cheap: bu mahsulot qimmat emas, aksinça ançagina arzon
        - Expensive-costly: bu mahsulot qimmat, juda ham qimmat
        - Expensive-rich: bu odam boy va uning mahsuloti qimmat
        - Expensive-new: bu mahsulot yangi bölgani uçun qimmat

        # How old ____ you
        + are
        - is
        - am
        - do
    """.trimIndent()

    private fun act(block: AppViewModel.() -> Unit) {
        rule.runOnUiThread { model.block() }
        rule.waitForIdle()
    }

    /** Butun ekran olinadi, şunda dialoglar ham körinadi. */
    @OptIn(ExperimentalRoborazziApi::class)
    private fun shot(name: String) {
        rule.waitForIdle()
        captureScreenRoboImage("build/screens/$name.png")
    }

    private fun tour(prefix: String) {
        shot("$prefix-01-bosh-bosh")
        act { open(Screen.Paste) }
        shot("$prefix-02-matn-joylash")

        act {
            pasteTitle = "Ingliz tili: yakuniy imtihon savollari (grammatika)"
            pasteText = sample
        }
        shot("$prefix-02b-matn-tayyor")
        act { importPaste() }
        shot("$prefix-03-qoshildi-xabari")
        act { dismissMessage() }
        val id = model.sets.first().id
        shot("$prefix-04-test")

        act { open(Screen.Edit(id, 0)) }
        shot("$prefix-05-tahrir")

        act {
            pasteTitle = "Variantsiz"
            pasteText = (1..60).joinToString("\n") { "Savol $it\tJavob $it" }
            importPaste()
            dismissMessage()
        }
        shot("$prefix-06-katta-variantsiz-test")

        act {
            updateSettings(id, set(id)!!.settings.copy(shuffleQuestions = false, seconds = 30))
            startQuiz(id)
        }
        shot("$prefix-07-savol")
        act { answer(listOf(session!!.current.options.first { it != session!!.current.question.correct })) }
        shot("$prefix-08-xato-javob")
        rule.onNodeWithContentDescription("Orqaga").performClick()
        shot("$prefix-09-toxtatildi")
        act { leaveQuiz() }
        shot("$prefix-10-davom-ettirish")
        act { open(Screen.Home) }
        shot("$prefix-11-bosh-royxat")

        act {
            resume(id)
            next()
        }
        shot("$prefix-12-uzun-savol")
        act { answer(listOf(session!!.current.question.correct)) }
        shot("$prefix-13-togri-javob")
        act {
            next()
            answer(null)
        }
        shot("$prefix-14-vaqt-tugadi")
        act { next() }
        shot("$prefix-15-natija")
        act { back() }
        shot("$prefix-16-xatolar-tugmasi")
        act { open(Screen.Stats(id)) }
        shot("$prefix-17-tarix")

        act {
            open(Screen.Home)
            pasteTitle = "Aralaş turlar"
            pasteText = mixed
            importPaste()
            dismissMessage()
        }
        val other = model.sets.first { it.title == "Aralaş turlar" }.id
        shot("$prefix-18-mavzuli-test")
        act { open(Screen.Edit(other, 2)) }
        shot("$prefix-19-moslik-tahriri")
        act {
            updateSettings(other, set(other)!!.settings.copy(shuffleQuestions = false, showAnswers = false, minutes = 10))
            startQuiz(other)
        }
        listOf("bir-neca", "yozma", "moslik", "tartib").forEachIndexed { i, name ->
            shot("$prefix-2$i-$name")
            act { next() }
        }
        shot("$prefix-24-imtihon-natijasi")
        act {
            leaveQuiz()
            updateSettings(other, set(other)!!.settings.copy(showAnswers = true))
            startQuiz(other)
            answer(set(other)!!.questions[0].corrects)
        }
        shot("$prefix-25-mashq-bir-neca-javob")
    }

    private val mixed = """
        @ Geografiya
        # Qaysilari daryo?
        + Amudaryo
        + Sirdaryo
        - Orol
        - Çimyon

        # Özbekiston poytaxti qaysi şahar?
        > Toşkent

        # Poytaxtlarni moslang
        ~ Fransiya | Parij
        ~ Yaponiya | Tokio
        ~ Misr | Qohira

        @ Informatika
        # Kiçikdan kattaga tartiblang
        ^ bit
        ^ bayt
        ^ kilobayt
        ! oson
    """.trimIndent()

    @Test
    fun yorug() = tour("yorug")

    @Test
    @Config(qualifiers = "+night")
    fun qora() = tour("qora")

    /** Kiçik telefon va kattalaştirilgan şrift */
    @Test
    @Config(qualifiers = "w320dp-h569dp-xhdpi", fontScale = 1.3f)
    fun kichik() = tour("kichik")
}
