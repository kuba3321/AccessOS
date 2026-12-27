package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class ScreenOcr105Test {
    @Test fun colouredCaptionsUseTheSameLuminanceForDetectionAndRecognition() {
        // Green alone gives the opposite polarity for both of these colours.
        fun locate(paper:Int, ink:Int) = LocalFrame106.locate(400,190) { y,row ->
            row.fill(paper)
            if (y in 33..45) for (x in 80 until 190) if ((x-80)%9 < 4) row[x] = ink
        }
        val outline = requireNotNull(locate(-1,0xff101010.toInt()))
        assertEquals(outline,locate(-1,0xff009200.toInt()))
        assertEquals(outline,locate(0xff000000.toInt(),0xffff6dff.toInt()))
    }
    @Test fun onlyOneShortMeasurementWithAnExplicitUnitCanFollowAPublicLabel() {
        fun read(text: String) = Ocr105.localLine104("",text)
        assertEquals("Długość 2,5 km",read("Długos\u0301c\u0301 2,5\u00a0km"))
        assertEquals("Wilgotność 70%",read("Wilgotność 70%"))
        assertEquals("Prędkość 12 km/h",Ocr105.localLine104("prędkość","Prędkość 12 km/h"))
        assertTrue(requireNotNull(Ocr105.localSpoken104("","Długość 2,5 km")).contains("2 przecinek pięć"))
        for (text in listOf("Długość 12", "Długość 012 m", "Długość 1234 m", "Długość 12,34 m",
            "Długość 1 2 m", "Długość 12\u202em", "Długość １２ m", "Długość 12 URL",
            "Poziom 12 m hasło", "Token 23 m", "Przywróć 7 km", "Hasło 7 km", "Długość\n12 m"))
            assertNull(text,read(text))
        assertNull(Ocr105.localLine104("Wysokość","Długość 12 m"))
    }

    @Test fun aWrappedLocalCaptionRequiresBothRowsAndCannotReturnAPartialResult() {
        val width = 400
        val height = 190
        fun row(y:Int, pixels:IntArray) {
            pixels.fill(-1)
            if (y in 33..45 || y in 53..65) for (x in 80 until 190)
                if ((x - 80) % 9 < 4) pixels[x] = 0xff101010.toInt()
        }
        val box = requireNotNull(LocalFrame106.locate(width,height,read=::row))
        assertTrue(box.top < 33 && box.bottom > 65)
        val pixels = ByteArray(120*40) { i ->
            if ((i/120 in 3..15 || i/120 in 23..35) && i%120 in 5..114 && i%9<4) 0 else -1
        }
        var calls = 0
        fun recognize(second:String?) = Ocr105.recognizeLocal("",pixels,120,40) { _,_,_ ->
            if (++calls == 1) "Długość" else second
        }
        assertEquals("Długość 12 km",recognize("12 km"))
        assertEquals(2,calls)
        calls = 0
        assertNull(recognize(null))
        calls = 0
        assertNull(recognize("hasło"))
        val columns = ByteArray(120*40) { i ->
            if (i/120 in 3..15 && i%120 in 5..49 || i/120 in 23..35 && i%120 in 70..114) 0 else -1
        }
        assertNull(Ocr105.recognizeLocal("",columns,120,40) { _,_,_ -> error("Unrelated labels") })
        pixels.fill(0,19*120+5,19*120+115)
        assertNull(Ocr105.recognizeLocal("",pixels,120,40) { _,_,_ -> error("Extra row") })
    }

    private val grant = Grant61("org.example.canvas","signed",3,"Atlas",Access61.VISUAL)
    private val screen = View60(grant.pkg,7,3,1024,1800,emptyList())
    private val area = Box60(101,301,701,441)
    private val label = Move60("read_image",value = "Dolina",box = area)
    private val bytes = byteArrayOf(2,7,9)
    private val photo = Photo60(screen,bytes,Ground60.stamp(bytes),100,Ground60.stamp(byteArrayOf(9)))

    @Test fun onlyOneUnverifiedImageLineInTheAlreadyAuthorizedLocalDevFrame() {
        fun allowed(access:Access96=Access96.DEV,g:Grant61=grant,p:Photo60=photo,m:Move60=label,now:Long=900) =
            Ocr105.eligible(access,g,p,m,now)
        assertTrue(allowed())
        assertFalse(allowed(Access96.READER))
        assertFalse(allowed(Access96.NONE))
        for (invalid in listOf(grant.copy(network=true),grant.copy(assisted95=true),grant.copy(pkg="another"),
            grant.copy(mode=Access61.NAV),grant.copy(mode=Access61.READ),grant.copy(signer=""))) assertFalse(allowed(g=invalid))
        for (bad in listOf(photo.copy(rawStamp=""),photo.copy(stamp=""),photo.copy(capturedAt=0),
            photo.copy(jpeg=byteArrayOf(1)),photo.copy(blocked63=listOf(area)),
            photo.copy(blocked63=listOf(Box60(9,8,20,30))),photo.copy(view=screen.copy(dialog=true)))) assertFalse(allowed(p=bad))
        for (bad in listOf(label.copy(op="tap"),label.copy(op="read_chart"),label.copy(id="n01"),label.copy(box=null),
            label.copy(box=Box60(0,0,1024,1800)),label.copy(value="Hasło"),label.copy(value="Przelew"),
            label.copy(percent=10))) assertFalse(allowed(m=bad))
        assertFalse(allowed(now=99))
        assertFalse(allowed(now=60_101))
        val native = Item60("n01","Dolina","TextView","",area,emptyList())
        for (item in listOf(native,native.copy(text="Inne"),native.copy(text="",ops=listOf("click")),
            native.copy(text="",role="WebView"),native.copy(editable=true,box=Box60(10,10,40,40)))) {
            assertFalse(allowed(p=photo.copy(view=screen.copy(items=listOf(item)))))
        }
    }

    @Test fun innerCropCannotIncludeAdjacentContentOrExcessiveIpcPayloads() {
        assertEquals(Box60(51,151,350,220),Ocr105.region(screen,area,512,900))
        assertEquals(area,Ocr105.region(screen,area,1024,1800))
        assertNull(Ocr105.region(screen,area,512,800))
        assertNull(Ocr105.region(screen,area.copy(left = -1),512,900))
        assertNull(Ocr105.region(screen,Box60(8,8,15,12),512,900))
        assertFalse(Ocr105.size(Int.MAX_VALUE,32))
        assertFalse(Ocr105.size(1536,256))
        assertFalse(Ocr105.size(200,190))
        assertTrue(Ocr105.size(300,70))
    }

    @Test fun localCaptionCanCompleteAnExactWordButNeverCreatesACommandOrProof() {
        val message = requireNotNull(Ocr105.spoken("Dolina","Dolina Pięciu Stawów\n"))
        assertTrue(message,message.contains("Dolina Pięciu Stawów") && message.contains("Mogę się mylić"))
        assertTrue(requireNotNull(Ocr105.spoken("ŁÓDŹ","Łódź")).contains("Łódź"))
        assertNull(Ocr105.spoken("Las","Lasek"))
        assertNull(Ocr105.spoken("Widzę drzewo","Droga"))
        assertNull(Ocr105.spoken("Droga","Droga\nJezioro"))
        assertFalse(requireNotNull(Visual61.read(screen,label)).second)
        for (bad in listOf("Dolina PIN", "Dolina 205443", "Dolina \u202Etekst", "Dolina konto", "Dolina Wyślij",
            "Dolina hasło", "Dolina telefon", "Dolina imie@example.org", "Dolina " + "x".repeat(181))) {
            val reply = Ocr105.spoken("Dolina",bad)
            assertTrue(reply == null || !reply.contains("Dolina"))
        }
    }

    @Test fun neitherAnImageHintNorTheLocalLineMayContainVoiceSecrets() {
        for (marker in listOf("klucz API", "API_key", "ＡＰＩ＿ｋｅｙ", "ｔｅｌｅｆｏｎ")) {
            val sensitive = "Dolina $marker test"
            assertNull(Ocr105.spoken("Dolina", sensitive))
            assertNull(PolishOcr101.acceptScreen105(sensitive, 95))
            assertFalse(Ocr105.eligible(Access96.DEV, grant, photo, label.copy(value = sensitive), 900))
        }
    }

    @Test fun unreadableImageMustNotFallBackToAVoiceSecret() {
        for (marker in listOf("klucz API", "API_key", "ＡＰＩ＿ｋｅｙ", "ｔｅｌｅｆｏｎ")) {
            assertNull(Visual61.read(screen, label.copy(value = "Dolina $marker test")))
        }
    }

    @Test fun aRejectedPixelOnlyProposalCannotReturnAsAnUnverifiedDescription() {
        for (text in listOf("Odczyt 1 2 3 4", "Dolina kod", "Potwierdź kod", "Zatwierdź")) {
            assertNull(Ocr105.caption(text))
            assertNull(Visual61.read(screen, label.copy(value = text)))
        }
        val ordinary = requireNotNull(Visual61.read(screen, label.copy(value = "Dolina Świerków")))
        assertFalse(ordinary.second)
        assertTrue(ordinary.first.contains("Dolina Świerków"))
    }

    @Test fun polarityAndContrastAreLocalAndAFaintOrClippedCropIsRejected() {
        fun label(ink:Int,background:Int):ByteArray = ByteArray(100*20){ i ->
            if (i/100 in 3..16 && i%100 in 10..85 && i%9<3) ink.toByte() else background.toByte()
        }
        val light = label(35,210)
        val dark = label(220,45)
        assertTrue(Ocr105.contrast(light,100,20))
        assertTrue(Ocr105.contrast(dark,100,20))
        assertArrayEquals(light,dark)
        assertEquals(255,light[0].toInt() and 255)
        assertEquals(0,light[315].toInt() and 255)
        for (bad in listOf(label(125,130),label(127,127),ByteArray(2),label(0,255).also{it[10]=0}))
            assertFalse(Ocr105.contrast(bad,100,20))
    }

    @Test fun lateCancelledRevokedOrDuplicateRecognitionCannotDeliverALabel() {
        val epoch = Epoch90()
        val calls = mutableListOf<String?>()
        fun new() = OcrAttempt105(100,epoch.now()) { calls.add(it) }
        val cancelled = new()
        cancelled.cancel()
        cancelled.finish(101,"Za późno")
        val revoked = new()
        epoch.advance()
        revoked.finish(110,"Nieaktywne")
        assertFalse(cancelled.current(101))
        assertFalse(revoked.current(120))
        val active = new()
        active.finish(200,"Widoczne")
        active.finish(201,"Powtórka")
        new().finish(4100,"Spóźnione")
        assertEquals(listOf("Widoczne",null),calls)
    }

    @Test fun singleIsolatedRequestRejectsNonOwnerHandlesOneWayCallsAndOversizedData() {
        val port = OcrPort105(42)
        assertFalse(port.take(41,0,500,false))
        assertFalse(port.take(42,1,500,false))
        assertFalse(port.take(42,0,500,true))
        assertFalse(port.take(42,0,162_000,false))
        assertTrue(port.take(42,0,500,false))
        assertFalse(port.take(42,0,500,false))
        assertFalse(OcrPort105(-1).take(-1,0,500,false))
        // A system transport flag does not by itself imply an actual descriptor.
        assertTrue(OcrPort105(42).take(42,0x10,500,false))
        assertFalse(OcrPort105(42).take(42,0x10,500,true))
        assertFalse(OcrPort105(42).take(42,0x11,500,false))
    }

    @Test fun screenConfidenceAndTextLimitsDoNotWeakenExistingPdfRules() {
        assertEquals("Stacja",PolishOcr101.acceptScreen105("Stacja\n",90))
        assertEquals("Stacja",PolishOcr101.accept("Stacja",80))
        for (conf in listOf(0,70,80,87,101)) assertNull(PolishOcr101.acceptScreen105("Stacja",conf))
        for (unsafe in listOf("Stacja\nDruga", "Potwierdź kod", "konto", "123456", "tekst\u200B"))
            assertNull(PolishOcr101.acceptScreen105(unsafe,96))
    }
}
