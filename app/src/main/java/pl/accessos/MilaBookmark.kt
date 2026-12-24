package pl.accessos

/** A single in-memory bookmark for validated explanations only. No local readings. */
internal class MilaBookmark {
    private var current: String? = null
    private var pending = emptyList<String>()
    val available get() = pending.isNotEmpty()
    fun start(text: String) { current = text }
    fun completed() { current = null }
    fun pause(rest: List<String>) {
        val first = current ?: return
        pending = listOf(first) + rest
        current = null
    }
    fun take() = pending.also { pending = emptyList() }
    fun clear() { current = null; pending = emptyList() }
}