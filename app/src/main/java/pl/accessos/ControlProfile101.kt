package pl.accessos

/** Navigation limits are selected locally from the verified task and its original app grants. */
internal enum class ControlProfile101(val steps: Int, val goals: Int, val replans: Int, val ms: Long) {
    SIMPLE(12, 4, 2, 120_000L),
    STANDARD(35, 10, 3, 300_000L),
    COMPLEX(80, 20, 5, 900_000L);

    /** Match the server's validated navigation plan, within the original offer. */
    fun forGoals(count: Int, apps: Int = 1, control: Boolean = false): ControlProfile101 {
        require(count in 1..goals && apps in 1..count)
        val selected = when {
            apps > 1 || count > STANDARD.goals -> COMPLEX
            count > 1 || control -> STANDARD
            else -> SIMPLE
        }
        require(selected <= this)
        return selected
    }

    fun remainingTime(started: Long, now: Long): Long =
        if (started < 0 || now < started) 0 else (ms - (now - started)).coerceAtLeast(0)

    companion object {
        const val MAX_ROUTE_LENGTH = 8_256
        const val MAX_PREREQUISITES = 5

        fun ceiling(apps: Int): ControlProfile101 = when {
            apps > 1 -> COMPLEX
            apps == 1 -> STANDARD
            else -> SIMPLE
        }
    }
}
