package pl.accessos

import android.view.accessibility.AccessibilityNodeInfo.RangeInfo

/** RangeInfo has no application step. Integer precision is the only known increment. */
internal data class Slider62(val min: Float, val max: Float, val current: Float, val type: Int) {
    val step: Float? get() = if (type == RangeInfo.RANGE_TYPE_INT) 1f else null
    val valid get() = min.isFinite() && max.isFinite() && min < max && current in min..max && when (type) {
        RangeInfo.RANGE_TYPE_INT -> min % 1f == 0f && max % 1f == 0f && current % 1f == 0f
        RangeInfo.RANGE_TYPE_FLOAT, RangeInfo.RANGE_TYPE_PERCENT -> true
        else -> false
    }

    fun accepts(value: String) = valid && HandsPolicy60.progress(value, min, max, step != null) &&
        value.toFloat() != current

    fun description() = "range=$min..$max current=$current step=" + (step?.toString() ?: "unknown")

    companion object {
        fun permits(item: Item60, value: String) = !item.editable && "progress" in item.ops &&
            item.slider?.accepts(value) == true

        fun applied(old: Item60, item: Item60, value: String) = permits(old, value) &&
            item.id == old.id && item.box == old.box && item.role == old.role && item.text == old.text &&
            !item.editable && item.slider == old.slider?.copy(current = value.toFloat())
    }
}
