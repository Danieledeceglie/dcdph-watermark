package it.dd.watermark.ui

import android.app.Activity
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import it.dd.watermark.core.Naming
import it.dd.watermark.media.GalleryTidy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Riordina la Galleria del telefono: copie elaborate in Pictures/DCD Watermark, doppioni nel cestino. */
@Composable
internal fun TidyDialog(onDone: (String) -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val cs = rememberCoroutineScope()
    var plan by remember { mutableStateOf<GalleryTidy.Plan?>(null) }
    var working by remember { mutableStateOf(false) }
    var moved by remember { mutableStateOf(0) }
    var pendingMove by remember { mutableStateOf<List<Pair<GalleryTidy.Copy, String>>>(emptyList()) }

    LaunchedEffect(Unit) { plan = withContext(Dispatchers.IO) { runCatching { GalleryTidy.plan(ctx) }.getOrNull() } }

    fun finish(trashed: Int?) {
        val parts = buildList {
            if (moved > 0) add("$moved foto spostate in ${Naming.OUTPUT_ROOT}")
            if (trashed != null && trashed > 0) add("$trashed doppioni nel cestino")
        }
        onDone(if (parts.isEmpty()) "Nessuna modifica" else parts.joinToString(" · "))
    }

    val trashLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        finish(if (r.resultCode == Activity.RESULT_OK) plan?.duplicates?.size ?: 0 else 0)
    }

    fun trashStep() {
        val p = plan ?: return finish(null)
        if (p.duplicates.isEmpty()) return finish(null)
        if (Build.VERSION.SDK_INT >= 30) {
            val pi = GalleryTidy.trashRequest(ctx, p.duplicates.map { it.uri }) ?: return finish(null)
            trashLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
        } else {
            cs.launch { finish(withContext(Dispatchers.IO) { GalleryTidy.deleteOwned(ctx, p.duplicates) }) }
        }
    }

    val writeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        cs.launch {
            if (r.resultCode == Activity.RESULT_OK) {
                val again = withContext(Dispatchers.IO) { GalleryTidy.move(ctx, pendingMove) }
                moved += pendingMove.size - again.size
            }
            trashStep()
        }
    }

    fun start() {
        val p = plan ?: return
        working = true
        cs.launch {
            val failed = withContext(Dispatchers.IO) { GalleryTidy.move(ctx, p.toMove) }
            moved = p.toMove.size - failed.size
            val pi = GalleryTidy.writeRequest(ctx, failed.map { it.first.uri })
            if (pi != null) {
                pendingMove = failed
                writeLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
            } else trashStep()
        }
    }

    val p = plan
    AlertDialog(
        onDismissRequest = { if (!working) onDismiss() },
        title = { Text("Riordina la galleria") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when {
                    p == null -> { Text("Cerco le foto elaborate…"); LinearProgressIndicator() }
                    p.isEmpty -> Text("La galleria è già in ordine: ${p.copies} foto elaborate, nessun doppione.")
                    else -> {
                        Text("Gli originali della fotocamera restano dove sono, non vengono toccati.")
                        if (p.toMove.isNotEmpty()) Text("• ${p.toMove.size} foto elaborate vanno in ${Naming.OUTPUT_ROOT}, una cartella per album.")
                        if (p.duplicates.isNotEmpty()) Text("• ${p.duplicates.size} doppioni (stessa foto elaborata più volte): resta la versione più recente, gli altri vanno nel cestino e si recuperano per 30 giorni.")
                        Text("Il telefono ti chiederà una conferma.", color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant)
                        if (working) LinearProgressIndicator()
                    }
                }
            }
        },
        confirmButton = {
            if (p != null && !p.isEmpty) Button(onClick = ::start, enabled = !working,
                colors = ButtonDefaults.buttonColors(containerColor = Pista.Red, contentColor = Color.White)) { Text("RIORDINA") }
            else TextButton(onClick = onDismiss) { Text("OK") }
        },
        dismissButton = { if (p != null && !p.isEmpty && !working) TextButton(onClick = onDismiss) { Text("Annulla") } },
    )
}
