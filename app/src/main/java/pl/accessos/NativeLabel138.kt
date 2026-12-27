package pl.accessos

import android.annotation.TargetApi
import android.os.Build
import android.text.Spanned
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo as Node
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction as Action

/** Resolve one explicit relation only. Hands60 must still find this exact node in its observation. */
@Suppress("DEPRECATION")
internal fun Node.nativeLabel138(): Node? {
    if (Build.VERSION.SDK_INT < 34 || windowId < 0 || !isVisibleToUser ||
        isPassword || isAccessibilityDataSensitive || isEditable || isTextEntryKey || inputType != 0 ||
        !text.isNullOrEmpty() || !contentDescription.isNullOrEmpty() || !hintText.isNullOrEmpty() ||
        !tooltipText.isNullOrEmpty() || Build.VERSION.SDK_INT >= 36 && !supplementalDescription.isNullOrEmpty())
        return null
    when (className?.toString()) {
        "android.widget.SeekBar", "android.widget.Switch", "android.widget.CheckBox", "android.widget.ToggleButton" -> Unit
        else -> return null
    }
    val pkg = packageName?.toString()?.takeIf { it.isNotBlank() } ?: return null
    return try {
        val label = (if (Build.VERSION.SDK_INT >= 36) labeledByList.singleOrNull() else labeledBy) ?: return null
        label.takeIf { it != this && it.windowId == windowId && it.packageName?.toString() == pkg && it.passiveText138() }
    } catch (_: RuntimeException) {
        null
    }
}

@TargetApi(34)
@Suppress("DEPRECATION")
private fun Node.passiveText138(): Boolean {
    if (className?.toString() != "android.widget.TextView" || !isVisibleToUser || !isEnabled ||
        childCount != 0 || isPassword || isAccessibilityDataSensitive || isEditable || inputType != 0 ||
        isTextEntryKey || isTextSelectable || isShowingHintText || isContentInvalid ||
        isCheckable || isClickable || isLongClickable || isContextClickable || isDismissable ||
        isScrollable || canOpenPopup() || isFocusable || isFocused || isSelected || isHeading ||
        liveRegion != View.ACCESSIBILITY_LIVE_REGION_NONE || rangeInfo != null || collectionInfo != null ||
        collectionItemInfo != null || touchDelegateInfo != null) return false
    if (Build.VERSION.SDK_INT >= 36) {
        if (getChecked() != Node.CHECKED_STATE_FALSE || expandedState != Node.EXPANDED_STATE_UNDEFINED ||
            isFieldRequired || !supplementalDescription.isNullOrEmpty()) return false
    } else if (isChecked) return false
    if (!contentDescription.isNullOrEmpty() || !hintText.isNullOrEmpty() || !stateDescription.isNullOrEmpty() ||
        !paneTitle.isNullOrEmpty() || !containerTitle.isNullOrEmpty() || !tooltipText.isNullOrEmpty() ||
        !error.isNullOrEmpty()) return false
    val value = text ?: return false
    if (value.isBlank() || value is Spanned && value.getSpans(0, value.length, Any::class.java).isNotEmpty())
        return false
    // Platform text navigation may expose selection even for a non-editable TextView.
    return actionList.all { action ->
        action.label.isNullOrEmpty() && when (action.id) {
            Action.ACTION_ACCESSIBILITY_FOCUS.id, Action.ACTION_CLEAR_ACCESSIBILITY_FOCUS.id,
            Action.ACTION_SHOW_ON_SCREEN.id, Action.ACTION_SELECT.id, Action.ACTION_CLEAR_SELECTION.id,
            Action.ACTION_SET_SELECTION.id, Action.ACTION_NEXT_AT_MOVEMENT_GRANULARITY.id,
            Action.ACTION_PREVIOUS_AT_MOVEMENT_GRANULARITY.id -> true
            else -> false
        }
    }
}
