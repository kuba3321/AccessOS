package pl.accessos

import java.io.ByteArrayOutputStream
import org.junit.Assert.*
import org.junit.Test

class PdfRead100Test {
    @Test fun unchangedFileCanAdvanceButSubstitutedBytesFailBeforeParsing() {
        val revision=PdfRevision101()
        val first=revision.snapshot(sample.inputStream(),ByteArrayOutputStream(),sample.size.toLong()) { true }
        assertNotNull(first)
        assertTrue(revision.accept(first))
        val other=sample.copyOf().apply { set(11,70) }
        assertFalse(revision.accept(revision.snapshot(other.inputStream(),ByteArrayOutputStream(),other.size.toLong()) { true }))
        assertTrue(revision.accept(revision.snapshot(sample.inputStream(),ByteArrayOutputStream(),sample.size.toLong()) { true }))
        assertFalse(revision.accept(revision.snapshot(sample.inputStream(),ByteArrayOutputStream(),sample.size.toLong()) { false }))
    }
    @Test fun exact32MiBLimitIsStreamedAndLargerFilesNeverRead() {
        val limit = 32 * 1024 * 1024
        val source = sample.copyOf(limit).inputStream()
        var written = 0
        val sink = object: java.io.OutputStream() {
            override fun write(b: Int) { written++ }
            override fun write(b: ByteArray, off: Int, len: Int) {
                assertTrue(len in 1..32768)
                written += len
            }
        }
        assertFalse(PdfPage100.copy(source,sink,limit+1L){true})
        assertEquals(limit,source.available())
        assertTrue(PdfPage100.copy(source,sink,limit.toLong()){true})
        assertEquals(limit,written)
    }

    private val sample = "%PDF-1.7\nsynthetic\n%%EOF".toByteArray()

    @Test fun exactReadOnlySnapshotMustMatchDeclaredLength() {
        val out = ByteArrayOutputStream()
        assertTrue(PdfPage100.copy(sample.inputStream(), out, sample.size.toLong()) { true })
        assertArrayEquals(sample, out.toByteArray())
        for (size in listOf(-1L, 0L, sample.size - 1L, sample.size + 1L, 33_554_433L)) {
            assertFalse(PdfPage100.copy(sample.inputStream(), ByteArrayOutputStream(), size) { true })
        }
        val invalid = sample.copyOf().apply { set(0, 0) }
        assertFalse(PdfPage100.copy(invalid.inputStream(), ByteArrayOutputStream(), sample.size.toLong()) { true })
    }

    @Test fun stopsCopyingBetweenBlocksWithoutPassingAPartialFile() {
        val large = sample.copyOf(256 * 1024)
        val out = ByteArrayOutputStream()
        assertFalse(PdfPage100.copy(large.inputStream(), out, large.size.toLong()) { out.size() == 0 })
        assertTrue(out.size() < large.size)
    }

    @Test fun aPageIsSelectedByItsOneBasedNumberWithoutFallback() {
        assertEquals(0, PdfPage100.index(1, 1))
        assertEquals(499, PdfPage100.index(500, 500))
        for ((requested, count) in listOf(0 to 1, -2 to 10, 4 to 3, 1 to 0, 1 to 501, 501 to 501)) {
            assertNull(PdfPage100.index(requested, count))
        }
    }

    @Test fun pageTextPreservesOrderAndPolishAndNeverSilentlyClips() {
        assertEquals("Łódź\n13 grudnia.", PdfPage100.text(sequenceOf("Łódź", "13 grudnia.")))
        val max = "ę".repeat(12_000)
        assertEquals(max, PdfPage100.text(sequenceOf(max)))
        assertNull(PdfPage100.text(sequenceOf(max + "a")))
        assertNull(PdfPage100.text(sequenceOf(max, "b")))
        assertNull(PdfPage100.text(emptySequence()))
        assertNull(PdfPage100.text(sequenceOf(" ", "\r\n")))
        for (s in listOf("poz\u0000ostałe", "zmiana\u202Etreści", "a\uD800b")) {
            assertNull(PdfPage100.text(sequenceOf(s)))
        }
    }

    @Test fun cancelledOrReplacedReadsCannotReachTheUser() {
        val device = Epoch90()
        var delivered = 0
        val first = PdfAttempt100(10, device.now()) { _, _ -> delivered++ }
        first.cancel()
        first.finish(11, "late", 3)
        val second = PdfAttempt100(10, device.now()) { _, _ -> delivered++ }
        device.advance()
        assertFalse(second.current(14))
        second.finish(14, "late", 3)
        assertEquals(0, delivered)
    }

    @Test fun onlyOneAnswerAndNoContentAfterDeadline() {
        val results = mutableListOf<Pair<String?, Int>>()
        fun attempt() = PdfAttempt100(1000, Epoch90().now()) { text, count -> results += text to count }
        val completed = attempt()
        completed.finish(10_999, "one", 4)
        completed.finish(10_999, "two", 4)
        attempt().finish(11_000, "late", 4)
        attempt().finish(999, "rollback", 4)
        attempt().finish(1001, null, 2)
        assertEquals(listOf("one" to 4, null to 0, null to 0, null to 0), results)
    }

    @Test fun stopInterruptsTheCurrentFileOperationOnce() {
        val attempt = PdfAttempt100(10, Epoch90().now()) { _, _ -> fail() }
        var interrupted = 0
        attempt.interrupt = { interrupted++ }
        attempt.cancel()
        attempt.cancel()
        assertEquals(1, interrupted)
        assertNull(attempt.interrupt)
    }
}
