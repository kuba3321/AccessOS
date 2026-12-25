package pl.accessos

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.JsonReader
import android.util.JsonToken
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.CodingErrorAction
import java.security.KeyStore
import java.util.concurrent.atomic.AtomicBoolean
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.net.ssl.HttpsURLConnection
import kotlin.concurrent.thread

// No provider credentials on the device. Never stringify credentials in a data-class dump.
internal class MilaProfile(val origin: String, val bearer: String, val externalVoice: Boolean, val scribe: Boolean = false,
    val processor: Recipient70 = Recipient70.standard, val selectiveContext:Boolean = true) {
    init {
        require(MilaEndpoint.valid(origin))
        require(bearer.matches(Regex("[A-Za-z0-9_-]{42}[AEIMQUYcgkosw048]")))
    }
}

internal object MilaVault {
    private const val ALIAS = "pl.accessos.mila42"
    private fun prefs(c: Context) = c.getSharedPreferences("mila42",Context.MODE_PRIVATE)
    fun configured(c: Context) = prefs(c).contains("sealed")
    // Only the non-secret consent label is mirrored for local permission keys.
    // The sealed profile is authoritative and must match before any request.
    fun recipient(c:Context)=Recipient70.parse(prefs(c).getString("recipient70",null) ?: Recipient70.standard.wire)
    fun permissions(c:Context,base:String)=c.getSharedPreferences(recipient(c).store(base),Context.MODE_PRIVATE)
    private fun store() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    @Synchronized fun save(c: Context, profile: MilaProfile) {
        val key = store().getKey(ALIAS,null) as? SecretKey ?: KeyGenerator
            .getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").run {
                init(KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setKeySize(256)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
                generateKey()
            }
        val aes = Cipher.getInstance("AES/GCM/NoPadding")
        aes.init(Cipher.ENCRYPT_MODE,key)
        val plain = JSONObject().put("url",profile.origin).put("token",profile.bearer)
            .put("stt047",profile.scribe).put("tts",profile.externalVoice).put("scope",if(profile.processor.legacy)"plans045" else "plans070")
            .put("recipient70",profile.processor.wire).put("context70",profile.selectiveContext).toString().toByteArray()
        check(aes.iv.size == 12)
        val blob = Base64.encodeToString(aes.iv + aes.doFinal(plain),Base64.NO_WRAP)
        check(prefs(c).edit().putString("sealed",blob).putString("recipient70",profile.processor.wire).commit())
    }

    @Synchronized fun read(c: Context): MilaProfile? {
        val blob = prefs(c).getString("sealed",null) ?: return null
        val encrypted = Base64.decode(blob,Base64.NO_WRAP)
        val aes = Cipher.getInstance("AES/GCM/NoPadding")
        aes.init(Cipher.DECRYPT_MODE,store().getKey(ALIAS,null),GCMParameterSpec(128,encrypted,0,12))
        val data = JSONObject(String(aes.doFinal(encrypted,12,encrypted.size-12),Charsets.UTF_8))
        val policy=recipient(c)
        require(data.optString("scope") == if(policy.legacy)"plans045" else "plans070")
        require(data.optString("recipient70",Recipient70.standard.wire)==policy.wire)
        return MilaProfile(data.getString("url"),data.getString("token"),data.getBoolean("tts"),
            data.optBoolean("stt047",false),policy,data.optBoolean("context70",false))
    }

    @Synchronized fun clear(c: Context) {
        check(prefs(c).edit().clear().commit())
        store().deleteEntry(ALIAS)
    }
}

internal object MilaWire {
    fun frame(line: String): MilaFrame {
        val fields = mutableMapOf<String,String>()
        JsonReader(StringReader(line)).use { r ->
            r.beginObject()
            while (r.hasNext()) {
                val key = r.nextName()
                require(key !in fields && fields.size < 2 && r.peek()==JsonToken.STRING)
                fields[key]=r.nextString()
            }
            r.endObject()
            require(r.peek()==JsonToken.END_DOCUMENT)
        }
        val type = requireNotNull(fields["type"])
        val key = when (type) {
            "say" -> "text"
            "read" -> "field"
            "plan", "bundle" -> "steps"
            "daily" -> "task"
            "step" -> "step"
            "navigate" -> "app"
            "control" -> null
            "voice" -> "id"
            "resume","done","end","refuse" -> null
            else -> throw IllegalArgumentException()
        }
        require(fields.size==if (key==null) 1 else 2)
        return MilaFrame(type, if (key==null) "" else requireNotNull(fields[key]))
    }

    fun stream(input: InputStream, emit: (MilaFrame)->Unit) {
        val reader = java.io.InputStreamReader(input,Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)).buffered()
        var count = 0
        var done = false
        val line = StringBuilder()
        while (true) {
            val ch = reader.read()
            if (ch<0) break
            require(!done && ++count <= 8192)
            if (ch==10) {
                val frame = frame(line.toString())
                line.clear()
                if (frame.type=="done") done = true else emit(frame)
            } else {
                require(line.length<4096)
                line.append(ch.toChar())
            }
        }
        require(done && line.isEmpty())
        emit(MilaFrame("done"))
    }
}

internal class MilaHttpFailure(val code: Int) : Exception() {
    val hint = when (code) {
        401 -> "Serwer odrzucił kod telefonu. Sprawdź połączenie Mili w ustawieniach."
        403 -> "Serwer nie pozwala teraz na rozmowę. Wybierz rozmowę bez internetu."
        412 -> "Zmieniła się usługa rozumienia pytań. Połącz Milę ponownie i sprawdź odbiorcę danych."
        429 -> "Serwer jest zajęty lub osiągnięto limit. Spróbuj później albo wybierz rozmowę bez internetu."
        else -> "Serwer nie odpowiedział prawidłowo. Spróbuj później albo wybierz rozmowę bez internetu."
    }
}

internal class MilaClient(private var profile: MilaProfile?,
    private val open: (String)->HttpURLConnection) {
    constructor(profile: MilaProfile) : this(profile, {
        URL(profile.origin + it).openConnection() as HttpsURLConnection
    }) {
        require(MilaEndpoint.provisionable)
    }
    constructor() : this(null, {
        URL(BuildConfig.MILA_ORIGIN + it).openConnection() as HttpsURLConnection
    }) { require(MilaEndpoint.provisionable) }

    private var pairingPolicy=Recipient70.standard
    fun exchange(pin: String, external: Boolean, policy:Recipient70=Recipient70.standard): MilaProfile {
        pairingPolicy=policy
        check(profile == null && pin.matches(Regex("[0-9]{8}")))
        val next = request("/v1/pair", JSONObject().put("pin", pin), "application/json") { input ->
            val reader = input.bufferedReader(Charsets.UTF_8)
            val text = StringBuilder()
            while (true) {
                val c = reader.read()
                if (c < 0) break
                require(text.length < 200)
                text.append(c.toChar())
            }
            MilaProfile(BuildConfig.MILA_ORIGIN, JSONObject(text.toString()).getString("token"), external,processor=policy)
        }
        check(!cancelled.get())
        profile = next
        return next
    }

    private val cancelled=AtomicBoolean()
    @Volatile private var active: HttpURLConnection? = null
    @Volatile var checkOnly = false
        private set

    fun stop() {
        cancelled.set(true)
        val call = active ?: return
        thread(isDaemon=true) { runCatching { call.disconnect() } }
    }

    private var stepProtocol62=false
    private var stepProtocol63=false
    private var stepProtocol70=false
    private fun <T> request(path: String, body: JSONObject?, expected: String, progress: String?=null, consume:(InputStream)->T): T {
        check(!cancelled.get())
        val policy=profile?.processor ?: pairingPolicy
        val connection = open(policy.route(path))
        active = connection
        try {
            check(!cancelled.get())
            connection.apply {
                connectTimeout = 5500
                readTimeout = if (path == "/v2/turn") 23000 else 18000
                instanceFollowRedirects = false
                useCaches = false
                if (path != "/v1/pair") setRequestProperty("Authorization","Bearer "+checkNotNull(profile).bearer)
                if (path == "/v2/turn" || path == "/v1/pair") {
                    setRequestProperty("X-Mila-Agent","70")
                    setRequestProperty("X-Mila-Recipient",policy.wire)
                    if (progress != null) setRequestProperty("X-Mila-State",progress)
                    if(path=="/v2/turn" && android.os.Build.VERSION.SDK_INT<31 &&
                        body?.optJSONObject("task")?.optJSONArray("tools")?.let { tools ->
                            (0 until tools.length()).any { tools.optString(it)=="notifications" }
                        }==true) setRequestProperty("X-Mila-Restrictions","no-call-category")
                }
                setRequestProperty("Accept",expected)
                setRequestProperty("Accept-Encoding","identity")
                if (body!=null) {
                    requestMethod="POST"
                    doOutput=true
                    setRequestProperty("Content-Type","application/json")
                    val data=body.toString().toByteArray()
                    if(path=="/v2/turn" && data.size>65536)setRequestProperty("X-Mila-Vision","1")
                    setFixedLengthStreamingMode(data.size)
                    check(!cancelled.get())
                    outputStream.use {
                        check(!cancelled.get())
                        it.write(data)
                    }
                }
            }
            check(!cancelled.get())
            val code = connection.responseCode
            stepProtocol62 = path == "/v2/turn" && connection.getHeaderField("X-Mila-Control") == "62"
            stepProtocol63 = stepProtocol62 && connection.getHeaderField("X-Mila-Features") == "control63"
            stepProtocol70 = stepProtocol63 && connection.getHeaderField("X-Mila-Agent") == "70"
            if(path=="/v1/pair"){
                val returned=connection.getHeaderField("X-Mila-Recipient")
                if(code==412 && returned!=null) throw NewRecipient70(Recipient70.parse(returned))
                if(code==200) require((returned?:Recipient70.standard.wire)==policy.wire)
            }
            if (code != 200) throw MilaHttpFailure(code)
            check(connection.contentType?.substringBefore(';')?.trim()==expected)
            if (path == "/v1/voices") checkOnly = connection.getHeaderField("X-Mila-Mode") == "check"
            return connection.inputStream.use(consume)
        } finally {
            active=null
            connection.disconnect()
        }
    }

    fun voices() = request("/v1/voices",null,"application/json") { input ->
        val bytes = ByteArray(1025)
        var at=0
        while (at<bytes.size) {
            val n=input.read(bytes,at,bytes.size-at)
            if (n<0) break
            at+=n
        }
        require(at in 1..1024)
        val voices=JSONObject(String(bytes,0,at,Charsets.UTF_8)).getJSONArray("voices")
        require(voices.length() in 1..(1 + MilaVoices.voiceIds.size))
        List(voices.length()) { voices.get(it) as String }.also { ids ->
            require("local" in ids && ids.distinct().size == ids.size)
            require(ids.all { it == "local" || it in MilaVoices.voiceIds })
        }
    }

    fun turn(text:String, history:List<MilaExchange>, voices:List<String>, emit:(MilaFrame)->Unit) =
        sendTurn("/v1/turn",text,history,voices,emit)

    fun plan(text:String, history:List<MilaExchange>, voices:List<String>, canResume:Boolean=false, daily:Boolean=false, task:Task50?=null, emit:(MilaFrame)->Unit) =
        sendTurn("/v2/turn",text,history,voices,emit,canResume,daily,task)

    private fun sendTurn(path:String, text:String, history:List<MilaExchange>, voices:List<String>, emit:(MilaFrame)->Unit, canResume:Boolean=false, daily:Boolean=false, task:Task50?=null) {
        val pairs=JSONArray()
        history.forEach { pairs.put(JSONObject().put("user",it.user).put("answer",it.answer)) }
        val json=JSONObject().put("text",text).put("history",pairs).put("voices",JSONArray(voices))
        if(task!=null)json.put("task",taskJson(task,0)) else if (daily) json.put("daily",true)
        if (canResume) json.put("canResume",true)
        request(path,json,"application/x-ndjson") { input ->
            task?.supportsDefer = stepProtocol62
            task?.supports63 = stepProtocol63
            task?.supports70 = stepProtocol70
            val pending = ArrayList<MilaFrame>()
            MilaWire.stream(input) {
                check(!cancelled.get())
                require(it.type!="bundle" || (stepProtocol70 && daily && task!=null && ReadSequence70.allowed(it.value,task.offered)))
                if (path == "/v1/turn") emit(it) else {
                    // A broken stream must not start a voice, even for an apparently valid sentence.
                    require(pending.size < 5)
                    require(it.type != "daily" || daily)
                    require(it.type!="navigate" || task?.offered?.contains("app_"+it.value.substringBefore('|'))==true)
                    require(it.type != "control" || task?.offered?.contains("android_control")==true)
                    require(it.type != "resume" || canResume)
                    pending += it
                }
            }
            if (pending.isNotEmpty()) {
                val validation = MilaSession(online = true)
                val id = validation.begin(text)
                val approved = pending.map { validation.checkedControl(id,it,voices) }
                approved.forEach { validation.event(id,it,voices) }
                approved.forEach { check(!cancelled.get()); emit(it) }
            }
        }
    }

    private fun taskJson(task:Task50,seq:Int)=JSONObject().put("id",task.id).put("seq",seq)
        .put("tools",JSONArray(if(seq==0)task.offered else listOf("android_control")))

    fun next60(body:JSONObject,progress:String?=null):String = request("/v2/turn",body,"application/x-ndjson",progress){ input->
        var proposal:String?=null
        MilaWire.stream(input) { f->
            if(f.type!="done"){
                require(f.type=="step" && proposal==null)
                proposal=f.value
            }
        }
        check(!cancelled.get())
        checkNotNull(proposal)
    }

    fun screen(task:Task50,view:NavFrame):String {
        require(NavPolicy.valid(view) && view.opened && task.seq in 1..8)
        val nodes=JSONArray()
        view.nodes.forEach { n ->
            nodes.put(JSONObject().put("id",n.id).put("clickable",n.clickable).put("text",n.text.replace('\n',' ')))
        }
        val screen=JSONObject().put("nodes",nodes).put("scroll",view.scroll).put("trail",JSONArray(task.trail))
        val data=JSONObject().put("text",task.goal).put("history",JSONArray()).put("voices",JSONArray(listOf("local")))
            .put("task",taskJson(task,task.seq)).put("screen",screen)
        return request("/v2/turn",data,"application/x-ndjson"){ input->
            var proposal:String?=null
            MilaWire.stream(input) { f->
                if(f.type!="done"){
                    require(f.type=="step" && proposal==null && step50(f.value,view)!=null)
                    proposal=f.value
                }
            }
            check(!cancelled.get())
            checkNotNull(proposal)
        }
    }

    fun speech(voice:String,text:String, write:(ByteArray)->Unit) {
        require(profile?.externalVoice == true && voice!="local" && text.length in 1..450)
        request("/v1/speech",JSONObject().put("voice",voice).put("text",text),"audio/pcm") { input ->
            val buf=ByteArray(4096)
            var bytes=0
            while (!cancelled.get()) {
                val n=input.read(buf)
                check(!cancelled.get())
                if (n<0) break
                bytes+=n
                require(bytes<=48000*60)
                write(buf.copyOf(n))
            }
            check(!cancelled.get() && bytes>0 && bytes%2==0)
        }
    }
}
