package pl.accessos

import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.Response
import okio.BufferedSink
import java.nio.ByteBuffer
import java.util.Collections
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

internal class WorkspaceChoice100(val code: String, val label: String) {
    val allowed get() = code == "ALLOW_ONCE" || code == "DENY_ONCE"
}

// Deliberately excludes the account, opaque state, raw arguments and continuation.
internal class WorkspaceApproval100(
    val tool: String, val message: String, val title: String, val options: List<WorkspaceChoice100>
)

internal typealias WorkspaceFields100 = Map<*, *>

internal fun WorkspaceFields100.string100(key: String) = (get(key) as? String) ?: throw Mail48Failure.invalidResponse()
internal fun WorkspaceFields100.list100(key: String) = (get(key) as? List<*>) ?: throw Mail48Failure.invalidResponse()
private fun WorkspaceFields100.obj(key: String) = (get(key) as? WorkspaceFields100) ?: throw Mail48Failure.invalidResponse()
private fun invalid(): Nothing = throw Mail48Failure.invalidResponse()
private fun denied(): Nothing = throw Mail48Failure("Nie udzielono jednorazowej zgody Google. Odczyt zatrzymany.")

/** One serial worker per reader. No server, tool or argument map is accepted from a model. */
internal class WorkspaceTransport100(
    private val lease: GoogleLease100,
    private val approve: (WorkspaceApproval100) -> Int?,
    private val onRefused: (Int) -> Unit,
    private val client: Call.Factory
) {
    companion object {
        private const val URL = "https://gmailmcp.googleapis.com/mcp/v1"
        private const val VERSION = "2026-07-28"
        private const val LIMIT = 768L * 1024
        private val meta = mapOf(
            "io.modelcontextprotocol/protocolVersion" to VERSION,
            "io.modelcontextprotocol/clientInfo" to mapOf("name" to "AccessOS", "version" to BuildConfig.VERSION_NAME),
            "io.modelcontextprotocol/clientCapabilities" to mapOf("elicitation" to mapOf("form" to emptyMap<String, Any>()))
        )
        private val inputs = mapOf(
            "search_threads" to mapOf("query" to "string", "pageSize" to "integer", "pageToken" to "string", "view" to "string"),
            "get_thread" to mapOf("threadId" to "string", "messageFormat" to "string"),
            "get_message" to mapOf("messageId" to "string", "messageFormat" to "string")
        )
        private val modes = mapOf("search_threads" to "THREAD_VIEW_IDS_ONLY", "get_thread" to "MINIMAL",
            "get_message" to "PLAIN_TEXT", "list_drafts" to "DRAFT_VIEW_FULL")
        private val choices = setOf("ALLOW_ONCE", "DENY_ONCE", "ALLOW_AUDIENCE_ALWAYS",
            "ALLOW_TOOL_ALWAYS", "ALLOW_RESOURCE_ALWAYS", "ALLOW_OWNER_ALWAYS")
        private val hidden = Regex("""[\p{Cf}\p{Zl}\p{Zp}\p{Cc}&&[^\r\n\t]]""")
        val http: Call.Factory by lazy {
            OkHttpClient.Builder().followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false)
                .callTimeout(8, TimeUnit.SECONDS).build()
        }
    }

    private val active = AtomicReference<Call?>()
    @Volatile private var stopped = false
    private var nextId = 0
    private var checked = false
    private var draftsChecked = false
    var summary = false
        private set

    fun cancel() {
        stopped = true
        active.getAndSet(null)?.cancel()
    }

    fun checkAccess() {
        if (stopped || !lease.valid()) throw Mail48Failure("Odczyt Gmaila zatrzymany. Sprawdź dostęp.")
    }

    fun search(query: String, page: String?, size: Int): WorkspaceFields100 {
        val phrase = mail48Query(query) ?: invalid()
        if (size !in 1..20) invalid()
        if (!checked) discover()
        val view = if (summary) "THREAD_VIEW_SUMMARY" else modes.getValue("search_threads")
        val args = mutableMapOf<String, Any>("query" to phrase, "pageSize" to if (summary) size else minOf(size,5), "view" to view)
        if (page != null) args["pageToken"] = page
        return call("search_threads", args)
    }

    fun thread(id: String) = call("get_thread", mapOf("threadId" to id, "messageFormat" to modes.getValue("get_thread")))
    fun message(id: String) = call("get_message", mapOf("messageId" to id, "messageFormat" to modes.getValue("get_message")))

    fun drafts(page:String?):WorkspaceFields100 {
        val args=mutableMapOf<String,Any>("query" to "subject:AccessOS","pageSize" to 5,"view" to modes.getValue("list_drafts"))
        if(page!=null)args["pageToken"]=page
        return call("list_drafts",args)
    }

    private fun discover(drafts:Boolean=false) {
        val required=if(drafts)mapOf("list_drafts" to inputs.getValue("search_threads")) else inputs
        val available = mutableSetOf<String>()
        val cursors = mutableSetOf<String>()
        var params: Map<String, Any> = emptyMap()
        while (true) {
            val result = rpc("tools/list", params)
            if (result["resultType"] != "complete") invalid()
            for (entry in result.list100("tools")) {
                val tool = entry as? WorkspaceFields100 ?: invalid()
                val name = tool.string100("name")
                val expected = required[name] ?: continue
                if (!available.add(name)) invalid()
                val schema = tool.obj("inputSchema")
                if (schema["type"] != "object") invalid()
                val properties = schema.obj("properties")
                for ((key, type) in expected) {
                    val field = properties.obj(key)
                    if (field["type"] != type || "x-mcp-header" in field) invalid()
                    if (key == "messageFormat" || key == "view") {
                        val modesOffered = field.list100("enum")
                        if (name == "search_threads" && "THREAD_VIEW_SUMMARY" in modesOffered) summary = true
                        else if (modes.getValue(name) !in modesOffered) invalid()
                    }
                }
                if ("required" in schema && schema.list100("required").any { it !in expected || it == "pageToken" }) invalid()
                if ("annotations" in tool && tool.obj("annotations")["readOnlyHint"] == false) invalid()
            }
            if ("nextCursor" !in result) break
            val cursor = result.string100("nextCursor")
            if (cursor.length !in 1..4096 || !cursors.add(cursor) || cursors.size > 3) invalid()
            params = mapOf("cursor" to cursor)
        }
        if (available != required.keys) throw Mail48Failure("Pełny odczyt Gmaila jest niedostępny. Sprawdź konfigurację Google.")
        if(drafts)draftsChecked=true else checked=true
    }

    private fun call(name: String, args: Map<String, Any>): WorkspaceFields100 {
        if(name=="list_drafts"){
            if(!draftsChecked)discover(drafts=true)
        } else if (!checked) discover()
        val original = mapOf("name" to name, "arguments" to args)
        var result = rpc("tools/call", original)
        if (result["resultType"] == "input_required") {
            val state = result.string100("requestState")
            if (state.length !in 1..8192 || state.isBlank() || state.any { it < ' ' } ||
                "content" in result || "structuredContent" in result) invalid()
            val prompt = approval(name, result.obj("inputRequests"))
            checkAccess()
            val index = approve(prompt) ?: denied()
            checkAccess()
            val choice = prompt.options.getOrNull(index)?.takeIf { it.allowed } ?: denied()
            val decision = mapOf("action" to "accept", "content" to mapOf("approval_choice" to choice.code))
            result = rpc("tools/call", original + mapOf(
                "requestState" to state, "inputResponses" to mapOf("approval_choice" to decision)),
                deniedByUser = choice.code == "DENY_ONCE")
        }
        if (result["resultType"] != "complete" || "inputRequests" in result || "requestState" in result) invalid()
        if ("structuredContent" in result) return result.obj("structuredContent")
        val item = result.list100("content").singleOrNull() as? WorkspaceFields100 ?: invalid()
        if (item["type"] != "text") invalid()
        return WireObject100(item.string100("text")).read()
    }

    private fun approval(name: String, requests: WorkspaceFields100): WorkspaceApproval100 {
        val key = "approval_choice"
        if (requests.keys != setOf(key)) invalid()
        val request = requests.obj(key)
        val params = request.obj("params")
        val schema = params.obj("requestedSchema")
        val props = schema.obj("properties")
        val field = props.obj(key)
        if (request["method"] != "elicitation/create" || params["mode"] != "form" ||
            schema["type"] != "object" || schema["required"] != listOf(key) || props.keys != setOf(key) ||
            field["type"] != "string") invalid()
        fun display(value: Any?, max: Int): String {
            val s = value as? String ?: invalid()
            if (s.isBlank() || s.length > max || hidden.containsMatchIn(s)) invalid()
            return s
        }
        val codes = field.list100("enum")
        val labels = field.list100("enumNames")
        if (codes.size != labels.size || codes.size !in 2..choices.size ||
            codes.toSet().size != codes.size || labels.toSet().size != labels.size ||
            "DENY_ONCE" !in codes || "ALLOW_ONCE" !in codes) invalid()
        val options = codes.mapIndexed { i, code ->
            if (code !is String || code !in choices) invalid()
            WorkspaceChoice100(code, display(labels[i], 256))
        }
        return WorkspaceApproval100(name, display(params["message"], 8192), display(field["title"], 1024),
            Collections.unmodifiableList(options))
    }

    private fun rpc(method: String, params: Map<String, Any>, deniedByUser: Boolean = false): WorkspaceFields100 {
        checkAccess()
        val id = ++nextId
        val data = encode100(mapOf("jsonrpc" to "2.0", "id" to id, "method" to method, "params" to (params + ("_meta" to meta))))
        val body = object : RequestBody() {
            override fun contentType() = "application/json".toMediaType()
            override fun isOneShot() = true
            override fun writeTo(sink: BufferedSink) { sink.writeUtf8(data) }
        }
        val call = lease.withToken { token ->
            val request = Request.Builder().url(URL)
                .header("Authorization", "Bearer $token").header("Cache-Control", "no-store")
                .header("Accept", "application/json, text/event-stream")
                .header("Accept-Language", "pl-PL, pl;q=0.9")
                .header("MCP-Protocol-Version", VERSION).header("Mcp-Method", method)
            if (method == "tools/call") request.header("Mcp-Name", params.string100("name"))
            client.newCall(request.post(body).build())
        }
        if (!active.compareAndSet(null, call)) invalid()
        try {
            checkAccess()
            return call.execute().use { response ->
                checkAccess()
                if (response.request.url.toString() != URL || response.priorResponse != null) invalid()
                if (response.code != 200) reject(response)
                // Google normally returns a tool error for DENY_ONCE. Even an unexpected success cannot reverse it.
                if (deniedByUser) denied()
                if (response.header("MCP-Protocol-Version")?.let { it != VERSION } == true) invalid()
                val raw = read(response, LIMIT)
                val envelope = when (response.header("Content-Type")?.substringBefore(';')?.trim()?.lowercase()) {
                    "application/json" -> WireObject100(raw).read()
                    "text/event-stream" -> event(raw)
                    else -> invalid()
                }
                checkAccess()
                if (envelope["jsonrpc"] != "2.0" || envelope["id"] != id.toLong() || "method" in envelope) invalid()
                if ("error" in envelope) throw Mail48Failure("Google odrzucił żądanie protokołu. Sprawdź dostęp do Gmaila.")
                val result = envelope.obj("result")
                if ("isError" in result && result["isError"] != false)
                    throw Mail48Failure("Gmail nie wykonał odczytu. Sprawdź zasady dostępu.")
                result
            }
        } finally {
            active.compareAndSet(call, null)
        }
    }

    private fun read(response: Response, limit: Long): String {
        val source = response.body?.source() ?: invalid()
        if (source.request(limit + 1)) throw Mail48Failure("Odpowiedź Gmaila jest za duża. Zawęź wyszukiwanie.")
        return Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(source.readByteArray())).toString()
    }

    // Only the response to this request. Never open a subscription or follow a URI in the stream.
    private fun event(raw: String): WorkspaceFields100 {
        var complete: WorkspaceFields100? = null
        val data = StringBuilder()
        for (line in raw.lineSequence()) when {
            line.startsWith("data:") -> data.appendLine(line.drop(5))
            line.isEmpty() && data.isNotEmpty() -> {
                val value = WireObject100(data.toString()).read()
                data.clear()
                if ("id" in value) {
                    if (complete != null) invalid()
                    complete = value
                } else if (value["method"] !in listOf("notifications/progress", "notifications/message")) invalid()
            }
        }
        if (data.isNotEmpty()) invalid()
        return complete ?: invalid()
    }

    private fun reject(response: Response): Nothing {
        when (val code = response.code) {
            401 -> {
                lease.revoke()
                onRefused(code)
                throw Mail48Failure("Google zakończył dostęp do Gmaila. Połącz ponownie.")
            }
            403 -> {
                val reason = runCatching {
                    val error = WireObject100(read(response, 16_384)).read().obj("error")
                    (error["errors"] as? List<*>)?.mapNotNull { (it as? WorkspaceFields100)?.get("reason") }.orEmpty() +
                        listOf(error["status"])
                }.getOrDefault(emptyList())
                if (reason.any { it in setOf("rateLimitExceeded","userRateLimitExceeded","dailyLimitExceeded","RESOURCE_EXHAUSTED") })
                    throw Mail48Failure("Osiągnięto limit Gmaila. Spróbuj później.")
                onRefused(code)
                throw Mail48Failure(if ("domainPolicy" in reason) "Administrator ograniczył dostęp do Gmaila."
                    else "Google odmówił dostępu. Sprawdź uprawnienia do Gmaila.")
            }
            400 -> throw Mail48Failure("Google odrzucił wersję lub parametry żądania Gmaila.")
            404 -> throw Mail48Failure("Nie odnaleziono zasobu Gmaila. Sprawdź dostęp i wyszukaj ponownie.")
            429 -> throw Mail48Failure("Osiągnięto limit Gmaila. Spróbuj później.")
            in 500..599 -> throw Mail48Failure("Błąd serwera Google. Spróbuj później.")
            else -> invalid()
        }
    }
}

// Android JSONObject overwrites repeated keys. A second requestState, id or option must fail closed.
// Responses are bounded before decoding and must contain exactly one UTF-8 JSON object.
internal class WireObject100(private val text: String) {
    private var pos = 0
    private var remaining = 40_000

    fun read(): Map<*, *> = (value(0) as Map<*, *>).also { space(); require(pos == text.length) }

    private fun space() {
        while (pos < text.length && text[pos] in " \r\n\t") pos++
    }

    private fun consume(c: Char): Boolean {
        space()
        if (text.getOrNull(pos) != c) return false
        pos++
        return true
    }

    private fun value(depth: Int): Any? {
        require(depth <= 32 && --remaining >= 0)
        space()
        return when (text[pos]) {
            '{' -> {
                pos++
                val fields = mutableMapOf<String, Any?>()
                if (!consume('}')) {
                    do {
                        space()
                        val key = string()
                        require(key !in fields && consume(':'))
                        fields[key] = value(depth + 1)
                    } while (consume(','))
                    require(consume('}'))
                }
                fields
            }
            '[' -> {
                pos++
                val values = mutableListOf<Any?>()
                if (!consume(']')) {
                    do { values += value(depth + 1) } while (consume(','))
                    require(consume(']'))
                }
                values
            }
            '"' -> string()
            else -> {
                val start = pos
                while (pos < text.length && text[pos] !in ",]} \t\n\r") pos++
                require(pos - start in 1..64)
                when (val token = text.substring(start, pos)) {
                    "null" -> null
                    "true" -> true
                    "false" -> false
                    else -> {
                        require(number.matches(token))
                        token.toLongOrNull() ?: token.toDouble().also { require(it.isFinite()) }
                    }
                }
            }
        }
    }

    private fun string(): String {
        require(text[pos++] == '"')
        val s = StringBuilder()
        while (true) {
            val c = text[pos++]
            if (c == '"') return s.toString().also { require(!unpaired.containsMatchIn(it)) }
            require(c >= ' ')
            s.append(if (c != '\\') c else when (val escape = text[pos++]) {
                '\\', '"', '/' -> escape
                'b' -> '\b'
                'f' -> '\u000c'
                'n' -> '\n'
                'r' -> '\r'
                't' -> '\t'
                'u' -> {
                    val hex = text.substring(pos, pos + 4)
                    require(hex.all { it in "0123456789abcdefABCDEF" })
                    pos += 4
                    hex.toInt(16).toChar()
                }
                else -> throw Mail48Failure.invalidResponse()
            })
        }
    }

    private companion object {
        val number = Regex("""-?(0|[1-9]\d*)(\.\d+)?([Ee][+-]?\d+)?""")
        val unpaired = Regex("""\p{Cs}""")
    }
}

// Only closed, locally constructed request shapes, no serialization of arbitrary objects.
internal fun encode100(value: Any?): String = when (value) {
    is Map<*, *> -> value.entries.joinToString(",", "{", "}") { encode100(it.key) + ":" + encode100(it.value) }
    is Int -> value.toString()
    is String -> {
        require(value.none { it < ' ' })
        "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
    }
    else -> throw Mail48Failure.invalidResponse()
}
