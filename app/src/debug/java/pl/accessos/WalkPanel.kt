package pl.accessos

import android.accessibilityservice.AccessibilityService
import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.SystemClock
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.roundToInt

// Main-thread, one panel per walk. Supply short operation names only.
// The window has the size of the strip, never the size of the display.
internal class WalkPanel(
    private val service: AccessibilityService,
    private val stop: () -> Unit
) {
    private val windows = service.getSystemService(WindowManager::class.java)
    private fun dp(value: Int) = (value * service.resources.displayMetrics.density).roundToInt()
    private val frost = 0xffa4d8ff.toInt()
    private val medium = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    private var attached = false
    private var closed = false

    @Suppress("DEPRECATION")
    private val params = WindowManager.LayoutParams(
        dp((service.resources.configuration.screenWidthDp - 32).coerceIn(240, 400)),
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        y = dp(108)
        softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        if (Build.VERSION.SDK_INT >= 30) {
            setFitInsetsTypes(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or
                WindowInsets.Type.ime())
        }
        title = "AccessOS · Mila"
    }

    private val activity = object : View(service) {
        private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        override fun onDraw(canvas: Canvas) {
            val motion = ValueAnimator.areAnimatorsEnabled()
            val angle = if (motion) (SystemClock.uptimeMillis() % 1600L) * .225f else -90f
            canvas.save()
            canvas.scale(width / 40f, height / 40f)
            pen.strokeWidth = 2f
            pen.color = 0xff35495a.toInt()
            canvas.drawCircle(20f, 20f, 18f, pen)
            pen.color = frost
            canvas.drawArc(2f, 2f, 38f, 38f, angle, 106f, false, pen)
            pen.strokeWidth = 2.8f
            canvas.drawLine(11f, 24f, 16f, 15f, pen)
            canvas.drawLine(17f, 25f, 23f, 14f, pen)
            canvas.drawLine(24f, 19f, 27f, 25f, pen)
            canvas.restore()
            if (motion && isShown && !closed) postInvalidateOnAnimation()
        }
    }

    private val status = TextView(service).apply {
        textSize = 16f
        setTextColor(0xfff3f8ff.toInt())
        includeFontPadding = false
        maxLines = 2
        ellipsize = TextUtils.TruncateAt.END
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_NONE
        isSaveEnabled = false
    }

    private val halt = object : Button(service) {
        override fun performClick(): Boolean {
            if (!attached || closed || !isShown) return false
            return super.performClick()
        }
        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (event.actionMasked == MotionEvent.ACTION_DOWN) performClick()
            return true
        }
    }.apply {
        text = "STOP"
        contentDescription = "Stop. Zatrzymaj Milę"
        typeface = medium
        textSize = 15f
        setTextColor(0xff091b28.toInt())
        minWidth = 0
        minimumWidth = 0
        minHeight = dp(50)
        minimumHeight = dp(50)
        setPadding(dp(15), 0, dp(15), 0)
        background = GradientDrawable().apply {
            setColor(frost)
            cornerRadius = dp(25).toFloat()
        }
        setCompoundDrawablesRelative(GradientDrawable().apply {
            setColor(0xff091b28.toInt())
            cornerRadius = dp(3).toFloat()
            setBounds(0, 0, dp(13), dp(13))
        }, null, null, null)
        compoundDrawablePadding = dp(7)
        stateListAnimator = null
        isSoundEffectsEnabled = false
        setOnClickListener {
            if (!closed) {
                close()
                stop()
            }
        }
    }

    private val strip = LinearLayout(service).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        isBaselineAligned = false
        isSaveFromParentEnabled = false
        setPadding(dp(15), dp(10), dp(11), dp(10))
        background = GradientDrawable().apply {
            setColor(0xff111820.toInt())
            setStroke(dp(1), 0xff425467.toInt())
            cornerRadius = dp(26).toFloat()
        }
        elevation = dp(6).toFloat()
        activity.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        addView(activity, LinearLayout.LayoutParams(dp(40), dp(40)))
        val copy = LinearLayout(service).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(60)
            addView(TextView(service).apply {
                text = "Mila"
                textSize = 14f
                setTextColor(frost)
                typeface = medium
                includeFontPadding = false
                setPadding(0, 0, 0, dp(3))
            })
            addView(status)
        }
        addView(copy, LinearLayout.LayoutParams(0, -2, 1f).apply {
            setMargins(dp(12), 0, dp(10), 0)
        })
        addView(halt, LinearLayout.LayoutParams(-2, -2))
        if (Build.VERSION.SDK_INT >= 30) setOnApplyWindowInsetsListener { _, insets ->
            // The window manager fits the physical keyboard inset. Leave
            // just a small gap above it to keep the upper content visible.
            val margin = dp(if (insets.isVisible(WindowInsets.Type.ime())) 12 else 108)
            if (params.y != margin) {
                params.y = margin
                post { if (attached && !closed) windows.updateViewLayout(this, params) }
            }
            insets
        }
    }

    fun show(text: String) {
        if (closed) return
        if (attached) return update(text)
        status.text = text
        windows.addView(strip, params)
        attached = true
    }

    fun update(text: String) {
        if (!attached || closed || status.text == text) return
        status.text = text
        if (ValueAnimator.areAnimatorsEnabled()) {
            status.animate().cancel()
            status.alpha = .74f
            status.animate().alpha(1f).setDuration(125).start()
        }
    }

    fun close() {
        if (closed) return
        closed = true
        status.animate().cancel()
        status.text = ""
        if (!attached) return
        attached = false
        try { windows.removeViewImmediate(strip) } catch (_: IllegalArgumentException) {
            // The accessibility service's window token has already gone away.
        }
    }
}
