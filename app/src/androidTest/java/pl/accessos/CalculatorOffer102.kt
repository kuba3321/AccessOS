package pl.accessos

import android.graphics.Rect
import java.io.ByteArrayInputStream
import java.io.FilterOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.io.SequenceInputStream
import java.net.HttpURLConnection
import org.json.JSONObject

/** Match terminal citations to Android's real calculator display and toolbar control. */
internal class CalculatorOffer102(private val alias: String) {
    @Volatile private var candidate: Citation? = null
    var displayValue: String? = null
        private set
    var citedConverter = false
        private set
    private data class Citation(val completedBefore: Int, val display: String?)

    fun checkpoint(completed: Int) {
        val citation = candidate ?: return
        candidate = null
        if (completed == citation.completedBefore + 1) {
            if (citation.display != null) displayValue = citation.display else citedConverter = true
        }
    }

    data class Source(val label: String, val bounds: Rect) {
        fun matches(node: JSONObject): Boolean {
            val box = node.getJSONArray("box")
            return node.getString("text") == label && listOf(bounds.left, bounds.top, bounds.right, bounds.bottom)
                .withIndex().all { (index, edge) -> box.getInt(index) == edge }
        }
    }

    fun observe(connection: HttpURLConnection, sources: List<Source>, completed: Int): HttpURLConnection =
        object : HttpURLConnection(connection.url) {
            private var display: String? = null
            private var displayLabel: String? = null
            private var converter: String? = null

            override fun connect() = connection.connect()
            override fun disconnect() = connection.disconnect()
            override fun usingProxy() = connection.usingProxy()
            override fun setConnectTimeout(timeout: Int) { connection.connectTimeout = timeout }
            override fun setReadTimeout(timeout: Int) { connection.readTimeout = timeout }
            override fun setInstanceFollowRedirects(follow: Boolean) { connection.instanceFollowRedirects = follow }
            override fun setUseCaches(useCaches: Boolean) { connection.useCaches = useCaches }
            override fun setRequestProperty(key: String, value: String) = connection.setRequestProperty(key, value)
            override fun setRequestMethod(method: String) { connection.requestMethod = method }
            override fun setDoOutput(output: Boolean) { connection.doOutput = output }
            override fun setFixedLengthStreamingMode(length: Int) = connection.setFixedLengthStreamingMode(length)
            override fun getResponseCode() = connection.responseCode
            override fun getHeaderField(name: String) = connection.getHeaderField(name)
            override fun getContentType() = connection.contentType

            override fun getOutputStream(): OutputStream = object : FilterOutputStream(connection.outputStream) {
                override fun write(bytes: ByteArray, offset: Int, length: Int) {
                    if (offset == 0 && length == bytes.size) runCatching {
                        val screen = JSONObject(String(bytes, Charsets.UTF_8)).getJSONObject("screen")
                        if (screen.getString("app") == alias && screen.getString("image").isEmpty()) {
                            val nodes = screen.getJSONArray("nodes")
                            val offered = (0 until nodes.length()).map(nodes::getJSONObject)
                            fun id(label: String) = sources.singleOrNull { it.label == label }?.let { source ->
                                offered.singleOrNull { source.matches(it) }?.getString("id")
                            }
                            displayLabel = sources.singleOrNull { it.label in AdvancedNavigation102Check.calculatorValues }?.label
                            display = displayLabel?.let(::id)
                            converter = id(AdvancedNavigation102Check.calculatorTool)
                        }
                    }
                    out.write(bytes, offset, length)
                }
            }

            override fun getInputStream(): InputStream {
                val response = connection.inputStream
                if (display == null && converter == null) return response
                val bytes = response.readNBytes(32_769)
                if (bytes.size < 32_769) runCatching {
                    MilaWire.stream(ByteArrayInputStream(bytes)) { frame ->
                        if (frame.type == "step") {
                            val step = JSONObject(frame.value)
                            if (step.getString("op") == "done") {
                                val id = step.getString("id")
                                if (id == display || id == converter)
                                    candidate = Citation(completed, displayLabel.takeIf { id == display })
                            }
                        }
                    }
                }
                return SequenceInputStream(ByteArrayInputStream(bytes), response)
            }
        }
}
