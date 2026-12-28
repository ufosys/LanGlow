package com.langlow.app

import android.os.SystemClock
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.*

@Composable
fun ControlPage(model: GlowModel) {
    val light = model.light
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        PowerRing(model)
        Panel(compact = light.color) {
            Switcher(listOf("White", "Color"), if (light.color) 1 else 0) {
                model.adjust(light.copy(color = it == 1))
            }
            if (light.color) ColorPicker(model)
            Level("Brightness", light.brightness, "${light.brightness}%", 1, light.tint()) {
                model.adjust(model.light.copy(brightness = it), true)
            }
            if (!light.color) {
                Level("Temperature", light.temp, "${2700 + light.temp * 38} K", 0, light.tint(), true) {
                    model.adjust(model.light.copy(temp = it), true)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun Level(title: String, value: Int, display: String, min: Int, tint: Color,
                  temperature: Boolean = false, change: (Int) -> Unit) {
    val c = MaterialTheme.colorScheme
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(display, color = c.primary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        Box(contentAlignment = Alignment.Center) {
            if (temperature) Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape)
                .background(Brush.horizontalGradient(listOf(Color(0xFFFFAC52), Color(0xFFFFECD3), Color(0xFF9ACFFF)))))
            Slider(value.toFloat(), { change(it.roundToInt()) },
                Modifier.semantics { contentDescription = title }, valueRange = min.toFloat()..100f,
                colors = SliderDefaults.colors(
                    thumbColor = if (temperature) c.primary else tint,
                    activeTrackColor = if (temperature) Color.Transparent else tint,
                    inactiveTrackColor = if (temperature) Color.Transparent else c.surfaceVariant
                ))
        }
        if (temperature) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Warm · 2700K", color = c.onSurfaceVariant, fontSize = 11.sp)
            Text("Cool · 6500K", color = c.onSurfaceVariant, fontSize = 11.sp)
        }
    }
}

@Composable
private fun ColorPicker(model: GlowModel) {
    val light = model.light
    val spectrum = remember { (0..6).map { Color.hsv(60f * it, 1f, 1f) } }
    val angles = listOf(0, 30, 56, 145, 185, 222, 273, 320)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly) {
        val diameter = if (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 780) 146.dp else 172.dp
        Canvas(Modifier.size(diameter).padding(8.dp).semantics { contentDescription = "Hue and saturation wheel" }
            .pointerInput(model) {
                fun update(point: Offset) {
                    val x = point.x - size.width / 2f
                    val y = point.y - size.height / 2f
                    val angle = (atan2(y, x) * 180 / PI).roundToInt().mod(360)
                    val sat = (hypot(x, y) * 200 / size.width).roundToInt().coerceIn(0, 100)
                    model.adjust(model.light.copy(hue = angle, saturation = sat), true)
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    update(down.position)
                    while (true) {
                        val point = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!point.pressed) break
                        point.consume()
                        update(point.position)
                    }
                }
            }) {
            drawCircle(Brush.sweepGradient(spectrum))
            drawCircle(Brush.radialGradient(listOf(Color.White, Color.Transparent), radius = size.width / 2))
            val angle = light.hue * PI / 180
            val radius = size.width * light.saturation / 200
            val position = center + Offset(cos(angle).toFloat(), sin(angle).toFloat()) * radius
            drawCircle(Color.Black.copy(.5f), 11.dp.toPx(), position)
            drawCircle(light.tint(), 9.dp.toPx(), position)
            drawCircle(Color.White, 9.dp.toPx(), position, style = Stroke(3.dp.toPx()))
        }
        Column(Modifier.weight(1f).widthIn(max = 120.dp)) {
            angles.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth()) {
                    for (angle in pair) {
                        Box(Modifier.weight(1f).height(diameter / 4)
                            .semantics { contentDescription = "Hue $angle degrees" }
                            .clickable { model.adjust(light.copy(hue = angle, saturation = 100)) },
                            contentAlignment = Alignment.Center) {
                            val selected = light.hue == angle && light.saturation == 100
                            val outline = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent
                            Box(Modifier.size(32.dp).border(1.5.dp, outline, CircleShape).padding(4.dp)
                                .background(Color.hsv(angle.toFloat(), 1f, 1f), CircleShape))
                        }
                    }
                }
            }
        }
    }
    Level("Saturation", light.saturation, "${light.saturation}%", 0, light.tint()) {
        model.adjust(model.light.copy(saturation = it), true)
    }
}

@Composable
fun TimerPage(model: GlowModel) {
    var open by remember { mutableStateOf(false) }
    var custom by remember { mutableStateOf("") }
    val deadline = model.until
    var seconds by remember(deadline) { mutableIntStateOf(((deadline - SystemClock.elapsedRealtime() + 999) / 1000).coerceAtLeast(0).toInt()) }
    LaunchedEffect(deadline) {
        if (deadline > 0) {
            do {
                val ms = maxOf(0L, deadline - SystemClock.elapsedRealtime())
                seconds = ((ms + 999) / 1000).toInt()
                if (seconds > 0) delay((ms - 1) % 1000 + 1)
            } while (seconds > 0)
            model.reconnect()
        }
    }
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Bulb timer", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("The countdown runs on your light, even after you close LanGlow.",
            color = c.onSurfaceVariant, fontSize = 14.sp)
        val display = if (seconds == 0) "Off" else String.format(Locale.ROOT, "%02d:%02d:%02d",
            seconds / 3600, seconds / 60 % 60, seconds % 60)
        BoxWithConstraints(Modifier.fillMaxWidth().heightIn(min = 200.dp)
            .background(Brush.radialGradient(listOf(c.primary.copy(alpha = .16f), Color.Transparent))),
            contentAlignment = Alignment.Center) {
            val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale
            val size = min(58f, maxWidth.value / (5.5f * scale))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(display, fontSize = size.sp, fontWeight = FontWeight.SemiBold, color = c.primary,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                    lineHeight = (size * 1.25f).sp, maxLines = 1)
                Text(if (seconds > 0) "Remaining" else "No timer set", color = c.onSurfaceVariant)
            }
        }
        val columns = if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.3f) 2 else 4
        listOf(15, 30, 60, 120).chunked(columns).forEach { durations ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                durations.forEach { n ->
                    FilledTonalButton({ model.timer(n) }, Modifier.weight(1f).heightIn(min = 50.dp),
                        contentPadding = PaddingValues(6.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(c.surfaceVariant, c.onSurface)) {
                        Text(if (n == 120) "2h" else "${n}m")
                    }
                }
            }
        }
        Button({ open = true }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Custom") }
        OutlinedButton({ model.timer(0) }, Modifier.fillMaxWidth().heightIn(min = 50.dp)) { Text("Cancel") }
    }
    if (open) AlertDialog(
        onDismissRequest = { open = false }, title = { Text("Set a timer") },
        text = {
            OutlinedTextField(custom, { if (it.length <= 4 && it.all(Char::isDigit)) custom = it },
                label = { Text("Minutes · 1 to 1440") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        },
        confirmButton = {
            Button(onClick = { model.timer(custom.toInt()); open = false },
                enabled = custom.toIntOrNull() in 1..1440) { Text("Start") }
        },
        dismissButton = { TextButton({ open = false }) { Text("Close") } }
    )
}

@Composable
fun PresetsPage(model: GlowModel) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var slots by remember { mutableStateOf(WidgetPreferences.load(context)) }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Mood presets", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        moods.chunked(2).forEachIndexed { row, items ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items.forEachIndexed { i, mood ->
                    MoodTile(mood, row * 2 + i, Modifier.weight(1f).fillMaxHeight()) {
                        model.adjust(mood.light, slug = mood.bridgeSlug)
                    }
                }
            }
        }
        Panel {
            Text("Widget quick colors", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
            Text("Choose a shortcut for each home screen button.", fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            SlotPicker("Slot A", slots.a) {
                slots = slots.copy(a = it)
                WidgetPreferences.save(context, slots)
            }
            SlotPicker("Slot B", slots.b) {
                slots = slots.copy(b = it)
                WidgetPreferences.save(context, slots)
            }
        }
    }
}

@Composable
private fun SlotPicker(label: String, selected: QuickColor, choose: (QuickColor) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val c = MaterialTheme.colorScheme
    Box {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.surfaceVariant)
            .clickable { expanded = true }.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(22.dp).background(selected.light.tint(), CircleShape))
            Column(Modifier.weight(1f)) {
                Text(label, color = c.onSurfaceVariant, fontSize = 12.sp)
                Text(selected.title, fontWeight = FontWeight.SemiBold)
            }
            Text("Change", fontSize = 13.sp, color = c.primary)
        }
        DropdownMenu(expanded, { expanded = false }) {
            QuickColor.entries.forEach { choice ->
                DropdownMenuItem(text = { Text(choice.title) },
                    leadingIcon = { Box(Modifier.size(20.dp).background(choice.light.tint(), CircleShape)) },
                    onClick = { choose(choice); expanded = false })
            }
        }
    }
}

private val skies = listOf(0xFF753A42, 0xFF23598F, 0xFF496258, 0xFF8F2546, 0xFF3B1488, 0xFF1C2547)

@Composable
private fun MoodTile(mood: Mood, index: Int, modifier: Modifier, select: () -> Unit) {
    val base = Color(skies[index])
    val tint = if (index == 5) Color(0xFF766EBE) else mood.light.tint()
    Column(modifier.clip(RoundedCornerShape(20.dp)).background(Ink).clickable(onClick = select),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.fillMaxWidth().height(86.dp)) {
            val w = size.width
            val h = size.height
            drawRect(Brush.verticalGradient(listOf(base, tint, Ink)))
            val sun = Offset(w * (.29f + (index % 3) * .2f), h * .3f)
            drawCircle(Color.White.copy(.14f), h * .24f, sun)
            drawCircle(Color(0xFFFFEFCF), h * .13f, sun)
            for (n in 0..2) {
                val ridge = Path().apply {
                    moveTo(0f, h)
                    for (i in 0..6) {
                        val elevation = .4f + n * .12f + sin((i + n + index) * 2f) * .09f
                        lineTo(w * i / 6, h * elevation)
                    }
                    lineTo(w, h)
                    close()
                }
                drawPath(ridge, Ink.copy(.34f + n * .2f))
            }
        }
        Text(mood.name, Modifier.padding(vertical = 10.dp, horizontal = 6.dp), color = Color.White,
            fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}
