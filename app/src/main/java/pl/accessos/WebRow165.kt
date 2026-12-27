package pl.accessos

import android.annotation.TargetApi
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo as Node
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction as Action

/** Evidence for one complete group in this traversal. Never retain virtual handles. */
@TargetApi(34)
internal class WebRow165 private constructor(
    private val group: Int, private val parent: String, private val bounds: Box60,
    private val size: Int, private val byRow: Boolean?, private val tabWidget: Boolean
) {
    private val cells = mutableListOf<Item60>()

    fun add(node: Node, item: Item60): Boolean {
        val cell = node.collectionItemInfo
        val index = cells.size
        // Some providers expose only the ARIA tree. Never mix that shape
        // with a partial or contradictory Android collection.
        if ((cell == null) != (byRow == null) || index >= size) return false
        // Chromium represents a tabList as N rows in one column, with an
        // unset span pair on some versions. Verify the physical row below.
        if (cell != null && (cell.rowIndex != (if (byRow == true) index else 0) ||
            cell.columnIndex != (if (byRow == true) 0 else index) ||
            cell.rowSpan != cell.columnSpan || cell.rowSpan !in 0..1)) return false
        if (node.collectionInfo != null || node.childCount != 0 || !plain(node, "tab") ||
            node.className?.toString() !in setOf("android.view.View","android.widget.TextView") ||
            item.role !in setOf("View","TextView") || item.browse106 != null || item.pager105 ||
            item.externalTab || item.verifiedTab || item.editable || item.slider != null ||
            item.text.length !in 1..48 || !Ground60.safeLabel(item.text) || Mask62.risk(item.text) ||
            Explore83.riskyTitle(item.text) || item.box != box(node) ||
            !HandsPolicy60.clear(item.box, bounds, emptyList())) return false
        val selected = node.isSelected || cell?.isSelected == true
        val expected = "parent=$parent" + (if (node.isSelected) " selected" else "") +
            (if (node.isFocused) " focused" else "")
        if (item.state != expected || item.ops != (if (node.isClickable) listOf("click") else emptyList()) ||
            !selected && !node.isClickable) return false
        cells += item.copy(role = "Tab", state = "parent=$parent" + (if (selected) " selected" else ""),
            ops = if (selected) emptyList() else item.ops, webTab165 = WebTab165(group,index,size,selected))
        return true
    }

    fun project(items: MutableList<Item60>) {
        if (cells.size != size || cells.count { it.webTab165?.selected == true } != 1 ||
            cells.distinctBy { it.text.trim().lowercase() }.size != size ||
            !WebNav165.orderedRow(cells, tabWidget)) return
        val byId = cells.associateBy { it.id }
        for (i in items.indices) byId[items[i].id]?.let { items[i] = it }
    }

    companion object {
        // Called for a direct child in the same traversal. The native shell
        // and Chromium document must not be independent web surfaces.
        fun document(shell: Node, child: Node, dpi: Int): Boolean =
            shell.childCount == 1 && child != shell && shell.windowId == child.windowId &&
                shell.packageName?.toString() == child.packageName?.toString() &&
                shell.className?.toString() == "android.webkit.WebView" &&
                child.className?.toString() == "android.webkit.WebView" &&
                shell.extras.getCharSequence("AccessibilityNodeInfo.chromeRole") == null &&
                child.extras.getCharSequence("AccessibilityNodeInfo.chromeRole")?.toString() == "rootWebArea" &&
                !child.extras.getBoolean("AccessibilityNodeInfo.offscreen") &&
                shell.isVisibleToUser && child.isVisibleToUser && shell.isEnabled && child.isEnabled &&
                !shell.isClickable && !shell.isLongClickable && !shell.isScrollable &&
                !shell.isEditable && !shell.isCheckable && !shell.canOpenPopup() &&
                shell.stateDescription.isNullOrEmpty() && shell.collectionInfo == null &&
                shell.collectionItemInfo == null && WebNav165.documentBounds(box(shell),box(child),dpi) != null

        // AccessibilityNodeInfoBuilder in Chromium. A translated role
        // description, class name or caption alone cannot establish a tab.
        private fun plain(node: Node, role: String) =
            node.extras.getCharSequence("AccessibilityNodeInfo.chromeRole")?.toString() == role &&
                !node.extras.getBoolean("AccessibilityNodeInfo.offscreen") &&
                node.isVisibleToUser && node.isEnabled && !node.isCheckable && !node.isEditable &&
                node.inputType == 0 && !node.isTextEntryKey && node.rangeInfo == null &&
                !node.isLongClickable && !node.isContextClickable && !node.isDismissable &&
                !node.canOpenPopup() && !node.isScrollable && !node.isHeading &&
                node.stateDescription.isNullOrEmpty() && node.actionList.all {
                    it.label.isNullOrEmpty() && when (it.id) {
                        Action.ACTION_CLICK.id -> role == "tab" && node.isClickable
                        // Chromium advertises this unlabelled action even on
                        // passive paragraphs. Never offer or dispatch it.
                        Action.ACTION_CONTEXT_CLICK.id -> !node.isContextClickable
                        Action.ACTION_FOCUS.id, Action.ACTION_CLEAR_FOCUS.id,
                        Action.ACTION_ACCESSIBILITY_FOCUS.id, Action.ACTION_CLEAR_ACCESSIBILITY_FOCUS.id,
                        Action.ACTION_SHOW_ON_SCREEN.id, Action.ACTION_NEXT_HTML_ELEMENT.id,
                        Action.ACTION_PREVIOUS_HTML_ELEMENT.id, Action.ACTION_NEXT_AT_MOVEMENT_GRANULARITY.id,
                        Action.ACTION_PREVIOUS_AT_MOVEMENT_GRANULARITY.id -> true
                        else -> false
                    }
                }

        fun clickable(node: Node) = plain(node,"tab") && node.isClickable && !node.isSelected &&
            node.collectionItemInfo?.isSelected != true && node.collectionInfo == null && node.childCount == 0 &&
            node.actionList.any { it.id == Action.ACTION_CLICK.id }

        private fun box(node: Node) = Rect().also { node.getBoundsInScreen(it) }.let {
            Box60(it.left, it.top, it.right, it.bottom)
        }

        fun from(node: Node, group: Int, parent: String, bounds: Box60): WebRow165? {
            val info = node.collectionInfo
            val count = node.childCount
            if (count !in 2..12 || info?.isHierarchical == true || node.collectionItemInfo != null ||
                parent.isEmpty() || node.isClickable || node.isSelected || node.isFocused ||
                node.className?.toString() !in setOf("android.view.ViewGroup","android.view.View","android.widget.TabWidget") ||
                !plain(node, "tabList") || box(node) != bounds) return null
            val tabWidget = node.className?.toString() == "android.widget.TabWidget"
            if (info == null) return WebRow165(group, parent, bounds, count, null, tabWidget)
            // Older Chromium builds leave selection mode unspecified (NONE).
            // Explicit MULTIPLE and unknown modes are always rejected.
            if (info.selectionMode != Node.CollectionInfo.SELECTION_MODE_SINGLE &&
                info.selectionMode != Node.CollectionInfo.SELECTION_MODE_NONE) return null
            val byRow = info.rowCount == count && info.columnCount == 1
            if (!byRow && !(info.rowCount == 1 && info.columnCount == count)) return null
            return WebRow165(group, parent, bounds, count, byRow, tabWidget)
        }
    }
}
