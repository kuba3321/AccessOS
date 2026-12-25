package pl.accessos

import java.text.Normalizer

/** Only for an already authorised app window. The same geometry gates pixels and visual targets. */
internal class Mask62 private constructor(private val screen: Box60, private val zones: List<Box60>) {
    fun clear(box: Box60) = HandsPolicy60.clear(box, screen, zones)

    fun withPixels(extra: List<Box60>): Mask62? {
        if (extra.size > Pixel63.MAX_ZONES || extra.any { !HandsPolicy60.clear(it, screen, emptyList()) }) return null
        return if (extra.isEmpty()) this else Mask62(screen, zones + extra)
    }

    fun covers(y: Int) = zones.any { y in it.top until it.bottom }

    fun redact(y: Int, row: IntArray): Boolean {
        var changed = false
        for (zone in zones) if (y in zone.top until zone.bottom) {
            row.fill(0xff000000.toInt(), zone.left, zone.right)
            changed = true
        }
        return changed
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

        fun forbidden(text: String): Boolean {
            if (text.isEmpty()) return false
            if (text.length > 1024 || Guard60.privateText(text)) return true
            val folded = Normalizer.normalize(text, Normalizer.Form.NFKD).lowercase().replace('ł','l')
            return sensitiveWord.containsMatchIn(folded) || secret.containsMatchIn(folded.replace(separators, ""))
        }

        fun risk(text: String) = Guard60.blockedLabel(text) || risky.containsMatchIn(text) || longNumber.containsMatchIn(text)

        fun plan(view: View60): Mask62? {
            if (view.dialog || view.window < 0 || view.pkg.isBlank() || view.width !in 1..16384 ||
                view.height !in 1..16384 || view.width.toLong() * view.height > 8_000_000 ||
                view.items.size > 160 || !Guard60.safe(view)) return null
            val screen = Box60(0, 0, view.width, view.height)
            val padding = maxOf(2, minOf(view.width, view.height) / 80)
            val zones = mutableListOf<Box60>()
            val restricted = Disclosure62.restricted(view).toSet()
            for (item in view.items) {
                val info = item.role + " " + item.text + " " + item.state
                val b = item.box
                if (forbidden(info) || !HandsPolicy60.clear(b, screen, emptyList())) return null
                if (item in restricted) {
                    zones += Box60(maxOf(0, b.left - padding), maxOf(0, b.top - padding),
                        minOf(view.width, b.right + padding), minOf(view.height, b.bottom + padding))
                }
            }
            return Mask62(screen, zones)
        }

        fun allowed(view: View60) = plan(view) != null

        fun clear(view: View60, box: Box60) = plan(view)?.clear(box) == true

        fun sameZones(a: View60, b: View60): Boolean {
            val before = plan(a) ?: return false
            return before.zones == plan(b)?.zones
        }
    }
}
