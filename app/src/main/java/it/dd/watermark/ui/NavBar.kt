package it.dd.watermark.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Pagine elencate in "Altro": il tasto indietro riporta lì. */
internal val MORE_TABS = setOf(Tab.WATERMARK, Tab.AUTO, Tab.BATCH, Tab.HISTORY, Tab.CAMERA, Tab.HYPEROS, Tab.SETTINGS)

/** Barra in basso: Home · Galleria · Elabora · Sito · Altro. */
@Composable
internal fun BottomBar(tab: Tab, onTab: (Tab) -> Unit, onNew: () -> Unit) {
    val section = when (tab) {
        Tab.HOME, Tab.SHARE, Tab.SITE -> tab
        else -> Tab.MORE
    }
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).navigationBarsPadding()) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        Row(Modifier.fillMaxWidth().height(68.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            NavItem("Home", Icons.Rounded.Home, section == Tab.HOME) { onTab(Tab.HOME) }
            NavItem("Galleria", Icons.Rounded.PhotoLibrary, section == Tab.SHARE) { onTab(Tab.SHARE) }
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).clickable(onClick = onNew).padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.size(width = 52.dp, height = 34.dp).clip(RoundedCornerShape(12.dp)).background(Pista.Red),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp)) }
                Spacer(Modifier.height(2.dp))
                Text("Elabora", fontSize = 11.sp, fontWeight = FontWeight.Black, color = Pista.Red)
            }
            NavItem("Sito", Icons.Rounded.Language, section == Tab.SITE) { onTab(Tab.SITE) }
            NavItem("Altro", Icons.Rounded.Menu, section == Tab.MORE) { onTab(Tab.MORE) }
        }
    }
}

@Composable
private fun RowScope.NavItem(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    val tint by animateColorAsState(if (selected) Pista.Red else MaterialTheme.colorScheme.onSurfaceVariant, label = "nav")
    Column(
        Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = null, tint = tint)
        Spacer(Modifier.height(2.dp))
        Text(label, fontSize = 11.sp, fontWeight = if (selected) FontWeight.Black else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
