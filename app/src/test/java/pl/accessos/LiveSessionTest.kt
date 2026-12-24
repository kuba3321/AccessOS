package pl.accessos

import org.junit.Assert.*
import org.junit.Test

// Only callback ordering and local state. Neither a recording device nor a connection is opened.
class LiveSessionTest {
    private data class Clip(val text: String, val start: () -> Unit, val end: (Boolean) -> Unit) {
        fun play() { start(); end(true) }
    }

    private class Alarm(val delay: Long, val fire: () -> Unit) {
        var removed = false
    }

    private val callbacks = mutableListOf<(LiveEvent) -> Unit>()
    private val clips = ArrayDeque<Clip>()
    private val signals = mutableListOf<Signal>()
    private val alarms = mutableListOf<Alarm>()
    private val profiles = mutableListOf<Int>()
    private var immediate = false
    private var badConnection = false
    private var onSignal: (Signal) -> Unit = {}
    private var onScreen: (Screen) -> Unit = {}
    private var onCancel: () -> Unit = {}
    private var connected = false
    private val live = object : LiveDialogue {
        override var source = DialogueSource.LIVE
        override var style = SpeakingStyle()
        override fun preference(action: StyleAction) { style = style.changed(action) }
        override fun connect(event: (LiveEvent) -> Unit) {
            if (badConnection) error("synthetic transport detail")
            check(!connected)
            connected = true
            callbacks.add(event)
            profiles.add(style.code)
        }
        override fun cancel() {
            connected = false
            onCancel()
        }
        override fun ask(text: String, history: List<Exchange>, progress: (String) -> Unit,
                         finish: (AiResult) -> Unit) = fail("Unexpected text transport")
    }
    private val mic = object : Microphone {
        override fun listen(ready: () -> Unit, result: (Heard) -> Unit) = fail("Unexpected offline mic")
        override fun cancel() = Unit
    }
    private val voice = object : Voice {
        override fun say(text: String, speed: Float, started: () -> Unit, done: (Boolean) -> Unit) {
            clips.addLast(Clip(text, started, done))
        }
        override fun stop() = clips.clear()
    }
    private val session = Session(mic, voice, { onScreen(it) }, {
        signals.add(it)
        onSignal(it)
    }, deadline = Deadline { delay, fire ->
        val alarm = Alarm(delay, fire)
        alarms.add(alarm)
        if (immediate) fire()
        return@Deadline { alarm.removed = true }
    }, dialogue = live)

    private fun playAll() {
        while (clips.isNotEmpty()) clips.removeFirst().play()
    }

    private fun announced() {
        session.welcome()
        playAll()
        assertFalse(session.needsCloudNotice)
    }

    private fun open(): (LiveEvent) -> Unit {
        announced()
        session.start()
        assertEquals(Phase.STARTING, session.screen.phase)
        assertTrue(connected)
        return callbacks.last()
    }

    @Test fun deviceReadsAreGroupedClearedOnSpeechAndCannotReappearAfterStop() {
        live.source = DialogueSource.DEVICE_TEST
        val event = open()
        event(LiveEvent.Listening)
        event(LiveEvent.Speech)
        event(LiveEvent.Processing)
        event(LiveEvent.Source("network"))
        event(LiveEvent.Source("bluetooth", true))
        assertTrue(session.screen.liveStatus.orEmpty().contains("sieć, Bluetooth (brak danych)"))
        event(LiveEvent.Speech)
        assertFalse(session.screen.liveStatus.orEmpty().contains("sieć"))
        session.stop()
        val stopped = session.screen
        event(LiveEvent.Source("volume"))
        event(LiveEvent.End("evidence"))
        assertEquals(stopped, session.screen)
        assertTrue(clips.isEmpty())
    }

    @Test fun deviceModeHasDistinctConsentAndLocalEvidenceWarning() {
        live.source = DialogueSource.DEVICE
        assertTrue(live.source.isCloud)
        assertFalse(DialogueSource.DEVICE_TEST.isCloud)
        assertFalse(DialogueSource.QWEN.deviceMode)
        val token = "abcd1234".repeat(8)
        for (src in listOf(DialogueSource.DEVICE, DialogueSource.DEVICE_TEST))
            assertEquals(src, Pairing.parse(listOf(src.wire, token))?.source)
        session.welcome()
        val parts = mutableListOf<String>()
        assertTrue(live.source.spokenNotice.contains("fikcyjnej poczty"))
        repeat(speechParts(live.source.spokenNotice).size) {
            assertTrue(session.needsCloudNotice)
            val clip = clips.removeFirst()
            parts.add(clip.text)
            clip.play()
        }
        assertEquals(live.source.spokenNotice, parts.joinToString(" "))
        assertTrue(session.needsCloudNotice)
        assertTrue(callbacks.isEmpty())
        playAll()
        session.start()
        callbacks.last()(LiveEvent.End("evidence"))
        assertFalse(connected)
        assertTrue(clips.first().text.contains("Nie mogę potwierdzić"))
        playAll()
        assertEquals("Rozłączono", session.screen.title)
    }

    @Test fun interruptedDeviceNoticeRepeatsFromStartEvenAfterNamingTheRecipient() {
        live.source = DialogueSource.DEVICE
        session.welcome()
        val start = clips.first().text
        clips.removeFirst().play()
        assertTrue(clips.first().text.contains("Singapur"))
        clips.removeFirst().play()
        val interrupted = clips.removeFirst()
        assertTrue(interrupted.text.contains("aplikacji"))
        interrupted.start()
        session.stop()
        interrupted.end(true)
        assertTrue(session.needsCloudNotice)
        session.start()
        assertEquals(start, clips.first().text)
        assertTrue(callbacks.isEmpty())
    }

    @Test fun olderModeDoesNotAcceptDeviceOnlySources() {
        live.source = DialogueSource.QWEN_PRACTICE
        val event = open()
        event(LiveEvent.Listening)
        event(LiveEvent.Source("network"))
        assertFalse(connected)
        assertFalse(session.screen.liveStatus.orEmpty().contains("sieć"))
    }

    @Test fun liveRequiresTheEntireNoticeAndANewPressAfterPermissionOrStop() {
        session.start()
        val notice = clips.removeFirst()
        assertTrue(notice.text.contains("Singapur"))
        assertTrue(notice.text.contains("Open AI"))
        assertTrue(notice.text.contains("dźwięk"))
        notice.start()
        session.stop()
        notice.end(true)
        session.command("Nie przekazuj tekstu")
        session.permissionGranted()
        clips.removeFirst().play()
        val hint = clips.removeFirst()
        hint.start()
        session.stop()
        hint.end(true)
        session.start()
        assertTrue(session.needsCloudNotice)
        playAll()
        assertTrue(callbacks.isEmpty())
        session.start()
        assertEquals(1, callbacks.size)
        assertFalse(session.history().toString().contains("Nie przekazuj"))
    }

    @Test fun practiceAlsoDisclosesTheMicrophoneAndNeverAcceptsATypedTurn() {
        live.source = DialogueSource.PRACTICE
        session.start()
        assertTrue(clips.first().text.contains("komputera"))
        playAll()
        session.command("Która jest godzina?")
        assertTrue(callbacks.isEmpty())
        assertTrue(clips.isEmpty())
        session.start()
        assertTrue(connected)
    }

    @Test fun qwenOnlyAndItsOfflineSimulationHaveDistinctExactPairingsAndRecipients() {
        fun source(wire: String) = Pairing.parse(listOf(wire, "abcd1234".repeat(8)))?.source
        val real = DialogueSource.QWEN
        val practice = DialogueSource.QWEN_PRACTICE
        assertEquals(real, source("voice-qwen"))
        assertEquals(practice, source("voice-qwen-test"))
        assertNull(source("voice-qwen-test "))
        assertNull(source("voice-Qwen"))
        assertTrue(real.realtime && real.isCloud)
        assertTrue(practice.realtime && !practice.isCloud)
        assertEquals("Qwen", real.label)
        assertEquals("Próba Qwen", practice.label)
        assertTrue(real.recipientHint.contains("Qwen w Singapurze"))
        assertTrue(practice.recipientHint.contains("bez chmury"))
        for (mode in listOf(real, practice)) {
            for (text in listOf(mode.notice, mode.spokenNotice, mode.recipientHint)) {
                assertFalse(text.replace(" ", "").contains("OpenAI", ignoreCase = true))
                assertFalse(text.contains("GPT"))
            }
        }
        assertTrue(DialogueSource.LIVE.recipientHint.contains("OpenAI"))
    }

    @Test fun hearingOfflineSimulationDoesNotAuthorizeQwenAndStopCannotSkipItsNotice() {
        live.source = DialogueSource.QWEN_PRACTICE
        session.start()
        val simulation = clips.first().text
        assertTrue(simulation.contains("bez chmury") && simulation.contains("komputera"))
        assertTrue(simulation.contains("symulowane"))
        playAll()
        assertTrue(callbacks.isEmpty())
        live.source = DialogueSource.QWEN
        session.start()
        val notice = clips.removeFirst()
        for (word in listOf("mikrofon", "Singapurze", "dźwięk", "styl", "odczyty"))
            assertTrue(notice.text.contains(word))
        notice.start()
        session.stop()
        notice.end(true)
        session.start()
        assertEquals(notice.text, clips.first().text)
        playAll()
        assertTrue(callbacks.isEmpty())
        session.start()
        assertTrue(connected)
        session.stop(background = true)
        session.start()
        assertEquals(notice.text, clips.first().text)
        assertFalse(connected)
    }

    @Test fun speakingCanBeInterruptedWhileAnIndependentJobContinues() {
        val event = open()
        event(LiveEvent.Listening)
        assertEquals(Phase.LISTENING, session.screen.phase)
        event(LiveEvent.Speech)
        event(LiveEvent.Processing)
        assertEquals(Phase.THINKING, session.screen.phase)
        event(LiveEvent.Source("battery"))
        assertTrue(session.screen.liveStatus.orEmpty().contains("bateria"))
        event(LiveEvent.Job("running"))
        val running = checkNotNull(session.screen.jobStatus)
        event(LiveEvent.Speaking)
        assertEquals(Phase.SPEAKING, session.screen.phase)
        event(LiveEvent.Speech)
        assertEquals(Phase.LISTENING, session.screen.phase)
        assertEquals(running, session.screen.jobStatus)
        assertFalse(session.screen.liveStatus.orEmpty().contains("bateria"))
        event(LiveEvent.Job("ready"))
        assertNotEquals(running, session.screen.jobStatus)
        event(LiveEvent.Speaking)
        event(LiveEvent.Played)
        event(LiveEvent.Job("idle"))
        assertNull(session.screen.jobStatus)
        assertTrue(connected)
        assertEquals(1, signals.count { it == Signal.READY })
        event(LiveEvent.End("finished"))
        assertFalse(connected)
        playAll()
        assertFalse(session.screen.active)
        assertNull(session.screen.liveStatus)
    }

    @Test fun oldResultsCannotReopenAStoppedOrBackgroundedConnection() {
        val old = open()
        old(LiveEvent.Listening)
        old(LiveEvent.Job("running"))
        val previousTimers = alarms.toList()
        session.stop()
        assertFalse(connected)
        assertNull(session.screen.jobStatus)
        session.start()
        val fresh = callbacks.last()
        fresh(LiveEvent.Listening)
        val visible = session.screen
        previousTimers.forEach { it.fire() }
        for (event in listOf(LiveEvent.Played, LiveEvent.Speaking, LiveEvent.Job("ready"),
            LiveEvent.Source("storage"), LiveEvent.End("finished"))) old(event)
        assertEquals(visible, session.screen)
        assertTrue(connected)
        assertTrue(clips.isEmpty())
        session.stop(background = true)
        fresh(LiveEvent.Speaking)
        fresh(LiveEvent.End("quiet"))
        assertTrue(session.history().isEmpty())
        assertTrue(session.needsCloudNotice)
        assertTrue(clips.isEmpty())
        session.start()
        playAll()
        assertEquals(2, callbacks.size)
        assertFalse(connected)
    }

    @Test fun styleUsesOnlyTwoBitsAndCannotBeChangedDuringLiveAudio() {
        for (n in 0..3) assertEquals(n, SpeakingStyle.from(n).code)
        for (bad in listOf(-1, 4, Int.MAX_VALUE)) assertEquals(SpeakingStyle(), SpeakingStyle.from(bad))
        for (action in listOf(StyleAction.LENGTH, StyleAction.ADDRESS, StyleAction.HEAR)) {
            session.preference(action)
            playAll()
        }
        assertEquals(SpeakingStyle(short = true, formal = true), live.style)
        assertTrue(callbacks.isEmpty())
        val event = open()
        event(LiveEvent.Listening)
        session.preference(StyleAction.CLEAR)
        assertTrue(clips.isEmpty())
        event(LiveEvent.Job("ready"))
        session.stop(background = true)
        assertEquals(3, live.style.code)
        session.preference(StyleAction.CLEAR)
        playAll()
        assertEquals(SpeakingStyle(), live.style)
        open()
        assertEquals(listOf(3, 0), profiles)
    }

    @Test fun transportFailureAndUnexpectedEndAreSpokenWithoutDetailsOrRetry() {
        announced()
        badConnection = true
        session.start()
        assertFalse(clips.single().text.contains("synthetic"))
        playAll()
        assertFalse(connected)
        assertTrue(callbacks.isEmpty())
        badConnection = false
        session.start()
        callbacks.single()(LiveEvent.End("synthetic untrusted text"))
        assertFalse(clips.single().text.contains("synthetic"))
        playAll()
        assertFalse(connected)
        assertEquals(1, callbacks.size)
    }

    @Test fun setupTimerIsSupersededByTheLiveLimit() {
        val event = open()
        val setup = alarms.single()
        assertEquals(15_000L, setup.delay)
        event(LiveEvent.Listening)
        assertTrue(setup.removed)
        assertEquals(180_000L, alarms.last().delay)
        setup.fire()
        assertTrue(connected)
        assertTrue(clips.isEmpty())
        alarms.last().fire()
        assertFalse(connected)
        assertTrue(clips.single().text.contains("limit"))
    }

    @Test fun stopDuringPressCannotLeaveStartingUi() {
        announced()
        onSignal = { if (it == Signal.PRESS) session.stop() }
        session.start()
        assertFalse(session.screen.active)
        assertTrue(callbacks.isEmpty())
    }

    @Test fun stopDuringRenderPreventsDelayedReadySignal() {
        val event = open()
        onScreen = { if (it.phase == Phase.LISTENING) session.stop() }
        event(LiveEvent.Listening)
        assertFalse(connected)
        assertFalse(Signal.READY in signals)
    }

    @Test fun setupTimeoutBeforeScheduleReturnsCannotOpenAMicrophone() {
        announced()
        immediate = true
        session.start()
        assertTrue(callbacks.isEmpty())
        assertFalse(connected)
        assertTrue(alarms.single().removed)
        assertTrue(clips.single().text.contains("czas"))
    }

    @Test fun backgroundDuringCancellationCannotPlayAnEndMessage() {
        val event = open()
        onCancel = {
            onCancel = {}
            session.stop(background = true)
        }
        event(LiveEvent.End("quiet"))
        assertTrue(clips.isEmpty())
        assertTrue(session.history().isEmpty())
        assertFalse(session.screen.active)
    }
}
