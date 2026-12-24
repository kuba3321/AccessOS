package pl.accessos

import android.content.Context
import android.content.pm.ApplicationInfo
import android.net.LocalSocket
import android.net.LocalSocketAddress
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.concurrent.thread

/** One authenticated local connection per decision. Never forwards Android handles, images or apps. */
internal class LivePlanner(private val key: String, private val goal: String) {
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var active: LocalSocket? = null
    private val history = JSONArray()

    companion object {
        fun pairing(context: Context): String? {
            if (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE == 0 ||
                context.checkSelfPermission(android.Manifest.permission.INTERNET) == android.content.pm.PackageManager.PERMISSION_GRANTED)
                return null
            return runCatching {
                val file = File(context.filesDir, "assistant.pair")
                if (file.length() !in 64..68) null else file.readText().trim().takeIf {
                    it.matches(Regex("[a-f0-9]{64}"))
                }
            }.getOrNull()
        }
    }

    fun stop() {
        val socket = active ?: return
        active = null
        runCatching { socket.shutdownInput() }
        runCatching { socket.shutdownOutput() }
        runCatching { socket.close() }
    }

    var scope: String? = null
        private set

    fun route(result: (String?) -> Unit) = request("route", NavFrame(emptyList(),false,false)) {
        result(it?.takeIf { step -> step.op == "route" }?.id)
    }

    fun decide(view: NavFrame, result: (NavStep?) -> Unit) = request("step",view,result)

    private fun request(type: String, view: NavFrame, result: (NavStep?) -> Unit) {
        val socket = LocalSocket()
        active = socket
        thread(name = "AccessOS-local-navigation") {
            val response = try {
                socket.use {
                    check(active === socket)
                    socket.connect(LocalSocketAddress("pl.accessos.nav", LocalSocketAddress.Namespace.ABSTRACT))
                    socket.soTimeout = 26_000
                    val input = socket.inputStream.buffered()
                    fun send(obj: JSONObject) {
                        check(active === socket)
                        socket.outputStream.write((obj.toString() + "\n").toByteArray())
                    }
                    verifyBridge(input, key, ::send)
                    val nodes = JSONArray()
                    for (n in view.nodes) nodes.put(JSONObject().put("id", n.id)
                        .put("text", n.text).put("clickable", n.clickable))
                    send(JSONObject().put("type", type).put("scope", scope).put("token", key).put("goal", goal)
                        .put("history", history).put("frame", JSONObject().put("nodes", nodes)
                            .put("opened", view.opened).put("scroll", view.scroll)))
                    val reply = frame(input)
                    check(reply["type"] == "step")
                    val field = reply["scope"] as? String
                    check(reply.size == (if (field == null) 3 else 4))
                    NavStep(reply.getValue("op") as String, reply.getValue("id") as String) to field
                }
            } catch (_: Exception) { null }
            main.post {
                if (active !== socket) return@post
                active = null
                val decision = response?.first
                if (scope != null && scope != response?.second) return@post result(null)
                scope = response?.second
                if (decision != null && type == "step") {
                    val label = view.nodes.find { it.id == decision.id }?.text.orEmpty().take(100)
                    history.put(decision.op + " " + label)
                }
                result(decision)
            }
        }
    }
}
