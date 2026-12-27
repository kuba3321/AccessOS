package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Voice61Session178Test {
    @Test fun onlyTheQaPairDefersUntilTheCurrentReadIsWaiting() {
        val source=object:QaResume178 {
            override fun invoke():ShortArray?=error("the panel must not consume PCM")
            override fun resume178():ShortArray?=error("the panel cannot resume")
        }
        val pair=Voice61Pcm106(source)
        val single=Voice61Pcm106 { null }
        assertFalse(single.defer179("mobileQa"))
        for(build in listOf("pilot","release","debug"))assertFalse(pair.defer179(build))
        assertTrue(pair.defer179("mobileQa"))
        val gate=Voice61Gate(synthetic=true)
        val early=requireNotNull(gate.arm(null,false))
        assertFalse(pair.mayOpen179("mobileQa",early,false) { error("no read") })
        assertTrue(gate.mute())
        assertNull(gate.arm("pending",false))
        val fresh=requireNotNull(gate.arm(null,false))
        assertFalse(pair.mayOpen179("mobileQa",early,true) { early===fresh })
        assertFalse(pair.mayOpen179("mobileQa",Voice61Gate.Input("prompt",false),true) { true })
        assertFalse(pair.mayOpen179("mobileQa",Voice61Gate.Input(null,true),true) { true })
        assertFalse(pair.mayOpen179("mobileQa",fresh,true) { false })
        assertFalse(single.mayOpen179("mobileQa",fresh,true) { true })
        assertFalse(pair.mayOpen179("pilot",fresh,true) { true })
        assertTrue(pair.mayOpen179("mobileQa",fresh,true) { true })
    }

    @Test fun anOverlapMustPassTheSameWindowAndClaimBeforeOfferingText() {
        for(reason in listOf("private","stop","changed","denied","expired","approved")) {
            var now=0L
            var live=true
            var visible=true
            var pinned=true
            val window=VoiceWindow178({ visible },{ pinned })
            val claim=VoiceClaim171 { now }
            val gate=Voice61Gate()
            val turn=requireNotNull(gate.propose(requireNotNull(gate.beginPrompt()),"sprawdź ponownie"))
            var offered=0
            lateinit var result:(Boolean)->Unit
            window.inspect(claim,{ live },{ result=it },{ it() }) {
                if(it) {
                    offered++
                    assertEquals("unclear",gate.resolve(turn,"resume"))
                }
            }
            assertTrue(gate.blocked)
            assertEquals(0,offered)
            when(reason) {
                "private" -> visible=false
                "stop" -> { live=false; gate.close(); claim.cancel() }
                "changed" -> pinned=false
                "expired" -> now=5_000L
            }
            result(reason!="denied")
            result(true)
            assertEquals(if(reason=="approved")1 else 0,offered)
        }
    }

    @Test fun aLostWindowStopsTheNextPacketEvenWhenTheAppRemainsPublic() {
        var pinned=true
        val window=VoiceWindow178({true},{pinned})
        val cloud=CloudGate(frameAllowed={ window.visible { true } }) { true }
        val sent=mutableListOf<Int>()
        repeat(10) { i ->
            cloud.frame(800.0,false,byteArrayOf(i.toByte())) {
                sent+=it.single().toInt()
                pinned=false
            }
        }
        assertEquals(listOf(0),sent)
        assertFalse(window.visible { true })
        assertFalse(VoiceWindow178({false},{error("private")}).visible { true })
        assertFalse(VoiceWindow178({true},{error("stale")}).visible { true })
    }

    @Test fun theSecondFixtureIsExclusiveToOneFreshPausedRecorder() {
        val first=ShortArray(INPUT_RATE){1111}
        val second=ShortArray(INPUT_RATE){2222}
        var taken=0
        var resumed=0
        val feed=Voice61Pcm106(object:QaResume178 {
            override fun invoke()=first.also { taken++ }
            override fun resume178()=second.also { resumed++ }
        })
        val gate=Voice61Gate(synthetic=true)
        fun arm(paused:Boolean,pending:String?=null)=gate.arm(pending,paused,feed.canResume178())
        val frame=ShortArray(INPUT_RATE/25)
        fun use(input:Voice61Gate.Input,expected:Int) {
            var current=true
            val recorder=feed.open(gate,input) { current }
            recorder.start()
            recorder.read(frame,0)
            assertTrue(frame.all { it.toInt()==expected })
            if(input.paused) {
                assertFalse(feed.canResume178())
                // Consuming the one-shot supplier must not retire its live recorder.
                val start=requireNotNull(recorder.clipStartNanos178)
                repeat(2) {
                    recorder.read(frame,0)
                    assertEquals(start,requireNotNull(recorder.clipStartNanos178))
                    assertTrue(frame.all { it.toInt()==expected })
                }
                current=false
                assertThrows(IllegalStateException::class.java) { recorder.read(frame,0) }
                assertTrue(frame.all { it.toInt()==0 })
                assertTrue(second.all { it.toInt()==0 })
            }
            recorder.close()
            assertTrue(gate.mute())
        }
        assertNull(arm(true))
        use(requireNotNull(arm(false)),1111)
        assertNull(arm(true,"question"))
        assertNull(arm(false,"question"))
        use(requireNotNull(arm(false)),0)
        assertEquals(0,resumed)
        use(requireNotNull(arm(true)),2222)
        assertNull(arm(true))
        use(requireNotNull(arm(false)),0)
        assertTrue(first.all { it.toInt()==0 } && second.all { it.toInt()==0 })
        assertEquals(1,taken)
        assertEquals(1,resumed)
    }
}
