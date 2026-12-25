package pl.accessos

import android.text.Html
import okhttp3.Call
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.Base64
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

internal class Mail48Http(token: String) : Mail48Source {
    private val bearer = AtomicReference<String?>(token)
    private val active = AtomicReference<Call?>()
    private val client = OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
        .retryOnConnectionFailure(false).callTimeout(6, TimeUnit.SECONDS).build()

    override fun cancel() {
        bearer.set(null)
        active.getAndSet(null)?.cancel()
    }

    internal fun request(id: String? = null, full: Boolean = false, query: String = ""): Request {
        val url = "https://gmail.googleapis.com/gmail/v1/users/me/messages".toHttpUrl().newBuilder()
        if (id == null) {
            url.addQueryParameter("maxResults","5").addQueryParameter("q","subject:AccessOS " + query)
                .addQueryParameter("fields","messages(id)")
        } else {
            require(id.matches(Regex("[a-zA-Z0-9_-]{1,128}")))
            url.addPathSegment(id).addQueryParameter("format", if (full) "full" else "metadata")
            if (!full) url.addQueryParameter("metadataHeaders","From").addQueryParameter("metadataHeaders","Subject")
            url.addQueryParameter("fields", if (full) "id,payload" else "id,payload(headers)")
        }
        val value = checkNotNull(bearer.get())
        require(value.isNotBlank())
        return Request.Builder().url(url.build()).header("Authorization","Bearer $value")
            .header("Cache-Control","no-store").build()
    }

    private fun fetch(request: Request, limit: Long): JSONObject {
        val call = client.newCall(request)
        active.set(call)
        try {
            check(bearer.get() != null)
            return call.execute().use { response ->
                when (response.code) {
                    401,403 -> throw Mail48Failure("Gmail odmówił dostępu. Sprawdź połączenie konta w ustawieniach.")
                    429 -> throw Mail48Failure("Osiągnięto limit Gmaila. Spróbuj później.")
                    else -> check(response.code == 200)
                }
                val data = checkNotNull(response.body).source()
                if (data.request(limit + 1)) throw Mail48Failure("Wiadomość jest za duża. Otwórz ją w Gmailu.")
                JSONObject(data.readUtf8())
            }
        } finally {
            active.compareAndSet(call,null)
        }
    }

    override fun list(query: String): List<String> {
        val results = fetch(request(query=query), 8192).optJSONArray("messages") ?: return emptyList()
        return List(minOf(5,results.length())) { results.getJSONObject(it).getString("id") }.distinct()
    }

    override fun get(id: String, full: Boolean): Mail48Message {
        val response = fetch(request(id,full), if (full) 768 * 1024L else 32768L)
        check(response.getString("id") == id)
        val part = response.getJSONObject("payload")
        require(part.header("Subject").contains("AccessOS",ignoreCase=true))
        val body = if (full) part.findText("text/plain") ?: part.findText("text/html") else null
        return Mail48Message(id, part.header("From").clean(), part.header("Subject").clean(), body.orEmpty().clean())
    }
}

private fun String.clean() = replace(Regex("""[\p{Cc}\p{Cf}\s]+"""), " ").trim()

private fun JSONObject.header(key: String): String {
    val headers = optJSONArray("headers") ?: return ""
    for (i in 0 until headers.length()) {
        val row = headers.getJSONObject(i)
        if (key.equals(row.optString("name"),true)) return row.optString("value")
    }
    return ""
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