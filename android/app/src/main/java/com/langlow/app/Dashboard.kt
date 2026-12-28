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
fun Dashboard(model: GlowModel) {
    val light = model.light
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        PowerRing(model)
        Panel {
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
        TimerPanel(model)
        Text("Mood presets", fontWeight = FontWeight.SemiBold, fontSize = 19.sp,
            modifier = Modifier.padding(top = 20.dp, bottom = 12.dp))
        moods.chunked(3).forEachIndexed { row, items ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items.forEachIndexed { i, mood ->
                    MoodTile(mood, row * 3 + i, Modifier.weight(1f)) {
                        model.adjust(mood.light, slug = mood.bridgeSlug)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        Spacer(Modifier.height(24.dp))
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
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(200.dp).padding(8.dp).semantics { contentDescription = "Hue and saturation wheel" }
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
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        for (angle in listOf(0, 30, 56, 145, 185, 222, 273, 320)) {
            Box(Modifier.weight(1f).height(40.dp).semantics { contentDescription = "Hue $angle degrees" }
                .clickable { model.adjust(light.copy(hue = angle, saturation = 100)) },
                contentAlignment = Alignment.Center) {
                Box(Modifier.size(26.dp).background(Color.hsv(angle.toFloat(), 1f, 1f), CircleShape))
            }
        }
    }
    Level("Saturation", light.saturation, "${light.saturation}%", 0, light.tint()) {
        model.adjust(model.light.copy(saturation = it), true)
    }
}

@Composable
private fun TimerPanel(model: GlowModel) {
    var open by remember { mutableStateOf(false) }
    var custom by remember { mutableStateOf("") }
    val deadline = model.until
    var seconds by remember(deadline) { mutableIntStateOf(0) }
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
    Panel {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Bulb timer", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (seconds > 0) Text(String.format(Locale.ROOT, "%02d:%02d:%02d",
                seconds / 3600, seconds / 60 % 60, seconds % 60), color = MaterialTheme.colorScheme.primary)
            else Text("Off", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(15, 30, 60, -1, 0).forEach { n ->
                val label = when (n) { -1 -> "Custom"; 0 -> "Cancel"; else -> "${n}m" }
                Box(Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable { if (n < 0) open = true else model.timer(n) }
                    .padding(horizontal = 11.dp, vertical = 12.dp)) {
                    Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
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

private val skies = listOf(0xFF753A42, 0xFF23598F, 0xFF496258, 0xFF8F2546, 0xFF3B1488, 0xFF1C2547)

@Composable
private fun MoodTile(mood: Mood, index: Int, modifier: Modifier, select: () -> Unit) {
    val base = Color(skies[index])
    val tint = if (index == 5) Color(0xFF766EBE) else mood.light.tint()
    Box(modifier.height(96.dp).clip(RoundedCornerShape(17.dp)).clickable(onClick = select),
        contentAlignment = Alignment.BottomCenter) {
        Canvas(Modifier.matchParentSize()) {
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
        Text(mood.name, Modifier.padding(bottom = 11.dp, start = 3.dp, end = 3.dp), color = Color.White,
            fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 2,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}
