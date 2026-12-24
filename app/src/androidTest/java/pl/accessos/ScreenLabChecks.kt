package pl.accessos

import android.app.Instrumentation
import android.content.Intent
import android.os.SystemClock
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.FrameLayout
import android.widget.TextView
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicBoolean

// Called only by explicitly selected instrumentation on the isolated AVD.
// No UiAutomation, settings changes, service activation, overlays or cloud connection.
object ScreenLabChecks {
    private var stage = "setup"
    private fun read() = ScreenLab.checkedRead { stage = it }

    fun run(instrumentation: Instrumentation, granted: Boolean) {
        val activity = instrumentation.startActivitySync(
            Intent(instrumentation.targetContext, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        )
        fun ui(action: () -> Unit) {
            var failure: Throwable? = null
            instrumentation.runOnMainSync { runCatching(action).onFailure { failure = it } }
            failure?.let { throw it }
            instrumentation.waitForIdleSync()
        }
        try {
            lateinit var panel: View
            lateinit var next: View
            lateinit var title: TextView
            ui {
                panel = ScreenLab.panel(activity)
                next = panel.requireViewById(R.id.lab_screen_switch)
                title = panel.requireViewById(R.id.lab_screen_title)
                activity.setContentView(FrameLayout(activity).apply {
                    // A matching label outside the permitted subtree must never enter a result.
                    addView(TextView(activity).apply { text = "Potwierdź" })
                    addView(panel, FrameLayout.LayoutParams(-1, -2))
                })
            }
            if (!granted) {
                check(LabScreenService.connection.get() == null) { "Unexpected screen service" }
                only("denied")
                return
            }
            val deadline = SystemClock.uptimeMillis() + 8_000
            var start: JSONObject
            do {
                start = read()
                if (start.optString("status") == "ok") break
                SystemClock.sleep(80)
            } while (SystemClock.uptimeMillis() < deadline)
            check(LabScreenService.connection.get() != null) { "Screen service not connected" }
            visit(start)
            val originalPage = ScreenLab.playbackGuard()
            visit(ScreenLab.read())
            check(originalPage())
            // Change only the accessibility nodes. A local view or fixture fallback would miss it.
            ui {
                val confirm = panel.requireViewById<Button>(R.id.lab_screen_second)
                check(confirm.isShown && !confirm.isEnabled && !confirm.isClickable)
                confirm.accessibilityDelegate = object : View.AccessibilityDelegate() {
                    override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                        super.onInitializeAccessibilityNodeInfo(host, info)
                        info.className = "android.widget.TextView"
                        info.isEnabled = true
                    }
                }
            }
            only("denied")
            ui { panel.requireViewById<Button>(R.id.lab_screen_second).accessibilityDelegate = null }
            ui {
                title.accessibilityDelegate = object : View.AccessibilityDelegate() {
                    override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                        super.onInitializeAccessibilityNodeInfo(host, info)
                        info.text = "Spoza dozwolonego zestawu"
                    }
                }
            }
            only("denied")
            val armed = AtomicBoolean()
            ui {
                title.accessibilityDelegate = object : View.AccessibilityDelegate() {
                    override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                        super.onInitializeAccessibilityNodeInfo(host, info)
                        // Test-only page switch while the service is reading this very node.
                        if (armed.compareAndSet(true, false)) next.performClick()
                    }
                }
            }
            armed.set(true)
            only("changed")
            check(!originalPage())
            check(!armed.get())
            instrumentation.waitForIdleSync()
            verify(read(), "Rozkład zajęć", "Poprzedni dzień", "Następny dzień", false)
            ui { check(next.performClick()) }
            only("empty")
            ui { check(next.performClick()) }
            visit(read())
            check(!originalPage()) // A -> B -> empty -> A must still retire the old answer.
            val reopened = ScreenLab.playbackGuard()
            check(reopened())
            ui { panel.visibility = View.GONE }
            check(!reopened())
            only("denied")
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
        }
    }

    private fun only(status: String) {
        val result = read()
        check(result.length() == 1 && result.optString("status") == status) {
            "Expected $status, received ${result.optString("status")} at $stage"
        }
    }

    private fun visit(result: JSONObject) =
        verify(result, "Wizyta serwisanta", "Zmień termin", "Potwierdź", true)

    private fun verify(result: JSONObject, title: String, first: String, second: String, confirmation: Boolean) {
        check(result.length() == 4 && result.optString("status") == "ok") {
            "Expected screen, received ${result.optString("status")} at $stage"
        }
        check(result.getString("title") == title && result.get("confirmation") == confirmation)
        val options = result.getJSONArray("options")
        check(options.length() == 2 && options.getString(0) == first && options.getString(1) == second)
    }
}
