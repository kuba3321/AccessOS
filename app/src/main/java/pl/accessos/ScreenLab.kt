package pl.accessos

import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.lang.ref.WeakReference
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

internal const val LAB_PACKAGE = "pl.accessos"
private val visit = listOf("Wizyta serwisanta", "Zmień termin", "Potwierdź")
private val timetable = listOf("Rozkład zajęć", "Poprzedni dzień", "Następny dzień")

internal sealed interface LabReading {
    data object Denied : LabReading
    data object Changed : LabReading
    data object Empty : LabReading
    data class Page(val title: String, val options: List<String>, val confirmation: Boolean) : LabReading
}

// Return only a complete, exact tuple of visible node texts. Never substitute a page by index.
internal fun labReading(labels: List<String>, confirmationButton: Boolean): LabReading {
    if (labels.isEmpty() && !confirmationButton) return LabReading.Empty
    if (labels != (if (confirmationButton) visit else timetable)) return LabReading.Denied
    return LabReading.Page(labels.first(), labels.drop(1), confirmationButton)
}

internal fun stableLabReading(current: () -> Boolean, sample: () -> LabReading): LabReading {
    if (!current()) return LabReading.Denied
    return try {
        val first = sample()
        if (!current()) return LabReading.Changed
        if (first == LabReading.Denied) return first
        val second = sample()
        if (current() && first == second) first else LabReading.Changed
    } catch (_: RuntimeException) {
        if (current()) LabReading.Denied else LabReading.Changed
    }
}

internal fun Context.labAllowed() = packageName == LAB_PACKAGE &&
    applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

internal object ScreenLab {
    // Metadata only. A new ticket invalidates in-flight reads even on A -> B -> A.
    private class Ticket(panel: Panel) { val owner = WeakReference(panel) }
    @Volatile private var activeLabTicket: Ticket? = null

    fun panel(context: Context): View = Panel(context)

    // Audio may wait behind a local prompt. Bind it to these weak tickets,
    // never to the page number, the text or a strong reference to an Activity.
    fun playbackGuard(): () -> Boolean {
        val page = activeLabTicket
        val service = LabScreenService.connection
        return { page != null && page === activeLabTicket &&
            service === LabScreenService.connection && service.get() != null }
    }

    fun read(): JSONObject = checkedRead { }

    // Only instrumentation supplies a callback. It gets fixed stage names, never node data.
    internal fun checkedRead(stage: (String) -> Unit): JSONObject {
        val result = snapshot(stage)
        val out = JSONObject()
        return when (result) {
            LabReading.Denied -> out.put("status", "denied")
            LabReading.Empty -> out.put("status", "empty")
            LabReading.Changed -> out.put("status", "changed")
            is LabReading.Page -> out.put("status", "ok").put("title", result.title)
                .put("options", JSONArray(result.options)).put("confirmation", result.confirmation)
        }
    }

    private fun snapshot(stage: (String) -> Unit): LabReading {
        stage("worker-api")
        if (Build.VERSION.SDK_INT < 33 || Looper.myLooper() == Looper.getMainLooper()) return LabReading.Denied
        stage("service")
        val connection = LabScreenService.connection
        val service = connection.get() ?: return LabReading.Denied
        stage("focus")
        val ticket = activeLabTicket ?: return LabReading.Denied
        stage("window-registration")
        val window = registeredWindow(ticket)
        if (activeLabTicket !== ticket || LabScreenService.connection !== connection) return LabReading.Changed
        if (window < 0) return LabReading.Denied
        return stableLabReading(
            current = { activeLabTicket === ticket && LabScreenService.connection === connection &&
                !Thread.currentThread().isInterrupted },
            sample = { service.sample(window, stage) }
        )
    }

    // Android may assign a window id only after the user enables accessibility.
    // Ask the UI for current ownership metadata, never its displayed values.
    private fun registeredWindow(ticket: Ticket): Int {
        val main = Handler(Looper.getMainLooper())
        val check = FutureTask {
            if (activeLabTicket === ticket) ticket.owner.get()?.focusedWindow() ?: -1 else -1
        }
        if (!main.post(check)) return -1
        return try {
            check.get(300, TimeUnit.MILLISECONDS)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            -1
        } catch (_: Exception) {
            -1
        } finally {
            main.removeCallbacks(check)
        }
    }

    // Only the three static text fields are inside lab_screen_panel. The switch is its sibling.
    private class Panel(context: Context) : LinearLayout(context) {
        private val fields = LinearLayout(context).apply {
            id = R.id.lab_screen_panel
            orientation = VERTICAL
            minimumHeight = dp(66)
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        }
        private val next = Button(context).apply {
            id = R.id.lab_screen_switch
            isAllCaps = false
            isSaveEnabled = false
            setPadding(dp(6), 0, dp(6), 0)
            minHeight = dp(48)
            setTextColor(Color.rgb(102, 245, 206))
            setOnClickListener { show((page + 1) % 3) }
        }
        private var page = 0

        init {
            orientation = VERTICAL
            isSaveFromParentEnabled = false
            setPadding(dp(5), dp(4), dp(5), dp(3))
            background = GradientDrawable().apply {
                setColor(Color.rgb(25, 50, 60))
                cornerRadius = dp(14).toFloat()
            }
            addView(fields, LayoutParams(-1, -2))
            addView(next, LayoutParams(-1, -2))
            show(0)
        }

        private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()

        private fun show(index: Int) {
            withdraw()
            page = index
            fields.removeAllViews()
            val ids = intArrayOf(R.id.lab_screen_title, R.id.lab_screen_first, R.id.lab_screen_second)
            val labels = when (index) {
                0 -> visit
                1 -> timetable
                else -> emptyList()
            }
            labels.forEachIndexed { i, label ->
                val field = if (index == 0 && i == 2) confirmation() else TextView(context)
                fields.addView(field.apply {
                    id = ids[i]
                    text = label
                    textSize = if (i == 0) 19f else 16f
                    if (i == 0) typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    setTextColor(Color.WHITE)
                    isAccessibilityHeading = i == 0
                    importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
                }, LayoutParams(-1, -2))
            }
            next.text = if (labels.isEmpty()) context.getString(R.string.lab_screen_blank)
                else context.getString(R.string.lab_screen_next, index + 1)
            refreshTicket()
        }

        // A visible, disabled confirmation control. It has no listener and exposes no click.
        private fun confirmation() = Button(context).apply {
            isAllCaps = false
            isEnabled = false
            isClickable = false
            isLongClickable = false
            isFocusable = false
            stateListAnimator = null
            minHeight = 0
            minimumHeight = 0
            setPadding(0, dp(2), 0, dp(2))
            background = GradientDrawable().apply {
                setColor(Color.rgb(38, 70, 80))
                cornerRadius = dp(8).toFloat()
                setStroke(dp(1), Color.rgb(174, 206, 217))
            }
        }

        private fun withdraw() {
            if (activeLabTicket?.owner?.get() === this) activeLabTicket = null
        }

        private fun focused() = isAttachedToWindow && isShown && hasWindowFocus() &&
            windowVisibility == VISIBLE && context.labAllowed()

        fun focusedWindow(): Int =
            if (Build.VERSION.SDK_INT >= 33 && focused()) AccessibilityNodeInfo(fields).windowId else -1

        private fun refreshTicket() {
            withdraw()
            if (focused()) activeLabTicket = Ticket(this)
        }

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            refreshTicket()
        }

        override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
            super.onWindowFocusChanged(hasWindowFocus)
            refreshTicket()
        }

        override fun onVisibilityAggregated(isVisible: Boolean) {
            super.onVisibilityAggregated(isVisible)
            if (isVisible) refreshTicket() else withdraw()
        }

        override fun onDetachedFromWindow() {
            withdraw()
            super.onDetachedFromWindow()
        }
    }
}
