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
internal class MilaProfile(val origin: String, val bearer: String, val externalVoice: Boolean) {
    init {
        require(MilaEndpoint.valid(origin))
        require(bearer.matches(Regex("[A-Za-z0-9_-]{42}[AEIMQUYcgkosw048]")))
    }
}

internal object MilaVault {
    private const val ALIAS = "pl.accessos.mila42"
    private fun prefs(c: Context) = c.getSharedPreferences("mila42",Context.MODE_PRIVATE)
    fun configured(c: Context) = prefs(c).contains("sealed")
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
            .put("tts",profile.externalVoice).toString().toByteArray()
        check(aes.iv.size == 12)
        val blob = Base64.encodeToString(aes.iv + aes.doFinal(plain),Base64.NO_WRAP)
        check(prefs(c).edit().putString("sealed",blob).commit())
    }

    @Synchronized fun read(c: Context): MilaProfile? {
        val blob = prefs(c).getString("sealed",null) ?: return null
        val encrypted = Base64.decode(blob,Base64.NO_WRAP)
        val aes = Cipher.getInstance("AES/GCM/NoPadding")
        aes.init(Cipher.DECRYPT_MODE,store().getKey(ALIAS,null),GCMParameterSpec(128,encrypted,0,12))
        val data = JSONObject(String(aes.doFinal(encrypted,12,encrypted.size-12),Charsets.UTF_8))
        return MilaProfile(data.getString("url"),data.getString("token"),data.getBoolean("tts"))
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
            "voice" -> "id"
            "done","end","refuse" -> null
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

internal class MilaHttpFailure(code: Int) : Exception() {
    val hint = when (code) {
        401 -> "Serwer odrzucił kod telefonu. Sprawdź połączenie Mili w ustawieniach."
        403 -> "Serwer nie pozwala teraz na rozmowę. Wybierz rozmowę bez internetu."
        429 -> "Serwer jest zajęty lub osiągnięto limit. Spróbuj później albo wybierz rozmowę bez internetu."
        else -> "Serwer nie odpowiedział prawidłowo. Spróbuj później albo wybierz rozmowę bez internetu."
    }
}

internal class MilaClient(private val profile: MilaProfile,
    private val open: (String)->HttpURLConnection) {
    constructor(profile: MilaProfile) : this(profile, {
        URL(profile.origin + it).openConnection() as HttpsURLConnection
    }) {
        require(MilaEndpoint.provisionable)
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

    private fun <T> request(path: String, body: JSONObject?, expected: String, consume:(InputStream)->T): T {
        check(!cancelled.get())
        val connection = open(path)
        active = connection
        try {
            check(!cancelled.get())
            connection.apply {
                connectTimeout = 5500
                readTimeout = 18000
                instanceFollowRedirects = false
                useCaches = false
                setRequestProperty("Authorization","Bearer "+profile.bearer)
                setRequestProperty("Accept",expected)
                setRequestProperty("Accept-Encoding","identity")
                if (body!=null) {
                    requestMethod="POST"
                    doOutput=true
                    setRequestProperty("Content-Type","application/json")
                    val data=body.toString().toByteArray()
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
        require(voices.length() in 1..6)
        List(voices.length()) { voices.getString(it) }.also { require("local" in it) }
    }

    fun turn(text:String, history:List<MilaExchange>, voices:List<String>, emit:(MilaFrame)->Unit) {
        val pairs=JSONArray()
        history.forEach { pairs.put(JSONObject().put("user",it.user).put("answer",it.answer)) }
        val json=JSONObject().put("text",text).put("history",pairs).put("voices",JSONArray(voices))
        request("/v1/turn",json,"application/x-ndjson") { input ->
            MilaWire.stream(input) { check(!cancelled.get()); emit(it) }
        }
    }

    fun speech(voice:String,text:String, write:(ByteArray)->Unit) {
        require(profile.externalVoice && voice!="local" && text.length in 1..450)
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
