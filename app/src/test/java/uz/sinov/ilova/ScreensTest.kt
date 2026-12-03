package uz.sinov.ilova

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.lifecycle.ViewModelProvider
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Dizaynni köz bilan tekşiriş uçun hamma ekranlarning rasmi: build/screens/.
 * CI ularni "ekranlar" artefakti qilib beradi. Savollar o'ylab topilgan namunalar.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class ScreensTest {

    @get:Rule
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

    private fun shot(name: String) {
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/screens/$name.png")
    }

    /** Dialog alohida oynada çiqadi, şuning uçun butun ekran olinadi. */
    @OptIn(ExperimentalRoborazziApi::class)
    private fun shotWithDialog(name: String) {
        rule.waitForIdle()
        captureScreenRoboImage("build/screens/$name.png")
    }

    private fun tour(prefix: String) {
        shot("$prefix-01-bosh-bosh")
        act { open(Screen.Paste) }
        shot("$prefix-02-matn-qoyish")

        act { importText("Ingliz tili: yakuniy imtihon savollari (grammatika)", sample) }
        shotWithDialog("$prefix-03-qoshildi-xabari")
        act { dismissMessage() }
        shot("$prefix-04-test")
        val id = model.sets.first().id

        act { open(Screen.Edit(id, 0)) }
        shot("$prefix-05-tahrir")

        act {
            importText("Variantsiz", "15\tFifteen\n45\tForty-five\n99\tNinety-nine\n60\tSixty")
            dismissMessage()
        }
        shot("$prefix-06-variantsiz-test")
        act { open(Screen.Home) }
        shot("$prefix-07-bosh-royxat")

        act {
            updateSettings(id, set(id)!!.settings.copy(shuffleQuestions = false, seconds = 30))
            startQuiz(id)
        }
        shot("$prefix-08-savol")
        act { answer(session!!.current.options.first { it != session!!.current.question.correct }) }
        shot("$prefix-09-xato-javob")
        act { next() }
        shot("$prefix-10-uzun-savol")
        act { answer(session!!.current.question.correct) }
        shot("$prefix-11-togri-javob")
        act {
            next()
            answer(null)
        }
        shot("$prefix-12-vaqt-tugadi")
        act { next() }
        shot("$prefix-13-natija")
    }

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
