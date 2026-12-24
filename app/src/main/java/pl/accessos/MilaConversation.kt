package pl.accessos

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlin.concurrent.thread

internal interface MilaEar {
    fun start(onReady: () -> Unit, onPartial: (String) -> Unit, onSpeech: () -> Unit,
        onFinal: (String) -> Unit, onError: () -> Unit)
    fun speaking(text: String?)
    fun stop()
}

internal class MilaMetrics {
    var completed = 0
    var interrupted = 0
    var failures = 0
    var lastStartMs = -1L
}

/** One foreground conversation. Only the main looper can advance, cancel or commit a turn. */
internal class MilaConversation(
    private val context: Context,
    private val profile: MilaProfile?,
    private val state: (String) -> Unit,
    private val dismiss: () -> Unit,
    private val microphone: MilaEar = MilaListen(context),
    private val client: (MilaProfile) -> MilaClient = { MilaClient(it) }
) {
    private val session = MilaSession()
    private val handler = Handler(Looper.getMainLooper())
    private val voice = (context.applicationContext as AccessApp).liveVoice
    private val queue = ArrayDeque<String>()
    private var reading: MilaVoiceStream? = null
    private var request: MilaClient? = null
    private var synth: MilaClient? = null
    private var catalog: MilaClient? = null
    private var captureReady = false
    private var unclear = 0
    private var pendingVoice: String? = null
    private var playing = false
    private var waiting = false
    private var started = false
    private var complete = false
    private var ending = false
    private var closed = false
    private var work = 0L
    private var audioId = 0L
    private var captureId = 0L
    private var time = 0L
    private var voices = listOf("local")
    private val idle = Runnable { if (!closed && !ending) dismiss() }
    val metrics = MilaMetrics()

    private var opening = false
    fun start(beforeListen: (() -> Unit) -> Unit = { it() }) {
        check(!closed && !opening && captureId == 0L)
        opening = true
        fun arm() {
            if (closed || ending) return
            beforeListen {
                if (!closed && !ending && opening) {
                    opening = false
                    listen()
                }
            }
        }
        if (profile?.externalVoice == true) {
            val usingLocal = MilaVoices.selected(context) == "local"
            if (usingLocal) arm() else state("Sprawdzam dostępność głosu")
            val call = client(profile)
            catalog = call
            thread(isDaemon = true) {
                val ids = runCatching { call.voices() }.getOrNull()
                handler.post {
                    if (closed || ending || catalog !== call) return@post
                    catalog = null
                    MilaVoices.updateServer(context,ids.orEmpty())
                    if (usingLocal) return@post
                    if (ids == null || MilaVoices.selected(context) !in ids) {
                        fail("Głos jest niedostępny. Sprawdź połączenie lub wybierz Justynę.", connection = true)
                    } else {
                        if (MilaVoices.selected(context) !in MilaVoices.available(context)) {
                            fail("Brak próbki wybranego głosu. W ustawieniach wybierz Justynę.")
                        } else arm()
                    }
                }
            }
        } else arm()
    }

    private fun listen() {
        captureReady = false
        val n = ++captureId
        fun valid() = !closed && !ending && n == captureId
        microphone.start(
            {
                if (valid() && !captureReady) {
                    captureReady = true
                    if (!session.current(work)) ready()
                }
            },
            { if (valid() && it.isNotBlank()) state("Słucham pytania") },
            {
                if (valid()) {
                    handler.removeCallbacks(idle)
                    if (session.current(work)) {
                        metrics.interrupted++
                        interrupt()
                    }
                    state("Słucham pytania")
                }
            },
            { if (valid()) heard(it.trim()) },
            { if (valid()) fail("Nie mam dostępu do mikrofonu. Spróbuj ponownie.") }
        )
    }

    private fun ready() {
        if (captureReady) state(if (profile == null) "Słucham lokalnie" else "Słucham")
        handler.removeCallbacks(idle)
        handler.postDelayed(idle, 15_000)
    }

    private fun heard(text: String) {
        ++captureId
        handler.removeCallbacks(idle)
        if (session.current(work)) interrupt()
        if (text.lowercase().trimEnd('.', '!', '?') in setOf("stop", "anuluj", "zatrzymaj", "mila stop")) {
            if (text.lowercase().trimEnd('.', '!', '?') == "anuluj" && profile?.externalVoice == true &&
                MilaVoices.selected(context) != "local") {
                ending = true
                teardown()
                finishCue("cancel",null)
            } else dismiss()
            return
        }
        if (text.isBlank() || text.length > 500) {
            if (++unclear > 1) return fail("Nie usłyszałam wyraźnie. Uruchom Milę ponownie.")
            state("Powtórz pytanie")
            voice.say("Powtórz proszę pytanie.",1f,{}) { ok ->
                if (!closed && !ending) {
                    if (ok) listen() else dismiss()
                }
            }
            return
        }
        unclear = 0
        val id = session.begin(text)
        work = id
        time = SystemClock.elapsedRealtime()
        metrics.lastStartMs = -1
        state("Sprawdzam")
        voices = if (profile?.externalVoice == true) MilaVoices.available(context) else listOf("local")
        listen() // Keep capturing while the model and player are busy.
        if (!session.current(id)) return
        val choice = MilaSession.voiceRequest(text)
        if (choice != null || profile == null) {
            val field = MilaLanguage.offline(text)
            val action = when {
                choice in voices -> MilaFrame("voice",checkNotNull(choice))
                field != null -> MilaFrame("read",field)
                else -> MilaFrame("refuse")
            }
            accept(id,action)
            accept(id,MilaFrame("done"))
            return
        }
        val history = session.history
        val options = voices
        val call = client(profile)
        request = call
        handler.postDelayed({
            if (session.current(id) && !playing && !complete && metrics.lastStartMs < 0) {
                speak(id,"Już sprawdzam.", "wait")
            }
        }, 2_000)
        thread(name = "Mila-turn", isDaemon = true) {
            try {
                call.turn(text, history, options) { frame -> handler.post { accept(id,frame) } }
            } catch (_: Exception) {
                handler.post {
                    if (session.current(id)) fail("Nie udało mi się uzyskać odpowiedzi. Sprawdź połączenie i spróbuj ponownie.", connection = true)
                }
            }
        }
    }

    private fun accept(id: Long, frame: MilaFrame) {
        if (!session.current(id)) return
        try {
            session.event(id,frame,voices)?.let { queue.addLast(it) }
            if (frame.type == "done") {
                complete = true
                request = null
                val command = session.command(id)
                when (command?.type) {
                    "voice" -> {
                        pendingVoice = command.value
                        queue.addLast("Teraz mówi " + MilaVoices.name(command.value) + ".")
                    }
                    "read" -> queue.addLast(PhoneTools(context).spoken(command.value))
                    "end" -> return dismiss()
                    "refuse" -> queue.addLast(if (profile == null)
                        "Lokalnie mogę sprawdzić podstawowe dane telefonu. Zapytaj na przykład o baterię."
                        else "Nie mogę tego bezpiecznie zrobić. Możesz zadać inne pytanie.")
                }
            }
            if (waiting && !started && queue.isNotEmpty()) stopSound()
            drain(id)
        } catch (_: Exception) {
            fail("Nie mogę potwierdzić tej odpowiedzi. Spróbuj ponownie.")
        }
    }

    private fun drain(id: Long) {
        if (!session.current(id) || playing) return
        if (queue.isNotEmpty()) return speak(id,queue.removeFirst())
        if (!complete) return
        val selected = pendingVoice
        if (selected != null && !MilaVoices.choose(context,selected))
            return fail("Nie udało mi się zmienić głosu. Zachowuję poprzedni.")
        pendingVoice = null
        check(session.played(id))
        metrics.completed++
        complete = false
        ready()
    }

    private fun speak(id: Long, text: String, cue: String? = null) {
        val n = ++audioId
        playing = true
        started = false
        waiting = cue != null
        fun active() = n == audioId && session.current(id)
        fun audible() {
            if (!active()) return
            microphone.speaking(text)
            started = true
            if (cue == null && metrics.lastStartMs < 0) metrics.lastStartMs = SystemClock.elapsedRealtime() - time
            state(if (cue == null) "Odpowiadam" else "Sprawdzam")
        }
        fun done(ok: Boolean) {
            if (!active()) return
            if (!ok) {
                // A failed output may mean the private route was lost.
                metrics.failures++
                dismiss()
                return
            }
            playing = false
            waiting = false
            reading = null
            synth = null
            microphone.speaking(null)
            drain(id)
        }
        val selected = pendingVoice ?: if (profile?.externalVoice == true) MilaVoices.selected(context) else "local"
        val clip = cue?.let { MilaVoices.clip(context,selected,it) }
        if (selected == "local" || (cue != null && clip == null)) {
            voice.say(text, 1f, ::audible, ::done)
            return
        }
        val player = MilaVoiceStream(context, ::audible, ::done, voice.currentRoute)
        reading = player
        val call = if (clip == null) client(checkNotNull(profile)) else null
        synth = call
        thread(name = "Mila-voice", isDaemon = true) {
            try {
                if (clip != null) player.write(clip)
                else checkNotNull(call).speech(selected, text, player::write)
                player.finish()
            } catch (_: Exception) {
                handler.post { if (active()) fail("Nie udało mi się pobrać głosu. Sprawdź połączenie.", connection = true) }
            }
        }
    }

    private fun stopSound() {
        ++audioId
        playing = false
        waiting = false
        reading?.stop()
        reading = null
        voice.interruptClip()
        microphone.speaking(null)
        synth?.stop()
        synth = null
    }

    private fun interrupt() {
        session.interrupt()
        pendingVoice = null
        complete = false
        queue.clear()
        stopSound()
        request?.stop()
        request = null
    }

    private fun fail(message: String, connection: Boolean = false) {
        if (closed || ending) return
        ending = true
        metrics.failures++
        teardown()
        state("Rozmowa przerwana")
        val offline = profile != null && connection && withoutNetwork()
        if (offline) finishCue("offline", "Nie mam połączenia z internetem. Wybierz rozmowę bez internetu.")
        else voice.say(message,1f,{}) { if (!closed) dismiss() }
    }

    private fun withoutNetwork(): Boolean = runCatching {
            context.getSystemService(android.net.ConnectivityManager::class.java).activeNetwork == null
        }.getOrDefault(false)

    private fun finishCue(cue: String, fallback: String?) {
        val clip = if (profile?.externalVoice == true) MilaVoices.clip(context,MilaVoices.selected(context),cue) else null
        if (clip == null) {
            if (fallback == null) dismiss() else voice.say(fallback,1f,{}) { if (!closed) dismiss() }
            return
        }
        val player = MilaVoiceStream(context,{}, { if (!closed) dismiss() },voice.currentRoute)
        reading = player
        thread(isDaemon = true) { player.write(clip); player.finish() }
    }

    private fun teardown() {
        session.close()
        ++captureId
        microphone.stop()
        interrupt()
        catalog?.stop()
        catalog = null
        handler.removeCallbacksAndMessages(null)
    }

    fun close() {
        if (closed) return
        closed = true
        teardown()
        voice.stop()
    }
}
