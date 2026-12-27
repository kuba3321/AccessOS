package pl.accessos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Listen181Test {
    private val recipient = Recipient70.parse("c3b468c883a1c9e464b1d9294edb958e415442372509f2bca9a4ed300b47f7f4.T3BlbkFJ.Z2xvYmFsbnk")
    private val scribe101 = mapOf("X-Mila-Recipient" to recipient.wire,
        "X-Mila-Features-Client" to "101", "X-Mila-Voice" to "stt101")
    private val owner106 = scribe101 + mapOf("X-Mila-Owner" to "106", "X-Mila-Client" to "96", "X-Mila-Agent" to "70")

    @Test fun onlyOwnerNavigationAddsTheOptionalListenHint() {
        val mic = OwnerProtocol106.Microphone { true }
        assertEquals(owner106, listenHeaders181(recipient, true, mic))
        assertEquals(owner106 + ("X-AccessOS-Listen" to "181"),
            listenHeaders181(recipient, true, mic, navigation = true))
    }

    @Test fun nonOwnerStreamsKeepTheirExistingHeadersEvenDuringNavigation() {
        for (navigation in listOf(false, true)) {
            assertEquals(scribe101, listenHeaders181(recipient, true, null, navigation))
            assertEquals(emptyMap<String, String>(), listenHeaders181(Recipient70.standard, true, null, navigation))
        }
    }

    @Test fun navigationCannotOverrideScribeConsentRecipientOrRevocation() {
        var current = true
        val mic = OwnerProtocol106.Microphone { current }
        assertTrue(runCatching { listenHeaders181(recipient, false, mic, navigation = true) }.isFailure)
        assertTrue(runCatching { listenHeaders181(Recipient70.standard, true, mic, navigation = true) }.isFailure)
        current = false
        assertTrue(runCatching { listenHeaders181(recipient, true, mic, navigation = true) }.isFailure)
        current = true
        assertTrue(runCatching { listenHeaders181(recipient, true, mic, navigation = true) }.isFailure)
    }
}
