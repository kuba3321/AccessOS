package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class VisualReceiptTest {
    private val v = View60("app", 8, 41, 360, 640, emptyList())
    private val frame = Photo60(v, byteArrayOf(1,2), "image")
    private val action = Move60("tap")
    private fun receipt() = VisualReceipt(frame,action,4,100L)

    @Test fun acceptanceAloneCannotStartVerificationAndCancellationIsFinal(){
        val proof = receipt()
        assertFalse(proof.begin())
        assertFalse(proof.complete(false,300))
        assertFalse(proof.complete(true,320))
        assertFalse(proof.begin())
        assertTrue(frame.jpeg.all { it.toInt()==0 })
    }

    @Test fun singleCompletionThenOneFreshCheckAndNoLaterAccess(){
        val proof=receipt()
        assertTrue(proof.complete(true,420))
        assertFalse(proof.timeout())
        assertTrue(proof.begin())
        assertFalse(proof.begin())
        assertTrue(proof.matches(4,frame,v.copy(revision=43)))
        assertFalse(proof.matches(4,frame,v.copy(revision=40)))
        assertFalse(proof.matches(4,frame,v.copy(window=4)))
        assertFalse(proof.matches(4,frame,v.copy(window162=Box60(0,128,360,768))))
        assertFalse(proof.matches(4,frame,v.copy(pkg="another")))
        assertFalse(proof.matches(4,frame.copy(),v))
        assertFalse(proof.matches(5,frame,v))
        proof.close()
        assertFalse(proof.matches(4,frame,v))
        assertTrue(frame.jpeg.all { it.toInt()==0 })
    }

    @Test fun lostCallbackLateCallbackOrStopCannotReopen(){
        val missing=receipt()
        assertTrue(missing.timeout())
        assertFalse(missing.complete(true,300))
        assertFalse(receipt().complete(true,2500))
        val stop=receipt()
        stop.close()
        assertFalse(stop.complete(true,310))
    }
}
