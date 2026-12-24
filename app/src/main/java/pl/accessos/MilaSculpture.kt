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
import kotlin.math.min

internal var Context.reducedMilaMotion: Boolean
    get() = getSharedPreferences("mila_display", Context.MODE_PRIVATE).getBoolean("reduce", false)
    set(value) {
        getSharedPreferences("mila_display", Context.MODE_PRIVATE).edit().putBoolean("reduce", value).apply()
    }

internal fun Context.modeLabel() = type("", 15, Ice.frost, true).apply {
    gravity = Gravity.CENTER
    setPadding(ice(15), ice(8), ice(15), ice(8))
    background = null
}

internal fun TextView.showMode(mode: String) {
    text = mode
    contentDescription = mode
    setTextColor(if (mode == "Online") Ice.iris else Ice.frost)
}

internal class MilaSculpture(context: Context) : View(context) {
    private val light = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(0f, 0f, 112f, 0x20d2d5e0, 0x00d2d5e0, Shader.TileMode.CLAMP)
    }
    private val silver = LinearGradient(0f, -44f, 0f, 48f, Ice.white, 0xff96969f.toInt(), Shader.TileMode.CLAMP)
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shape = ObsidianMotion()
    private var previous = 0L
    @Volatile private var motionAllowed = !context.reducedMilaMotion
    @Volatile private var stage = MilaStage.READY
    @Volatile private var sample = 0f
    @Volatile private var updated = 0L

    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }

    fun setMotionAllowed(enabled: Boolean) {
        motionAllowed = enabled
        if (!enabled) sample = 0f
        invalidate()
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
        sample = 0f
        stage = next
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val scale = min(width / 252f, height / 166f)
        if (scale <= 0f) return
        val now = SystemClock.uptimeMillis()
        val animate = motionAllowed && ValueAnimator.areAnimatorsEnabled()
        val level = traceAmplitude(sample, now - updated, animate)
        val moving = shape.frame(stage, level, now - previous, animate)
        previous = now
        if ((moving || level > 0f) && isShown && animate) postInvalidateOnAnimation()
        canvas.save()
        canvas.translate(width / 2f, height / 2f)
        canvas.scale(scale, scale)
        canvas.save()
        canvas.scale(1f, .73f)
        canvas.drawCircle(0f, 0f, 112f, light)
        canvas.restore()
        pen.shader = if (stage == MilaStage.ERROR) null else silver
        pen.color = if (stage == MilaStage.ERROR) Ice.warm else Ice.white
        for (bar in shape.bars) {
            val radius = 4.7f
            pen.alpha = (255 * bar.opacity).toInt()
            canvas.drawRoundRect(bar.x - radius, bar.y - bar.height / 2,
                bar.x + radius, bar.y + bar.height / 2, radius, radius, pen)
        }
        canvas.restore()
    }
}
