package pl.accessos

import org.junit.Assert.*
import org.junit.Test

private const val READ = "https://www.googleapis.com/auth/gmail.messages.readonly"
private const val PIN = "067644e40a4db107a3cd91661402b632cefee26fe4ad33500b7b66a9e286f3ed"
private val scopes = listOf("openid", READ)
private fun grant(
    device: Epoch90 = Epoch90(), account: Epoch90 = Epoch90(),
    consent: Boolean = true, clock: () -> Long = { 10L }, allowed: () -> Boolean = { true }
) = GoogleLease100.Grant(PIN, device.now(), account.now(), consent, clock, allowed)

internal fun testLease100(token: String = "synthetic", allowed: () -> Boolean = { true }): GoogleLease100 =
    checkNotNull(grant(allowed = allowed).bind(token, scopes) { "synthetic-subject" })

class GoogleLease100Test {
    @Test fun onlyTheSameTokenCheckedByTheProviderIsExposed() {
        val attempt = grant()
        val lease = checkNotNull(attempt.bind("approved-token", scopes.reversed()) {
            if (it == "approved-token") "synthetic-subject" else null
        })
        assertTrue(lease.valid())
        assertEquals(14, lease.withToken { it.length })
        assertFalse(lease.toString().contains("approved-token"))
        assertNull(attempt.bind("late-token", scopes) { "synthetic-subject" })
    }

    @Test fun declinesBeforeContactingProviderForWiderOlderOrMissingGrants() {
        var requests = 0
        val check: (String) -> String = { requests++; "synthetic-subject" }
        for (invalid in listOf(listOf(READ), listOf("openid"), emptyList(), scopes + "openid",
            listOf("openid", Workspace92.READ), scopes + "https://www.googleapis.com/auth/gmail.send")) {
            assertNull(grant().bind("synthetic", invalid, check))
        }
        for (invalid in listOf(null, "", " ", "line\r\ninjection", "a".repeat(2049))) {
            assertNull(grant().bind(invalid, scopes, check))
        }
        assertNull(grant(consent = false).bind("synthetic", scopes, check))
        assertNull(grant(allowed = { false }).bind("synthetic", scopes, check))
        assertEquals(0, requests)
    }

    @Test fun providerFailureOrAccountMismatchBurnsTheAttempt() {
        for (received in listOf(null, "", "other", "Synthetic-subject", "$PIN")) {
            val attempt = grant()
            assertNull(attempt.bind("synthetic", scopes) { received })
            assertNull(attempt.bind("synthetic", scopes) { "synthetic-subject" })
        }
        assertNull(grant().bind("synthetic", scopes) { error("offline") })
    }

    @Test fun providerCannotOutliveDeviceAccountOrTwoMinuteChallenge() {
        val device = Epoch90()
        val account = Epoch90()
        var now = 0L
        fun begin() = grant(device, account, clock = { now })
        assertNull(begin().bind("synthetic", scopes) { device.advance(); "synthetic-subject" })
        assertNull(begin().bind("synthetic", scopes) { account.advance(); "synthetic-subject" })
        assertNull(begin().bind("synthetic", scopes) { now = 120_000L; "synthetic-subject" })
        val expired = begin()
        now += 120_000L
        var attempted = false
        assertNull(expired.bind("synthetic", scopes) { attempted = true; "synthetic-subject" })
        assertFalse(attempted)
    }

    @Test fun expiresAtFifteenMinutesAndNeverRecoversFromRollback() {
        var now = 100L
        fun fresh() = checkNotNull(grant(clock = { now }).bind("synthetic", scopes) { "synthetic-subject" })
        val lease = fresh()
        var cancelled = false
        lease.onRevoke { cancelled = true }
        now += 899_999L
        assertTrue(lease.valid())
        now++
        assertFalse(lease.valid())
        assertTrue(cancelled)
        now--
        assertFalse(lease.valid())
        val next = fresh()
        now--
        assertFalse(next.valid())
    }

    @Test fun revokedWorkCannotDeliverResultsOrResume() {
        val epoch = Epoch90()
        val lease = checkNotNull(grant(account = epoch).bind("synthetic", scopes) { "synthetic-subject" })
        assertThrows(IllegalStateException::class.java) {
            lease.withToken { epoch.advance(); "stale result" }
        }
        var called = false
        assertThrows(IllegalStateException::class.java) { lease.withToken { called = true } }
        assertFalse(called)
        var allowed = true
        val other = testLease100 { allowed }
        allowed = false
        assertFalse(other.valid())
        allowed = true
        assertFalse(other.valid())
    }

    @Test fun cancellationIsImmediateAndIndependentOfFailedListeners() {
        val lease = testLease100()
        val events = mutableListOf<String>()
        val finished: () -> Unit = { events.add("finished") }
        lease.onRevoke(finished)
        lease.forget(finished)
        lease.onRevoke { error("cancel failed") }
        lease.onRevoke { events.add("current") }
        lease.revoke()
        lease.revoke()
        lease.onRevoke { events.add("late") }
        assertEquals(listOf("current", "late"), events)
        assertFalse(lease.valid())
    }
}
