package pl.accessos

import android.text.Html
import okhttp3.Call
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.util.Base64
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

internal class Mail48Http(
    token: String,
    private val client: Call.Factory = OkHttpClient.Builder()
        .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false)
        .callTimeout(6, TimeUnit.SECONDS).build(),
    private val onRefused:(Int)->Unit={}
) : Mail48Source {
    private val bearer = AtomicReference<String?>(token)
    private val active = AtomicReference<Call?>()
    private val base = "https://gmail.googleapis.com/gmail/v1/users/me".toHttpUrl()

    override fun cancel() {
        bearer.set(null)
        active.getAndSet(null)?.cancel()
    }

    internal fun request(id: String? = null, full: Boolean = false, query: String = ""): Request {
        val url = base.newBuilder().addPathSegment("messages")
        if (id == null) {
            url.addQueryParameter("maxResults","5").addQueryParameter("q",requireNotNull(mail48Query(query)))
                .addQueryParameter("fields","messages(id),resultSizeEstimate")
        } else {
            require(mail48Id.matches(id))
            url.addPathSegment(id).addQueryParameter("format", if (full) "full" else "metadata")
            if (!full) url.addQueryParameter("metadataHeaders","From").addQueryParameter("metadataHeaders","Subject")
            url.addQueryParameter("fields", if (full) "id,threadId,labelIds,payload" else "id,threadId,labelIds,payload(headers)")
        }
        return authorized(url.build())
    }

    internal fun threadRequest(threadId: String): Request {
        require(mail48Id.matches(threadId))
        val url = base.newBuilder().addPathSegment("threads").addPathSegment(threadId)
            .addQueryParameter("format", "metadata")
            .addQueryParameter("metadataHeaders", "Subject")
            .addQueryParameter("fields", "id,messages(id,threadId,labelIds,payload(headers))")
        return authorized(url.build())
    }

    private fun authorized(url: okhttp3.HttpUrl): Request {
        val value = checkNotNull(bearer.get())
        require(value.isNotBlank())
        return Request.Builder().url(url).header("Authorization","Bearer $value")
            .header("Cache-Control","no-store").build()
    }

    private fun fetch(request: Request, limit: Long): JSONObject {
        val call = client.newCall(request)
        active.set(call)
        try {
            check(bearer.get() != null && Workspace92.legacy())
            return call.execute().use { response ->
                when (response.code) {
                    200 -> Unit
                    400 -> throw Mail48Failure("Gmail odrzucił parametry zapytania. Spróbuj wyszukać bez frazy.")
                    401,403 -> {
                        cancel()
                        onRefused(response.code)
                        throw Mail48Failure(if(response.code==401)"Gmail odmówił dostępu do tej sesji. Połącz ponownie."
                            else "Gmail odmówił dostępu. Sprawdź uprawnienia lub limit usługi.")
                    }
                    404 -> throw Mail48Failure("Wiadomość lub wątek jest niedostępny. Wyszukaj ponownie.")
                    429 -> throw Mail48Failure("Osiągnięto limit Gmaila. Spróbuj później.")
                    in 500..599 -> throw Mail48Failure("Błąd serwera Gmaila. Spróbuj później.")
                    else -> throw Mail48Failure.invalidResponse()
                }
                val data = response.body?.source() ?: throw Mail48Failure.invalidResponse()
                if (data.request(limit + 1)) throw Mail48Failure("Odpowiedź jest za duża. Otwórz wiadomość w Gmailu.")
                val raw = data.readUtf8()
                if (raw.isBlank()) throw Mail48Failure("Gmail zwrócił pustą odpowiedź. Spróbuj ponownie.")
                JSONObject(raw)
            }
        } finally {
            active.compareAndSet(call,null)
        }
    }

    override fun list(query: String): List<String> = readPhase("Lista wiadomości") {
        val response = fetch(request(query=query), 8192)
        if (response.has("error")) throw Mail48Failure.invalidResponse()
        val estimate = when (val value = response.opt("resultSizeEstimate")) {
            null -> null
            is Int, is Long -> (value as Number).toLong().takeIf { it in 0..4294967295L }
                ?: throw Mail48Failure.invalidResponse()
            else -> throw Mail48Failure.invalidResponse()
        }
        // Gmail can omit the repeated field on an empty page. Never infer zero from missing data.
        if (!response.has("messages")) {
            if (estimate == 0L) return@readPhase emptyList()
            throw Mail48Failure.invalidResponse()
        }
        val results = response.getJSONArray("messages")
        if (results.length() == 0 && (estimate ?: 0) > 0) throw Mail48Failure.invalidResponse()
        List(minOf(5, results.length())) { results.getJSONObject(it).mailId("id") }.distinct()
    }

    override fun get(id: String, full: Boolean): Mail48Message =
        readPhase(if (full) "Treść wiadomości" else "Nagłówek wiadomości") {
            val response = fetch(request(id,full), if (full) 768 * 1024L else 32768L)
            if (response.mailId("id") != id) throw Mail48Failure.invalidResponse()
            response.message(full)
        }

    override fun thread(threadId: String): List<Mail48Message> = readPhase("Nagłówki wątku") {
        val response = fetch(threadRequest(threadId), 32768L)
        if (response.mailId("id") != threadId) throw Mail48Failure.invalidResponse()
        val messages = response.getJSONArray("messages")
        List(messages.length()) { messages.getJSONObject(it).message(false) }
    }
}

private inline fun <T> readPhase(phase: String, read: () -> T): T = try {
    read()
} catch (e: Mail48Failure) {
    throw Mail48Failure("$phase. ${e.hint}")
} catch (_: JSONException) {
    throw Mail48Failure("$phase. ${Mail48Failure.invalidResponse().hint}")
} catch (_: IOException) {
    throw Mail48Failure("$phase. Nie udało się dokończyć połączenia z Gmailem. Sprawdź sieć i wyszukaj ponownie.")
}

private fun JSONObject.mailId(key: String) = (opt(key) as? String)?.takeIf(mail48Id::matches)
    ?: throw Mail48Failure.invalidResponse()

private fun JSONObject.message(full: Boolean): Mail48Message {
    val part = getJSONObject("payload")
    val subject = part.header("Subject")
    if (subject.isBlank()) throw Mail48Failure.invalidResponse()
    val labels = if (!has("labelIds")) emptySet() else {
        val array = getJSONArray("labelIds")
        List(array.length()) { array.getString(it) }.toSet()
    }
    val message = Mail48Message(mailId("id"), mail50Header(part.header("From")), mail50Header(subject),
        "", mailId("threadId"), labels)
    message.checkScope()
    if (!full) return message
    val body = try {
        part.findText("text/plain") ?: part.findText("text/html")
    } catch (_: IllegalArgumentException) {
        throw Mail48Failure("Nie udało się odczytać kodowania treści. Otwórz wiadomość w Gmailu.")
    }
    return Mail48Message(message.id, message.from, message.subject, body.orEmpty().clean(), message.threadId, labels)
}

private fun String.clean() = replace(Regex("""[\p{Cc}\p{Cf}\s]+"""), " ").trim()

private fun JSONObject.header(key: String): String {
    val headers = optJSONArray("headers") ?: return ""
    var found: String? = null
    for (i in 0 until headers.length()) {
        val row = headers.getJSONObject(i)
        if (!key.equals(row.optString("name"), true)) continue
        if (found != null) throw Mail48Failure.invalidResponse()
        found = row.opt("value") as? String ?: throw Mail48Failure.invalidResponse()
    }
    return found.orEmpty()
}

private fun JSONObject.findText(kind: String, depth: Int = 0): String? {
    if (depth > 8 || optString("filename").isNotBlank()) return null
    val disposition = header("Content-Disposition")
    if (disposition.trimStart().startsWith("attachment",true)) return null
    val mime = optString("mimeType").lowercase()
    if (mime.startsWith("multipart/")) {
        val parts = optJSONArray("parts") ?: return null
        for (i in 0 until minOf(parts.length(), 32)) {
            parts.getJSONObject(i).findText(kind,depth+1)?.let { return it }
        }
    }
    if (mime != kind) return null
    val body = optJSONObject("body") ?: return null
    if (body.has("attachmentId")) return null
    return mail48Text(body.optString("data"), mime, disposition, header("Content-Type"))
}

internal fun mail48Text(data: String, mime: String, disposition: String, type: String = ""): String? {
    if (mime !in setOf("text/plain","text/html") || disposition.trimStart().startsWith("attachment",true)) return null
    val charset = Regex("""charset\s*=\s*["']?([\w.-]+)""", RegexOption.IGNORE_CASE).find(type)
        ?.groupValues?.get(1) ?: "UTF-8"
    val raw = String(Base64.getUrlDecoder().decode(data), charset(charset))
    val text = if (mime == "text/html") Html.fromHtml(raw,Html.FROM_HTML_MODE_COMPACT).toString() else raw
    return text.takeIf(String::isNotBlank)
}
