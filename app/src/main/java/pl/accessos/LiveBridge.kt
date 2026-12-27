package pl.accessos

import android.content.Context
import android.net.LocalSocket
import android.net.LocalSocketAddress
import android.os.Handler
import android.os.Looper
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

// One instance per authenticated connection, advanced only by its reader thread.
// Device mode buffers the final answer on the PC. Its first audio frame closes
// the read window. Older modes can stream audio before a tool call.
internal class LiveFrameOrder(private val source: DialogueSource) {
    private enum class Stage { OPENING, IDLE, SPEECH, PROCESSING, AUDIO, ENDED }
    private var stage = Stage.OPENING
    private var planning = false
    val playing get() = stage == Stage.AUDIO

    init { require(source.realtime) }

    fun accept(type: String, captured: Boolean) {
        require(stage != Stage.ENDED)
        if (type == "end") {
            stage = Stage.ENDED
            return
        }
        if (stage == Stage.OPENING) {
            require(type == "listening")
            stage = Stage.IDLE
            return
        }
        if (source.deviceMode) require(captured)
        when (type) {
            "speech" -> {
                planning = false
                stage = Stage.SPEECH // also interrupts a pending read or playback
            }
            "processing" -> if (source.deviceMode) {
                require(stage == Stage.SPEECH)
                stage = Stage.PROCESSING
            }
            "planning" -> {
                require(source.deviceMode && stage == Stage.PROCESSING && !planning)
                planning = true
            }
            "stage" -> require(source.deviceMode && stage == Stage.PROCESSING && !planning)
            "tool" -> require(!source.deviceMode || (stage == Stage.PROCESSING && !planning))
            "job" -> require(source == DialogueSource.LIVE || source == DialogueSource.PRACTICE)
            "audio" -> {
                require(!source.deviceMode || stage == Stage.PROCESSING || playing)
                stage = Stage.AUDIO
            }
            "drain" -> {
                require(playing)
                stage = Stage.IDLE
            }
            else -> throw IllegalArgumentException("Invalid voice frame")
        }
    }
}

// A foreground connection owns all microphone frames, playback barriers and callbacks.
// It cannot be reused or silently reconnected.
internal class LiveBridge(context: Context, private val pairing: Pairing) : LiveDialogue {
    override val source = pairing.source
    private val tools = PhoneTools(context)
    private val extended = if (source.deviceMode) DeviceTools(context) else null
    private val permitted = if (source.deviceMode) toolLabels.keys + deviceLabels.keys else toolLabels.keys
    private val prefs = context.getSharedPreferences("speech_style", Context.MODE_PRIVATE)
    override val style get() = SpeakingStyle.from(runCatching { prefs.getInt("style", 0) }.getOrDefault(0))
    private val main = Handler(Looper.getMainLooper())
    private val localVoice = (context.applicationContext as AccessApp).voice.also { it.prepareWaiting() }
    private var active: Connection? = null

    override fun preference(action: StyleAction) {
        if (active != null || action == StyleAction.HEAR) return
        val updated = style.changed(action)
        with(prefs.edit()) {
            if (updated.code == 0) remove("style") else putInt("style", updated.code)
            apply()
        }
    }

    override fun connect(event: (LiveEvent) -> Unit) {
        cancel()
        if (Handoff91.blocked) return event(LiveEvent.End("error"))
        val handle = Connection(style.code, event)
        active = handle
        thread(name = "AccessOS-live") { handle.run() }
    }

    override fun cancel() {
        val handle = active
        active = null
        handle?.close()
    }

    private inner class Connection(private val profile: Int, val event: (LiveEvent) -> Unit) {
        private val socket = LocalSocket()
        private val audio = DuplexAudio()
        private val stopped = AtomicBoolean()
        private val outbound = ArrayBlockingQueue<JSONObject>(24)
        @Volatile private var writer: Thread? = null
        @Volatile private var generation = 0L
        @Volatile private var captured = false
        private val order = LiveFrameOrder(source)
        private val session91 = Handoff91.audio.permit()
        private val transport = checkNotNull(Handoff91.audio.reserve(session91) { close() })
        private val waiting = WaitVoice(schedule = { ms, task ->
            val action = Runnable { task() }
            main.postDelayed(action, ms)
            val remove: () -> Unit = { main.removeCallbacks(action) }
            remove
        }, play = { stage ->
            val pcm = localVoice.prompt(stage)
            if (!stopped.get() && pcm != null && audio.prompt(pcm)) {
                send(JSONObject().put("type", "cue").put("stage", stage)
                    .put("ms", pcm.size * 500 / OUTPUT_RATE))
            }
        })
        private val turnLock = Any()
        private var analysing = false
        private var backgroundWait = false
        private var screenGuard: (() -> Boolean)? = null
        private var lastRead = 0L
        private var lastDrain = 0L

        fun close(reason: String? = null) {
            if (!stopped.compareAndSet(false, true)) return
            waiting.cancel()
            audio.stop()
            outbound.clear()
            writer?.interrupt()
            runCatching { socket.shutdownOutput() }
            runCatching { socket.shutdownInput() }
            transport.released(runCatching { socket.close() }.isSuccess)
            if (reason != null) main.post {
                if (active === this && Handoff91.audio.valid(session91)) {
                    active = null
                    event(LiveEvent.End(reason))
                }
            }
        }

        private fun emit(value: LiveEvent, turn: Long? = null) {
            main.post {
                if (active === this && Handoff91.audio.valid(session91) && !stopped.get() && (turn == null || turn == generation)) event(value)
            }
        }

        private fun send(message: JSONObject) {
            if (!stopped.get() && !outbound.offer(message)) close("error")
        }

        fun run() {
            try {
                check(!stopped.get() && Handoff91.audio.valid(session91))
                socket.connect(LocalSocketAddress("pl.accessos.bridge", LocalSocketAddress.Namespace.ABSTRACT))
                socket.soTimeout = 65_000
                val output = socket.outputStream
                val input = socket.inputStream.buffered()
                fun write(value: JSONObject) {
                    check(!stopped.get() && Handoff91.audio.valid(session91))
                    output.write((value.toString() + "\n").toByteArray())
                    output.flush()
                }
                verifyBridge(input, pairing.token, ::write)
                val request = JSONObject().put("type", "open").put("mode", source.wire)
                    .put("token", pairing.token).put("style", profile)
                if (extended != null) request.put("capabilities", JSONArray(permitted.sorted()))
                write(request)
                writer = thread(start = false, name = "AccessOS-uplink") {
                    try {
                        while (!stopped.get()) write(outbound.take())
                    } catch (_: Exception) { close("error") }
                }.also { it.start() }
                if (stopped.get()) writer?.interrupt()
                while (!stopped.get()) receive(frame(input))
            } catch (_: Exception) { close("error") }
            finally { runCatching { socket.close() } }
        }

        private fun receive(message: Map<String, Any>) {
            val type = message.getValue("type") as String
            if (stopped.get()) return
            val wasPlaying = order.playing
            order.accept(type, captured)
            if (type == "end") {
                require(message.size == 2)
                close(message.getValue("reason") as String)
                return
            }
            if (type == "listening") {
                require(message.size == 1)
                audio.start({ bytes ->
                    if (!captured) {
                        emit(LiveEvent.Listening)
                        captured = true
                    }
                    send(JSONObject().put("type", "pcm").put("data", Base64.encodeToString(bytes, Base64.NO_WRAP)))
                }, { close("error") })
                return
            }
            when (type) {
                "speech" -> {
                    require(message.size == 1)
                    synchronized(turnLock) {
                        generation++
                        backgroundWait = false
                        screenGuard = null
                        waiting.cancel()
                    }
                    audio.interrupt()
                    emit(LiveEvent.Speech)
                }
                "processing" -> {
                    require(message.size == 1)
                    synchronized(turnLock) {
                        backgroundWait = false
                        waiting.begin()
                    }
                    emit(LiveEvent.Processing)
                }
                "stage" -> {
                    val stage = message.getValue("stage") as String
                    require(message.size == 2 && stage in waitPhrases)
                    waiting.stage(stage)
                }
                "planning" -> {
                    require(message.size == 1)
                    waiting.stage("details")
                    emit(LiveEvent.Planning, generation)
                }
                "job" -> {
                    val state = message.getValue("state") as String
                    require(message.size == 2 && state in setOf("running", "ready", "idle"))
                    synchronized(turnLock) {
                        analysing = state == "running"
                        if (analysing) waiting.stage("long")
                        else if (backgroundWait) waiting.ready()
                    }
                    emit(LiveEvent.Job(state))
                }
                "tool" -> {
                    val name = message.getValue("name") as String
                    require(message.size == 3 && message["id"] == ++lastRead && lastRead <= 64 && name in permitted)
                    if (stopped.get()) return
                    val page = if (name == "screen") ScreenLab.playbackGuard() else null
                    val reading = extended?.read(name) ?: tools.read(name)
                    if (page != null && reading.optString("status") in setOf("ok", "empty")) {
                        val turn = generation
                        screenGuard = {
                            if (page()) true else synchronized(turnLock) {
                                if (turn == generation) close("changed")
                                false
                            }
                        }
                    }
                    emit(LiveEvent.Source(name, reading.has("unavailable") ||
                        (name == "screen" && reading.optString("status") != "ok")), generation)
                    if (!stopped.get()) send(JSONObject().put("type", "result").put("id", lastRead)
                        .put("value", reading))
                }
                "audio" -> {
                    val data = message.getValue("data") as String
                    require(message.size == 2 && data.length in 4..32768)
                    val pcm = Base64.decode(data, Base64.NO_WRAP)
                    require(pcm.size % 2 == 0 && Base64.encodeToString(pcm, Base64.NO_WRAP) == data)
                    if (!wasPlaying) {
                        waiting.ready()
                        emit(LiveEvent.Speaking, generation)
                    }
                    audio.play(pcm, screenGuard)
                }
                "drain" -> {
                    require(message.size == 2 && message["id"] == ++lastDrain)
                    val id = lastDrain
                    val turn = generation
                    val current = screenGuard
                    audio.drain {
                        synchronized(turnLock) {
                            if (turn != generation || stopped.get()) return@drain
                            if (current?.invoke() == false) return@drain
                            if (analysing && !stopped.get()) {
                                backgroundWait = true
                                waiting.begin()
                                waiting.stage("long")
                                if (stopped.get()) waiting.cancel()
                            }
                            emit(LiveEvent.Played, turn)
                            send(JSONObject().put("type", "played").put("id", id))
                        }
                    }
                }
                else -> error("Invalid voice frame")
            }
        }
    }
}
