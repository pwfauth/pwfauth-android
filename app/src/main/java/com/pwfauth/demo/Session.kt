package com.pwfauth.demo

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.time.Instant
import java.util.Base64

internal fun validSecret(value: String) = value.matches(Regex("[a-fA-F0-9]{64}"))

internal fun requiredSession(reply: JSONObject): String {
    val id = reply.opt("session_id") as? String
    if (reply.opt("success") != true || id.isNullOrBlank() || id == "null" || reply.optJSONObject("user") == null)
        throw PWFSecurityError("Incomplete session")
    return id
}

internal fun readBounded(input: InputStream, limit: Int): ByteArray {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
        val n = input.read(buffer)
        if (n < 0) break
        if (n > limit - output.size()) throw PWFSecurityError("Reply too large")
        output.write(buffer, 0, n)
    }
    return output.toByteArray()
}

internal fun verifiedBytes(reply: JSONObject): ByteArray {
    if (reply.opt("success") != true || reply.optBoolean("is_module"))
        throw PWFSecurityError("Expected a file")
    val encoded = reply.opt("data") as? String ?: throw PWFSecurityError("Missing data")
    val bytes = try { Base64.getDecoder().decode(encoded) } catch (_: IllegalArgumentException) {
        throw PWFSecurityError("Invalid data")
    }
    val hash = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    if (!hash.equals(reply.optString("sha256"), ignoreCase = true)) throw PWFSecurityError("Wrong file hash")
    return bytes
}

internal fun endsSession(code: String) = code in setOf(
    "BANNED", "PAUSED", "EXPIRED", "HWID_RESET", "MAINTENANCE", "SESSION_REVOKED",
    "SESSION_EXPIRED", "SESSION_MISMATCH", "NETWORK_LOST", "CLIENT_TOO_OLD"
)

internal fun reason(code: String) = when (code) {
    "CLIENT_TOO_OLD" -> "Install the latest version of this app before signing in."
    "CLOCK_SKEW" -> "Check the date and time on your phone."
    "NETWORK_LOST" -> "Connection lost. Check your network and sign in again."
    "BANNED", "PAUSED", "EXPIRED" -> "Access is no longer active. Check your license in the customer portal."
    "SESSION_REVOKED", "SESSION_EXPIRED", "SESSION_MISMATCH", "HWID_RESET" -> "Your session ended. Sign in again."
    "MAINTENANCE" -> "The app is under maintenance. Please try again later."
    "INVALID_KEY", "KEY_NOT_FOUND" -> "Check the license key and try again."
    "INVALID_CREDENTIALS", "INVALID_PASSWORD" -> "Check your username and password."
    "DEVICE_LIMIT", "HWID_MISMATCH" -> "Review your devices or move your license to this phone."
    "SELF_RESET_DISABLED" -> "Self-service moves are off. Contact support through the customer portal."
    "RATE_LIMITED", "RESET_COOLDOWN" -> "Please wait before trying again. Device moves may have a cooldown."
    "USERNAME_TAKEN", "USERNAME_EXISTS" -> "Choose a different username."
    "KEY_REQUIRED" -> "This app requires a license to register. Contact the developer."
    "TRIAL_USED", "TRIAL_LIMIT", "TRIAL_DISABLED" -> "A trial is unavailable for this app or device."
    "NOT_FOUND", "RESOURCE_NOT_FOUND" -> "Check the file name and your access to it."
    "ADDON_KEY_USED", "ADDON_KEY_NOT_FOUND", "ADDON_UNAVAILABLE" -> "Check the add-on key and make sure it is unused."
    else -> "Request declined. Check your details or contact the app developer."
}

data class Addon(val name: String, val code: String, val expiry: String)

internal fun addons(reply: JSONObject): List<Addon> {
    val list = reply.optJSONArray("addons") ?: return emptyList()
    return (0 until list.length()).mapNotNull { i ->
        val item = list.optJSONObject(i) ?: return@mapNotNull null
        val code = item.opt("code") as? String ?: return@mapNotNull null
        Addon((item.opt("name") as? String).orEmpty().ifBlank { code }, code,
            (item.opt("expires_at") as? String).orEmpty())
    }
}

// Only presentation data belongs here. Session credentials stay in PWFLicense.
data class SessionInfo(
    val username: String?,
    val appName: String,
    val plan: String,
    val expiry: String?,
    val days: Int?,
    val supportId: String?,
    val signedInAt: Long,
    val message: String,
)

internal fun sessionInfo(reply: JSONObject, account: String?): SessionInfo {
    requiredSession(reply)
    val user = reply.getJSONObject("user")
    val app = reply.optJSONObject("app")
    val expiry = when (val value = user.opt("expires_at")) {
        null -> "Unavailable"
        JSONObject.NULL -> null
        is String -> value.ifBlank { "Unavailable" }
        else -> "Unavailable"
    }
    val type = (user.opt("key_type") as? String).orEmpty()
    val duration = user.optInt("duration", 0)
    val plan = when {
        account != null -> "Customer account"
        type.isBlank() -> "License key"
        duration > 0 && type in listOf("days","hours","months","years") -> "$duration $type"
        else -> type.replaceFirstChar { it.uppercase() }
    }
    return SessionInfo(account, (app?.opt("name") as? String).orEmpty().ifBlank { "My license" }, plan, expiry,
        user.optInt("days_remaining", -1).takeIf { it >= 0 },
        (user.opt("support_id") as? String)?.takeIf { it.matches(Regex("[0-9]{8}")) },
        System.currentTimeMillis(), (app?.opt("message") as? String).orEmpty())
}

internal fun remaining(s: SessionInfo, now: Long): String {
    val expiry = s.expiry ?: return "Lifetime"
    val stamp = expiry.trim().replace(' ', 'T')
    val end = runCatching { Instant.parse(if (stamp.length == 19) stamp + "Z" else stamp).toEpochMilli() }.getOrNull()
        ?: return s.days?.let { "$it days left" } ?: "Unavailable"
    val minutes = (end - now) / 60000
    return when {
        end <= now -> "Expired"
        minutes < 1 -> "Under a minute"
        minutes < 60 -> "$minutes min left"
        minutes < 1440 -> "${minutes / 60}h ${minutes % 60}m left"
        else -> "${minutes / 1440}d ${minutes / 60 % 24}h left"
    }
}
