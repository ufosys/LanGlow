package com.langlow.app

import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Bitmap
import android.os.Build
import android.os.PersistableBundle
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SetupPage(model: GlowModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var draft by remember { mutableStateOf(model.setup ?: Setup()) }
    var hint by remember { mutableStateOf("") }
    var finding by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var pasted by remember { mutableStateOf("") }
    var reveal by remember { mutableStateOf(false) }
    val direct = draft.mode == Mode.DIRECT
    val c = MaterialTheme.colorScheme
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(if (model.setup == null) "Connect your light" else "Connection",
            fontSize = 26.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-.6).sp)
        Switcher(listOf("Direct", "PC Bridge"), draft.mode.ordinal) {
            draft = draft.copy(mode = Mode.entries[it])
            hint = ""
        }
        Text(if (direct) "Control the bulb on this Wi-Fi, even with the PC off. Use the 3.5 entry from TinyTuya."
            else "Keep LanGlow running on the PC. Only use this unencrypted bridge on trusted home Wi-Fi.",
            color = c.onSurfaceVariant, fontSize = 14.sp)
        Panel {
            Field("Device name", draft.name) { draft = draft.copy(name = it.take(48)) }
            if (direct) {
                Field("Device ID", draft.id, masked = !reveal) { draft = draft.copy(id = it.trim()) }
                Field("Local key", draft.key, masked = !reveal) { draft = draft.copy(key = it) }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Protocol 3.5", color = c.onSurfaceVariant, fontSize = 13.sp)
                    TextButton({ reveal = !reveal }) { Text(if (reveal) "Hide keys" else "Show keys") }
                }
                Field("Bulb IP", draft.ip, keyboard = KeyboardType.Uri) { draft = draft.copy(ip = it.trim()) }
                OutlinedButton(onClick = {
                    val id = draft.id
                    finding = true
                    hint = ""
                    scope.launch {
                        val ip = runCatching { Discovery.find(context, id) }.getOrNull()
                        if (draft.id == id && draft.mode == Mode.DIRECT) {
                            if (ip == null) hint = "No matching broadcast. Enter the IP manually or try again."
                            else {
                                draft = draft.copy(ip = ip)
                                hint = "Found a matching bulb. Save to connect."
                            }
                        }
                        finding = false
                    }
                }, enabled = draft.id.isNotBlank() && !finding, modifier = Modifier.fillMaxWidth()) {
                    Text(if (finding) "Listening on Wi-Fi…" else "Find bulb IP on Wi-Fi")
                }
            } else {
                Field("PC Bridge URL", draft.bridge, keyboard = KeyboardType.Uri) {
                    draft = draft.copy(bridge = it.trim().trimEnd('/'))
                }
                Text("Format  http://192.168.0.xxx:8765", fontSize = 13.sp, color = c.onSurfaceVariant)
            }
            if (hint.isNotEmpty()) Text(hint, fontSize = 14.sp, color = c.primary)
            Button(onClick = {
                val value = draft.copy(name = draft.name.trim())
                val problem = value.problem()
                if (problem != null) hint = problem
                else {
                    saving = true
                    scope.launch {
                        if (!model.save(value)) hint = "Couldn’t save setup on this device."
                        saving = false
                    }
                }
            }, enabled = !saving && !finding, modifier = Modifier.fillMaxWidth().height(50.dp)) {
                Text("Save and connect")
            }
        }
        Text("Family setup", fontWeight = FontWeight.SemiBold, fontSize = 19.sp)
        Panel {
            Text("Import a family member’s settings or share this connection. Direct setup includes the bulb’s private local key.",
                fontSize = 14.sp, color = c.onSurfaceVariant)
            OutlinedButton({ importing = !importing }, Modifier.fillMaxWidth()) { Text("Import Setup JSON") }
            if (importing) {
                OutlinedTextField(pasted, { pasted = it.take(4096) }, modifier = Modifier.fillMaxWidth(),
                    label = { Text("Paste setup JSON") }, visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), maxLines = 4)
                Button(onClick = {
                    val value = runCatching { Setup.parse(pasted) }.getOrNull()
                    if (value == null) hint = "Invalid setup. Check the JSON and protocol version."
                    else {
                        draft = value
                        pasted = ""
                        importing = false
                        hint = "Setup imported. Review and tap Save and connect."
                    }
                }, enabled = pasted.isNotBlank()) { Text("Review setup") }
                if (hint.startsWith("Invalid")) Text(hint, color = c.error, fontSize = 13.sp)
            }
            OutlinedButton({ sharing = true }, Modifier.fillMaxWidth(), enabled = draft.problem() == null) {
                Text("Export Setup JSON")
            }
        }
        Spacer(Modifier.height(18.dp))
    }
    if (sharing) ShareDialog(draft.export()) { sharing = false }
}

@Composable
private fun Field(label: String, value: String, masked: Boolean = false,
                  keyboard: KeyboardType = KeyboardType.Text, update: (String) -> Unit) {
    OutlinedTextField(value, update, modifier = Modifier.fillMaxWidth(),
        label = { Text(label) }, singleLine = true, shape = RoundedCornerShape(15.dp),
        keyboardOptions = KeyboardOptions(keyboardType = if (masked) KeyboardType.Password else keyboard),
        visualTransformation = if (masked) PasswordVisualTransformation() else VisualTransformation.None)
}

@Composable
private fun ShareDialog(json: String, close: () -> Unit) {
    val context = LocalContext.current
    var visible by remember { mutableStateOf(false) }
    val code by produceState<Bitmap?>(null, visible, json) {
        value = if (!visible) null else withContext(Dispatchers.Default) {
            runCatching {
                val size = 640
                val matrix = QRCodeWriter().encode(json, BarcodeFormat.QR_CODE, size, size,
                    mapOf(EncodeHintType.CHARACTER_SET to "UTF-8"))
                val pixels = IntArray(size * size) {
                    if (matrix[it % size, it / size]) android.graphics.Color.BLACK else android.graphics.Color.WHITE
                }
                Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
            }.getOrNull()
        }
    }
    AlertDialog(onDismissRequest = close, title = { Text("Share privately") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Anyone with this setup can control your light on Wi-Fi. Only share it with trusted family. Clear the clipboard afterwards.")
                TextButton({ visible = !visible }) { Text(if (visible) "Hide setup" else "Show JSON and offline QR") }
                if (visible) {
                    code?.let { Image(it.asImageBitmap(), "Setup QR", Modifier.fillMaxWidth().aspectRatio(1f)) }
                    Text(json, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val clip = ClipData.newPlainText("LanGlow setup", json)
                if (Build.VERSION.SDK_INT >= 33) {
                    clip.description.extras = PersistableBundle().apply {
                        putBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE, true)
                    }
                }
                context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
                close()
            }) { Text("Copy JSON") }
        },
        dismissButton = { TextButton(close) { Text("Close") } })
}
