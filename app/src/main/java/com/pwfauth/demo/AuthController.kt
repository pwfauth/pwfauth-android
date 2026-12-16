package com.pwfauth.demo

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.*
import kotlinx.coroutines.*
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException

data class Ended(val code: String, val message: String)

class AuthController(context: Context) {
    private val app = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var client: PWFLicense? = null
    private var beatThread: Thread? = null
    private var pending: ByteArray? = null
    private var generation = 0L
    var pickerReady by mutableStateOf(false); private set
    var busy by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    var notice by mutableStateOf<String?>(null); private set
    var session by mutableStateOf<SessionInfo?>(null); private set
    var lastBeat by mutableLongStateOf(0L); private set
    var beats by mutableIntStateOf(0); private set
    var ended by mutableStateOf<Ended?>(null); private set
    var extras by mutableStateOf<List<Addon>>(emptyList()); private set
    var canMove by mutableStateOf(false); private set

    fun clearError() { error = null; notice = null; canMove = false }
    fun dismissEnded() { ended = null }

    private fun failure(e: Exception) = when (e) {
        is PWFSecurityError, is SecurityException -> "Could not verify the reply or file. Operation stopped."
        is SocketTimeoutException -> "The request timed out. Check its status before trying again."
        is IOException -> "Unable to reach PWF Auth. Check your connection."
        else -> "Could not complete the request. Check the app settings."
    }

    private fun beforeSignIn(
        secret: String, account: String? = null, done: String? = null,
        operation: (PWFLicense) -> JSONObject,
    ) {
        if (busy || session != null) return
        clearError()
        if (!validSecret(secret)) { error = "Enter the 64 hexadecimal characters from App settings."; return }
        busy = true
        scope.launch {
            try {
                val owner = PWFLicense(PWFLicense.androidHwid(app), secret)
                val r = withContext(Dispatchers.IO) { operation(owner) }
                if (!r.optBoolean("success")) {
                    val code = r.optString("error_code")
                    error = reason(code)
                    canMove = account == null && done == null && code in setOf("HWID_MISMATCH", "DEVICE_LIMIT")
                } else if (done != null) {
                    notice = done
                } else {
                    val info = sessionInfo(r, account)
                    check(!owner.sessionId.isNullOrBlank())
                    client = owner
                    session = info
                    extras = addons(r)
                    lastBeat = info.signedInAt
                    beats = 0
                    startHeartbeat(owner)
                }
            } catch (e: Exception) {
                error = failure(e)
            } finally { busy = false }
        }
    }

    fun loginKey(secret: String, key: String) = beforeSignIn(secret) { it.login(key.trim()) }
    fun loginAccount(secret: String, user: String, pass: String) =
        beforeSignIn(secret, user.trim()) { it.loginAccount(user.trim(), pass) }

    fun register(secret: String, user: String, pass: String, email: String) =
        beforeSignIn(secret, done = "Account created. Sign in with your username and password.") {
            it.registerAccount(user.trim(), pass, email.trim())
        }

    fun trial(secret: String) = beforeSignIn(secret) { owner ->
        val trial = owner.createTrial()
        if (!trial.optBoolean("success")) trial else {
            val key = trial.opt("trial_key") as? String
            if (key.isNullOrBlank()) throw PWFSecurityError("Missing trial key")
            owner.login(key)
        }
    }

    fun move(secret: String, key: String) = beforeSignIn(secret, done = "Devices unlinked. Sign in to link this phone.") {
        it.moveLicense(key.trim())
    }

    private fun startHeartbeat(owner: PWFLicense) {
        beatThread = Thread({
            owner.runHeartbeat(
                onBeat = { reply -> scope.launch {
                    if (client === owner && owner.sessionId != null) {
                        lastBeat = System.currentTimeMillis()
                        beats++
                        if (reply.has("addons")) extras = addons(reply)
                    }
                } },
                onRevoked = { code, _ -> scope.launch {
                    if (client === owner) finish(Ended(code, reason(code)))
                } },
            )
        }, "pwfauth-heartbeat").apply { isDaemon = true; start() }
    }

    private fun request(operation: (PWFLicense) -> JSONObject, success: (JSONObject) -> Unit) {
        val owner = client ?: return
        if (busy || pending != null || owner.sessionId == null) return
        clearError()
        busy = true
        scope.launch {
            try {
                val r = withContext(Dispatchers.IO) { operation(owner) }
                if (client !== owner || owner.sessionId == null) return@launch
                if (r.opt("success") == true) success(r) else {
                    val code = r.optString("error_code")
                    if (endsSession(code)) finish(Ended(code, reason(code))) else error = reason(code)
                }
            } catch (e: Exception) {
                if (client === owner) error = failure(e)
            } finally {
                if (client === owner) busy = false
            }
        }
    }

    fun refresh() = request({ it.getAddons() }) { extras = addons(it); notice = "Add-ons updated." }
    fun redeem(key: String) = request({ it.redeemAddon(key.trim()) }) {
        extras = addons(it)
        notice = "Add-on redeemed."
    }

    fun checkUpdate() = request({ it.checkUpdate(BuildConfig.VERSION_NAME) }) {
        val version = it.optJSONObject("update")?.optString("version").orEmpty().ifEmpty { it.optString("version") }
        notice = when {
            !it.optBoolean("update_available") -> "Version ${BuildConfig.VERSION_NAME} is up to date."
            version.isBlank() -> "An update is available. Open the customer portal."
            else -> "Version $version is available. Open the customer portal to download it."
        }
    }

    fun changePassword(old: String, new: String) {
        val username = session?.username ?: return
        request({ it.changeAccountPassword(username, old, new) }) {
            logout()
            notice = "Password changed. Sign in with your new password."
        }
    }

    fun download(name: String) {
        var verified: ByteArray? = null
        request({ owner ->
            owner.resource(name.trim()).also { if (it.opt("success") == true) verified = verifiedBytes(it) }
        }) {
            pending = checkNotNull(verified)
            pickerReady = true
        }
    }

    fun openPicker(): Long {
        pickerReady = false
        return generation
    }

    fun saveFile(ticket: Long, uri: Uri?) {
        if (ticket != generation) return
        val owner = client ?: return
        val bytes = pending ?: return
        pending = null
        if (uri == null || uri.scheme != "content" || owner.sessionId == null) {
            bytes.fill(0)
            notice = "Save cancelled."
            return
        }
        busy = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    check(owner.sessionId != null)
                    checkNotNull(app.contentResolver.openOutputStream(uri, "wt")).use { out ->
                        check(owner.sessionId != null)
                        out.write(bytes)
                    }
                }
                if (client === owner) notice = "Verified file saved."
            } catch (_: Exception) {
                if (client === owner) error = "Could not save the file. Check the destination and free space."
            } finally {
                bytes.fill(0)
                if (client === owner) busy = false
            }
        }
    }

    fun logout() {
        val owner = client ?: return
        finish(null)
        scope.launch(Dispatchers.IO) { runCatching { owner.logout() } }
    }

    private fun finish(why: Ended?) {
        generation++
        client = null
        beatThread?.interrupt()
        beatThread = null
        pending?.fill(0)
        pending = null
        pickerReady = false
        busy = false
        clearError()
        extras = emptyList()
        session = null
        ended = why
    }
}
