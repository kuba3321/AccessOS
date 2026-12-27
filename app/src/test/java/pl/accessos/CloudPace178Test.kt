package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class CloudPace178Test {
    private var time=0L
    private var live=true
    private var queued=0L
    private var onWait:()->Unit={}
    private val pace=CloudPace178(0L,{time},{time+=it; onWait()},{queued})
    private val sent=mutableListOf<Pair<Int,Long>>()
    private val gate=CloudGate(frameAllowed={live},beforeSend={time+=5000L; live})

    private fun frame(index:Int,level:Double):Boolean {
        pace.frame(gate.sending)
        return gate.frame(level,false,byteArrayOf(index.toByte())) {
            pace.checkFresh()
            sent.add((it[0].toInt() and 255) to time)
            pace.sent()
        }
    }

    @Test fun firstNavigationUploadRespectsTheWakeQueueEvenOnAFreshSocket() {
        pace.frame(false)
        time=4200L
        pace.sent(coldStart=true)
        repeat(40) { pace.frame(true) }
        assertEquals(6200L,time)
        pace.frame(true)
        assertEquals(6220L,time)
    }

    @Test fun wakingStartsWithFirstActualUploadEvenWhenBatchNeedsMoreFrames() {
        time=12_000L
        pace.frame(false)
        repeat(3) { pace.frame(true) }
        time+=500L
        pace.sent()
        pace.frame(true)
        assertEquals(12550L,time)
    }

    @Test fun fiveSecondInspectionAfterParkingKeepsTheWholeUtteranceAndItsEndpoint() {
        time=12_000L
        repeat(210) { i ->
            time=maxOf(time,12_000L+40L*i)
            val commit=frame(i,if(i in 3..185)900.0 else 0.0)
            assertEquals(i==209,commit)
        }
        assertEquals((0..209).toList(),sent.map { it.first })
        val first=sent.first().second
        assertEquals(17_200L,first)
        assertEquals(6,sent.count { it.second==first })
        assertTrue(sent.count { it.second-first<=2000L }<=46)
        assertTrue(sent.drop(5).zipWithNext().all { (a,b) -> b.second-a.second>=20L })
        assertTrue(sent.last().second-first<6000L)
    }

    @Test fun newQaRecordingHasItsOwnClockButCannotRestartTheSameTurn() {
        pace.frame(false)
        time=5000
        pace.qaClip178(40)
        pace.frame(false)
        time+=5100
        pace.checkFresh()
        assertThrows(IllegalStateException::class.java) { pace.qaClip178(40) }
        time+=701
        assertThrows(IllegalStateException::class.java) { pace.checkFresh() }
    }

    @Test fun realMicAndOldFramesCannotRenewTheirClock() {
        pace.frame(false)
        pace.sent()
        assertThrows(IllegalStateException::class.java) { pace.qaClip178(0) }
        time=6100
        assertThrows(IllegalStateException::class.java) { pace.checkFresh() }
    }

    @Test fun activeProviderCatchesUpWithoutDelayingOrdinaryFortyMillisecondFrames() {
        repeat(6) { frame(it,if(it>=3)900.0 else 0.0) }
        frame(6,900.0)
        assertEquals(20L,sent.last().second-sent.first().second)
        time+=40
        val before=time
        frame(7,900.0)
        assertEquals(before,time)
    }

    @Test fun permissionIsCheckedAfterWaitingAndRevocationDoesNotCommit() {
        repeat(6) { frame(it,if(it>=3)900.0 else 0.0) }
        val count=sent.size
        onWait={live=false}
        assertFalse(frame(6,900.0))
        assertFalse(live)
        live=true
        repeat(30) { assertFalse(frame(9,0.0)) }
        assertEquals(count,sent.size)
    }

    @Test fun blockedWriterOrUncertainRecorderHistoryFailsBeforeAnotherFrame() {
        repeat(6) { frame(it,if(it>=3)900.0 else 0.0) }
        queued=64_000L
        assertThrows(IllegalStateException::class.java) { frame(6,900.0) }
        assertEquals(6,sent.size)
        queued=0L
        time+=1000
        assertThrows(IllegalStateException::class.java) { frame(7,900.0) }
        assertEquals(6,sent.size)
    }
}
