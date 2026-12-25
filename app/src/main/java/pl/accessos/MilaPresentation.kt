package pl.accessos

import kotlin.math.sqrt

internal fun traceAmplitude(sample: Float, ageMs: Long, motion: Boolean): Float =
    if (!motion || !sample.isFinite() || ageMs !in 0L..120L) 0f else sqrt(sample.coerceIn(0f, 1f))

internal fun homeMode(configured: Boolean, localNext: Boolean, active: Boolean): String =
    if (configured && !localNext && !active) "Online" else "Lokalnie"

internal class ConnectionPresentation(ready: Boolean, stored: Boolean, checking: Boolean) {
    val form = ready
    val enabled = ready && !checking
    val stop = checking
    val disconnect = stored && !checking
}

internal class VoiceShelf(samples: List<String>) {
    // These names only determine placement. An authenticated server response
    // and a local preview are both required before enabling a selection.
    val conversation = listOf("elara", "hekate", "lira").filter { it in samples }
    val previewOnly = samples - conversation.toSet()
}

internal enum class MilaStage(val audio: Boolean = false) {
    READY, LISTEN(true), THINK, TASK, SPEAK(true), PRIVATE_READ, PAUSED, ERROR
}

// Local UI captions only. No user text or audio is classified here.
internal fun milaStage(caption: String) = when {
    caption.startsWith("Słucham") -> MilaStage.LISTEN
    caption.startsWith("Analizuję") -> MilaStage.THINK
    caption.startsWith("Sprawdzam") || caption.startsWith("Wykonuję") -> MilaStage.TASK
    caption.startsWith("Odczytuję lokalnie") -> MilaStage.PRIVATE_READ
    caption.startsWith("Odpowiadam") || caption.startsWith("Odczytuję") -> MilaStage.SPEAK
    caption.startsWith("Wstrzym") || caption.startsWith("Przerwano") -> MilaStage.PAUSED
    caption == "Rozmowa przerwana" || caption.startsWith("Nie udało się") -> MilaStage.ERROR
    else -> MilaStage.READY
}

internal const val MILA_GUIDE_SUMMARY = "Mów otwiera rozmowę. STOP to przycisk Zakończ rozmowę na dole. " +
    "Możesz też dotknąć środka ekranu. Gdy nie ma sieci, wybierz Rozmawiaj bez internetu."
