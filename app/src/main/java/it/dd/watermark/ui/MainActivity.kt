package it.dd.watermark.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    /** Link dcdwatermark://connect ricevuto dall'area admin del sito. */
    private val link = MutableStateFlow<Uri?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        link.value = intent.data
        if (intent.getBooleanExtra(it.dd.watermark.service.SiteNotifyWorker.EXTRA_OPEN, false)) it.dd.watermark.service.SiteNotifyWorker.openRequests.value = true
        if (intent.action == android.hardware.usb.UsbManager.ACTION_USB_DEVICE_ATTACHED) it.dd.watermark.media.UsbCamera.attached.value++
    }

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
        link.value = intent?.data
        if (intent?.getBooleanExtra(it.dd.watermark.service.SiteNotifyWorker.EXTRA_OPEN, false) == true) it.dd.watermark.service.SiteNotifyWorker.openRequests.value = true
        if (intent?.action == android.hardware.usb.UsbManager.ACTION_USB_DEVICE_ATTACHED) it.dd.watermark.media.UsbCamera.attached.value++
        setContent {
            val vm: MainViewModel = viewModel()
            val ui by vm.ui.collectAsStateWithLifecycle()
            val incoming by link.collectAsStateWithLifecycle()
            LaunchedEffect(incoming) {
                incoming?.takeIf { it.scheme == "dcdwatermark" && it.host == "connect" }?.let {
                    vm.connectFromLink(it.getQueryParameter("site"), it.getQueryParameter("token"))
                }
                link.value = null
            }
            DDTheme(ui.theme) { AppScreen(vm, ui) }
        }
    }
}
