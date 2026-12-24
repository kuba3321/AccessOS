package pl.accessos

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.TextView
import kotlin.math.min
import kotlin.math.roundToInt

internal object Ice {
    const val night = 0xff070e1c.toInt()
    const val horizon = 0xff14263f.toInt()
    const val surface = 0xff142237.toInt()
    const val stroke = 0xff32435e.toInt()
    const val white = 0xfff4f9ff.toInt()
    const val quiet = 0xffb4c7d9.toInt()
    const val frost = 0xff83f4da.toInt()
    const val ink = 0xff061b25.toInt()
    const val warm = 0xffffb19f.toInt()
    const val iris = 0xffc0baff.toInt()
    val medium: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
}

internal fun Context.ice(n: Int) = (n * resources.displayMetrics.density).roundToInt()

internal fun Context.surface(fill: Int, radius: Int, edge: Int? = null) = GradientDrawable().apply {
    setColor(fill)
    cornerRadius = ice(radius).toFloat()
    if (edge != null) setStroke(ice(1).coerceAtLeast(1), edge)
}

internal fun Context.milaBackground() = GradientDrawable(
    GradientDrawable.Orientation.TOP_BOTTOM,
    intArrayOf(Ice.horizon, Ice.night, Ice.night)
)

private fun Context.voiceActionBackground(stop: Boolean): Drawable {
    val tint = if (stop) intArrayOf(0xffffc6aa.toInt(), Ice.warm) else
        intArrayOf(Ice.frost, 0xff93e5ff.toInt())
    val fill = GradientDrawable(GradientDrawable.Orientation.TL_BR, tint).apply {
        cornerRadius = ice(48).toFloat()
        setStroke(ice(1), 0x55ffffff)
    }
    return RippleDrawable(ColorStateList.valueOf(0x44ffffff), fill, surface(Ice.white, 48))
}

internal fun Context.touch(fill: Int = Ice.surface, radius: Int = 16) = RippleDrawable(
    ColorStateList.valueOf(0x4484f0d8), surface(fill, radius), surface(Ice.white, radius)
)

internal fun Context.type(value: String, size: Int, color: Int = Ice.white, strong: Boolean = false) =
    TextView(this).apply {
        text = value
        textSize = size.toFloat()
        setTextColor(color)
        gravity = Gravity.CENTER
        includeFontPadding = false
        if (strong) typeface = Ice.medium
    }

internal enum class Glyph { MARK, MIC, STOP, SETUP, BACK, NEXT, DOWN, UP, CLOSE, INFO, PHONE, VOICE, LOCAL }

// A single optical grid for the wordmark and the controls. Icons never carry
// a label by themselves; the hosting view supplies text or an accessible name.
internal class IceIcon(context: Context, private val kind: Glyph, tint: Int, size: Int) : Drawable() {
    private val side = context.ice(size)
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = tint
        style = Paint.Style.STROKE
        strokeWidth = 1.8f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()
    init { setBounds(0, 0, side, side) }
    override fun getIntrinsicWidth() = side
    override fun getIntrinsicHeight() = side
    override fun setAlpha(alpha: Int) { pen.alpha = alpha; invalidateSelf() }
    override fun setColorFilter(filter: ColorFilter?) { pen.colorFilter = filter; invalidateSelf() }
    @Deprecated("Android no longer uses drawable opacity")
    override fun getOpacity() = PixelFormat.TRANSLUCENT

    override fun draw(canvas: Canvas) {
        val scale = min(bounds.width(), bounds.height()) / 24f
        canvas.save()
        canvas.translate(bounds.exactCenterX(), bounds.exactCenterY())
        canvas.scale(scale, scale)
        canvas.translate(-12f, -12f)
        fun line(x: Int, y: Int, x2: Int, y2: Int) =
            canvas.drawLine(x.toFloat(), y.toFloat(), x2.toFloat(), y2.toFloat(), pen)
        when (kind) {
            Glyph.MARK -> {
                pen.strokeWidth = 3.2f
                line(2, 17, 8, 6)
                line(8, 18, 15, 5)
                line(16, 11, 20, 18)
            }
            Glyph.MIC -> {
                canvas.drawRoundRect(9f, 2f, 15f, 15f, 3f, 3f, pen)
                canvas.drawArc(5f, 5f, 19f, 19f, 0f, 180f, false, pen)
                line(12, 19, 12, 22)
            }
            Glyph.STOP -> {
                pen.style = Paint.Style.FILL
                canvas.drawRoundRect(4f, 4f, 20f, 20f, 3f, 3f, pen)
            }
            Glyph.SETUP -> {
                line(3, 7, 7, 7); line(13, 7, 21, 7)
                line(3, 17, 12, 17); line(18, 17, 21, 17)
                canvas.drawCircle(10f, 7f, 3f, pen)
                canvas.drawCircle(15f, 17f, 3f, pen)
            }
            Glyph.BACK -> { line(4, 12, 20, 12); line(4, 12, 11, 5); line(4, 12, 11, 19) }
            Glyph.NEXT, Glyph.DOWN, Glyph.UP -> {
                canvas.rotate(when (kind) { Glyph.DOWN -> 90f; Glyph.UP -> -90f; else -> 0f }, 12f, 12f)
                path.rewind()
                path.moveTo(9f, 6f); path.lineTo(15f, 12f); path.lineTo(9f, 18f)
                canvas.drawPath(path, pen)
            }
            Glyph.CLOSE -> { line(6, 6, 18, 18); line(6, 18, 18, 6) }
            Glyph.PHONE -> {
                canvas.drawRoundRect(5f, 2f, 19f, 22f, 3f, 3f, pen)
                line(10, 18, 14, 18)
            }
            Glyph.VOICE -> {
                line(3, 10, 3, 14)
                line(7, 6, 7, 18)
                line(12, 3, 12, 21)
                line(17, 7, 17, 17)
                line(21, 10, 21, 14)
            }
            Glyph.LOCAL -> {
                canvas.drawRoundRect(4f, 10f, 20f, 21f, 3f, 3f, pen)
                canvas.drawArc(7f, 2f, 17f, 14f, 180f, 180f, false, pen)
                line(7, 8, 7, 10)
                line(17, 8, 17, 10)
                line(12, 14, 12, 17)
            }
            Glyph.INFO -> {
                canvas.drawCircle(12f, 12f, 9f, pen)
                line(12, 11, 12, 17)
                canvas.drawPoint(12f, 7f, pen)
            }
        }
        canvas.restore()
    }
}

internal fun Context.iconAction(icon: Glyph, description: String, action: () -> Unit) =
    android.widget.ImageButton(this).apply {
        contentDescription = description
        setImageDrawable(IceIcon(context, icon, Ice.white, 23))
        setPadding(0, 0, 0, 0)
        background = context.touch(0, 28)
        minimumWidth = context.ice(48)
        minimumHeight = context.ice(48)
        setOnClickListener { action() }
    }

// The node and its meaning never change. A delayed STOP must not start a mic.
internal class VoiceAction(context: Context, private val stop: Boolean, compact: Boolean = false) : Button(context) {
    var enableAfterMs = 0L
    init {
        val pad = context.ice(if (compact) 12 else 24)
        val height = context.ice(if (compact) 52 else 72)
        isAllCaps = false
        text = if (stop) "STOP" else "Mów"
        contentDescription = if (stop) "Stop. Zatrzymaj" else "Mów. Uruchom mikrofon"
        setTextColor(Ice.ink)
        typeface = Ice.medium
        textSize = if (compact) 15f else 23f
        letterSpacing = if (stop) 0.035f else 0f
        setSingleLine()
        setPadding(pad, 0, pad, 0)
        setCompoundDrawablesRelative(
            IceIcon(context, if (stop) Glyph.STOP else Glyph.MIC, Ice.ink, if (compact) 18 else 24), null, null, null
        )
        compoundDrawablePadding = context.ice(if (compact) 6 else 10)
        stateListAnimator = null
        background = context.voiceActionBackground(stop)
        isSoundEffectsEnabled = false
        isHapticFeedbackEnabled = false
        minHeight = height
        minimumHeight = height
        minWidth = if (compact) context.ice(48) else context.ice(234)
        minimumWidth = minWidth
    }

    override fun performClick(): Boolean {
        if (!isShown || !isEnabled || SystemClock.uptimeMillis() < enableAfterMs) return false
        return super.performClick()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (stop) {
            if (event.actionMasked == MotionEvent.ACTION_DOWN) performClick()
            return true
        }
        // Consume all events of an old gesture. Passing DOWN to the parent
        // would turn a delayed Mów into a tap on the panel's STOP area.
        if (event.downTime < enableAfterMs) return true
        return super.onTouchEvent(event)
    }
}