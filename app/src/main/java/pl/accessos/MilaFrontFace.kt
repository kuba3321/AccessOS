package pl.accessos

import android.view.Gravity
import android.view.View
import android.widget.LinearLayout

/** Full-screen entry only. The system assistant keeps its transparent overlay.
 * Both layouts share the same STOP, consent gate and microphone trace. */
internal class MilaFrontFace(
    owner: android.content.Context,
    private val online: Boolean,
    stop: VoiceAction,
    private val talk: VoiceAction,
    private val trace: View
) : LinearLayout(owner) {
    private val config = resources.configuration
    private val short = config.screenHeightDp < 600
    private val compact = short || config.screenWidthDp < 355 || config.fontScale > 1.3f
    private val art = MilaSculpture(owner)
    private val status = owner.type("", if (compact) 24 else 36, strong = true).apply {
        id = generateViewId()
        letterSpacing = -.032f
        isAccessibilityHeading = true
        // Mila already speaks. Don't talk over her at each step.
        accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_NONE
    }
    private val detail = owner.type("", 17, Ice.quiet)
    private fun area() = LinearLayout(context).apply {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        setPadding(context.ice(16), 0, context.ice(16), 0)
    }
    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        background = context.milaBackground()
        stop.accessibilityTraversalBefore = status.id
        val upper = area()
        val lower = area()
        addView(upper, LayoutParams(-1, 0, 1f))
        addView(stop, LayoutParams(-2, -2))
        addView(lower, LayoutParams(-1, 0, 1f))
        if (!short) {
            upper.addView(owner.modeLabel().apply {
                showMode(if (online) "Online" else "Lokalnie")
                accessibilityTraversalAfter = status.id
            }, LayoutParams(-2, -2).apply { bottomMargin = owner.ice(12) })
        }
        if (!compact && config.screenHeightDp >= 720) {
            // Reserve room for a two-line heading above the fixed centre action.
            val height = ((config.screenHeightDp - 540) / 2).coerceIn(92, 182)
            upper.addView(art, LayoutParams(-1, owner.ice(height)))
        }
        upper.addView(status, LayoutParams(-1, -2))
        lower.addView(talk, LayoutParams(-2, -2))
        lower.addView(trace, LayoutParams(owner.ice(116), owner.ice(58)))
        lower.addView(detail, LayoutParams(-1, -2).apply { topMargin = owner.ice(12) })
    }

    fun level(value: Float) = art.level(value)

    fun update(caption: String, waiting: Boolean) {
        status.text = if (waiting) "Mikrofon wyłączony" else caption
        val stage = milaStage(status.text.toString())
        status.setTextColor(if (stage == MilaStage.ERROR) Ice.warm else Ice.white)
        art.stage(status.text.toString())
        talk.visibility = if (waiting) VISIBLE else GONE
        trace.visibility = if (!short && !waiting && stage.audio) VISIBLE else GONE
        detail.visibility = if (short && waiting) GONE else VISIBLE
        detail.text = when {
            stage == MilaStage.ERROR -> "Wróć do ekranu głównego. Sprawdź połączenie lub wybierz rozmowę bez internetu."
            waiting -> context.getString(R.string.mila_confirm)
            short -> "STOP kończy rozmowę."
            stage == MilaStage.LISTEN -> "Możesz mówić. Dotknij środka ekranu, żeby zakończyć rozmowę."
            else -> context.getString(R.string.mila_close)
        }
    }
}
