package pl.accessos

import org.json.JSONObject

/** Version 106 needs a fresh owner pairing. A server response cannot add a
 * receiver, memory, access to integrations, microphone use or a new task. */
internal object OwnerProtocol106 {
    const val VERSION = "106"
    const val HYBRID = "149"
    val GESTURES127:List<String> = java.util.Collections.unmodifiableList(listOf(
        "read_chart","tap","swipe_up","swipe_down","swipe_left","swipe_right","drag_slider"))
    val PIXELS174:List<String> = java.util.Collections.unmodifiableList(listOf(
        "tap_image","hold_image","swipe_up","swipe_down","swipe_left","swipe_right","drag_slider"))
    private val dynamic = Regex("""app_x[0-9a-f]{8}_[\p{L}\p{N}_]{1,36}""")
    private val excluded = listOf("Memory","Paths","Context","Offers","Integrations","Reading","Local-Voice")

    // Keep the 105 bit false in a sealed 106 profile. Older builds must refuse
    // this pairing, even when both optional audio transports are disabled.
    fun stored(access:String?,owner105:Any?,owner106:Any?):Boolean {
        require((owner105==null || owner105 is Boolean) && (owner106==null || owner106 is Boolean))
        require(!(owner105==true && owner106==true))
        require((access==Access96.OWNER.wire)==(owner105==true || owner106==true))
        return owner106==true
    }

    fun active(valid:(()->Boolean)?)=runCatching { valid?.invoke()==true }.getOrDefault(false)

    // A separate lease for one transport request. Neither a normal owner
    // session nor a local OCR request can stand in for the image grant.
    class Image(private val valid:(()->Boolean)?,private val capturedAt:Long?=null) {
        @Volatile private var revoked=false
        fun permitted(now:(()->Boolean)?):Boolean {
            if(!revoked && (valid!==now || !active(valid)))revoked=true
            return !revoked
        }
        // The frame must still be fresh at each write, even if opening the
        // connection took time. Only live consent is needed during the reply.
        fun uploadAllowed(frame:Boolean,uptime:()->Long):Boolean {
            if(!permitted(valid))return false
            val now=uptime()
            if(frame!=(capturedAt!=null) || capturedAt!=null &&
                (capturedAt<0L || now<capturedAt || now-capturedAt>2_500L))revoked=true
            return !revoked
        }
        fun headers(recipient:Recipient70,frame:Boolean):Map<String,String> {
            require(recipient.openai101 && permitted(valid))
            return if(frame)mapOf("X-Mila-Image" to VERSION,"X-Mila-Vision" to "1")
                else mapOf("X-Mila-Image" to VERSION)
        }
    }

    fun imageEcho(offered:Boolean,returned:String?)=returned==(if(offered)VERSION else null)

    // One Control60 can create a different MilaClient for every step. Reserve
    // the frame before opening the connection. A failed request cannot retry.
    class HybridSession {
        private var task:String?=null
        private var sequence=0
        private var capturedAt=-1L
        private var last:ByteArray?=null
        private var lastApp:String?=null
        private var returnSeq=0
        private var returnAfter=-1L
        private var resumeAfter169=-1L
        private var resumePending169=false
        private var sending=false
        private var closed=false

        // Called only after the local planner verified a *different* app's
        // read. It does not grant capture or bypass the upload lease. Only
        // the next step back at the original app may have identical pixels.
        @Synchronized fun verifiedReturn(id:String,from:String,to:String,next:Int,now:Long) {
            if (closed || sending || returnSeq!=0 || resumePending169 || id!=task || from==to || to!=lastApp ||
                next<=sequence+1 || now<=capturedAt || now<=resumeAfter169) return
            returnSeq=next
            returnAfter=now
        }

        // Control60 verifies the spoken pause, explicit resume and discarded
        // unissued move. The exception only admits a new capture, never a retry.
        @Synchronized fun permitResume169(id:String,app:String,next:Int,now:Long):Boolean =
            permitFresh(id,app,next,now)

        // A verified, non-mutating wait is the one other case where a new
        // observation can be useful without a pixel change. Share the one-shot
        // barrier with resume so alternating the two cannot cause a loop.
        @Synchronized fun afterWait170(id:String,app:String,next:Int,now:Long,move:Move60):Boolean =
            move==Move60("wait") && permitFresh(id,app,next,now)

        // A new decision may follow a stationary, acknowledged scroll or a
        // locally evidenced milestone. All exceptions spend the SAME allowance.
        @Synchronized fun afterScroll177(id:String,app:String,next:Int,now:Long,move:Move60):Boolean =
            move.op in setOf("up","down") && node149.matches(move.id) &&
                move==Move60(move.op,move.id) && permitFresh(id,app,next,now)

        @Synchronized fun afterRead177(id:String,app:String,next:Int,now:Long,completed:String,target:String):Boolean =
            completed.isNotBlank() && target.isNotBlank() && completed!=target && permitFresh(id,app,next,now)

        private fun permitFresh(id:String,app:String,next:Int,now:Long):Boolean {
            if(closed || sending || returnSeq!=0 || resumeAfter169>=0L || id!=task || app!=lastApp ||
                next!=sequence+1 || next !in 2..80 || now<=capturedAt)return false
            resumeAfter169=now
            resumePending169=true
            return true
        }

        @Synchronized fun claim(packet:JSONObject,at:Long):Int {
            // Burn on the first attempt, even if stale or malformed. Keep the
            // time barrier until the image changes or a verified visit intervenes.
            val resume=resumePending169
            resumePending169=false
            val envelope=packet.getJSONObject("task")
            val id=envelope.get("id") as String
            val seq=envelope.get("seq") as Int
            check(!closed && !sending && (task==null || task==id) && seq>sequence && at>capturedAt && at>resumeAfter169)
            // The JPEG is canonical base64. Only the previous fingerprint is
            // retained so a fresh return to an earlier page remains possible.
            val screen=packet.getJSONObject("screen")
            val app=screen.get("app") as String
            if(resume)check(seq==sequence+1 && app==lastApp)
            val bytes=(screen.get("image") as String).toByteArray(Charsets.US_ASCII)
            val digest=try { java.security.MessageDigest.getInstance("SHA-256").digest(bytes) }
                finally { bytes.fill(0) }
            val freshReturn=seq==returnSeq && at>returnAfter && app==lastApp
            val same=last?.contentEquals(digest)==true
            if(same && !freshReturn && !resume) {
                digest.fill(0)
                error("Repeated image")
            }
            if(!same || freshReturn)resumeAfter169=-1L
            last?.fill(0)
            last=digest
            lastApp=app
            returnSeq=0
            returnAfter=-1L
            task=id
            sequence=seq
            capturedAt=at
            sending=true
            return seq
        }
        @Synchronized fun current(seq:Int)=!closed && sending && sequence==seq
        @Synchronized fun complete(seq:Int) {
            check(current(seq))
            sending=false
        }
        @Synchronized fun close() {
            closed=true
            task=null
            lastApp=null
            resumePending169=false
            resumeAfter169=-1L
            returnSeq=0
            returnAfter=-1L
            last?.fill(0)
            last=null
        }
    }

    fun publicApp(app:String)=dynamic.matches("app_"+app) &&
        LocalFrame106.publicText(app.substringAfter('_').replace('_',' '))

    fun imageShape(app:String,data:String,ops:List<String>,nodes:Int,gesture127:Boolean=false):Boolean {
        if(!publicApp(app))return false
        if(gesture127) {
            if(nodes!=0)return false
            if(data.isEmpty())return ops==listOf("vision") || ops==listOf("read_local","vision")
            if(ops!=GESTURES127)return false
        } else {
            if(data.isEmpty())return ops==listOf("vision") && nodes in 0..160
            if(nodes!=0 || ops !in listOf(emptyList<String>(),listOf("read_chart")))return false
        }
        return jpeg(data)
    }

    private fun jpeg(data:String):Boolean {
        if(data.length !in 8..320_000 || !data.startsWith("/9j/"))return false
        val jpeg=try { java.util.Base64.getDecoder().decode(data) }catch(_:IllegalArgumentException){return false}
        return try {
            jpeg.size in 4..240_000 && jpeg[jpeg.lastIndex-1]==(-1).toByte() &&
                jpeg.last()==(-39).toByte() && java.util.Base64.getEncoder().encodeToString(jpeg)==data
        }finally{jpeg.fill(0)}
    }

    // A revocation burns this socket, including any queued pre-roll. A later
    // consent requires another foreground session and a new recorder.
    class Microphone(private val valid:(()->Boolean)?) {
        @Volatile var revoked=false
            private set
        fun permitted():Boolean {
            if(!revoked && !active(valid))revoked=true
            return !revoked
        }
        fun headers(recipient:Recipient70,scribe:Boolean,navigation:Boolean=false):Map<String,String> {
            require(scribe && permitted())
            return buildMap {
                putAll(OwnerProtocol106.headers(recipient))
                put("X-Mila-Features-Client","101")
                put("X-Mila-Voice","stt101")
                // Scheduling hint only. The existing ready and consent checks still apply.
                if(navigation)put("X-AccessOS-Listen","181")
            }
        }
    }

    fun headers(recipient:Recipient70):Map<String,String> {
        require(recipient.openai101)
        return mapOf("X-Mila-Owner" to VERSION,"X-Mila-Client" to "96","X-Mila-Agent" to "70",
            "X-Mila-Recipient" to recipient.wire)
    }

    fun accepts(recipient:Recipient70,pairing:Boolean,initial:Boolean,offered:Boolean,
                header:(String)->String?):Boolean {
        if(!recipient.openai101 || header("X-Mila-Recipient")!=recipient.wire ||
            header("X-Mila-Access")!=Access96.OWNER.wire || header("X-Mila-Owner")!=VERSION ||
            excluded.any { header("X-Mila-"+it)!=null })return false
        if(pairing && initial || header("X-Mila-Identity")!=(if(pairing)"90" else null) ||
            header("X-Mila-Orchestration")!=(if(initial)"71" else null))return false
        val plan=header("X-Mila-Planning")
        return plan==null || initial && offered && plan=="104"
    }

    // Bound the bytes of this task's alias offer, not the number of installed apps.
    // The UTF-8 names use an alphabet that never needs JSON escaping. Keep
    // both guards identical to the authenticated OWNER106 endpoint.
    fun fits158(tools:List<String>)=tools.size<=128 &&
        tools.sumOf { it.toByteArray(Charsets.UTF_8).size+3 }<=3072

    // Local catalog membership cannot grant a tool to a task. The transport
    // ceiling applies to the actual subset on every request.
    fun catalog167(tools:List<String>)=tools.isNotEmpty() && tools.distinct().size==tools.size &&
        tools.all { it=="app_clock" || dynamic.matches(it) }

    fun apps(tools:List<String>)=fits158(tools) && catalog167(tools)

    private fun initialOffer(tools:List<String>)=tools.count { it=="control61" }==1 &&
        apps(tools.filterNot { it=="control61" })

    fun localRead(access:Access96,owner106:Boolean,recipient:Recipient70)=recipient.openai101 &&
        (access==Access96.DEV || access==Access96.OWNER && owner106)
    fun localEcho(offered:Boolean,returned:String?)=returned==(if(offered)VERSION else null)

    fun localOffer(packet:JSONObject):Boolean {
        val screen=packet.optJSONObject("screen") ?: return false
        val ops=screen.optJSONArray("ops") ?: return false
        if((0 until ops.length()).none { ops.get(it)=="read_local" })return false
        val phase=screen.getJSONObject("phase")
        require(dynamic.matches("app_"+screen.getString("app")) && screen.get("image")=="" &&
            screen.get("dialog")==false && phase.get("next")=="" && !phase.has("defer") &&
            !phase.has("ready163") && !phase.has("split104"))
        return true
    }

    fun start(tools:List<String>,turn:Turn71?):Boolean {
        if(turn==null || turn.sequence!=0 || turn.follow!=null || turn.memory81 ||
            turn.selection93!=null || turn.lookupOnly81 || turn.targets.isNotEmpty() || turn.topics.isNotEmpty())return false
        return tools.isEmpty() || initialOffer(tools)
    }

    fun voices(ids:List<String>,external:Boolean)=ids==listOf("local") || external && "local" in ids &&
        ids.distinct().size==ids.size && ids.all { it=="local" || it in MilaVoices.voiceIds }

    // Only the envelope is checked here. Scope61 must still validate every
    // goal, dependency and grant before launching the first application.
    fun frame(frame:MilaFrame,tools:List<String>,voices:List<String>,planned:Boolean,
              tools172:OwnerTools172?=null):Boolean {
        if(frame.type=="done")return true
        if(frame.type=="navigate")return initialOffer(tools) &&
            ("app_"+frame.value.substringBefore('|')) in tools && ('|' in frame.value)==planned
        if(planned)return false
        if(tools172?.accepts(frame)==true)return frame.type!=OwnerTools172.ASK || tools.isEmpty()
        if(frame.type=="voice")return voices.size>1 && frame.value in voices
        return Owner105.frame(frame)
    }

    /** Wire60 and Voice61Turn are the only screen envelopes for this pairing.
     * The caller's live guard also checks the exact grants and observation. */
    fun controlsOffer(packet:JSONObject):Boolean {
        val nodes=packet.optJSONObject("screen")?.optJSONArray("nodes") ?: return false
        return (0 until nodes.length()).any { i ->
            val ops=nodes.getJSONObject(i).getJSONArray("ops")
            (0 until ops.length()).any { j -> ops.getString(j) in setOf("toggle","progress") }
        }
    }

    // The pair offers a consent question, never a pixel or an Android operation.
    // OWNER needs an active image lease. DEV retains its separate local envelope.
    fun choiceShape125(app:String,ops:List<String>,planned:Boolean,image:Boolean,devLocal:Boolean,
                       data:String,nodes:Int):Boolean =
        image!=devLocal && !planned && data.isEmpty() && nodes in 0..1 &&
            ops==listOf("read_local","vision") && publicApp(app)

    fun checkChoice125(screen:JSONObject,goal:String,planned:Boolean,image:Boolean,devLocal:Boolean) {
        val phase=screen.getJSONObject("phase")
        val nodes=screen.getJSONArray("nodes")
        val ops=screen.getJSONArray("ops")
        require(screen.length()==7 && screen.get("dialog")==false && phase.length()==2 &&
            phase.get("next")=="" && phase.getJSONArray("context").length()==0 &&
            screen.getJSONArray("trail").length()==0 && goal.isNotBlank() && LocalFrame106.publicText(goal) &&
            choiceShape125(screen.get("app") as String,List(ops.length()){ops.get(it) as String},
                planned,image,devLocal,screen.get("image") as String,nodes.length()))
        if(nodes.length()==0)return
        val n=nodes.getJSONObject(0)
        val b=n.getJSONArray("box")
        require(n.length()==6 && n.get("role")=="ImageView" && n.get("text")=="" &&
            (n.get("id") as String).matches(Regex("n[0-9]{2,3}")) &&
            (n.get("state") as String) in setOf("","focused","heading","focused heading") &&
            n.getJSONArray("ops").length()==0 && b.length()==4 &&
            HandsPolicy60.clear(Box60(b.get(0) as Int,b.get(1) as Int,b.get(2) as Int,b.get(3) as Int),
                Box60(0,0,1000,1000),emptyList()))
    }

    // Both the consent question and its subsequent frame stay on an empty
    // canvas. Neither step can inherit a plan, a node or a previous action.
    fun checkGesture127(screen:JSONObject) {
        val phase=screen.getJSONObject("phase")
        val offered=screen.getJSONArray("ops")
        require(screen.length()==7 && screen.get("dialog")==false && phase.length()==2 &&
            phase.get("next")=="" && phase.getJSONArray("context").length()==0 &&
            screen.getJSONArray("trail").length()==0 &&
            imageShape(screen.get("app") as String,screen.get("image") as String,
                List(offered.length()){ offered.get(it) as String },
                screen.getJSONArray("nodes").length(),gesture127=true))
    }

    private val unsafe129=Regex("""[\p{Cc}\p{Cf}\p{Zl}\p{Zp}\p{Cs}]""")
    fun public129(value:String)=!unsafe129.containsMatchIn(value) && LocalFrame106.publicText(value)

    const val SEARCH176="write_only_176"
    const val RETRY176="write_only_176_retry"
    const val SEARCH_LABEL176="Wyszukaj"

    internal fun search176(screen:JSONObject):Boolean {
        val nodes=screen.getJSONArray("nodes")
        return (0 until nodes.length()).any { nodes.getJSONObject(it).optString("state").startsWith(SEARCH176) }
    }

    // The operator sees an opaque ID, never the hint, the current query or
    // the field's location. A correction is possible only after a prior step.
    internal fun checkSearch176(screen:JSONObject,allowRetry:Boolean) {
        val phase=screen.getJSONObject("phase")
        val nodes=screen.getJSONArray("nodes")
        require(screen.length()==7 && publicApp(screen.get("app") as String) && screen.get("dialog")==false &&
            screen.get("image")=="" && screen.getJSONArray("ops").length()==0 &&
            screen.getJSONArray("trail").length()==0 && phase.length()==2 && phase.get("next")=="" &&
            phase.getJSONArray("context").length()==0 && nodes.length()==1)
        val node=nodes.getJSONObject(0)
        val ops=node.getJSONArray("ops")
        val region=node.getJSONArray("box")
        require(node.length()==6 && node149.matches(node.get("id") as String) &&
            node.get("role")=="SearchField" && node.get("text")==SEARCH_LABEL176 &&
            (node.get("state")==SEARCH176 || allowRetry && node.get("state")==RETRY176) &&
            ops.length()==1 && ops.get(0)=="set_text" &&
            region.length()==4 && (0..3).all { region.get(it)==(if(it<2)0 else 1000) })
    }

    // The catalog can contain other apps. Only the single selected public app
    // may supply labels, and only the second screen can include a correction.
    // A native read carries structured labels only, never pixels. Check credentials
    // and personal identifiers independently of the image surface classifier.
    fun readLabel129(value:String)=!unsafe129.containsMatchIn(value) &&
        !Mask62.forbidden(value) && !Mask62.risk(value) && !VoicePrivacy96.secret(value)

    private fun checkRead129(screen:JSONObject,app:String,sequence:Int) {
        val phase=screen.getJSONObject("phase")
        val context=phase.getJSONArray("context")
        val nodes=screen.getJSONArray("nodes")
        require(publicApp(app) && sequence in 1..2 && phase.length()==2 && phase.get("next")=="" &&
            context.length()==sequence-1 && screen.get("image")=="" && screen.getJSONArray("ops").length()==0 &&
            screen.getJSONArray("trail").length()==0 && nodes.length() in 1..160)
        if(sequence==2) {
            val prefix="Korekta użytkownika: "
            val line=context.get(0) as String
            val correction=line.removePrefix(prefix)
            require(line.startsWith(prefix) && correction.isNotBlank() && correction.length<=135 && public129(correction))
        }
        val ids=mutableSetOf<String>()
        val idPattern=Regex("n[0-9]{2,3}")
        for(i in 0 until nodes.length()) {
            val node=nodes.getJSONObject(i)
            val id=node.get("id") as String
            val role=node.get("role") as String
            val text=node.get("text") as String
            val state=node.get("state") as String
            val box=node.getJSONArray("box")
            require(node.length()==6 && idPattern.matches(id) && ids.add(id) && node.getJSONArray("ops").length()==0 &&
                role.isNotBlank() && role.length<=60 && text.length<=300 && state.length<=120 &&
                !role.endsWith("EditText") && role!="SearchField" && !state.startsWith("write_only") &&
                state.split(' ').none { it=="editable" || it=="masked" } &&
                readLabel129("$role $text $state") && box.length()==4 &&
                HandsPolicy60.clear(Box60(box.get(0) as Int,box.get(1) as Int,box.get(2) as Int,box.get(3) as Int),
                    Box60(0,0,1000,1000),emptyList()))
        }
    }

    private val native149=setOf("click","up","down","left","right")
    private val webLabels175=setOf("View","TextView","ImageView","FrameLayout","RelativeLayout","LinearLayout","GridView")

    // Called only for a projection with an active web host. A passive host
    // (including an existing, separately approved tab group) keeps its contract.
    internal fun webProjection175(nodes:List<Item60>):Boolean {
        val host=nodes.singleOrNull { it.role=="WebView" } ?: return false
        return host.state.isEmpty() && host.ops in listOf(listOf("up"),listOf("down"),listOf("up","down")) &&
            nodes.all { it===host || it.role in webLabels175 && it.ops.isEmpty() && PublicNumbers149.plainState(it.state) }
    }

    private val prefix174=setOf("wait","back","read_chart")
    private val global149=prefix174+"tap"+PIXELS174

    // The full ordered suffix is the opt-in. No subset, tap selector or
    // arbitrary reordering may turn an ordinary image read into a gesture.
    internal fun pixels174(ops:List<String>):Boolean {
        if(ops.none { it in PIXELS174 })return false
        val prefix=ops.dropLast(PIXELS174.size)
        require(ops.takeLast(PIXELS174.size)==PIXELS174 && prefix.distinct()==prefix &&
            prefix.all { it in prefix174 })
        return true
    }

    internal fun pixels174(screen:JSONObject):Boolean {
        val ops=screen.getJSONArray("ops")
        return pixels174(List(ops.length()){ops.get(it) as String})
    }
    private val node149=Regex("n[0-9]{2,3}")
    private val controls149=setOf("searchfield","switch","checkbox","togglebutton","radiobutton","seekbar",
        "slider","spinner","numberpicker","ocr")
    private val account149=Regex("telefon|phone|contact|adres|payment|portfel|wallet|biometr|fingerprint|login|logon|"+
        "sign(?:in|on)|faceid|faceunlock|odcisk|username|nazwauzytkownika|twofactor|onetimecode")
    private val separators149=Regex("""[^\p{L}\p{N}]+""")

    private fun public149(value:String,document:Boolean=false):Boolean {
        val folded=java.text.Normalizer.normalize(value,java.text.Normalizer.Form.NFKD).lowercase().replace('ł','l')
        return !unsafe129.containsMatchIn(value) && LocalFrame106.publicText(value,document) && !account149.containsMatchIn(folded.replace(separators149,""))
    }

    private fun strings149(array:org.json.JSONArray,allowed:Set<String>):Set<String> {
        require(array.length()<=allowed.size)
        val result=linkedSetOf<String>()
        for(i in 0 until array.length()) {
            val op=array.get(i) as String
            require(op in allowed && result.add(op))
        }
        return result
    }

    // Validate the actual wire projection, including the case where the public
    // frame has no accessible nodes. Native actions must always name a node.
    fun hybridShape(screen:JSONObject):Boolean=runCatching {
        val app=screen.get("app") as String
        require(screen.length()==7 && screen.get("dialog")==false && publicApp(app) && public149(app.substringAfter('_')))
        val phase=screen.getJSONObject("phase")
        val context=phase.getJSONArray("context")
        val next=phase.get("next") as String
        val ops=strings149(screen.getJSONArray("ops"),global149)
        val pixels=pixels174(ops.toList())
        require(phase.length()==2 && context.length()<=6 && (next.isEmpty() || next=="clock" || publicApp(next)) &&
            ("read_chart" !in ops || next.isEmpty() && context.length()==0))
        for(i in 0 until context.length()) {
            val value=context.get(i) as String
            require(value.length<=(if(i==0)320 else 512) && public149(value))
        }
        val trail=screen.getJSONArray("trail")
        if(pixels)require(next.isEmpty() && context.length()==0 && trail.length()==0)
        require(trail.length()<=8)
        for(i in 0 until trail.length()) {
            val value=trail.get(i) as String
            require(value.length<=160 && public149(value))
        }
        val nodes=screen.getJSONArray("nodes")
        require(nodes.length()<=160 && nodes.toString().length<=23_500)
        val ids=mutableSetOf<String>()
        val projected=mutableListOf<Item60>()
        var measured=false
        var sensitive=false
        var clickable=false
        val reading=(0 until nodes.length()).any { i ->
            val n=nodes.getJSONObject(i)
            n.getString("role")=="WebView" && n.getJSONArray("ops").length()>0
        }
        for(i in 0 until nodes.length()) {
            val n=nodes.getJSONObject(i)
            val id=n.get("id") as String
            val role=n.get("role") as String
            val text=n.get("text") as String
            val state=n.get("state") as String
            val box=n.getJSONArray("box")
            val actions=strings149(n.getJSONArray("ops"),native149)
            if(pixels)require(actions.isEmpty() && !role.endsWith("WebView",true))
            if("click" in actions)clickable=true
            require(n.length()==6 && node149.matches(id) && ids.add(id) &&
                role.isNotBlank() && role!="LocalText" && role.length<=60 && text.length<=300 && state.length<=120 &&
                role.substringAfterLast('.').lowercase() !in controls149 && !role.endsWith("EditText",true) &&
                (!role.endsWith("WebView",true) || "tap" !in ops) &&
                !state.startsWith("write_only") && state.split(' ').none { it=="editable" || it=="masked" ||
                    it.startsWith("checked=") || it.startsWith("range=") } &&
                public149("$role $state") && box.length()==4)
            val bounds=Box60(box.get(0) as Int,box.get(1) as Int,box.get(2) as Int,box.get(3) as Int)
            require(HandsPolicy60.clear(bounds,Box60(0,0,1000,1000),emptyList()))
            when(PublicNumbers149.windowKind157(text)) {
                PublicNumbers149.Kind.ORDINARY -> require(public149("$role $text $state",reading))
                PublicNumbers149.Kind.QUANTITY -> {
                    require(actions.isEmpty() && PublicNumbers149.plainState(state) && !unsafe129.containsMatchIn(text))
                    measured=true
                }
                else -> return false
            }
            measured=measured || ImageGate104.numericContext160(text,true)
            val item=Item60(id,text,role,state,bounds,actions.toList())
            projected.add(item)
            sensitive=sensitive || PublicNumbers149.sensitiveContext(item)
        }
        if(projected.any { it.role.endsWith("WebView",true) && it.ops.isNotEmpty() })
            require(!app.contains("webview",ignoreCase=true) && webProjection175(projected))
        require(!measured || !sensitive)
        require("tap" !in ops || clickable)
        jpeg(screen.get("image") as String)
    }.getOrDefault(false)

    fun objective163(value:String) = value.length in 1..160 && Values96.safeGoal(value) &&
        public129(value) && !PublicNumbers149.identifying157(value) && !Visual61.risky(value)

    // Both outgoing checks have the task's app list. On return the exact
    // screen that crossed the wire binds each temporary ID to one app.
    fun ready163(screen:JSONObject,tools:List<String>?):Map<String,String> {
        require(screen.get("dialog")==false && screen.get("image")=="")
        val ops=screen.getJSONArray("ops")
        require((0 until ops.length()).none { ops.get(it)=="read_local" })
        val phase=screen.getJSONObject("phase")
        require(!phase.has("defer") && phase.length()==(if(phase.has("split104"))4 else 3) &&
            (!phase.has("split104") || phase.get("split104")==true))
        val context=phase.getJSONArray("context")
        require(context.length() in 1..6 && (context.get(0) as String).isNotBlank())
        for(i in 0 until context.length()) {
            val text=context.get(i) as String
            require(text.length<=(if(i==0)320 else 512) && public129(text))
        }
        fun allowed(app:String)=(app in Apps60.packages || publicApp(app)) &&
            (tools==null || "app_"+app in tools)
        require(allowed(screen.get("app") as String) && allowed(phase.get("next") as String))
        val ready=phase.getJSONArray("ready163")
        require(ready.length() in 1..19)
        val offered=mutableMapOf<String,String>()
        for(i in 0 until ready.length()) {
            val option=ready.getJSONObject(i)
            val id=option.get("id") as String
            val app=option.get("app") as String
            require(option.length()==3 && id=="r"+(i+1) && allowed(app) &&
                objective163(option.get("objective") as String))
            offered[id]=app
        }
        return offered
    }

    fun checkRevoke172(packet:JSONObject) {
        checkScreen(packet,false,null)
        val screen=packet.getJSONObject("screen")
        val text=packet.getString("text")
        require(text.isNotBlank() && text.length<=500 && screen.opt("interrupt")==true &&
            screen.opt("pending")==false && !screen.has("overlap"))
    }

    fun checkScreen(packet:JSONObject,planned:Boolean,progress:String?,image:Boolean=false,devLocal:Boolean=false,
                    gesture127:Boolean=false,read129:Boolean=false,hybrid149:Boolean=false,choices163:Boolean=false) {
        require(!hybrid149 || image && !devLocal && !gesture127 && !read129)
        require(!gesture127 || image && !devLocal && !planned)
        require(packet.length()==5 && !VoicePrivacy96.secret(packet.get("text") as String) &&
            packet.getJSONArray("history").length()==0)
        if(read129) {
            val goal=packet.get("text") as String
            require(!planned && !devLocal && !image && !gesture127 && goal.isNotBlank() && goal.length<=500 && public129(goal))
        }
        val voices=packet.getJSONArray("voices")
        require(voices.length()==1 && voices.get(0)=="local")
        val task=packet.getJSONObject("task")
        require(task.length()==3 && (task.get("id") as String).matches(Regex("[a-f0-9]{32}")))
        val sequence=task.get("seq") as Int
        val names=task.getJSONArray("tools")
        val tools=List(names.length()){ names.get(it) as String }
        val screen=packet.getJSONObject("screen")
        if(screen.opt("interrupt")==true) {
            val overlap=screen.opt("overlap")==true
            val pending=screen.get("pending") as Boolean
            val paused=screen.get("paused") as Boolean
            require(!image && !planned && progress==null && tools==listOf("voice61") && sequence in 1..8 &&
                screen.length()==(if(overlap)4 else 3) && !(pending && paused) && (!overlap || paused))
            if(read129)require(sequence==1 && !overlap && !pending && !paused)
            return
        }
        require(sequence in 1..80 && apps(tools) && screen.length()==7 && screen.get("dialog")==false)
        val app=screen.get("app") as String
        require("app_"+app in tools && (app!="clock" || screen.get("image")==""))
        if(search176(screen)) {
            require(!planned && !devLocal && !image && !read129 && !gesture127 && !hybrid149 && !choices163)
            val goal=packet.get("text") as String
            require(Values96.safeGoal(goal.replace('„','"').replace('“','"').replace('”','"')) && public129(goal))
            checkSearch176(screen,allowRetry=sequence>=2)
            return
        }
        if(read129) {
            require(tools.all { it=="app_clock" || publicApp(it.removePrefix("app_")) })
            checkRead129(screen,app,sequence)
            return
        }
        val phase=screen.getJSONObject("phase")
        val next=phase.get("next") as String
        require(next.isEmpty() || planned && "app_"+next in tools)
        if(phase.has("ready163")) {
            require(choices163 && planned && !image && !devLocal && !hybrid149 && !gesture127)
            ready163(screen,tools)
        }
        if(hybrid149) {
            val goal=packet.get("text") as String
            require(goal.isNotBlank() && goal.length<=500 && public149(goal) && hybridShape(screen))
            if(pixels174(screen))require(!planned && sequence==1)
            val context=phase.getJSONArray("context")
            require(planned || context.length()==0 || (context.get(0) as String).length<=160)
            return
        }
        require(planned || !phase.has("defer") && !phase.has("split104"))
        val data=screen.get("image") as String
        val offered=screen.getJSONArray("ops")
        val ops=List(offered.length()){ offered.get(it) as String }
        require("tap_image" !in ops && "hold_image" !in ops)
        require(!devLocal || !image && "read_local" in ops)
        if(image || "read_local" in ops)require(packet.getString("text").isNotBlank())
        if(gesture127) {
            require(LocalFrame106.publicText(packet.getString("text")))
            require(sequence==(if(data.isEmpty())1 else 2))
            checkGesture127(screen)
            if("read_local" !in ops)return
        }
        if("read_local" in ops) {
            require(localOffer(packet))
            if(image || ops.size!=1)checkChoice125(screen,packet.get("text") as String,planned,image,devLocal)
            return
        }
        require(image==(data.isNotEmpty() || "vision" in ops))
        if(image){
            val nodes=screen.getJSONArray("nodes")
            require(next.isEmpty() && !phase.has("defer") && !phase.has("split104") &&
                screen.getJSONArray("trail").length()==0 && imageShape(app,data,ops,nodes.length()) &&
                LocalFrame106.publicText(packet.getString("text")))
            val context=phase.getJSONArray("context")
            require(("read_chart" !in ops || context.length()==0) &&
                (0 until context.length()).all { LocalFrame106.publicText(context.get(it) as String) })
            for(i in 0 until nodes.length()){
                val n=nodes.getJSONObject(i)
                require(n.getJSONArray("ops").length()==0 &&
                    listOf("role","text","state").all { LocalFrame106.publicText(n.get(it) as String) })
            }
        }
    }
}
