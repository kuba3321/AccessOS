package pl.accessos

import android.accessibilityservice.AccessibilityService
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.text.TextUtils
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.widget.LinearLayout
import android.widget.TextView

// Main thread only. A task may never resume after losing its STOP.
internal class ControlPanel50(
    private val surface: Surface,
    private val onStop: () -> Unit
) {
    constructor(service: AccessibilityService, onStop: () -> Unit) : this(ControlStrip50(service), onStop)

    interface Surface {
        val ready: Boolean
        fun attach(stop: () -> Unit): Boolean
        fun describe(label: String)
        fun detach()
    }

    private val lifetime = LocalTurnClose {
        try { surface.detach() } catch (_: RuntimeException) {
            // The accessibility window token may already be gone.
        }
    }
    private var attached = false
    private var previous: String? = null

    // The first layout follows addView. Check ready before allowing work.
    val ready: Boolean get() = attached && !lifetime.closed && surface.ready

    fun show(): Boolean {
        if (lifetime.closed) return false
        if (attached) return true
        attached = try { surface.attach { lifetime.close(onStop) } }
            catch (_: RuntimeException) { false }
        if (attached) stage("start") else close()
        return attached && !lifetime.closed
    }

    fun stage(text: String) {
        if (!attached || lifetime.closed) return
        val label = controlLabel50(text)
        if (label == previous) return
        previous = label
        try { surface.describe(label) } catch (_: RuntimeException) {
            lifetime.close(onStop)
        }
    }

    fun confirmation(accept:(()->Unit)?) {
        (surface as? ControlStrip50)?.confirmation(accept)
    }

    fun close() = lifetime.close()
}

private class ControlStrip50(private val service: AccessibilityService) : ControlPanel50.Surface {
    private var strip: LinearLayout? = null
    private lateinit var halt: VoiceAction
    private lateinit var status: TextView
    private val visible = Rect()

    override val ready: Boolean get() {
        if (strip == null || !halt.isAttachedToWindow || !halt.isEnabled ||
            !halt.isShown || halt.windowVisibility != View.VISIBLE) return false
        val target = service.ice(48)
        return halt.getGlobalVisibleRect(visible) && visible.width() >= target && visible.height() >= target
    }

    override fun attach(stop: () -> Unit): Boolean {
        val windows = service.getSystemService(WindowManager::class.java) ?: return false
        status = service.type("", 17, strong = true).apply {
            id = View.generateViewId()
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            isSaveEnabled = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_NONE
        }
        halt = VoiceAction(service, stop = true, compact = true).apply {
            id = View.generateViewId()
            accessibilityTraversalBefore = status.id
            contentDescription = "Stop. Przerwij sterowanie"
            isHapticFeedbackEnabled = true
            textSize = 18f
            minimumWidth = service.ice(116)
            setOnClickListener {
                try { performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY) }
                catch (_: RuntimeException) { /* Stop is independent of haptics. */ }
                stop()
            }
        }
        val labels = LinearLayout(service).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            if (resources.configuration.fontScale <= 1.3f) {
                addView(service.type("Mila", 13, Ice.quiet, strong = true).apply {
                    gravity = Gravity.START or Gravity.CENTER_VERTICAL
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    setCompoundDrawablesRelative(IceIcon(service, Glyph.MARK, Ice.quiet, 16), null, null, null)
                    compoundDrawablePadding = service.ice(5)
                    setPadding(0, 0, 0, service.ice(3))
                })
            }
            addView(status)
        }
        val bar = object : LinearLayout(service) {
            override fun onDetachedFromWindow() {
                super.onDetachedFromWindow()
                if (strip === this) {
                    strip = null
                    stop()
                }
            }
        }.apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isBaselineAligned = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            isSaveFromParentEnabled = false
            background = service.surface(Ice.night, 30, Ice.stroke)
            setPadding(service.ice(20), service.ice(8), service.ice(8), service.ice(8))
            addView(labels, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = service.ice(10) })
            addView(halt, LinearLayout.LayoutParams(-2, service.ice(60)))
            // Unclaimed touches inside the strip have the very same action.
            setOnTouchListener { _, event ->
                if (event.actionMasked == MotionEvent.ACTION_DOWN) halt.performClick()
                true
            }
        }
        strip = bar
        windows.addView(bar, params())
        return bar.parent != null
    }

    @Suppress("DEPRECATION")
    private fun params() = LayoutParams(
        service.ice((service.resources.configuration.screenWidthDp - 24).coerceIn(184, 432)),
        service.ice(76),
        LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCH_MODAL,
        PixelFormat.TRANSLUCENT
    ).apply {
        title = "Mila · Sterowanie"
        gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        y = service.ice(8)
        if (Build.VERSION.SDK_INT >= 30) {
            setFitInsetsTypes(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or
                WindowInsets.Type.ime())
        } else {
            flags = flags or LayoutParams.FLAG_ALT_FOCUSABLE_IM
            softInputMode = LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }
    }

    fun confirmation(accept:(()->Unit)?){
        if(strip==null)return
        status.text=if(accept!=null)"Potwierdź" else "Sprawdzam"
        status.contentDescription=status.text
        val left=status.parent as LinearLayout
        left.minimumHeight=service.ice(58)
        left.importantForAccessibility=if(accept==null)View.IMPORTANT_FOR_ACCESSIBILITY_NO else View.IMPORTANT_FOR_ACCESSIBILITY_YES
        left.contentDescription=if(accept==null)null else "Potwierdź zapowiedziane działanie"
        status.importantForAccessibility=if(accept==null)View.IMPORTANT_FOR_ACCESSIBILITY_YES else View.IMPORTANT_FOR_ACCESSIBILITY_NO
        left.setOnClickListener(if(accept==null)null else View.OnClickListener{
            if(ready){confirmation(null);accept()}
        })
        left.isClickable=accept!=null
        left.isFocusable=accept!=null
    }

    override fun describe(label: String) {
        status.text = label
        status.contentDescription = "Mila. $label."
    }

    override fun detach() {
        val bar = strip ?: return
        strip = null
        halt.isEnabled = false
        bar.visibility = View.INVISIBLE
        if (bar.parent != null) service.getSystemService(WindowManager::class.java)?.removeViewImmediate(bar)
    }
}
