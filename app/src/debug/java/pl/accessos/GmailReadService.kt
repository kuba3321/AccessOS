package pl.accessos

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Rect
import android.net.ConnectivityManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import java.io.File
import java.lang.ref.WeakReference

private const val GMAIL = "com.google.android.gm"

// Enabled only in the special emulator APK. A one-use ticket is written by the
// offline harness AFTER login. Empty/default sessions never traverse Gmail.
internal fun gmailSurface(context: Context): NavSurface? {
    val ticket = File(context.filesDir, "gmail.once")
    if (!ticket.isFile) return null
    val recent = System.currentTimeMillis() - ticket.lastModified() in 0L..30_000L
    check(ticket.delete() && recent)
    return checkNotNull(GmailReadService.ref.get()).arm()
}

internal class GmailReadService : AccessibilityService() {
    companion object {
        internal var ref = WeakReference<GmailReadService>(null)
            private set
    }
    private var revision = 0L
    private var sequence = 0L
    private fun isolated(): Boolean {
        if (Build.VERSION.SDK_INT != 36 || Build.HARDWARE != "ranchu" ||
            applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE == 0) return false
        if (Settings.Global.getInt(contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) != 1 ||
            Settings.Global.getInt(contentResolver, Settings.Global.WIFI_ON, 1) != 0 ||
            getSystemService(ConnectivityManager::class.java).activeNetwork != null) return false
        val gmail = packageManager.getApplicationInfo(GMAIL, 0)
        return gmail.enabled && gmail.flags and ApplicationInfo.FLAG_SYSTEM != 0 &&
            packageManager.getLaunchIntentForPackage(GMAIL)?.component?.packageName == GMAIL
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        if (Build.VERSION.SDK_INT >= 33 && serviceInfo?.packageNames?.singleOrNull() == GMAIL &&
            runCatching { isolated() && setCacheEnabled(false) }.getOrDefault(false)) ref = WeakReference(this)
    }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.packageName?.toString() == GMAIL) ++revision
    }
    override fun onInterrupt() { ++sequence }
    private fun forget() {
        ++sequence
        if (ref.get() === this) ref.clear()
    }
    override fun onUnbind(intent: Intent?): Boolean { forget(); return super.onUnbind(intent) }
    override fun onDestroy() { forget(); super.onDestroy() }

    fun arm(): NavSurface {
        check(ref.get() === this && isolated())
        val key = ++sequence
        val until = SystemClock.elapsedRealtime() + 55_000L
        return object : NavSurface {
            private var checked = false
            override fun snapshot(): NavSnapshot? = runCatching {
                if (key == sequence && ref.get() === this@GmailReadService &&
                    SystemClock.elapsedRealtime() < until) inspect() else null
            }.getOrNull().also {
                if (!checked && it == null) android.util.Log.i("AccessLive", "gmail=" + stage)
                checked = true
            }
            override fun perform(expected: NavSnapshot, step: NavStep) = false
        }
    }

    private fun visibleListRoot(): AccessibilityNodeInfo? {
        if (Build.VERSION.SDK_INT < 33) return null
        var root: AccessibilityNodeInfo? = null
        var focused = false
        for (window in windows) {
            if (window.isInPictureInPictureMode || window.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD ||
                window.type == AccessibilityWindowInfo.TYPE_SPLIT_SCREEN_DIVIDER ||
                window.type == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY) return null
            val front = window.isFocused || window.isActive
            if (front) focused = true
            val app = window.type == AccessibilityWindowInfo.TYPE_APPLICATION
            if (!app && !front && window.type != -1) continue
            val node = window.getRoot(0) ?: return null
            if (node.windowId != window.id) return null
            if (app) {
                if (root != null || node.packageName?.toString() != GMAIL) return null
                root = node
            } else if (node.packageName?.toString() != NAV_ASSISTANT) return null
        }
        return root?.takeIf { focused }
    }

    // Enumerated diagnostics only. Never log node ids, text, account details or exceptions.
    private var stage = "session"
    private fun inspect(): NavSnapshot? {
        stage = "guard"
        if (Build.VERSION.SDK_INT < 33 || !isolated() || isCacheEnabled ||
            getSystemService(KeyguardManager::class.java).isKeyguardLocked ||
            !getSystemService(PowerManager::class.java).isInteractive) return null
        stage = "window"
        val root = visibleListRoot() ?: return null
        val version = revision
        val rows = mutableListOf<Pair<Rect, String>>()
        var visited = 0
        var found = "noList"
        fun visit(node: AccessibilityNodeInfo, depth: Int, inList: Boolean): Boolean {
            stage = "tree"
            if (++visited > 300 || depth > 25 || node.packageName?.toString() != GMAIL ||
                node.windowId != root.windowId || node.childCount !in 0..100) return false
            if (!node.isVisibleToUser) return true
            val id = node.viewIdResourceName.orEmpty()
            stage = "password"
            if (node.isPassword) return false
            stage = "editor"
            if (node.isEditable) return false
            val list = inList || id == "$GMAIL:id/thread_list_view"
            if (list && found == "noList") found = "noRows"
            if (list && id == "$GMAIL:id/viewified_conversation_item_view") {
                found = if (node.childCount == 0) "collapsedRow" else "noSubject"
                stage = "row"
                if (!node.isEnabled || (Build.VERSION.SDK_INT >= 34 && node.isAccessibilityDataSensitive)) return false
                val rect = Rect()
                node.getBoundsInScreen(rect)
                // This Play build exposes the subject as a direct TextView. The
                // aggregate label can contain a full address or hidden preview.
                var subject: String? = null
                for (i in 0 until node.childCount) {
                    val child = node.getChild(i, 0) ?: return false
                    if (child.viewIdResourceName != "$GMAIL:id/subject") continue
                    stage = "subject"
                    if (subject != null || child.packageName?.toString() != GMAIL ||
                        child.windowId != root.windowId || child.isEditable || child.isPassword ||
                        child.className?.toString() != "android.widget.TextView" ||
                        !child.isEnabled || !child.isVisibleToUser ||
                        (Build.VERSION.SDK_INT >= 34 && child.isAccessibilityDataSensitive)) return false
                    subject = child.text?.toString()
                    if (subject.isNullOrBlank()) found = "blank"
                }
                if (!subject.isNullOrBlank() && !rect.isEmpty) rows.add(rect to subject)
                return true
            }
            for (i in 0 until node.childCount) {
                stage = "child"
                if (!visit(node.getChild(i, 0) ?: return false, depth + 1, list)) return false
            }
            return true
        }
        // Query the list directly. No traversal of the toolbar, account switcher
        // or Gmail's editable search field. Reject multiple panes.
        stage = "list"
        val list = root.findAccessibilityNodeInfosByViewId("$GMAIL:id/thread_list_view")
            .singleOrNull() ?: return null
        if (!visit(list, 0, false) || version != revision) return null
        rows.sortBy { it.first.top }
        stage = if (rows.isEmpty()) found else "filteredOut"
        val frame = GmailRows.frame(rows.map { it.second }) ?: return null
        val bounds = rows.flatMap { (r, _) -> listOf(r.left, r.top, r.right, r.bottom) }
        return NavSnapshot(frame, root.windowId, version, bounds)
    }
}
