package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class SpeechBatch178Test {
    private var revision=3L
    private var live=true
    private var checks=0
    private val sent=mutableListOf<Byte>()
    private val out=SpeechBatch178({revision},{++checks;live}){ sent.add(it.first()) }
    @Test fun smallBatchesCheckAFullWindowBeforeOutputAndFlushLastFrame() {
        repeat(5) { out.offer(byteArrayOf(it.toByte())) }
        assertTrue(sent.isEmpty())
        out.offer(byteArrayOf(5))
        assertEquals(1,checks)
        out.offer(byteArrayOf(6))
        out.flush()
        assertEquals((0..6).map { it.toByte() },sent)
        assertEquals(2,checks)
    }
    @Test fun changedWindowOrRevocationRetiresUnsentFrames() {
        val pcm=byteArrayOf(1)
        out.offer(pcm)
        revision++
        assertThrows(IllegalStateException::class.java) { out.flush() }
        assertEquals(0,pcm.first().toInt())
        assertThrows(IllegalStateException::class.java) { out.offer(byteArrayOf(2)) }
        val denied=SpeechBatch178({revision},{false}){ fail() }
        denied.offer(byteArrayOf(4))
        assertThrows(IllegalStateException::class.java) { denied.flush() }
        assertTrue(sent.isEmpty())
    }
    @Test fun stopDuringBurstDiscardsRemainderAndNeverReplays() {
        val guarded=SpeechBatch178({revision},{true}){ sent.add(it.first());revision++ }
        repeat(4){guarded.offer(byteArrayOf(7))}
        assertThrows(IllegalStateException::class.java) {guarded.flush()}
        assertEquals(listOf(7.toByte()),sent)
        assertThrows(IllegalStateException::class.java) {guarded.flush()}
    }
}
