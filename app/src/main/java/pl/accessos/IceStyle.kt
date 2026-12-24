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
    const val night = 0xff0c0f13.toInt()
    const val surface = 0xff171c22.toInt()
    const val stroke = 0xff333d47.toInt()
    const val white = 0xfff1f5fb.toInt()
    const val quiet = 0xffadb9c6.toInt()
    const val frost = 0xffa4d8ff.toInt()
    const val ink = 0xff0a1a28.toInt()
    const val warm = 0xffffb9ae.toInt()
    val medium: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
}

internal fun Context.ice(n: Int) = (n * resources.displayMetrics.density).roundToInt()

internal fun Context.surface(fill: Int, radius: Int, edge: Int? = null) = GradientDrawable().apply {
    setColor(fill)
    cornerRadius = ice(radius).toFloat()
    if (edge != null) setStroke(ice(1).coerceAtLeast(1), edge)
}

internal fun Context.touch(fill: Int = Ice.surface, radius: Int = 16) = RippleDrawable(
    ColorStateList.valueOf(0x447cb6dd), surface(fill, radius), surface(Ice.white, radius)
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

internal enum class Glyph { MARK, MIC, STOP, SETUP, BACK, NEXT, DOWN, UP, CLOSE, INFO }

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
        val pad = context.ice(if (compact) 12 else 30)
        val height = context.ice(if (compact) 48 else 68)
        isAllCaps = false
        text = if (stop) "STOP" else "Mów"
        contentDescription = if (stop) "Stop. Zatrzymaj" else "Mów. Uruchom mikrofon"
        setTextColor(Ice.ink)
        typeface = Ice.medium
        textSize = if (compact) 15f else 21f
        letterSpacing = if (stop) 0.035f else 0f
        setSingleLine()
        setPadding(pad, 0, pad, 0)
        setCompoundDrawablesRelative(
            IceIcon(context, if (stop) Glyph.STOP else Glyph.MIC, Ice.ink, if (compact) 18 else 24), null, null, null
        )
        compoundDrawablePadding = context.ice(if (compact) 6 else 10)
        stateListAnimator = null
        background = context.touch(if (stop) Ice.white else Ice.frost, 48)
        isSoundEffectsEnabled = false
        isHapticFeedbackEnabled = false
        minHeight = height
        minimumHeight = height
        minWidth = 0
        minimumWidth = 0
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
