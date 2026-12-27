package pl.accessos

import android.text.InputType
import android.view.accessibility.AccessibilityNodeInfo as Node
import android.view.inputmethod.EditorInfo
import java.text.Normalizer

internal data class Layer60(val id: Int, val owner: String, val box: Box60, val active: Boolean = false,
    val focused: Boolean = false, val overlay: Boolean = false, val parent: Int? = null)

/** Per-driver evidence only. Never persist a query, expose it as a node label to
 * the operator or let a new driver adopt a nonempty editor. */
internal class HandsSearch176 {
    data class Field(val grant:Grant61,val window:Int,val id:String,val box:Box60,val hint:String,
                     val role:String,val widget:String,val source:String,val ime:Boolean)
    private var field:Field?=null
    private var written:String?=null
    private var closed=false

    fun clear() {
        closed=true
        written=null
        field=null
    }

    fun accepts(key:Field, actual:String?):Boolean {
        if(written==null)return !closed && actual==null
        val old=field ?:return false
        return actual==written && old.copy(box=key.box)==key &&
            (old.box==key.box || !old.ime && afterEntry(old.box,key.box))
    }

    // Only the same uninterrupted observation may witness a write.
    // Once the editor is lost, its reappearance cannot restore the ticket.
    fun continues(key:Field?):Boolean {
        if(written==null)return true
        if(key!=null && accepts(key,written))return true
        clear()
        return false
    }

    fun send(key:Field, previous:String?, next:String, current:()->Boolean,
             authorize:()->Boolean, refresh:()->Boolean={true}, write:()->Boolean):Dispatch60 {
        if (closed || !accepts(key,previous) || next==previous || !Fields63.safeValue(next) ||
            !Values96.safeResult(next) || !LocalFrame106.publicText(next) ||
            HandsPolicy60.authorization171(next,true) || !current()) return Dispatch60.STALE
        // Retire authorization before calling out. A failed or uncertain send
        // must never be attempted again, even if Android still shows the hint.
        clear()
        // Node.refresh and ancestor checks cross Android process boundaries.
        // Recheck the live grant after each refresh, including the final one.
        if (!refresh() || !current() || !authorize() || !current() || !refresh() || !current())
            return Dispatch60.STALE
        if (!write()) return Dispatch60.UNKNOWN
        field=key
        written=next
        closed=previous!=null
        return Dispatch60.ACCEPTED
    }

    companion object {
        // An Android SearchView may reveal its trailing clear icon.
        // Tolerate one horizontal inset for readback only, never for dispatch.
        fun afterEntry(old:Box60,now:Box60):Boolean {
            if(old==now)return true
            val h=old.bottom.toLong()-old.top
            val w=old.right.toLong()-old.left
            val shrink=w-(now.right.toLong()-now.left)
            return h>0 && w>0 && now.top==old.top && now.bottom==old.bottom &&
                (now.left==old.left || now.right==old.right) && shrink>0 && shrink<=2*h && shrink*2<=w
        }

        fun hint(nativeHost:Boolean, hint:String?, description:String?, showingHint:Boolean):String? {
            if (nativeHost && hint.isNullOrEmpty() && description.isNullOrEmpty() && !showingHint)
                return "Wyszukaj"
            return Fields63.editorLabel(null,hint,description,false)?.takeUnless {
                HandsPolicy60.authorization171(it,true) || !LocalFrame106.publicText(it)
            }
        }

        fun ime(pkg:String, source:String, type:Int, editorPackage:String?, editorSource:String,
                editorType:Int, options:Int):Boolean =
            source.startsWith("$pkg:id/") && editorPackage==pkg && editorSource==source &&
                type==editorType && (options and EditorInfo.IME_MASK_ACTION)==EditorInfo.IME_ACTION_SEARCH
    }
}

internal object HandsPolicy60 {
    // Metadata only. Valid exclusively as a reason to keep capture CLOSED during launch.
    data class Departure(val stopId:Int, val frontId:Int)
    fun departing(layers:List<Layer60>,assistant:String):Departure? {
        if(layers.size!=2 || assistant.isBlank() ||
            layers.any { it.id<0 || it.owner!=assistant || it.parent!=null })return null
        val (stop,front)=layers
        if(!stop.overlay || stop.active || stop.focused || front.overlay || stop.id==front.id)return null
        return Departure(stop.id,front.id)
    }

    // A window can be drawn before Android transfers focus. This predicate
    // permits waiting in silence only. target() must still refuse both layers.
    fun waitingFocus174(layers:List<Layer60>,pkg:String,assistant:String,stopId:Int?):Boolean {
        if(layers.size!=2 || pkg.isBlank() || assistant.isBlank() || pkg==assistant ||
            layers.any { it.active || it.focused || it.parent!=null || it.id<0 ||
                it.box.left>=it.box.right || it.box.top>=it.box.bottom })return false
        val (stop,arriving)=layers
        return stop.overlay && !arriving.overlay && stop.id!=arriving.id && stop.owner==assistant &&
            (stopId==null || stop.id==stopId) && arriving.owner==pkg
    }

    // In descending Z order, after excluding passive system bars.
    fun target(layers: List<Layer60>, pkg: String, assistant: String): Layer60? {
        if (layers.size !in 2..3 || pkg.isBlank() || pkg == assistant ||
            layers.any { it.id < 0 } || layers.distinctBy { it.id }.size != layers.size) return null
        val stop = layers.first()
        if (!stop.overlay || stop.owner != assistant || stop.active || stop.focused) return null
        if (layers.drop(1).any { it.owner != pkg || it.overlay }) return null
        val active = layers.singleOrNull { it.active || it.focused } ?: return null
        if (!active.active || !active.focused) return null
        if (active != layers[1] && layers[1].parent != active.id) return null
        return active
    }

    // Local veto on Android metadata, including virtual nodes omitted from the projection.
    // A public login shortcut alone is not a credential field. Never pass node.text here.
    private val marks171 = Regex("""[\p{Cf}\p{M}]""")
    private val camel171 = Regex("""(?<=\p{Ll})(?=\p{Lu})|(?<=\p{Lu})(?=\p{Lu}\p{Ll})""")
    private val separators171 = Regex("""[^\p{L}\p{Nd}]+""")
    private val challenge171 = Regex(
        """(?:^| )(?:t?otp(?:code|entry|field|input)?|pin|2fa|2sv|mfa|two factor|pass ?(?:word|key|code|phrase)|hasl(?:o|a|em)|""" +
        """autoryz\p{L}*|uwierzytel\p{L}*|authenticat(?:e|ion|or)|authori[sz]ation|biometri\p{L}*|""" +
        """(?:log ?in|sign ?in) (?:form|screen|dialog)|(?:weryfikacja|potwierdzenie) tozsamosci|""" +
        """fingerprint|face id|odcisk palca|(?:verify|potwierdz|zweryfikuj)(?: swoja| your)? (?:tozsamosc|identity)|""" +
        """(?:sms|one time|verification|security|auth|recovery) code|""" +
        """kod(?:u|em)? (?:sms|jednoraz\p{L}*|autoryzac\p{L}*|weryfik\p{L}*|logowan\p{L}*|potwierdz\p{L}*|dostepu|bezpieczenstwa))(?:$| |\p{Nd})""")
    private val credential171 = Regex("""(?:^| )(?:log ?in|sign ?in|zaloguj|logowanie|user ?name|nazwa uzytkownika)(?:$| )""")

    fun authorization171(value: CharSequence?, editable: Boolean = false): Boolean {
        if (value.isNullOrEmpty()) return false
        if (value.length > 4096) return true
        val words = Normalizer.normalize(value, Normalizer.Form.NFKD).replace(marks171, "")
            .replace(camel171, " ").lowercase().replace('ł', 'l').replace(separators171, " ")
        return challenge171.containsMatchIn(words) || editable && credential171.containsMatchIn(words)
    }

    fun safeInput(type: Int, password: Boolean, sensitive: Boolean): Boolean {
        if (password || sensitive) return false
        val variation = type and InputType.TYPE_MASK_VARIATION
        return when (type and InputType.TYPE_MASK_CLASS) {
            InputType.TYPE_CLASS_TEXT -> variation !in setOf(
                InputType.TYPE_TEXT_VARIATION_PASSWORD, InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD, InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
                InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS)
            InputType.TYPE_CLASS_NUMBER -> variation != InputType.TYPE_NUMBER_VARIATION_PASSWORD
            else -> true
        }
    }

    fun clear(box: Box60, area: Box60, blocked: List<Box60>, inset: Box60 = area) =
        box.left >= area.left && box.top >= area.top && box.right <= area.right && box.bottom <= area.bottom &&
            box.left >= inset.left && box.top >= inset.top && box.right <= inset.right && box.bottom <= inset.bottom &&
            box.left < box.right && box.top < box.bottom &&
            blocked.none { it.left < box.right && it.right > box.left && it.top < box.bottom && it.bottom > box.top }

    private val decimal = Regex("-?[0-9]{1,12}(?:[.][0-9]{1,9})?")

    fun progress(text: String, min: Float, max: Float, integer: Boolean): Boolean {
        if (!decimal.matches(text) || !min.isFinite() || !max.isFinite() || min >= max ||
            integer && (min % 1f != 0f || max % 1f != 0f)) return false
        val value = text.toBigDecimal()
        return value >= min.toBigDecimal() && value <= max.toBigDecimal() &&
            (!integer || value.stripTrailingZeros().scale() <= 0) &&
            value.compareTo(value.toFloat().toBigDecimal()) == 0
    }

    fun binary108(checked: Int): Boolean? = when (checked) {
        Node.CHECKED_STATE_TRUE -> true
        Node.CHECKED_STATE_FALSE -> false
        else -> null
    }

    // Application prose must never supply the machine-readable evidence used
    // by Guard60.applied, Guard60.spoken or the parent chain of a citation.
    fun description108(text: String?) = text == null ||
        listOf("checked=", "current=", "range=", "step=", "parent=").none { it in text }

    // Only the framework may emit affirmative structural flags. Preserve the
    // wording and escape the marker itself so distinct descriptions stay distinct.
    private val positiveFlags = Regex("""(?<!\S)(?:selected|heading)(?!\S)""")
    fun describe139(text: String) = positiveFlags.replace(text.replace("~","~~")) { "~" + it.value }

    private val selectedFlag = Regex("""^(?:parent=n[0-9]{2,3} )?(?:masked )?(?:disabled )?(?:interactive )?selected(?: |$)""")
    fun selected139(state: String) = selectedFlag.containsMatchIn(state)

    fun nativeControl108(before: View60, fresh: View60, move: Move60, reported: Item60): Boolean {
        if (!permits(before, fresh, move) || !Guard60.safe(fresh)) return false
        val target = fresh.items.singleOrNull { it.id == move.id } ?: return false
        if (target.linkedLabel138 != null && !ControlLabel138.valid(fresh,target)) return false
        if (target.editable || target !in Disclosure62.exposed(fresh) ||
            !Guard60.distinct(fresh, target) || Guard60.classify(target, move.op) != Decision60.ASK) return false
        // The isolated Android handle has no tree ancestry or local display annotations.
        // Those were already compared between the two complete snapshots above.
        val state = if (target.state.startsWith("parent=")) target.state.substringAfter(' ', "") else target.state
        if (target.copy(state = state, parent104 = null, display104 = null, pager105 = false) != reported) return false
        return when (move.op) {
            "toggle" -> move == Move60("toggle", target.id) && target.slider == null &&
                state.split(' ').singleOrNull { it.startsWith("checked=") } in listOf("checked=true", "checked=false")
            "progress" -> move == Move60("progress", target.id, move.value) && Slider62.permits(target, move.value)
            else -> false
        }
    }

    fun permits(before: View60, fresh: View60, move: Move60, extendedEditor:Boolean=false): Boolean {
        if (before.proof173!=null || fresh.proof173!=null || before.omitted161.isNotEmpty() ||
            fresh.omitted161.isNotEmpty() || before.window162!=fresh.window162 || !Window162.valid(fresh) ||
            fresh.window162!=null && move.op !in setOf("back","click","up","down","left","right")) return false
        if (move.op == "back" || move.op == "home") return fresh == before && move == Move60(move.op)
        if (move.op == "tap") {
            val box = move.box ?: return false
            return before == fresh && move == Move60("tap", box = box) &&
                clear(box, Box60(0, 0, fresh.width, fresh.height), emptyList())
        }
        if (move.box != null || move.id.isEmpty() || before.copy(items = fresh.items) != fresh ||
            before.items.size != fresh.items.size) return false
        val target = fresh.items.singleOrNull { it.id == move.id } ?: return false
        if (move.op !in target.ops) return false
        for ((index, item) in fresh.items.withIndex()) {
            val old = before.items[index]
            if (old == item) continue
            // A passive clock's caption may tick. Never ignore a window revision.
            if (item.id == move.id || item.ops.isNotEmpty() || item.role !in listOf("TextClock", "Chronometer") ||
                old.copy(text = item.text) != item) return false
        }
        return when (move.op) {
            "click", "toggle", "long", "up", "down", "left", "right" -> move.value.isEmpty()
            "set_text" -> if(extendedEditor) before==fresh && !target.searchField && Fields63.safeValue(move.value,true)
                else move.value.length <= 512 && move.value.none { it.isISOControl() }
            "progress" -> decimal.matches(move.value)
            else -> false
        }
    }
}
