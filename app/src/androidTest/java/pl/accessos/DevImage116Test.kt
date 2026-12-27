package pl.accessos

import android.os.SystemClock
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/** Run with PilotChecks on mobileQa for real Android JSON and uptime. No sockets. */
class DevImage116Test {
    private val policy = Recipient70.parse("c3b468c883a1c9e464b1d9294edb958e415442372509f2bca9a4ed300b47f7f4.T3BlbkFJ.Z2xvYmFsbnk")
    private val profile = MilaProfile(BuildConfig.MILA_ORIGIN, "A".repeat(43), false,
        processor = policy, identityServer90 = true, access96 = Access96.DEV)
    private val grant = Grant61("org.example.canvas", "signed", 1, "Plansza", Access61.VISUAL)
    private val view = View60(grant.pkg, 2, 4, 400, 200, listOf(
        Item60("n01", "Mapa", "TextView", "", Box60(20, 20, 180, 60), emptyList())))
    private val task = Task50("Odczytaj wskazanie.", listOf("app_" + grant.alias, "control61")).apply {
        supports63 = true
        supports70 = true
        acceptControl101(SystemClock.elapsedRealtime())
    }
    private val scope = Scope61.parse(grant.alias, task, mapOf(grant.alias to grant))
    private val runtime = Runtime60(control101 = scope.control101, now = SystemClock::elapsedRealtime)
    private var allowed = true
    private var revokeOnWrite = false
    private var opened = 0
    private var replies = 0
    private var streams = 0
    private val writes = mutableListOf<Int>()
    private fun transport(responseHeaders:Map<String,String> = emptyMap(), op:String="abort") = object : HttpURLConnection(URL("https://example.invalid/")) {
        override fun connect() = error("No real transport")
        override fun disconnect() {}
        override fun usingProxy() = false
        override fun getOutputStream() = object : OutputStream() {
            override fun write(b: Int) = error("Expected a bounded frame write")
            override fun write(bytes: ByteArray, offset: Int, length: Int) {
                writes += length
                if (revokeOnWrite) allowed = false
            }
        }
        override fun getResponseCode(): Int { replies++; return 200 }
        override fun getHeaderField(name: String?) = when (name) {
            "X-Mila-Control" -> "62"
            "X-Mila-Features" -> "control63"
            "X-Mila-Agent" -> "70"
            "X-Mila-Features-Server" -> "101"
            else -> name?.let { responseHeaders[it] }
        }
        override fun getContentType() = "application/x-ndjson"
        override fun getInputStream():java.io.InputStream {
            streams++
            return """{"type":"step","step":"{\"op\":\"$op\"}"}
{"type":"done"}
""".byteInputStream()
        }
    }
    private val connection = transport()
    private val client = MilaClient(profile) { path ->
        opened++
        assertEquals("/v2/agent", path)
        connection
    }

    private fun ownerRead(caption:Boolean, echo:String?, scribe:Boolean=true, localEcho:Boolean=true):String {
        val app=grant.copy(mode=Access61.READ)
        val blank=view.copy(items=emptyList())
        val route=Scope61.parse(app.alias,task,mapOf(app.alias to app))
        assertTrue(route.observe(app.alias,blank,runtime))
        assertTrue(runtime.offerLocal106(Access96.OWNER,blank,task.goal){true})
        val body=Wire60.packet(task,1,app.alias,blank,emptyList(),null,app,
            route.phase("",runtime),available=setOf("read_local"),localRead106=true)
        assertEquals("",body.getJSONObject("screen").getString("image"))
        val owner=MilaProfile(BuildConfig.MILA_ORIGIN,"A".repeat(43),false,scribe=scribe,processor=policy,
            orchestration71=true,identityServer90=true,access96=Access96.OWNER,owner106=true)
        val headers=mutableMapOf("X-Mila-Owner" to "106","X-Mila-Access" to "owner","X-Mila-Recipient" to policy.wire)
        if(localEcho)headers["X-Mila-Local-Read"]="106"
        if(echo!=null)headers["X-Mila-Caption"]=echo
        val stub=transport(headers,"read_local")
        val ownerClient=MilaClient(owner) { path ->
            opened++
            assertEquals("/v2/agent",path)
            stub
        }.apply { ownerValid105={allowed}; voiceCaption123=caption }
        try {
            return ownerClient.next60(body)
        } finally {
            if(opened>0) {
                assertEquals("106",stub.getRequestProperty("X-Mila-Owner"))
                assertEquals("106",stub.getRequestProperty("X-Mila-Local-Read"))
                assertEquals(if(caption)"123" else null,stub.getRequestProperty("X-Mila-Caption"))
                for(name in listOf("Image","Vision","Voice","Controls","Planning"))
                    assertNull(stub.getRequestProperty("X-Mila-"+name))
            }
        }
    }

    @Test fun ownerVoiceCaptionRequiresBothEchoes() {
        assertEquals("""{"op":"read_local"}""",ownerRead(true,"123"))
        assertEquals(1,opened)
        assertEquals(1,replies)
        assertEquals(1,writes.size)
        assertEquals(1,streams)
    }

    @Test fun ordinaryOwnerReadRequiresNoCaption() {
        assertEquals("""{"op":"read_local"}""",ownerRead(false,null))
        assertEquals(1,streams)
    }

    @Test fun missingCaptionEchoIsRejected() = rejectEcho(true,null)
    @Test fun wrongCaptionEchoIsRejected() = rejectEcho(true,"122")
    @Test fun unsolicitedCaptionEchoIsRejected() = rejectEcho(false,"123")
    @Test fun captionCannotReplaceLocalReadEcho() = rejectEcho(true,"123",localEcho=false)

    private fun rejectEcho(caption:Boolean,echo:String?,localEcho:Boolean=true) {
        val failure=runCatching { ownerRead(caption,echo,localEcho=localEcho) }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
        assertEquals(1,opened)
        assertEquals(1,replies)
        assertEquals(0,streams)
    }

    @Test fun captionWithoutScribeIsRejectedBeforeTransport() {
        assertTrue(runCatching { ownerRead(true,"123",scribe=false) }.exceptionOrNull() is IllegalArgumentException)
        assertEquals(0,opened)
        assertTrue(writes.isEmpty())
    }

    @Test fun noImageChoiceNeedsSeparateConsentAndNeverAcceptsADirectTap(){
        val blank=view.copy(items=emptyList())
        assertTrue(scope.observe(grant.alias,blank,runtime))
        assertTrue(runtime.offerLocal106(Access96.DEV,blank,task.goal){true})
        val ops=runtime.availableOps(blank,linkedSetOf("read_local","vision"))
        assertEquals(2,ops.size)
        val packet=Wire60.packet(task,1,grant.alias,blank,emptyList(),null,grant,
            scope.phase("",runtime),available=ops,localRead106=true)
        OwnerProtocol106.checkScreen(packet,false,null,devLocal=true)
        assertTrue(runCatching { OwnerProtocol106.checkScreen(packet,false,null) }.isFailure)
        val screen=packet.getJSONObject("screen")
        assertEquals("",screen.getString("image"))
        fun choose(op:String)=Wire60.authorized("""{"op":"$op"}""",blank,screen,localGoal106=task.goal)
        assertEquals(Move60("read_local"),choose("read_local"))
        assertEquals(Move60("vision"),choose("vision"))
        assertTrue(runCatching { choose("tap") }.isFailure)
    }

    @Test fun devMixedLocalOfferBindsBothNodes() = mixedLocal(Access96.DEV,grant)

    @Test fun ownerMixedLocalOfferBindsBothNodes() = mixedLocal(Access96.OWNER,grant.copy(mode=Access61.READ))

    private fun mixedLocal(access:Access96,app:Grant61) {
        val mixed=view.copy(items=listOf(
            Item60("n01","","ImageView","",Box60(20,70,380,180),emptyList()),
            Item60("n02","Widok ogrodu","TextView","",Box60(20,10,380,50),emptyList())))
        val route=Scope61.parse(app.alias,task,mapOf(app.alias to app))
        val run=Runtime60(control101=route.control101,now=SystemClock::elapsedRealtime)
        assertTrue(route.observe(app.alias,mixed,run))
        assertTrue(run.offerLocal106(access,mixed,task.goal){true})
        fun packet(ops:Set<String>)=Wire60.packet(task,1,app.alias,mixed,emptyList(),null,app,
            route.phase("",run),available=ops,localRead106=true)
        val body=packet(setOf("read_local"))
        OwnerProtocol106.checkScreen(body,false,null,devLocal=access==Access96.DEV)
        val screen=body.getJSONObject("screen")
        assertEquals("",screen.getString("image"))
        assertEquals("""["read_local"]""",screen.getJSONArray("ops").toString())
        val nodes=screen.getJSONArray("nodes")
        assertEquals(2,nodes.length())
        for(i in 0..1) assertEquals(0,nodes.getJSONObject(i).getJSONArray("ops").length())
        fun choose(reply:String)=Wire60.authorized(reply,mixed,screen,localGoal106=task.goal)
        val read="""{"op":"read_local","id":"n01"}"""
        val title="""{"op":"done","id":"n02"}"""
        assertEquals(Move60("read_local","n01"),choose(read))
        assertEquals(Move60("done","n02"),choose(title))
        assertEquals(Move60("abort"),choose("""{"op":"abort"}"""))
        for(reply in listOf("""{"op":"vision"}""","""{"op":"read_local"}""","""{"op":"read_local","id":"n02"}""",
            """{"op":"done","id":"n01"}""","""{"op":"click","id":"n02"}""","""{"op":"tap"}"""))
            assertTrue(reply,runCatching { choose(reply) }.isFailure)
        assertTrue(runCatching { packet(linkedSetOf("read_local","vision")) }.isFailure)
        val caption=(0..1).map { nodes.getJSONObject(it) }.single { it.getString("id")=="n02" }
        caption.put("text","Inny tytuł")
        assertTrue(runCatching { choose(title) }.isFailure)
        assertTrue(runCatching { choose(read) }.isFailure)
        caption.put("text","Widok ogrodu")
        (0..1).map { nodes.getJSONObject(it) }.single { it.getString("id")=="n01" }.put("id","n03")
        assertTrue(runCatching { choose(read) }.isFailure)
        assertTrue(runCatching { choose(title) }.isFailure)
        assertEquals(0,opened)
    }

    // A single, unplanned VISUAL step after a synthetic image request.
    private fun packet(): Pair<org.json.JSONObject, Long> {
        assertNull(scope.planner)
        assertNotNull(scope.control101)
        assertTrue(ImageGate104.eligible(Access96.DEV, grant, view))
        assertTrue(scope.observe(grant.alias, view, runtime))
        assertFalse(runtime.offerLocal106(Access96.DEV, view, task.goal) { true })
        assertTrue(runtime.allows(view, Move60("vision")))
        runtime.sent(view, Move60("vision"))
        assertTrue(scope.observe(grant.alias, view, runtime))
        val jpeg = ByteArray(60_000).apply {
            this[0] = -1
            this[1] = -40
            this[lastIndex-1] = -1
            this[lastIndex] = -39
        }
        val photo = Photo60(view, jpeg, Ground60.stamp(jpeg), SystemClock.uptimeMillis())
        val body = Wire60.packet(task, 2, grant.alias, view, runtime.history(), photo, grant,
            scope.phase("", runtime), available = runtime.availableOps(view, setOf("read_chart")))
        assertTrue(body.getJSONObject("screen").getString("image").length > 65_536)
        return body to photo.capturedAt
    }

    @Test fun noImagePermissionOrPlannedStepNeverOpensTransport() {
        val (body, at) = packet()
        fun denied(expected: Class<out Exception> = IllegalArgumentException::class.java, send: () -> String) {
            assertTrue(expected.isInstance(runCatching(send).exceptionOrNull()))
            assertEquals(0, opened)
        }
        denied { client.next60(body, imageCapturedAt106 = at) }
        denied { client.next60(body, devFrame = { true }) }
        denied(IllegalStateException::class.java) { client.next60(body, imageCapturedAt106 = at, devFrame = { false }) }
        denied(IllegalStateException::class.java) { client.next60(body, imageCapturedAt106 = at - 2_501L, devFrame = { true }) }
        denied { client.next60(body, imageCapturedAt106 = at, ownerImage106 = { true }) }
        client.plannedStep104 = true
        denied { client.next60(body, runtime.progress70(1, 0), imageCapturedAt106 = at, devFrame = { true }) }
    }

    @Test fun revocationInFirstWriteBlocksSecondChunkAndResponse() {
        val (body, at) = packet()
        revokeOnWrite = true
        val result = runCatching {
            client.next60(body, runtime.progress70(1, 0), imageCapturedAt106 = at, devFrame = { allowed })
        }
        assertTrue(result.exceptionOrNull() is IllegalStateException)
        assertFalse(allowed)
        assertEquals(1, opened)
        assertEquals(listOf(32_768), writes)
        assertEquals(0, replies)
    }

    @Test fun liveDevGrantWritesEveryChunkWithoutOwnerOrPlanningHeaders() {
        val (body, at) = packet()
        val reply = client.next60(body, runtime.progress70(1, 0), imageCapturedAt106 = at, devFrame = { allowed })
        assertEquals("""{"op":"abort"}""", reply)
        assertEquals(1, opened)
        assertEquals(1, replies)
        assertEquals(body.toString().toByteArray().size, writes.sum())
        assertTrue(writes.all { it in 1..32_768 })
        assertEquals("1", connection.getRequestProperty("X-Mila-Vision"))
        for (header in listOf("X-Mila-Owner", "X-Mila-Image", "X-Mila-Planning", "X-Mila-Local-Read"))
            assertNull(header, connection.getRequestProperty(header))
    }

    private val canvas=view.copy(items=emptyList())
    private val graphic=Item60("n01","","ImageView","",Box60(20,20,380,180),emptyList())
    private val picture=view.copy(items=listOf(graphic))
    private val echoes=mapOf("X-Mila-Local-Read" to "106","X-Mila-Image" to "106","X-Mila-Choice" to "125")

    private fun choicePacket(v:View60, local:Boolean=true, image:(()->Boolean)?={true},
                             ops:Set<String> = linkedSetOf("read_local","vision")):JSONObject {
        val app=grant.copy(mode=Access61.NAV)
        val route=Scope61.parse(app.alias,task,mapOf(app.alias to app))
        return Wire60.packet(task,1,app.alias,v,emptyList(),null,app,route.phase("",runtime),
            available=ops,localRead106=local,ownerImage106=image)
    }

    private fun choiceClient(reply:String="vision", returned:Map<String,String> = echoes):Pair<MilaClient,HttpURLConnection> {
        val owner=MilaProfile(BuildConfig.MILA_ORIGIN,"A".repeat(43),false,scribe=true,processor=policy,
            orchestration71=true,identityServer90=true,access96=Access96.OWNER,owner106=true)
        val stub=transport(mapOf("X-Mila-Owner" to "106","X-Mila-Access" to "owner",
            "X-Mila-Recipient" to policy.wire)+returned,reply)
        val ownerClient=MilaClient(owner) { path ->
            opened++
            assertEquals("/v2/agent",path)
            stub
        }.apply { ownerValid105={true} }
        return ownerClient to stub
    }

    @Test fun ownerCanChooseLocalReadOnAnEmptyCanvas() = checkChoice(canvas,"read_local")
    @Test fun ownerCanRequestVisionOnOnePassiveGraphic() = checkChoice(picture,"vision")

    private fun checkChoice(v:View60,op:String) {
        val body=choicePacket(v)
        OwnerProtocol106.checkScreen(body,false,null,image=true,devLocal=false)
        val screen=body.getJSONObject("screen")
        assertEquals("""["read_local","vision"]""",screen.getJSONArray("ops").toString())
        assertEquals("",screen.getString("image"))
        assertEquals(0,screen.getJSONArray("trail").length())
        assertEquals("",screen.getJSONObject("phase").getString("next"))
        assertEquals(0,screen.getJSONObject("phase").getJSONArray("context").length())
        assertEquals(v.items.size,screen.getJSONArray("nodes").length())
        val (owner,stub)=choiceClient(op)
        val response=owner.next60(body,ownerImage106={allowed})
        assertEquals(1,opened)
        assertEquals(1,streams)
        assertEquals("106",stub.getRequestProperty("X-Mila-Owner"))
        for((name,value) in echoes)assertEquals(name,value,stub.getRequestProperty(name))
        for(name in listOf("Vision","Caption","Controls","Planning"))assertNull(stub.getRequestProperty("X-Mila-"+name))
        fun authorize(json:String)=Wire60.authorized(json,v,screen,localGoal106=task.goal,ownerImage106=true)
        assertEquals(Move60(op),authorize(response))
        assertEquals(Move60("abort"),authorize("""{"op":"abort"}"""))
        if(v==picture)assertEquals(Move60("read_local","n01"),authorize("""{"op":"read_local","id":"n01"}"""))
        for(bad in listOf("""{"op":"tap"}""","""{"op":"done","id":"n01"}""",
            """{"op":"vision","id":"n01"}""","""{"op":"read_local","id":"n99"}"""))
            assertTrue(bad,runCatching { authorize(bad) }.isFailure)
    }

    @Test fun ownerChoiceNeedsBothPermissionsAndAnUnlabelledSurface() {
        assertTrue(runCatching { choicePacket(canvas,local=false) }.isFailure)
        assertTrue(runCatching { choicePacket(canvas,image=null) }.isFailure)
        assertTrue(runCatching { choicePacket(canvas,image={false}) }.isFailure)
        assertTrue(runCatching { choicePacket(canvas,ops=linkedSetOf("vision","read_local")) }.isFailure)
        for(items in listOf(listOf(graphic.copy(text="Mapa")),listOf(graphic.copy(ops=listOf("click"))),
            listOf(graphic.copy(box=Box60(20,70,380,180)),view.items.single().copy(id="n02"))))
            assertTrue(runCatching { choicePacket(view.copy(items=items)) }.isFailure)
        assertEquals(0,opened)
    }

    @Test fun ownerChoiceRejectsExpandedEnvelopesBeforeTransport() {
        fun reject(change:(JSONObject)->Unit) {
            val packet=choicePacket(picture)
            change(packet.getJSONObject("screen"))
            assertTrue(runCatching { choiceClient().first.next60(packet,ownerImage106={true}) }.isFailure)
            assertEquals(0,opened)
        }
        reject { it.put("image","/9j/2Q==") }
        reject { it.getJSONArray("trail").put("step") }
        reject { it.getJSONObject("phase").getJSONArray("context").put("Mapa") }
        reject { it.getJSONObject("phase").put("next",grant.alias) }
        reject { it.put("ops",JSONArray(listOf("vision","read_local"))) }
        reject { it.getJSONArray("ops").put("wait") }
        reject { it.getJSONArray("nodes").getJSONObject(0).getJSONArray("ops").put("click") }
        reject { it.getJSONArray("nodes").getJSONObject(0).put("text","Mapa") }
        reject { it.getJSONArray("nodes").getJSONObject(0).put("role","Button") }
        assertTrue(writes.isEmpty())
    }

    @Test fun ownerChoiceCannotMixPlanningOrCaptionOrLoseImageConsent() {
        val packet=choicePacket(canvas)
        fun refused(trySend:()->String) {
            assertTrue(runCatching(trySend).isFailure)
            assertEquals(0,opened)
        }
        refused { choiceClient().first.next60(choicePacket(canvas).put("text"," "),ownerImage106={true}) }
        refused { choiceClient().first.next60(packet) }
        refused { choiceClient().first.next60(packet,ownerImage106={false}) }
        refused { choiceClient().first.next60(packet,ownerImage106={true},imageCapturedAt106=SystemClock.uptimeMillis()) }
        refused { choiceClient().first.apply { plannedStep104=true }.next60(packet,ownerImage106={true}) }
        refused { choiceClient().first.apply { voiceCaption123=true }.next60(packet,ownerImage106={true}) }
        assertTrue(writes.isEmpty())
    }

    @Test fun ownerChoiceRejectsMissingOrWrongEchoBeforeReadingReply() {
        val packet=choicePacket(canvas)
        for(name in echoes.keys)for(returned in listOf(echoes-name,echoes+(name to "105"))) {
            val owner=choiceClient(returned=returned).first
            assertTrue(name,runCatching { owner.next60(packet,ownerImage106={true}) }.exceptionOrNull() is IllegalArgumentException)
        }
        assertEquals(2*echoes.size,opened)
        assertEquals(2*echoes.size,replies)
        assertEquals(0,streams)
    }

    @Test fun ordinaryOwnerReadRejectsUnsolicitedChoiceEcho() {
        val packet=choicePacket(canvas,image=null,ops=setOf("read_local"))
        val (owner,stub)=choiceClient("read_local",echoes-"X-Mila-Image")
        assertTrue(runCatching { owner.next60(packet) }.exceptionOrNull() is IllegalArgumentException)
        assertEquals("106",stub.getRequestProperty("X-Mila-Local-Read"))
        assertNull(stub.getRequestProperty("X-Mila-Choice"))
        assertNull(stub.getRequestProperty("X-Mila-Image"))
        assertEquals(1,replies)
        assertEquals(0,streams)
    }

    @Test fun ownerChoiceRevocationDuringWriteDiscardsResponse() {
        val packet=choicePacket(canvas)
        val owner=choiceClient().first
        revokeOnWrite=true
        assertTrue(runCatching { owner.next60(packet,ownerImage106={allowed}) }.exceptionOrNull() is IllegalStateException)
        assertFalse(allowed)
        assertEquals(1,writes.size)
        assertEquals(0,replies)
        assertEquals(0,streams)
    }

    private val gestureHeaders=mapOf("X-Mila-Image" to "106","X-Mila-Gesture" to "127")
    private val gestureOps=linkedSetOf("read_chart","tap","swipe_up","swipe_down","swipe_left","swipe_right","drag_slider")
    private val tap127="""{"op":"tap","value":"Mapa","box":[200,250,450,500]}"""

    private fun gesturePacket(frame:Photo60?=null,choice:Boolean=false,surface:View60=canvas,
                              gesture:Boolean=true,ops:Set<String> = when {
                                  frame!=null -> gestureOps
                                  choice -> linkedSetOf("read_local","vision")
                                  else -> setOf("vision")
                              }):JSONObject {
        val app=grant.copy(mode=Access61.NAV)
        val route=Scope61.parse(app.alias,task,mapOf(app.alias to app))
        return Wire60.packet(task,if(frame==null)1 else 2,app.alias,surface,emptyList(),frame,app,
            route.phase("",runtime),available=ops,localRead106=choice,ownerImage106={allowed},gesture127=gesture)
    }

    // Transport fixture only. No capture, gesture dispatch or real connection.
    private fun gestureFrame():Photo60 {
        val jpeg=ByteArray(60_000).apply { this[0]=-1; this[1]=-40; this[2]=-1; this[lastIndex-1]=-1; this[lastIndex]=-39 }
        val raw=Ground60.rawStamp(canvas.width,canvas.height) { _,row -> row.fill(0) }
        return Photo60(canvas,jpeg,Ground60.stamp(jpeg),SystemClock.uptimeMillis(),raw)
    }

    private val title133=Item60("n01",grant.label,"TextView","",Box60(20,8,180,32),emptyList())
    private val titled133=canvas.copy(items=listOf(title133))

    @Test fun ownerGestureKeepsTheAppTitleLocalThroughBothOffers() {
        val app=grant.copy(mode=Access61.NAV)
        val vision="""{"op":"vision"}"""
        val tap="""{"op":"tap","value":"Mapa","box":[200,500,450,750]}"""
        fun choose(body:String,screen:JSONObject,pin:Grant61?=app)=Wire60.authorized(body,titled133,screen,
            ownerImage106=true,gesture127=true,canvasGrant133=pin)
        val first=gesturePacket(surface=titled133).getJSONObject("screen")
        val second=gesturePacket(gestureFrame().copy(view=titled133),surface=titled133).getJSONObject("screen")
        for(screen in listOf(first,second)) {
            OwnerProtocol106.checkGesture127(screen)
            assertEquals(0,screen.getJSONArray("nodes").length())
            assertEquals(app.alias,screen.getString("app"))
            val reply=if(screen===first)vision else tap
            assertTrue(runCatching { choose(reply,screen,null) }.isFailure)
            val changed=JSONObject(screen.toString()).put("app",app.copy(signer="other").alias)
            assertTrue(runCatching { choose(reply,changed) }.isFailure)
        }
        assertEquals(Move60("vision"),choose(vision,first))
        assertEquals(Move60("tap",value="Mapa",box=Box60(80,100,180,150)),choose(tap,second))
        assertTrue(runCatching { choose("""{"op":"done","id":"n01"}""",first) }.isFailure)
        for(op in gestureOps-"read_chart") {
            val overTitle=JSONObject().put("op",op).put("value",grant.label)
                .put("box",JSONArray(listOf(50,40,450,160)))
            if(op=="drag_slider")overTitle.put("percent",42)
            assertTrue(op,runCatching { choose(overTitle.toString(),second) }.isFailure)
        }
    }

    @Test fun ownerTitleCannotExpandLocalReadingOrHideAChangedOffer() {
        val app=grant.copy(mode=Access61.NAV)
        val phase=scope.phase("",runtime)
        assertTrue(runCatching { gesturePacket(choice=true,surface=titled133) }.isFailure)
        val choice=gesturePacket(choice=true).getJSONObject("screen")
        assertTrue(runCatching { Wire60.authorized("""{"op":"vision"}""",titled133,choice,
            localGoal106=task.goal,ownerImage106=true,gesture127=true,canvasGrant133=app) }.isFailure)
        for(item in listOf(title133.copy(text="Inny"),title133.copy(ops=listOf("click")),
            title133.copy(box=Box60(20,80,180,104))))
            assertTrue(runCatching { gesturePacket(surface=canvas.copy(items=listOf(item))) }.isFailure)
        assertTrue(runCatching { Wire60.packet(task,1,app.alias,titled133,emptyList(),null,app,phase,
            offer=canvas,available=setOf("vision"),ownerImage106={true},gesture127=true) }.isFailure)
    }

    @Test fun ownerGestureFirstOfferAllowsVisionButNeverATap() {
        for(choice in listOf(false,true)) {
            val packet=gesturePacket(choice=choice)
            val screen=packet.getJSONObject("screen")
            val headers=if(choice)gestureHeaders+echoes else gestureHeaders
            val (owner,stub)=choiceClient("vision",headers)
            owner.gesture127=true
            val reply=owner.next60(packet,ownerImage106={allowed})
            for((name,value) in headers)assertEquals(name,value,stub.getRequestProperty(name))
            assertNull(stub.getRequestProperty("X-Mila-Vision"))
            assertEquals("",screen.getString("image"))
            assertEquals(if(choice)"""["read_local","vision"]""" else """["vision"]""",screen.getJSONArray("ops").toString())
            fun choose(json:String)=Wire60.authorized(json,canvas,screen,localGoal106=task.goal.takeIf { choice },
                ownerImage106=true,gesture127=true)
            assertEquals(Move60("vision"),choose(reply))
            assertTrue(runCatching { choose(tap127) }.isFailure)
        }
    }

    @Test fun ownerGestureFrameRequiresExactOfferAndLiveGesturePermission() {
        val frame=gestureFrame()
        val packet=gesturePacket(frame)
        val screen=packet.getJSONObject("screen")
        val (owner,stub)=choiceClient("abort",gestureHeaders)
        owner.gesture127=true
        val reply=owner.next60(packet,ownerImage106={allowed},imageCapturedAt106=frame.capturedAt)
        for((name,value) in gestureHeaders)assertEquals(name,value,stub.getRequestProperty(name))
        assertEquals("1",stub.getRequestProperty("X-Mila-Vision"))
        for(name in listOf("Local-Read","Choice","Planning","Controls","Caption"))
            assertNull(stub.getRequestProperty("X-Mila-"+name))
        assertEquals(0,screen.getJSONArray("nodes").length())
        assertEquals(0,screen.getJSONArray("trail").length())
        assertEquals(JSONArray(gestureOps).toString(),screen.getJSONArray("ops").toString())
        fun choose(json:String,gesture:Boolean=true)=Wire60.authorized(json,canvas,screen,ownerImage106=true,gesture127=gesture)
        assertEquals(Move60("abort"),choose(reply))
        assertEquals(Move60("tap",value="Mapa",box=Box60(80,50,180,100)),choose(tap127))
        val slider="""{"op":"drag_slider","value":"Skala","box":[200,250,450,500],"percent":42}"""
        assertEquals(Move60("drag_slider",value="Skala",box=Box60(80,50,180,100),percent=42),choose(slider))
        assertTrue(runCatching { choose(tap127,false) }.isFailure)
        for(bad in listOf("""{"op":"vision"}""","""{"op":"click","id":"n01"}""","""{"op":"tap"}""",
            slider.replace("42","101"),tap127.replace("450","1001"),JSONObject(tap127).put("id","n01").toString()))
            assertTrue(bad,runCatching { choose(bad) }.isFailure)
        screen.put("ops",JSONArray(gestureOps-"tap"))
        assertTrue(runCatching { choose(tap127) }.isFailure)
    }

    @Test fun ownerGestureRefusesExpandedScopeBeforeOpeningTransport() {
        val owner=choiceClient(returned=gestureHeaders).first.apply { gesture127=true }
        fun reject(change:(JSONObject)->Unit) {
            val packet=gesturePacket()
            change(packet.getJSONObject("screen"))
            assertTrue(runCatching { owner.next60(packet,ownerImage106={allowed}) }.isFailure)
        }
        reject { it.put("dialog",true) }
        reject { it.getJSONArray("nodes").put(choicePacket(picture).getJSONObject("screen").getJSONArray("nodes").get(0)) }
        reject { it.getJSONArray("trail").put("step") }
        reject { it.getJSONObject("phase").getJSONArray("context").put("Mapa") }
        reject { it.getJSONObject("phase").put("next",grant.alias) }
        reject { it.getJSONArray("ops").put("tap") }
        assertTrue(runCatching { gesturePacket(surface=picture) }.isFailure)
        assertTrue(runCatching { gesturePacket(gestureFrame(),gesture=false) }.isFailure)
        assertTrue(runCatching { gesturePacket(gestureFrame(),ops=gestureOps-"swipe_left") }.isFailure)
        val packet=gesturePacket()
        assertTrue(runCatching { owner.next60(packet,ownerImage106={false}) }.isFailure)
        owner.plannedStep104=true
        assertTrue(runCatching { owner.next60(packet,ownerImage106={true}) }.isFailure)
        assertEquals(0,opened)
    }

    @Test fun ownerGestureRejectsOutOfSequencePacketsAndInvalidJpegBeforeNetwork() {
        val owner=choiceClient(returned=gestureHeaders).first.apply { gesture127=true }
        for(photo in listOf(null,gestureFrame())) {
            val packet=gesturePacket(photo)
            packet.getJSONObject("task").put("seq",if(photo==null)2 else 3)
            assertTrue(runCatching {
                owner.next60(packet,ownerImage106={allowed},imageCapturedAt106=photo?.capturedAt)
            }.isFailure)
        }
        val invalid=gestureFrame()
        val packet=gesturePacket(invalid)
        packet.getJSONObject("screen").put("image","/9gAAAD/2Q==")
        assertTrue(runCatching {
            owner.next60(packet,ownerImage106={allowed},imageCapturedAt106=invalid.capturedAt)
        }.isFailure)
        assertEquals(0,opened)
    }

    @Test fun ownerGestureRequiresBothEchoesBeforeReadingAnyReply() {
        val packet=gesturePacket()
        for(name in gestureHeaders.keys)for(returned in listOf(gestureHeaders-name,gestureHeaders+(name to "126"))) {
            val owner=choiceClient(returned=returned).first.apply { gesture127=true }
            assertTrue(name,runCatching { owner.next60(packet,ownerImage106={allowed}) }.exceptionOrNull() is IllegalArgumentException)
        }
        assertEquals(4,replies)
        assertEquals(0,streams)
    }

    @Test fun ordinaryImageGrantNeverRequestsOrAcceptsGestureEcho() {
        val (owner,stub)=choiceClient(returned=gestureHeaders)
        val frame=gestureFrame()
        val expanded=gesturePacket(frame)
        assertTrue(runCatching { owner.next60(expanded,ownerImage106={allowed},imageCapturedAt106=frame.capturedAt) }.isFailure)
        assertEquals(0,opened)
        val ordinary=gesturePacket(gesture=false)
        assertTrue(runCatching { owner.next60(ordinary,ownerImage106={allowed}) }.exceptionOrNull() is IllegalArgumentException)
        assertNull(stub.getRequestProperty("X-Mila-Gesture"))
        assertEquals(1,replies)
        assertEquals(0,streams)
    }

    @Test fun ownerGestureRevocationStopsTheFrameAtTheFirstChunk() {
        val owner=choiceClient(returned=gestureHeaders).first.apply { gesture127=true }
        val frame=gestureFrame()
        val packet=gesturePacket(frame)
        revokeOnWrite=true
        assertTrue(runCatching { owner.next60(packet,ownerImage106={allowed},imageCapturedAt106=frame.capturedAt) }
            .exceptionOrNull() is IllegalStateException)
        assertEquals(listOf(32_768),writes)
        assertEquals(0,replies)
        assertEquals(0,streams)
    }
}
