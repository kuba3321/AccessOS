package pl.accessos

/** Positional checkpoint in the original plan. No UI, command or permission survives here. */
internal data class Resume63(
    val pending: List<Int>,
    val proved: List<Int>,
    val deferred: Int?
) {
    fun hint(): String {
        val total = pending.size + proved.size
        val later = when (deferred) {
            null -> ""
            pending.first() -> " Powrót do odłożonego podcelu."
            else -> " Odłożony punkt $deferred."
        }
        return "Wznowienie. Punkt ${pending.first()} z $total. Potwierdzono ${proved.size}.$later Sprawdź bieżący ekran."
    }
}
