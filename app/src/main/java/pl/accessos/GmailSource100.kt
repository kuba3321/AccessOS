package pl.accessos

import okhttp3.Call
import java.io.IOException
import java.util.concurrent.atomic.AtomicReference

/** Keep only the active query, bounded page tokens and checked headers in this lease. */
internal class GmailSource100(
    private val lease: GoogleLease100,
    approve: (WorkspaceApproval100) -> Int? = { null },
    onRefused: (Int) -> Unit = {},
    client: Call.Factory = WorkspaceTransport100.http
) : Mail48Source {
    private val transport = WorkspaceTransport100(lease, approve, onRefused, client)
    private class Search(
        val query: String, val anchors: Map<String, Mail48Message> = emptyMap(),
        val cursor: String? = null, val seen: Set<String> = emptySet(),
        val detail: Map<String, Mail48Message> = emptyMap(),
        val olderThreads:Set<String> = emptySet(), val olderMessages:Set<String> = emptySet(),
        val singleResult:Boolean = false
    )
    private val headers = AtomicReference<Search?>(Search(""))
    private val close: () -> Unit = { cancel() }

    init { lease.onRevoke(close) }

    override fun cancel() {
        headers.set(null)
        transport.cancel()
        lease.forget(close)
    }

    private inline fun <T> read(action: () -> T): T = try {
        transport.checkAccess()
        action().also { transport.checkAccess() }
    } catch (e: Mail48Failure) {
        throw e
    } catch (_: IOException) {
        throw Mail48Failure("Przerwano połączenie z Gmailem. Sprawdź sieć i wyszukaj ponownie.")
    } catch (_: RuntimeException) {
        throw Mail48Failure.invalidResponse()
    }

    override val hasMore get() = headers.get()?.cursor != null
    override val singleResult get() = headers.get()?.singleResult == true

    @Synchronized override fun list(query: String) = page(query)
    @Synchronized override fun more() = page(null)

    private fun page(query: String?): List<String> = read {
        val old = headers.get() ?: invalid()
        val start = if (query == null) old else Search(query)
        if (query == null && old.cursor == null) invalid()
        val clear = Search("")
        if (!headers.compareAndSet(old, clear)) invalid()
        val rollover = start.anchors.size==20
        val olderThreads = if (rollover) start.olderThreads+start.anchors.values.map{it.threadId} else start.olderThreads
        val olderMessages = if (rollover) start.olderMessages+start.anchors.keys else start.olderMessages
        val items = if (rollover) mutableMapOf() else start.anchors.toMutableMap()
        val ids = start.anchors.values.mapTo(olderThreads.toMutableSet()) { it.threadId }
        val pages = start.seen.toMutableSet()
        val size = 20 - items.size
        var cursor = start.cursor
        var attempts = 0
        var single = false
        val added = mutableListOf<String>()
        do {
            if (++attempts > 3) throw Mail48Failure("Nie sprawdziłam wszystkich stron. Zawęź wyszukiwanie w Gmailu.")
            if (pages.size>=20) throw Mail48Failure("Osiągnęłam limit 20 stron tego wyszukiwania. Zawęź wyszukiwanie.")
            val result = transport.search(start.query, cursor, size)
            if ("truncated" in result && result["truncated"] != false) invalid()
            if ("omittedContent" in result) throw Mail48Failure(
                "Google pominął część wątków ze względu na ochronę danych. Nie mogę podać pełnego wyniku.")
            val page = if ("threads" in result) result.list100("threads") else emptyList<Any?>()
            if (page.size > (if (transport.summary) size else minOf(size,5))) invalid()
            cursor = if ("nextPageToken" in result) result.string100("nextPageToken") else null
            if (cursor != null && (cursor.length !in 1..4096 || cursor.isBlank() || !pages.add(cursor))) invalid()
            // A single visible last page is not a unique search result. An
            // estimate may veto auto-selection but cannot establish it.
            single = query != null && attempts == 1 && page.size == 1 && cursor == null &&
                ("resultCountEstimate" !in result || result["resultCountEstimate"] == "1")
            // Gmail documents {} as an empty search. Unknown shapes and conflicting counts still fail.
            if (cursor == null && page.isEmpty() && result.isNotEmpty() &&
                ((result["resultCountEstimate"] != "0" && "threads" !in result) ||
                    ("resultCountEstimate" in result && result["resultCountEstimate"] != "0"))) invalid()
            for (raw in page) {
                val row = raw as WorkspaceFields100
                val id = row.id("id")
                if (!ids.add(id) || "omittedContent" in row || "truncated" in row && row["truncated"] != false) invalid()
                val last = if (transport.summary) {
                    if ("messageCount" in row && (row["messageCount"] as Long) < 1L) invalid()
                    (row.list100("messages").single() as WorkspaceFields100).message(id, false)
                } else fetchThread(id).last()
                if (last.id in olderMessages || items.put(last.id, last) != null) invalid()
                added += last.id
            }
        } while (cursor != null && added.isEmpty())
        if (!headers.compareAndSet(clear, Search(start.query, items, cursor, pages,olderThreads=olderThreads,
                olderMessages=olderMessages,singleResult=single))) invalid()
        added
    }

    @Synchronized override fun get(id: String, full: Boolean): Mail48Message = read {
        val search = headers.get() ?: invalid()
        val expected = search.detail[id] ?: search.anchors[id] ?: invalid()
        if (!full) return@read expected
        val data = transport.message(id)
        if (data.id("threadId") != expected.threadId) invalid()
        val message = data.message(expected.threadId, true)
        if (!message.sameHeader(expected)) invalid()
        message
    }

    @Synchronized override fun thread(threadId: String): List<Mail48Message> = read {
        val old = headers.get() ?: invalid()
        if (old.anchors.values.none { it.threadId == threadId }) invalid()
        val messages = fetchThread(threadId)
        for (msg in messages) if (old.anchors[msg.id]?.let { !it.sameHeader(msg) } == true) invalid()
        val updated = Search(old.query, old.anchors, old.cursor, old.seen, messages.associateBy { it.id },
            old.olderThreads,old.olderMessages,old.singleResult)
        if (!headers.compareAndSet(old, updated)) invalid()
        messages
    }

    private fun fetchThread(id: String): List<Mail48Message> {
        val result = transport.thread(id)
        if (result.id("id") != id || "omittedContent" in result ||
            "truncated" in result && result["truncated"] != false) invalid()
        val entries = result.list100("messages")
        if (entries.size > 256) throw Mail48Failure("Wątek przekracza limit 256 wiadomości. Wybierz pojedynczy list.")
        if (entries.isEmpty() || ("messageCount" in result && result["messageCount"] != entries.size.toLong())) invalid()
        val seen = mutableSetOf<String>()
        return entries.map {
            val msg = (it as WorkspaceFields100).message(id, false)
            if (!seen.add(msg.id)) invalid()
            msg
        }
    }

    private fun WorkspaceFields100.id(key: String) = string100(key).takeIf(mail48Id::matches) ?: invalid()

    private fun WorkspaceFields100.message(parent: String, full: Boolean): Mail48Message {
        if ("omittedContent" in this || ("truncated" in this && this["truncated"] != false)) invalid()
        if ("threadId" in this && id("threadId") != parent) invalid()
        val labels = if ("labelIds" in this) list100("labelIds").map { it as String }.toSet() else emptySet()
        fun header(key:String) = mail50Header(string100(key).takeIf { it.length <= 2048 } ?: invalid())
        val sender = if ("sender" in this) header("sender") else ""
        val subject = header("subject")
        val date = if ("date" in this) java.time.Instant.parse(string100("date")) else null
        val text = if (full && "plaintextBody" in this) string100("plaintextBody")
            .replace(Regex("""[\p{Cc}\p{Cf}\s]+"""), " ").trim() else ""
        return Mail48Message(id("id"), sender, subject, text, parent, labels, date,
            if (full) attachments() else "").also { it.checkScope() }
    }

    private fun WorkspaceFields100.attachments():String {
        val ids = if ("attachmentIds" in this) list100("attachmentIds") else emptyList<Any?>()
        val rows = if ("attachments" in this) list100("attachments") else emptyList<Any?>()
        if (rows.isEmpty() && ids.isEmpty()) return ""
        val prefix = "Załączniki. Ich treści nie pobieram. "
        if (rows.isEmpty()) return prefix + "Liczba plików według Gmaila: "+ids.size+". Brak nazw."
        val details = rows.take(10).mapIndexed { i, raw ->
            val row = raw as WorkspaceFields100
            fun field(key:String) = if (key in row) mail50Header(row.string100(key)).takeIf { it.length <= 256 }
                ?: "zbyt długi opis" else "brak danych"
            "Plik "+(i+1)+". "+field("filename")+". Typ "+field("mimeType")+"."
        }
        val limit = if (rows.size > 10) "Podaję pierwsze 10 z "+rows.size+". " else ""
        val missing = if (ids.isNotEmpty() && ids.size != rows.size) "Wykaz może być niepełny. " else ""
        return prefix + missing + limit + details.joinToString(" ")
    }

    private fun invalid(): Nothing = throw Mail48Failure.invalidResponse()
}
