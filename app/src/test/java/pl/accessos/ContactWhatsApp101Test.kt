package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class ContactWhatsApp101Test {
    private val first = "3987d043d10aefaf5a8710b3671418fe57e0e19b653c9df82558feb5ffce5d44"
    private val second = "fb920d381bee1b2093f27dc8f13d994da629dc91887d0529b35c9a2dc4f4a6c2"
    private val unknown = "ab".repeat(32)

    @Test fun trustsOnlyTheExactConsumerPackageAndEitherPublishedCurrentSigner() {
        assertEquals(first, WhatsAppSigner101.approve("com.whatsapp", listOf(first)))
        assertEquals(second, WhatsAppSigner101.approve("com.whatsapp", listOf(second)))
        assertNull(WhatsAppSigner101.approve("com.whatsapp.w4b", listOf(first)))
        assertNull(WhatsAppSigner101.approve("com.whatsapp.clone", listOf(first)))
    }

    @Test fun failsClosedForAReplacementMissingSignerOrMultipleSigners() {
        assertNull(WhatsAppSigner101.approve("com.whatsapp", listOf(unknown)))
        assertNull(WhatsAppSigner101.approve("com.whatsapp", emptyList()))
        assertNull(WhatsAppSigner101.approve("com.whatsapp", listOf(first, unknown)))
        assertNull(WhatsAppSigner101.approve("com.whatsapp", listOf(first, second)))
        assertNull(WhatsAppSigner101.approve("com.whatsapp", listOf(first.dropLast(1))))
    }

    @Test fun currentCertificateDigestUsesTheFullBinarySha256() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            WhatsAppSigner101.digest("abc".toByteArray()))
    }
}
