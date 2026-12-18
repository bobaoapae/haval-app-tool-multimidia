package br.com.redesurftank.havalshisuku.ui.components

import android.content.SharedPreferences
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import br.com.redesurftank.havalshisuku.models.SharedPreferencesKeys
import br.com.redesurftank.havalshisuku.utils.FuelTankConfig
import br.com.redesurftank.havalshisuku.utils.FuelTankConfigStore
import br.com.redesurftank.havalshisuku.utils.FuelTankPolicy

@Composable
internal fun rememberFuelTankConfig(prefs: SharedPreferences): FuelTankConfig {
    val lifecycleOwner = LocalView.current.findViewTreeLifecycleOwner()
    var config by remember(prefs) { mutableStateOf(FuelTankConfigStore.get(prefs)) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == SharedPreferencesKeys.FUEL_TANK_CAPACITY_OVERRIDE.key || key == SharedPreferencesKeys.FUEL_TANK_VARIANT.key)
                config = FuelTankConfigStore.get(prefs)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        FuelTankConfigStore.requestVariantRefresh(prefs)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    // Only active while the settings/native consumer is composed. Covers late identity
    // without a running WebView; disposal cancels the coroutine automatically.
    LaunchedEffect(prefs, lifecycleOwner) {
        lifecycleOwner?.lifecycle?.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                FuelTankConfigStore.requestVariantRefresh(prefs)
                val known = FuelTankPolicy.isKnownVariant(FuelTankConfigStore.get(prefs).variant)
                delay(if (known) 300_000L else 30_000L)
            }
        }
    }
    return config
}

@Composable
internal fun FuelTankSettingsContent(prefs: SharedPreferences) {
    val config = rememberFuelTankConfig(prefs)
    var editing by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    var saveError by remember { mutableStateOf(false) }
    val capacityText = config.capacityLiters?.let { java.text.DecimalFormat("0.###").format(it) }
    val origin = when (config.source) { "manual" -> "Manual"; "automatic" -> "Automático"; else -> "Padrão (modelo não reconhecido)" }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("$origin · ${capacityText?.let { "$it L" } ?: "capacidade indisponível"}", color = AppColors.TextPrimary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { input = capacityText ?: ""; saveError = false; editing = true }) { Text("Definir manualmente") }
            TextButton(onClick = { saveError = !FuelTankConfigStore.resetAutomatic(prefs); FuelTankConfigStore.requestVariantRefresh(prefs) }) { Text("Restaurar automático") }
        }
        if (saveError && !editing) Text("Não foi possível confirmar o salvamento. Tente novamente.", color = MaterialTheme.colorScheme.error)
    }
    if (editing) AlertDialog(
        onDismissRequest = { editing = false },
        title = { Text("Capacidade do tanque") },
        text = { Column {
            OutlinedTextField(value = input, onValueChange = { input = it; saveError = false }, label = { Text("Litros (ex.: 60 ou 55,5)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Text("HEV2 gasolina MY25/25: 60 L · HEV2 gasolina MY26: 61 L")
            Text("HEV ONE Flex, HEV2 Flex, PHEV19, PHEV34, PHEV35 e GT: 55 L nas versões de referência.")
            Text("Confirme a ficha do seu ano-modelo. A escolha manual tem prioridade.")
            if (saveError) Text("Não foi possível confirmar o salvamento. Tente novamente.", color = MaterialTheme.colorScheme.error)
        } },
        confirmButton = { TextButton(enabled = FuelTankPolicy.parseManualCapacity(input) != null, onClick = { if (FuelTankConfigStore.setManualCapacity(prefs, input)) editing = false else saveError = true }) { Text("Salvar") } },
        dismissButton = { TextButton(onClick = { editing = false }) { Text("Cancelar") } }
    )
}
