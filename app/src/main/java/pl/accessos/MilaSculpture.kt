package pl.accessos

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.widget.TextView
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

internal var Context.reducedMilaMotion: Boolean
    get() = getSharedPreferences("mila_display", Context.MODE_PRIVATE).getBoolean("reduce", false)
    set(value) {
        getSharedPreferences("mila_display", Context.MODE_PRIVATE).edit().putBoolean("reduce", value).apply()
    }

internal fun Context.modeLabel() = type("", 15, Ice.frost, true).apply {
    gravity = Gravity.CENTER
    setPadding(ice(15), ice(8), ice(15), ice(8))
    background = surface(Ice.surface, 32)
}

internal fun TextView.showMode(mode: String) {
    text = mode
    setTextColor(if (mode == "Online") Ice.iris else Ice.frost)
}

// A stack of tilted contours. No idle animation or synthetic waveform.
internal class MilaSculpture(context: Context) : View(context) {
    private val light = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(0f, 0f, 139f, 0x862d788a.toInt(), 0x00070e1c, Shader.TileMode.CLAMP)
    }
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.15f
    }
    private fun gradient(a: Int, b: Int) =
        LinearGradient(-104f, 0f, 104f, 0f, a, b, Shader.TileMode.CLAMP)
    private val resting = gradient(Ice.frost, Ice.iris)
    private val listening = gradient(Ice.frost, 0xff8adfff.toInt())
    private val speaking = gradient(0xff97c6ff.toInt(), Ice.iris)
    private val warning = gradient(Ice.warm, Ice.iris)
    private val rings = List(42) { i ->
        val k = i / 41.0
        val arch = sin(k * PI)
        Ring(
            (28 * sin((k - .5) * PI)).toFloat(), (91 - 20 * arch).toFloat(),
            (24 + 24 * arch).toFloat(), ((k - .5) * 70).toFloat(),
            (147 + 89 * cos(2 * PI * k)).toInt()
        )
    }
    private data class Ring(val x: Float, val rx: Float, val ry: Float, val angle: Float, val alpha: Int)
    private var motion: ValueAnimator? = null
    private var angle = 0f
    private var target = 0f
    @Volatile private var stage = MilaStage.READY
    @Volatile private var sample = 0f
    @Volatile private var updated = 0L
    private var energy = 0f
    private var previous = 0L
    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        pen.shader = resting
    }

    @Volatile private var motionAllowed = !context.reducedMilaMotion

    fun setMotionAllowed(enabled: Boolean) {
        motionAllowed = enabled
        if (!enabled) {
            motion?.cancel()
            angle = target
            sample = 0f
            energy = 0f
            invalidate()
        }
    }

    fun level(value: Float) {
        if (!motionAllowed || !stage.audio || !ValueAnimator.areAnimatorsEnabled()) return
        sample = value
        updated = SystemClock.uptimeMillis()
        postInvalidateOnAnimation()
    }

    fun stage(caption: String) {
        val next = milaStage(caption)
        if (next == stage) return
        stage = next
        sample = 0f
        energy = 0f
        pen.shader = when (next) {
            MilaStage.LISTEN -> listening
            MilaStage.THINK, MilaStage.SPEAK -> speaking
            MilaStage.ERROR -> warning
            else -> resting
        }
        target = when (next) {
            MilaStage.LISTEN -> 9f
            MilaStage.THINK -> -15f
            MilaStage.TASK -> 17f
            MilaStage.SPEAK -> -8f
            else -> 0f
        }
        motion?.cancel()
        if (!motionAllowed || !isShown || !isAttachedToWindow || !ValueAnimator.areAnimatorsEnabled()) {
            angle = target
            invalidate()
            return
        }
        motion = ValueAnimator.ofFloat(angle, target).apply {
            duration = 360
            addUpdateListener {
                angle = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        motion?.cancel()
        motion = null
        angle = target
        energy = 0f
        sample = 0f
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val scale = min(width / 278f, height / 184f)
        if (scale <= 0f) return
        val now = SystemClock.uptimeMillis()
        if (motionAllowed && stage.audio && ValueAnimator.areAnimatorsEnabled()) {
            val loudness = traceAmplitude(sample, now - updated, true)
            val delta = (now - previous).coerceIn(1, 60)
            energy += (loudness - energy) * (delta / if (loudness > energy) 48f else 122f).coerceAtMost(1f)
            if (energy < .004f && loudness == 0f) energy = 0f
            if (energy > 0f && isShown) postInvalidateOnAnimation()
        } else energy = 0f
        previous = now
        canvas.save()
        canvas.translate(width / 2f, height / 2f)
        canvas.scale(scale, scale)
        canvas.save()
        canvas.scale(1f, .66f)
        canvas.drawCircle(0f, 0f, 139f, light)
        canvas.restore()
        for (ring in rings) {
            pen.alpha = ring.alpha
            canvas.save()
            canvas.translate(ring.x, -ring.x * .16f)
            canvas.rotate(ring.angle * (1f + energy * .18f) + angle)
            val ry = ring.ry * (1f + energy * .22f)
            canvas.drawOval(-ring.rx, -ry, ring.rx, ry, pen)
            canvas.restore()
        }
        canvas.restore()
    }
}
