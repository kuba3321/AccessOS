package pl.accessos

import okhttp3.Protocol
import okhttp3.Response
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test

class GoogleAccount100Test {
    private val req = GoogleUserInfo100.request("synthetic")
    private fun subject(body: String, code: Int = 200, type: String = "application/json"): String? =
        Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(code).message("")
            .body(body.toResponseBody(type.toMediaType())).build().use(GoogleUserInfo100::subject)

    @Test fun noTokenInUrlAndOnlyUserinfoReceivesIt() {
        assertEquals("https://openidconnect.googleapis.com/v1/userinfo", req.url.toString())
        assertEquals("Bearer synthetic", req.header("Authorization"))
        assertTrue(req.cacheControl.noStore)
        assertEquals("GET", req.method)
        assertEquals("synthetic-subject", subject(" {\n \"sub\" : \"synthetic-subject\" } "))
    }

    @Test fun noEmailSubstitutionAmbiguityOrTruncationInTheProof() {
        val valid = """{"sub":"expected"}"""
        for (invalid in listOf(
            """{"email":"expected"}""", """{"sub":42}""", """{"sub":""}""",
            """{"sub":"expected","sub":"other"}""", """{"sub":"expected","email":"other"}""",
            """{"sub":"expected"""", "$valid {}", valid + " ".repeat(2048)
        )) assertNull(subject(invalid))
        for (code in listOf(206, 302, 401, 403, 429, 500)) assertNull(subject(valid, code))
        assertNull(subject(valid, type = "text/html"))
    }

    @Test fun disconnectAndAccountChangeCancelChecksEvenOffline() {
        val slot = GoogleSlot100()
        val first = slot.reset()
        var cancelled = 0
        lateinit var second: Epoch90.Lease
        val late = testLease100()
        assertNull(slot.bind(first) {
            assertTrue(slot.checking(first) { cancelled++ })
            second = slot.reset()
            late
        })
        assertFalse(first.current)
        assertEquals(1, cancelled)
        assertFalse(late.valid())
        assertNull(slot.lease())
        assertTrue(second.current)
        assertNull(slot.bind(second) {
            assertTrue(slot.checking(second) { cancelled++ })
            slot.cancel(second)
            null
        })
        assertEquals(2, cancelled)
        assertFalse(slot.checking(second) { cancelled++ })
        assertNull(slot.lease())
    }

    @Test fun lateCancellationCannotRetireAnotherAccount() {
        val slot = GoogleSlot100()
        val first = slot.reset()
        val old = testLease100()
        assertSame(old, slot.bind(first) { assertTrue(slot.checking(first) {}); old })
        val second = slot.reset()
        assertFalse(old.valid())
        val active = testLease100()
        assertSame(active, slot.bind(second) { assertTrue(slot.checking(second) {}); active })
        slot.cancel(first)
        assertSame(active, slot.lease())
        assertNull(slot.bind(second) { testLease100() })
        assertSame(active, slot.lease())
        active.revoke()
        assertNull(slot.lease())
        assertFalse(second.current)
    }

    @Test fun packageCertificateAndAccountPinMustAllBePresent() {
        val digest = "a".repeat(64)
        val client = GoogleClient100("test.agent", digest, "b".repeat(64))
        assertTrue(client.matches("test.agent", digest))
        assertFalse(client.matches("test.app", digest))
        assertFalse(client.matches("test.agent", "c".repeat(64)))
        assertFalse(GoogleClient100("test.agent", digest, "").matches("test.agent", digest))
        assertFalse(GoogleClient100("test.agent", "", digest).matches("test.agent", ""))
    }

    @Test fun unsuccessfulCheckCannotHoldTheCallOrBeRepeated() {
        val slot = GoogleSlot100()
        val first = slot.reset()
        var released = false
        assertNull(slot.bind(first) {
            assertTrue(slot.checking(first) { released = true })
            null
        })
        assertTrue(released)
        assertFalse(first.current)
        var contacted = false
        assertNull(slot.bind(first) { contacted = true; testLease100() })
        assertFalse(contacted)
        val second = slot.reset()
        assertNull(slot.bind(second) { throw java.io.IOException() })
        assertFalse(second.current)
    }
}
