package com.langlow.app

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.journeyapps.barcodescanner.CaptureActivity
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.coroutines.launch

@Composable
fun SetupPage(model: GlowModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var draft by remember { mutableStateOf(model.setup ?: Setup()) }
    var hint by remember { mutableStateOf("") }
    var finding by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var modal by remember { mutableStateOf<SetupModal?>(null) }
    var scanError by remember { mutableStateOf<String?>(null) }
    var importing by remember { mutableStateOf(false) }
    var pasted by remember { mutableStateOf("") }
    var reveal by remember { mutableStateOf(false) }
    val scanner = rememberLauncherForActivityResult(ScanContract()) { result ->
        val payload = result.contents
        if (payload != null) {
            val scanned = SetupQr.parse(payload)
            if (scanned == null) {
                scanError = "That isn’t a valid LanGlow setup QR. Ask for a new code."
            } else {
                // Keep the other transport local when importing a single shared mode.
                val value = if (scanned.mode == Mode.DIRECT) scanned.copy(bridge = draft.bridge)
                    else scanned.copy(id = draft.id, key = draft.key, ip = draft.ip)
                draft = value
                reveal = false
                pasted = ""
                importing = false
                hint = ""
                saving = true
                scope.launch {
                    try {
                        // Saving closes setup and triggers the activity's immediate status read.
                        if (!model.save(value)) scanError = "Couldn’t save this setup. Try again."
                    } finally {
                        saving = false
                    }
                }
            }
        }
    }

    fun launchScanner() {
        val options = ScanOptions()
            .setCaptureActivity(CaptureActivity::class.java)
            .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
            .setOrientationLocked(false) // The manifest fixes portrait even when launched in landscape.
            .setBeepEnabled(false)
            .setBarcodeImageEnabled(false)
            .setPrompt("Scan a LanGlow setup QR")
        try {
            scanner.launch(options)
        } catch (_: RuntimeException) {
            scanError = "Couldn’t open the camera. Import Setup JSON instead."
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) launchScanner()
        else scanError = "Camera permission denied. Allow it in Settings or import Setup JSON instead."
    }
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
            }, enabled = !saving && !finding, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) {
                Text("Save and connect")
            }
        }
        Text("Family setup", fontWeight = FontWeight.SemiBold, fontSize = 19.sp)
        Panel {
            Text("Import a family member’s settings or share this connection. Direct setup includes the bulb’s private local key.",
                fontSize = 14.sp, color = c.onSurfaceVariant)
            Button(onClick = {
                scanError = null
                when {
                    !context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) ->
                        scanError = "No camera available. Import Setup JSON instead."
                    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                        PackageManager.PERMISSION_GRANTED -> launchScanner()
                    else -> permission.launch(Manifest.permission.CAMERA)
                }
            }, modifier = Modifier.fillMaxWidth(), enabled = !finding && !saving) { Text("Scan Setup QR") }
            scanError?.let { Text(it, color = c.error, fontSize = 14.sp) }
            OutlinedButton({ modal = SetupModal.QR }, Modifier.fillMaxWidth(), enabled = draft.problem() == null) {
                Text("Show Setup QR")
            }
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
            OutlinedButton({ modal = SetupModal.JSON }, Modifier.fillMaxWidth(), enabled = draft.problem() == null) {
                Text("Export Setup JSON")
            }
        }
        TextButton({ modal = SetupModal.ABOUT }, Modifier.fillMaxWidth()) { Text("About LanGlow") }
        Spacer(Modifier.height(18.dp))
    }
    modal?.let { SetupDialog(it, draft) { modal = null } }
}

@Composable
private fun Field(label: String, value: String, masked: Boolean = false,
                  keyboard: KeyboardType = KeyboardType.Text, update: (String) -> Unit) {
    OutlinedTextField(value, update, modifier = Modifier.fillMaxWidth(),
        label = { Text(label) }, singleLine = true, shape = RoundedCornerShape(15.dp),
        keyboardOptions = KeyboardOptions(keyboardType = if (masked) KeyboardType.Password else keyboard),
        visualTransformation = if (masked) PasswordVisualTransformation() else VisualTransformation.None)
}
