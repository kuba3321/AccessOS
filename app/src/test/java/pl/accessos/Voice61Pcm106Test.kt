package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Voice61Pcm106Test {
    @Test fun queuedPauseStatusAndStopEachOwnOneFreshInput() {
        fun pcm(level:Int)=ShortArray(INPUT_RATE/2){level.toShort()}
        val pause=pcm(1100)
        val status=pcm(2200)
        val stop=pcm(3300)
        val unused=pcm(4400)
        var ready=-1
        val queue=QaQueue180(pause,listOf(status,stop,unused)) { index -> index==ready }
        val feed=Voice61Pcm106(queue)
        val gate=Voice61Gate(synthetic=true)
        val frame=ShortArray(INPUT_RATE/25)
        fun input(paused:Boolean)=requireNotNull(gate.arm(null,paused,feed.canResume178()))
        fun read(index:Int,level:Int,text:String):Voice61Turn {
            val armed=input(index>0)
            val recorder=feed.open(gate,armed)
            recorder.start()
            recorder.read(frame,0)
            assertNull(recorder.clipStartNanos178)
            assertTrue(frame.all { it.toInt()==0 })
            ready=index
            recorder.read(frame,0)
            val stamp=requireNotNull(recorder.clipStartNanos178)
            ready=index+1
            recorder.read(frame,0)
            assertTrue(frame.all { it.toInt()==level })
            assertEquals(stamp,requireNotNull(recorder.clipStartNanos178))
            recorder.close()
            assertTrue(gate.detect(armed))
            ready=-1
            // Model only the transcript boundary here. No microphone or ASR.
            return requireNotNull(gate.finish(armed,text))
        }
        assertNull(gate.arm(null,true,feed.canResume178()))
        assertEquals("pause",gate.resolve(read(0,1100,"pauza"),"pause"))
        assertNull(gate.arm("pending",true,feed.canResume178()))
        assertEquals("status",gate.resolve(read(1,2200,"czy nadal czekasz"),"status"))
        val last=read(2,3300,"STOP!")
        assertTrue(last.paused && emergencyVoice61(last.text))
        gate.close()
        queue.close()
        assertFalse(feed.canResume178())
        assertNull(gate.resolve(last,"resume"))
        ready=3
        assertNull(queue.resume178())
        for(clip in listOf(pause,status,stop,unused))assertTrue(clip.all { it.toInt()==0 })
    }

    @Test fun queuedClipsAreBoundedDistinctAndNeverReissuedOnTheSamePausedInput() {
        val a=ShortArray(INPUT_RATE/2){100}
        val b=ShortArray(INPUT_RATE/2){200}
        val c=ShortArray(INPUT_RATE/2){300}
        assertThrows(IllegalArgumentException::class.java) { QaQueue180(a,emptyList()){true} }
        assertThrows(IllegalArgumentException::class.java) { QaQueue180(a,listOf(a)){true} }
        assertThrows(IllegalArgumentException::class.java) { QaQueue180(a,listOf(a.copyOf())){true} }
        assertThrows(IllegalArgumentException::class.java) {
            QaQueue180(a,List(4){i->ShortArray(INPUT_RATE/2){i.toShort()}}){true}
        }
        val queue=QaQueue180(a,listOf(b,c)){true}
        val feed=Voice61Pcm106(queue)
        val gate=Voice61Gate(synthetic=true)
        fun read(armed:Voice61Gate.Input,level:Int) {
            val stream=feed.open(gate,armed)
            stream.start()
            val frame=ShortArray(INPUT_RATE/25)
            stream.read(frame,0)
            assertTrue(frame.all { it.toInt()==level })
            stream.close()
        }
        read(requireNotNull(gate.arm(null,false)),100)
        val paused=requireNotNull(gate.arm(null,true,feed.canResume178()))
        read(paused,200)
        read(paused,0)
        read(requireNotNull(gate.arm(null,false)),0)
        read(requireNotNull(gate.arm(null,true,feed.canResume178())),300)
        assertFalse(feed.canResume178())
        queue.close()
    }

    @Test fun stopWhileWaitingForTheNextClipDropsTheUnreleasedAudio() {
        val first=ShortArray(INPUT_RATE/2){100}
        val paused=ShortArray(INPUT_RATE/2){200}
        lateinit var queue:QaQueue180
        queue=QaQueue180(first,listOf(paused)) { index ->
            if(index==1)queue.close()
            true
        }
        assertSame(first,queue.invoke())
        first.fill(0)
        assertNull(queue.resume178())
        assertTrue(paused.all { it.toInt()==0 })
        assertFalse(queue.hasPaused())
    }

    @Test fun restrictedToThePinnedQaEmulatorWithNoRecordingPermission() {
        fun allowed(build:String="mobileQa",pkg:String="pl.accessos.qa",hardware:String="ranchu",
                    sdk:Int=36,denied:Boolean=true,owner:Boolean=true,scribe:Boolean=true)=
            Voice61Pcm106.allowed(build,pkg,hardware,sdk,denied,owner,scribe)
        assertTrue(allowed())
        for(build in listOf("debug","pilot","release","mobileQaDebug"))assertFalse(allowed(build))
        assertFalse(allowed(pkg="pl.accessos.pilot"))
        assertFalse(allowed(hardware="other"))
        assertFalse(allowed(sdk=35))
        assertFalse(allowed(denied=false))
        assertFalse(allowed(owner=false))
        assertFalse(allowed(scribe=false))
    }

    @Test fun silenceUntilSuppliedThenOneClipAcrossAllWindowChanges() {
        var next:ShortArray?=null
        var calls=0
        val feed=Voice61Pcm106 { calls++; next }
        val first=feed.open()
        val frame=ShortArray(INPUT_RATE/25)
        first.start()
        first.read(frame,0)
        assertTrue(first.isolated && frame.all { it.toInt()==0 })
        assertNull(first.clipStartNanos178)
        val sample=ShortArray(INPUT_RATE){1111}
        next=sample
        val before=System.nanoTime()
        first.read(frame,0)
        val start=requireNotNull(first.clipStartNanos178)
        assertTrue(start-before>=0 && System.nanoTime()-start>=0)
        assertTrue(frame.all { it.toInt()==1111 })
        first.read(frame,0)
        assertEquals(start,requireNotNull(first.clipStartNanos178))
        first.halt()
        first.close()
        assertTrue(sample.all { it.toInt()==0 })
        next=ShortArray(INPUT_RATE){2222}
        val second=feed.open()
        second.start()
        second.read(frame,0)
        assertNull(second.clipStartNanos178)
        assertTrue(frame.all { it.toInt()==0 })
        assertEquals(2,calls)
        second.close()
    }

    @Test fun rejectedInputIsErasedAndWillNotBeRetried() {
        for(size in listOf(1,INPUT_RATE*16)) {
            var count=0
            val sample=ShortArray(size){100}
            val feed=Voice61Pcm106 { count++;sample }
            val first=feed.open()
            first.start()
            val frame=ShortArray(INPUT_RATE/25)
            assertTrue(runCatching{first.read(frame,0)}.isFailure)
            assertNull(first.clipStartNanos178)
            first.close()
            assertTrue(sample.all { it.toInt()==0 })
            val second=feed.open()
            second.start()
            second.read(frame,0)
            second.close()
            assertEquals(1,count)
            assertTrue(frame.all{it.toInt()==0})
        }
    }

    @Test fun noClipCanBeAssignedToAPromptOrResume() {
        val gate=Voice61Gate()
        assertFalse(Voice61Pcm106.accepts(null))
        assertFalse(Voice61Pcm106.accepts(gate.arm("pending",false)))
        assertTrue(gate.mute())
        assertFalse(Voice61Pcm106.accepts(gate.arm(null,true)))
        assertTrue(gate.mute())
        assertTrue(Voice61Pcm106.accepts(gate.arm(null,false)))
    }

    @Test fun aDelayedSampleWinsAgainstProgressButCannotConfirmAQuestion() {
        val gate=Voice61Gate(synthetic=true)
        val input=requireNotNull(gate.arm(null,false))
        repeat(40) { gate.checkedFrame(input) }
        val pcm=ShortArray(INPUT_RATE)
        pcm.fill(800,INPUT_RATE/2)
        val feed=Voice61Pcm106 {
            assertFalse(gate.holdWindow(progress=true))
            pcm
        }
        val clip=feed.open(gate,input)
        clip.start()
        val frame=ShortArray(INPUT_RATE/25)
        clip.read(frame,0)
        assertTrue(frame.all { it.toInt()==0 })
        // Even the silent prefix belongs to the new sample, not the idle input.
        assertNotNull(clip.clipStartNanos178)
        assertFalse(gate.holdWindow(progress=true))
        assertFalse(gate.consideringSpeech())
        assertTrue(gate.holdWindow())
        clip.close()
        assertTrue(pcm.all { it.toInt()==0 })
        assertNull(gate.arm("consent",false))
        assertFalse(gate.detect(input))
    }

    @Test fun aRetiredSyntheticWindowCannotPullTheNextSample() {
        val gate=Voice61Gate(synthetic=true)
        val old=requireNotNull(gate.arm(null,false))
        val feed=Voice61Pcm106 { error("stale pickup") }
        val input=feed.open(gate,old)
        input.start()
        assertTrue(gate.holdWindow())
        assertNotNull(gate.arm(null,false))
        val frame=ShortArray(INPUT_RATE/25) { 1 }
        input.read(frame,0)
        assertTrue(frame.all { it.toInt()==0 })
        input.close()
    }
}
