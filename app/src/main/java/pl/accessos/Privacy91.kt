package pl.accessos

/**
 * One process, one audio boundary. Permits belong to the generation in which a
 * listen was requested, not the generation in which the decoder finally runs.
 * Reserve before starting hardware. Only the worker which closed it can release.
 */
internal class Privacy91 {
    companion object {
        fun windowAllowed(pkg: String, screen: View60?) =
            screen != null && screen.pkg == pkg && screen.window >= 0 && Guard60.safe(screen)
    }

    private var generation: Any? = Any()
    private var owner: Handoff91.Ticket? = null
    private var caption: CaptionSilence? = null
    private var confirmed = false
    private var failed = false
    private val open = mutableMapOf<Lease, () -> Unit>()

    inner class Lease {
        fun released(ok: Boolean = true) = synchronized(this@Privacy91) {
            if (open.remove(this) != null) {
                if (!ok) fault()
                reopenIfIdle()
            }
        }
    }

    private fun reopenIfIdle() {
        if (!failed && owner == null && generation == null && open.isEmpty()) generation = Any()
    }

    @Synchronized fun permit() = generation
    @Synchronized fun valid(permit: Any?) = permit != null && permit === generation
    // The controller can still read locally under a caption hold. A queued
    // speech result cannot cross that boundary in either direction.
    @Synchronized fun voiceAllowed(permit: Any?) = caption == null && valid(permit)

    // Keep the controller's permit alive for local OCR and playback. Only the
    // owner of this exact hold may retire the generation when the task ends.
    class CaptionSilence private constructor(private val gate: Privacy91) : AutoCloseable {
        fun current(): Boolean = synchronized(gate) { gate.caption === this }

        override fun close() = synchronized(gate) {
            if (gate.caption === this) {
                gate.caption = null
                // Invalidate queued requests from both before and during OCR.
                gate.generation = Any()
            }
        }

        companion object {
            internal fun acquire(gate: Privacy91, permit: Any?): CaptionSilence? = synchronized(gate) {
                if (!gate.valid(permit) || gate.failed || gate.owner != null || gate.caption != null ||
                    gate.open.isNotEmpty()) return@synchronized null
                CaptionSilence(gate).also { gate.caption = it }
            }
        }
    }

    @Synchronized fun silenceForCaption(permit: Any?): CaptionSilence? = CaptionSilence.acquire(this, permit)

    @Synchronized fun reserve(permit: Any?, stop: () -> Unit): Lease? {
        if (!voiceAllowed(permit)) return null
        return Lease().also { open[it] = stop }
    }

    // The local decoder uses the ticket directly. A network permit stays unavailable.
    @Synchronized fun reserveLocal(ticket: Handoff91.Ticket, stop: () -> Unit): Lease? {
        if (caption != null || !ready(ticket)) return null
        return Lease().also { open[it] = stop }
    }

    @Synchronized fun healthy(ticket: Handoff91.Ticket?) = owns(ticket) && !failed
    @Synchronized fun localAllowed(ticket: Handoff91.Ticket?) = healthy(ticket) && confirmed

    // Only the non-blocking socket enqueue runs under the lock. Never call Android,
    // a decoder, a blocking write or a window inspection while holding this lock.
    @Synchronized fun send(permit: Any?, enqueue: () -> Boolean) = voiceAllowed(permit) && enqueue()

    fun block(): Handoff91.Ticket? {
        val ticket = Handoff91.Ticket()
        val stops = synchronized(this) {
            if (generation == null) return null
            caption = null
            generation = null
            owner = ticket
            confirmed = false
            open.values.toList()
        }
        stops.forEach { stop -> runCatching(stop).onFailure { fault() } }
        return ticket
    }

    @Synchronized fun fault() {
        caption = null
        failed = true
        generation = null
    }

    @Synchronized fun owns(ticket: Handoff91.Ticket?) = ticket != null && owner === ticket
    @Synchronized fun confirm(ticket: Handoff91.Ticket): Boolean {
        if (!healthy(ticket) || open.isNotEmpty()) return false
        confirmed = true
        return true
    }

    @Synchronized fun ready(ticket: Handoff91.Ticket?) = localAllowed(ticket) && open.isEmpty()
    fun end(ticket: Handoff91.Ticket?): Boolean {
        val stopLocal = synchronized(this) {
            if (!owns(ticket)) return false
            val stop = if (confirmed) open.values.singleOrNull() else null
            owner = null
            confirmed = false
            reopenIfIdle()
            stop
        }
        if (stopLocal != null) runCatching(stopLocal).onFailure { fault() }
        return true
    }
}
