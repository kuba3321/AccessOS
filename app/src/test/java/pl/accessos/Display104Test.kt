package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Display104Test {
    private val page=Item60("n01","Bieg","Tab","selected",Box60(0,0,180,60),emptyList(),true)
    private val base=Item60("n02","12","TextView","",Box60(30,90,120,190),emptyList(),display104=Display104.TIME,parent104=9)
    private val small=Item60("n03","46","TextView","",Box60(120,115,170,175),emptyList(),display104=Display104.HUNDREDTHS,parent104=9)
    private val pair=View60("pkg",2,4,300,600,listOf(page,base,small))

    @Test fun stopwatchColonMeansElapsedTimeOnlyWithConfirmedFraction() {
        val elapsed=pair.copy(items=listOf(page,base.copy(text="1:03:02"),small.copy(text="01")))
        val text=requireNotNull(ScreenReading60.capture(elapsed,base.id)?.read(elapsed))
        assertTrue(text,text.contains("1 godzina, 3 minuty, 2 sekundy i 1 setna sekundy"))
        for (invalid in listOf("1:81","1:60:09","71","1:2:03")) {
            val impossible=pair.copy(items=listOf(page,base.copy(text=invalid),small))
            assertNull(ScreenReading60.capture(impossible,base.id))
        }
    }

    @Test fun typedHintsDoNotPreserveResourceNamesOrTrustForeignPackages() {
        assertEquals(Display104.HUNDREDTHS, Perception62.display104("pkg","pkg:id/measurement_hundredths_text"))
        assertEquals(Display104.TIME, Perception62.display104("pkg","pkg:id/elapsed_time_text"))
        assertEquals(Display104.DURATION_INPUT,Perception62.display104("pkg","pkg:id/rest_setup_time"))
        assertNull(Perception62.display104("pkg","foreign:id/input_setup_time"))
        assertNull(Perception62.display104("pkg",null))
    }

    @Test fun noOrphanFractionOrInferredNegativeAndNoUpgradeAcrossSamples() {
        val lone=pair.copy(items=listOf(page,base))
        val proof=requireNotNull(ScreenReading60.capture(lone,base.id))
        assertNull(proof.read(pair))
        assertNull(ScreenReading60.capture(pair.copy(items=listOf(page,small)),small.id))
        assertNull(ScreenReading60.capture(pair.copy(items=listOf(page,small)),page.id))
        assertNull(ScreenReading60.capture(pair.copy(items=pair.items+small.copy(id="n06")),base.id))
    }

    @Test fun readExplicitHundredthsAndUnambiguousTwelveHourClockInPolish() {
        val zero=pair.copy(items=listOf(page,base.copy(text="0"),small.copy(text="00")))
        val text=requireNotNull(ScreenReading60.capture(zero,base.id)?.read(zero))
        assertTrue(text,text.contains("0 sekund") && text.contains("0 setnych sekundy"))
        assertEquals("Godzina dwudziesta pierwsza trzydzieści pięć",Guard60.spoken(base.copy(text="9:35 PM")))
        assertEquals("Godzina pierwsza zero dziewięć",Guard60.spoken(base.copy(text="1:09 AM")))
        assertEquals("Północ",Guard60.spoken(base.copy(text="12:00 AM")))
        assertEquals("Godzina dwunasta",Guard60.spoken(base.copy(text="12:00 PM")))
        assertEquals("Godzina zero zero pięć",Guard60.spoken(base.copy(text="12:05 AM")))
        assertEquals("25:10 PM",Guard60.spoken(base.copy(text="25:10 PM")))
        assertEquals("12:05",Guard60.spoken(base.copy(text="12:05")))
    }

    @Test fun exactSwitchAndLabelBelongToOneAuthenticatedRow() {
        val label=base.copy(text="Dźwięk",display104=null,parent104=6)
        val state=small.copy(text="",role="Switch",state="checked=false",ops=listOf("toggle"),display104=null,parent104=6)
        val view=pair.copy(items=listOf(page,label,state))
        for (target in listOf(label,state)) {
            val proof=requireNotNull(ScreenReading60.capture(view,target.id))
            val text=requireNotNull(proof.read(view))
            assertTrue(text,text.contains("Dźwięk") && text.contains("Wyłączone"))
            assertNull(proof.read(view.copy(items=listOf(page,label,state.copy(state="checked=true")))))
            assertNull(proof.read(view.copy(items=listOf(page,label,state.copy(parent104=9)))))
            assertNull(proof.read(view.copy(items=view.items+label.copy(id="n06"))))
        }
        assertNull(ScreenReading60.capture(view.copy(items=view.items+label.copy(id="n06")),state.id))
        assertNull(ScreenReading60.capture(view.copy(items=view.items+state.copy(id="n07")),state.id))
        val other=label.copy(id="n06",text="Muzyka",box=Box60(30,200,120,280))
        val enabled=state.copy(id="n07",state="checked=true",box=Box60(120,215,170,270))
        val list=view.copy(items=view.items+other+enabled)
        val combined=requireNotNull(ScreenReading60.capture(list,page.id))
        val aloud=requireNotNull(combined.read(list))
        assertTrue(aloud,aloud.contains("Dźwięk. Wyłączone") && aloud.contains("Muzyka. Włączone"))
        assertNull(combined.read(list.copy(items=list.items-state)))
        assertNull(combined.read(list.copy(items=list.items.map { if(it==enabled)it.copy(state="checked=false") else it })))
        assertNull(ScreenReading60.capture(list.copy(items=list.items-other),page.id))
        assertNull(ScreenReading60.capture(list.copy(items=list.items+label.copy(id="n09")),page.id))
        val chosen=requireNotNull(ScreenReading60.capture(list,enabled.id))
        val row=requireNotNull(chosen.read(list))
        assertTrue(row,row.contains("Muzyka") && row.contains("Włączone") && !row.contains("Dźwięk"))
        assertNull(chosen.read(list.copy(items=list.items.map { if(it==other)it.copy(text="Dźwięk") else it })))
        val foreign=view.copy(items=listOf(page,label,state.copy(parent104=7)))
        assertFalse(ScreenReading60.capture(foreign,label.id)?.read(foreign).orEmpty().contains("Wyłączone"))
    }

    @Test fun localizedAudioKeepsOriginalTitleForFreshnessAndNeverTranslatesValues() {
        val lap=page.copy(text="Stopwatch")
        val alternate=pair.copy(items=listOf(lap,base,small))
        val proof=requireNotNull(ScreenReading60.capture(alternate,base.id))
        assertTrue(proof.read(alternate)!!.startsWith("Stoper. "))
        assertTrue(Navigation61.describe(alternate).startsWith("Stopwatch. "))
        assertNull(proof.read(alternate.copy(items=listOf(page.copy(text="Stoper"),base,small))))
        val unrelated=pair.copy(items=listOf(page.copy(text="My Stopwatch"),base,small))
        assertTrue(ScreenReading60.capture(unrelated,base.id)!!.read(unrelated)!!.startsWith("My Stopwatch. "))
    }

    @Test fun eitherPartOrPageYieldsBothWithFreshProof() {
        for (target in pair.items) {
            val proof=requireNotNull(ScreenReading60.capture(pair,target.id))
            val text=requireNotNull(proof.read(pair))
            assertTrue(text,text.contains("12 sekund i 46 setnych sekundy"))
            assertTrue(text,text.contains(page.text))
            assertNull(proof.read(pair.copy(items=listOf(page,base,small.copy(text="47")))))
            assertNull(proof.read(pair.copy(items=listOf(page,base))))
            assertNull(proof.read(pair.copy(items=listOf(page,base,small.copy(parent104=10)))))
        }
    }

    @Test fun noSynthesisedFractionFromUnrelatedOrEditableNumbers() {
        for (other in listOf(small.copy(display104=null), small.copy(editable=true),
            small.copy(box=Box60(130,300,250,460)),small.copy(ops=listOf("click")))) {
            val view=pair.copy(items=listOf(page,base,other))
            assertFalse(ScreenReading60.capture(view,base.id)?.read(view).orEmpty().contains("12 sekund i 46 setnych sekundy"))
        }
    }

    @Test fun noNakedSetupTimeWhenTheDisplayIsIncompleteOrContradictory() {
        val duration=base.copy(text="01h 00m 00s · 1 hour, 0 minutes, 0 seconds",display104=Display104.DURATION_INPUT)
        val pad=(0..9).map { base.copy(id="n1$it",text=it.toString(),display104=null,ops=listOf("click"),box=Box60(15*it,250,15*it+15,290)) }
        val view=pair.copy(items=listOf(page,duration)+pad)
        for (invalid in listOf(
            view.copy(items=view.items.dropLast(1)),
            view.copy(items=listOf(page,duration.copy(text="01h 00m 00s · 2 hours, 0 minutes, 0 seconds"))+pad),
            view.copy(items=view.items+duration.copy(id="n04"))
        )) for (target in listOf(page,duration)) {
            assertNull(ScreenReading60.capture(invalid,target.id))
        }
    }

    @Test fun distinguishDurationSetupFromActiveDisplay() {
        val duration=base.copy(text="00h 00m 00s · 0 hours, 0 minutes, 0 seconds",display104=Display104.DURATION_INPUT)
        val pad=(0..9).map { base.copy(id="n1$it",text=it.toString(),display104=null,ops=listOf("click"),box=Box60(15*it,250,15*it+15,290)) }
        val view=pair.copy(items=listOf(page,duration)+pad)
        for (target in listOf(page,duration)) {
            val proof=requireNotNull(ScreenReading60.capture(view,target.id))
            val text=requireNotNull(proof.read(view))
            assertTrue(text,text.contains("ustawiania"))
            assertFalse(text,text.contains("nie widać"))
            val other=base.copy(id="n21",text="10 minut",display104=null,box=Box60(0,320,200,360))
            assertFalse(proof.read(view.copy(items=view.items+other)).orEmpty().contains("nie widać"))
            assertTrue(text,text.contains("0 sekund"))
            assertNull(proof.read(view.copy(items=view.items.dropLast(1))))
        }
        val localized=view.copy(items=listOf(page.copy(text="Timer"),duration)+pad)
        assertTrue(ScreenReading60.capture(localized,duration.id)!!.read(localized)!!.startsWith("Minutnik. "))
        assertFalse(Navigation61.describe(view.copy(items=listOf(page,duration.copy(display104=null))+pad)).contains("ustawiania"))
    }
}
