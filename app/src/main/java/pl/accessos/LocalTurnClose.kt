package pl.accessos

// Main-thread only. The owner may synchronously close the panel when stopping.
// Invalidate input first, stop the session, then release the window exactly once.
internal class LocalTurnClose(private val release: () -> Unit) {
    @Volatile var closed = false
        private set

    fun close(stop: (() -> Unit)? = null) {
        if (closed) return
        closed = true
        try {
            stop?.invoke()
        } finally {
            release()
        }
    }
}
