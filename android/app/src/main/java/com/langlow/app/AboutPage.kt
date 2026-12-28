package com.langlow.app

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.*

private const val REPO = "https://github.com/ufosys/LanGlow"

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AboutPage(back: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var taps by rememberSaveable { mutableIntStateOf(0) }
    val index = vibeIndex(taps)
    val pulse = remember { Animatable(1f) }
    val scale = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()

    fun advance(bulb: Boolean) {
        taps++
        val unlocked = taps >= UNLOCK_TAPS
        if (unlocked) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (!bulb) return
        scope.launch {
            scale.snapTo(if (unlocked) .80f else .91f)
            scale.animateTo(1f, spring(dampingRatio = .38f, stiffness = 420f))
        }
        if (unlocked) scope.launch {
            pulse.snapTo(0f)
            pulse.animateTo(1f, tween(950, easing = LinearOutSlowInEasing))
        }
    }

    fun visit(url: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "No browser available.", Toast.LENGTH_SHORT).show()
        }
    }

    Surface(Modifier.fillMaxSize(), color = c.background, contentColor = c.onSurface) {
        Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing).imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                IconButton(back, Modifier.semantics { contentDescription = "Back" }) {
                    Canvas(Modifier.size(24.dp)) {
                        val start = Offset(size.width * .15f, center.y)
                        for (end in listOf(Offset(.85f, .5f), Offset(.46f, .18f), Offset(.46f, .82f))) {
                            drawLine(c.onSurface, start, end * size.width, 2.dp.toPx(), StrokeCap.Round)
                        }
                    }
                }
                Text("About LanGlow", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            }
            Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp).padding(bottom = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.fillMaxWidth().height(190.dp), contentAlignment = Alignment.Center) {
                    Celebration(pulse, Modifier.matchParentSize())
                    BrandMark(Modifier.size(110.dp).graphicsLayer {
                        scaleX = scale.value
                        scaleY = scale.value
                    }.semantics { contentDescription = "LanGlow bulb" }
                        .clickable(role = Role.Button, onClickLabel = "Tap bulb") { advance(true) })
                }
                Text("LanGlow", Modifier.semantics { heading() }, fontSize = 34.sp,
                    letterSpacing = (-1).sp, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (badge in listOf("v${BuildConfig.VERSION_NAME}", "Tuya 3.5 • Local LAN")) {
                        Text(badge, Modifier.background(c.primary.copy(.12f), CircleShape)
                            .padding(horizontal = 13.dp, vertical = 7.dp), fontSize = 13.sp, color = c.primary,
                            fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                    }
                }
                Text("Fast, direct home lighting over your Wi-Fi — no cloud detours.",
                    color = c.onSurfaceVariant, textAlign = TextAlign.Center, lineHeight = 22.sp)

                if (index != null) {
                    Column(Modifier.fillMaxWidth().clip(Glass)
                        .background(Brush.linearGradient(listOf(c.primary.copy(.18f), Color(0xFF9570FA).copy(.12f))))
                        .border(1.dp, c.primary.copy(.25f), Glass)
                        .clickable(role = Role.Button) { advance(false) }.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Fun Light Wish & Vibes", color = c.primary, fontWeight = FontWeight.Bold)
                        AnimatedContent(index, transitionSpec = {
                            (fadeIn(tween(200)) + slideInVertically { it / 6 }) togetherWith
                                (fadeOut(tween(120)) + slideOutVertically { -it / 6 })
                        }, label = "Vibe") { i ->
                            Text(vibes[i], Modifier.semantics { liveRegion = LiveRegionMode.Polite }, lineHeight = 23.sp)
                        }
                        Text("Tap message for next vibe (${index + 1}/5)", fontSize = 12.sp,
                            color = c.primary, fontWeight = FontWeight.SemiBold)
                    }
                }
                Highlights()
                Panel {
                    Text("Crafted by ufosys", fontWeight = FontWeight.Bold, fontSize = 19.sp)
                    Text("Open-source local controller for Wipro Next Smart Home & Tuya 3.5 lights.",
                        color = c.onSurfaceVariant, fontSize = 14.sp)
                    HorizontalDivider(color = c.outline.copy(.25f))
                    Text("Enjoying fast local control? Leaving a star on GitHub helps more people discover LanGlow.",
                        lineHeight = 22.sp)
                    Button({ visit(REPO) }, Modifier.fillMaxWidth().heightIn(min = 50.dp)) { Text("⭐ Star on GitHub") }
                    FlowRow(Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
                        for ((label, url) in listOf("Repo" to REPO, "Releases" to "$REPO/releases/latest",
                            "@ufosys" to "https://github.com/ufosys")) {
                            OutlinedButton({ visit(url) }, contentPadding = PaddingValues(12.dp, 8.dp)) {
                                Text(label, fontSize = 13.sp)
                            }
                        }
                    }
                }
                Text("Unofficial independent project. Not affiliated with Wipro, Wipro Next Smart Home, or Tuya.",
                    color = c.onSurfaceVariant, textAlign = TextAlign.Center, fontSize = 12.sp, lineHeight = 18.sp)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Highlights() {
    val c = MaterialTheme.colorScheme
    val large = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.25f
    FlowRow(Modifier.fillMaxWidth(), maxItemsInEachRow = if (large) 1 else 3,
        horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        listOf("Direct Wi-Fi" to "Low latency", "Offline QR" to "Family sharing",
            "No Cloud Lock-in" to "No tracking").forEach { (label, detail) ->
            Column(Modifier.weight(1f).background(c.surfaceVariant, RoundedCornerShape(18.dp))
                .padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(label, fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
                    textAlign = TextAlign.Center, lineHeight = 17.sp)
                Text(detail, color = c.onSurfaceVariant, fontSize = 11.sp, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun Celebration(pulse: Animatable<Float, AnimationVector1D>, modifier: Modifier) {
    val spectrum = remember { listOf(Amber, Color(0xFFFF8762), Color(0xFFAB83FC), Color(0xFF53D6FC), Amber) }
    Canvas(modifier) {
        val radius = size.minDimension / 2
        drawCircle(Brush.radialGradient(listOf(Amber.copy(.42f), Color.Transparent), radius = radius), radius)
        val t = pulse.value
        if (t >= 1f) return@Canvas
        repeat(3) { i ->
            val p = (t * 1.35f - i * .175f).coerceIn(0f, 1f)
            drawCircle(Brush.sweepGradient(spectrum), radius * (.55f + .45f * p),
                alpha = sin(PI * p).toFloat().coerceAtLeast(0f), style = Stroke((3f - p * 2f).dp.toPx()))
        }
        repeat(20) { i ->
            val angle = 2 * PI * i / 20 + t * .2
            val range = radius * (.59f + t * (.28f + (i % 4) * .04f))
            val point = center + Offset(cos(angle).toFloat(), sin(angle).toFloat()) * range
            val length = (3 + i % 4).dp.toPx() * sin(PI * t).toFloat()
            val color = spectrum[i % 4].copy(alpha = 1f - t * t)
            for (axis in listOf(Offset(length, 0f), Offset(0f, length))) {
                drawLine(color, point - axis, point + axis, 1.7.dp.toPx(), StrokeCap.Round)
            }
        }
    }
}
