package pl.accessos

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.annotation.TargetApi
import android.app.KeyguardManager
import android.graphics.Path
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.view.Display
import android.view.WindowInsets
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo as Node
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction as Action
import android.view.accessibility.AccessibilityWindowInfo as Window

internal class TabBar61 private constructor(private val rows: Int, private val columns: Int) {
    private val cells = mutableMapOf<Int, Item60>()
    private var selectedCount = 0
    private var invalid = false
    fun addExternal(row: Int, column: Int, item: Item60, selected: Boolean) {
        val flags = item.state.split(' ').filter { it.isNotBlank() && !it.startsWith("parent=") }
        if (selected) selectedCount++
        if (!tab(row, column, 1, 1, item.ops, selected) || item.editable || item.slider != null ||
            flags != (if (selected) listOf("selected") else emptyList()) ||
            item.text.length !in 1..48 || !Ground60.safeLabel(item.text) || Mask62.risk(item.text) ||
            cells.put(row * columns + column, item) != null) invalid = true
    }

    fun externalIds(group: List<Item60>): Set<String> {
        if (invalid || cells.size != rows * columns || selectedCount != 1 ||
            cells.values.distinctBy { it.text.trim().lowercase() }.size != cells.size) return emptySet()
        val boxes = mutableListOf<Box60>()
        for (item in cells.values) {
            if (group.singleOrNull { it.id == item.id } != item ||
                !HandsPolicy60.clear(item.box, item.box, boxes)) return emptySet()
            boxes += item.box
        }
        for (caption in group) {
            if (caption in cells.values) continue
            val owner = cells.values.singleOrNull { caption.state == "parent=" + it.id } ?: return emptySet()
            if (caption.ops.isNotEmpty() || caption.editable || caption.slider != null ||
                caption.role !in listOf("TextView", "ImageView") || caption.text != owner.text ||
                !HandsPolicy60.clear(caption.box, owner.box, emptyList())) return emptySet()
        }
        return cells.values.mapTo(mutableSetOf()) { it.id }
    }

    fun tab(row: Int, column: Int, height: Int, width: Int, actions: List<String>, selected: Boolean = false) =
        row in 0 until rows && column in 0 until columns && width == 1 && height == 1 &&
            (actions == listOf("click") || (selected && actions.isEmpty()))

    companion object {
        private val tabClasses = setOf("android.widget.TabWidget",
            "com.google.android.material.tabs.TabLayout", "android.support.design.widget.TabLayout",
            "androidx.appcompat.widget.ScrollingTabContainerView", "com.android.internal.widget.ScrollingTabContainerView")

        fun from(name: String, rows: Int, columns: Int): TabBar61? {
            if (name !in tabClasses || !(rows == 1 && columns in 2..256 || columns == 1 && rows in 2..256)) return null
            return TabBar61(rows, columns)
        }
    }
}

/** Called by the authorised coordinator. Android handles never live beyond a single call. */
internal class Hands60(private val service: AccessibilityService, private val permitted: () -> Boolean = {true}, private val revision: () -> Long) : Observation60, Actuator60 {
    val form=Form63()
    var handoffRequired = false
        private set
    private fun protectedWindow(): Boolean {
        handoffRequired = true
        return false
    }
    override val capabilities = setOf("home","back","click","long","toggle","set_text","progress","up","down","left","right")
    override fun observe(pkg: String): View60? = try {
        if (Build.VERSION.SDK_INT < 34) null else inspect(pkg, null)?.view
    } catch (_: RuntimeException) { null }

    override fun dispatch(before: View60, move: Move60): Dispatch60 {
        if (Build.VERSION.SDK_INT < 34 || move.op !in capabilities) return Dispatch60.UNSUPPORTED
        val fresh = inspect(before.pkg, move.id) ?: return Dispatch60.STALE
        if (move.op == "set_text" && fresh.view.items.singleOrNull { it.id == move.id }?.let { Fields63.offer(fresh.view,it) && Fields63.safeValue(move.value) } != true)
            return Dispatch60.STALE
        if (move.op == "progress" && fresh.view.items.singleOrNull { it.id == move.id }
                ?.let { Slider62.permits(it, move.value) } != true) return Dispatch60.STALE
        if (!HandsPolicy60.permits(before, fresh.view, move) || revision() != before.revision || !permitted()) return Dispatch60.STALE
        val accepted = when (move.op) {
            "home" -> service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
            "back" -> service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
            else -> act(fresh.node ?: return Dispatch60.STALE, move)
        }
        return if (accepted) Dispatch60.ACCEPTED else Dispatch60.UNKNOWN
    }

    private data class Surface(val target: Layer60, val display: Box60, val inner: Box60,
        val blocked: List<Box60>, val dialog: Boolean)
    private data class Capture(val view: View60, val surface: Surface, val node: Node?)
    private fun Rect.box() = Box60(left, top, right, bottom)

    @TargetApi(34)
    private fun displayWindows(): WindowManager? {
        val display = service.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY) ?: return null
        val context = service.createWindowContext(display, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, null)
        return context.getSystemService(WindowManager::class.java)
    }

    private val manager by lazy { if (Build.VERSION.SDK_INT >= 34) displayWindows() else null }

    @TargetApi(34)
    private fun foreground(pkg: String): Pair<Surface, Node>? {
        if (service.isCacheEnabled ||
            service.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked != false ||
            service.getSystemService(PowerManager::class.java)?.isInteractive != true) return null
        val metrics = manager?.maximumWindowMetrics ?: return null
        val screen = metrics.bounds.box()
        if (screen.left != 0 || screen.top != 0 || screen.right <= 0 || screen.bottom <= 0) return null
        val bars = metrics.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
        val inner = Box60(bars.left, bars.top, screen.right - bars.right, screen.bottom - bars.bottom)
        val layers = mutableListOf<Layer60>()
        val blocked = mutableListOf<Box60>()
        var root: Node? = null
        for (window in service.windows.sortedByDescending { it.layer }) {
            if (window.displayId != Display.DEFAULT_DISPLAY || window.isInPictureInPictureMode) return null
            val rect = Rect().apply { window.getBoundsInScreen(this) }
            if (window.type == Window.TYPE_SYSTEM && !window.isActive && !window.isFocused &&
                (rect.bottom <= inner.top || rect.top >= inner.bottom ||
                    rect.right <= inner.left || rect.left >= inner.right)) {
                blocked += rect.box()
                continue
            }
            // Never inspect the keyboard or another system window. Read only root metadata
            // until the package, window stack and active foreground have been checked.
            val overlay = window.type == Window.TYPE_ACCESSIBILITY_OVERLAY
            if ((!overlay && window.type != Window.TYPE_APPLICATION) || rect.isEmpty) return null
            val node = window.getRoot(0) ?: return null
            if (node.windowId != window.id) return null
            val owner = node.packageName?.toString() ?: return null
            if (owner != (if (overlay) service.packageName else pkg)) return null
            if (!overlay && Mask62.forbidden(window.title?.toString().orEmpty())) {
                protectedWindow()
                return null
            }
            if (window.isActive) root = node
            layers += Layer60(window.id, owner, rect.box(), window.isActive, window.isFocused, overlay, window.parent?.id)
        }
        val target = HandsPolicy60.target(layers, pkg, service.packageName) ?: return null
        val front = root ?: return null
        if (front.windowId != target.id) return null
        blocked += layers.takeWhile { it != target }.map { it.box }
        val dialog = layers.last() != target || target.box.left > inner.left || target.box.right < inner.right ||
            target.box.top > inner.top || target.box.bottom < inner.bottom ||
            front.className?.toString()?.endsWith("Dialog") == true
        return Surface(target, screen, inner, blocked, dialog) to front
    }

    @TargetApi(34)
    private fun inspect(pkg: String, requested: String?): Capture? {
        handoffRequired = false
        val rev = revision()
        val (surface, root) = foreground(pkg) ?: return null
        val window = surface.target.id
        val items = mutableListOf<Item60>()
        val system = pkg in Apps60.packages.values
        var selected: Node? = null
        var visited = 0

        fun visit(node: Node, depth: Int, parent: String, tabs: TabBar61? = null, search: Boolean = false): Boolean {
            if (++visited > 512 || depth > 32 || node.windowId != window || node.packageName?.toString() != pkg) return false
            if (!HandsPolicy60.safeInput(node.inputType, node.isPassword, node.isAccessibilityDataSensitive))
                return protectedWindow()
            var context = parent
            val name = node.className?.toString() ?: "View"
            val plainText = node.inputType and android.text.InputType.TYPE_MASK_CLASS == android.text.InputType.TYPE_CLASS_TEXT &&
                when (node.inputType and android.text.InputType.TYPE_MASK_VARIATION) {
                    android.text.InputType.TYPE_TEXT_VARIATION_NORMAL,android.text.InputType.TYPE_TEXT_VARIATION_FILTER -> true
                    else -> false
                }
            val inSearch = search || name in setOf("android.widget.SearchView","androidx.appcompat.widget.SearchView",
                "android.widget.SearchView\$SearchAutoComplete","androidx.appcompat.widget.SearchView\$SearchAutoComplete")
            val resource = node.viewIdResourceName
            val editable = node.isEditable || node.inputType != 0 || name.endsWith("EditText") ||
                node.actionList.any { it.id == Action.ACTION_SET_TEXT.id }
            val metadata = listOfNotNull(name.substringAfterLast('.'), resource?.substringAfterLast('/'),
                node.paneTitle, node.containerTitle, node.tooltipText, node.error).joinToString(" ")
            if (Mask62.forbidden(metadata)) return protectedWindow()
            val cell = node.collectionItemInfo
            // Transparent wrappers may separate a tab from its bar. A nested collection
            // or another actionable item ends that relationship.
            val collection = node.collectionInfo
            val childTabs = when {
                !node.isEnabled || !node.isVisibleToUser -> null
                collection != null -> TabBar61.from(name, collection.rowCount, collection.columnCount)
                cell != null || node.isClickable || node.isLongClickable || editable || node.isScrollable -> null
                else -> tabs
            }
            if (node.isVisibleToUser) {
                val role = Perception62.role(name, pkg, resource)
                val slider = node.slider62()
                val text = listOfNotNull(node.text, node.contentDescription, node.hintText)
                    .map { it.toString().trim() }.filter { it.isNotEmpty() }.distinct().joinToString(" · ")
                    .ifBlank {
                        if (role == "ImageView" || role == "ImageButton" || slider != null)
                            node.tooltipText?.toString()?.trim().orEmpty() else ""
                    }
                val masked = Mask62.risk(metadata)
                val actions = if (masked) emptyList() else node.actions60().keys.toList()
                val state = node.state60(actions.isEmpty(), editable, slider, masked)
                if (Mask62.forbidden("$text $state")) return protectedWindow()
                val rect = Rect().apply { node.getBoundsInScreen(this) }
                val area = surface.target.box
                if (rect.intersect(area.left, area.top, area.right, area.bottom) &&
                    rect.intersect(0, 0, surface.display.right, surface.display.bottom) && !rect.isEmpty) {
                    if (role=="WebView" || text.isNotEmpty() || actions.isNotEmpty() || state.isNotEmpty()) {
                        if (items.size >= 160 || text.length > 512) return false
                        val id = "n" + (items.size + 1).toString().padStart(2, '0')
                        val candidate = !surface.dialog && tabs != null && cell != null && collection == null &&
                            !editable && !node.isCheckable && !node.isLongClickable && !node.isScrollable &&
                            node.rangeInfo == null && text.isNotBlank() &&
                            tabs.tab(cell.rowIndex, cell.columnIndex, cell.rowSpan, cell.columnSpan, actions, node.isSelected)
                        val inferredTab = system && candidate
                        val tags = if (parent.isEmpty()) state else "parent=$parent $state".trim()
                        if (tags.length > 160 || role.length > 64) return false
                        val offeredActions = if (inferredTab && node.isSelected) emptyList() else actions
                        val item = Item60(id, text, if (inferredTab) "Tab" else role, tags, rect.box(), offeredActions,
                            verifiedTab = inferredTab, slider = slider, editable = editable,
                            emptyEditor = editable && plainText && node.isEditable && node.isEnabled &&
                                Fields63.editorLabel(node.text?.toString(),node.hintText?.toString(),
                                    node.contentDescription?.toString(),node.isShowingHintText)==text,
                            searchField = editable && inSearch,
                            editorHint = if (editable && plainText) Fields63.editorLabel(null,node.hintText?.toString(),
                                node.contentDescription?.toString(),false) else null,
                            editorText = if (editable && node.isEditable && plainText && !node.isShowingHintText)
                                node.text?.toString()?.takeIf{it.length in 1..100} else null)
                        items += item
                        if (!system && candidate && node.isEnabled)
                            tabs.addExternal(cell.rowIndex, cell.columnIndex, item, node.isSelected)
                        if (id == requested) selected = node
                        context = id
                    }
                } else if (editable || "masked" in state || Mask62.risk("$text $state")) return false
            }
            val descendants=items.size
            val count = node.childCount
            if (count !in 0..256) return false
            for (index in 0 until count) {
                if (!visit(node.getChild(index, 0) ?: return false, depth + 1, context, childTabs, inSearch)) return false
            }
            val group = items.subList(descendants, items.size)
            if (context != parent && group.size in 1..3)
                items[descendants - 1] = Perception62.caption(items[descendants - 1], group)
            if (!system && collection != null && childTabs != null) {
                val external = childTabs.externalIds(group)
                for (j in descendants until items.size) if (items[j].id in external) {
                    val item = items[j]
                    val selectedTab = "selected" in item.state.split(' ')
                    items[j] = item.copy(role = "Tab", externalTab = true, ops = if (selectedTab) emptyList() else item.ops)
                }
            }
            if(name=="android.widget.HorizontalScrollView"&&node.isEnabled&&node.isVisibleToUser&&
                node.viewIdResourceName?.startsWith("$pkg:id/")==true && !surface.dialog){
                val ids=Navigation61.semanticTabs(items.subList(descendants,items.size),
                    pkg in Apps60.packages.values,node.viewIdResourceName.substringAfterLast('/'))
                for(j in descendants until items.size)if(ids.isNotEmpty()&&(items[j].id in ids ||
                    (items[j].role=="LinearLayout" && "selected" in items[j].state.split(' '))))items[j]=items[j].copy(role="Tab", verifiedTab=true)
            }
            return true
        }

        if (!visit(root, 0, "") || foreground(pkg)?.first != surface || revision() != rev) return null
        val view = View60(pkg, window, rev, surface.display.right, surface.display.bottom, items.toList(), surface.dialog)
        return Capture(form.observe(view), surface, selected)
    }

    @TargetApi(34)
    @Suppress("DEPRECATION")
    private fun Node.state60(noAction: Boolean, editable: Boolean, slider: Slider62?, mask: Boolean) = buildList {
        if (mask) add("masked")
        if (!isEnabled) add("disabled")
        if (noAction && (isClickable || isLongClickable || isScrollable)) add("interactive")
        if (isCheckable) add("checked=$isChecked")
        if (isSelected) add("selected")
        if (editable) add("editable")
        if (isFocused) add("focused")
        if (isHeading) add("heading")
        if (slider != null) add(if (slider.valid) slider.description() else "range=unknown")
        stateDescription?.let { add(it.toString()) }
    }.joinToString(" ")

    private fun Node.slider62() = rangeInfo?.let { Slider62(it.min, it.max, it.current, it.type) }

    private fun Node.actions60(): Map<String, Int> {
        if (!isEnabled) return emptyMap()
        val supported = actionList.map { it.id }.toSet()
        val ops = linkedMapOf<String, Int>()
        fun offer(op: String, action: Action) {
            if (action.id in supported) ops[op] = action.id
        }
        // A scroll on a slider is a mutation. Never expose it as automatic navigation.
        if (rangeInfo != null || Action.ACTION_SET_PROGRESS.id in supported) {
            if (!isEditable && slider62()?.valid == true) offer("progress", Action.ACTION_SET_PROGRESS)
            return ops
        }
        offer(if (isCheckable) "toggle" else "click", Action.ACTION_CLICK)
        offer("long", Action.ACTION_LONG_CLICK)
        offer("up", Action.ACTION_SCROLL_UP)
        offer("down", Action.ACTION_SCROLL_DOWN)
        offer("left", Action.ACTION_SCROLL_LEFT)
        offer("right", Action.ACTION_SCROLL_RIGHT)
        // Android's logical forward/backward actions need a known axis.
        val horizontal = className?.toString()?.endsWith("HorizontalScrollView") == true
        val next = if (horizontal) "right" else "down"
        val prev = if (horizontal) "left" else "up"
        if (isScrollable && ops.keys.none { it in listOf("up", "down", "left", "right") }) {
            offer(next, Action.ACTION_SCROLL_FORWARD)
            offer(prev, Action.ACTION_SCROLL_BACKWARD)
        }
        if (isEditable) offer("set_text", Action.ACTION_SET_TEXT)
        return ops
    }

    private fun act(node: Node, move: Move60): Boolean {
        val action = node.actions60()[move.op] ?: return false
        val args = when (move.op) {
            "set_text" -> {
                if (node.maxTextLength >= 0 && move.value.length > node.maxTextLength) return false
                Bundle().apply { putCharSequence(Node.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, move.value) }
            }
            "progress" -> {
                if (node.slider62()?.accepts(move.value) != true) return false
                Bundle().apply { putFloat(Node.ACTION_ARGUMENT_PROGRESS_VALUE, move.value.toFloat()) }
            }
            else -> null
        }
        return permitted() && node.performAction(action, args)
    }

    override fun performVisual(before: Photo60, latest: Photo60, move: Move60, authorized: () -> Boolean): Dispatch60 {
        if (Build.VERSION.SDK_INT < 34) return Dispatch60.UNSUPPORTED
        return try {
            if (!authorized()) return Dispatch60.STALE
            val fresh = inspect(before.view.pkg, null) ?: return Dispatch60.STALE
            val surface = fresh.surface
            val box = move.box ?: return Dispatch60.STALE
            if (!Pixel63.clear(before,box) || !Pixel63.clear(latest,box)) return Dispatch60.STALE
            val stroke = Visual61.plan(before, latest, fresh.view, move, surface.target.box, surface.blocked,
                surface.inner, SystemClock.uptimeMillis(), authorized()) ?: return Dispatch60.STALE
            val swipe = stroke.x != stroke.endX || stroke.y != stroke.endY
            val path = Path().apply {
                moveTo(stroke.x.toFloat(), stroke.y.toFloat())
                if (swipe) lineTo(stroke.endX.toFloat(), stroke.endY.toFloat())
            }
            val gesture = GestureDescription.Builder().setDisplayId(Display.DEFAULT_DISPLAY)
                .addStroke(GestureDescription.StrokeDescription(path, 0, if (swipe) 320L else 60L)).build()
            if (!authorized() || foreground(before.view.pkg)?.first != surface || revision() != fresh.view.revision ||
                SystemClock.uptimeMillis() - latest.capturedAt !in 0L..2500L || !permitted()) return Dispatch60.STALE
            if (service.dispatchGesture(gesture, null, null)) Dispatch60.ACCEPTED else Dispatch60.UNKNOWN
        } catch (_: RuntimeException) { Dispatch60.UNKNOWN }
    }
}