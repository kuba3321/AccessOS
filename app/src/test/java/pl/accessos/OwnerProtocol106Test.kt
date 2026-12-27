package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class OwnerProtocol106Test {
    private val protocol=OwnerProtocol106
    private val app="app_x12345678_example"
    private val recipient=Recipient70.parse("c3b468c883a1c9e464b1d9294edb958e415442372509f2bca9a4ed300b47f7f4.T3BlbkFJ.Z2xvYmFsbnk")
    private val proof=mapOf("X-Mila-Recipient" to recipient.wire,"X-Mila-Access" to "owner","X-Mila-Owner" to "106")

    @Test fun oldProfilesNeverAcquireNewCapabilities() {
        assertFalse(protocol.stored("owner",true,null))
        assertFalse(protocol.stored("reader",null,null))
        assertTrue(protocol.stored("owner",false,true))
        for((old,next) in listOf(true to true,false to false,true to "true",null to 106)) {
            assertTrue(runCatching{protocol.stored("owner",old,next)}.isFailure)
        }
        assertTrue(runCatching{protocol.stored("dev",false,true)}.isFailure)
        assertFalse(Owner105.exchange(true,true,"owner","106"))
    }

    @Test fun explicitReceiverAndRightPairingVersionAreRequiredAtEveryBoundary() {
        val headers=protocol.headers(recipient)
        assertEquals(mapOf("X-Mila-Owner" to "106","X-Mila-Client" to "96","X-Mila-Agent" to "70",
            "X-Mila-Recipient" to recipient.wire),headers)
        assertTrue(runCatching{protocol.headers(Recipient70.standard)}.isFailure)
        val pairing=proof+("X-Mila-Identity" to "90")
        fun accept(map:Map<String,String>)=protocol.accepts(recipient,true,false,false,map::get)
        assertTrue(accept(pairing))
        for(key in pairing.keys)assertFalse(accept(pairing-key))
        for((k,v) in mapOf("Access" to "dev","Owner" to "105","Recipient" to "qwen-sg","Identity" to "89",
            "Memory" to "81","Context" to "93","Paths" to "82","Offers" to "103","Integrations" to "100",
            "Orchestration" to "71","Planning" to "104"))
            assertFalse(accept(pairing+("X-Mila-$k" to v)))
    }

    @Test fun onlyAnInitialPlanCanNegotiate104AndScreenStepsCannotGainHistory() {
        fun accept(map:Map<String,String>,initial:Boolean=false,offered:Boolean=false)=
            protocol.accepts(recipient,false,initial,offered,map::get)
        val turn=proof+("X-Mila-Orchestration" to "71")
        val plan=turn+("X-Mila-Planning" to "104")
        assertTrue(accept(proof))
        assertTrue(accept(turn,true))
        assertTrue(accept(turn,true,true))
        assertTrue(accept(plan,true,true))
        assertFalse(accept(plan,true,false))
        assertFalse(accept(plan))
        assertFalse(accept(turn))
        assertFalse(accept(proof,true,true))
        assertFalse(accept(plan+("X-Mila-Planning" to "103"),true,true))
    }

    @Test fun offerRequiresAnExplicitCurrentTaskWithoutMemoryOrHistory() {
        assertTrue(protocol.start(emptyList(),Turn71()))
        assertTrue(protocol.start(listOf(app,"app_clock","control61"),Turn71()))
        assertTrue(protocol.apps(listOf(app,"app_clock")))
        assertFalse(protocol.apps(emptyList()))
        assertTrue(protocol.start((1..9).map { app+it }+"control61",Turn71()))
        assertTrue(protocol.fits158(List(128){"a".repeat(21)}))
        assertFalse(protocol.fits158(List(128){"ą".repeat(11)}))
        assertFalse(protocol.fits158(List(129){"a"}))
        assertFalse(protocol.apps((1..80).map { "app_x12345678_"+"ą".repeat(20)+it }))
        for(bad in listOf(listOf(app),listOf("control61"),listOf("app_music","control61"),
            listOf(app,app,"control61"),listOf("gmail_mcp"),listOf("app_clock","agenda","control61"),
            listOf("app_x12345678_","control61"),(1..129).map { app+it }+"control61"))
            assertFalse(protocol.start(bad,Turn71()))
        for(turn in listOf(null,Turn71(sequence=1),Turn71(targets=listOf(0)),Turn71(lookupOnly81=true),
            Turn71(memoryValid81={true})))assertFalse(protocol.start(emptyList(),turn))
    }

    @Test fun largeLocalCatalogDoesNotIncreaseOneRequestOrItsReplyScope() {
        fun tools(count:Int,label:String)=List(count) { "app_x"+it.toString(16).padStart(8,'0')+"_"+label }
        val short=tools(129,"a")
        val exact=tools(128,"abcdefg") // 128 * (21 ASCII bytes + 3 bytes of framing)
        val over=exact.dropLast(1)+(exact.last().dropLast(1)+"ą") // one more UTF-8 byte
        assertTrue(protocol.apps(exact))
        assertTrue(protocol.start(exact+"control61",Turn71()))
        assertTrue(protocol.catalog167(short))
        assertTrue(protocol.apps(short.take(128)))
        assertTrue(protocol.catalog167(over))
        for(catalog in listOf(short,over)) {
            assertFalse(protocol.apps(catalog))
            assertFalse(protocol.start(catalog+"control61",Turn71()))
            val selected=catalog.take(2)+"control61"
            fun navigate(tool:String,offer:List<String>)=protocol.frame(
                MilaFrame("navigate",tool.removePrefix("app_")),offer,listOf("local"),false)
            assertTrue(protocol.start(selected,Turn71()))
            assertTrue(navigate(catalog.first(),selected))
            assertFalse(navigate(catalog.last(),selected))
            assertFalse(navigate(catalog.first(),catalog+"control61"))
            assertFalse(navigate(catalog.first(),selected.dropLast(1)))
            assertFalse(navigate(catalog.first(),selected+"control61"))
        }
    }

    @Test fun bothCatalogAndRequestRequireUniqueBoundedApplicationAliases() {
        val valid=listOf("app_clock","app_xabcdef01_"+"ą".repeat(36))
        assertTrue(protocol.catalog167(valid))
        assertTrue(protocol.apps(valid))
        assertFalse(protocol.catalog167(emptyList()))
        for(extra in listOf(valid[0],valid[1],valid[1]+"a","app_xABCDEF01_a","app_x12345678_",
            "app_x12345678_a b","app_music","gmail_mcp","control61","voice61")) {
            assertFalse(protocol.catalog167(valid+extra))
            assertFalse(protocol.apps(valid+extra))
            assertFalse(protocol.start(valid+extra+"control61",Turn71()))
        }
    }

    @Test fun multiAppResponseNeedsPlanningEchoAndVoiceRequiresExplicitOffer() {
        val apps=listOf(app,"app_clock","control61")
        val alias=app.removePrefix("app_")
        fun frame(type:String,value:String,planned:Boolean=false,voices:List<String> = listOf("local"))=
            protocol.frame(MilaFrame(type,value),apps,voices,planned)
        assertTrue(frame("navigate",alias))
        assertFalse(frame("navigate",alias,true))
        assertFalse(frame("navigate","unknown"))
        assertFalse(frame("navigate","$alias|[]"))
        val route="""$alias|[{"id":"a","app":"$alias","objective":"Wskazanie","dependsOn":[]},{"id":"b","app":"clock","objective":"Godzina","dependsOn":[]}]"""
        assertTrue(frame("navigate",route,true))
        assertFalse(frame("voice","elara"))
        assertTrue(frame("voice","elara",voices=listOf("local","elara")))
        assertFalse(frame("voice","local"))
        assertTrue(frame("plan","now.battery"))
        assertFalse(frame("plan","first.battery"))
        for(type in listOf("ask","memory","daily","resume","flow","control","step","bundle"))
            assertFalse(frame(type,"x"))
    }

    @Test fun noImplicitRemoteSynthesisAndNoOfferFromAnUnlistedVoice() {
        assertTrue(protocol.voices(listOf("local"),false))
        assertFalse(protocol.voices(listOf("elara"),true))
        assertFalse(protocol.voices(listOf("local","elara"),false))
        assertFalse(protocol.voices(listOf("local","local"),false))
        assertFalse(protocol.voices(listOf("local","unknown"),true))
        assertTrue(protocol.voices(listOf("local","elara"),true))
    }

    @Test fun missingRevokedOrBrokenLiveApprovalFailsClosed() {
        var current=true
        val guard={current}
        assertFalse(protocol.active(null))
        assertTrue(protocol.active(guard))
        current=false
        assertFalse(protocol.active(guard))
        assertFalse(protocol.active { error("Unavailable") })
    }

    @Test fun scribeHasOwnOptInAndCannotResumeAfterAnInvalidFrame() {
        var current=true
        val mic=OwnerProtocol106.Microphone { current }
        assertTrue(mic.permitted())
        val headers=mic.headers(recipient,true)
        assertEquals("106",headers["X-Mila-Owner"])
        assertEquals("stt101",headers["X-Mila-Voice"])
        assertEquals("101",headers["X-Mila-Features-Client"])
        assertEquals(recipient.wire,headers["X-Mila-Recipient"])
        assertFalse(headers.containsKey("X-Mila-Orchestration"))
        assertTrue(runCatching{mic.headers(recipient,false)}.isFailure)
        current=false
        assertFalse(mic.permitted())
        current=true
        assertFalse(mic.permitted())
        assertTrue(runCatching{mic.headers(recipient,true)}.isFailure)
        assertFalse(OwnerProtocol106.Microphone(null).permitted())
    }

    @Test fun localReadNegotiationRequiresTheRightProfileAndExplicitServerEcho() {
        assertTrue(protocol.localRead(Access96.OWNER,true,recipient))
        assertTrue(protocol.localRead(Access96.DEV,false,recipient))
        assertFalse(protocol.localRead(Access96.OWNER,false,recipient))
        assertFalse(protocol.localRead(Access96.READER,false,recipient))
        assertFalse(protocol.localRead(Access96.NONE,false,recipient))
        assertFalse(protocol.localRead(Access96.DEV,false,Recipient70.standard))
        assertTrue(protocol.localEcho(true,"106"))
        assertTrue(protocol.localEcho(false,null))
        assertFalse(protocol.localEcho(true,"105"))
        assertFalse(protocol.localEcho(true,null))
        assertFalse(protocol.localEcho(false,"106"))
    }

    @Test fun photosNeedAnIndependentGrantAndEchoAtBothStages() {
        var consent=true
        val live={consent}
        val image=OwnerProtocol106.Image(live)
        assertEquals(mapOf("X-Mila-Image" to "106"),image.headers(recipient,false))
        assertEquals(mapOf("X-Mila-Image" to "106","X-Mila-Vision" to "1"),image.headers(recipient,true))
        assertTrue(image.permitted(live))
        consent=false
        assertFalse(image.permitted(live))
        consent=true
        assertFalse(image.permitted(live))
        assertTrue(runCatching{image.headers(recipient,true)}.isFailure)
        assertFalse(OwnerProtocol106.Image(null).permitted(null))
        val rebound=OwnerProtocol106.Image(live)
        assertFalse(rebound.permitted{true})
        assertFalse(rebound.permitted(live))
        assertTrue(runCatching{OwnerProtocol106.Image(live).headers(Recipient70.standard,false)}.isFailure)
        assertTrue(protocol.imageEcho(true,"106"))
        assertTrue(protocol.imageEcho(false,null))
        assertFalse(protocol.imageEcho(false,"106"))
        assertFalse(protocol.imageEcho(true,null))
        assertFalse(protocol.imageEcho(true,"105"))
    }

    @Test fun uploadUsesTheOriginalCaptureTimeAndCannotResumeAfterExpiry() {
        val grant={true}
        val offer=OwnerProtocol106.Image(grant)
        assertTrue(offer.uploadAllowed(false){9_000L})
        assertFalse(offer.uploadAllowed(true){9_000L})
        val frame=OwnerProtocol106.Image(grant,6_500L)
        assertTrue(frame.uploadAllowed(true){9_000L})
        assertFalse(frame.uploadAllowed(true){9_001L})
        assertFalse(frame.permitted(grant))
        assertFalse(frame.uploadAllowed(true){9_000L})
        assertFalse(OwnerProtocol106.Image(grant,6_500L).uploadAllowed(false){6_500L})
        assertFalse(OwnerProtocol106.Image(grant,6_500L).uploadAllowed(true){6_499L})
        assertFalse(OwnerProtocol106.Image(grant,-1L).uploadAllowed(true){1L})
        assertFalse(OwnerProtocol106.Image({false},6_500L).uploadAllowed(true){6_500L})
    }

    @Test fun choiceIsNeverImplicitInAnImageEnvelopeOrAPlanningStep() {
        val pair=listOf("read_local","vision")
        val alias=app.removePrefix("app_")
        fun valid(ops:List<String> = pair,planned:Boolean=false,image:Boolean=true,dev:Boolean=false,
                  jpeg:String="",nodes:Int=0,source:String=alias) =
            protocol.choiceShape125(source,ops,planned,image,dev,jpeg,nodes)
        assertTrue(valid())
        assertTrue(valid(nodes=1))
        assertTrue(valid(image=false,dev=true))
        assertFalse(valid(image=false))
        assertFalse(valid(dev=true))
        assertFalse(valid(planned=true))
        assertFalse(valid(jpeg="/9j/2Q=="))
        assertFalse(valid(nodes=2))
        assertFalse(valid(source="clock"))
        assertFalse(valid(source="x12345678_Zdjęcia"))
        for(ops in listOf(pair.reversed(),pair+"tap",pair+"vision",pair+"read_chart",
            listOf("read_local"),listOf("vision"),emptyList()))assertFalse(valid(ops))
        assertFalse(protocol.imageShape(alias,"",pair,0))
        assertFalse(protocol.imageShape(alias,"/9j/2Q==",pair,0))
    }

    @Test fun evenASmallJpegHasADistinctEnvelopeAndCannotBeAnotherOperation() {
        val alias=app.removePrefix("app_")
        val jpeg="/9j/2Q=="
        fun valid(data:String,ops:List<String>,nodes:Int=0,app:String=alias) =
            protocol.imageShape(app,data,ops,nodes)
        assertTrue(valid("",listOf("vision"),1))
        assertTrue(valid(jpeg,emptyList()))
        assertTrue(valid(jpeg,listOf("read_chart")))
        for(op in listOf("read_local","wait","tap","drag_slider","swipe_right","back")) {
            assertFalse(valid("",listOf("vision",op)))
            assertFalse(valid(jpeg,listOf(op)))
        }
        assertFalse(valid("",listOf("vision"),app="clock"))
        assertFalse(valid(jpeg,emptyList(),app="x12345678_Zdjęcia"))
        assertFalse(valid(jpeg,listOf("vision")))
        assertFalse(valid(jpeg,emptyList(),1))
        for(bad in listOf("","x","/9j/x",jpeg+"\n","/9j/AAAA","A".repeat(320004)))
            assertFalse(valid(bad,emptyList()))
    }
}
