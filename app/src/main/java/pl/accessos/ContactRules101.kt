package pl.accessos

internal data class ContactPerson101(val id: Long, val name: String) {
    override fun toString() = "[kontakt lokalny]"
}

internal data class ContactPhone101(val person: ContactPerson101, val id: Long, val number: String, val label: String) {
    override fun toString() = "[numer lokalny]"
}

internal enum class ContactChannel101(val displayName: String, val actionLabel: String) {
    PHONE("Telefon", "Otwórz numer w Telefonie"),
    SMS("SMS", "Otwórz edytor SMS"),
    WHATSAPP("WhatsApp", "Otwórz rozmowę WhatsApp");

    val draftLabel get() = if (this == WHATSAPP) "rozmowę WhatsApp" else displayName
}

internal data class ContactDestination101(val channel: ContactChannel101, val address: String, val body: String) {
    override fun toString() = "[prywatne przekazanie]"
}

internal const val CONTACT_QUERY_LIMIT101 = 80
internal const val CONTACT_MATCH_LIMIT101 = 12
internal const val CONTACT_BODY_LIMIT101 = 2000

private val nameCharacters101 = Regex("""[\p{L}\p{M}\p{Nd} .’'\-]+""")
private val numberCharacters101 = Regex("""\+?[0-9 ()-]+""")
private val incompleteUtf16 = Regex("""\p{Cs}""")
private val national101 = Regex("""[0-9]{5,15}""")
private val international101 = Regex("""\+[1-9][0-9]{4,14}""")

internal fun contactQuery101(raw: String): String? = raw.trim(' ').replace(Regex(" +"), " ").takeIf {
    raw.length <= CONTACT_QUERY_LIMIT101 && it.any(Char::isLetter) && nameCharacters101.matches(it)
}

internal fun contactNumber101(raw: String): String? {
    if (raw.length !in 5..40 || !numberCharacters101.matches(raw.trim(' '))) return null
    return raw.filter { it in '0'..'9' || it == '+' }.takeIf {
        national101.matches(it) || international101.matches(it)
    }
}

internal fun contactMatches101(people: List<ContactPerson101>): List<ContactPerson101>? {
    val distinct = people.distinct()
    if (distinct.size > CONTACT_MATCH_LIMIT101 || distinct.distinctBy { it.id }.size != distinct.size) return null
    return distinct.sortedWith(compareBy({ it.name }, { it.id }))
}

internal fun contactText101(raw: String, limit: Int, multiline: Boolean = false): Boolean =
    raw.length <= limit && !incompleteUtf16.containsMatchIn(raw) && raw.none {
        if (it == '\n' && multiline) false
        else it.isISOControl() || it.category in setOf(
            CharCategory.FORMAT, CharCategory.LINE_SEPARATOR, CharCategory.PARAGRAPH_SEPARATOR
        )
    }

internal fun contactDigits101(number: String) = number.map { if (it == '+') "plus" else it.toString() }.joinToString(", ")

internal fun contactWhatsApp101(number: String): String? {
    val international = if (number.startsWith("00")) "+" + number.drop(2) else number
    return international.takeIf { international101.matches(it) }?.drop(1)
}

internal class ContactHandoff101 private constructor(
    private val phone: ContactPhone101,
    private val target: ContactDestination101,
    private val issued: Long,
    private val appLabel: String?
) {
    private var complete = false
    private var approval: Readback100<ContactPhone101>? = null

    fun readback(): String {
        val recipient = "${phone.person.name}. Numer ${contactDigits101(phone.number)}."
        val detail = when (target.channel) {
            ContactChannel101.PHONE -> "Po przekazaniu połączenie rozpoczniesz w Telefonie."
            ContactChannel101.SMS -> "Po przekazaniu możesz wysłać SMS w aplikacji Wiadomości."
            ContactChannel101.WHATSAPP -> "Po przekazaniu WhatsApp otrzyma numer i przygotowany tekst. " +
                "Może połączyć się z internetem. Wiadomość wyślesz w WhatsAppie."
        }
        val text = if (target.body.isBlank()) " Treść wiadomości jest pusta." else " Treść wiadomości. ${target.body}"
        val application = appLabel?.let { " Aplikacja $it." }.orEmpty()
        return "${target.channel.actionLabel}.$application $recipient" +
            (if (target.channel == ContactChannel101.PHONE) "" else text) + " $detail"
    }

    @Synchronized fun played(ok: Boolean, at: Long = issued): Boolean {
        if (complete) return false
        complete = true
        if (!ok || at < issued) return false
        approval = Readback100(phone, at).apply { played(true) }
        return true
    }

    @Synchronized fun consume(fresh: ContactPhone101, now: Long): ContactDestination101? {
        complete = true
        val approved = approval
        approval = null
        return target.takeIf { approved?.consume(fresh, now) == true }
    }

    companion object {
        fun create(phone: ContactPhone101, channel: ContactChannel101, body: String, at: Long,
            appLabel: String? = null): ContactHandoff101? {
            if (!contactText101(body, CONTACT_BODY_LIMIT101, multiline = true)) return null
            if (channel == ContactChannel101.PHONE && body.isNotEmpty()) return null
            val number = contactNumber101(phone.number) ?: return null
            val address = if (channel == ContactChannel101.WHATSAPP) contactWhatsApp101(number) ?: return null else number
            val label = appLabel?.takeIf { it.isNotBlank() && contactText101(it, 80) }
            return ContactHandoff101(phone, ContactDestination101(channel, address, body), at, label)
        }
    }
}
