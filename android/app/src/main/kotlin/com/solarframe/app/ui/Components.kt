package com.solarframe.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.solarframe.app.ui.theme.Palette
import kotlinx.coroutines.delay
import java.util.Locale

/** Springy press feedback: the element shrinks a little while a finger is on it. */
fun Modifier.bounceClick(enabled: Boolean = true, onClick: () -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val s by animateFloatAsState(
        if (pressed && enabled) 0.96f else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium), label = "press",
    )
    this.scale(s).clickable(interactionSource = source, indication = null, enabled = enabled) {
        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
        onClick()
    }
}

/** Fades and slides its content in, a little later for each [index], so a screen builds up instead of popping in. */
@Composable
fun Stagger(index: Int, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(index * 55L); shown = true }
    AnimatedVisibility(
        visible = shown, modifier = modifier,
        enter = fadeIn(tween(380)) + slideInVertically(tween(460, easing = FastOutSlowInEasing)) { it / 7 },
    ) { content() }
}

@Composable
fun SoftCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth().bolts(),
        shape = PlateShape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.90f),
        border = BorderStroke(1.5.dp, Brush.linearGradient(listOf(SteelLight.copy(alpha = 0.55f), SteelDark.copy(alpha = 0.6f), SteelMid.copy(alpha = 0.45f)))),
        tonalElevation = 0.dp,
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
fun GradientCard(brush: Brush, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Box(modifier.fillMaxWidth().clip(PlateShape).background(brush).bolts()) {
        Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
fun ScreenTitle(title: String, subtitle: String) = ScreenBanner(title, subtitle)

@Composable
fun CardTitle(text: String, hint: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun PrimaryButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null,
    enabled: Boolean = true, loading: Boolean = false,
) {
    val alpha by animateFloatAsState(if (enabled) 1f else 0.45f, tween(200), label = "enabled")
    Box(
        modifier.fillMaxWidth().height(54.dp).clip(CutCornerShape(topStart = 16.dp, bottomEnd = 16.dp))
            .background(Palette.sunGradient, alpha = alpha)
            .bounceClick(enabled = enabled && !loading, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (enabled && !loading) {
            val sweep by androidx.compose.animation.core.rememberInfiniteTransition(label = "shine").animateFloat(
                -0.4f, 1.4f, androidx.compose.animation.core.infiniteRepeatable(tween(3200, delayMillis = 1400, easing = FastOutSlowInEasing)), label = "shine",
            )
            androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
                val x = size.width * sweep
                drawRect(
                    Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.28f), Color.Transparent), x - size.width * 0.18f, x + size.width * 0.18f),
                )
            }
        }
        Crossfade(targetState = loading, animationSpec = tween(220), label = "btn") { busy ->
            if (busy) CircularProgressIndicator(Modifier.size(24.dp), color = Palette.Ink, strokeWidth = 2.6.dp)
            else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (icon != null) Icon(icon, null, tint = Palette.Ink, modifier = Modifier.size(20.dp))
                Text(text, style = MaterialTheme.typography.labelLarge, color = Palette.Ink)
            }
        }
    }
}

@Composable
fun SoftButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true) {
    Row(
        modifier.clip(PlateSmall).background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(1.dp, SteelMid.copy(alpha = 0.35f), PlateSmall).bounceClick(enabled = enabled, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null) Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}

/** A number field that lets you type freely ("1." and "-" are fine) and reports a value whenever the text is a number. */
@Composable
fun NumberField(
    label: String, value: Double, onValue: (Double) -> Unit, modifier: Modifier = Modifier,
    suffix: String? = null, decimals: Int = 2, enabled: Boolean = true,
) {
    var text by remember { mutableStateOf(formatNumber(value, decimals)) }
    // follow outside changes (a preset, "estimate", new project); typing "1." keeps its text because it already means 1.0
    LaunchedEffect(value) { if (text.replace(',', '.').toDoubleOrNull() != value) text = formatNumber(value, decimals) }
    OutlinedTextField(
        value = text, enabled = enabled,
        onValueChange = { t ->
            text = t
            t.replace(',', '.').toDoubleOrNull()?.let { onValue(it) }
        },
        label = { Text(label) }, singleLine = true,
        suffix = if (suffix != null) ({ Text(suffix, color = MaterialTheme.colorScheme.onSurfaceVariant) }) else null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        shape = RoundedCornerShape(16.dp), colors = fieldColors(),
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
fun TextInput(label: String, value: String, onValue: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value, onValueChange = onValue, label = { Text(label) }, singleLine = true,
        shape = RoundedCornerShape(16.dp), colors = fieldColors(), modifier = modifier.fillMaxWidth(),
    )
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
    focusedLabelColor = MaterialTheme.colorScheme.primary,
    cursorColor = MaterialTheme.colorScheme.primary,
)

fun formatNumber(v: Double, decimals: Int): String {
    if (v == Math.rint(v) && Math.abs(v) < 1e9) return v.toLong().toString()
    return String.format(Locale.US, "%.${decimals}f", v).trimEnd('0').trimEnd('.')
}

/** Two or three exclusive choices as a pill row; the highlight slides between them. */
@Composable
fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clip(PlateSmall).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            val bg by animateColorAsState(if (on) MaterialTheme.colorScheme.primary else Color.Transparent, tween(240), label = "seg-bg")
            val fg by animateColorAsState(if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant, tween(240), label = "seg-fg")
            Box(
                Modifier.weight(1f).clip(CutCornerShape(topStart = 8.dp, bottomEnd = 8.dp)).background(bg).bounceClick { onSelect(i) }.padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) { Text(label, style = MaterialTheme.typography.labelLarge, color = fg) }
        }
    }
}

/** Horizontally scrolling choice chips (used for module presets). */
@Composable
fun ChipRow(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            val bg by animateColorAsState(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh, tween(240), label = "chip-bg")
            val fg by animateColorAsState(if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface, tween(240), label = "chip-fg")
            Text(
                label, style = MaterialTheme.typography.labelMedium, color = fg,
                modifier = Modifier.clip(CutCornerShape(topStart = 9.dp, bottomEnd = 9.dp)).background(bg).bounceClick { onSelect(i) }.padding(horizontal = 14.dp, vertical = 9.dp),
            )
        }
    }
}

/** A number that counts up to its value, so results feel alive. */
@Composable
fun AnimatedNumber(value: Double, decimals: Int = 0, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurface,
                   style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.headlineSmall) {
    val v by animateFloatAsState(value.toFloat(), tween(1000, easing = FastOutSlowInEasing), label = "count")
    Text(String.format(Locale.US, "%.${decimals}f", v.toDouble()), style = style, color = color, modifier = modifier)
}

@Composable
fun StatTile(label: String, value: Double, unit: String, decimals: Int, accent: Color, modifier: Modifier = Modifier) {
    Column(
        modifier.clip(PlateSmall).background(MaterialTheme.colorScheme.surfaceContainerHigh).border(1.dp, SteelMid.copy(alpha = 0.3f), PlateSmall).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            AnimatedNumber(value, decimals, color = accent, style = MaterialTheme.typography.headlineSmall)
            Text(unit, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 3.dp))
        }
    }
}

fun utilColor(u: Double): Color = when {
    u <= 0.7 -> Palette.Good
    u <= 0.9 -> Palette.Warn
    u <= 1.0 -> Palette.SunDeep
    else -> Palette.Bad
}

/** A utilisation bar that grows to its value and turns amber then red as it nears or passes 1.0. */
@Composable
fun UtilBar(label: String, value: Double, modifier: Modifier = Modifier, detail: String? = null) {
    var go by remember { mutableStateOf(false) }
    LaunchedEffect(value) { go = false; delay(120); go = true }
    val f by animateFloatAsState(if (go) value.coerceIn(0.0, 1.2).toFloat() / 1.2f else 0f, tween(900, easing = FastOutSlowInEasing), label = "bar")
    val color by animateColorAsState(utilColor(value), tween(400), label = "bar-color")
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(detail ?: String.format(Locale.US, "%.0f%%", value * 100), style = MaterialTheme.typography.labelLarge, color = color)
        }
        Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
            Box(Modifier.fillMaxWidth(f.coerceAtLeast(0.001f)).height(10.dp).clip(CircleShape).background(color))
            // the 100% mark
            Box(Modifier.fillMaxWidth(1f / 1.2f).height(10.dp), contentAlignment = Alignment.CenterEnd) {
                Box(Modifier.width(2.dp).height(10.dp).background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)))
            }
        }
    }
}

enum class Kind { Info, Good, Warn, Bad }

@Composable
fun Banner(text: String, kind: Kind = Kind.Info, modifier: Modifier = Modifier) {
    val (color, icon) = when (kind) {
        Kind.Info -> Palette.Sky to Icons.Rounded.Info
        Kind.Good -> Palette.Good to Icons.Rounded.CheckCircle
        Kind.Warn -> Palette.Warn to Icons.Rounded.Warning
        Kind.Bad -> Palette.Bad to Icons.Rounded.Error
    }
    Row(
        modifier.fillMaxWidth().clip(PlateSmall).background(color.copy(alpha = 0.14f)).border(1.dp, color.copy(alpha = 0.45f), PlateSmall).padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top,
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(22.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
fun KeyValue(key: String, value: String, valueColor: Color = MaterialTheme.colorScheme.onSurface) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
        Text(key, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.45f))
        Text(value, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = valueColor,
            modifier = Modifier.weight(0.55f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}

@Composable
fun Gap(h: Int = 12) = Spacer(Modifier.height(h.dp))
