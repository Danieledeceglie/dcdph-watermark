package it.dd.watermark.ui

import android.app.Application
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import it.dd.watermark.data.Prefs
import it.dd.watermark.data.ThemeMode
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Screenshot delle schermate principali, generati solo in CI (DCD_SCREENS=1) per controllare l'aspetto. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi")
class ScreenshotTest {
    @get:Rule val compose = createComposeRule()
    private val out = "build/outputs/roborazzi"
    private val app get() = ApplicationProvider.getApplicationContext<Application>()

    @Before fun only() {
        assumeTrue(System.getenv("DCD_SCREENS") == "1")
        Prefs(app).autoUpdate = false
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1500)
        compose.onRoot().captureRoboImage("$out/$name.png")
    }

    private fun showApp(theme: ThemeMode) {
        val vm = MainViewModel(app)
        compose.setContent {
            val ui by vm.ui.collectAsState()
            DDTheme(theme) { AppScreen(vm, ui.copy(onboardingDone = true)) }
        }
    }

    @Test fun onboarding() {
        val vm = MainViewModel(app)
        compose.setContent {
            val ui by vm.ui.collectAsState()
            DDTheme(ThemeMode.DARK) { Onboarding(vm, ui, hasMedia = false, perm = 0) {} }
        }
        shot("01_benvenuto")
        compose.onNodeWithText("INIZIA").performClick(); shot("02_foto")
        for (n in listOf("03_logo", "04_album", "05_hyperos", "06_pronto")) {
            compose.onNodeWithText("AVANTI").performClick(); shot(n)
        }
    }

    @Test fun home() { showApp(ThemeMode.DARK); shot("10_home") }

    @Test fun homeChiaro() { showApp(ThemeMode.LIGHT); shot("11_home_chiaro") }

    @Test fun pagine() {
        showApp(ThemeMode.DARK)
        for ((label, name) in listOf("LOGO E STILE" to "20_logo", "AUTOMATICO" to "21_automatico",
            "ELABORA FOTO" to "22_elabora", "TAGGA E INVIA" to "23_tagga", "Il mio sito" to "24_sito")) {
            compose.onNodeWithText(label).performClick(); shot(name)
            compose.onNode(hasContentDescription("Indietro"), useUnmergedTree = true).performClick()
            compose.waitForIdle()
        }
    }
}
