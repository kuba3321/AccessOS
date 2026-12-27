package pl.accessos

import java.text.Normalizer

/** Only for an already authorised app window. The same geometry gates pixels and visual targets. */
internal class Mask62 private constructor(private val screen: Box60, private val zones: List<Box60>,
                                        private val projected161: Boolean = false,
                                        private val verified173: Boolean = false) {
    fun clear(box: Box60) = HandsPolicy60.clear(box, screen, zones)

    fun withPixels(extra: List<Box60>): Mask62? {
        if (extra.size > Pixel63.MAX_ZONES || extra.any { !HandsPolicy60.clear(it, screen, emptyList()) }) return null
        // A whole image with a proven structural gap retains exactly that
        // local exclusion. No earlier pixel mask can be attached to it.
        if (verified173) return takeIf { extra == zones }
        // A projected photo must carry its exact omissions in blocked63.
        // The prefix already covers those pixels, so do not pad it twice.
        if (projected161) return if (extra.take(zones.size) == zones) Mask62(screen,extra.toList()) else null
        return if (extra.isEmpty()) this else Mask62(screen, zones + extra)
    }

    companion object {
        private val separators = Regex("""[^\p{L}\p{N}]+""")
        private val sensitiveWord = Regex("""(?:^|[^\p{L}\p{N}])(?:twarz|(?:pin|otp|totp|2fa|mfa)(?:$|[^\p{L}\p{N}]))""")
        private val secret = Regex(
            """biometr|fingerprint|faceid|faceunlock|facerecog|iris(sca|recog)|odcisk|liniipapil|skantwarz|teczowk|""" +
            """haslo|hasla|haslem|pass(word|key|code)|credential|authenticat|uwierzytel|log(in|on)|""" +
            """sign(in|on)|zalog|logowan|username|nazwauzytkownika|twofactor|kod(weryfik|jednoraz)|""" +
            """onetime(code|password)|verificationcode|pin(code|entry|input)|kodpin|otp(code|input)|cvv|recoveryphrase""")
        private val longNumber = Regex("""\p{Nd}(?:[\p{Zs}\p{Pd}./()]*\p{Nd}){9}""")
        private val risky = Regex("""(?i)card.?number|numer.?karty|iban|adres|e.?mail|telefon|phone|kontakt|contact|token|secret|sensitive|private|prywatn|payment|portfel|wallet""")

        fun forbidden(text: String, limit: Int = 1024): Boolean {
            if (text.isEmpty()) return false
            if (text.length > limit || Guard60.privateText(text)) return true
            val folded = Normalizer.normalize(text, Normalizer.Form.NFKD).lowercase().replace('ł','l')
            return sensitiveWord.containsMatchIn(folded) || secret.containsMatchIn(folded.replace(separators, ""))
        }

        // An instruction may describe an action. Keep the action veto at every
        // actuator, and classify sensitive content separately on read-only pages.
        private val protectedContext=Regex("""(?i)przelew|zapłać|płatność|pay now|purchase|konto|account|permission|uprawnien|grant access|zezwól|autoryz|kod sms""")
        fun privateContent175(text:String) = risky.containsMatchIn(text) || longNumber.containsMatchIn(text) ||
            protectedContext.containsMatchIn(Normalizer.normalize(text,Normalizer.Form.NFKC))
        fun risk(text: String) = Guard60.blockedLabel(text) || privateContent175(text)

        /** Admission to the local observation only. Disclosure62 still removes
         * ambiguous values, their copies and anything inside their bounds. */
        fun forbiddenObservation(text:String, state:String = "", role:String = ""):Boolean {
            if (text.length + state.length + role.length + 2 > 1024) return true
            return when (PublicNumbers149.kind(text)) {
                PublicNumbers149.Kind.ORDINARY -> forbidden("$role $text $state")
                PublicNumbers149.Kind.BLOCKED -> true
                else -> !PublicNumbers149.plainState(state) || forbidden(role)
            }
        }

        fun plan(view: View60): Mask62? {
            if (view.dialog || view.window < 0 || view.pkg.isBlank() || view.width !in 1..16384 ||
                view.height !in 1..16384 || view.width.toLong() * view.height > 8_000_000 ||
                view.items.size > 160 || !Guard60.safe(view)) return null
            val screen = Box60(0, 0, view.width, view.height)
            if (view.omitted161.isNotEmpty() || view.proof173 != null) {
                if (!view.localOcrVeto || view.items.isNotEmpty() || view.revision < 0 ||
                    view.omitted161.size !in 1..8) return null
                val omitted = view.omitted161.toList()
                if (omitted.any { !HandsPolicy60.clear(it,screen,emptyList()) }) return null
                val proven = view.proof173 != null
                if (proven && (omitted.size != 1 || !Window162.valid(view) || !Partial161.verified173(view)))
                    return null
                return Mask62(screen, omitted, projected161 = true, verified173 = proven)
            }
            val padding = maxOf(2, minOf(view.width, view.height) / 80)
            val zones = mutableListOf<Box60>()
            val restricted = Disclosure62.restricted(view).toSet()
            for (item in view.items) {
                val b = item.box
                if (forbiddenObservation(item.text,item.state,item.role) ||
                    !HandsPolicy60.clear(b, screen, emptyList())) return null
                if (item in restricted) {
                    zones += Box60(maxOf(0, b.left - padding), maxOf(0, b.top - padding),
                        minOf(view.width, b.right + padding), minOf(view.height, b.bottom + padding))
                }
            }
            return Mask62(screen, zones)
        }

        fun allowed(view: View60) = plan(view) != null

        // A verified public gap blocks local targets only. An unproven gap
        // or a restricted field always vetoes the entire capture.
        fun whole171(view: View60): Boolean {
            if (view.revision < 0 || !Window162.valid(view)) return false
            val mask = plan(view) ?: return false
            if (mask.projected161) return mask.verified173
            return mask.zones.isEmpty() && view.items.none {
                it.editorText != null || it.editorHint != null || it.emptyEditor ||
                it.searchField || it.nativeSearch152 || it.verifiedWrite || it.vacant166 }
        }

        fun clear(view: View60, box: Box60) = plan(view)?.clear(box) == true

        fun sameZones(a: View60, b: View60): Boolean {
            val before = plan(a) ?: return false
            val after = plan(b) ?: return false
            return a.proof173 == b.proof173 && before.projected161 == after.projected161 && before.zones == after.zones &&
                (!before.projected161 || before.screen == after.screen)
        }
    }
}
