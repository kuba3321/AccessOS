package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class HybridNumbers158Test {
    private val item = Item60("n01","","TextView","",Box60(8,10,240,60),emptyList())
    private val view = View60("org.example.canvas",2,3,400,300,emptyList())
    private fun photo(source:View60):Photo60 {
        val jpeg = byteArrayOf(1,2,3)
        return Photo60(source,jpeg,Ground60.stamp(jpeg),1,"a".repeat(44))
    }
    private fun read(text:String, source:View60) =
        Visual61.hybridRead149(photo(source),Move60("read_image",value=text,box=item.box))

    @Test fun modelMayReadAnUnlabelledValueButCannotOverrideOverlappingNativeValue() {
        val page = view.copy(items=listOf(item.copy(text="2187 m")))
        assertNull(read("6852 m",page))
        assertNotNull(read("2187 m",page))
        assertNotNull(read("6852 m",view))
    }

    @Test fun publicCalendarDatesAndQualifiedValuesSurviveWindowScanAndSpeech() {
        for (text in listOf("Pomiar 2026-01-02","29.02.2024","Data: 5/3/2026","12-1-2026",
            "Trasa 12 345 km","Pomiar 1234 m","Dystans 12 345,67 km","Cena 1 234,56 zł","Wykres: 2345",
            "123456 km","Oś X 12345678")) {
            val page = view.copy(items=listOf(item.copy(text=text)))
            assertTrue(text,ImageGate104.public149(page,hybrid149=true))
            assertTrue(text,PrivacyText157.safe(text))
            assertTrue(text,read(text,page)?.contains(text)==true)
            assertTrue(text,read(text,view)?.contains(text)==true)
            assertNull(text,Ocr105.caption(text))
        }
        val date = item.copy(text="2026-01-02")
        assertFalse(ImageGate104.public149(view.copy(items=listOf(date))))
        assertFalse(ImageGate104.public149(view.copy(items=listOf(date.copy(ops=listOf("click")))),true))
        assertFalse(Ground60.safeLabel(date.text))
    }

    @Test fun datesAndUnitsCannotQualifyCredentialsOrPersonalRecords() {
        for (text in listOf("31.04.2026","2025-02-29","1/2-2025","26.12.26","123456","12 34",
            "Kod 12.02.2026","Data urodzenia 2026-01-02","OTP 123456 km","123456789 kg",
            "123456 km 654321","1 2 3 4 m","Trasa 12 345 km, PIN 1234")) {
            assertFalse(text,PrivacyText157.safe(text))
            assertNull(text,read(text,view))
        }
        for (marker in listOf("Data urodzenia","data_urodzenia","Date of birth","Birthdate","DOB",
            "Imię i nazwisko","ID","PESEL","PIN","Hasło","Kod SMS")) {
            val page = view.copy(items=listOf(item.copy(text="29.02.2024"),
                item.copy(id="n02",text=marker,box=Box60(8,85,200,155))))
            assertFalse(marker,ImageGate104.public149(page,true))
            assertFalse(marker,PrivacyText157.safe(marker+"\n29.02.2024"))
            assertNull(marker,read("29.02.2024",page))
        }
    }

    @Test fun aVisualRowCanIncludeItsLabelButCannotAuthorizeATapOrCrossAMask() {
        // Regression from two synthetic cloud reads. Only replay the decoded boxes here.
        for ((title,region,measurement) in listOf(
            Triple("Mapa szlaków",Box60(69,505,839,604),"2187 m"),
            Triple("",Box60(67,748,860,833),"6852 km")
        )) {
            val surface = Item60("n01",title,"WebView","",Box60(0,0,1000,1000),emptyList())
            val page = view.copy(width=1000,height=1000,items=listOf(surface))
            val grant = Grant61(page.pkg,"signer",1,"Plansza",Access61.READ,network=true,publicOnly157=true)
            val frame = photo(page)
            val move = Move60("read_image",value=measurement,box=region)
            val runtime = Runtime60 { 0L }
            assertTrue(ImageGate104.eligible(Access96.OWNER,grant,page,hybrid149=true))
            assertTrue(runtime.observe(page,grant))
            assertTrue(runtime.attachFrame149(page,grant,frame) { true })
            assertTrue(runtime.allows(page,move))
            assertFalse(runtime.allows(page,move.copy(op="tap")))
            val spoken = Visual61.hybridRead149(frame,move)
            assertTrue(spoken?.contains(measurement)==true && spoken.contains("Mogę się mylić"))
            val covered = frame.copy(blocked63=listOf(region))
            assertNull(Visual61.hybridRead149(covered,move))
        }
    }

    @Test fun onlyASeparateHybridFrameAllowsAQualifiedLongNumberInTheReading() {
        val grant = Grant61(view.pkg,"signer",1,"Plansza",Access61.NAV)
        val read = Move60("read_image",value="123456 km",box=item.box)
        val hybrid = Runtime60 { 0L }
        assertTrue(hybrid.observe(view,grant))
        assertTrue(hybrid.attachFrame149(view,grant,photo(view)) { true })
        assertTrue(hybrid.allows(view,read))
        assertFalse(hybrid.allows(view,read.copy(value="123456")))
        assertFalse(hybrid.allows(view,read.copy(op="tap")))
        val old = Runtime60 { 0L }
        val visual = grant.copy(mode=Access61.VISUAL)
        assertTrue(old.observe(view,visual))
        old.sent(view,Move60("vision"))
        assertTrue(old.observe(view,visual))
        assertFalse(old.allows(view,read))
    }
}
