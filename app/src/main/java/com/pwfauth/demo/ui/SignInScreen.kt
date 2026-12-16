package com.pwfauth.demo.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pwfauth.demo.*
import android.content.Intent
import androidx.core.net.toUri
import android.widget.Toast
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.*

@Composable
internal fun Page(content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(Pwf.bg).safeDrawingPadding().imePadding(),
        contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 540.dp).fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
    }
}

@Composable
internal fun Header() {
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        PwfMark(size = 28.dp)
        Spacer(Modifier.width(9.dp))
        Text("PWF Auth", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Pwf.text)
        Spacer(Modifier.weight(1f))
        TextButton(onClick = {
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, "https://pwfauth.com/customer".toUri()))
            } catch (_: android.content.ActivityNotFoundException) {
                Toast.makeText(context, "Open pwfauth.com/customer in your browser.", Toast.LENGTH_LONG).show()
            }
        }) {
            Text("Customer portal", color = Pwf.mute, fontSize = 13.sp)
            Spacer(Modifier.width(5.dp))
            Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, Modifier.size(15.dp), tint = Pwf.mute)
        }
    }
    HorizontalDivider(color = Pwf.line2)
}

@Composable
internal fun Input(label: String, text: String, hidden: Boolean = false, enabled: Boolean = true, change: (String) -> Unit) {
    var show by remember(label) { mutableStateOf(false) }
    LaunchedEffect(text.isEmpty()) { if (text.isEmpty()) show = false }
    OutlinedTextField(text, change, singleLine = true, enabled = enabled,
        modifier = Modifier.fillMaxWidth().testTag(label),
        label = { Text(label) }, shape = RoundedCornerShape(12.dp),
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false,
            keyboardType = if (hidden) KeyboardType.Password else KeyboardType.Text),
        visualTransformation = if (hidden && !show) PasswordVisualTransformation() else VisualTransformation.None,
        trailingIcon = if (!hidden) null else { {
            IconButton(onClick = { show = !show }) {
                Icon(if (show) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                    (if (show) "Hide " else "Show ") + label, Modifier.size(19.dp), tint = Pwf.mute)
            }
        } },
        colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Pwf.line2,
            unfocusedContainerColor = Pwf.surface, focusedContainerColor = Pwf.surface,
            unfocusedLabelColor = Pwf.mute, focusedBorderColor = Pwf.mute))
}

@Composable
internal fun Primary(label: String, enabled: Boolean, action: () -> Unit) {
    Button(onClick = action, enabled = enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp), shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Pwf.text, contentColor = Pwf.bg,
            disabledContainerColor = Pwf.surface2, disabledContentColor = Pwf.mute)) {
        Text(label, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun Feedback(auth: AuthController) {
    if (auth.busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Pwf.mint, trackColor = Pwf.surface2)
    auth.error?.let { Text(it, color = Color(0xFFFFA09C), style = MaterialTheme.typography.bodyMedium) }
    auth.notice?.let { Text(it, color = Pwf.mint, style = MaterialTheme.typography.bodyMedium) }
}

@Composable
internal fun Confirm(title: String, details: String, label: String, cancel: () -> Unit, confirm: () -> Unit) {
    AlertDialog(onDismissRequest = cancel, containerColor = Pwf.surface,
        title = { Text(title, color = Pwf.text) },
        text = { Text(details, color = Pwf.mute) },
        dismissButton = { TextButton(onClick = cancel) { Text("Cancel") } },
        confirmButton = { Button(onClick = confirm) { Text(label) } })
}

@Composable
fun SignInScreen(auth: AuthController) {
    // No saved-instance state or disk persistence for credentials.
    var secret by remember { mutableStateOf(BuildConfig.PWF_APP_SECRET) }
    var key by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var account by remember { mutableStateOf(false) }
    var register by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf("") }
    val ready = !auth.busy
    val enabled = ready && secret.isNotBlank() &&
        if (account) user.isNotBlank() && pass.isNotEmpty() else key.isNotBlank()
    fun mode(byAccount: Boolean, create: Boolean = false) {
        account = byAccount
        register = create
        key = ""
        pass = ""
        email = ""
        auth.clearError()
    }
    LaunchedEffect(auth.notice) {
        if (register && auth.notice != null) {
            register = false
            email = ""
        }
    }
    BackHandler(register && ready) { mode(true) }

    Page {
        Header()
        Spacer(Modifier.height(6.dp))
        Text(if (register) "Create account" else "Sign in", color = Pwf.text,
            fontWeight = FontWeight.SemiBold, fontSize = 29.sp)
        Text(if (register) "Use the same app as your license." else "Use a license key or your customer account.",
            color = Pwf.mute, style = MaterialTheme.typography.bodyMedium)
        if (!register) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Pwf.surface).padding(4.dp)) {
                listOf("License key", "Account").forEachIndexed { index, label ->
                    val selected = account == (index == 1)
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(9.dp))
                        .background(if (selected) Pwf.line2 else Color.Transparent)
                        .clickable(enabled = ready && !selected) { mode(index == 1) }
                        .padding(vertical = 13.dp), contentAlignment = Alignment.Center) {
                        Text(label, color = if (selected) Pwf.text else Pwf.mute, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
        if (BuildConfig.PWF_APP_SECRET.isBlank()) {
            Input("App secret", secret, true, ready) { secret = it.trim(); auth.clearError() }
            Text("For developers · From App settings. Kept in memory only.", color = Pwf.mute,
                style = MaterialTheme.typography.bodySmall)
        }
        if (account) {
            Input("Username", user, enabled = ready) { user = it }
            if (register) Input("Email", email, enabled = ready) { email = it }
            Input("Password", pass, true, ready) { pass = it }
        } else {
            Input("License key", key, true, ready) { key = it; auth.clearError() }
        }
        Feedback(auth)
        Primary(if (register) "Create account" else "Sign in", enabled) {
            when {
                register -> auth.register(secret, user, pass, email)
                account -> auth.loginAccount(secret, user, pass)
                else -> auth.loginKey(secret, key)
            }
            pass = ""
        }
        if (account) {
            TextButton(onClick = { mode(true, !register) }, enabled = ready, modifier = Modifier.fillMaxWidth()) {
                Text(if (register) "Back to sign in" else "Create account")
            }
        } else {
            if (auth.canMove) OutlinedButton(onClick = { confirm = "move" }, enabled = enabled,
                modifier = Modifier.fillMaxWidth()) { Text("Move license to this phone") }
            TextButton(onClick = { confirm = "trial" }, enabled = ready, modifier = Modifier.fillMaxWidth()) {
                Text("Start a free trial")
            }
        }
        Text("Android  ${BuildConfig.VERSION_NAME}    /    pwfauth.com", color = Pwf.mute,
            style = MaterialTheme.typography.bodySmall)
    }
    when (confirm) {
        "move" -> Confirm("Move this license?", "This disconnects every linked device. A cooldown may apply. Sign in afterward to link this phone.",
            "Unlink devices", { confirm = "" }) { confirm = ""; auth.move(secret, key) }
        "trial" -> Confirm("Start a free trial?", "This uses the trial for this device if the developer offers one.",
            "Start trial", { confirm = "" }) { confirm = ""; auth.trial(secret) }
    }
}
