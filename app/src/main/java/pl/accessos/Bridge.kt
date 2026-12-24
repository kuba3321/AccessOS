package pl.accessos

import android.content.Context
import android.content.pm.ApplicationInfo
import android.net.LocalSocket
import android.net.LocalSocketAddress
import android.os.Handler
import android.os.Looper
import android.util.JsonReader
import android.util.JsonToken
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.io.StringReader
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.concurrent.thread

// Only debug builds paired through run-as. No endpoint, token or mode from a launch intent.
internal class Bridge private constructor(
    private val pairing: Pairing,
    private val tools: PhoneTools
) : Dialogue {
    override val source = pairing.source
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var active: LocalSocket? = null

    companion object {
        fun paired(context: Context): Dialogue? {
            if (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE == 0 ||
                context.checkSelfPermission(android.Manifest.permission.INTERNET) == android.content.pm.PackageManager.PERMISSION_GRANTED)
                return null
            val file = File(context.filesDir, "accessos.pair")
            if (!file.isFile) return null
            val pairing = runCatching {
                if (file.length() <= 100) Pairing.parse(file.readLines()) else null
            }.getOrNull() ?: return null
            return if (pairing.source.realtime) LiveBridge(context, pairing) else Bridge(pairing, PhoneTools(context))
        }
    }

    override fun cancel() {
        val socket = active ?: return
        active = null
        // Wake a blocked read, even if the peer is still generating.
        runCatching { socket.shutdownOutput() }
        runCatching { socket.shutdownInput() }
        runCatching { socket.close() }
    }

    override fun ask(text: String, history: List<Exchange>, progress: (String) -> Unit, finish: (AiResult) -> Unit) {
        cancel()
        val socket = LocalSocket()
        active = socket
        thread(name = "AccessOS-bridge") {
            val result = try {
                socket.use {
                    check(active === socket)
                    socket.connect(LocalSocketAddress("pl.accessos.bridge", LocalSocketAddress.Namespace.ABSTRACT))
                    socket.soTimeout = 65_000
                    exchange(socket.inputStream.buffered(), socket.outputStream, pairing, text, history, {
                        check(active === socket)
                        tools.read(it).also { check(active === socket) }
                    }, { status ->
                        main.post { if (active === socket) progress(status) }
                    }, { active === socket })
                }
            } catch (_: Exception) {
                AiResult.Failure("connection")
            }
            main.post {
                if (active === socket) {
                    active = null
                    finish(result)
                }
            }
        }
    }
}

private fun ByteArray.hex(): String = joinToString("") { "%02x".format(it) }

// Server frames are flat. Reject duplicates, coercion, nested data and unterminated UTF-8.
internal fun frame(input: InputStream): Map<String, Any> {
    val bytes = ByteArrayOutputStream()
    while (true) {
        val byte = input.read()
        if (byte == 10) break
        require(byte >= 0 && bytes.size() < 65_536)
        bytes.write(byte)
    }
    val raw = Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes.toByteArray())).toString()
    val fields = mutableMapOf<String, Any>()
    JsonReader(StringReader(raw)).use { json ->
        json.beginObject()
        while (json.hasNext()) {
            val key = json.nextName()
            require(key !in fields && fields.size < 6)
            fields[key] = when (json.peek()) {
                JsonToken.STRING -> json.nextString()
                JsonToken.NUMBER -> json.nextString().toLong().also { require(it >= 0) }
                else -> error("Invalid field")
            }
        }
        json.endObject()
        require(json.peek() == JsonToken.END_DOCUMENT)
    }
    return fields
}

internal fun verifyBridge(input: InputStream, token: String, send: (JSONObject) -> Unit) {
    val nonce = ByteArray(32).apply { SecureRandom().nextBytes(this) }.hex()
    send(JSONObject().put("type", "hello").put("nonce", nonce))
    val ready = frame(input)
    val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(token.toByteArray(), "HmacSHA256")) }
    val proof = mac.doFinal(nonce.toByteArray()).hex()
    require(ready.size == 2 && ready["type"] == "ready" &&
        MessageDigest.isEqual(proof.toByteArray(), (ready.getValue("proof") as String).toByteArray()))
}

internal fun exchange(
    input: InputStream, output: OutputStream, pairing: Pairing, question: String,
    history: List<Exchange>, read: (String) -> JSONObject, progress: (String) -> Unit,
    isActive: () -> Boolean = { true }
): AiResult {
    val token = pairing.token
    require(!pairing.source.realtime && validLine(question, 600) && history.size <= 4)
    val context = JSONArray()
    for (pair in history) {
        require(validLine(pair.q, 600) && validLine(pair.a, 1200))
        context.put(JSONObject().put("q", pair.q).put("a", pair.a))
    }
    fun send(message: JSONObject) {
        val bytes = (message.toString() + "\n").toByteArray()
        check(isActive())
        output.write(bytes)
        output.flush()
    }

    verifyBridge(input, token, ::send)
    send(JSONObject().put("type", "ask").put("mode", pairing.source.wire).put("token", token)
        .put("text", question).put("history", context))
    val used = linkedSetOf<String>()
    var previewSize = 0
    while (true) {
        val message = frame(input)
        when (message["type"]) {
            "tool" -> {
                val name = message.getValue("name") as String
                require(message.size == 3 && message["id"] == used.size + 1L &&
                    name in toolLabels && used.add(name))
                progress(name)
                check(isActive())
                val value = read(name)
                send(JSONObject().put("type", "result").put("id", used.size).put("value", value))
            }
            "delta" -> {
                val delta = message.getValue("text") as String
                require(message.size == 2 && delta.isNotEmpty())
                if (previewSize == 0) progress("generating")
                previewSize += delta.length
                require(previewSize <= 1200)
            }
            "done" -> {
                val answer = message.getValue("text") as String
                require(message.size == 6 && validLine(answer, 1200))
                val stats = AiStats(message.getValue("inputTokens") as Long, message.getValue("outputTokens") as Long,
                    message.getValue("microUsd") as Long, message.getValue("ttftMs") as Long, used.toList())
                require(isActive() && (pairing.source.isCloud || stats.microUsd == 0L))
                return AiResult.Success(answer.trim(), stats)
            }
            "error" -> {
                val code = message.getValue("code") as String
                require(message.size == 2 && code in listOf("auth", "busy", "limit", "invalid", "timeout", "provider", "evidence"))
                return AiResult.Failure(code)
            }
            else -> error("Invalid frame")
        }
    }
}
