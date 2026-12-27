package pl.accessos

import java.text.Normalizer
import java.util.Locale

/** The only result visible to Control60. No credential, account, provider handle,
 * or bearer may be represented in the agent protocol. No log-in provider yet. */
internal enum class IdentityDisposition62 { PUBLIC, LOCAL_HANDOFF_REQUIRED }

internal object SecureIdentity62 {
    private val marker=Regex("""(?iu)\b(?:bearer|token|sekret|api[ _-]*key|klucz[ _-]*api|cvv|cvc|kod\s+(?:jednorazowy|autoryzacyjny))\b""")
    private val challenge = Regex("""(?:\b(?:login|biometric\w*|2sv|mfa|passphrase|captcha|passkey|credential[s]?|cvv|otp|totp|pin)\b|sign[ -]?in|log[ -]?in|autoryzac|uwierzytel|odcisk.{0,12}palca|odblokuj|rozpoznawani[ae] twarzy|fingerprint|face id|security key|klucz bezpiecz|kod(?:em|u)?[ :_-]*(?:sms|logowan|dostępu|jednoraz|weryfik|autoryzac|potwierdz|zabezpiec)|recovery code|two[ -]factor|kod[: ]+\d{4,}|bearer\s+[a-z0-9._-]+|(?:access|refresh|id)[_-]?token\s*[:=]|\b\d{3}[- ]\d{3}\b|(?:\d[ -]){5}\d|(?:https?://|www\.)\S*[?@#])""")
    fun protected(value:String):Boolean {
        val folded=Normalizer.normalize(value,Normalizer.Form.NFKC).lowercase(Locale.ROOT)
            .replace(Regex("""\p{Cf}"""),"").replace(Regex("""\s+""")," ")
        return marker.containsMatchIn(folded) || challenge.containsMatchIn(folded)
    }

    fun inspect(v:View60):IdentityDisposition62{
        var numeric = false
        val blocked=v.items.any { item ->
            when (PublicNumbers149.kind(item.text)) {
                PublicNumbers149.Kind.ORDINARY -> Guard60.privateText(item.text+" "+item.state+" "+item.role)
                PublicNumbers149.Kind.BLOCKED -> true
                else -> {
                    numeric = true
                    item.editable || item.role.endsWith("EditText") || item.ops.isNotEmpty() ||
                        item.editorText!=null || item.editorHint!=null || item.slider!=null ||
                        !PublicNumbers149.plainState(item.state) || Mask62.forbidden(item.role)
                }
            }
        } || numeric && v.items.any(PublicNumbers149::sensitiveContext)
        return if(blocked)IdentityDisposition62.LOCAL_HANDOFF_REQUIRED else IdentityDisposition62.PUBLIC
    }
}

/** Outgoing model context is a projection, never the full tree. Do not mask
 * text in-place in the original: local checks still need the exact snapshot. */
internal object Disclosure62 {
    private fun sensitive(i:Item60,document:Boolean)=i.editable || PublicNumbers149.restricted(i.text) ||
        Mask62.forbiddenObservation(i.text,i.state) || i.role.endsWith("EditText") || "set_text" in i.ops ||
        i.state.split(' ').any{it=="masked" || it=="editable"} ||
        if(document) Mask62.privateContent175(i.role+" "+i.text+" "+i.state)
        else Mask62.risk(i.role+" "+i.text+" "+i.state)
    private fun canonical(s:String)=Normalizer.normalize(s,Normalizer.Form.NFKC)
        .lowercase(Locale.ROOT).replace(Regex("""[\p{Cf}\s]+"""),"")
    private fun overlaps(a:Box60,b:Box60)=a.left<b.right && b.left<a.right && a.top<b.bottom && b.top<a.bottom

    // A mirrored value may live in a sibling, far away from its original field.
    // Share sources with pixel redaction. Avoid propagating area through large parents.
    fun restricted(v:View60):List<Item60>{
        val document=WebScroll175.passiveDocument(v)
        val fields=v.items.filter { sensitive(it,document) }
        if(fields.isEmpty())return emptyList()
        val values=fields.flatMap { it.text.split('·')+listOfNotNull(it.editorText) }.map(::canonical).filter{it.isNotEmpty()}.toSet()
        return v.items.filter { item ->
            item in fields || values.isNotEmpty() &&
                canonical(item.text+" "+item.state).let{ data -> values.any{it in data} }
        }
    }
    fun exposed(v:View60):List<Item60>{
        val fields=restricted(v)
        return if(fields.isEmpty())v.items else v.items.filter { i -> fields.none { f ->
            i==f || overlaps(i.box,f.box)
        } }
    }
}
