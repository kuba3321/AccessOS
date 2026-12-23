package pl.accessos

import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.util.TypedValue
import android.view.Gravity
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.*
import kotlin.math.min
import kotlin.math.roundToInt

private val mint = Color.rgb(102, 245, 206)
private val ink = Color.rgb(11, 20, 31)
private val light = Color.rgb(245, 249, 253)
private val muted = Color.rgb(190, 207, 220)
private val coral = Color.rgb(255, 143, 125)
private fun Context.dp(n: Int) = (n * resources.displayMetrics.density).roundToInt()

// A STOP node can never turn into a microphone, even for a delayed click.
private class TalkButton @JvmOverloads constructor(context: Context, private val active: Boolean = false) : Button(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    var enableAfterMs = 0L

    init {
        background = null
        stateListAnimator = null
        isSoundEffectsEnabled = false
        isHapticFeedbackEnabled = false
        minimumWidth = 0
        minimumHeight = 0
        contentDescription = if (active) "Stop. Zatrzymaj" else "Mów. Uruchom mikrofon"
    }

    override fun performClick(): Boolean {
        if (!isShown || !isEnabled || SystemClock.uptimeMillis() < enableAfterMs) return false
        return super.performClick()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            if (active) {
                performClick()
                return true
            }
            if (event.eventTime < enableAfterMs) return false
        }
        return if (active) true else super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        val scale = min(width, height) / 300f
        canvas.save()
        canvas.translate(width / 2f, height / 2f)
        canvas.scale(scale, scale)
        val accent = if (active) coral else mint
        paint.color = accent
        paint.style = Paint.Style.FILL
        paint.alpha = 15
        canvas.drawCircle(0f, 0f, 148f, paint)
        paint.alpha = 30
        canvas.drawCircle(0f, 0f, 132f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = if (isFocused) 4f else 1f
        paint.alpha = if (isFocused) 255 else 64
        canvas.drawCircle(0f, 0f, 148f, paint)
        paint.style = Paint.Style.FILL
        paint.alpha = if (isPressed) 192 else 255
        canvas.drawCircle(0f, 0f, 116f, paint)

        paint.color = ink
        paint.strokeCap = Paint.Cap.ROUND
        if (active) {
            canvas.drawRoundRect(-27f, -55f, 27f, -1f, 8f, 8f, paint)
        } else {
            canvas.drawRoundRect(-16f, -70f, 16f, -21f, 16f, 16f, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 6f
            canvas.drawArc(-29f, -67f, 29f, -9f, 0f, 180f, false, paint)
            canvas.drawLine(0f, -9f, 0f, 4f, paint)
            canvas.drawLine(-12f, 5f, 12f, 5f, paint)
        }
        paint.style = Paint.Style.FILL
        paint.typeface = Typeface.create("sans", Typeface.BOLD)
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = (32f * resources.configuration.fontScale).coerceIn(30f, 50f)
        canvas.drawText(if (active) "STOP" else "Mów", 0f, 60f, paint)
        canvas.restore()
    }
}

class HomeView @JvmOverloads constructor(
    context: Context,
    onPress: () -> Unit = {},
    onCommand: (String) -> Unit = {},
    onSettings: () -> Unit = {}
) : ScrollView(context) {
    private val column = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
    }
    private fun dp(n: Int) = context.dp(n)
    private fun layout(w: Int = -1, h: Int = -2, weight: Float = 0f) = LinearLayout.LayoutParams(w, h, weight)
    private fun label(value: String, size: Int, tint: Int = light, bold: Boolean = false) =
        TextView(context).apply {
            text = value
            textSize = size.toFloat()
            setTextColor(tint)
            gravity = Gravity.CENTER
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }

    private val title = label("", 38, bold = true)
    private val detail = label("", 19, muted)
    private val primary = FrameLayout(context)
    private val talk = TalkButton(context, false)
    private val stop = TalkButton(context, true).apply { visibility = GONE }
    private val mode = Button(context)
    private var questions = false
    private var previous = Screen()
    private val tests = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private val keys = mutableListOf<Button>()
    private val progress = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
        progressTintList = ColorStateList.valueOf(mint)
        progressBackgroundTintList = ColorStateList.valueOf(0xFF344A57.toInt())
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private val settings = Button(context)
    private val help = label("Spróbuj powiedzieć", 15, muted)
    private val example = label("", 20, bold = true)

    init {
        isFillViewport = true
        setBackgroundColor(ink)
        setOnApplyWindowInsetsListener { _, insets ->
            @Suppress("DEPRECATION")
            setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
            insets
        }
        addView(column, LayoutParams(-1, -2))
        column.setPadding(dp(18), dp(14), dp(18), dp(18))
        val row = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        row.addView(ImageView(context).apply { setImageResource(R.drawable.access) }, layout(dp(44), dp(44)))
        row.addView(label("AccessOS", 22, bold = true).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
        }, layout(0, -2, 1f))
        row.addView(label("●  Offline", 14, mint, true).apply {
            setPadding(dp(13), dp(7), dp(13), dp(7))
            background = rounded(0xFF153531.toInt(), 22)
        }, layout(-2))
        column.addView(row, layout())
        gap(8, 1f)
        title.apply {
            maxLines = 2
            setAutoSizeTextTypeUniformWithConfiguration(23, 40, 1, TypedValue.COMPLEX_UNIT_SP)
        }
        column.addView(title, layout(-1, dp(58)))
        detail.setPadding(dp(5), 0, dp(5), 0)
        detail.minLines = 4
        column.addView(detail, layout())
        gap(5, 0.6f)
        talk.setOnClickListener { if (!previous.active) onPress() }
        stop.setOnClickListener { if (previous.active) onPress() }
        primary.addView(talk, FrameLayout.LayoutParams(-1, -1))
        primary.addView(stop, FrameLayout.LayoutParams(-1, -1))
        val screenWidth = resources.configuration.screenWidthDp
        val diameter = min(294, min(screenWidth - 36, (resources.configuration.screenHeightDp * 0.33).toInt().coerceAtLeast(210)))
        column.addView(primary, layout(dp(diameter), dp(diameter)))
        gap(8, 0.7f)
        column.addView(help, layout())
        column.addView(progress, layout(-1, dp(15)).apply { setMargins(dp(24), 0, dp(24), 0) })
        column.addView(example, layout())
        settings.apply {
            setText(R.string.open_permissions)
            isAllCaps = false
            setTextColor(mint)
            setOnClickListener { onSettings() }
            visibility = GONE
        }
        column.addView(settings, layout())
        gap(10, 1.2f)
        column.addView(View(context).apply { setBackgroundColor(0xFF2C3C4C.toInt()) }, layout(-1, dp(1)))
        gap(10)
        val category = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        category.addView(label("Test bez mikrofonu", 15, muted, true).apply {
            gravity = Gravity.START
        }, layout(0, -2, 1f))
        category.addView(mode.apply {
            isAllCaps = false
            setTextColor(mint)
            textSize = 16f
            minimumHeight = dp(48)
            setPadding(dp(16), 0, dp(16), 0)
            background = RippleDrawable(ColorStateList.valueOf(0x553FE6BF), rounded(0xFF153531.toInt(), 22), null)
            setOnClickListener {
                questions = !questions
                render(previous)
            }
        }, layout(-2))
        column.addView(category, layout())
        gap(6)
        val stacked = resources.configuration.fontScale > 1.3f || screenWidth < 355
        repeat(2) {
            val strip = LinearLayout(context)
            if (stacked) strip.orientation = LinearLayout.VERTICAL
            repeat(3) {
                val key = Button(context).apply {
                    isAllCaps = false
                    setPadding(dp(2), dp(6), dp(2), dp(6))
                    setTextColor(light)
                    textSize = 17f
                    minHeight = dp(52)
                    minimumHeight = dp(52)
                    background = RippleDrawable(ColorStateList.valueOf(0x553FE6BF), rounded(0xFF223445.toInt(), 14), null)
                    setOnClickListener { onCommand(tag as String) }
                }
                keys.add(key)
                val param = if (stacked) layout() else layout(0, -2, 1f)
                param.setMargins(dp(4), dp(3), dp(4), dp(3))
                strip.addView(key, param)
            }
            tests.addView(strip, layout())
        }
        column.addView(tests, layout())
    }

    private fun rounded(fill: Int, radius: Int) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(radius).toFloat()
    }

    private fun gap(height: Int, weight: Float = 0f) = column.addView(Space(context), layout(-1, dp(height), weight))

    fun render(state: Screen) {
        if (previous.mail != null && state.mail == null) questions = false
        if (previous.active && !state.active) talk.enableAfterMs = SystemClock.uptimeMillis() + 320
        previous = state
        title.text = state.title
        detail.text = state.hint
        stop.visibility = if (state.active) VISIBLE else GONE
        talk.visibility = if (state.active) GONE else VISIBLE
        settings.visibility = if (state.settings) VISIBLE else GONE
        val mark = state.mail
        progress.visibility = if (mark == null) INVISIBLE else VISIBLE
        help.setTextColor(if (mark == null) muted else mint)
        if (mark != null) {
            val number = (state.readingIndex ?: mark.current) + 1
            progress.max = mark.size
            progress.progress = number
            help.text = context.getString(R.string.position, number, mark.size, mark.pace.label)
            example.text = when {
                state.active -> "Naciśnij STOP, aby przerwać"
                mark.finished -> "„Czytaj od początku”"
                else -> "„Czytaj dalej” lub „Zakończ”"
            }
        } else {
            help.text = if (state.active) "Aby przerwać" else "Spróbuj powiedzieć"
            example.text = if (state.active) "Naciśnij STOP" else "„Przeczytaj wiadomość”"
        }
        mode.text = if (questions) "Sterowanie" else "Pytania"
        mode.contentDescription = if (questions) "Pokaż sterowanie bez mikrofonu" else "Pokaż przykładowe pytania"
        mode.isEnabled = !state.active
        val actions = if (questions && mark != null) listOf(
            "Start" to "O której zaczyna się spotkanie?", "Na którą?" to "O której mam tam być?",
            "Miejsce" to "Gdzie się spotykamy?", "Termin" to "Do kiedy mam potwierdzić?",
            "Skąd wiesz?" to "Skąd wiesz?", "Powtórz" to "Powtórz"
        ) else if (questions) listOf(
            "Salon" to "Jaka jest temperatura w salonie?", "A gabinet?" to "A w gabinecie?",
            "Nastawa" to "Jaka jest nastawa w gabinecie?", "Skąd wiesz?" to "Skąd wiesz?",
            "Powtórz" to "Powtórz", "Czytaj mail" to "Przeczytaj wiadomość"
        ) else if (mark == null) listOf(
            "Godzina" to "Która jest godzina?", "Powtórz" to "Powtórz", "Czytaj mail" to "Przeczytaj wiadomość"
        ) else listOf(
            if (mark.finished) "Od nowa" to "Czytaj od początku" else "Dalej" to "Czytaj dalej",
            "Cofnij" to "Wróć o jedno zdanie", "Powtórz" to "Powtórz ostatnie zdanie",
            if (mark.pace == Pace.NORMAL) "Zwolnij" to "Zwolnij" else "Normalnie" to "Normalne tempo",
            "Godzina" to "Która jest godzina?", "Zakończ" to "Zakończ"
        )
        tests.getChildAt(1).visibility = if (actions.size > 3) VISIBLE else GONE
        tests.alpha = if (state.active) 0.6f else 1f
        actions.forEachIndexed { index, (name, command) ->
            keys[index].apply {
                text = name
                tag = command
                contentDescription = "Test bez mikrofonu. $command"
                isEnabled = !state.active && !(!questions && index == 3 && mark?.finished == true)
                setTextColor(when {
                    index == 0 && mark != null -> mint
                    index == 5 && !questions -> coral
                    else -> light
                })
            }
        }
        if (state.active) post { scrollTo(0, (primary.top - height / 4).coerceAtLeast(0)) }
    }
}
