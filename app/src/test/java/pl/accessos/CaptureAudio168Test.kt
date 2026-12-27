package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class CaptureAudio168Test {
    private val run = Any()
    private val label = Item60("n01","Przewodnik","TextView","",Box60(0,0,320,60),emptyList())
    private val view = View60("org.example.guide",4,9,360,760,listOf(label))

    @Test fun onlyCompletePublicOwnerHybridCanCheckTheVoiceSession() {
        val partial = view.copy(items=emptyList(),localOcrVeto=true,omitted161=listOf(label.box))
        val privateView = view.copy(items=listOf(label.copy(text="Kod weryfikacyjny")))
        for (blocked in listOf(
            CaptureAudio168(run,true,Access96.DEV,true,view),
            CaptureAudio168(run,true,Access96.OWNER,false,view),
            CaptureAudio168(run,true,Access96.OWNER,true,partial),
            CaptureAudio168(run,true,Access96.OWNER,true,privateView),
            CaptureAudio168(run,true,Access96.OWNER,true,view.copy(dialog=true)))) {
            assertFalse(blocked.current(run,true) { true })
        }
        val muted = CaptureAudio168(run,false,Access96.DEV,false,view)
        assertTrue(muted.current(run,false) { false })
        assertFalse(muted.current(run,true) { true })
        assertFalse(muted.current(run,false) { true })
    }

    @Test fun theOriginalCaptureAndRecheckCannotChangeControllerOrAudioMode() {
        for (loss in listOf("stop","replace","silent","denied","error")) {
            val gate = CaptureAudio168(run,true,Access96.OWNER,true,view)
            assertTrue(gate.current(run,true) { true })
            val active = when (loss) { "stop" -> null; "replace" -> Any(); else -> run }
            assertFalse(gate.current(active,loss!="silent") {
                if (loss=="error") error("withdrawn")
                loss!="denied"
            })
            assertFalse(gate.current(run,true) { true })
        }
    }

    @Test fun withdrawalDuringEncodingErasesTheFrameBeforeDelivery() {
        val gate = CaptureAudio168(run,true,Access96.OWNER,true,view)
        var consent = true
        val results = mutableListOf<Photo60?>()
        val shot = Shot60({ gate.current(run,true) { consent } }) { results.add(it) }
        assertTrue(shot.onResponse())
        val photo = Photo60(view,byteArrayOf(1,2),"local")
        consent = false
        shot.finish(photo)
        assertEquals(listOf<Photo60?>(null),results)
        assertArrayEquals(ByteArray(2),photo.jpeg)
    }
}
