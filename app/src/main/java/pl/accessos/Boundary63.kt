package pl.accessos

/** The local UI may eventually broker authentication. No account, secret, token,
 * screen or callback capable of authorising a continuation crosses this boundary. */
internal enum class IdentityResult63 { USER_REQUIRED, CANCELLED, NEW_TASK_REQUIRED }
internal data class IdentityScope63(val pkg:String,val signer:String,val version:Long)
internal fun interface SecureIdentity63 {
    fun handoff(scope:IdentityScope63):IdentityResult63
    companion object {
        val localOnly=SecureIdentity63{IdentityResult63.USER_REQUIRED}
    }
}

/** Network apps currently get only a reduced accessibility layout. No screenshot,
 * OCR or raw gesture capability. Regions describe shape, never image contents. */
internal object NetworkVision63 {
    data class Region(val id:String,val box:Box60)
    fun layout(v:View60,g:Grant61):List<Region>{
        if(!g.network || v.pkg!=g.pkg || g.mode==Access61.VISUAL || !Guard60.safe(v) ||
            v.items.any{it.role=="WebView"} || v.dialog)return emptyList()
        val mask=Mask62.plan(v)?:return emptyList()
        val frame=Box60(0,0,v.width,v.height)
        return Disclosure62.exposed(v).mapNotNull{ i->
            if(!HandsPolicy60.clear(i.box,frame,emptyList()) || i.role=="ocr" || i.editable ||
                Mask62.forbidden(i.text+" "+i.state))return@mapNotNull null
            fun lower(n:Int,d:Int)=n/(d/32).coerceAtLeast(1)*(d/32).coerceAtLeast(1)
            fun upper(n:Int,d:Int)=minOf(d,lower(n-1,d)+(d/32).coerceAtLeast(1))
            Region(i.id,Box60(lower(i.box.left,v.width),lower(i.box.top,v.height),
                upper(i.box.right,v.width),upper(i.box.bottom,v.height))).takeIf{mask.clear(it.box)}
        }
    }
}