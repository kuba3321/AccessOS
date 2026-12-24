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
