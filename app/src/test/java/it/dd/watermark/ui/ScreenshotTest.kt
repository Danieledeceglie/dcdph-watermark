package it.dd.watermark.ui

import android.app.Application
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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

    private fun page(label: String, name: String) {
        showApp(ThemeMode.DARK)
        compose.onNodeWithText(label).performClick(); shot(name)
    }

    @Test fun logo() = page("LOGO E STILE", "20_logo")
    @Test fun automatico() = page("AUTOMATICO", "21_automatico")
    @Test fun tagga() = page("TAGGA E INVIA", "23_tagga")
    @Test fun sito() = page("Sito", "24_sito")
    @Test fun altro() = page("Altro", "25_altro")

    @Test fun editor() {
        val vm = MainViewModel(app)
        vm.startEditor(listOf(android.net.Uri.parse("content://media/external/images/media/1")))
        compose.setContent {
            val ui by vm.ui.collectAsState()
            DDTheme(ThemeMode.DARK) { AppScreen(vm, ui.copy(onboardingDone = true)) }
        }
        shot("30_elabora")
        compose.onNodeWithText("REGOLA").performClick(); shot("31_regola")
        compose.onNodeWithText("TAG").performClick(); shot("32_tag")
        compose.onNodeWithText("LOGO").performClick(); shot("33_logo")
        compose.onNodeWithText("FIGURINA").performClick(); shot("34_figurina")
    }

    /** Cornici delle figurine su sfondo trasparente, per gli esempi da mostrare prima di approvare. */
    @Test fun figurineCornici() {
        val a = it.dd.watermark.core.FigurinaRenderer.assets(app)
        java.io.File(out).mkdirs()
        it.dd.watermark.core.FigurinaClub.entries.forEach { club ->
            val bmp = android.graphics.Bitmap.createBitmap(1470, 1950, android.graphics.Bitmap.Config.ARGB_8888)
            it.dd.watermark.core.FigurinaRenderer.draw(bmp, it.dd.watermark.core.FigurinaSpec(enabled = true, club = club,
                name = "Marco Rossi", race = "80 m", time = "10\"45", date = "21/12/2026", position = "1°", place = "Bari"), a)
            java.io.FileOutputStream("$out/fig_${club.name.lowercase()}.png").use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
