package it.dd.watermark.ui

import android.Manifest
import android.app.Application
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Screenshot delle schermate principali, generati solo in CI (DCD_SCREENS=1) per controllare l'aspetto. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi")
class ScreenshotTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val out = "build/outputs/roborazzi"

    @Before fun only() = assumeTrue(System.getenv("DCD_SCREENS") == "1")

    private fun launch(onboarding: Boolean, theme: ThemeMode = ThemeMode.DARK, media: Boolean = true): ActivityScenario<MainActivity> {
        val app = ApplicationProvider.getApplicationContext<Application>()
        if (media) shadowOf(app).grantPermissions(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.ACCESS_MEDIA_LOCATION,
            Manifest.permission.POST_NOTIFICATIONS)
        Prefs(app).apply { onboardingDone = !onboarding; autoUpdate = false; themeMode = theme }
        return ActivityScenario.launch(MainActivity::class.java)
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1500)
        compose.onRoot().captureRoboImage("$out/$name.png")
    }

    @Test fun onboarding() = launch(onboarding = true, media = false).use {
        shot("01_benvenuto")
        compose.onNodeWithText("INIZIA").performClick(); shot("02_foto")
        compose.onNodeWithText("AVANTI").performClick(); shot("03_logo")
        compose.onNodeWithText("AVANTI").performClick(); shot("04_album")
        compose.onNodeWithText("AVANTI").performClick(); shot("05_hyperos")
        compose.onNodeWithText("AVANTI").performClick(); shot("06_pronto")
    }

    @Test fun home() = launch(onboarding = false).use { shot("10_home") }

    @Test fun homeChiaro() = launch(onboarding = false, theme = ThemeMode.LIGHT).use { shot("11_home_chiaro") }

    @Test fun pagine() = launch(onboarding = false).use {
        for ((label, name) in listOf("LOGO E STILE" to "20_logo", "AUTOMATICO" to "21_automatico", "ELABORA FOTO" to "22_elabora",
            "TAGGA E INVIA" to "23_tagga")) {
            compose.onNodeWithText(label).performClick(); shot(name)
            compose.onNodeWithContentDescriptionSafe("Indietro")
        }
    }

    private fun androidx.compose.ui.test.junit4.ComposeTestRule.onNodeWithContentDescriptionSafe(d: String) {
        onNode(androidx.compose.ui.test.hasContentDescription(d)).performClick()
        waitForIdle()
    }
}
