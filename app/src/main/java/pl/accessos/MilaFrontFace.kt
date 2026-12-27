package pl.accessos

import android.view.Gravity
import android.widget.LinearLayout

/** Full screen. Unclaimed touches still reach LivePanel's immediate STOP. */
internal class MilaFrontFace(
    owner: android.content.Context,
    private val online: Boolean,
    stop: VoiceAction,
    private val talk: VoiceAction
) : LinearLayout(owner) {
    var onPrivatePause: (() -> Unit)? = null
    private val pause = android.widget.Button(owner).apply {
        text="Wstrzymaj odczyt"
        isAllCaps=false
        textSize=17f
        setTextColor(Ice.white)
        background=owner.touch()
        minimumHeight=owner.ice(54)
        visibility=GONE
        filterTouchesWhenObscured=true
        setOnClickListener { onPrivatePause?.invoke() }
    }
    private val config = resources.configuration
    private val short = config.screenHeightDp < 560
    private val compact = short || config.screenWidthDp < 355 || config.fontScale > 1.3f
    private val art = MilaSculpture(owner)
    private val status = owner.type("", if (compact) 22 else 36, strong = true).apply {
        id = generateViewId()
        letterSpacing = -.032f
        isAccessibilityHeading = true
        accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_NONE
    }
    private val detail = owner.type("", 17, Ice.quiet)
    private fun gap(weight: Float) = addView(android.widget.Space(context), LayoutParams(-1, 0, weight))
    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        background = context.milaBackground()
        if (!short) {
            val header = LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(owner.ice(24), owner.ice(14), owner.ice(10), 0)
                addView(owner.type("Mila", 24, strong = true).apply {
                    gravity = Gravity.START
                    letterSpacing = -.025f
                }, LayoutParams(0, -2, 1f))
                addView(owner.modeLabel().apply { showMode(if (online) "Online" else "Lokalnie") })
            }
            header.getChildAt(0).id = generateViewId()
            stop.accessibilityTraversalBefore = header.getChildAt(0).id
            addView(header, LayoutParams(-1, -2))
        } else stop.accessibilityTraversalBefore = status.id
        gap(.85f)
        if (!short) {
            addView(art, LayoutParams(-1, 0, 1.65f))
            gap(.28f)
        }
        addView(status, LayoutParams(-1, -2).apply { setMargins(owner.ice(16), 0, owner.ice(16), 0) })
        addView(detail, LayoutParams(-1, -2).apply {
            setMargins(owner.ice(20), owner.ice(12), owner.ice(20), 0)
        })
        gap(1.65f)
        addView(pause,LayoutParams(-1,-2).apply{setMargins(owner.ice(24),0,owner.ice(24),owner.ice(10))})
        addView(talk, LayoutParams(-2, -2).apply { bottomMargin = owner.ice(12) })
        stop.apply {
            text = "Zakończ rozmowę"
            contentDescription = "Stop. Zakończ rozmowę"
            setSingleLine(false)
            textSize = if (compact) 16f else 19f
            setPadding(owner.ice(20), owner.ice(10), owner.ice(20), owner.ice(10))
            setCompoundDrawablesRelative(IceIcon(owner, Glyph.STOP, Ice.ink, 20), null, null, null)
            addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                val labelWidth = paint.measureText(text.toString()).toInt() + owner.ice(32)
                val desired = ((width - labelWidth) / 2).coerceIn(owner.ice(12), owner.ice(90))
                if (paddingLeft != desired) setPadding(desired, paddingTop, desired, paddingBottom)
            }
        }
        addView(stop, LayoutParams(-1, -2).apply {
            val side = owner.ice(if (compact) 14 else 24)
            setMargins(side, 0, side, owner.ice(if (short) 6 else 20))
        })
    }

    var cloudMic = false
    var recipient:Recipient70?=null
    fun level(value: Float) = art.level(value)

    fun update(caption: String, waiting: Boolean) {
        status.text = if (waiting) "Mikrofon wyłączony" else caption
        val stage = milaStage(status.text.toString())
        status.setTextColor(if (stage == MilaStage.ERROR) Ice.warm else Ice.white)
        art.stage(status.text.toString())
        val protectedRead = stage == MilaStage.PRIVATE_READ
        pause.visibility=if(protectedRead) VISIBLE else GONE
        val stopHint = "Dotknij Wstrzymaj odczyt, by zadać pytanie."
        status.contentDescription = if (protectedRead && short) "${status.text}. $stopHint" else null
        talk.visibility = if (waiting) VISIBLE else GONE
        detail.visibility = if (short) GONE else VISIBLE
        detail.text = when {
            stage == MilaStage.ERROR -> "Wróć do ekranu głównego i sprawdź połączenie."
            waiting && (context as? MilaFrontActivity)?.memoryAccess81!=null -> {
                val disclosure=if(cloudMic)"ElevenLabs Scribe otrzyma dźwięk. " else ""
                "${disclosure}Pytanie otrzyma ${recipient?.name}. Wpisy pozostaną na telefonie."
            }
            waiting && cloudMic -> "Mów oznacza zgodę na dźwięk dla ElevenLabs Scribe. Tekst otrzyma ${recipient?.name}."
            waiting && recipient!=null -> "Mów oznacza zgodę na przekazanie tekstu. Odbiorca to ${recipient?.name}."
            waiting -> context.getString(R.string.mila_confirm)
            stage == MilaStage.LISTEN -> "Możesz mówić"
            stage == MilaStage.THINK -> "Już sprawdzam"
            stage == MilaStage.TASK -> "Sprawdzam szczegóły"
            protectedRead -> stopHint
            stage == MilaStage.SPEAK -> "Możesz mi przerwać"
            else -> context.getString(R.string.mila_close)
        }
    }
}
