package pl.accessos

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Seven physical bars persist through transitions. The middle three form the orbit. */
internal class ObsidianMotion {
    class Bar(var x: Float, var y: Float, var height: Float, var opacity: Float)
    val bars = Array(7) { i -> Bar((i - 3) * 18f, 0f, resting(i), 1f) }
    private var phase = 0.0
    private fun resting(i: Int) = 11f + (3 - abs(i - 3)) * 3f

    fun frame(stage: MilaStage, amplitude: Float, deltaMs: Long, animate: Boolean): Boolean {
        val delta = deltaMs.coerceIn(0L, 48L)
        val active = stage == MilaStage.THINK || stage == MilaStage.TASK || stage == MilaStage.READY
        val level = if (stage.audio && animate && amplitude.isFinite()) amplitude.coerceIn(0f, 1f) else 0f
        if (animate && (active || level > 0f)) phase += delta * .0029
        val progress = if (animate) 1f - kotlin.math.exp(-delta / 76f) else 1f
        var moving = active && animate
        for (i in bars.indices) {
            val index = i - 3
            val point = abs(index) <= 1
            var x = index * 18f
            var y = 0f
            var h = resting(i)
            var alpha = 1f
            val theta = (if (animate) phase else 0.0) + index * 2 * PI / 3 - PI / 2
            when (stage) {
                MilaStage.THINK -> {
                    h = 11f
                    alpha = if (point) (.7 + .3 * cos(theta)).toFloat() else 0f
                    if (point) {
                        x = (36 * cos(theta)).toFloat()
                        y = (36 * sin(theta)).toFloat()
                    }
                }
                MilaStage.TASK -> {
                    h = 11f
                    alpha = if (point) (.72 + .28 * cos(theta)).toFloat() else 0f
                    if (point) {
                        x = index * 26f
                        if (animate) y = (10 * sin(theta)).toFloat()
                    }
                }
                MilaStage.SPEAK, MilaStage.LISTEN -> {
                    val middle = 3 - abs(index)
                    val variation = (.75 + .25 * sin(phase * 5 + i * 2.4)).toFloat()
                    h = 14f + middle * 6f + level * (12f + middle * 22f) * variation
                }
                MilaStage.ERROR -> h = 10f
                MilaStage.PRIVATE_READ -> h = if (point) 36f else 16f
                MilaStage.PAUSED -> {
                    h = 32f
                    alpha = if (abs(index) == 1) 1f else 0f
                }
                MilaStage.READY -> alpha = if (animate) (.78 + .11 * sin(phase * .55)).toFloat() else .78f
            }
            val bar = bars[i]
            fun ease(from: Float, to: Float): Float {
                if (!animate || abs(from - to) < .003f) return to
                moving = true
                return from + (to - from) * progress
            }
            bar.x = ease(bar.x, x)
            bar.y = ease(bar.y, y)
            bar.height = ease(bar.height, h)
            bar.opacity = ease(bar.opacity, alpha)
        }
        return moving
    }
}
