package it.dd.watermark.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        // Uscita animata: il logo si ingrandisce e svanisce.
        splash.setOnExitAnimationListener { view ->
            runCatching {
                view.iconView.animate().scaleX(1.35f).scaleY(1.35f).setDuration(380).start()
            }
            view.view.animate().alpha(0f).setStartDelay(120).setDuration(320).withEndAction { view.remove() }.start()
        }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: MainViewModel = viewModel()
            val ui by vm.ui.collectAsStateWithLifecycle()
            DDTheme(ui.theme) { AppScreen(vm, ui) }
        }
    }
}
