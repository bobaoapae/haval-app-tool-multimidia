package br.com.redesurftank.havalshisuku.ui.components

import android.content.SharedPreferences
import android.widget.Toast
import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import br.com.redesurftank.havalshisuku.managers.AndroidAutoClusterController
import br.com.redesurftank.havalshisuku.models.SharedPreferencesKeys
import br.com.redesurftank.havalshisuku.models.TbtOwner
import br.com.redesurftank.havalshisuku.models.ThemeTurnByTurn
import br.com.redesurftank.havalshisuku.projectors.TbtHostCard
import br.com.redesurftank.havalshisuku.projectors.TbtHostCardPolicy
import br.com.redesurftank.havalshisuku.projectors.TbtHostCardPolicy.Position
import br.com.redesurftank.havalshisuku.projectors.TbtHostCardPolicy.Style
import br.com.redesurftank.havalshisuku.projectors.TbtHostCardSettings
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * TODO(owner, 2026-12-04): not shown anywhere for now. The Personalizar button is removed and the
 * card uses fixed defaults (TbtHostCardSettings.read); kept for the future rework.
 *
 * Telas > "Mostrar mapa no cluster durante navegação" > Personalizar (owner, 2026-12-04): the
 * cluster's turn-by-turn card (docs/architecture/tbt-host-card.md). Its on/off is the
 * CLUSTER_SHOW_NAVIGATION switch; position, size and style here apply to Impulse's own card and
 * are set apart from the theme. Themes that declare `<TurnByTurn owner="host"/>` always show it;
 * a theme with its own card keeps it unless "Permitir que o tema use o próprio card" is off
 * (CLUSTER_TBT_HOST_REPLACES_THEME_CARD, stored inverted). The preview is the real card
 * (assets/tbt/hostTbtCard.js, the script the cluster injects) over an illustrative map, so every
 * choice shows as it will look on the cluster.
 */
@Composable
fun TbtCardCustomizeDialog(
    prefs: SharedPreferences,
    themeTurnByTurn: ThemeTurnByTurn?,
    isLegacySport: Boolean,
    enabled: Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val screen = LocalConfiguration.current
    var settings by remember { mutableStateOf(TbtHostCardSettings.read(prefs)) }
    fun reload() { settings = TbtHostCardSettings.read(prefs) }
    // The switch lives in the Telas row; follow it so the controls enable/disable with it.
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == SharedPreferencesKeys.CLUSTER_SHOW_NAVIGATION.key ||
                key == SharedPreferencesKeys.CLUSTER_TBT_HOST_REPLACES_THEME_CARD.key) reload()
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val owner = TbtHostCardPolicy.resolveOwner(themeTurnByTurn, isLegacySport, settings.hostReplacesThemeCard)
    val hostDraws = owner == TbtOwner.HOST
    // The card is configured apart from the theme: editable whatever the active theme does.
    val layoutEnabled = enabled && settings.enabled

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            // The panel is 720 px high and the bar draws over its bottom: keep the dialog near 80%.
            modifier = Modifier
                .widthIn(max = (screen.screenWidthDp * 0.92f).dp)
                .heightIn(max = (screen.screenHeightDp * 0.8f).dp)
                .clip(RoundedCornerShape(16.dp))
                .background(ImpTokens.Container)
                .border(1.dp, ImpTokens.TrackOff, RoundedCornerShape(16.dp))
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Card de navegação no cluster", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text(
                        when (owner) {
                            TbtOwner.HOST -> "Onde o card curva a curva aparece, o tamanho e o estilo. Vale na hora."
                            TbtOwner.THEME -> "O tema ativo usa o próprio card. Estes ajustes valem quando o card do Impulse aparece."
                            TbtOwner.NONE -> "O tema ativo não mostra card de navegação. Estes ajustes valem para os outros temas."
                        },
                        color = ImpTokens.TextSecondary,
                        fontSize = 12.sp
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(ImpTokens.Accent)
                        .clickable { onDismiss() }
                        .padding(horizontal = 22.dp, vertical = 10.dp)
                ) {
                    Text("Concluído", color = ImpTokens.OnAccent, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
            run {
                val placement = TbtHostCardPolicy.placement(settings, themeTurnByTurn)
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    Column(modifier = Modifier.weight(1.35f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        TbtLivePreview(
                            configJson = TbtHostCardPolicy.configJson(settings, themeTurnByTurn),
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(TbtHostCardPolicy.CANVAS_WIDTH / TbtHostCardPolicy.CANVAS_HEIGHT.toFloat())
                                .clip(RoundedCornerShape(8.dp))
                                .border(1.dp, ImpTokens.TrackOff, RoundedCornerShape(8.dp))
                        )
                        Text(
                            "Mapa ilustrativo; o card é o mesmo que aparece no cluster.",
                            color = ImpTokens.TextSecondary,
                            fontSize = 11.sp
                        )
                        if (!settings.enabled) {
                            Text(
                                "Ligue \"${SharedPreferencesKeys.CLUSTER_SHOW_NAVIGATION.description}\" para ajustar o card.",
                                color = ImpTokens.Attention,
                                fontSize = 12.sp
                            )
                        }
                        OutlinedButton(
                            enabled = layoutEnabled && hostDraws,
                            onClick = {
                                if (!TbtHostCard.requestSample()) {
                                    Toast.makeText(context, "O cluster não está mostrando um tema com o card do Impulse.", Toast.LENGTH_SHORT).show()
                                }
                            }
                        ) {
                            Text("Mostrar no cluster por 15 s", color = if (layoutEnabled && hostDraws) Color.White else ImpTokens.TextMuted)
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
            TbtThemeOverrideRow(
                // Stored inverted: on = the theme may keep its own card (the default).
                checked = !settings.hostReplacesThemeCard,
                enabled = enabled && settings.enabled && !isLegacySport
            ) { allow ->
                prefs.edit { putBoolean(SharedPreferencesKeys.CLUSTER_TBT_HOST_REPLACES_THEME_CARD.key, !allow) }
                reload()
            }

            TbtChipsRow(
                title = "Posição",
                labels = listOf("Topo", "Centro", "Base", "Personalizada"),
                selected = Position.entries.indexOf(settings.position),
                enabled = layoutEnabled
            ) { i ->
                val position = Position.entries[i]
                prefs.edit {
                    putString(SharedPreferencesKeys.CLUSTER_TBT_POSITION.key, position.wire)
                    if (position == Position.CUSTOM && !prefs.contains(SharedPreferencesKeys.CLUSTER_TBT_X.key)) {
                        // Start the custom position from where the card is now.
                        putInt(SharedPreferencesKeys.CLUSTER_TBT_X.key, placement.centerX)
                        putInt(SharedPreferencesKeys.CLUSTER_TBT_Y.key, placement.top)
                    }
                }
                reload()
            }

            if (settings.position == Position.CUSTOM) {
                TbtSliderRow(
                    title = "Horizontal",
                    value = settings.customCenterX,
                    range = 0..TbtHostCardPolicy.CANVAS_WIDTH,
                    step = 10,
                    shown = "${placement.centerX} px",
                    enabled = layoutEnabled
                ) {
                    prefs.edit { putInt(SharedPreferencesKeys.CLUSTER_TBT_X.key, it) }
                    reload()
                }
                TbtSliderRow(
                    title = "Vertical",
                    value = settings.customTop,
                    range = 0..TbtHostCardPolicy.CANVAS_HEIGHT,
                    step = 10,
                    shown = "${placement.top} px",
                    enabled = layoutEnabled
                ) {
                    prefs.edit { putInt(SharedPreferencesKeys.CLUSTER_TBT_Y.key, it) }
                    reload()
                }
            }

            TbtSliderRow(
                title = "Tamanho",
                value = settings.scalePercent,
                range = TbtHostCardPolicy.MIN_SCALE..TbtHostCardPolicy.MAX_SCALE,
                step = 5,
                shown = "${placement.scalePercent} %",
                enabled = layoutEnabled
            ) {
                prefs.edit { putInt(SharedPreferencesKeys.CLUSTER_TBT_SCALE.key, it) }
                reload()
            }

            val styles = listOf(Style.GLASS, Style.SOLID, Style.THEME, Style.GLASS_BLUR)
            TbtChipsRow(
                title = "Estilo",
                labels = listOf("Vidro escuro", "Sólido", "Do tema", "Desfoque (experimental)"),
                selected = styles.indexOf(settings.style),
                enabled = layoutEnabled
            ) { i ->
                prefs.edit { putString(SharedPreferencesKeys.CLUSTER_TBT_STYLE.key, styles[i].wire) }
                reload()
            }
            Text(
                when (settings.style) {
                    Style.GLASS -> "Fundo escuro translúcido, com borda fina e brilho no topo. Leve para o cluster."
                    Style.SOLID -> "Fundo escuro opaco."
                    Style.THEME -> "O visual que o tema define para o card."
                    Style.GLASS_BLUR -> "Desfoca só os gráficos do tema atrás do card; sobre o mapa do Android Auto/CarPlay fica igual ao vidro. Custa processamento a cada quadro."
                },
                color = if (settings.style == Style.GLASS_BLUR) ImpTokens.Attention else ImpTokens.TextSecondary,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 4.dp)
            )

            if (settings.style == Style.GLASS || settings.style == Style.GLASS_BLUR) {
                TbtSliderRow(
                    title = "Opacidade do fundo",
                    value = settings.opacityPercent,
                    range = TbtHostCardPolicy.MIN_OPACITY..TbtHostCardPolicy.MAX_OPACITY,
                    step = 1,
                    shown = "${settings.opacityPercent.coerceIn(TbtHostCardPolicy.MIN_OPACITY, TbtHostCardPolicy.MAX_OPACITY)} %",
                    enabled = layoutEnabled
                ) {
                    prefs.edit { putInt(SharedPreferencesKeys.CLUSTER_TBT_OPACITY.key, it) }
                    reload()
                }
            }

                    }
                }
            }
        }
    }
}

/** "Permitir que o tema use o próprio card": on, a theme with its own card keeps it. */
@Composable
private fun TbtThemeOverrideRow(checked: Boolean, enabled: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "Permitir que o tema use o próprio card",
                color = if (enabled) Color.White else ImpTokens.TextMuted,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                if (checked) "Temas com card próprio mostram o deles." else "O card do Impulse aparece em todos os temas.",
                color = ImpTokens.TextSecondary,
                fontSize = 12.sp
            )
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = ImpTokens.Accent,
                uncheckedThumbColor = ImpTokens.ThumbOff,
                uncheckedTrackColor = ImpTokens.TrackOff,
                uncheckedBorderColor = Color.Transparent
            )
        )
    }
}

/** The sample maneuver the cluster's "Mostrar no cluster" uses (hostTbtCard.js SAMPLE_DIRECTIONS). */
private const val PREVIEW_DIRECTIONS =
    "{\"v\":1,\"active\":true,\"street\":\"Rua de exemplo\",\"distance\":\"300 m\",\"distance_m\":300," +
        "\"turn\":\"TURN_RIGHT\",\"remaining_s\":1080,\"remaining_m\":12400," +
        "\"lanes\":[[{\"s\":1,\"h\":false}],[{\"s\":1,\"h\":true},{\"s\":5,\"h\":true}],[{\"s\":5,\"h\":false}]]}"

/**
 * An illustrative map at the cluster's 1920x720, drawn in SVG (no map tiles): blocks, streets, a
 * park, water and the route turning right where the sample maneuver says. The theme's sides are
 * darker, as around the projection on the car.
 */
private val PREVIEW_HTML = """
<!doctype html><html><head><meta name="viewport" content="width=1920">
<style>html,body{margin:0;width:1920px;height:720px;overflow:hidden;background:#0b0f16}</style></head>
<body><svg style="position:absolute;left:0;top:0" width="1920" height="720" viewBox="0 0 1920 720" xmlns="http://www.w3.org/2000/svg">
<rect width="1920" height="720" fill="#1e2a38"/>
<g fill="#26344a">
<rect x="0" y="0" width="300" height="200"/><rect x="340" y="0" width="420" height="200"/>
<rect x="800" y="0" width="300" height="200"/><rect x="1140" y="0" width="380" height="200"/>
<rect x="1560" y="0" width="360" height="200"/><rect x="0" y="240" width="300" height="230"/>
<rect x="340" y="240" width="420" height="230"/><rect x="1140" y="240" width="380" height="230"/>
<rect x="1560" y="240" width="360" height="230"/><rect x="0" y="510" width="300" height="210"/>
<rect x="340" y="510" width="420" height="210"/><rect x="1140" y="510" width="380" height="210"/>
<rect x="1560" y="510" width="360" height="210"/>
</g>
<rect x="800" y="240" width="300" height="230" fill="#24423a"/>
<rect x="800" y="510" width="300" height="210" fill="#26344a"/>
<path d="M1560 0 C1640 120 1700 160 1920 170 L1920 0 Z" fill="#1d3b5a"/>
<g stroke="#3d4c61" stroke-width="22" fill="none">
<line x1="320" y1="0" x2="320" y2="720"/><line x1="780" y1="0" x2="780" y2="720"/>
<line x1="1540" y1="0" x2="1540" y2="720"/><line x1="0" y1="220" x2="1920" y2="220"/>
<line x1="0" y1="490" x2="1920" y2="490"/>
</g>
<line x1="1120" y1="0" x2="1120" y2="720" stroke="#55677f" stroke-width="34"/>
<path d="M1120 720 L1120 490 L1540 490" stroke="#4a9eff" stroke-width="20" fill="none" stroke-linejoin="round"/>
<circle cx="1120" cy="640" r="20" fill="#ffffff"/><circle cx="1120" cy="640" r="12" fill="#4a9eff"/>
<rect width="560" height="720" fill="#0b0f16" opacity="0.82"/>
<rect x="1360" width="560" height="720" fill="#0b0f16" opacity="0.82"/>
</svg></body></html>
""".trimIndent()

/**
 * The real host card in a small WebView, configured from [configJson] as the user picks. The
 * script goes in once, when the page has loaded; each change is one configure() call. The WebView
 * only exists while the dialog is open and is destroyed with it.
 */
@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
private fun TbtLivePreview(configJson: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val script = remember {
        runCatching { context.assets.open("tbt/hostTbtCard.js").bufferedReader().use { it.readText() } }.getOrNull()
    }
    var loaded by remember { mutableStateOf(false) }
    var injected by remember { mutableStateOf(false) }
    val webView = remember {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.setSupportZoom(false)
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            setBackgroundColor(android.graphics.Color.rgb(11, 15, 22))
            setOnTouchListener { _, _ -> true } // a picture, not a page
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    loaded = true
                }
            }
            loadDataWithBaseURL(null, PREVIEW_HTML, "text/html", "utf-8", null)
        }
    }
    DisposableEffect(webView) {
        onDispose {
            webView.stopLoading()
            webView.destroy()
        }
    }
    LaunchedEffect(loaded) {
        if (!loaded || script == null || injected) return@LaunchedEffect
        webView.evaluateJavascript(
            script + "\n;(function(){var t=window.__impulseTbt;if(!t)return;t.update(" +
                JSONObject.quote(PREVIEW_DIRECTIONS) + ");})();",
            null
        )
        injected = true
    }
    LaunchedEffect(injected, configJson) {
        if (!injected) return@LaunchedEffect
        webView.evaluateJavascript("window.__impulseTbt&&window.__impulseTbt.configure($configJson);", null)
    }
    AndroidView(factory = { webView }, modifier = modifier)
}

@Composable
private fun TbtChipsRow(title: String, labels: List<String>, selected: Int, enabled: Boolean, onSelect: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        Text(title, color = if (enabled) Color.White else ImpTokens.TextMuted, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
        ) {
            labels.forEachIndexed { i, label ->
                val on = i == selected
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (on && enabled) ImpTokens.Accent.copy(alpha = 0.25f) else Color.Transparent)
                        .border(1.dp, if (on && enabled) ImpTokens.Accent else ImpTokens.TrackOff, RoundedCornerShape(16.dp))
                        .clickable(enabled = enabled) { onSelect(i) }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(
                        label,
                        color = if (!enabled) ImpTokens.TextMuted else if (on) Color.White else ImpTokens.TextSecondary,
                        fontSize = 14.sp,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }
    }
}

@Composable
private fun TbtSliderRow(
    title: String,
    value: Int,
    range: IntRange,
    step: Int,
    shown: String,
    enabled: Boolean,
    onChange: (Int) -> Unit
) {
    var v by remember(value) { mutableFloatStateOf(value.coerceIn(range.first, range.last).toFloat()) }
    val snap = { f: Float -> ((f / step).roundToInt() * step).coerceIn(range.first, range.last) }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(
            title,
            color = if (enabled) Color.White else ImpTokens.TextMuted,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.width(170.dp)
        )
        Slider(
            value = v,
            onValueChange = { v = snap(it).toFloat() },
            onValueChangeFinished = { onChange(snap(v)) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = ImpTokens.Accent,
                inactiveTrackColor = ImpTokens.TrackOff
            ),
            modifier = Modifier.weight(1f)
        )
        Text(shown, color = ImpTokens.TextSecondary, fontSize = 14.sp, modifier = Modifier.width(80.dp).padding(start = 8.dp))
    }
}
