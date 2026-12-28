package br.com.redesurftank.havalshisuku.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import br.com.redesurftank.havalshisuku.R
import br.com.redesurftank.havalshisuku.models.BottomBarState.BarSize
import br.com.redesurftank.havalshisuku.models.BottomBarState.BarVersion
import br.com.redesurftank.havalshisuku.models.BottomBarState.SwipeUpAction
import br.com.redesurftank.havalshisuku.utils.BottomBarGeometry

/*
 * Configurações > barra inferior (owner, 2026-12-03/04): the row always shows a picture of the
 * bar ([BottomBarPreview]); while the bar is on, a "Configurar" button sits between the title and
 * the switch ([BottomBarConfigureButton]). The options live in [BottomBarConfigDialog], each with a
 * picture (animated for the behaviours) of what it does. The bars are real: res/drawable-nodpi/bar_preview_*.webp are the actual
 * BottomBarContent cropped to the bar (androidTest BottomBarConfigRenderTest.renderRealBarsForPreviews
 * regenerates them). Every change applies at once (prefs + BottomBarState), so the dialog has no
 * Salvar/Cancelar, only "Concluído".
 */

private val ScreenTop = Color(0xFF2B3954)
private val ScreenBottom = Color(0xFF1B2130)

private fun barPicture(version: BarVersion, size: String): Int = when {
    version == BarVersion.OLD -> R.drawable.bar_preview_classic
    size == BarSize.LARGE.key -> R.drawable.bar_preview_modern_large
    else -> R.drawable.bar_preview_modern
}

/** The bar as it is set now, at the bottom of a strip of screen; dimmed while the bar is off. */
@Composable
fun BottomBarPreview(version: String, size: String, enabled: Boolean) {
    Box(modifier = Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.45f)) {
        BarOnScreen(BarVersion.fromKey(version), size, screenDp = 18)
    }
}

/** The row's "Configurar" button, between its title and its switch. */
@Composable
fun BottomBarConfigureButton(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(24.dp))
            .background(ImpTokens.Accent)
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(Icons.Default.Tune, contentDescription = null, tint = ImpTokens.OnAccent, modifier = Modifier.size(20.dp))
        Text("Configurar", color = ImpTokens.OnAccent, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

/**
 * The bar's options, each with a picture. Left: which bar and its size. Right: behaviour and the
 * swipe up. Picking "Escolher app" calls [onSwipeUpChange]; the caller opens its app picker.
 */
@Composable
fun BottomBarConfigDialog(
    version: String,
    size: String,
    autoHide: Boolean,
    hideNavPane: Boolean,
    swipeUpAction: String,
    swipeUpPackage: String,
    onVersionChange: (String) -> Unit,
    onSizeChange: (String) -> Unit,
    onAutoHideChange: (Boolean) -> Unit,
    onHideNavPaneChange: (Boolean) -> Unit,
    onSwipeUpChange: (SwipeUpAction) -> Unit,
    onDismiss: () -> Unit
) {
    val config = LocalConfiguration.current
    val barVersion = BarVersion.fromKey(version)
    val swipeUp = SwipeUpAction.effective(swipeUpAction, swipeUpPackage)
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            // The panel is 720 px high and the bar draws over its bottom: keep the dialog near 80%.
            modifier = Modifier
                .widthIn(max = (config.screenWidthDp * 0.9f).dp)
                .heightIn(max = (config.screenHeightDp * 0.8f).dp)
                .clip(RoundedCornerShape(16.dp))
                .background(ImpTokens.Container)
                .border(1.dp, ImpTokens.TrackOff, RoundedCornerShape(16.dp))
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Barra inferior", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text("Toque numa opção: ela vale na hora.", color = ImpTokens.TextSecondary, fontSize = 12.sp)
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
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // ── Left: which bar ──
                Column(modifier = Modifier.weight(1.1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionTitle("Estilo da barra")
                    // Moderna first: it is the default (owner, 2026-12-04).
                    listOf(BarVersion.NEW, BarVersion.OLD).forEach { option ->
                        StyleCard(
                            selected = option == barVersion,
                            title = versionLabel(option),
                            detail = option.description,
                            onClick = { onVersionChange(option.key) }
                        ) { BarOnScreen(option, if (option == BarVersion.NEW) size else BarSize.NORMAL.key, screenDp = 14) }
                    }
                    SectionTitle(if (barVersion == BarVersion.NEW) "Tamanho" else "Tamanho (só na barra Moderna)")
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        BarSize.entries.forEach { option ->
                            SizeCard(
                                option = option,
                                selected = option.key == size,
                                enabled = barVersion == BarVersion.NEW,
                                onClick = { onSizeChange(option.key) }
                            )
                        }
                    }
                }
                // ── Right: how it behaves ──
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionTitle("Comportamento")
                    ToggleCard(
                        checked = autoHide,
                        title = "Auto-ocultar barra",
                        detail = "Some após 30 s sem uso; toque embaixo para voltar.",
                        onCheckedChange = onAutoHideChange
                    ) { AutoHidePreview(barVersion, size, autoHide) }
                    ToggleCard(
                        checked = hideNavPane,
                        title = "Ocultar painel lateral",
                        detail = "Deslize da borda esquerda para trazê-lo de volta.",
                        warning = "Leva junto o botão home do carro.",
                        onCheckedChange = onHideNavPaneChange
                    ) { NavPanePreview(barVersion, size, hideNavPane) }
                    SectionTitle("Ao deslizar a barra para cima")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(ImpTokens.Ground)
                            .border(1.dp, ImpTokens.TrackOff, RoundedCornerShape(12.dp))
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(Modifier.width(130.dp)) {
                            SwipeUpPreview(barVersion, size)
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                if (swipeUp == SwipeUpAction.CUSTOM_APP) "Abre o app escolhido" else "Abre: ${swipeUp.label}",
                                color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold
                            )
                            ServiceChoiceButtons(
                                selected = swipeUp,
                                customPackage = swipeUpPackage,
                                onSelect = onSwipeUpChange
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text.uppercase(), color = ImpTokens.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
}

private fun cardBorder(selected: Boolean) = if (selected) ImpTokens.Accent else ImpTokens.TrackOff

/** A bar style: its real bar on top, name and description below. */
@Composable
private fun StyleCard(
    selected: Boolean,
    title: String,
    detail: String,
    onClick: () -> Unit,
    preview: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) ImpTokens.Accent.copy(alpha = 0.12f) else ImpTokens.Ground)
            .border(if (selected) 2.dp else 1.dp, cardBorder(selected), shape)
            .clickable { onClick() }
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        preview()
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(detail, color = ImpTokens.TextSecondary, fontSize = 11.sp, lineHeight = 14.sp, modifier = Modifier.weight(1f))
            if (selected) Icon(Icons.Default.CheckCircle, null, tint = ImpTokens.Accent, modifier = Modifier.size(22.dp))
        }
    }
}

/**
 * A size: the left half of the Moderna bar, zoomed to the same scale on both cards, so the
 * heights compare at a glance. The height comes from [BottomBarGeometry], the bar's own source.
 */
@Composable
private fun RowScope.SizeCard(option: BarSize, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    val on = selected && enabled
    val heightPx = BottomBarGeometry.heightDp(BarVersion.NEW.key, option.key)
    val tallest = BarSize.entries.maxOf { BottomBarGeometry.heightDp(BarVersion.NEW.key, it.key) }
    Column(
        modifier = Modifier
            .weight(1f)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(shape)
            .background(if (on) ImpTokens.Accent.copy(alpha = 0.12f) else ImpTokens.Ground)
            .border(if (on) 2.dp else 1.dp, cardBorder(on), shape)
            .clickable(enabled = enabled) { onClick() }
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Window onto the bar's left half (960 of 1920 px), as tall as the tallest bar.
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(960f / (tallest + 14))
                .clip(RoundedCornerShape(6.dp))
                .background(Brush.verticalGradient(listOf(ScreenTop, ScreenBottom)))
        ) {
            val imageWidth = maxWidth * 2
            Image(
                painter = painterResource(barPicture(BarVersion.NEW, option.key)),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .wrapContentWidth(Alignment.Start, unbounded = true)
                    .width(imageWidth)
                    .height(imageWidth * (heightPx / 1920f))
            )
            Text(
                "$heightPx px",
                color = Color.White,
                fontSize = 10.sp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 5.dp, vertical = 1.dp)
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(option.label, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (on) Icon(Icons.Default.CheckCircle, null, tint = ImpTokens.Accent, modifier = Modifier.size(20.dp))
        }
        Text(option.description, color = ImpTokens.TextSecondary, fontSize = 11.sp, lineHeight = 14.sp)
    }
}

@Composable
private fun ToggleCard(
    checked: Boolean,
    title: String,
    detail: String,
    onCheckedChange: (Boolean) -> Unit,
    warning: String? = null,
    preview: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(ImpTokens.Ground)
            .border(1.dp, cardBorder(checked), shape)
            .clickable { onCheckedChange(!checked) }
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(modifier = Modifier.width(130.dp)) { preview() }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, color = ImpTokens.TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (warning != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Default.Warning, null, tint = ImpTokens.Attention, modifier = Modifier.size(12.dp))
                    Text(warning, color = ImpTokens.Attention, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Switch(
            checked = checked,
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

/** The real bar at full width with a strip of "screen" above it, so it reads as the bottom edge. */
@Composable
private fun BarOnScreen(version: BarVersion, size: String, screenDp: Int) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(Brush.verticalGradient(listOf(ScreenTop, ScreenBottom)))
    ) {
        Spacer(Modifier.height(screenDp.dp))
        Image(
            painter = painterResource(barPicture(version, size)),
            contentDescription = null,
            contentScale = ContentScale.FillWidth,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

private enum class NavPane { NONE, SHOWN, HIDDEN }

/**
 * The whole main screen (1920x720) drawn small, with the real bar at the bottom. [navPane] draws the
 * OEM left pane (128 px): solid when shown, an amber outline when hidden.
 */
@Composable
private fun MiniScreen(
    version: BarVersion,
    size: String,
    barAlpha: Float = 1f,
    navPane: NavPane = NavPane.NONE,
    /** 0 = bar in place, 1 = slid fully below the screen. */
    barDrop: Float = 0f,
    /** 0 = pane in place, 1 = slid fully off the left edge. */
    paneSlide: Float = 0f,
    overlay: @Composable BoxScope.() -> Unit = {}
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1920f / 720f)
            .clip(RoundedCornerShape(6.dp))
            .background(Brush.verticalGradient(listOf(ScreenTop, ScreenBottom)))
            .border(1.dp, Color(0xFF2E3647), RoundedCornerShape(6.dp))
    ) {
        Image(
            painter = painterResource(barPicture(version, size)),
            contentDescription = null,
            contentScale = ContentScale.FillWidth,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .graphicsLayer {
                    alpha = barAlpha
                    translationY = this.size.height * barDrop
                }
        )
        if (navPane != NavPane.NONE) {
            val hidden = navPane == NavPane.HIDDEN
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(128f / 1920f * 2.5f) // drawn wider than scale, so it shows
                    .graphicsLayer { translationX = -this.size.width * paneSlide }
                    .background(if (hidden) Color.Transparent else Color(0xFF0E1118))
                    .border(1.dp, if (hidden) ImpTokens.Attention else Color.Transparent)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.SpaceEvenly,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    repeat(4) {
                        Box(
                            Modifier.size(4.dp).clip(CircleShape)
                                .background(if (hidden) ImpTokens.Attention.copy(alpha = 0.6f) else ImpTokens.TextSecondary)
                        )
                    }
                }
            }
        }
        overlay()
    }
}

/*
 * Behaviour previews (owner, 2026-12-04: animated). Each loops a few seconds with one
 * graphicsLayer translation, only while the dialog is open; an option that is off stands still.
 */

private const val LOOP_MS = 3600

@Composable
private fun AutoHidePreview(version: BarVersion, size: String, on: Boolean) {
    if (!on) {
        MiniScreen(version, size)
        return
    }
    val t = rememberInfiniteTransition(label = "autoHide")
    // In place, slides away, stays away, comes back on the "tap".
    val drop by t.animateFloat(
        0f, 0f,
        infiniteRepeatable(keyframes {
            durationMillis = LOOP_MS
            0f at 0; 0f at 1200; 1f at 1600; 1f at 2800; 0f at 3200; 0f at LOOP_MS
        }),
        label = "drop"
    )
    val tap by t.animateFloat(
        0f, 0f,
        infiniteRepeatable(keyframes {
            durationMillis = LOOP_MS
            0f at 0; 0f at 2500; 1f at 2700; 0f at 3000; 0f at LOOP_MS
        }),
        label = "tap"
    )
    MiniScreen(version, size, barDrop = drop) {
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 6.dp)
                .alpha(if (drop > 0.5f) 1f else 0.6f)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.Black.copy(alpha = 0.55f))
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Timer, null, tint = Color.White, modifier = Modifier.size(12.dp))
            Text(" 30 s", color = Color.White, fontSize = 10.sp)
        }
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 3.dp)
                .size(14.dp)
                .alpha(tap)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.7f))
        )
    }
}

@Composable
private fun NavPanePreview(version: BarVersion, size: String, hidden: Boolean) {
    if (!hidden) {
        MiniScreen(version, size, navPane = NavPane.SHOWN)
        return
    }
    val t = rememberInfiniteTransition(label = "navPane")
    // Hidden; a swipe from the left edge brings it in; it leaves again.
    val slide by t.animateFloat(
        1f, 1f,
        infiniteRepeatable(keyframes {
            durationMillis = LOOP_MS
            1f at 0; 1f at 900; 0f at 1300; 0f at 2700; 1f at 3100; 1f at LOOP_MS
        }),
        label = "slide"
    )
    val finger by t.animateFloat(
        0f, 0f,
        infiniteRepeatable(keyframes {
            durationMillis = LOOP_MS
            0f at 0; 0f at 600; 1f at 1300; 0f at 1400; 0f at LOOP_MS
        }),
        label = "finger"
    )
    MiniScreen(version, size, navPane = NavPane.SHOWN, paneSlide = slide) {
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .graphicsLayer { translationX = 40.dp.toPx() * finger }
                .padding(start = 2.dp)
                .size(12.dp)
                .alpha(if (finger > 0f) 1f else 0f)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.7f))
        )
    }
}

@Composable
private fun SwipeUpPreview(version: BarVersion, size: String) {
    val t = rememberInfiniteTransition(label = "swipeUp")
    val lift by t.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart),
        label = "lift"
    )
    MiniScreen(version, size) {
        Icon(
            Icons.Default.KeyboardArrowUp,
            null,
            tint = ImpTokens.Accent,
            modifier = Modifier
                .align(Alignment.Center)
                .size(30.dp)
                .graphicsLayer {
                    translationY = 14.dp.toPx() * (1f - lift) - 7.dp.toPx()
                    alpha = if (lift < 0.8f) 1f else (1f - lift) * 5f
                }
        )
    }
}

private fun versionLabel(version: BarVersion): String =
    if (version == BarVersion.NEW) "Moderna" else "Clássica"
