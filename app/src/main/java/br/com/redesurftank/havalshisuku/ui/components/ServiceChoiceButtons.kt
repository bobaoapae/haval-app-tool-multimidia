package br.com.redesurftank.havalshisuku.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.redesurftank.havalshisuku.models.BottomBarState.SwipeUpAction

/**
 * Horizontal selector buttons for a service Impulse brings up on the main display: the bar's swipe
 * up (Configurações) and "Iniciar serviço na projeção no cluster" (Telas). Impulse Home leads the
 * row while it is installed. "Escolher app" shows the picked app's name once there is one, and
 * tapping it calls [onSelect] every time, so the caller can reopen its app picker.
 */
@Composable
fun ServiceChoiceButtons(
    selected: SwipeUpAction,
    customPackage: String,
    onSelect: (SwipeUpAction) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val context = LocalContext.current
    val pm = context.packageManager
    val homeInstalled = remember { SwipeUpAction.isImpulseHomeInstalled(pm) }
    val customLabel = remember(customPackage) {
        if (customPackage.isBlank()) null
        else runCatching {
            pm.getApplicationLabel(pm.getApplicationInfo(customPackage, 0)).toString()
        }.getOrDefault(customPackage)
    }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
        ) {
            SwipeUpAction.options(homeInstalled, selected).forEach { option ->
                val on = option == selected
                val shape = RoundedCornerShape(16.dp)
                Box(
                    modifier = Modifier
                        .clip(shape)
                        .background(if (on && enabled) ImpTokens.Accent.copy(alpha = 0.25f) else Color.Transparent)
                        .border(1.dp, if (on && enabled) ImpTokens.Accent else ImpTokens.TrackOff, shape)
                        .clickable(enabled = enabled) { onSelect(option) }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    // The picked app names its own button (owner, 2026-12-04).
                    val text = if (option == SwipeUpAction.CUSTOM_APP && customLabel != null) "$customLabel  ✎" else option.label
                    Text(
                        text,
                        color = if (!enabled) ImpTokens.TextMuted else if (on) Color.White else ImpTokens.TextSecondary,
                        fontSize = 14.sp,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }
        if (selected == SwipeUpAction.CUSTOM_APP && customLabel == null) {
            Text(
                "Toque em \"Escolher app\" para escolher o app que abre",
                color = if (enabled) ImpTokens.Accent else ImpTokens.TextMuted,
                fontSize = 12.sp
            )
        } else if (selected == SwipeUpAction.IMPULSE_HOME && !homeInstalled) {
            Text(
                "Impulse Home não está instalado: abre o Impulse Drive.",
                color = ImpTokens.TextSecondary,
                fontSize = 12.sp
            )
        }
    }
}
