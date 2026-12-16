package com.pwfauth.demo

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.util.Base64

class SessionTest {
    private val secret = "a".repeat(64)

    private fun reply() = JSONObject().put("success", true).put("session_id", "private-session")
        .put("user", JSONObject().put("license_key", "private-key").put("support_id", "01234567")
            .put("expires_at", JSONObject.NULL))

    @Test fun sessionOperationsRefuseMissingCredentialsLocally() {
        val client = PWFLicense("example-device", secret)
        assertThrows(IllegalStateException::class.java) { client.resource("notes.txt") }
        assertThrows(IllegalStateException::class.java) { client.redeemAddon("example") }
        assertThrows(IllegalStateException::class.java) { client.getAddons() }
        assertThrows(IllegalArgumentException::class.java) { client.moveLicense(" ") }
        assertNull(client.logout())
        assertNull(client.heartbeat())
    }

    @Test fun secretMustBeExactly64HexCharacters() {
        assertTrue(validSecret(secret))
        listOf("", secret + "0", "0".repeat(63), "g".repeat(64)).forEach { assertFalse(validSecret(it)) }
    }

    @Test fun missingSessionCannotOpenDashboard() {
        listOf("", " ", "null", JSONObject.NULL, 123).forEach {
            assertThrows(PWFSecurityError::class.java) { sessionInfo(reply().put("session_id", it), null) }
        }
        assertThrows(PWFSecurityError::class.java) { requiredSession(reply().put("user", JSONObject.NULL)) }
        assertThrows(PWFSecurityError::class.java) { requiredSession(reply().put("success", false)) }
    }

    @Test fun noCredentialsInPresentationState() {
        val info = sessionInfo(reply(), null)
        assertFalse(info.toString().contains("private-"))
        assertEquals("01234567", info.supportId)
        assertNull(info.username)
        assertEquals("Customer account", sessionInfo(reply(), "alice").plan)
    }

    @Test fun onlyEightDigitsForSupport() {
        listOf("abcdefgh", "1234567", "123456789", "1234567\n", "12345678x", JSONObject.NULL).forEach {
            val r = reply()
            r.getJSONObject("user").put("support_id", it)
            assertNull(sessionInfo(r, null).supportId)
        }
    }

    @Test fun unknownExpiryIsNotLifetime() {
        val r = reply()
        assertEquals("Lifetime", remaining(sessionInfo(r, null), 0))
        r.getJSONObject("user").remove("expires_at")
        assertEquals("Unavailable", remaining(sessionInfo(r, null), 0))
    }

    @Test fun countdownUsesUtc() {
        val now = Instant.parse("2026-03-03T00:00:00Z").toEpochMilli()
        val info = sessionInfo(reply(), null).copy(expiry = "2026-03-04 01:00:00")
        assertEquals("1d 1h left", remaining(info, now))
        assertEquals("Expired", remaining(info, now + 90_000_000))
        assertEquals("Under a minute", remaining(info, now + 89_999_999))
    }

    @Test fun revokedOrOutdatedSessionClosesImmediately() {
        listOf("CLIENT_TOO_OLD","PAUSED","BANNED","HWID_RESET","SESSION_REVOKED","EXPIRED","SESSION_MISMATCH")
            .forEach { assertTrue(endsSession(it)) }
        assertFalse(endsSession("RATE_LIMITED"))
        assertTrue(reason("CLIENT_TOO_OLD").contains("latest"))
        assertFalse(reason("private-error").contains("private-error"))
    }

    @Test fun addonRefreshHandlesRemoval() {
        val response = JSONObject("""{"addons":[{"code":"studio","name":"Studio"},{"unexpected":true}]}""")
        assertEquals("studio", addons(response).single().code)
        assertTrue(addons(JSONObject("""{"addons":[]}""")).isEmpty())
    }

    private fun fileReply() = JSONObject().put("success",true).put("data",Base64.getEncoder().encodeToString("abc".toByteArray()))
        .put("sha256","ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")

    @Test fun downloadMustMatchDigest() {
        assertArrayEquals("abc".toByteArray(), verifiedBytes(fileReply()))
        assertThrows(PWFSecurityError::class.java) { verifiedBytes(fileReply().put("data","YWJk")) }
        assertThrows(PWFSecurityError::class.java) { verifiedBytes(fileReply().put("sha256","")) }
    }

    @Test fun invalidDownloadsCannotBeSaved() {
        assertThrows(PWFSecurityError::class.java) { verifiedBytes(fileReply().put("is_module",true)) }
        assertThrows(PWFSecurityError::class.java) { verifiedBytes(fileReply().put("data","!")) }
        assertThrows(PWFSecurityError::class.java) { verifiedBytes(fileReply().put("success",false)) }
    }

    @Test fun responseLimitAppliesDuringRead() {
        assertEquals(8192, readBounded(ByteArray(8192).inputStream(),8192).size)
        assertThrows(PWFSecurityError::class.java) { readBounded(ByteArray(8193).inputStream(),8192) }
    }

    @Test fun envelopeChecksAuthentication() {
        val crypto = CryptoEnvelope(secret)
        val message = crypto.encrypt(JSONObject().put("data","fixture"))
        assertEquals("fixture", crypto.decrypt(message).getString("data"))
        val altered = JSONObject(message).put("s","invalid").toString()
        assertThrows(SecurityException::class.java) { crypto.decrypt(altered) }
    }
}
