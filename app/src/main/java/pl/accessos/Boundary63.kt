package pl.accessos

/** Local status only. No account, secret, token,
 * screen or callback capable of authorising a continuation crosses this boundary. */
internal enum class IdentityResult63 { USER_REQUIRED, CANCELLED, NEW_TASK_REQUIRED }
internal data class IdentityScope63(val pkg:String,val signer:String,val version:Long)
internal fun interface SecureIdentity63 {
    fun handoff(scope:IdentityScope63):IdentityResult63
}
internal fun Grant61.identityScope91() = IdentityScope63(pkg, signer, version)

/** Deliberately cannot confirm an operation. Expiry, mismatch and STOP consume
 * the opportunity just as a successful foreground check does. */
internal class Handoff91Check(
    private val expected: IdentityScope63, private val issued: Long, private val deadline: Long
) {
    private var used = false

    fun take(current: IdentityScope63?, now: Long, valid: () -> Boolean, observe: () -> View60?): IdentityResult63 {
        if (used) return IdentityResult63.CANCELLED
        used = true
        if (current != expected || now !in issued until deadline || !valid()) return IdentityResult63.CANCELLED
        val view = observe() ?: return IdentityResult63.CANCELLED
        return if (!view.dialog && view.items.isNotEmpty() && Privacy91.windowAllowed(expected.pkg, view) &&
            view.items.none { it.role == "WebView" || it.editable || Mask62.forbidden(it.role + " " + it.state + " " + it.text) } &&
            valid()) IdentityResult63.NEW_TASK_REQUIRED else IdentityResult63.CANCELLED
    }
}

/** The non-image network path gets a reduced accessibility layout. No screenshot,
 * OCR or raw gesture capability. Regions describe shape, never image contents. */
internal object NetworkVision63 {
    data class Region(val id:String,val box:Box60)
    fun layout(v:View60,g:Grant61,public149:Boolean=false):List<Region>{
        if(!g.network || v.pkg!=g.pkg || g.mode==Access61.VISUAL || !Guard60.safe(v) ||
            v.items.any{it.role.endsWith("WebView")} && (!public149 || !ImageGate104.public149(v)) || v.dialog)return emptyList()
        val mask=Mask62.plan(v)?:return emptyList()
        val frame=Box60(0,0,v.width,v.height)
        return Disclosure62.exposed(v).mapNotNull{ i->
            if(!HandsPolicy60.clear(i.box,frame,emptyList()) || i.role=="ocr" || i.editable ||
                public149 && (i.role.endsWith("WebView") || ImageGate104.passiveControl149(i)) ||
                Mask62.forbidden(i.text+" "+i.state))return@mapNotNull null
            fun lower(n:Int,d:Int)=n/(d/32).coerceAtLeast(1)*(d/32).coerceAtLeast(1)
            fun upper(n:Int,d:Int)=minOf(d,lower(n-1,d)+(d/32).coerceAtLeast(1))
            Region(i.id,Box60(lower(i.box.left,v.width),lower(i.box.top,v.height),
                upper(i.box.right,v.width),upper(i.box.bottom,v.height))).takeIf{mask.clear(it.box)}
        }
    }
}