package pl.accessos

/** Task-local ordinals. No Android objects, labels, packages, boxes or screen hashes. */
internal enum class Motion63 { CLICK, UP, DOWN, LEFT, RIGHT, BACK, TAP, SWIPE_UP, SWIPE_DOWN, SWIPE_LEFT, SWIPE_RIGHT }
internal data class Way63(val motion: Motion63, val slot: Int = -1)
internal data class Passage63(val from: Int, val via: Way63, val to: Int)
internal data class Options63(val here: Int, val graph: List<Passage63>, val choices: List<Way63>)

/** Future App Learning boundary. Hints can only reorder a copy of existing choices. */
internal fun interface Learning63 {
    fun rank(options: Options63): List<Way63>

    companion object {
        // Stateless preference for motions that have led to fewer unchanged trees.
        val local = Learning63 { options ->
            options.choices.sortedBy { way ->
                options.graph.count { it.from == it.to && it.via.motion == way.motion }
            }
        }
    }
}
