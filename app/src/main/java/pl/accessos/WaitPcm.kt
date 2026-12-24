package pl.accessos

import java.nio.ByteBuffer
import java.nio.ByteOrder

internal val waitPhrases = mapOf(
    "check" to "Już sprawdzam.",
    "search" to "Szukam tych wiadomości.",
    "compare" to "Porównuję obie wiadomości.",
    "details" to "Jeszcze chwilę, sprawdzam szczegóły.",
    "long" to "To zajmuje trochę dłużej."
)

// DuplexAudio owns both sounds. Convert the packaged offline voice once and
// leave a short audible boundary between the prompt and a queued response.
internal fun waitPcm(source: FloatArray, rate: Int): ByteArray {
    require(rate in 8000..48000 && source.size in 2..rate * 5)
    val size = (source.size.toLong() * OUTPUT_RATE / rate).toInt()
    // At most +6 dB for the softer offline voice. Keep headroom on peaks.
    val peak = source.maxOf { kotlin.math.abs(it) }
    require(peak.isFinite() && peak > 0)
    val gain = minOf(2.0, 1.0 / peak)
    val bytes = ByteArray((size + OUTPUT_RATE / 9) * 2)
    val out = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    for (i in 0 until size) {
        val x = i.toDouble() * rate / OUTPUT_RATE
        val start = x.toInt()
        val a = source[start]
        val b = source[minOf(start + 1, source.lastIndex)]
        val v = (a + (b - a) * (x - start)).coerceIn(-1.0, 1.0)
        out.putShort((v * gain * 29000).toInt().toShort())
    }
    return bytes
}
