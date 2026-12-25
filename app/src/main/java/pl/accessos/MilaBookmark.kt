package pl.accessos

/** One pause per conversation. Private audio can only leave the private slot via a live grant check. */
internal class MilaBookmark {
    class Local(val remaining: List<String>, val grants: Set<String>, val reading: MilaReading?)
    private var current: String? = null
    private var pending = emptyList<String>()
    private var local: Local? = null
    val available get() = pending.isNotEmpty() || local != null
    fun start(text: String) { current = text }
    fun completed() { current = null }
    fun pause(rest: List<String>) {
        val first = current ?: return
        local = null
        pending = listOf(first) + rest
        current = null
    }
    fun pausePrivate(remaining: List<String>, grants: Set<String>, reading: MilaReading?) {
        require(grants.isNotEmpty() && remaining.isNotEmpty())
        clear()
        local = Local(remaining.toList(), grants.toSet(), reading)
    }
    fun forgetPrivate() { local = null }
    fun checkAccess(allowed: (Set<String>) -> Boolean) {
        if (local?.let { !allowed(it.grants) } == true) forgetPrivate()
    }
    fun takePrivate(allowed: (Set<String>) -> Boolean): Local? {
        checkAccess(allowed)
        return local.also { forgetPrivate() }
    }
    fun take() = pending.also { pending = emptyList() }
    fun clear() { current = null; pending = emptyList(); forgetPrivate() }
}