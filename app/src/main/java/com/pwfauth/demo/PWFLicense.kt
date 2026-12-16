// Android sample based on PWF Auth SDK generator 2.3. Keep the V2 verifier when updating.
// API 26+. All HTTP operations are blocking. Call from Dispatchers.IO.
package com.pwfauth.demo

import android.annotation.SuppressLint
import android.content.Context
import androidx.core.content.edit
import android.provider.Settings
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import org.json.JSONObject

// The reply did not come from the license server: no signature, a wrong one, or a plain success
// where the server always encrypts. Never take it as an answer about the licence
class PWFSecurityError(message: String) : Exception(message)

// AES-256-CBC envelope encryption — mirrors the server's PayloadCrypto
class CryptoEnvelope(appSecret: String) {
    private val encKey = sha256("enc:" + appSecret)
    private val macKey = sha256("mac:" + appSecret)

    fun encrypt(data: JSONObject): String {
        val iv = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(encKey, "AES"), IvParameterSpec(iv))
        val ct = cipher.doFinal(data.toString().toByteArray(Charsets.UTF_8))
        val p = Base64.getEncoder().encodeToString(iv + ct)
        val t = System.currentTimeMillis() / 1000L
        return JSONObject().put("p", p).put("t", t).put("s", hmacHex(p + t)).toString()
    }

    fun decrypt(envelopeJson: String): JSONObject {
        val env = JSONObject(envelopeJson)
        if (!env.has("p") || !env.has("t") || !env.has("s")) throw IllegalStateException("Invalid envelope format")
        val p = env.getString("p")
        val t = env.getLong("t")
        val s = env.getString("s").lowercase()
        // constant-time compare, so the HMAC can't be guessed byte by byte
        if (!MessageDigest.isEqual(hmacHex(p + t).toByteArray(), s.toByteArray()))
            throw SecurityException("HMAC verification failed")
        if (Math.abs(System.currentTimeMillis() / 1000L - t) > MAX_DRIFT)
            throw SecurityException("Request expired (replay protection) - check the phone's date and time")
        val combined = Base64.getDecoder().decode(p)
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(encKey, "AES"), IvParameterSpec(combined, 0, 16))
        return JSONObject(String(cipher.doFinal(combined, 16, combined.size - 16), Charsets.UTF_8))
    }

    private fun hmacHex(msg: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(macKey, "HmacSHA256"))
        return mac.doFinal(msg.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val MAX_DRIFT = 300L // keep in sync with the server
        internal fun sha256(s: String): ByteArray =
            MessageDigest.getInstance("SHA-256").digest(s.toByteArray(Charsets.UTF_8))
    }
}

/**
 * On a phone: val client = PWFLicense(context) (any Context; the application context is kept).
 * The String constructor takes your own device id instead (tests, or an id your app already has)
 */
class PWFLicense(private val hwid: String, private val appSecret: String = BuildConfig.PWF_APP_SECRET) {
    init { require(validSecret(appSecret)) { "Enter a 64-character hexadecimal app secret." } }
    constructor(context: Context) : this(androidHwid(context))

    @Volatile private var baseUrl = BASE_URL
    private val crypto = CryptoEnvelope(appSecret)
    @Volatile var sessionId: String? = null
        private set
    @Volatile var licenseKey: String? = null
        private set
    var heartbeatInterval = 30
        private set

    private fun begin(result: JSONObject, key: String?) {
        val id = requiredSession(result)
        heartbeatInterval = result.optInt("heartbeat_interval", 30).coerceIn(5, 3600)
        licenseKey = key
        sessionId = id
    }

    // This phone's id, as sent to the license server (see androidHwid below)
    fun getHWID(): String = hwid

    // Shared reply handler for every transport. Surfaces HTTP/transport failures
    // with a readable message instead of a cryptic JSON exception, then
    // transparently decrypts the body when the server enveloped it. Where the
    // server always encrypts (sealedEndpoint), a plain success throws PWFSecurityError
    private fun parseReply(raw: String?, status: Int, sealedEndpoint: Boolean = true): JSONObject {
        if (raw.isNullOrBlank()) throw IOException("License server returned HTTP $status with an empty body")
        val probe = try {
            JSONObject(raw)
        } catch (e: Exception) {
            // Not JSON at all — usually a proxy/CDN error page or a wrong base URL
            throw IOException("License server returned HTTP $status with a non-JSON body. Check the API base URL")
        }
        if (probe.has("p") && probe.has("t") && probe.has("s")) return crypto.decrypt(raw)
        if (status >= 400 && !probe.has("success")) throw IOException("License server returned HTTP $status")
        // This endpoint encrypts every reply once it has checked the request: a plain
        // success can only come from something that is not the license server
        if (sealedEndpoint && probe.optBoolean("success", false))
            throw PWFSecurityError("The license server's reply was not encrypted, so it cannot be trusted")
        return probe // plain server response (its own success/error_code shape)
    }

    private class Reply(val status: Int, val body: String?)

    // PWF-REPLY-V2: the server's RSA-SHA256 signature over this request and this reply
    private fun signatureValid(material: String, signature: String): Boolean = try {
        val key = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(SERVER_PUBLIC_KEY)))
        Signature.getInstance("SHA256withRSA").run {
            initVerify(key)
            update(material.toByteArray(Charsets.UTF_8))
            verify(Base64.getDecoder().decode(signature))
        }
    } catch (e: Exception) {
        false
    }

    private fun sha256Hex(data: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }

    // One HTTPS request with HttpURLConnection (Android has no java.net.http). A fresh nonce goes
    // out with it, and only a reply the server signed for that nonce, this request and this exact
    // body counts (anything else throws PWFSecurityError). Redirects are not followed
    private fun send(method: String, endpoint: String, body: String?, headers: Map<String, String>): Reply {
        val nonce = ByteArray(32).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        val url = URL(baseUrl + endpoint)
        val c = url.openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.setRequestProperty("Accept-Encoding", "identity")
            c.connectTimeout = 15_000
            c.readTimeout = 15_000
            c.useCaches = false
            c.instanceFollowRedirects = false
            c.setRequestProperty("X-App-Secret", appSecret)
            c.setRequestProperty("X-PWF-Nonce", nonce)
            c.setRequestProperty("X-PWF-Reply-Version", "2")
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (body != null) {
                c.doOutput = true
                val payload = body.toByteArray(Charsets.UTF_8)
                c.setFixedLengthStreamingMode(payload.size)
                c.outputStream.use { it.write(payload) }
            }
            val status = c.responseCode
            val stream = if (status >= 400) c.errorStream else c.inputStream
            val limit = if (endpoint == "/api/auth/resource.php") 24 * 1024 * 1024 else 2 * 1024 * 1024
            val reply = stream?.use { readBounded(it, limit) } ?: ByteArray(0)
            val sig = c.getHeaderField("X-PWF-Signature").orEmpty()
            if (sig.isEmpty()) throw PWFSecurityError("The license server's reply is not signed, so it cannot be trusted")
            // PWF-REPLY-V2 also binds the query string, the Authorization header and the app secret this request carried
            val material = listOf("PWF-REPLY-V2", nonce, method, url.path,
                sha256Hex((url.query ?: "").toByteArray(Charsets.UTF_8)),
                sha256Hex(headers["Authorization"].orEmpty().toByteArray(Charsets.UTF_8)),
                sha256Hex(appSecret.toByteArray(Charsets.UTF_8)),
                sha256Hex((body ?: "").toByteArray(Charsets.UTF_8)), status.toString(), sha256Hex(reply)).joinToString("\n")
            if (!signatureValid(material, sig))
                throw PWFSecurityError("The license server's reply has a wrong signature, so it cannot be trusted")
            return Reply(status, String(reply, Charsets.UTF_8))
        } finally {
            c.disconnect()
        }
    }

    // Retry a POST only when DNS or connection setup failed before any write.
    // Once a request might have reached the server, replaying it could consume a second key.
    private fun canRetry(method: String, e: IOException) =
        e !is SocketTimeoutException && (method == "GET" || e is java.net.UnknownHostException || e is java.net.ConnectException)

    private fun sendWithRetry(method: String, endpoint: String, body: String?, headers: Map<String, String>): Reply {
        try {
            return send(method, endpoint, body, headers)
        } catch (e: IOException) {
            if (!canRetry(method, e)) throw e
            Thread.sleep(300)
        }
        try {
            return send(method, endpoint, body, headers)
        } catch (e: IOException) {
            // Still no reply: the name may be blocked on this network. Same server, second name
            if (baseUrl != BASE_URL || !canRetry(method, e)) throw e
            baseUrl = BACKUP_URL
            return send(method, endpoint, body, headers)
        }
    }

    // Encrypt the request, send it, and hand the reply to parseReply
    private fun post(endpoint: String, body: JSONObject): JSONObject {
        val r = sendWithRetry("POST", endpoint, crypto.encrypt(body), mapOf("Content-Type" to "application/json"))
        return parseReply(r.body, r.status)
    }

    // login.php also activates the key on first use — no separate activate call
    fun login(licenseKey: String): JSONObject {
        val result = post("/api/auth/login.php", JSONObject()
            .put("license_key", licenseKey)
            .put("hwid", getHWID()))
        if (result.optBoolean("success", false)) {
            begin(result, licenseKey)
        }
        return result
    }

    // Lightweight status + feature-map check WITHOUT opening a session
    // (no device seat is consumed) — handy before the user logs in
    fun checkKey(licenseKey: String): JSONObject =
        post("/api/auth/check-key.php", JSONObject().put("license_key", licenseKey))

    fun heartbeat(): JSONObject? {
        val sid = sessionId ?: return null
        return post("/api/auth/heartbeat.php", JSONObject()
            .put("session_id", sid)
            .put("license_key", licenseKey))
    }

    // Blocking loop (run it on a background thread). Pings on the server interval and
    // REACTS to the kill switch: a ban / pause / expire / HWID-reset / revoke makes the
    // next heartbeat return success=false, and we call onRevoked(code, message) then stop.
    // onBeat (optional) hears every answered beat, e.g. to show "last check-in" in your app.
    // Both run on the heartbeat thread: switch to the main thread before touching the UI
    //
    // Only a success counts as an answer. MAX_HEARTBEAT_FAILURES beats in a row without one (no
    // reply, a reply the server did not sign, any other refusal) end the session with
    // NETWORK_LOST, and so do MAX_RATE_LIMITED_BEATS rate-limited beats in a row (people behind
    // one shared address meet that limit honestly, so it gets a larger budget); neither count
    // resets the other. The server drops the session anyway, so firewalling or faking this
    // domain must not leave a working app
    fun runHeartbeat(onBeat: ((JSONObject) -> Unit)? = null, onRevoked: (code: String, message: String) -> Unit) {
        val owner = sessionId ?: return
        var failures = 0
        var rateLimited = 0
        while (sessionId == owner) {
            try {
                Thread.sleep(heartbeatInterval * 1000L)
            } catch (e: InterruptedException) {
                return
            }
            val r = try { heartbeat() } catch (e: Exception) { null }   // no reply, or one the server did not sign
            if (sessionId != owner) return
            if (r != null && r.optBoolean("success", false)) {
                failures = 0
                rateLimited = 0
                onBeat?.invoke(r)
                continue
            }
            val code = r?.optString("error_code", "") ?: ""
            if (endsSession(code)) {
                sessionId = null
                licenseKey = null
                onRevoked(code, r?.optString("message", "") ?: "")
                return
            }
            if (code == "RATE_LIMITED") {
                if (++rateLimited < MAX_RATE_LIMITED_BEATS) continue
            } else if (++failures < MAX_HEARTBEAT_FAILURES) {
                continue                                                 // transient — retry next tick
            }
            sessionId = null
            licenseKey = null
            onRevoked(if (code == "CLOCK_SKEW") code else "NETWORK_LOST", "Cannot reach the license server. Please check your connection and sign in again")
            return
        }
    }

    // GET whose RESPONSE is enveloped. Pass the license key for Bearer endpoints
    private fun get(endpoint: String, bearerKey: String?): JSONObject {
        val h = if (bearerKey.isNullOrEmpty()) emptyMap() else mapOf("Authorization" to "Bearer " + bearerKey)
        val r = sendWithRetry("GET", endpoint, null, h)
        return parseReply(r.body, r.status)
    }

    // POST plain JSON — endpoints that do NOT speak the envelope (signed all the same)
    private fun postPlain(endpoint: String, body: JSONObject): JSONObject {
        val r = sendWithRetry("POST", endpoint, body.toString(), mapOf("Content-Type" to "application/json"))
        return parseReply(r.body, r.status, false)
    }

    // App metadata + social links + server "what's new" (name, version, download URL, maintenance flags)
    fun getAppInfo(): JSONObject {
        return get("/api/app/info.php", null)
    }

    // Remote texts for THIS license (per-key overrides win over app defaults). Key rides in Authorization: Bearer
    fun getTexts(): JSONObject {
        return get("/api/app/text.php", licenseKey)
    }

    // Fetch the active promo / announcement slides configured for this app
    fun getSlides(): JSONObject {
        return post("/api/app/slides.php", JSONObject().put("action", "get_slides"))
    }

    // Ask for a newer build on the stable channel. Returns update_available + version/sha256/download_url
    fun checkUpdate(currentVersion: String): JSONObject {
        return post("/api/update/check.php", JSONObject().put("v", currentVersion).put("channel", "stable").put("hwid", getHWID()).put("license_key", licenseKey.orEmpty()))
    }

    // Count a click on one of the app's social links (feeds the panel engagement stats)
    fun trackSocialClick(linkId: Int): JSONObject {
        return post("/api/app/social-click.php", JSONObject().put("link_id", linkId))
    }

    // Add an add-on key on the signed-in session: the add-on is theirs at once. Returns addon + addons (ADDON_KEY_NOT_FOUND / ADDON_KEY_USED / ADDON_UNAVAILABLE)
    fun redeemAddon(addonKey: String): JSONObject {
        return post("/api/auth/redeem-addon.php", JSONObject().put("session_id", checkNotNull(sessionId)).put("addon_key", addonKey))
    }

    // The add-ons the signed-in customer has: addons[] with code, name, expires_at. Sign-in and every heartbeat send them too
    fun getAddons(): JSONObject {
        return post("/api/auth/addons.php", JSONObject().put("session_id", checkNotNull(sessionId)))
    }

    // Mint a free trial key for this device. Off unless the owner enabled trials (else TRIAL_DISABLED / TRIAL_USED / TRIAL_LIMIT)
    fun createTrial(): JSONObject {
        return postPlain("/api/auth/trial.php", JSONObject().put("hwid", getHWID()))
    }

    fun moveLicense(key: String): JSONObject {
        check(sessionId == null)
        require(key.isNotBlank())
        return postPlain("/api/customer/reset-hwid.php",
            JSONObject().put("key", key.trim()).put("reason", "Android device move"))
    }

    fun resource(name: String): JSONObject =
        post("/api/auth/resource.php", JSONObject().put("session_id", checkNotNull(sessionId)).put("name", name))

    // Queue an HWID-reset request for admin review (the reply is deliberately identical whether or not the key exists)
    @Deprecated("Use moveLicense for self-service or open the customer portal for review.")
    fun requestHwidReset(reason: String): JSONObject {
        return postPlain("/api/auth/request-hwid-reset.php", JSONObject().put("license_key", licenseKey).put("reason", reason))
    }

    // Create an end-user account. Only works while the owner has user accounts switched on for this app
    fun registerAccount(username: String, password: String, email: String): JSONObject {
        return postPlain("/api/auth/account-register.php", JSONObject().put("username", username).put("password", password).put("email", email))
    }

    // Sign an account in and open a session bound to this machine. Start the heartbeat afterwards, exactly as after a key login — the kill switch works the same way
    fun loginAccount(username: String, password: String): JSONObject {
        val result = postPlain("/api/auth/account-login.php", JSONObject().put("username", username).put("password", password).put("hwid", getHWID()))
        if (result.optBoolean("success", false)) {
            begin(result, (result.opt("license_key") as? String)?.takeIf { it.isNotBlank() })
        }
        return result
    }

    // Change an end-user account password. The current password is required — this is not an admin reset
    fun changeAccountPassword(username: String, currentPassword: String, newPassword: String): JSONObject {
        return postPlain("/api/auth/change-password.php", JSONObject().put("username", username).put("current_password", currentPassword).put("new_password", newPassword))
    }

    fun logout(): JSONObject? {
        val sid = sessionId ?: return null
        val key = licenseKey
        sessionId = null
        licenseKey = null
        return post("/api/auth/logout.php", JSONObject()
            .put("session_id", sid)
            .put("license_key", key))
    }

    companion object {
        private const val MAX_HEARTBEAT_FAILURES = 3
        private const val MAX_RATE_LIMITED_BEATS = 10
        private const val BASE_URL = "https://pwfauth.com"
        // The license server signs every reply with the private half of this key (PWF-REPLY-V2),
        // here as its X.509 SubjectPublicKeyInfo in base64. A reply without a valid signature for
        // this very request never counts, so a proxy, a hosts-file redirect or a fake server
        // cannot answer for the server, even with the app secret
        private const val SERVER_PUBLIC_KEY = "MIIBojANBgkqhkiG9w0BAQEFAAOCAY8AMIIBigKCAYEArJgpZLCvg6z08gEFN4l/x0FiSYQTsuff7bpb5BHFl7/263J0GOk4YCyt+kXftiURGN4J96KZ4ktAV2tgbu5pD0LrUa97YLOOkDYIepzbYeSgL8CMQIiDkP86XEp/q2wC7y8weqyRV4fUV8SFNZ3MgzwRI+aJxYyJGsPheK7Olq2HD5Dx+idjAz8PEbxLWqbNHnS2PdiZ34jC8darQqKIEW65oBeE6ihulLLDqn1miV8tiEjorROyaCE3oScHzyHB7ZPH2YWcW7vYjgk9ED93zy3/DrAwyfyWfK2jvb231OFI5+OWKR7XsErlOm3xgAwUkcN3kLxi5/tIbkq3bFOmOJEr0hWO/nmUmlyCnBA400xjwEUajXmwILugv5QlLkhKtK31upMTTA9XEloerHyCN4NUGx3+4NqNP07cFkTcH1PpinFRp/iVHLX6M2Zabd+V0rynn2X9STtWmRrKPMMBAGV+hS8RMg4oliIqmf8FKooQ3HGaL7EoV4n0wgzXG4v9AgMBAAE="
        // The same license server under a second name, used when the first gives no reply at all
        // (some networks block it: Etisalat in the UAE). The client stays on it once used
        private const val BACKUP_URL = "https://pwfauth.net"

        /**
         * This phone's id: ANDROID_ID, hashed with your app's package so the raw id never leaves the phone.
         * It stays the same for your app on this phone, also after a reinstall signed with the same key;
         * a factory reset makes a new one. Without it (very rare) a random id kept in your app's storage
         */
        @SuppressLint("HardwareIds")
        fun androidHwid(context: Context): String {
            val app = context.applicationContext
            var id = Settings.Secure.getString(app.contentResolver, Settings.Secure.ANDROID_ID)
            if (id.isNullOrBlank() || id == "9774d56d682e549c") {   // the id some old emulators share
                val prefs = app.getSharedPreferences("pwfauth", Context.MODE_PRIVATE)
                id = prefs.getString("device_id", null) ?: UUID.randomUUID().toString().also {
                    val generated = it
                    prefs.edit { putString("device_id", generated) }
                }
            }
            val hash = CryptoEnvelope.sha256("pwfauth:" + id + ":" + app.packageName).joinToString("") { "%02x".format(it) }
            return "android-" + hash.take(32)
        }
    }
}
