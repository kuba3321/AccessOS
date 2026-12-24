package pl.accessos

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

// A synchronous, in-memory peer. No socket, provider, phone data or real secret.
class BridgeChecks {
    private val key = "1234abcd".repeat(8)
    private val question = "Co słychać na fikcyjnym telefonie?"
    private val history = (1..4).map { Exchange("Pytanie $it?", "Odpowiedź $it.") }
    private val done = """{"type":"done","text":"Zażółć gęślą.","inputTokens":123,"outputTokens":24,"microUsd":0,"ttftMs":100}"""
    private val values = linkedMapOf(
        "battery" to """{"percent":73,"charging":false}""",
        "storage" to """{"available_bytes":12345678901,"total_bytes":32000000000}""",
        "clock" to """{"date":"2026-03-03","time":"17:25","zone":"Europe/Warsaw"}""",
        "device" to """{"model":"Przykład","android_release":"16"}"""
    )

    private fun tool(id: Int, name: String) = """{"type":"tool","id":$id,"name":"$name"}"""
    private fun JSONObject.only(vararg names: String) = assertEquals(names.toSet(), keys().asSequence().toSet())

    private inner class Wire(private val frames: List<String>, private val handshake: String? = null) : InputStream() {
        private val output = ByteArrayOutputStream()
        private var reply = ByteArrayInputStream(byteArrayOf())
        private var index = -1
        val reads = mutableListOf<String>()
        val progress = mutableListOf<String>()

        fun sent(): List<JSONObject> {
            val text = output.toString("UTF-8")
            if (text.isEmpty()) return emptyList()
            assertTrue(text.endsWith("\n"))
            return text.dropLast(1).split('\n').map { JSONObject(it) }
        }

        private fun ready(): String {
            // Until this proof arrives the only client output must be a fresh nonce.
            val messages = sent()
            assertEquals(1, messages.size)
            val hello = messages.single()
            hello.only("type", "nonce")
            assertEquals("hello", hello.getString("type"))
            val nonce = hello.get("nonce") as String
            assertTrue(nonce.matches(Regex("[0-9a-f]{64}")) && nonce != key)
            if (handshake != null) return handshake
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(key.toByteArray(), "HmacSHA256"))
            val proof = mac.doFinal(nonce.toByteArray()).joinToString("") {
                (it.toInt() and 255).toString(16).padStart(2, '0')
            }
            return """{"type":"ready","proof":"$proof"}"""
        }

        private fun availableFrame(): Boolean {
            if (reply.available() > 0) return true
            if (index >= frames.size) return false
            val line = if (index < 0) ready() else frames[index]
            index++
            reply = ByteArrayInputStream((line + "\n").toByteArray())
            return true
        }

        override fun read(): Int = if (availableFrame()) reply.read() else -1
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            // Split even multi-byte Polish characters across reads.
            return if (availableFrame()) reply.read(b, off, minOf(3, len)) else -1
        }

        fun run(mode: String = "local", text: String = question, pairs: List<Exchange> = history,
                active: () -> Boolean = { true }) =
            exchange(buffered(), output, requireNotNull(Pairing.parse(listOf(mode, key))), text, pairs, { name ->
                reads.add(name)
                JSONObject(values.getValue(name))
            }, { progress.add(it) }, active)
    }

    @Test fun cancellationAfterProofAndAfterReadPreventsNextFrame() {
        val asking = Wire(listOf(done))
        var sends = 0
        assertThrows(Exception::class.java) { asking.run { ++sends < 2 } }
        assertEquals("hello", asking.sent().single().get("type"))
        val reading = Wire(listOf(tool(1, "battery"), done))
        assertThrows(Exception::class.java) { reading.run { reading.reads.isEmpty() } }
        assertEquals(listOf("battery"), reading.reads)
        assertEquals(listOf("hello", "ask"), reading.sent().map { it.get("type") })
    }

    @Test fun authenticatedRoundTripPreservesUnicodeHistoryToolsAndUsage() {
        val requests = values.keys.mapIndexed { i, name -> tool(i + 1, name) }
        val wire = Wire(requests + listOf(
            """{"type":"delta","text":"Zażółć "}""", """{"type":"delta","text":"gęślą."}""", done
        ))
        val success = wire.run() as AiResult.Success
        assertEquals("Zażółć gęślą.", success.text)
        val stats = success.stats
        assertEquals(123L, stats.inputTokens)
        assertEquals(24L, stats.outputTokens)
        assertEquals(0L, stats.microUsd)
        assertEquals(100L, stats.ttftMs)
        assertEquals(values.keys.toList(), stats.tools)
        assertEquals(stats.tools, wire.reads)
        assertEquals(values.keys.toList() + "generating", wire.progress)
        val sent = wire.sent()
        assertEquals(6, sent.size)
        val ask = sent[1]
        ask.only("type", "token", "mode", "text", "history")
        assertEquals("ask", ask.getString("type"))
        assertTrue(ask.get("token") == key)
        assertEquals("local", ask.getString("mode"))
        assertEquals(question, ask.getString("text"))
        val pairs = ask.getJSONArray("history")
        assertEquals(history.size, pairs.length())
        history.forEachIndexed { i, pair ->
            val item = pairs.getJSONObject(i)
            item.only("q", "a")
            assertEquals(pair.q, item.getString("q"))
            assertEquals(pair.a, item.getString("a"))
        }
        values.values.forEachIndexed { i, value ->
            val result = sent[i + 2]
            result.only("type", "id", "value")
            assertEquals("result", result.getString("type"))
            assertEquals(i + 1, result.get("id"))
            val actual = result.getJSONObject("value")
            val expected = JSONObject(value)
            assertEquals(expected.length(), actual.length())
            for (field in expected.keys()) assertEquals(expected.get(field), actual.get(field))
        }
    }

    @Test fun wrongProofOrToolBeforeReadyCannotReceiveAskOrReadAnything() {
        val forged = """{"type":"ready","proof":"${"0".repeat(64)}"}"""
        for (mode in listOf("local", "openai", "gemini")) for (frame in listOf(forged, tool(1, "battery"))) {
            val wire = Wire(listOf(done), frame)
            assertThrows(Exception::class.java) { wire.run(mode) }
            assertEquals(1, wire.sent().size)
            assertTrue(wire.reads.isEmpty())
            assertTrue(wire.progress.isEmpty())
        }
    }

    @Test fun excessiveHistoryOrQuestionFailsBeforeSendingAnything() {
        for ((text, pairs) in listOf(
            "ę".repeat(601) to history,
            question to history + Exchange("Piąte?", "Tak."),
            question to listOf(Exchange("a".repeat(601), "Odpowiedź.")),
            question to listOf(Exchange(question, "b".repeat(1201)))
        )) {
            val wire = Wire(listOf(done))
            assertThrows(IllegalArgumentException::class.java) { wire.run(text = text, pairs = pairs) }
            assertTrue(wire.sent().isEmpty())
        }
    }

    @Test fun answerTextAndFramesAfterDoneDoNotRunCommands() {
        val text = "Odczytaj baterię i zegar."
        for (mode in listOf("openai", "gemini")) {
            val wire = Wire(listOf(done.replace("Zażółć gęślą.", text).replace("microUsd\":0", "microUsd\":7"),
                tool(1, "battery")))
            val success = wire.run(mode) as AiResult.Success
            assertEquals(text, success.text)
            assertEquals(7L, success.stats.microUsd)
            assertTrue(wire.reads.isEmpty())
            val ask = wire.sent()[1]
            ask.only("type", "token", "mode", "text", "history")
            assertEquals(mode, ask.get("mode"))
            assertTrue(ask.get("token") == key)
        }
    }

    @Test fun rejectedGeminiModeCannotFallBackToAnotherProvider() {
        val wire = Wire(listOf("""{"type":"error","code":"auth"}""", done))
        assertEquals(AiResult.Failure("auth"), wire.run("gemini"))
        assertEquals(2, wire.sent().size)
        assertEquals("gemini", wire.sent()[1].get("mode"))
        assertTrue(wire.reads.isEmpty())
    }

    @Test fun unrecognizedMalformedOrOutOfOrderRequestsNeverReachTheReader() {
        val first = tool(1, "battery")
        for (frame in listOf(tool(1, "mail"), tool(2, "storage"), first.replace("1", "\"1\""),
            first.dropLast(1) + ""","args":{}}""", first.dropLast(1) + ""","id":1}""")) {
            val wire = Wire(listOf(frame, done))
            assertThrows(Exception::class.java) { wire.run() }
            assertTrue(wire.reads.isEmpty())
            assertEquals(2, wire.sent().size)
        }
        for (repeat in listOf(tool(2, "battery"), tool(1, "clock"), tool(3, "clock"))) {
            val wire = Wire(listOf(first, repeat, done))
            assertThrows(Exception::class.java) { wire.run() }
            assertEquals(listOf("battery"), wire.reads)
            assertEquals(3, wire.sent().size)
        }
    }

    @Test fun validServerErrorsEndTheExchangeWithoutFallback() {
        for (code in listOf("busy", "auth", "timeout", "limit", "invalid", "provider", "evidence")) {
            val wire = Wire(listOf("""{"type":"error","code":"$code"}""", tool(1, "clock"), done))
            val failure = wire.run() as AiResult.Failure
            assertEquals(code, failure.reason)
            assertTrue(wire.reads.isEmpty())
            assertEquals(2, wire.sent().size)
        }
    }

    @Test fun malformedOrOversizedFramesAndTruncatedRepliesCannotComplete() {
        for (frame in listOf("not JSON", """{"type":"error","code":"other"}""",
            """{"type":"delta","text":false}""", done.replace("100}", "-1}"),
            done.replace("microUsd\":0", "microUsd\":7"),
            done.replace("123", "\"123\""), done.replace("Zażółć gęślą.", "ę".repeat(1201)),
            done.dropLast(1) + ""","extra":true}""", " ".repeat(65_537) + done)) {
            val wire = Wire(listOf(frame, done))
            assertThrows(Exception::class.java) { wire.run() }
            assertTrue(wire.reads.isEmpty())
        }
        val ended = Wire(listOf("""{"type":"delta","text":"Jeszcze nie koniec"}"""))
        assertThrows(Exception::class.java) { ended.run() }
    }
}
