package pl.accessos

/** A separate, non-upgradable grant. Even a matching signing key cannot promote an
 * ordinary navigation grant to post-login access or the other way round. */
internal object Login95 {
    fun admit(pkg:String,label:String,permissions:Set<String>) =
        PublicAccess62.admit(pkg,label,permissions-setOf("android.permission.USE_BIOMETRIC","android.permission.USE_FINGERPRINT")) &&
            pkg !in Apps60.packages.values
    fun duration(ms:Long)=when(ms){60_000L,300_000L->ms;else->120_000L}

    // Reject potential secrets, identifiers, codes, URLs, control chars. No intent parsing.
    private val request=Regex("""[\p{L}\p{M} ,.?-]{3,160}""")
    fun goal(g:Grant61,q:String,consent:Boolean):String? = q.takeIf {
        consent && g.assisted95 && g.network && g.mode==Access61.NAV && !g.autoTabs &&
            request.matches(it) && it.any(Char::isLetter) && !it.contains(Regex("""\p{L}\.\p{L}""")) &&
            !Guard60.privateText(it) && !Guard60.blockedLabel(it) && !Mask62.risk(it) && Core80.allowed(it)
    }
}

/** Freeze the local permission before the model sees the application alias. */
internal class Offer95(private val grant:Grant61,private val generation:String?) {
    fun matches(current:Grant61,namespace:String?) = grant == current && generation == namespace &&
        (!grant.assisted95 || !generation.isNullOrBlank())
}

/** Only an ephemeral user request. No task, credentials, model decision or authorization. */
internal class ReadTicket95(goal:String?,private val born:Long,private val expires:Long) {
    var reminder:String?=goal
        private set
    fun forget(){ reminder=null }
    fun take(now:Long,allowed:Boolean):String? {
        val value=reminder
        forget()
        return value.takeIf{allowed && now in born until expires}
    }
}
