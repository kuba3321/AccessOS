package pl.accessos

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Region
import android.os.Build
import android.os.SystemClock
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowInsets
import android.view.animation.PathInterpolator
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

// Only the two rounded foreground controls participate in the session's
// touchable region. The edge light is decorative, including at the corners.
internal class LivePanel(
    context: Context,
    private val onStop: () -> Unit,
    private val onDismiss: () -> Unit
) : FrameLayout(context) {
    private fun dp(value: Int) = context.ice(value)
    private val easing = PathInterpolator(0.20f, 0f, 0.15f, 1f)
    private var nav = false
    private var folded = false
    private val lifetime = LocalTurnClose(::release)
    private val finished get() = lifetime.closed
    private var confirm: (() -> Unit)? = null
    private var caption = ""
    private var targetWidth = 0
    private var resize: ValueAnimator? = null
    private var topInset = 0
    private var bottomInset = 0
    private var sideInset = 0
    private val compact = resources.configuration.screenWidthDp < 355 ||
        resources.configuration.fontScale > 1.32f

    private val edge = object : View(context) {
        private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Ice.frost
            strokeWidth = dp(2).coerceAtLeast(2).toFloat()
        }
        override fun onDraw(canvas: Canvas) {
            val inset = pen.strokeWidth / 2f
            val radius = dp(26).toFloat()
            canvas.drawRoundRect(inset, inset, width - inset, height - inset, radius, radius, pen)
        }
    }
    private val spin = ImageView(context).apply {
        setImageDrawable(IceIcon(context, Glyph.MARK, Ice.frost, 23))
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private val pulse = ValueAnimator.ofFloat(0.55f, 1f).apply {
        duration = 950
        repeatCount = ValueAnimator.INFINITE
        repeatMode = ValueAnimator.REVERSE
        addUpdateListener {
            val amount = it.animatedValue as Float
            edge.alpha = amount
            spin.alpha = amount
            spin.scaleX = 0.85f + 0.15f * amount
            spin.scaleY = spin.scaleX
        }
    }
    private val activity = context.type("", 16, strong = true).apply {
        id = View.generateViewId()
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
        maxLines = 2
        ellipsize = TextUtils.TruncateAt.END
        // Navigation can visit many intermediate nodes. Let the user explore
        // the current label without forcing a spoken announcement at each one.
        accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_NONE
    }
    private val navStop = VoiceAction(context, true, true).apply {
        id = View.generateViewId()
        accessibilityTraversalBefore = activity.id
    }
    private val capsule = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = context.surface(Ice.night, 48, Ice.stroke)
        setPadding(dp(15), dp(6), dp(6), dp(6))
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        addView(spin, LinearLayout.LayoutParams(dp(26), dp(32)))
        addView(activity, LinearLayout.LayoutParams(0, -2, 1f).apply {
            setMargins(dp(10), 0, dp(12), 0)
        })
        addView(navStop, LinearLayout.LayoutParams(-2, -2))
        // Touch anywhere within this capsule for an immediate stop. TalkBack
        // and keyboard activation use the separate labelled STOP button.
        setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_DOWN) navStop.performClick()
            true
        }
    }

    private val bars = AudioTrace(context)
    private val label = context.type("", 16, strong = true).apply {
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
        maxLines = 2
        ellipsize = TextUtils.TruncateAt.END
    }
    private val chevron = ImageView(context).apply {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private val toggle = object : LinearLayout(context) {
        override fun getAccessibilityClassName(): CharSequence = Button::class.java.name
    }.apply {
        id = View.generateViewId()
        gravity = Gravity.CENTER_VERTICAL
        background = context.touch(0, 30)
        minimumHeight = dp(48)
        setPadding(dp(8), 0, dp(4), 0)
        addView(bars, LinearLayout.LayoutParams(dp(36), dp(34)))
        addView(label, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(10) })
        addView(chevron, LinearLayout.LayoutParams(dp(24), dp(28)))
        setOnClickListener {
            if (!nav && !finished && confirm == null) {
                folded = !folded
                updateBar()
            }
        }
    }
    private val stop = VoiceAction(context, true, true).apply {
        id = View.generateViewId()
        accessibilityTraversalBefore = toggle.id
    }
    private val talk = VoiceAction(context, false, true).apply {
        filterTouchesWhenObscured = true
        visibility = GONE
        setOnClickListener {
            val start = confirm
            if (start != null && !finished && !nav) {
                confirm = null
                caption = "Uruchamiam"
                updateBar()
                start()
            }
        }
    }
    private val closeButton = context.iconAction(Glyph.CLOSE, "Zakończ rozmowę i zamknij panel") {
        lifetime.close(onDismiss)
    }
    private val actions = LinearLayout(context).apply {
        gravity = Gravity.CENTER
        addView(closeButton, LinearLayout.LayoutParams(dp(48), dp(48)))
        addView(talk)
        // STOP keeps the outside edge even when a fresh action is required.
        addView(stop)
    }
    private val bar = LinearLayout(context).apply {
        gravity = Gravity.CENTER
        background = context.surface(Ice.surface, 34, Ice.stroke)
        setPadding(dp(9), dp(9), dp(9), dp(9))
        addView(toggle)
        addView(actions)
    }

    init {
        isClickable = false
        isSaveFromParentEnabled = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        // Both buttons are real stop targets throughout the crossfade.
        stop.setOnClickListener { lifetime.close(onStop) }
        navStop.setOnClickListener { lifetime.close(onStop) }
        edge.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        edge.visibility = GONE
        capsule.visibility = GONE
        addView(edge, LayoutParams(-1, -1))
        addView(capsule, LayoutParams(-2, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        addView(bar, LayoutParams(-1, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))
        updateBar()
    }

    fun close() = lifetime.close()

    private fun release() {
        confirm = null
        pulse.cancel()
        resize?.cancel()
        resize = null
        activity.animate().cancel()
        bar.animate().cancel()
        capsule.animate().cancel()
        edge.animate().cancel()
        visibility = INVISIBLE
        caption = ""
        activity.text = ""
        label.text = ""
        toggle.contentDescription = null
    }

    fun confirmStart(action: () -> Unit) {
        if (finished || nav) return
        confirm = action
        armAfterGesture()
        folded = false
        updateBar()
    }

    private fun armAfterGesture() {
        // Ignore the trailing tap of the gesture that brought up ACTION_ASSIST.
        talk.enableAfterMs = SystemClock.uptimeMillis() + ViewConfiguration.getDoubleTapTimeout()
    }

    private fun updateBar() {
        val waiting = confirm != null
        val stacked = (compact || waiting) && !folded
        actions.layoutParams = LinearLayout.LayoutParams(-2,-2).apply {
            gravity = if (stacked) Gravity.END else Gravity.CENTER_VERTICAL
        }
        bar.orientation = if (stacked) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        toggle.layoutParams = when {
            folded -> LinearLayout.LayoutParams(dp(76), dp(48))
            stacked -> LinearLayout.LayoutParams(-1, -2)
            else -> LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6) }
        }
        label.text = if (waiting) "Mikrofon wyłączony" else caption
        toggle.isClickable = !waiting
        toggle.isFocusable = !waiting
        toggle.importantForAccessibility = if (waiting) IMPORTANT_FOR_ACCESSIBILITY_NO else IMPORTANT_FOR_ACCESSIBILITY_YES
        toggle.contentDescription = if (waiting) null
            else caption + if (folded) ". Rozwiń panel" else ". Zwiń panel"
        label.importantForAccessibility = if (waiting) IMPORTANT_FOR_ACCESSIBILITY_YES else IMPORTANT_FOR_ACCESSIBILITY_NO
        label.visibility = if (folded) GONE else VISIBLE
        bars.visibility = if (waiting) GONE else VISIBLE
        chevron.visibility = if (waiting) GONE else VISIBLE
        chevron.setImageDrawable(IceIcon(context, if (folded) Glyph.UP else Glyph.DOWN, Ice.quiet, 20))
        closeButton.visibility = if (folded || waiting) GONE else VISIBLE
        talk.visibility = if (waiting) VISIBLE else GONE
        positionPanels()
    }

    fun render(title: String, navigating: Boolean) {
        if (finished) return
        if (nav == navigating && caption == title) return
        val transition = nav != navigating
        caption = title
        nav = navigating
        if (nav) {
            confirm = null
            activity.text = title
            if (!transition && ValueAnimator.areAnimatorsEnabled()) {
                activity.animate().cancel()
                activity.alpha = 0.48f
                activity.animate().alpha(1f).setDuration(155).setInterpolator(easing).start()
            }
            positionPanels(animate = !transition)
        } else {
            resize?.cancel()
            updateBar()
        }
        if (!transition) return
        pulse.cancel()
        show(bar, !nav)
        show(capsule, nav)
        show(edge, nav)
        if (nav && isAttachedToWindow && ValueAnimator.areAnimatorsEnabled()) pulse.start()
        requestLayout()
    }

    private fun show(view: View, visible: Boolean) {
        view.animate().cancel()
        if (!ValueAnimator.areAnimatorsEnabled() || !isLaidOut) {
            view.alpha = 1f
            view.visibility = if (visible) VISIBLE else GONE
            return
        }
        if (visible) {
            if (view.visibility != VISIBLE) view.alpha = 0f
            view.visibility = VISIBLE
        }
        view.animate().alpha(if (visible) 1f else 0f).setInterpolator(easing)
            .setDuration(if (visible) 180 else 135).withEndAction {
                if (!visible && (view === bar) == nav) {
                    view.visibility = GONE
                    requestLayout() // recompute the session's touchable region
                }
            }.start()
    }

    // Audio callbacks may arrive off the main thread. The view consumes only
    // the most recent level and decays to silence if input stops completely.
    fun level(value: Float) {
        if (!finished) bars.level(value)
    }

    @Suppress("DEPRECATION")
    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        if (Build.VERSION.SDK_INT >= 30) {
            val safe = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            topInset = safe.top
            bottomInset = safe.bottom
            sideInset = maxOf(safe.left, safe.right)
        } else {
            topInset = insets.systemWindowInsetTop
            bottomInset = insets.systemWindowInsetBottom
            sideInset = maxOf(insets.systemWindowInsetLeft, insets.systemWindowInsetRight)
        }
        positionPanels()
        return insets
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        positionPanels()
    }

    private fun positionPanels(animate: Boolean = false) {
        val max = (width - 2 * (sideInset + dp(12))).coerceAtLeast(0)
        if (max == 0) return
        // Do not move the outgoing STOP while it is still visible.
        if (!nav) {
            val dock = bar.layoutParams as LayoutParams
            dock.width = if (folded) LayoutParams.WRAP_CONTENT else minOf(dp(500), max)
            dock.bottomMargin = bottomInset + dp(12)
            bar.layoutParams = dock
            return
        }
        val top = capsule.layoutParams as LayoutParams
        top.topMargin = topInset + dp(8)
        navStop.measure(MeasureSpec.UNSPECIFIED, MeasureSpec.UNSPECIFIED)
        val wanted = minOf(max, dp(74) + navStop.measuredWidth + activity.paint.measureText(caption).roundToInt())
        if (targetWidth != wanted || !animate) {
            resize?.cancel()
            targetWidth = wanted
            if (animate && capsule.width > 0 && ValueAnimator.areAnimatorsEnabled()) {
                resize = ValueAnimator.ofInt(capsule.width, wanted).apply {
                    duration = 210
                    interpolator = easing
                    addUpdateListener {
                        top.width = it.animatedValue as Int
                        capsule.layoutParams = top
                    }
                    start()
                }
            } else {
                top.width = wanted
                capsule.layoutParams = top
            }
        }
        requestLayout()
    }

    fun bounds(): Region {
        // Keep the old control in the hit region until it actually disappears.
        // Never use a bounding rectangle spanning the two controls.
        val result = hitRegion(bar, 34)
        result.op(hitRegion(capsule, 48), Region.Op.UNION)
        return result
    }

    private fun hitRegion(control: View, radiusDp: Int): Region {
        if (control.width <= 0 || control.height <= 0 || !control.isShown) return Region()
        val point = IntArray(2)
        control.getLocationInWindow(point)
        val rect = RectF(point[0].toFloat(), point[1].toFloat(),
            (point[0] + control.width).toFloat(), (point[1] + control.height).toFloat())
        val radius = minOf(rect.height() / 2f, dp(radiusDp).toFloat())
        val path = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
        val clip = Region(point[0], point[1], point[0] + control.width, point[1] + control.height)
        return Region().apply { setPath(path, clip) }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (finished) return
        if (confirm != null) armAfterGesture()
        if (nav && ValueAnimator.areAnimatorsEnabled()) pulse.start()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        lifetime.close(onDismiss)
    }
}

private class AudioTrace(context: Context) : View(context) {
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Ice.frost }
    private val shape = floatArrayOf(.22f, .52f, .78f, .45f, .97f, .68f, .36f, .5f, .17f)
    @Volatile private var sample = 0f
    @Volatile private var updated = 0L
    private var energy = 0f
    private var previous = 0L

    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }

    fun level(value: Float) {
        sample = if (value.isFinite()) value.coerceIn(0f, 1f) else 0f
        updated = SystemClock.uptimeMillis()
        postInvalidateOnAnimation()
    }

    override fun onDraw(canvas: Canvas) {
        val now = SystemClock.uptimeMillis()
        val target = if (now - updated > 120L) 0f else sqrt(sample)
        val step = (now - previous).coerceIn(1, 60)
        previous = now
        energy += (target - energy) * (step / if (target > energy) 40f else 110f).coerceAtMost(1f)
        if (abs(energy - target) < .005f) energy = target
        val unit = width / shape.size.toFloat()
        val r = unit * .31f
        shape.forEachIndexed { index, scale ->
            val x = unit * (index + .5f)
            val h = r + scale * (height / 2f - r) * energy
            canvas.drawRoundRect(x - r, height / 2f - h, x + r, height / 2f + h, r, r, pen)
        }
        if (isShown && (energy > 0f || target > 0f)) postInvalidateOnAnimation()
    }
}
