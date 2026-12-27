package pl.accessos

/**
 * RAM-only position. Recheck the ordered headers on every thread advance, and
 * the complete body before using a nonzero offset. Never retain message text.
 */
internal class MailPlace101 private constructor(
    val position: Int, val thread: Boolean, private val revision: String,
    private val item: Int, private val offset: Int, private val bodyRevision: String?
) {
    companion object {
        private const val LENGTH = 4000

        private fun changed(): Nothing =
            throw Mail48Failure("Wiadomość lub wątek zmieniły się. Przerwałam odczyt. Wyszukaj ponownie.")

        fun read(
            entries: List<Mail48Message>, position: Int, thread: Boolean, resume: MailPlace101?,
            capture: ((String,String,Int,Boolean) -> Unit)?,
            get: (String) -> Mail48Message
        ): Pair<String, MailPlace101?> {
            val revision = hash82(entries.joinToString("\u0000") {
                listOf(it.id, it.threadId, it.from, it.subject, it.date.toString()).joinToString("\u0000")
            })
            if (resume != null && revision != resume.revision) changed()
            val item = resume?.item ?: 0
            val offset = resume?.offset ?: 0
            val header = entries.getOrNull(item) ?: changed()
            val message = get(header.id)
            if (!header.sameHeader(message)) changed()
            val body = message.text.ifBlank { Mail48Message.unavailable }
            val digest = hash82(message.attachments + "\u0000" + body)
            if (offset > 0 && digest != resume?.bodyRevision) changed()
            var end = minOf(body.length, offset + LENGTH)
            if (end < body.length) {
                val boundary = body.lastIndexOf(' ', end - 1)
                if (boundary > offset + LENGTH / 2) end = boundary + 1
                else if (body[end - 1].isHighSurrogate()) end--
            }
            val next = when {
                end < body.length -> MailPlace101(position, thread, revision, item, end, digest)
                item < entries.lastIndex -> MailPlace101(position, thread, revision, item + 1, 0, null)
                else -> null
            }
            val source = buildString {
                if (thread) append("Wątek z pozycji "+(position+1)+". Wiadomość "+(item+1)+" z "+entries.size+". ")
                else append("Wiadomość z pozycji "+(position+1)+". ")
                append(message.timestamp)
                append(message.title)
            }
            if (message.text.isNotBlank()) capture?.invoke(source,body.substring(offset,end),offset,end==body.length)
            val answer = buildString {
                append(source)
                if (offset == 0 && message.attachments.isNotEmpty()) append(" "+message.attachments)
                append(if (offset == 0) " Treść. " else " Dalsza część. ")
                append(body, offset, end)
                append(when {
                    end < body.length -> "\nTo część listu. Wybierz Czytaj dalej."
                    next != null -> "\nW wątku są kolejne wiadomości. Wybierz Czytaj dalej."
                    thread -> "\nKoniec dostępnego wątku."
                    else -> "\nKoniec wiadomości."
                })
            }
            return answer to next
        }
    }
}
