package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class ResultPlayback144Test {
    private val fragment = "Szlak biegnie wzdłuż jeziora."
    private class Input(val ready:()->Unit,val partial:(String)->Unit,val speech:()->Unit,val final:(String)->Unit,val error:()->Unit)
    private class Player(val text:String,val finish:(Boolean)->Unit)
    private class Fixture : MilaEar {
        val inputs = mutableListOf<Input>()
        val clips = mutableListOf<Player>()
        val results = mutableListOf<Boolean>()
        var active = false
        var echo: String? = null
        var allowed = true
        var cuts = 0
        var cues = 0
        private var now = 0L
        private val timers = mutableListOf<Pair<Long,()->Unit>>()
        val playback = ResultPlayback144(this,{ allowed },{ cuts++ },
            { text,callback -> clips.add(Player(text,callback)) },
            { delay,run -> timers.add((now+delay) to run) },{ cues++ },{ results.add(it) })

        override fun speaking(text:String?) { echo = text }
        override fun start(onReady:()->Unit,onPartial:(String)->Unit,onSpeech:()->Unit,
                           onFinal:(String)->Unit,onError:()->Unit) {
            assertFalse(active)
            active = true
            inputs.add(Input(onReady,onPartial,onSpeech,onFinal,onError))
        }
        override fun stop() { active = false }
        fun advance(ms:Long) {
            val end = now+ms
            while (true) {
                val next = timers.minByOrNull { it.first }?.takeIf { it.first<=end } ?: break
                timers.remove(next)
                now = next.first
                next.second()
            }
            now = end
        }
    }

    private fun playing() = Fixture().apply {
        playback.start(fragment)
        inputs.single().ready()
        assertTrue(active)
        assertEquals(fragment,echo)
        assertEquals(fragment,clips.single().text)
    }

    private fun paused() = playing().apply {
        val old = inputs.single()
        old.speech()
        assertTrue(cuts>0)
        old.final("czytaj dalej")
        assertFalse(active)
        assertEquals(2,clips.size)
        assertTrue(clips.last().text.isNotBlank())
        assertNotEquals(fragment,clips.last().text)
        clips.first().finish(true)
        assertTrue(results.isEmpty())
    }

    private fun waiting() = paused().apply {
        clips.last().finish(true)
        advance(599)
        assertFalse(active)
        assertEquals(1,inputs.size)
        assertEquals(0,cues)
        advance(1)
        assertEquals(2,inputs.size)
        assertTrue(active)
        inputs.last().ready()
        assertEquals(1,cues)
    }

    @Test fun uninterruptedReadCompletesOnceAndRetiresTheLocalInput() {
        val f = playing()
        f.clips.single().finish(true)
        assertFalse(f.active)
        f.clips.single().finish(false)
        f.inputs.single().final("pauza")
        f.advance(300_000)
        assertEquals(listOf(true),f.results)
        assertEquals(1,f.clips.size)
        assertEquals(1,f.inputs.size)
    }

    @Test fun stopAndCancelCutPlaybackWithoutOpeningAnotherRecorder() {
        for (words in listOf("STOP!","anuluj")) {
            val f = playing()
            f.inputs.single().speech()
            assertTrue(f.cuts>0)
            f.inputs.single().final(words)
            f.clips.first().finish(true)
            f.advance(300_000)
            assertFalse(f.active)
            assertEquals(listOf(false),f.results)
            assertEquals(1,f.clips.size)
            assertEquals(1,f.inputs.size)
        }
    }

    @Test fun onlyAFreshFinalAfterTheCueCanReplayTheSameFragment() {
        for (words in listOf("czytaj dalej","wznów")) {
            val f = waiting()
            f.inputs.first().final(words)
            val fresh = f.inputs.last()
            fresh.speech()
            fresh.partial(words)
            assertEquals(2,f.clips.size)
            fresh.final(words)
            fresh.final(words)
            assertEquals(2,f.clips.size)
            f.inputs.last().ready()
            assertEquals(3,f.clips.size)
            assertEquals(fragment,f.clips.last().text)
            f.clips.first().finish(false)
            assertTrue(f.results.isEmpty())
            f.clips.last().finish(true)
            assertEquals(listOf(true),f.results)
            assertFalse(f.active)
        }
    }

    @Test fun timeoutRevocationAndOtherWordsCannotResumeEvenWithALateValidFinal() {
        for (event in listOf("timeout","revoked","nie czytaj dalej","wznów i potwierdź","tak")) {
            val f = waiting()
            val input = f.inputs.last()
            when (event) {
                "timeout" -> f.advance(300_000)
                "revoked" -> f.allowed = false
                else -> input.final(event)
            }
            input.final("wznów")
            f.advance(300_000)
            assertEquals(2,f.clips.size)
            assertEquals(2,f.inputs.size)
            assertEquals(listOf(false),f.results)
            assertFalse(f.active)
        }
    }

    @Test fun failedCueOrClosureDuringTheQuietIntervalCannotRestartListening() {
        for (event in listOf("failed","closed","revoked")) {
            val f = paused()
            f.clips.last().finish(event!="failed")
            if (event=="closed") f.playback.close()
            if (event=="revoked") f.allowed = false
            f.advance(300_000)
            assertEquals(1,f.inputs.size)
            assertEquals(0,f.cues)
            assertFalse(f.active)
            assertFalse(true in f.results)
        }
    }

    @Test fun noResultWithoutAWorkingLocalMonitor() {
        for (error in listOf("before","during","stalled")) {
            val f = Fixture()
            f.playback.start(fragment)
            val ear = f.inputs.single()
            assertTrue(f.clips.isEmpty())
            if (error=="during") {
                ear.ready()
                ear.ready()
                assertEquals(1,f.clips.size)
            }
            if (error=="stalled") f.advance(10_000) else ear.error()
            ear.ready()
            if (error=="during") {
                assertTrue(f.cuts>0)
                f.clips.single().finish(true)
            } else assertTrue(f.clips.isEmpty())
            assertFalse(f.active)
            assertEquals(listOf(false),f.results)
        }
    }

    @Test fun pauseIsNotApprovalOrStop() {
        assertEquals(MilaInterruption.PAUSE,milaInterruption("Pauza!"))
        assertNull(milaInterruption("czy pauza działa"))
    }

    @Test fun closeInvalidatesEvenAnAlreadyReadyRecorder() {
        val f = waiting()
        val input = f.inputs.last()
        f.playback.close()
        input.final("czytaj dalej")
        f.clips.last().finish(true)
        f.advance(300_000)
        assertFalse(f.active)
        assertEquals(2,f.inputs.size)
        assertEquals(2,f.clips.size)
        assertFalse(true in f.results)
    }
}
