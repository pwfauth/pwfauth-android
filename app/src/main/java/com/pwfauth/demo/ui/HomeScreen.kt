package com.pwfauth.demo.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pwfauth.demo.*
import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Pwf.surface)
        .border(1.dp, Pwf.line2, RoundedCornerShape(16.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp), content = content)
}

@Composable
private fun Line(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Pwf.mute, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text(value, color = Pwf.text, fontSize = 14.sp, modifier = Modifier.widthIn(max = 190.dp))
    }
}

@Composable
private fun Link(icon: ImageVector, label: String, enabled: Boolean, action: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = action).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(20.dp), tint = Pwf.mute)
        Spacer(Modifier.width(14.dp))
        Text(label, color = Pwf.text, modifier = Modifier.weight(1f))
        Icon(Icons.Outlined.ChevronRight, null, tint = Pwf.mute)
    }
}

private fun localTime(stamp: String): String = runCatching {
    val iso = stamp.replace(' ', 'T')
    val instant = Instant.parse(if (iso.length == 19) iso + "Z" else iso)
    DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.ENGLISH).withZone(ZoneId.systemDefault()).format(instant)
}.getOrDefault("Unavailable")

@Composable
fun HomeScreen(auth: AuthController, s: SessionInfo) {
    val context = LocalContext.current
    var page by remember { mutableStateOf("Overview") }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var confirm by remember { mutableStateOf("") }
    var addon by remember { mutableStateOf("") }
    var file by remember { mutableStateOf("") }
    var old by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var ticket by rememberSaveable { mutableLongStateOf(-1L) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) {
        auth.saveFile(ticket, it)
    }
    LaunchedEffect(auth.pickerReady) {
        if (auth.pickerReady) {
            ticket = auth.openPicker()
            try { picker.launch("resource.bin") }
            catch (_: android.content.ActivityNotFoundException) { auth.saveFile(ticket, null) }
        }
    }
    LaunchedEffect(Unit) { while (true) { delay(1000); now = System.currentTimeMillis() } }
    fun navigate(next: String) {
        page = next
        old = ""
        new = ""
        addon = ""
        auth.clearError()
    }
    val ready = !auth.busy && !auth.pickerReady
    BackHandler(page != "Overview") { if (ready) navigate("Overview") }
    key(page) {
        Page {
            Header()
            if (page == "Overview") {
                Text(s.appName, fontSize = 27.sp, color = Pwf.text, fontWeight = FontWeight.SemiBold)
                if (s.message.isNotBlank()) Text(s.message, color = Pwf.mute)
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(s.plan, color = Pwf.text, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                        Text("●  Active", color = Pwf.mint, fontSize = 13.sp)
                    }
                    Text(remaining(s, now), fontSize = 23.sp, color = Pwf.text, fontWeight = FontWeight.SemiBold)
                    s.expiry?.let { Line("Expires", localTime(it)) }
                    HorizontalDivider(color = Pwf.line2)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Support ID", color = Pwf.mute, modifier = Modifier.weight(1f))
                        val id = s.supportId
                        Text(id ?: "Unavailable", fontFamily = Pwf.mono, color = Pwf.text)
                        if (id != null) IconButton(onClick = {
                            context.getSystemService(ClipboardManager::class.java)
                                .setPrimaryClip(ClipData.newPlainText("Support ID", id))
                            Toast.makeText(context, "Support ID copied", Toast.LENGTH_SHORT).show()
                        }) { Icon(Icons.Outlined.ContentCopy, "Copy Support ID", Modifier.size(18.dp), tint = Pwf.text) }
                    }
                    val seconds = ((now - auth.lastBeat.coerceAtLeast(s.signedInAt)) / 1000).coerceAtLeast(0)
                    Text("Last check-in ${seconds}s ago   ·   ${auth.beats} heartbeats", color = Pwf.mute,
                        style = MaterialTheme.typography.bodySmall)
                }
                Panel {
                    Link(Icons.Outlined.Extension, "Add-ons", ready) { navigate("Add-ons") }
                    HorizontalDivider(color = Pwf.line2)
                    Link(Icons.Outlined.Folder, "Protected files", ready) { navigate("Protected files") }
                    HorizontalDivider(color = Pwf.line2)
                    Link(Icons.Outlined.SystemUpdate, "Check for updates", ready) { auth.checkUpdate() }
                    if (s.username != null) {
                        HorizontalDivider(color = Pwf.line2)
                        Link(Icons.Outlined.Lock, "Change password", ready) { navigate("Change password") }
                    }
                }
                Feedback(auth)
                TextButton(onClick = auth::logout, modifier = Modifier.fillMaxWidth(), enabled = ready) { Text("Sign out") }
            } else {
                TextButton(onClick = { navigate("Overview") }, enabled = ready) { Text("‹   Overview") }
                Text(page, style = MaterialTheme.typography.headlineSmall, color = Pwf.text)
                when (page) {
                    "Add-ons" -> {
                        Panel {
                            if (auth.extras.isEmpty()) Text("No active add-ons.", color = Pwf.mute)
                            auth.extras.forEach {
                                Text(it.name, color = Pwf.text, fontWeight = FontWeight.Medium)
                                Text(it.code + if (it.expiry.isNotBlank()) " · " + localTime(it.expiry) else "", color = Pwf.mute)
                            }
                            TextButton(onClick = auth::refresh, enabled = ready) { Text("Refresh") }
                        }
                        Input("Add-on key", addon, true, ready) { addon = it }
                        Primary("Redeem add-on", ready && addon.isNotBlank()) { confirm = "redeem" }
                    }
                    "Protected files" -> {
                        Text("Enter the file name from your developer. Choose where to save it after verification.", color = Pwf.mute)
                        Input("File name", file, enabled = ready) { file = it }
                        Primary("Download", ready && file.isNotBlank()) { auth.download(file) }
                    }
                    "Change password" -> {
                        Input("Current password", old, true, ready) { old = it }
                        Input("New password", new, true, ready) { new = it }
                        Primary("Update password", ready && old.isNotEmpty() && new.isNotEmpty() && old != new) {
                            confirm = "password"
                        }
                    }
                }
                Feedback(auth)
            }
        }
    }
    when (confirm) {
        "password" -> Confirm("Change password?", "This signs your account out on every device.",
            "Change", { confirm = "" }) {
                confirm = ""; auth.changePassword(old, new); old = ""; new = ""
            }
        "redeem" -> Confirm("Redeem this key?", "The add-on will be linked to the signed-in customer.",
            "Redeem", { confirm = "" }) { confirm = ""; auth.redeem(addon); addon = "" }
    }
}

@Composable
fun EndedDialog(e: Ended, onOk: () -> Unit) {
    AlertDialog(onDismissRequest = onOk, containerColor = Pwf.surface,
        title = { Text(if (e.code == "CLIENT_TOO_OLD") "Update required" else "Session ended", color = Pwf.text) },
        text = { Text(e.message, color = Pwf.mute) },
        confirmButton = { TextButton(onClick = onOk) { Text("OK") } })
}
