package pl.accessos

/** Positions in this request only. Never persist these indexes across selections. */
internal data class Relation71(val index: Int, val target: Int, val kind: String)

/** The owner arms this slot after playback, never when the model merely proposes a question. */
internal class Clarification71(val task: Task50, val seq: Int, val armedAt: Long)

internal class Pending71 {
    private var waiting: Clarification71? = null

    fun arm(task: Task50, seq: Int, now: Long) {
        require(seq >= 0 && now >= 0)
        waiting = Clarification71(task, seq, now)
    }

    fun take(now: Long): Clarification71? {
        val result = waiting ?: return null
        clear()
        return result.takeIf { now >= it.armedAt && now - it.armedAt < 60_000L }
    }

    fun clear() { waiting = null }
}
