package pl.accessos

internal object Perception62 {
    private val iconId = Regex("""(?:ic_[a-z]{2,20}|[a-z]{2,20}_icon)""")
    private val common = setOf("TextView", "Button", "Switch", "ToggleButton", "CheckBox", "RadioButton",
        "EditText", "SeekBar", "ProgressBar", "Slider", "LinearLayout", "FrameLayout", "RelativeLayout",
        "ListView", "GridView", "RecyclerView", "ScrollView", "HorizontalScrollView", "WebView", "ViewPager",
        "TextClock", "Chronometer", "NumberPicker", "Spinner", "TabWidget", "TabLayout")

    // Neither a class nor a resource name is trusted text. Never put either raw string into an item.
    fun role(name: String, pkg: String, resource: String?): String {
        val short = name.substringAfterLast('.')
        return when {
            short in common -> short
            short in setOf("ImageButton", "AppCompatImageButton", "FloatingActionButton") -> "ImageButton"
            short in setOf("ImageView", "AppCompatImageView", "ShapeableImageView") -> "ImageView"
            resource != null && resource.startsWith("$pkg:id/") &&
                iconId.matches(resource.removePrefix("$pkg:id/")) && !Mask62.risk(resource) -> "ImageView"
            else -> "View"
        }
    }

    // The parent already owns the click. A single enclosed, passive image can supply its description.
    fun caption(parent: Item60, children: List<Item60>): Item60 {
        if (parent.text.isNotBlank() || parent.ops != listOf("click") || parent.editable || parent.slider != null ||
            parent.role !in listOf("Button", "ImageButton", "FrameLayout", "LinearLayout", "View")) return parent
        if (children.size !in 1..3) return parent
        val icon = children.singleOrNull { it.role=="ImageView" && it.text.isNotBlank() } ?: return parent
        for (extra in children) {
            if (extra == icon) continue
            if (extra.role !in listOf("TextView","ImageView") || extra.state != "parent=" + parent.id ||
                extra.editable || extra.ops.isNotEmpty() || extra.slider != null ||
                !HandsPolicy60.clear(extra.box,parent.box,emptyList()) ||
                extra.text.isNotBlank() && extra.text != icon.text) return parent
        }
        if (icon.role != "ImageView" || icon.state != "parent=" + parent.id || icon.ops.isNotEmpty() ||
            icon.editable || !HandsPolicy60.clear(icon.box, parent.box, emptyList()) ||
            !Ground60.safeLabel(icon.text) || Mask62.risk(icon.text)) return parent
        return parent.copy(text = icon.text)
    }
}
