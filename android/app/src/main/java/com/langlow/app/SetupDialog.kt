package com.langlow.app

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal enum class SetupModal { JSON, QR, ABOUT }

@Composable
internal fun SetupDialog(modal: SetupModal, setup: Setup, dismiss: () -> Unit) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    Dialog(
        onDismissRequest = dismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            securePolicy = SecureFlagPolicy.SecureOn
        )
    ) {
        Box(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding().padding(16.dp), contentAlignment = Alignment.Center) {
            Surface(Modifier.widthIn(max = 420.dp).fillMaxWidth(), shape = Glass,
                color = colors.surface, contentColor = colors.onSurface) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    if (modal == SetupModal.ABOUT) {
                        AboutLanGlow()
                    } else {
                        Text(if (modal == SetupModal.QR) "Setup QR" else "Share privately",
                            Modifier.semantics { heading() }, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text(setup.name, color = colors.primary, textAlign = TextAlign.Center)
                        if (modal == SetupModal.QR) {
                            SetupCode(setup)
                            Text("Scan with LanGlow → Family setup → Scan Setup QR",
                                textAlign = TextAlign.Center, fontSize = 14.sp)
                        }
                        Text(if (setup.mode == Mode.DIRECT)
                            "Contains your bulb's private local key — share only with family."
                            else "Shares your PC Bridge address. Only share with trusted family.",
                            color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
                        if (modal == SetupModal.JSON) {
                            var visible by remember { mutableStateOf(false) }
                            TextButton({ visible = !visible }) { Text(if (visible) "Hide JSON" else "Show JSON") }
                            if (visible) Text(setup.export(), fontSize = 13.sp)
                            Button(onClick = {
                                copySetup(context, setup.export())
                                dismiss()
                            }, modifier = Modifier.fillMaxWidth()) { Text("Copy JSON") }
                            Text("Clear your clipboard after sharing.", fontSize = 13.sp, color = colors.onSurfaceVariant)
                        }
                    }
                    TextButton(dismiss, Modifier.fillMaxWidth()) { Text("Close") }
                }
            }
        }
    }
}

private fun copySetup(context: Context, text: String) {
    val clip = ClipData.newPlainText("LanGlow setup", text)
    if (Build.VERSION.SDK_INT >= 33) {
        clip.description.extras = PersistableBundle().apply {
            putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
        }
    }
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
}

@Composable
private fun SetupCode(setup: Setup) {
    val result by produceState<Result<Bitmap>?>(null, setup) {
        value = withContext(Dispatchers.Default) {
            runCatching {
                val matrix = SetupQr.encode(setup)
                val pixels = IntArray(matrix.width * matrix.height) {
                    if (matrix[it % matrix.width, it / matrix.width]) android.graphics.Color.BLACK
                    else android.graphics.Color.WHITE
                }
                Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
            }
        }
    }
    val bitmap = result?.getOrNull()
    Box(Modifier.fillMaxWidth().aspectRatio(1f)
        .background(Color.White, RoundedCornerShape(16.dp)).padding(12.dp),
        contentAlignment = Alignment.Center) {
        when {
            bitmap != null -> Image(bitmap.asImageBitmap(), "LanGlow setup QR code",
                Modifier.fillMaxSize(), filterQuality = FilterQuality.None)
            result == null -> CircularProgressIndicator(color = Ink)
            else -> Text("Couldn’t create this QR. Use Export Setup JSON.", color = Ink)
        }
    }
}

private val quips = listOf(
    "Packets delivered at the speed of light.",
    "No clouds were harmed in this toggle.",
    "Built because the official app took 4 seconds too long."
)

@Composable
private fun AboutLanGlow() {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    var taps by remember { mutableIntStateOf(0) }
    val tilt by animateFloatAsState(
        if (taps == 0) 0f else if (taps % 2 == 0) 9f else -9f,
        spring(dampingRatio = .35f), label = "Bulb tilt"
    )
    Image(painterResource(R.drawable.glow_bulb), contentDescription = "LanGlow bulb",
        modifier = Modifier.size(112.dp).clip(CircleShape)
            .background(Brush.radialGradient(listOf(Amber.copy(alpha = .28f), Color.Transparent)))
            .clickable(role = Role.Button, onClickLabel = "Tap bulb") {
                taps++
                if (taps >= 5) Toast.makeText(context, quips[(taps - 5) % quips.size], Toast.LENGTH_SHORT).show()
            }.rotate(tilt))
    Text("LanGlow", Modifier.semantics { heading() }, fontSize = 28.sp, fontWeight = FontWeight.Bold)
    Text("v${BuildConfig.VERSION_NAME}", color = colors.onSurfaceVariant)
    Text("Tuya 3.5 • 100% Local LAN", Modifier.background(colors.primary.copy(alpha = .12f), CircleShape)
        .padding(horizontal = 16.dp, vertical = 8.dp), color = colors.primary, textAlign = TextAlign.Center,
        fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
    Text("Zero cloud. Zero accounts. Zero waiting for a server halfway across the world just to toggle a bedroom light.",
        textAlign = TextAlign.Center, lineHeight = 23.sp)
    Text("Crafted by ufosys", color = colors.onSurfaceVariant, fontWeight = FontWeight.Medium)
    Button(onClick = {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/ufosys/LanGlow")))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "No browser available.", Toast.LENGTH_SHORT).show()
        }
    }, modifier = Modifier.fillMaxWidth()) { Text("View on GitHub") }
}
