package pl.accessos

/** Only the most recent accepted fragment, in this editor's RAM. */
internal class ContactDraftEdit101(val before: String, val after: String, val start: Int)

internal fun contactDraftEdit101(current: String, phrase: String, replacing: ContactDraftEdit101? = null): ContactDraftEdit101? {
    if (!contactText101(current, CONTACT_BODY_LIMIT101, multiline = true) ||
        !contactText101(phrase, CONTACT_BODY_LIMIT101) || phrase.isBlank()) return null
    val prefix = if (replacing == null) {
        current + if (current.isNotEmpty() && !current.last().isWhitespace()) " " else ""
    } else {
        if (replacing.after != current || replacing.start !in 0..current.length) return null
        current.substring(0, replacing.start)
    }
    val next = prefix + phrase.trim()
    if (next.length > CONTACT_BODY_LIMIT101) return null
    return ContactDraftEdit101(current, next, prefix.length)
}
