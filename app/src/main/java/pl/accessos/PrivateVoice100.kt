package pl.accessos

/**
 * Main looper. One private step owns the process-wide audio lock until a fresh
 * gesture or STOP. A closed cloud ear and its callbacks can never be reused.
 */
internal class PrivateVoice100(
    private val audio: Privacy91,
    private var ear: MilaEar,
    private val fresh: () -> MilaEar,
    private val now: () -> Long,
    private val later: (Long, () -> Unit) -> Unit,
    private val abort: () -> Unit
) : MilaEar {
    private var ticket: Handoff91.Ticket? = null
    private var permit = audio.permit()
    private var allowed: () -> Boolean = { false }
    private var closed = false
    private var finishing = false

    val ready get() = !closed && audio.ready(ticket) && runCatching(allowed).getOrDefault(false)

    override fun start(onReady: () -> Unit, onPartial: (String) -> Unit, onSpeech: () -> Unit,
        onFinal: (String) -> Unit, onError: () -> Unit) {
        val epoch = permit
        fun valid() = !closed && audio.valid(epoch)
        if (!valid()) return
        ear.start({ if (valid()) onReady() }, { if (valid()) onPartial(it) },
            { if (valid()) onSpeech() }, { if (valid()) onFinal(it) }, { if (valid()) onError() })
    }

    override fun speaking(text: String?) {
        if (!closed && audio.valid(permit)) ear.speaking(text)
    }

    // Only device measurements use the transient acoustic shield. A private
    // read instead cancels the entire transport via Privacy91.block().
    fun shield(playing: Boolean) {
        if (!closed && audio.valid(permit)) (ear as? MilaCloudEar)?.shield(playing)
    }

    override fun stop() {
        if (closed) return
        closed = true
        ear.stop()
        audio.end(ticket)
        ticket = null
        allowed = { false }
    }

    private fun reject() {
        if (closed) return
        stop()
        abort()
    }

    fun protect(current: () -> Boolean, begin: () -> Unit) {
        if (closed || !audio.valid(permit)) return reject()
        val key = audio.block() ?: return reject()
        ticket = key
        allowed = current
        ear.stop()
        val deadline = now() + 2_500
        fun watch() {
            if (ticket !== key) return
            if (!ready) return reject()
            later(250, ::watch)
        }
        fun checkRelease() {
            if (ticket !== key) return
            if (!audio.owns(key) || now() >= deadline) return reject()
            if (!audio.confirm(key)) return later(25, ::checkRelease)
            if (!ready) return reject()
            later(250, ::watch)
            // The release callback may run after the stack which validated the plan has returned.
            try { begin() } catch (_: RuntimeException) { reject() }
        }
        checkRelease()
    }

    fun finish(local: Voice, notice: String, arm: (() -> Unit) -> Unit, listen: () -> Unit) {
        val key = ticket ?: return
        if (finishing) return
        if (!ready) return reject()
        finishing = true
        var audible = false
        var answered = false
        fun done(played: Boolean) {
            if (answered || ticket !== key) return
            answered = true
            if (!audible || !played || !ready) return reject()
            arm {
                if (ticket !== key) return@arm
                if (!ready || !audio.end(key)) return@arm reject()
                ticket = null
                finishing = false
                allowed = { false }
                permit = audio.permit() ?: return@arm reject()
                ear = runCatching(fresh).getOrElse { return@arm reject() }
                listen()
            }
        }
        try {
            local.say(notice, 1f, { audible = true }, ::done)
        } catch (_: RuntimeException) {
            reject()
        }
    }
}
