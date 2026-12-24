package pl.accessos

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Build
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.lang.ref.WeakReference

class LabScreenService : AccessibilityService() {
    internal companion object {
        @Volatile var connection = WeakReference<LabScreenService>(null)
            private set
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        disconnect()
        if (Build.VERSION.SDK_INT < 33 || !labAllowed()) return
        try {
            if (serviceInfo?.packageNames?.singleOrNull() == LAB_PACKAGE && setCacheEnabled(false)) {
                connection = WeakReference(this)
            }
        } catch (_: RuntimeException) {
            disconnect()
        }
    }

    // Events never trigger a read. No event, node or text is retained.
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() {
        if (connection.get() === this) connection = WeakReference(this)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        disconnect()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        disconnect()
        super.onDestroy()
    }

    private fun disconnect() {
        if (connection.get() === this) connection = WeakReference(null)
    }

    internal fun sample(window: Int, stage: (String) -> Unit): LabReading {
        stage("cache-or-service")
        val denied = LabReading.Denied
        if (Build.VERSION.SDK_INT < 33 || connection.get() !== this || isCacheEnabled) return denied
        // packageNames filters events only. Verify the active root before any descendant query.
        stage("active-root")
        val root = getRootInActiveWindow(0) ?: return denied
        stage("root-package")
        if (root.packageName?.toString() != LAB_PACKAGE) return denied
        stage("root-window")
        if (root.windowId != window) return denied
        stage("panel-id")
        val id = resources.getResourceName(R.id.lab_screen_panel)
        val panel = root.findAccessibilityNodeInfosByViewId(id).singleOrNull() ?: return denied
        stage("panel-role")
        if (!panel.isField(window, id) || panel.className?.toString() != "android.widget.LinearLayout") {
            return denied
        }
        stage("panel-count")
        if (panel.childCount == 0) return LabReading.Empty
        val ids = intArrayOf(R.id.lab_screen_title, R.id.lab_screen_first, R.id.lab_screen_second)
        if (panel.childCount != ids.size) return denied
        var confirmation = false
        val labels = ids.mapIndexed { index, field ->
            stage("child-$index")
            val node = panel.getChild(index, 0) ?: return denied
            stage("child-attributes-$index")
            if (!node.isField(window, resources.getResourceName(field)) || node.childCount != 0) return denied
            stage("child-role-$index")
            when (node.className?.toString()) {
                "android.widget.TextView" -> if (!node.isEnabled) return denied
                "android.widget.Button" -> {
                    if (field != R.id.lab_screen_second || node.isEnabled) return denied
                    confirmation = true
                }
                else -> return denied
            }
            stage("child-label-$index")
            val label = node.text ?: return denied
            if (label.length !in 1..32) return denied
            label.toString()
        }
        stage("allowlist")
        return labReading(labels, confirmation)
    }

    private fun AccessibilityNodeInfo.isField(window: Int, id: String): Boolean =
        packageName?.toString() == LAB_PACKAGE && windowId == window && viewIdResourceName == id &&
            isVisibleToUser && !isPassword && !isEditable && !isClickable && !isLongClickable
}
