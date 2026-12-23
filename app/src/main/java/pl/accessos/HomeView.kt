package pl.accessos

import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.util.TypedValue
import android.view.Gravity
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

private class TalkButton(context: Context) : Button(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    var active = false
        set(value) {
            field = value
            contentDescription = if (value) "Stop. Zatrzymaj" else "Mów. Uruchom mikrofon"
            invalidate()
        }

    init {
        background = null
        stateListAnimator = null
        isSoundEffectsEnabled = false
        isHapticFeedbackEnabled = false
        minimumWidth = 0
        minimumHeight = 0
        active = false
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
    private val primary = TalkButton(context)
    private val tests = LinearLayout(context)
    private val settings = Button(context)
    private val help = label("Spróbuj powiedzieć", 15, muted)
    private val example = label("„Która jest godzina?”", 22, bold = true)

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
        gap(18, 1f)
        title.apply {
            maxLines = 2
            setAutoSizeTextTypeUniformWithConfiguration(23, 40, 1, TypedValue.COMPLEX_UNIT_SP)
        }
        column.addView(title, layout(-1, dp(68)))
        detail.setPadding(dp(10), 0, dp(10), 0)
        detail.minLines = 2
        column.addView(detail, layout())
        gap(12, 0.6f)
        primary.setOnClickListener { onPress() }
        val screenWidth = resources.configuration.screenWidthDp
        val diameter = min(312, min(screenWidth - 36, (resources.configuration.screenHeightDp * 0.39).toInt().coerceAtLeast(220)))
        column.addView(primary, layout(dp(diameter), dp(diameter)))
        gap(14, 0.7f)
        column.addView(help, layout())
        gap(5)
        column.addView(example, layout())
        settings.apply {
            setText(R.string.open_permissions)
            isAllCaps = false
            setTextColor(mint)
            setOnClickListener { onSettings() }
            visibility = GONE
        }
        column.addView(settings, layout())
        gap(20, 1.2f)
        column.addView(View(context).apply { setBackgroundColor(0xFF2C3C4C.toInt()) }, layout(-1, dp(1)))
        gap(15)
        column.addView(label("Test bez mikrofonu", 15, muted, true), layout())
        gap(11)
        tests.gravity = Gravity.CENTER
        if (resources.configuration.fontScale > 1.3f || screenWidth < 355) tests.orientation = LinearLayout.VERTICAL
        listOf("Godzina" to "Która jest godzina?", "Powtórz" to "Powtórz", "Czytaj" to "Przeczytaj długi tekst")
            .forEach { (name, command) ->
                val key = Button(context).apply {
                    isAllCaps = false
                    text = name
                    contentDescription = "Test bez mikrofonu. $command"
                    setPadding(dp(4), dp(6), dp(4), dp(6))
                    setTextColor(light)
                    textSize = 17f
                    minHeight = dp(58)
                    minimumHeight = dp(58)
                    background = RippleDrawable(ColorStateList.valueOf(0x553FE6BF), rounded(0xFF223445.toInt(), 16), null)
                    setOnClickListener { onCommand(command) }
                }
                val param = if (tests.orientation == LinearLayout.VERTICAL) layout() else layout(0, -2, 1f)
                param.setMargins(dp(4), dp(3), dp(4), dp(3))
                tests.addView(key, param)
            }
        column.addView(tests, layout())
    }

    private fun rounded(fill: Int, radius: Int) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(radius).toFloat()
    }

    private fun gap(height: Int, weight: Float = 0f) = column.addView(Space(context), layout(-1, dp(height), weight))

    fun render(state: Screen) {
        title.text = state.title
        detail.text = state.hint
        primary.active = state.active
        settings.visibility = if (state.settings) VISIBLE else GONE
        help.text = if (state.active) "Aby przerwać" else "Spróbuj powiedzieć"
        example.text = if (state.active) "Naciśnij STOP" else "„Która jest godzina?”"
        tests.alpha = if (state.active) 0.55f else 1f
        for (i in 0 until tests.childCount) tests.getChildAt(i).isEnabled = !state.active
        if (state.active) post { scrollTo(0, (primary.top - height / 4).coerceAtLeast(0)) }
    }
}
