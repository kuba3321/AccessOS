package pl.accessos

/**
 * At most six 40 ms frames, the same as the existing pre-roll. Full structural
 * verification is performed after collection, immediately before dispatch.
 * Every packet must still belong to this window and its live audio lease.
 */
internal class SpeechBatch178(private val pin:()->Long?, private val inspect:()->Boolean,
                              private val emit:(ByteArray)->Unit) : AutoCloseable {
    private val pending=ArrayList<ByteArray>(6)
    private var revision:Long?=null
    private var closed=false

    fun offer(bytes:ByteArray) {
        try {
            check(!closed && pending.size<6)
            if(pending.isEmpty())revision=checkNotNull(pin())
            check(revision==pin())
            pending.add(bytes)
            if(pending.size==6)flush()
        } catch (problem:Exception) {
            bytes.fill(0)
            close()
            throw problem
        }
    }

    fun flush() {
        check(!closed)
        if(pending.isEmpty())return
        try {
            check(revision!=null && revision==pin() && inspect())
            for(frame in pending) {
                check(revision==pin())
                emit(frame)
            }
        } catch (problem:Exception) {
            close()
            throw problem
        } finally { clear() }
    }

    private fun clear() {
        pending.forEach { it.fill(0) }
        pending.clear()
        revision=null
    }

    override fun close() { closed=true; clear() }
}
