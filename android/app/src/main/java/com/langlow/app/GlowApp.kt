package com.langlow.app

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

val Amber = Color(0xFFFFBE71)
val Ink = Color(0xFF101116)
val Glass = RoundedCornerShape(26.dp)

@Composable
fun GlowApp(model: GlowModel) {
    val light = model.theme == Theme.LIGHT
    val black = model.theme == Theme.BLACK
    val background by animateColorAsState(when {
        light -> Color(0xFFF5F3F0)
        black -> Color.Black
        else -> Ink
    }, tween(350), label = "background")
    val scheme = if (light) lightColorScheme(
        primary = Color(0xFF8F4700), onPrimary = Color.White, background = background,
        surface = Color.White, surfaceVariant = Color(0xFFEBE6E1),
        onSurface = Color(0xFF292322), onSurfaceVariant = Color(0xFF6B6059),
        outline = Color(0xFF887568)
    ) else darkColorScheme(
        primary = Amber, onPrimary = Color(0xFF351C00), background = background,
        surface = if (black) Color.Black else Color(0xFF1B1D25),
        surfaceVariant = if (black) Color(0xFF161619) else Color(0xFF292B34),
        onSurface = Color(0xFFFAF6F1), onSurfaceVariant = Color(0xFFBBBBC8),
        outline = Color(0xFF8F8C98)
    )
    val view = LocalView.current
    SideEffect {
        val window = (view.context as Activity).window
        window.statusBarColor = background.toArgb()
        window.navigationBarColor = background.toArgb()
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = light
            isAppearanceLightNavigationBars = light
        }
    }
    val host = remember { SnackbarHostState() }
    val message = model.message
    LaunchedEffect(message) {
        if (message != null) {
            host.showSnackbar(message, duration = SnackbarDuration.Short)
            model.message = null
        }
    }
    MaterialTheme(colorScheme = scheme) {
        Surface(Modifier.fillMaxSize(), color = background, contentColor = scheme.onSurface) {
            Box(contentAlignment = Alignment.TopCenter) {
                if (!model.loaded) {
                    CircularProgressIndicator(Modifier.align(Alignment.Center))
                } else {
                    var tab by rememberSaveable { mutableIntStateOf(0) }
                    BackHandler(model.editing && model.setup != null) { model.editing = false }
                    BackHandler(model.about) { model.about = false }
                    val content = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding()
                    Column(content.then(if (model.about) Modifier.clearAndSetSemantics {} else Modifier),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.widthIn(max = 560.dp)) { Header(model) }
                        Box(Modifier.weight(1f).widthIn(max = 560.dp).fillMaxWidth()) {
                            when {
                                model.editing -> SetupPage(model)
                                tab == 0 -> ControlPage(model)
                                tab == 1 -> PresetsPage(model)
                                else -> TimerPage(model)
                            }
                        }
                        if (!model.editing) GlowNavigation(tab) { tab = it }
                    }
                    // Keep the private setup draft in memory only while visiting About.
                    if (model.about) AboutPage { model.about = false }
                }
                SnackbarHost(host, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
            }
        }
    }
}

@Composable
private fun Header(model: GlowModel) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        BrandMark(Modifier.size(38.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.app_name), fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp)
            Text(if (model.editing) "Device setup" else model.setup?.name.orEmpty(),
                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        HeaderButton("Change theme · ${model.theme.title}", model::cycleTheme, true)
        IconButton({ model.about = true }, Modifier.semantics { contentDescription = "About LanGlow" }) {
            val color = MaterialTheme.colorScheme.onSurface
            Canvas(Modifier.size(21.dp)) {
                drawCircle(color, style = Stroke(1.8.dp.toPx()))
                drawCircle(color, 1.25.dp.toPx(), center.copy(y = size.height * .3f))
                drawLine(color, center, center.copy(y = size.height * .74f), 2.dp.toPx(), StrokeCap.Round)
            }
        }
        if (!model.editing) HeaderButton("Device settings", { model.editing = true }, false)
        else if (model.setup != null) TextButton(onClick = { model.editing = false }) { Text("Done") }
    }
}

@Composable
private fun HeaderButton(label: String, action: () -> Unit, theme: Boolean) {
    val ink = MaterialTheme.colorScheme.onSurface
    IconButton(action, Modifier.semantics { contentDescription = label }
        .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)) {
        Canvas(Modifier.size(21.dp)) {
            val line = 1.7.dp.toPx()
            if (theme) {
                drawCircle(ink, style = Stroke(line))
                drawArc(ink, 90f, 180f, true)
            } else {
                for (i in 0..2) {
                    val y = size.height * (i + 1) / 4
                    drawLine(ink, Offset(0f, y), Offset(size.width, y), line, StrokeCap.Round)
                    drawCircle(ink, line * 1.75f, Offset(size.width * if (i == 1) .68f else .3f, y))
                }
            }
        }
    }
}

@Composable
fun Panel(compact: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().clip(Glass).background(c.surface.copy(alpha = .93f))
        .border(1.dp, c.onSurface.copy(alpha = .09f), Glass).padding(if (compact) 12.dp else 16.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 12.dp), content = content)
}

@Composable
fun Switcher(labels: List<String>, index: Int, select: (Int) -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().background(c.surfaceVariant, CircleShape).padding(4.dp)) {
        labels.forEachIndexed { i, label ->
            val selected = i == index
            val fill by animateColorAsState(if (selected) c.primary else Color.Transparent, label = label)
            Box(Modifier.weight(1f).clip(CircleShape).background(fill)
                .clickable(role = Role.RadioButton) { select(i) }.heightIn(min = 42.dp),
                contentAlignment = Alignment.Center) {
                Text(label, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                    color = if (selected) c.onPrimary else c.onSurfaceVariant)
            }
        }
    }
}

fun Light.tint() = if (color) Color.hsv(hue.toFloat(), saturation / 100f, 1f)
    else lerp(Color(0xFFFFAC52), Color(0xFFA9DAFF), temp / 100f)

@Composable
fun PowerRing(model: GlowModel) {
    val c = MaterialTheme.colorScheme
    val light = model.light
    val compact = light.color || LocalConfiguration.current.screenHeightDp < 700
    val diameter = if (compact) 116.dp else 166.dp
    val tint by animateColorAsState(light.tint(), tween(400), label = "light")
    val glow by animateFloatAsState(if (light.on) .14f + light.brightness * .0028f else .025f,
        tween(420), label = "glow")
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .93f else 1f, spring(.5f, 350f), label = "press")
    val label = when (model.online) {
        true -> "Online • ${model.setup?.mode?.title}"
        false -> "Offline · Reconnect"
        null -> "Connecting…"
    }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            drawRect(Brush.radialGradient(listOf(tint.copy(alpha = glow), Color.Transparent),
                center = Offset(center.x, size.height * .57f), radius = size.minDimension * .62f))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.clip(CircleShape).background(c.surface.copy(alpha = .8f))
                .clickable { model.reconnect() }.padding(vertical = 9.dp, horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                val dot = when (model.online) {
                    true -> Color(0xFF44C799)
                    false -> Color(0xFFEF765D)
                    null -> c.primary
                }
                Box(Modifier.size(7.dp).background(dot, CircleShape))
                Text(label, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
            Spacer(Modifier.height(if (compact) 8.dp else 18.dp))
            val ring by animateColorAsState(if (light.on) tint else Color(0xFF505361), label = "rim")
            Box(Modifier.size(diameter).scale(scale).clip(CircleShape)
                .background(Brush.verticalGradient(listOf(Color(0xFF292B36), Color(0xFF111217))))
                .border(4.dp, ring, CircleShape)
                .semantics { contentDescription = if (light.on) "Turn off" else "Turn on" }
                .clickable(interaction, null, role = Role.Button, onClick = model::toggle),
                contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val icon = if (light.on) tint else Color(0xFFB1B4C3)
                    Canvas(Modifier.size(if (compact) 34.dp else 48.dp)) {
                        val w = 4.dp.toPx()
                        drawArc(icon, -53f, 286f, false, style = Stroke(w, cap = StrokeCap.Round))
                        drawLine(icon, Offset(center.x, -2.dp.toPx()), Offset(center.x, center.y), w, StrokeCap.Round)
                    }
                    Text(if (light.on) "ON" else "OFF", color = icon, fontSize = 13.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                }
                if (model.pending > 0) CircularProgressIndicator(Modifier.size(diameter - 14.dp), color = ring, strokeWidth = 2.dp)
            }
            Spacer(Modifier.height(if (compact) 12.dp else 24.dp))
        }
    }
}

@Composable
internal fun BrandMark(modifier: Modifier) {
    Box(modifier.clip(RoundedCornerShape(26))) {
        for (layer in listOf(R.drawable.ic_launcher_background, R.drawable.ic_launcher_foreground)) {
            Image(painterResource(layer), null, Modifier.matchParentSize().scale(108f / 76f))
        }
    }
}

@Composable
private fun GlowNavigation(selected: Int, select: (Int) -> Unit) {
    val c = MaterialTheme.colorScheme
    NavigationBar(containerColor = c.surface, tonalElevation = 0.dp, windowInsets = WindowInsets(0)) {
        listOf("Control", "Presets", "Timer").forEachIndexed { index, title ->
            NavigationBarItem(
                selected = index == selected,
                onClick = { select(index) },
                label = { Text(title, fontSize = 12.sp) },
                colors = NavigationBarItemDefaults.colors(
                    indicatorColor = c.primary.copy(alpha = .16f),
                    selectedIconColor = c.primary, selectedTextColor = c.primary,
                    unselectedIconColor = c.onSurfaceVariant, unselectedTextColor = c.onSurfaceVariant
                ),
                icon = {
                    val ink = LocalContentColor.current
                    Canvas(Modifier.size(22.dp)) {
                        val unit = size.width / 22
                        val stroke = Stroke(1.9f * unit, cap = StrokeCap.Round)
                        when (index) {
                            0 -> {
                                drawArc(ink, -52f, 284f, false, Offset(2f, 3f) * unit, Size(18f, 18f) * unit, style = stroke)
                                drawLine(ink, Offset(11f, 1f) * unit, center, stroke.width, StrokeCap.Round)
                            }
                            1 -> for (x in listOf(5.5f, 16.5f)) for (y in listOf(5.5f, 16.5f)) {
                                drawCircle(ink, 3.5f * unit, Offset(x, y) * unit, style = stroke)
                            }
                            else -> {
                                drawCircle(ink, 9.5f * unit, style = stroke)
                                drawLine(ink, center, Offset(11f, 5f) * unit, stroke.width, StrokeCap.Round)
                                drawLine(ink, center, Offset(15f, 13f) * unit, stroke.width, StrokeCap.Round)
                            }
                        }
                    }
                }
            )
        }
    }
}
