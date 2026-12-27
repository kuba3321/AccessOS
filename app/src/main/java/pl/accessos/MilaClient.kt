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
    val processor: Recipient70 = Recipient70.standard, val selectiveContext:Boolean = true,
    val orchestration71:Boolean = false, val supports81:Boolean = false, val paths82:Boolean = false,
    val identityServer90:Boolean=false, val identity90:Epoch90.Lease=Identity90.lease(), val context93:Boolean=false, val access96:Access96=Access96.NONE,
    val integrations100:Boolean=false, val offers103:Boolean=false, val owner106:Boolean=false) {
    val ownerHandle106=if(owner106)Any() else null
    init {
        require(!owner106 || access96==Access96.OWNER && selectiveContext && orchestration71)
        require(access96!=Access96.OWNER || processor.openai101 && (owner106 || !externalVoice && !scribe &&
            !orchestration71) && !supports81 && !paths82 && !context93 && !integrations100 && !offers103)
        require(!offers103 || identityServer90 && processor.openai101)
        require(!integrations100 || access96==Access96.READER)
        require(access96==Access96.NONE || identityServer90 && processor.readerReceiver)
        require(MilaEndpoint.valid(origin))
        require(!MilaEndpoint.localAudioOnly101 || (!externalVoice && !scribe))
        require(bearer.matches(Regex("[A-Za-z0-9_-]{42}[AEIMQUYcgkosw048]")))
    }
}

internal object MilaVault {
    private const val ALIAS = "pl.accessos.mila42"
    private val loaded106=OwnerConsent106.Bindings()
    fun currentOwner106(c:Context,profile:MilaProfile)=profile.ownerHandle106?.let {
        configured(c) && loaded106.matches(it,generation82(c))
    }==true
    private fun prefs(c: Context) = c.getSharedPreferences("mila42",Context.MODE_PRIVATE)
    fun configured(c: Context) = prefs(c).contains("sealed")
    // Only the non-secret consent label is mirrored for local permission keys.
    // The sealed profile is authoritative and must match before any request.
    fun recipient(c:Context)=Recipient70.parse(prefs(c).getString("recipient70",null) ?: Recipient70.standard.wire)
    fun permissions(c:Context,base:String)=c.getSharedPreferences(recipient(c).store(base)+"_"+(generation82(c)?:"unpaired90"),Context.MODE_PRIVATE)
    private fun forgetGrants(c:Context,previous:Recipient70,namespace:String?) {
        for(base in listOf("access48","pilot61","integrations50")) {
            val legacy=previous.store(base)
            for(name in setOf(legacy,legacy+"_unpaired90",legacy+"_"+namespace)){
                c.deleteSharedPreferences(name)
            }
        }
    }
    private fun store() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    // Random local namespace, never derived from a credential or exported.
    fun generation82(c:Context)=prefs(c).getString("namespace82",null)
    @Synchronized fun prepare82(c:Context) {
        if (configured(c) && generation82(c)==null)
            check(prefs(c).edit().putString("namespace82",Core80.fresh()).commit())
    }

    @Synchronized fun save(c: Context, profile: MilaProfile) {
        require(c.dailyUnlocked())
        val previous=recipient(c)
        val priorId=generation82(c)
        val prior=runCatching { read(c) }.getOrNull()
        val same=prior?.let {
            if(it.bearer==profile.bearer)require(it.owner106==profile.owner106)
            it.origin==profile.origin && it.bearer==profile.bearer && it.processor.wire==profile.processor.wire
        }==true
        if(prior?.owner106==true && (!same || prior.scribe!=profile.scribe))
            check(Registry61.clearOwnerVoice(c))
        val namespace=generation82(c)?.takeIf{same}?:Core80.fresh()
        val key = store().getKey(ALIAS,null) as? SecretKey ?: KeyGenerator
            .getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").run {
                init(KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setKeySize(256).setUnlockedDeviceRequired(true)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
                generateKey()
            }
        val aes = Cipher.getInstance("AES/GCM/NoPadding")
        aes.init(Cipher.ENCRYPT_MODE,key)
        val plain = JSONObject().put("url",profile.origin).put("token",profile.bearer)
            .put("stt047",profile.scribe).put("tts",profile.externalVoice).put("scope",if(profile.processor.legacy)"plans045" else "plans070")
            .put("recipient70",profile.processor.wire).put("context70",profile.selectiveContext)
            .put("integrations100",profile.integrations100).put("offers103",profile.offers103)
            .put("owner105",profile.access96==Access96.OWNER && !profile.owner106).put("owner106",profile.owner106)
            .put("access96",profile.access96.wire).put("agent71",profile.orchestration71).put("supports81",profile.supports81).put("context93",profile.context93).put("identity90",profile.identityServer90).put("paths82",profile.paths82).toString().toByteArray()
        check(aes.iv.size == 12)
        val blob = Base64.encodeToString(aes.iv + aes.doFinal(plain),Base64.NO_WRAP)
        // A voice permission change may keep the same pairing namespace.
        // Reject even its previous in-memory handles before publishing it.
        loaded106.invalidate()
        check(prefs(c).edit().putString("namespace82",namespace).putString("sealed",blob).putString("recipient70",profile.processor.wire).commit())
        if(!same) forgetGrants(c,previous,priorId)
    }

    @Synchronized fun read(c: Context): MilaProfile? {
        val epoch=Identity90.lease()
        val blob = prefs(c).getString("sealed",null) ?: return null
        if(!c.dailyUnlocked())return null
        val encrypted = Base64.decode(blob,Base64.NO_WRAP)
        val aes = Cipher.getInstance("AES/GCM/NoPadding")
        aes.init(Cipher.DECRYPT_MODE,store().getKey(ALIAS,null),GCMParameterSpec(128,encrypted,0,12))
        val data = JSONObject(String(aes.doFinal(encrypted,12,encrypted.size-12),Charsets.UTF_8))
        val policy=recipient(c)
        require(data.optString("scope") == if(policy.legacy)"plans045" else "plans070")
        require(data.optString("recipient70",Recipient70.standard.wire)==policy.wire)
        val owner106=OwnerProtocol106.stored(data.optString("access96"),data.opt("owner105"),data.opt("owner106"))
        val owner=owner106 || data.opt("owner105")==true
        if(owner106)require(data.opt("tts") is Boolean && data.opt("stt047") is Boolean &&
            data.opt("agent71")==true && data.opt("context70")==true)
        require(!owner || data.opt("identity90")==true && policy.openai101)
        return MilaProfile(data.getString("url"),data.getString("token"),data.getBoolean("tts"),
            data.optBoolean("stt047",false),policy,data.optBoolean("context70",false),data.optBoolean("agent71",false),data.optBoolean("supports81",false),data.optBoolean("paths82",false),data.optBoolean("identity90",false),context93=data.optBoolean("context93",false),
            integrations100=data.optBoolean("integrations100",false),offers103=data.opt("offers103")==true,
            access96=Access96.negotiate(data.optString("access96"),data.optBoolean("identity90",false),policy.readerReceiver,owner),
            owner106=owner106).also { profile ->
                profile.ownerHandle106?.let {
                    check(epoch.current && profile.identity90.current)
                    loaded106.bind(it,generation82(c))
                }
            }
    }

    @Synchronized fun clear(c: Context) {
        loaded106.invalidate()
        val previous=runCatching { recipient(c) }.getOrNull()
        val namespace=generation82(c)
        val erased=prefs(c).edit().clear().commit()
        store().deleteEntry(ALIAS)
        if(previous!=null)forgetGrants(c,previous,namespace)
        check(erased)
    }
}

internal object MilaWire {
    // This is the original task offer, never a new grant inferred from an answer.
    fun afterQuestion103(frame:MilaFrame, offered:List<String>, extended:Boolean, offers103:Boolean, sequence:Int):Boolean {
        val shared=extended && offers103
        val mcp=Wire100.GMAIL in offered
        return when(frame.type) {
            "say","refuse","plan","flow","done" -> true
            "ask" -> extended && sequence<5
            "agenda_range" -> extended && "agenda" in offered
            "calendar_proposal" -> extended && !mcp && "proposal" in offered
            "bundle" -> shared && ReadSequence70.allowed(frame.value,offered)
            "daily" -> {
                val read=runCatching { DailyTask.parse(frame.value,extended && mcp,
                    shared && ContactVoice102.TOOL in offered) }.getOrNull() ?: return false
                when(read.kind) {
                    "agenda" -> "agenda" in offered
                    "contact" -> shared && "gmail_read" !in offered
                    "notice" -> shared && "notifications" in offered
                    "mail" -> shared && mcp && read.mode!="draft"
                    else -> !extended && !mcp && read.proposal && "proposal" in offered
                }
            }
            else -> false
        }
    }

    fun room101(type:String,count:Int,extended:Boolean):Boolean {
        val max=if(extended)24 else 4
        return count in 0 until max || (type=="done" && count==max)
    }
    fun frame(line: String,tools172:OwnerTools172?=null): MilaFrame {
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
            "ask","link","flow","memory" -> "value"
            "read" -> "field"
            "plan", "bundle" -> "steps"
            "agenda_range", "calendar_proposal" -> "request"
            "daily" -> "task"
            "step" -> "step"
            "navigate" -> "app"
            "control" -> null
            OwnerTools172.STATUS,OwnerTools172.REVOKE,OwnerTools172.ASK -> {
                require(tools172?.accepts(MilaFrame(type))==true)
                null
            }
            "voice" -> "id"
            "resume","done","end","refuse" -> null
            else -> throw IllegalArgumentException()
        }
        require(fields.size==if (key==null) 1 else 2)
        return MilaFrame(type, if (key==null) "" else requireNotNull(fields[key]))
    }

    fun stream(input: InputStream, extended101:Boolean=false, tools172:OwnerTools172?=null, emit: (MilaFrame)->Unit) {
        val reader = java.io.InputStreamReader(input,Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)).buffered()
        var count = 0
        var done = false
        val line = StringBuilder()
        while (true) {
            val ch = reader.read()
            if (ch<0) break
            require(!done && ++count <= (if(extended101)24576 else 8192))
            if (ch==10) {
                val frame = frame(line.toString(),tools172)
                line.clear()
                if (frame.type=="done") done = true else emit(frame)
            } else {
                require(line.length<(if(extended101)16384 else 4096))
                line.append(ch.toChar())
            }
        }
        require(done && line.isEmpty())
        emit(MilaFrame("done"))
    }
}

internal class MilaHttpFailure(val code: Int, val localVoice101:Boolean=false) : Exception() {
    val hint = when (code) {
        401 -> "Serwer odrzucił kod telefonu. Sprawdź połączenie Mili w ustawieniach."
        403 -> "Serwer nie pozwala teraz na rozmowę. Wybierz rozmowę bez internetu."
        412 -> "Zmieniła się usługa rozumienia pytań. Połącz Milę ponownie i sprawdź odbiorcę danych."
        429 -> "Serwer jest zajęty lub osiągnięto limit. Spróbuj później albo wybierz rozmowę bez internetu."
        else -> "Serwer nie odpowiedział prawidłowo. Spróbuj później albo wybierz rozmowę bez internetu."
    }
}

internal class Turn71(val sequence:Int=0, val follow:JSONObject?=null,
    val targets:List<Int> = emptyList(), val topics:List<Relation71> = emptyList(), val memoryValid81:(()->Boolean)?=null,
    val lookupOnly81:Boolean=false,val selection93:Selection93?=null,val tools172:OwnerTools172?=null) {
    val memory81 get()=memoryValid81!=null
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

    private var server90=false
    private var access96=Access96.NONE
    private var integrations100=false
    private var offers103=false
    private var server93=false
    private val audio96=Handoff91.audio.permit()
    private val session90 = profile?.identity90 ?: Identity90.lease()
    private var pairingPolicy=Recipient70.standard
    private var requestedOwner105=false
    private var requestedOwner106=false
    fun exchange(pin: String, external: Boolean, policy:Recipient70=Recipient70.standard, owner:Boolean=false,
                 owner106:Boolean=false): MilaProfile {
        require(!owner106 || owner && OwnerConsent106.available(BuildConfig.MILA_ORIGIN,policy))
        require(!owner || (owner106 || !external) && policy.openai101)
        requestedOwner105=owner
        requestedOwner106=owner106
        pairingPolicy=policy
        check(profile == null && pin.matches(Regex("[0-9]{8}")))
        val next = request("/v1/pair", JSONObject().put("pin", pin).apply {
            if(owner)put("owner",true)
            if(owner106)put("version",106)
        }, "application/json") { input ->
            val reader = input.bufferedReader(Charsets.UTF_8)
            val text = StringBuilder()
            while (true) {
                val c = reader.read()
                if (c < 0) break
                require(text.length < 200)
                text.append(c.toChar())
            }
            MilaProfile(BuildConfig.MILA_ORIGIN, JSONObject(text.toString()).getString("token"), external,
                processor=policy,orchestration71=owner106,supports81=server81,paths82=server81 && server82,
                identityServer90=server90,context93=server81 && server90 && server93,access96=access96,
                integrations100=integrations100,offers103=offers103,owner106=owner106)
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

    var navigationValid82:(()->Boolean)?=null
    // A one-shot local guard, independent of the optional paths82 protocol.
    var readValid95:(()->Boolean)?=null
    var readWindow95:(()->Boolean)?=null
    private var stepProtocol62=false
    private var stepProtocol63=false
    private var planning104=false
    var plannedStep104=false
    var choices163=false
    var voiceCaption123=false
    var gesture127=false
    @Volatile var hybrid149=false
    @Volatile var hybridSession149:OwnerProtocol106.HybridSession?=null
    @Volatile var read129=false
    @Volatile var broad172=false
    @Volatile var revision179=false
    private var revisionAvailable179=false
    @Volatile var readUpload129:(()->Boolean)?=null
    private var stepProtocol70=false
    private var stepProtocol71=false
    private var server81=false
    private var server82=false
    var hint82:String?=null
    var contactValid103:(()->Boolean)?=null
    @Volatile var ownerValid105:(()->Boolean)?=null
    private fun supportsRead129(p:MilaProfile?)=p?.owner106==true && p.access96==Access96.OWNER &&
        p.processor.openai101 && p.scribe && Apps60.supported

    private class Reading102(val json:String,val live:()->Boolean)
    private fun <T> request(path: String, body: JSONObject?, expected: String, progress: String?=null,
        turn71:Turn71?=null, mail:Epoch90.Lease?=null, contact:Epoch90.Lease?=null,
        reading:Reading102?=null,ownerImage106:(()->Boolean)?=null,imageCapturedAt106:Long?=null,
        devFrame:(()->Boolean)?=null, readAvailable129:(()->Unit)?=null,tools172:OwnerTools172?=turn71?.tools172,
        consume:(InputStream)->T): T {
        check(!cancelled.get())
        val preflight=path=="/v1/integrations"
        val shared=body?.opt("offers103")==true
        if(shared)require(path=="/v2/turn" && profile?.offers103==true && turn71!=null &&
            !turn71.memory81 && turn71.selection93==null && navigationValid82==null && !body.has("resume96"))
        require((reading!=null)==(path=="/v1/reading"))
        val pairing=path=="/v1/pair"
        val owner106=if(pairing)requestedOwner106 else profile?.owner106==true
        val remoteCatalog=owner106 && path=="/v1/voices" && profile?.externalVoice==true
        val guard=ownerValid105
        val frame=body?.optJSONObject("screen")?.optString("image").orEmpty().isNotEmpty()
        require(frame==(imageCapturedAt106!=null))
        val frameProfile=profile
        if(devFrame!=null)require(frame && frameProfile?.access96==Access96.DEV && frameProfile.processor.openai101 &&
            ownerImage106==null && path=="/v2/turn" && turn71==null && !plannedStep104 &&
            navigationValid82==null && readValid95==null)
        val permission=ownerImage106 ?: devFrame
        require(!frame || permission!=null)
        val frameLease=permission?.let { OwnerProtocol106.Image(it,imageCapturedAt106) }
        val image=frameLease.takeIf { ownerImage106!=null }
        if(image!=null)require(owner106 && profile?.access96==Access96.OWNER &&
            path=="/v2/turn" && turn71==null && body?.has("screen")==true)
        val frame106=image!=null && frame
        val gesture=gesture127
        if (gesture) require(image!=null && owner106 && Owner106.gestureLab() &&
            !voiceCaption123 && !plannedStep104 && navigationValid82==null && readValid95==null)
        val interrupt=read129
        val hybrid=hybrid149
        val session=hybridSession149
        val planned=plannedStep104
        val revoke172=broad172
        val revised=revision179
        if(revised) {
            require(owner106 && path=="/v2/turn" && body!=null && turn71==null && progress==null &&
                !interrupt && !planned && !gesture && !hybrid && !voiceCaption123 && image==null &&
                frameProfile?.scribe==true && readValid95==null && body.getJSONObject("task").getJSONArray("tools").let {
                    it.length()==1 && it.getString(0)=="voice61"
                })
            val screen=body.getJSONObject("screen")
            require(screen.getBoolean("interrupt") && !screen.getBoolean("pending") && !screen.optBoolean("overlap"))
        }
        val bound172=if(tools172!=null) {
            require(owner106 && path=="/v2/turn" && body!=null && progress==null && !planned && !interrupt &&
                !hybrid && !gesture && !voiceCaption123 && frameLease==null && navigationValid82==null &&
                readValid95==null && hint82==null && (turn71==null)==revoke172)
            val payload=body.toString()
            if(revoke172) {
                require(tools172.broad && !tools172.name && frameProfile?.scribe==true)
                OwnerProtocol106.checkRevoke172(JSONObject(payload))
            } else require(!body.has("screen") && turn71?.tools172===tools172 &&
                (!tools172.name || body.getJSONObject("task").getJSONArray("tools").length()==0))
            payload
        } else {
            require(!revoke172)
            null
        }
        val hybridBody=if(hybrid) {
            require(frame106 && owner106 && frameProfile?.processor?.openai101==true &&
                Owner106.windowImages() && !gesture && !interrupt && !voiceCaption123 && devFrame==null &&
                navigationValid82==null && hint82==null && readValid95==null && readWindow95==null &&
                contactValid103==null && session!=null && body!=null)
            body.toString()
        }else null
        val hybridSequence=if(hybridBody!=null) {
            // Validate and claim the same serialized bytes that will be sent.
            val packet=JSONObject(hybridBody)
            OwnerProtocol106.checkScreen(packet,planned,progress,image=true,hybrid149=true)
            requireNotNull(session).claim(packet,requireNotNull(imageCapturedAt106))
        }else null
        // Tying an interrupt to the old screen would prevent a user from
        // cancelling after a change. Bind only the outgoing projection.
        val uploadLease = readUpload129
        val projection = interrupt && body?.optJSONObject("screen")?.opt("interrupt") != true
        require(projection == (uploadLease != null))
        val readBody=if(interrupt) {
            require(supportsRead129(frameProfile) && path=="/v2/turn" && turn71==null && body!=null &&
                frameLease==null && !gesture && !voiceCaption123 && !plannedStep104 &&
                navigationValid82==null && hint82==null && readValid95==null && readWindow95==null &&
                contactValid103==null && contact==null && mail==null && reading==null)
            body.toString()
        }else null
        fun currentRequest(upload:Boolean=false){
            check(gesture127==gesture && read129==interrupt && hybrid149==hybrid && broad172==revoke172 && revised==revision179)
            if(hybridSequence!=null)check(hybridSession149===session && session?.current(hybridSequence)==true &&
                plannedStep104==planned && !voiceCaption123 && readUpload129==null &&
                navigationValid82==null && hint82==null && readValid95==null && readWindow95==null && contactValid103==null)
            if(interrupt)check(profile===frameProfile && !plannedStep104 && !voiceCaption123 &&
                navigationValid82==null && hint82==null && readValid95==null && readWindow95==null && contactValid103==null)
            if(owner106 && !pairing && (path!="/v1/voices" || remoteCatalog))
                check(ownerValid105===guard && OwnerProtocol106.active(guard))
            else if(profile?.access96==Access96.OWNER && path=="/v2/turn")
                check(ownerValid105?.invoke()==true)
            if(frameLease!=null)check(profile===frameProfile && (if(upload)frameLease.uploadAllowed(frame,android.os.SystemClock::uptimeMillis)
                else frameLease.permitted(permission)))
            check(mail?.current!=false && contact?.current!=false)
            if(shared && contact!=null)check(IntegrationHub50.contactCurrent103(contact,contactValid103))
            if(shared && mail!=null)check(DailyAccess.voice100() && DailyAccess.connected())
            if(preflight || reading!=null) {
                check(Handoff91.blocked && body==null && profile?.integrations100==true && mail!=null)
                if(reading!=null)check(profile?.processor?.openai101==true && reading.live())
            }
            else if(path!="/v1/pair" && path!="/v2/resume")check(Handoff91.audio.valid(audio96))
            check(session90.current && !cancelled.get() && turn71?.memoryValid81?.invoke()!=false &&
                navigationValid82?.invoke()!=false && readValid95?.invoke()!=false)
            if (upload && projection) check(readUpload129 === uploadLease && OwnerProtocol106.active(uploadLease))
        }
        currentRequest(upload=true)
        val policy=profile?.processor ?: pairingPolicy
        val owner=if(path=="/v1/pair")requestedOwner105 else profile?.access96==Access96.OWNER
        if(owner)require(policy.openai101 && (path in setOf("/v1/pair","/v1/voices","/v2/turn") ||
            owner106 && path=="/v1/speech" && profile?.externalVoice==true) &&
            (turn71==null || owner106) && navigationValid82==null && readValid95==null && mail==null && contact==null &&
            reading==null && body?.has("resume96")!=true && body?.has("integration100")!=true)
        if(owner106 && path=="/v2/turn") {
            require(body!=null && body.has("screen")==(turn71==null))
            if(turn71==null && !hybrid)OwnerProtocol106.checkScreen(body,plannedStep104,progress,image!=null,gesture127=gesture,read129=interrupt,choices163=plannedStep104 && choices163)
        }
        val localRead106=body!=null && OwnerProtocol106.localOffer(body)
        val controls106=owner106 && body!=null && OwnerProtocol106.controlsOffer(body)
        if(voiceCaption123)require(owner106 && localRead106 && !plannedStep104 && !controls106 &&
            profile?.scribe==true && image==null && turn71==null && path=="/v2/turn")
        if(controls106)require(path=="/v2/turn" && !plannedStep104 && turn71==null && !localRead106 && image==null)
        val choice125=localRead106 && image!=null
        if(choice125)require(owner106 && Owner106.gestureLab() && !plannedStep104 && !voiceCaption123 &&
            !frame && !controls106 && imageCapturedAt106==null)
        if(localRead106){
            require(path=="/v2/turn" && turn71==null && navigationValid82==null && readValid95==null &&
                OwnerProtocol106.localRead(checkNotNull(profile).access96,owner106,policy))
            if(!owner106)OwnerProtocol106.checkScreen(body,plannedStep104,progress,devLocal=true)
        }
        val hub100 = body?.optString("integration100")=="gmail"
        if(hub100)require(path=="/v2/turn" && profile?.integrations100==true && turn71!=null && !turn71.memory81)
        val mode96 = body?.optString("resume96").orEmpty()
        if(path=="/v2/resume")require(mode96=="read" && readValid95!=null && readWindow95!=null)
        if(mode96.isNotEmpty()){
            val active=checkNotNull(profile)
            require(active.identityServer90 && active.processor.readerReceiver && active.access96!=Access96.NONE &&
                (mode96=="read" && path=="/v2/resume" || mode96=="select" && path=="/v2/turn" && active.access96==Access96.READER))
        }
        val ready163=body?.optJSONObject("screen")?.optJSONObject("phase")?.has("ready163")==true
        val nav104 = path=="/v2/turn" && policy.openai101 && (profile?.access96==Access96.DEV || owner106) &&
            mode96.isEmpty() && !hub100 && turn71?.memory81!=true && turn71?.follow==null &&
            navigationValid82==null && readValid95==null && body!=null &&
            (if(body.has("screen")) plannedStep104 && (owner106 || progress!=null) else {
                val offered=body.optJSONObject("task")?.optJSONArray("tools")
                offered!=null && body.getJSONObject("task").optInt("seq",-1)==0 &&
                    (0 until offered.length()).any { offered.optString(it)=="control61" }
            })
        val connection = open(policy.route(path))
        active = connection
        try {
            check(!cancelled.get())
            connection.apply {
                connectTimeout = 5500
                readTimeout = if (path == "/v2/turn" || reading!=null) 23000 else 18000
                instanceFollowRedirects = false
                useCaches = false
                if (path != "/v1/pair") setRequestProperty("Authorization","Bearer "+checkNotNull(profile).bearer)
                if(owner106) {
                    OwnerProtocol106.headers(policy).forEach { (name,value)->setRequestProperty(name,value) }
                    image?.headers(policy,frame106)
                        ?.forEach { (name,value)->setRequestProperty(name,value) }
                    if(remoteCatalog)setRequestProperty("X-Mila-Voice","tts101")
                    if(tools172?.broad==true)setRequestProperty(OwnerTools172.BROAD,"172")
                    if(tools172?.name==true)setRequestProperty(OwnerTools172.NAME,"167")
                }else if(owner){
                    setRequestProperty("X-Mila-Owner",Owner105.VERSION)
                    setRequestProperty("X-Mila-Client","96")
                    setRequestProperty("X-Mila-Agent","70")
                    setRequestProperty("X-Mila-Recipient",policy.wire)
                }
                if (path == "/v1/speech" && policy.openai101) {
                    check(profile?.externalVoice == true)
                    setRequestProperty("X-Mila-Recipient",policy.wire)
                    setRequestProperty("X-Mila-Voice","tts101")
                }
                if(preflight || reading!=null){
                    setRequestProperty("X-Mila-Client","96")
                    setRequestProperty("X-Mila-Recipient",policy.wire)
                    setRequestProperty("X-Mila-Agent","70")
                    setRequestProperty("X-Mila-Integrations","100")
                    if(reading!=null) {
                        setRequestProperty("X-Mila-Reading","102")
                        setRequestProperty("Cache-Control","no-store")
                    }
                }
                if (path == "/v2/turn" || path == "/v2/resume" || path == "/v1/pair") {
                    if(policy.openai101 && path!="/v1/pair")setRequestProperty("X-Mila-Features-Client","101")
                    if(shared)setRequestProperty("X-Mila-Offers","103")
                    if(hub100)setRequestProperty("X-Mila-Integrations","100")
                    if(nav104)setRequestProperty("X-Mila-Planning","104")
                    if(ready163){
                        require(nav104 && choices163 && plannedStep104 && !hybrid && !gesture && !interrupt)
                        setRequestProperty("X-Mila-Choices","163")
                    }
                    if(controls106)setRequestProperty("X-Mila-Controls",OwnerProtocol106.VERSION)
                    if(choice125)setRequestProperty("X-Mila-Choice","125")
                    if(gesture)setRequestProperty("X-Mila-Gesture","127")
                    if(hybrid)setRequestProperty("X-Mila-Hybrid",OwnerProtocol106.HYBRID)
                    if(revised)setRequestProperty("X-Mila-Revision","179")
                    if(interrupt)setRequestProperty("X-Mila-Read-Interrupt","129")
                    if(voiceCaption123)setRequestProperty("X-Mila-Caption","123")
                    if(localRead106){
                        setRequestProperty("X-Mila-Local-Read",OwnerProtocol106.VERSION)
                        setRequestProperty("X-Mila-Client","96")
                    }
                    if (nav104 || shared || hub100 || mode96.isNotEmpty() || path=="/v1/pair") setRequestProperty("X-Mila-Client","96")
                    setRequestProperty("X-Mila-Agent","70")
                    if(owner && path=="/v1/pair")setRequestProperty("X-Mila-Identity-Client","90")
                    if(path=="/v1/pair" && !owner){
                        if(policy.openai101)setRequestProperty("X-Mila-Offers-Client","103")
                        setRequestProperty("X-Mila-Integrations-Client","100")
                        setRequestProperty("X-Mila-Identity-Client","90")
                        setRequestProperty("X-Mila-Context-Client","93")
                        setRequestProperty("X-Mila-Memory-Client","81")
                        setRequestProperty("X-Mila-Paths-Client","82")
                    }
                    if(navigationValid82!=null) {
                        require(path=="/v2/turn" && profile?.paths82==true && turn71?.memory81!=true)
                        setRequestProperty("X-Mila-Paths","82")
                        requireNotNull(body).put("paths82",hint82?:"allow")
                    }
                    setRequestProperty("X-Mila-Recipient",policy.wire)
                    if (turn71!=null) {
                        require(path=="/v2/turn" && profile?.orchestration71==true && profile?.selectiveContext==true)
                        setRequestProperty("X-Mila-Orchestration","71")
                        if(turn71.memory81){
                            require(profile?.supports81==true)
                            setRequestProperty("X-Mila-Memory","81")
                            turn71.selection93?.let { selection ->
                                require(profile?.context93==true && !turn71.lookupOnly81 &&
                                    selection.send(android.os.SystemClock.elapsedRealtime()))
                                setRequestProperty("X-Mila-Context","93")
                                setRequestProperty("X-Mila-Selection",selection.wire)
                            }
                        }
                        if(turn71.targets.isNotEmpty())
                            setRequestProperty("X-Mila-Targets",turn71.targets.joinToString(""))
                        if(turn71.topics.isNotEmpty())
                            setRequestProperty("X-Mila-Links",turn71.topics.joinToString(","){ "${it.index}.${it.target}.${it.kind}" })
                    }
                    if (progress != null) setRequestProperty("X-Mila-State",progress)
                    if(path=="/v2/turn" && android.os.Build.VERSION.SDK_INT<31 &&
                        body?.optJSONObject("task")?.optJSONArray("tools")?.let { tools ->
                            (0 until tools.length()).any { tools.optString(it)=="notifications" }
                        }==true) setRequestProperty("X-Mila-Restrictions","no-call-category")
                }
                setRequestProperty("Accept",expected)
                setRequestProperty("Accept-Encoding","identity")
                if (body!=null || reading!=null) {
                    requestMethod="POST"
                    doOutput=true
                    setRequestProperty("Content-Type","application/json")
                    if(frameLease!=null)currentRequest(upload=true)
                    val payload=hybridBody ?: reading?.json ?: body.toString()
                    if(hybrid)check(payload==body.toString())
                    if(interrupt)check(readBody==payload)
                    if(bound172!=null)check(bound172==payload)
                    val data=payload.toByteArray()
                    try {
                        if(path=="/v2/turn" && data.size>65536) {
                            if(owner106)require(frame106)
                            else setRequestProperty("X-Mila-Vision","1")
                        }
                        setFixedLengthStreamingMode(data.size)
                        currentRequest(upload=true)
                        outputStream.use {
                            check(readWindow95?.invoke()!=false)
                            if(frameLease==null){
                                currentRequest(upload=true)
                                it.write(data)
                            }else for(start in data.indices step 32768){
                                currentRequest(upload=true)
                                it.write(data,start,minOf(data.size-start,32768))
                            }
                        }
                    } finally { data.fill(0) }
                }
            }
            if(owner106)currentRequest() else check(!cancelled.get())
            val code = connection.responseCode
            currentRequest()
            if(code==200) {
                val broad=connection.getHeaderField(OwnerTools172.BROAD)
                val name=connection.getHeaderField(OwnerTools172.NAME)
                if(tools172==null)require(broad==null && name==null) else tools172.echo(broad,name)
            }
            if(code==200)require(connection.getHeaderField("X-Mila-Read-Interrupt")==if(interrupt)"129" else null)
            if(code==200 && interrupt)require(connection.getHeaderField("X-Mila-Read-Available")==null &&
                connection.getHeaderField("X-Mila-Vision")==null && connection.getHeaderField("X-Mila-Voice")==null)
            if(code==200)require(connection.getHeaderField("X-Mila-Revision")==if(revised)"179" else null)
            revisionAvailable179=owner106 && code==200 && turn71?.sequence==0 &&
                connection.getHeaderField("X-Mila-Revision-Available")=="179"
            if(code==200)require(connection.getHeaderField("X-Mila-Gesture")==if(gesture)"127" else null)
            if(code==200)require(connection.getHeaderField("X-Mila-Hybrid")==if(hybrid)OwnerProtocol106.HYBRID else null)
            if(code==200 && hybrid)require(connection.getHeaderField("X-Mila-Vision")=="1" &&
                connection.getHeaderField("X-Mila-Read-Available")==null && connection.getHeaderField("X-Mila-Voice")==null)
            if(code==200)require(connection.getHeaderField("X-Mila-Choice")==if(choice125)"125" else null)
            if(code==200)require(connection.getHeaderField("X-Mila-Caption")==if(voiceCaption123)"123" else null)
            if(code==200)require(OwnerProtocol106.localEcho(localRead106,connection.getHeaderField("X-Mila-Local-Read")))
            if(code==200)require(connection.getHeaderField("X-Mila-Controls")==if(controls106)OwnerProtocol106.VERSION else null)
            if(code==200)require(OwnerProtocol106.imageEcho(image!=null,connection.getHeaderField("X-Mila-Image")))
            stepProtocol62 = path in setOf("/v2/turn","/v2/resume") && connection.getHeaderField("X-Mila-Control") == "62"
            stepProtocol63 = stepProtocol62 && connection.getHeaderField("X-Mila-Features") == "control63"
            stepProtocol70 = stepProtocol63 && connection.getHeaderField("X-Mila-Agent") == "70"
            if(code==200 && policy.openai101 && path in setOf("/v2/turn","/v2/resume"))
                require(stepProtocol70 && connection.getHeaderField("X-Mila-Features-Server")=="101")
            if(code==200 && owner106) {
                require(OwnerProtocol106.accepts(policy,pairing,turn71!=null,nav104,connection::getHeaderField))
            }else if(code==200 && (owner || path=="/v1/pair")) {
                require(Owner105.exchange(owner,if(path=="/v1/pair")connection.getHeaderField("X-Mila-Identity")=="90"
                    else profile?.identityServer90==true,connection.getHeaderField("X-Mila-Access"),connection.getHeaderField("X-Mila-Owner")))
                if(owner)require(connection.getHeaderField("X-Mila-Recipient")==policy.wire && listOf("Memory","Paths","Orchestration","Context","Offers","Integrations","Planning").none {
                    connection.getHeaderField("X-Mila-"+it)!=null
                })
            }
            planning104=code==200 && nav104 && stepProtocol70 && connection.getHeaderField("X-Mila-Planning")=="104"
            val echo163=connection.getHeaderField("X-Mila-Choices")=="163"
            if(ready163 && code==200)require(stepProtocol70 && nav104 && !planning104 && echo163)
            choices163=planning104 && echo163
            stepProtocol71 = stepProtocol70 && turn71!=null && connection.getHeaderField("X-Mila-Orchestration")=="71"
            if(code==200 && stepProtocol71 && turn71?.sequence==0 && nav104 && !planning104 &&
                supportsRead129(frameProfile) && connection.getHeaderField("X-Mila-Read-Available")=="129")
                readAvailable129?.invoke()
            if(code==200 && shared)require(stepProtocol71 && connection.getHeaderField("X-Mila-Offers")=="103")
            server93=code==200 && connection.getHeaderField("X-Mila-Context")=="93"
            server81=code==200 && connection.getHeaderField("X-Mila-Memory")=="81"
            server82=code==200 && connection.getHeaderField("X-Mila-Paths")=="82"
            if(code==200 && reading!=null)require(connection.getHeaderField("X-Mila-Reading")=="102")
            if(code==200 && (preflight || reading!=null))require(Wire100.accepts(checkNotNull(profile).access96,true,
                connection.getHeaderField("X-Mila-Integrations"),connection.getHeaderField("X-Mila-Access")))
            if(code==200 && hub100)require(Wire100.accepts(checkNotNull(profile).access96,stepProtocol71,
                connection.getHeaderField("X-Mila-Integrations"),connection.getHeaderField("X-Mila-Access")))
            if(code==200 && navigationValid82!=null)require(server82 && stepProtocol70)
            if(code==200 && mode96.isNotEmpty())
                require(profile?.access96?.accepts(connection.getHeaderField("X-Mila-Access"),stepProtocol70)==true)
            if(code==200 && readValid95!=null)require(stepProtocol70 && mode96=="read")
            if(path=="/v1/pair"){
                server90=code==200 && connection.getHeaderField("X-Mila-Identity")=="90"
                offers103=policy.openai101 && server90 && server81 && connection.getHeaderField("X-Mila-Offers")=="103"
                access96=Access96.negotiate(connection.getHeaderField("X-Mila-Access"),server90,policy.readerReceiver,owner)
                integrations100=Wire100.accepts(access96,server90,connection.getHeaderField("X-Mila-Integrations"),
                    connection.getHeaderField("X-Mila-Access"))
                val returned=connection.getHeaderField("X-Mila-Recipient")
                if(code==412 && returned!=null) throw NewRecipient70(Recipient70.parse(returned))
                if(code==200) require((returned?:Recipient70.standard.wire)==policy.wire)
            }
            if (code==401 && path!="/v1/pair") profile?.let(Identity90::unauthorized)
            if (code != 200) {
                val local = !owner106 && code==502 && path=="/v1/speech" && policy.openai101 &&
                    connection.getHeaderField("X-Mila-Local-Voice")=="101"
                if(local) currentRequest()
                throw MilaHttpFailure(code,local)
            }
            check(connection.contentType?.substringBefore(';')?.trim()==expected)
            if (path == "/v1/voices") checkOnly = connection.getHeaderField("X-Mila-Mode") == "check"
            currentRequest()
            return connection.inputStream.use(consume).also {
                currentRequest()
                if(hybridSequence!=null)checkNotNull(session).complete(hybridSequence)
            }
        } finally {
            active=null
            connection.disconnect()
        }
    }

    // Only the pairing credential goes to AccessOS. A 96 server cannot silently approve.
    fun currentReader100(mail:Epoch90.Lease) =
        request("/v1/integrations",null,"application/json",mail=mail) { input ->
            input.read()==123 && input.read()==125 && input.read()==-1
        }

    /** One confirmed test excerpt. No conversation history, tools or voice transport. */
    fun reading102(plan:MailReading102, mail:Epoch90.Lease, ticket:Handoff91.Ticket,
                   now:Long, approved:Boolean, valid:()->Boolean):String {
        fun live()=profile?.processor?.openai101==true && profile?.integrations100==true &&
            session90.current && mail.current && Handoff91.ready(ticket) && !cancelled.get() && valid()
        return plan.run(now,approved,::live,{
            if(!Wire100.ready(mail,::live){currentReader100(mail)})throw ReaderFailure102()
            true
        }) { fields ->
            request("/v1/reading",null,"application/json",mail=mail,reading=Reading102(encode100(fields),::live)) { input ->
                val bytes=ByteArray(20_481)
                try {
                    var size=0
                    while(size<bytes.size) {
                        check(live())
                        val count=input.read(bytes,size,bytes.size-size)
                        if(count<0)break
                        require(count>0)
                        size+=count
                    }
                    require(size in 1 until bytes.size)
                    Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes,0,size)).toString()
                } finally { bytes.fill(0) }
            }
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
            if(profile?.owner106==true)require(OwnerProtocol106.voices(ids,profile?.externalVoice==true))
            else if(profile?.access96==Access96.OWNER)require(ids==listOf("local"))
            require("local" in ids && ids.distinct().size == ids.size)
            require(ids.all { it == "local" || it in MilaVoices.voiceIds })
        }
    }

    fun turn(text:String, history:List<MilaExchange>, voices:List<String>, emit:(MilaFrame)->Unit) =
        sendTurn("/v1/turn",text,history,voices,emit)

    fun plan(text:String, history:List<MilaExchange>, voices:List<String>, canResume:Boolean=false, daily:Boolean=false, task:Task50?=null, turn71:Turn71?=null, emit:(MilaFrame)->Unit) =
        sendTurn(if(readValid95!=null)"/v2/resume" else "/v2/turn",text,history,voices,emit,canResume,daily,task,turn71)

    private fun sendTurn(path:String, text:String, history:List<MilaExchange>, voices:List<String>, emit:(MilaFrame)->Unit, canResume:Boolean=false, daily:Boolean=false, task:Task50?=null, turn71:Turn71?=null) {
        task?.readAvailable129=false
        require(!VoicePrivacy96.secret(text) && history.none { VoicePrivacy96.secret(it.user) || VoicePrivacy96.secret(it.answer) })
        val owner106=profile?.owner106==true
        val ownerGuard=ownerValid105
        if(owner106)require(path=="/v2/turn" && history.isEmpty() && !daily && !canResume && task!=null &&
            OwnerProtocol106.start(task.offered,turn71) && OwnerProtocol106.voices(voices,profile?.externalVoice==true))
        else if(profile?.access96==Access96.OWNER)require(path=="/v2/turn" && history.isEmpty() && voices==listOf("local") &&
            turn71==null && task!=null && task.offered.all { it.startsWith("app_") } && !canResume && !daily)
        val pairs=JSONArray()
        history.forEach { pairs.put(JSONObject().put("user",it.user).put("answer",it.answer)) }
        val json=JSONObject().put("text",text).put("history",pairs).put("voices",JSONArray(voices))
        if(readValid95!=null) {
            require(task!=null && history.isEmpty() && voices==listOf("local") && turn71==null && !canResume && !daily)
            json.put("resume96","read")
        } else if(task!=null && task.offered.any{it.startsWith("app_")} && profile?.access96==Access96.READER){
            require(turn71?.memory81!=true && task.offered.none{it in setOf("control61","android_control","voice61")})
            json.put("resume96","select")
        }
        val hub100=task?.offered?.contains(Wire100.GMAIL)==true
        val contactOffered=task?.offered?.contains(ContactVoice102.TOOL)==true
        val shared=profile?.offers103==true && path=="/v2/turn" && task!=null && turn71!=null &&
            !turn71.memory81 && turn71.selection93==null && !json.has("resume96") && navigationValid82==null &&
            "gmail_read" !in task.offered
        if(shared)json.put("offers103",true)
        if(hub100){
            require((daily || turn71?.follow!=null) && task?.mailSession100?.current==true && profile?.integrations100==true)
            require(task.offered.none { it in setOf("gmail_read","proposal","control61","android_control") })
            json.put("integration100","gmail")
        }
        val follow=turn71?.follow
        if(contactOffered) require(path=="/v2/turn" && profile?.processor?.openai101==true &&
            turn71!=null && !turn71.memory81 && turn71.selection93==null && (daily || follow!=null) &&
            !json.has("resume96") && navigationValid82==null && (!hub100 || shared) && task?.offered?.contains("gmail_read")==false &&
            task?.contactSession102?.current==true)
        if(turn71!=null){
            require(task!=null && task.goal==text)
            if(follow!=null){
                require(task.supports71 && turn71.sequence in 1..(if(profile?.processor?.openai101==true)6 else 2) && history.isEmpty() && !canResume &&
                    turn71.targets.isEmpty() && turn71.topics.isEmpty() && follow.getString("kind") in setOf("ask","flow"))
                json.put("follow",follow)
            } else require(turn71.sequence==0)
        }
        if(task!=null)json.put("task",taskJson(task,0).put("seq",turn71?.sequence ?: 0)) else if (daily) json.put("daily",true)
        if (canResume) json.put("canResume",true)
        val selected=turn71?.selection93
        val memoryMode=turn71?.memory81==true
        if(selected!=null) {
            require(memoryMode && !turn71.lookupOnly81)
            json.put("context93","selected")
        }
        if(memoryMode){
            require(Core80.allowed(text) && task!=null && turn71.sequence==0 && follow==null)
            if(!turn71.lookupOnly81) require(task.offered.isEmpty() && turn71.targets.isEmpty() && turn71.topics.isEmpty() &&
                !canResume && !daily && history.isEmpty() && voices==listOf("local"))
            json.put("memory81",if(turn71.lookupOnly81)"lookup" else "single")
        }
        val startedAt101=android.os.SystemClock.elapsedRealtime()
        var available129=false
        val accepted=request(path,json,"application/x-ndjson",turn71=turn71,mail=task?.mailSession100,
            contact=task?.contactSession102,readAvailable129={available129=true}) { input ->
            if(follow!=null) require(stepProtocol71)
            if(memoryMode)require(server81 && stepProtocol71 && (selected==null || server93))
            task?.supports71=stepProtocol71
            task?.supportsDefer = stepProtocol62
            task?.supports63 = stepProtocol63
            task?.supports70 = stepProtocol70
            val pending = ArrayList<MilaFrame>()
            val control101=profile?.processor?.openai101==true && (profile?.access96==Access96.DEV || owner106) && stepProtocol70
            if (control101) task?.acceptControl101(startedAt101)
            task?.planning104=control101 && planning104
            task?.revision179=control101 && revisionAvailable179 && stepProtocol71
            task?.choices163=control101 && planning104 && choices163 && stepProtocol62
            MilaWire.stream(input,extended101=control101,tools172=turn71?.tools172) {
                check(!cancelled.get())
                if(selected!=null){
                    require(it.type in setOf("refuse","done") || selected.style && it.type=="say" ||
                        !selected.style && it.type=="memory" && selected.selected(it.value).lookup)
                } else if(it.type=="memory") {
                    require(memoryMode)
                    require(!turn71.lookupOnly81 || Request81.parse(it.value,text).lookup)
                } else if(memoryMode && !turn71.lookupOnly81)require(it.type in setOf("refuse","done"))
                if(it.type in setOf("ask","link","flow")) require(stepProtocol71 && task!=null)
                when(follow?.getString("kind")){
                    "flow" -> require(it.type in setOf("flow","refuse","done"))
                    "ask" -> require(MilaWire.afterQuestion103(it,checkNotNull(task).offered,
                        profile?.processor?.openai101==true,shared,turn71.sequence))
                }
                require(it.type!="bundle" || (stepProtocol70 && daily && task!=null && ReadSequence70.allowed(it.value,task.offered)))
                if (path == "/v1/turn") emit(it) else {
                    // A broken stream must not start a voice, even for an apparently valid sentence.
                    require(MilaWire.room101(it.type,pending.size,profile?.processor?.openai101==true))
                    if(it.type=="agenda_range") require(profile?.processor?.openai101==true && daily && task?.offered?.contains("agenda")==true && stepProtocol70)
                    if(it.type=="calendar_proposal") require(profile?.processor?.openai101==true && daily && !hub100 &&
                        task?.offered?.contains("proposal")==true && stepProtocol70)
                    require(it.type != "daily" || daily)
                    val contactRead=it.type=="daily" && it.value.startsWith("contact|")
                    if(contactRead)require(contactOffered && (follow==null || shared) && stepProtocol71 &&
                        task?.contactSession102?.current==true)
                    if(it.type=="daily" && (hub100 || profile?.processor?.openai101==true)) {
                        val action=DailyTask.parse(it.value,hub100 && profile?.processor?.openai101==true,contactRead)
                        require(!action.proposal && action.mode!="draft")
                        if(hub100)require(task?.mailSession100?.current==true)
                    }
                    if(owner106) {
                        require(OwnerProtocol106.frame(it,checkNotNull(task).offered,voices,planning104,turn71?.tools172))
                    } else if(profile?.access96==Access96.OWNER) {
                        require(Owner105.frame(it))
                    }
                    require(it.type!="navigate" || task?.offered?.contains("app_"+it.value.substringBefore('|'))==true)
                    require(it.type != "control" || task?.offered?.contains("android_control")==true)
                    require(it.type != "resume" || canResume)
                    pending += if(it.type=="navigate" && json.optString("resume96")=="select")
                        MilaFrame("navigate",checkNotNull(task).route96(it.value,history)) else it
                }
            }
            if (pending.isNotEmpty()) {
                val validation = MilaSession(online = true, selection93=selected,extended101=profile?.processor?.openai101==true)
                // Each original utterance was validated separately. Only two frame shapes
                // are legal here and neither needs raw multi-turn text for validation.
                if (readValid95!=null) require(pending.size==2 && pending[0].type in setOf("navigate","refuse") && pending[1].type=="done")
                val id = validation.begin(if(readValid95!=null) text.substringAfterLast('\n') else text)
                val approved = pending.map { validation.checkedControl(id,it,voices) }
                approved.forEach { validation.event(id,it,voices,turn71?.tools172) }
                approved
            } else emptyList()
        }
        // A private read can invalidate the audio permit synchronously on DONE.
        // Deliver validated commands only after the network guard has finished.
        accepted.forEach {
            check(session90.current && !cancelled.get() && turn71?.memoryValid81?.invoke()!=false &&
                task?.mailSession100?.current!=false)
            if(owner106)check(ownerValid105===ownerGuard && OwnerProtocol106.active(ownerGuard))
            if(available129 && it.type=="navigate" && OwnerProtocol106.publicApp(it.value) &&
                task?.controlCeiling101!=null && !task.planning104)task.readAvailable129=true
            if(contactOffered) {
                val lease=checkNotNull(task?.contactSession102)
                check(if(shared) IntegrationHub50.contactCurrent103(lease,contactValid103) else lease.current)
            }
            emit(it)
        }
    }

    private fun taskJson(task:Task50,seq:Int)=JSONObject().put("id",task.id).put("seq",seq)
        .put("tools",JSONArray(if(seq==0)task.offered else listOf("android_control")))

    fun next60(body:JSONObject,progress:String?=null,ownerImage106:(()->Boolean)?=null,
               imageCapturedAt106:Long?=null,devFrame:(()->Boolean)?=null):String {
        val tools=if(broad172)OwnerTools172(true,false) else null
        return request(if(readValid95!=null)"/v2/resume" else "/v2/turn",
            if(readValid95!=null)body.put("resume96","read") else body,"application/x-ndjson",progress,
            ownerImage106=ownerImage106,imageCapturedAt106=imageCapturedAt106,devFrame=devFrame,tools172=tools){ input->
            var proposal:String?=null
            MilaWire.stream(input) { f->
                if(f.type!="done"){
                    require(f.type=="step" && proposal==null)
                    if(f.value.startsWith("broad_"))require(broad172 && f.value==OwnerTools172.REVOKE &&
                        tools?.accepts(MilaFrame(f.value))==true)
                    proposal=f.value
                }
            }
            check(!cancelled.get())
            checkNotNull(proposal)
        }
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
        require(profile?.externalVoice == true && voice!="local" && text.length in 1..450 && VoicePrivacy96.external(text))
        val owner106=profile?.owner106==true
        if(owner106)require(voice in MilaVoices.voiceIds)
        val guard=ownerValid105
        request("/v1/speech",JSONObject().put("voice",voice).put("text",text),"audio/pcm") { input ->
            val buf=ByteArray(4096)
            var bytes=0
            while (!cancelled.get()) {
                val n=input.read(buf)
                check(!cancelled.get())
                if(owner106)check(session90.current && Handoff91.audio.valid(audio96) && ownerValid105===guard &&
                    OwnerProtocol106.active(guard))
                if (n<0) break
                bytes+=n
                require(bytes<=48000*60)
                write(buf.copyOf(n))
            }
            check(!cancelled.get() && bytes>0 && bytes%2==0)
        }
    }
}
