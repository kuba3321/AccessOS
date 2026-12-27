package pl.accessos

import java.text.Normalizer
import java.util.Locale

/** The controller owns the task, recipient and one-session approval. Every
 * export also checks the bound observation and grant here on the main thread. */
internal class ImageGate104(
    private val access: Access96, private val grant: Grant61, view: View60,
    private val hybrid149: Boolean,
    private val imageAllowed: (Access96, Grant61, View60) -> Boolean = { _,_,_ -> false }
) {
    constructor(access: Access96, grant: Grant61, view: View60,
                imageAllowed: (Access96, Grant61, View60) -> Boolean = { _,_,_ -> false }) :
        this(access,grant,view,false,imageAllowed)

    private val source = view.copy(items=view.items.map { it.copy(ops=it.ops.toList()) })
    private val identity = if (hybrid149) Identity90.lease() else null
    private val connection = if (hybrid149) NavService.connection106 else null
    private val controller = if (hybrid149) NavService.current?.run60 else null
    private var retired = false

    private fun currentHybrid(): Boolean {
        val lease = identity ?: return false
        if (!lease.current || connection == null ||
            controller == null || Handoff91.blocked) return false
        val nav = NavService.current ?: return false
        if (nav.run60 !== controller || NavService.connection106 !== connection ||
            nav.handoff91 != null || nav.revision60 != source.revision) return false
        val profile = MilaVault.read(nav) ?: return false
        return Owner106.imageScopes(nav,profile,grant) && lease.current &&
            NavService.connection106 === connection && nav.run60 === controller &&
            nav.revision60 == source.revision && nav.handoff91 == null && !Handoff91.blocked
    }

    fun current(profile: Access96, active: Grant61?, fresh: View60?, hybrid149: Boolean = false): Boolean {
        if (retired) return false
        retired = !runCatching {
            this.hybrid149 == hybrid149 && access == profile && grant == active && fresh == source &&
                eligible(access,grant,source,hybrid149) && imageAllowed(access,grant,source) &&
                (!hybrid149 || currentHybrid()) && fresh == source
        }.getOrDefault(false)
        return !retired
    }

    companion object {
        // Structural ceiling only. current() checks the live HYBRID149
        // permit independently of the session callback.
        fun supports(access: Access96, grant: Grant61, hybrid149: Boolean = false): Boolean {
            if (hybrid149) return access == Access96.OWNER &&
                Owner106.compatible(grant,if(grant.autoTabs) setOf(Owner106.Scope.HYBRID149,Owner106.Scope.BROWSE)
                    else setOf(Owner106.Scope.HYBRID149),qa=false)
            return (access == Access96.DEV && grant.mode == Access61.VISUAL &&
                grant.allows("vision") && grant.allows("read_image") ||
                access == Access96.OWNER && grant.mode == Access61.NAV && Owner105.eligible(grant)) &&
                !grant.network && !grant.assisted95 && !grant.autoTabs && grant.signer.isNotBlank() &&
                grant.version >= 0 && LocalFrame106.publicApp(grant)
        }

        private val formRoles = setOf("CheckBox","RadioButton","Spinner","NumberPicker","Switch","ToggleButton")
        private val form = Regex(
            """\b(?:form|formularz|submit|sign[ -]?up|register|rejestrac\w*|zarejestruj|username|""" +
                """searchfield|textfield|input|textarea|pesel|nip|iban|blik|cvv|cvc|kod|code|sms|""" +
                """p[ .-]*i[ .-]*n|o[ .-]*t[ .-]*p|secret|bearer|token|""" +
                """payment|card|bank|saldo|balance|checkout|zamowienie|platnosc)\b"""
        )
        private val marks = Regex("""\p{M}+""")
        private val unsafe = Regex("""[\p{Cf}\p{Zl}\p{Zp}]""")
        private val editors = setOf("ocr","searchfield","searchview","textfield","textarea","autocompletetextview")

        private fun publicHybrid(item: Item60, hybrid149:Boolean, document:Boolean): Boolean {
            val role=item.role.substringAfterLast('.')
            if (item.editable || item.emptyEditor || item.searchField || item.nativeSearch152 || item.verifiedWrite ||
                item.editorText!=null || item.editorHint!=null || role.isBlank() || role.endsWith("EditText",true) ||
                role.lowercase(Locale.ROOT) in editors || item.state.startsWith("write_only") ||
                role in formRoles && role !in setOf("Switch","CheckBox","ToggleButton") ||
                "set_text" in item.ops) return false
            val label = item.role+" "+item.text+" "+item.state
            if (unsafe.containsMatchIn(label) || label.any { it.isISOControl() && it != '\n' }) return false
            val folded = Normalizer.normalize(label,Normalizer.Form.NFKD).lowercase(Locale.ROOT)
                .replace('ł','l').replace(marks,"")
            if (form.containsMatchIn(folded)) return false
            // A qualified number is valid only in its original label. Never
            // borrow a unit from the role or state, or admit a masked number.
            return when (PublicNumbers149.windowKind157(item.text,hybrid149)) {
                PublicNumbers149.Kind.ORDINARY -> LocalFrame106.publicText(label,document)
                PublicNumbers149.Kind.QUANTITY -> item.ops.isEmpty() && PublicNumbers149.plainState(item.state) &&
                    !Mask62.forbiddenObservation(item.text,item.state,item.role) &&
                    LocalFrame106.publicText(item.role+" "+item.state)
                else -> false
            }
        }

        // A WebView can advertise vertical scrolling even when Android exposes
        // no readable DOM text. This is observation only. The native target
        // checks still exclude the host and its virtual descendants.
        private fun scrollHost(item:Item60) = item.role=="WebView" && item.ops.size in 1..2 &&
            item.ops.distinct().size==item.ops.size && item.ops.all { it=="up" || it=="down" } &&
            PublicNumbers149.plainState(item.state) &&
            item==Item60(item.id,item.text,item.role,item.state,item.box,item.ops)

        private fun passiveCanvasItem(item:Item60) = (item.ops.isEmpty() || scrollHost(item)) && !passiveControl149(item) &&
            !item.pager105 && item.role!="ViewPager" && "interactive" !in item.state.split(' ') &&
            item.text.none(Char::isDigit)

        // A label belongs only to a currently open ancestor containing it.
        // For each unlabelled WebView check the entire observed branch instead.
        private fun publicWebViews(view: View60, hybrid149:Boolean): Boolean {
            if (view.items.distinctBy { it.id }.size != view.items.size) return false
            val missing=view.items.filter { it.role.endsWith("WebView",true) }.mapTo(mutableSetOf()) { it.id }
            if (missing.isEmpty()) return true
            // publicHybrid checks each complete label. Check adjacent ends too:
            // fragments may spell a secret missed by pixel OCR. At most 160
            // nodes × 100 characters, within the existing OCR text limit.
            if (hybrid149) {
                val edges=view.items.joinToString("\n") {
                    val text=it.text.trim()
                    if (text.length<=96) text else text.take(48)+"\n|\n"+text.takeLast(48)
                }
                if (!PrivacyText157.safe(edges)) return false
            }
            val passive=if(hybrid149) missing.toMutableSet() else mutableSetOf<String>()
            val branch=ArrayDeque<Item60>()
            val sensitive by lazy { view.items.any(PublicNumbers149::sensitiveContext) }
            for (item in view.items) {
                if (item.state.startsWith("parent=")) {
                    val parent=item.state.substringAfter("parent=").substringBefore(' ')
                    while (branch.isNotEmpty() && branch.last().id!=parent) branch.removeLast()
                    if (parent.isBlank() || branch.isEmpty()) return false
                } else branch.clear()
                branch.addLast(item)
                if (passive.isNotEmpty()) {
                    val inert=passiveCanvasItem(item)
                    for (root in branch) if (root.id in passive &&
                        (!inert || !HandsPolicy60.clear(item.box,root.box,emptyList()))) passive.remove(root.id)
                }
                val text=item.text.trim()
                if (passiveControl149(item) || text.isEmpty() || text.equals("WebView",true) ||
                    text.equals(item.role.substringAfterLast('.'),true)) continue
                if (text.none(Char::isLetter) && (!hybrid149 || !PublicNumbers149.webMeasure(item) || sensitive))
                    continue
                for (root in branch) if (root.id in missing && HandsPolicy60.clear(item.box,root.box,emptyList()))
                    missing.remove(root.id)
            }
            return missing.isEmpty() || passive.containsAll(missing) && !sensitive
        }

        // A 4-digit display can be a year, distance or account identifier.
        // Never loan evidence from a public unit to a neighbouring secret.
        internal fun numericContext160(text:String,hybrid149:Boolean) =
            PublicNumbers149.windowKind157(text,hybrid149)==PublicNumbers149.Kind.QUANTITY ||
                hybrid149 && Normalizer.normalize(text,Normalizer.Form.NFKC).count(Char::isDigit)>=4

        fun public149(view:View60,hybrid149:Boolean=false):Boolean =
            view.revision>=0 && !view.dialog && Privacy91.windowAllowed(view.pkg,view) &&
                Mask62.allowed(view) && Disclosure62.restricted(view).isEmpty() &&
                (hybrid149 && WebScroll175.passiveDocument(view)).let { page -> view.items.all { publicHybrid(it,hybrid149,page) } } &&
                !(view.items.any { numericContext160(it.text,hybrid149) } &&
                    view.items.any(PublicNumbers149::sensitiveContext)) && publicWebViews(view,hybrid149)

        // The user may request a visual description of a state. This supplies
        // neither the identity nor the action of a control to the wire.
        fun passiveControl149(i:Item60)=i.slider!=null ||
            i.role.substringAfterLast('.') in formRoles+setOf("SeekBar","Slider") ||
            i.ops.any { it=="toggle" || it=="progress" } ||
            i.state.split(' ').any { it.startsWith("range=") || it.startsWith("checked=") }

        fun eligible(access: Access96, grant: Grant61, view: View60, hybrid149: Boolean = false) =
            if (!Window162.valid(view) || !hybrid149 && (view.window162!=null || view.omitted161.isNotEmpty())) false
            else if (hybrid149) supports(access,grant,true) && grant.pkg==view.pkg && public149(view,hybrid149=true)
            else supports(access,grant,false) && view.revision >= 0 &&
            Privacy91.windowAllowed(grant.pkg,view) && Mask62.allowed(view) &&
            Disclosure62.restricted(view).isEmpty() &&
            view.items.all {
                if (it.role == "ocr" || it.editable || it.editorText != null || it.editorHint != null) false
                else !it.role.endsWith("WebView") && LocalFrame106.publicText(it.role+" "+it.text+" "+it.state)
            }
    }
}
