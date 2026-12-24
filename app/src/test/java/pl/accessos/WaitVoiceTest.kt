package pl.accessos

import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.FutureTask
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

// Synthetic frame sequences. A cancelled timer can still run, even repeatedly.
class WaitVoiceTest {
    private class Alarm(val delay: Long, val fire: () -> Unit) {
        var removed = false
    }

    private val alarms = mutableListOf<Alarm>()
    private val fifo = LinkedBlockingQueue<String>()
    private fun schedule(delay: Long, action: () -> Unit): () -> Unit {
        val alarm = Alarm(delay, action)
        alarms.add(alarm)
        return { alarm.removed = true }
    }
    private val voice = WaitVoice(::schedule, { fifo.add(it) })

    @Test fun quickQwenAnswerSuppressesCueEvenIfTimerAlreadyLeftScheduler() {
        voice.stage("long")
        voice.begin()
        val alarm = alarms.single()
        assertEquals(2000L, alarm.delay)
        voice.stage("search")
        voice.ready()
        fifo.add("answer")
        voice.ready()
        voice.stage("compare")
        alarm.fire()
        assertTrue(alarm.removed)
        assertEquals(listOf("answer"), fifo.toList())
    }

    @Test fun slowQwenUsesLatestKnownStageOnceWithoutPostponingDeadline() {
        val stages = listOf("check", "search", "compare", "details", "long")
        for (stage in stages) {
            voice.begin()
            if (stage != "check") {
                voice.stage("search")
                voice.stage(stage)
            }
            voice.stage("arbitrary remote text")
            val alarm = alarms.last()
            alarm.fire()
            voice.stage("long")
            alarm.fire()
            voice.ready()
        }
        assertEquals(stages.size, alarms.size)
        assertEquals(stages, fifo.toList())
    }

    @Test fun delayedSolPresentationHasItsOwnTimerEvenWithoutNewSpeech() {
        voice.begin()
        voice.stage("long")
        voice.ready()
        fifo.add("ack")
        // A follow-up question can finish before the background result.
        voice.cancel()
        voice.begin()
        voice.ready()
        fifo.add("battery")
        // Only the processing frame after played starts another timer.
        voice.begin()
        alarms[0].fire()
        alarms[1].fire()
        alarms[2].fire()
        voice.ready()
        fifo.add("analysis")
        assertEquals(listOf("ack", "battery", "check", "analysis"), fifo.toList())
    }

    @Test fun replacementBargeInAndStopInvalidateEveryOldTimer() {
        voice.begin()
        voice.stage("compare")
        voice.begin()
        assertTrue(alarms.first().removed)
        alarms.first().fire()
        voice.cancel()
        voice.cancel()
        voice.begin()
        voice.stage("details")
        alarms[1].fire()
        assertTrue(fifo.isEmpty())
        alarms[2].fire()
        assertEquals("details", fifo.poll())
        voice.begin()
        voice.cancel()
        alarms.forEach { it.fire() }
        assertTrue(fifo.isEmpty())
    }

    @Test fun synchronousCallbackWithCustomDelayCannotRearmItself() {
        val immediate = WaitVoice({ delay, fire ->
            assertEquals(17L, delay)
            fire()
            val remove: () -> Unit = { fire() }
            remove
        }, { fifo.add(it) }, delayMs = 17)
        immediate.begin()
        immediate.ready()
        assertEquals(listOf("check"), fifo.toList())
    }

    private fun CountDownLatch.expect() = assertTrue(await(3, TimeUnit.SECONDS))
    private fun worker(action: () -> Unit) = FutureTask<Unit> { action() }.also {
        thread(isDaemon = true) { it.run() }
    }

    @Test fun stopWhileRegisteringCannotInstallOldHandleOnNextTurn() {
        val registering = CountDownLatch(1)
        val release = CountDownLatch(1)
        val delayed = WaitVoice({ delay, fire ->
            val remove = schedule(delay, fire)
            if (alarms.size == 1) {
                registering.countDown()
                release.expect()
            }
            remove
        }, { fifo.add(it) })
        val registration = worker { delayed.begin() }
        registering.expect()
        try {
            delayed.cancel()
            delayed.begin()
            delayed.stage("details")
            alarms.first().fire()
            assertTrue(fifo.isEmpty())
        } finally {
            release.countDown()
        }
        registration.get(3, TimeUnit.SECONDS)
        assertTrue(alarms.first().removed)
        assertFalse(alarms.last().removed)
        alarms.last().fire()
        assertEquals(listOf("details"), fifo.toList())
    }

    @Test fun answerAndInterruptCannotOvertakeAnEnqueueAlreadyInProgress() {
        for (stop in listOf(false, true)) {
            fifo.clear()
            val inside = CountDownLatch(1)
            val release = CountDownLatch(1)
            val racing = CountDownLatch(1)
            val cue = WaitVoice(::schedule, {
                inside.countDown()
                release.expect()
                fifo.add(it)
            })
            cue.begin()
            val alarm = alarms.last()
            val playback = worker { alarm.fire() }
            inside.expect()
            val other = worker {
                racing.countDown()
                if (stop) {
                    cue.cancel()
                    fifo.clear() // interrupt the same FIFO
                } else {
                    cue.ready()
                    fifo.add("answer")
                }
            }
            try { racing.expect() } finally { release.countDown() }
            playback.get(3, TimeUnit.SECONDS)
            other.get(3, TimeUnit.SECONDS)
            alarm.fire()
            assertEquals(if (stop) emptyList() else listOf("check", "answer"), fifo.toList())
        }
    }

    @Test fun brokenSchedulerCannotResurrectAnOldCueOrBlockTheAnswer() {
        val broken = WaitVoice({ delay, fire ->
            schedule(delay, fire)
            if (alarms.size == 1) throw IllegalStateException()
            val remove: () -> Unit = { fire(); throw IllegalStateException() }
            remove
        }, { fifo.add(it) })
        broken.begin()
        alarms.first().fire()
        broken.begin()
        broken.ready()
        alarms.last().fire()
        assertTrue(fifo.isEmpty())
    }
}
