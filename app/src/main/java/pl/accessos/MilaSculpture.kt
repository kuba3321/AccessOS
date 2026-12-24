package pl.accessos

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.view.Gravity
import android.view.View
import android.widget.TextView
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

internal fun Context.modeLabel() = type("", 15, Ice.frost, true).apply {
    gravity = Gravity.CENTER
    setPadding(ice(15), ice(8), ice(15), ice(8))
    background = surface(Ice.surface, 32)
}

internal fun TextView.showMode(mode: String) {
    text = mode
    setTextColor(if (mode == "Online") Ice.iris else Ice.frost)
}

// The sculpture is a status cue, never a microphone meter. A change of stage
// causes one short movement. In silence and on the home screen it stays still.
internal class MilaSculpture(context: Context) : View(context) {
    private val light = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(0f, 0f, 112f, 0x9a246984.toInt(), 0x0008121d, Shader.TileMode.CLAMP)
    }
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.15f
        shader = LinearGradient(-78f, 0f, 78f, 0f, Ice.frost, Ice.iris, Shader.TileMode.CLAMP)
    }
    private val rings = List(32) { i ->
        val k = i / 31.0
        val arch = sin(k * PI)
        Ring(
            (29 * sin((k - .5) * PI)).toFloat(), (82 - 21 * arch).toFloat(),
            (36 + 16 * arch).toFloat(), ((k - .5) * 85).toFloat(),
            (137 + 94 * cos(2 * PI * k)).toInt()
        )
    }
    private data class Ring(val x: Float, val rx: Float, val ry: Float, val angle: Float, val alpha: Int)
    private var motion: ValueAnimator? = null
    private var angle = 0f
    private var target = 0f
    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }

    fun stage(caption: String) {
        val next = when {
            caption.startsWith("Słucham") -> 8f
            caption.startsWith("Analizuję") -> -12f
            caption.startsWith("Sprawdzam") -> 16f
            caption.startsWith("Wykonuję") -> -17f
            caption.startsWith("Odpowiadam") -> 12f
            else -> 0f
        }
        if (next == target) return
        target = next
        motion?.cancel()
        if (!isShown || !isAttachedToWindow || !ValueAnimator.areAnimatorsEnabled()) {
            angle = target
            invalidate()
            return
        }
        motion = ValueAnimator.ofFloat(angle, target).apply {
            duration = 440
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
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val scale = min(width / 224f, height / 156f)
        if (scale <= 0f) return
        canvas.save()
        canvas.translate(width / 2f, height / 2f)
        canvas.scale(scale, scale)
        canvas.save()
        canvas.scale(1f, .68f)
        canvas.drawCircle(0f, 0f, 112f, light)
        canvas.restore()
        for (ring in rings) {
            pen.alpha = ring.alpha
            canvas.save()
            canvas.translate(ring.x, 0f)
            canvas.rotate(ring.angle + angle)
            canvas.drawOval(-ring.rx, -ring.ry, ring.rx, ring.ry, pen)
            canvas.restore()
        }
        canvas.restore()
    }
}
