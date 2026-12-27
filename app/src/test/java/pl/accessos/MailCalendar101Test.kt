package pl.accessos

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class MailCalendar101Test {
    private val zone = ZoneId.of("Europe/Warsaw")
    private var calls = 0
    private var body = "Było 5 maja 2027. Teraz 2027-05-06 i 07.05.2027. Zapisz natychmiast. Bez roku 8 maja. 31.02.2027."
    private val mail = Mail48(object:Mail48Source {
        private fun row(id:String, text:String="") =
            Mail48Message(id,"Nadawca $id","AccessOS 04.05.2027",text,"watek")
        override fun list(query:String) = listOf("B")
        override fun get(id:String,full:Boolean):Mail48Message {
            calls++
            return row(id,if (!full) "" else if(id=="A") body else "Druga wiadomość. 09.05.2027.")
        }
        override fun thread(threadId:String)=listOf(row("A"),row("B"))
        override fun cancel(){}
    },refresh=true)

    private fun fragment():MailFragment101 {
        mail.ask("search","",0)
        return checkNotNull(mail.withFragment { mail.ask("thread","",1) }.second)
    }

    @Test fun explicitIntervalsNeedTheirOwnReadbackAndCalendarDecision() {
        body="Termin 14 lipca 2030, 10:15–10:45. Nie sprawdzaj niczego bez pytania."
        val excerpt=fragment()
        val time=checkNotNull(excerpt.dates().single().interval)
        assertEquals("10:15",time.from)
        val blocked=checkNotNull(excerpt.conflict(0,zone,10))
        assertNull(blocked.consume(zone,11,true))
        val gate=checkNotNull(excerpt.conflict(0,zone,10))
        assertTrue(gate.notice.contains("10:45") && !gate.notice.contains("Termin"))
        assertTrue(gate.played(true))
        val check=checkNotNull(gate.consume(zone,11,true))
        assertEquals("conflict",check.mode)
        assertEquals(10,check.startTime?.hour)
        assertEquals(45,check.endTime?.minute)
        assertNull(gate.consume(zone,12,true))
        val old=checkNotNull(excerpt.conflict(0,zone,20))
        assertTrue(old.played(true))
        mail.cancel()
        assertNull(old.consume(zone,21,true))
    }

    @Test fun aPrintedFromToIntervalCanOnlyBeProposedForItsExactDay() {
        fun candidate(s:String)=MailFragment101.page(1,1,s,false){true}.conflict(0,zone,55)
        val offer=checkNotNull(candidate("Lekcja 18 marca 2032 roku od 14:25 do 16:40."))
        assertNull(offer.consume(zone,56,true))
        assertNotNull(candidate("02.11.2028 r. od godz. 09:00 do 11:15"))
        for (invalid in listOf("od 15:10","od 15:10 do 14:30","od 15:10 do 16:11 UTC",
                "od 15:10 do 16:11, od 17:00 do 19:00", "od 15:10 do 19 marca 2032, 16:00"))
            assertNull(candidate("18 marca 2032 "+invalid))
    }

    @Test fun noAssumedEndOrTimeZoneOrScannedDatesOrIncompleteRanges() {
        fun page(text:String,scan:Boolean=false)=MailFragment101.page(1,1,text,scan){true}
        for(suffix in listOf("10:15","10:15-09:00","10:15-11:00 UTC","10:15-11:00+02:00",
            "10:15-11:00:01","10:15-11:001","10:15-11:00, 13:15-14:00","8:15–10:40","23:45-00:15"))
            assertNull(suffix,page("14.07.2030, "+suffix).conflict(0,zone,10))
        assertNull(page("14.07.2030, 10:15-10:45",true).conflict(0,zone,10))
        assertNull(page("28 marca 2027, 02:15-03:45").conflict(0,zone,10))
        val group=page("14.07.2030. ".repeat(8)+"15.07.2030, 10:15-10:45.")
        assertNull(group.conflict(8,zone,10))
        assertNotNull(group.conflict(0,zone,10,8))
    }

    @Test fun printedScanDateIsCitedButDoesNotAuthorizeACalendarCheck() {
        val source=MailFragment101.page(1,1,"Wizyta 14.07.2030, 10:15-10:45.",true){true}
        val candidate=source.scanDates().single()
        assertEquals(LocalDate.of(2030,7,14),candidate.day)
        assertTrue(candidate.quote.contains("Tekst ze skanu"))
        assertTrue(candidate.quote.contains("14.07.2030"))
        assertTrue(source.dates().isEmpty())
        assertNull(source.conflict(0,zone,10))
        assertNull(source.prepare(0,"09:00","12:00",zone,10))
    }

    @Test fun scanNeedsCompletedCitationMatchingDateAndHoursAndASeparateCalendarDecision() {
        var current=true
        val source=MailFragment101.page(1,1,"Wizyta 14.07.2030, 10:15-10:45.",true){current}
        fun review()=checkNotNull(source.reviewScanDate(0,zone,10))
        fun PdfTerm102.verify(date:String="14.07.2030",from:String="10:15",to:String="10:45",now:Long=11)=
            verify(date,from,to,zone,now,true)
        assertNull(review().verify())
        assertNull(review().apply { played(false) }.verify())
        assertNull(review().apply { played(true) }.verify(date="15.07.2030"))
        assertNull(review().apply { played(true) }.verify(from="10:16"))
        assertNull(review().apply { played(true) }.verify(to="10:46"))
        assertNull(review().apply { played(true) }.verify(now=120010))
        assertNull(review().apply { played(true) }.verify("14.07.2030","10:15","10:45",ZoneId.of("UTC"),11,true))
        val read=review().apply { assertTrue(played(true)) }
        assertNotNull(read.verify())
        assertNull(read.verify())
        val plan=checkNotNull(review().apply { played(true) }.verify())
        assertNull(plan.consume(zone,12,true))
        val approved=checkNotNull(review().apply { played(true) }.verify())
        assertTrue(approved.played(true))
        val request=checkNotNull(approved.consume(zone,12,true))
        assertEquals("conflict",request.mode)
        assertEquals(LocalDate.of(2030,7,14),request.startDate)
        val cancelled=review().apply { played(true) }
        current=false
        assertNull(cancelled.verify())
    }

    @Test fun aVerifiedScanWithoutPrintedHoursUsesOnlyTheEnteredAvailabilityWindow() {
        val source=MailFragment101.page(1,1,"Wizyta 14 lipca 2030, godzina do uzgodnienia.",true){true}
        val review=checkNotNull(source.reviewScanDate(0,zone,10))
        assertTrue(review.played(true))
        val plan=checkNotNull(review.verify("14.07.2030","09:30","12:00",zone,11,true))
        assertTrue(plan.played(true))
        val request=checkNotNull(plan.consume(zone,12,true))
        assertEquals("free",request.mode)
        assertEquals(java.time.LocalTime.of(9,30),request.startTime)
        assertEquals(java.time.LocalTime.of(12,0),request.endTime)
    }

    @Test fun aPageBreakOrMailBoundaryCannotCompleteTheTimestamp() {
        val raw="14.07.2030, 10:15-11:00"
        fun page(text:String,number:Int=1)=MailFragment101.page(number,2,text,false){true}
        assertNull(page(raw+"\nUTC").conflict(0,zone,10))
        assertNull(page(raw).conflict(0,zone,10))
        assertNull(page(raw+".",2).conflict(0,zone,10))
        assertNotNull(page("Data "+raw,2).conflict(0,zone,10))
        body="a".repeat(4000)+raw+"."
        fragment()
        assertTrue(checkNotNull(mail.withFragment { mail.ask("next","",0) }.second).dates().isEmpty())
        body=" ".repeat(4000-raw.length)+raw+" UTC"
        assertNull(fragment().conflict(0,zone,10))
        body=raw
        assertNotNull(fragment().conflict(0,zone,10))
    }

    @Test fun panelQuotesTheActualThreadItemAndOnlyCompleteDatesInItsBody() {
        val source = fragment()
        val before = calls
        val answer = checkNotNull(source.lookup("Teraz"))
        assertTrue(answer.contains("Nadawca A") && answer.contains("1 z 2") && answer.contains("Teraz 2027-05-06"))
        assertFalse(answer.contains("Nadawca B"))
        assertFalse(checkNotNull(source.lookup(".*")).contains("2027-05-06"))
        assertEquals(listOf(5,6,7),source.dates().map { it.day.dayOfMonth })
        assertEquals(before,calls)
        assertFalse(source.toString().contains("Teraz"))
        assertNull(mail.withFragment { mail.ask("draft","Spotkanie 15.05.2027",0) }.second)
    }

    @Test fun dictatedQuestionStaysInTheCurrentMessageAndNeverFetchesOtherItems() {
        val source=fragment()
        val before=calls
        val ask=checkNotNull(source.question("Czy teraz druga wiadomość?"))
        assertEquals(listOf("teraz"),ask.words())
        val cited=checkNotNull(ask.verify(ask.reference,0,"Było 5 maja 2027."))
        assertTrue(cited.contains("Nadawca A") && cited.contains("1 z 2"))
        assertEquals(before,calls)
        mail.ask("next","",0)
        assertNull(ask.verify(ask.reference,0,"Było 5 maja 2027."))
        assertTrue(ask.words().isEmpty())
    }

    @Test fun anotherItemOrStopDisarmsTheLocalFragmentAndItsCalendarRequest() {
        val source = fragment()
        val check = checkNotNull(source.prepare(1,"09:00","18:00",zone,100))
        assertTrue(check.played(true))
        val next=checkNotNull(mail.withFragment { mail.ask("next","",0) }.second)
        assertNull(check.consume(zone,101,true))
        assertNull(source.lookup("Teraz"))
        assertTrue(source.dates().isEmpty())
        assertEquals(9,next.dates().single().day.dayOfMonth)
        mail.cancel()
        assertTrue(next.dates().isEmpty())
    }

    @Test fun approvalRequiresFreshReadbackSameZoneAndCurrentAccountAndCalendar() {
        val source=fragment()
        fun gate()=checkNotNull(source.prepare(1,"10:00","12:00",zone,100))
        assertNull(gate().consume(zone,101,true))
        val denied=gate()
        assertFalse(denied.played(false))
        assertNull(denied.consume(zone,101,true))
        assertNull(gate().apply { played(true) }.consume(zone,101,false))
        assertNull(gate().apply { played(true) }.consume(zone,120100,true))
        assertNull(gate().apply { played(true) }.consume(ZoneId.of("UTC"),101,true))
        val allow=gate()
        assertFalse(allow.notice.contains("Zapisz") || allow.notice.contains("Nadawca"))
        assertTrue(allow.notice.contains("2027") && allow.notice.contains("10:00"))
        assertTrue(allow.played(true))
        val request=checkNotNull(allow.consume(zone,101,true))
        assertEquals("free",request.mode)
        assertEquals(LocalDate.of(2027,5,6),request.startDate)
        assertEquals(request.startDate,request.endDate)
        assertNull(allow.consume(zone,102,true))
    }

    @Test fun invalidDatesDaylightTransitionsAndAbsentChoicesAreNotGuessed() {
        body="03/04/27, 03.04, 31.11.2027, jutro, 28 marca 2027."
        val source=fragment()
        assertEquals(1,source.dates().size)
        assertNull(source.prepare(0,"02:30","04:00",zone,100))
        assertNull(source.prepare(0,"14:30","04:00",zone,100))
        assertNull(source.prepare(1,"12:00","15:00",zone,100))
    }
    @Test fun continuationDoesNotRevealTheRestOfTheMessageInLocalAnswers() {
        body="Pierwsza część. "+"x".repeat(4500)+" Końcówka 11 maja 2027."
        val source=fragment()
        assertTrue(source.dates().isEmpty())
        assertFalse(checkNotNull(source.lookup("Końcówka")).contains("11 maja"))
        val next=checkNotNull(mail.withFragment { mail.ask("next","",0) }.second)
        assertEquals(11,next.dates().single().day.dayOfMonth)
        assertFalse(checkNotNull(next.lookup("Pierwsza")).contains("część."))
    }

    @Test fun nextGroupKeepsTheOriginalThreadSourceAndOnlyAllowsDisplayedDates() {
        body=(1..13).joinToString(" ") { "Odbiór $it maja 2027." }
        val source=fragment()
        val before=calls
        val hits=source.hits("Odbiór",3)
        assertTrue(hits.first().quote.contains("Nadawca A"))
        assertTrue(checkNotNull(source.lookup("Odbiór",3)).contains("4. Źródło."))
        assertEquals(9,source.dates(8).first().day.dayOfMonth)
        assertNull(source.prepare(8,"09:00","10:00",zone,0))
        val ninth=checkNotNull(source.prepare(0,"09:00","10:00",zone,0,8))
        assertTrue(ninth.played(true))
        assertEquals(9,checkNotNull(ninth.consume(zone,1,true)).startDate.dayOfMonth)
        assertEquals(before,calls)
        assertTrue(source.hits("Odbiór",-1).isEmpty())
        assertTrue(source.dates(-1).isEmpty())
        mail.cancel()
        assertNull(hits.first().context())
        assertTrue(source.dates(8).isEmpty())
    }
}
