package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Visual174Test {
    private val grant = Grant61("tools.canvas","signed",1,"Plansza",Access61.NAV)
    private val page = View60(grant.pkg,4,8,400,800,emptyList(),window162=Box60(20,90,420,890))
    private val screen = Box60(0,0,400,800)
    private val region = Box60(80,400,320,560)
    private val tap = Move60("tap_image",value="Zielone pole",box=region)
    private fun photo(at:Long, v:View60=page):Photo60 {
        val jpeg = byteArrayOf(1,2,3)
        return Photo60(v,jpeg,Ground60.stamp(jpeg),at,"a".repeat(44))
    }

    @Test fun shiftedWindowDoesNotChangeLocalStrokeOrExtendTheLegacyContract() {
        val first=photo(100)
        val latest=photo(120)
        for ((op,expected) in mapOf(
            "tap_image" to Stroke61(200,480,200,480), "hold_image" to Stroke61(200,480,200,480),
            "swipe_up" to Stroke61(200,533,200,427), "swipe_down" to Stroke61(200,427,200,533),
            "swipe_left" to Stroke61(280,480,120,480), "swipe_right" to Stroke61(120,480,280,480)
        )) {
            val m=tap.copy(op=op)
            assertTrue(Visual61.proposal174(page,m))
            assertTrue(requireNotNull(Visual61.question174(page,m)).contains("raz"))
            assertEquals(expected,Visual61.plan174(first,latest,page,m,screen,emptyList(),screen,125,true))
            assertEquals(region,Visual61.effectTarget(first,latest,m))
            assertNull(Visual61.plan(first,latest,page,m,screen,emptyList(),screen,125,true))
        }
        fun plan(v:View60=page,blocked:List<Box60> = emptyList(),now:Long=125,ok:Boolean=true) =
            Visual61.plan174(first,latest,v,tap,screen,blocked,screen,now,ok)
        assertNull(plan(page.copy(window162=Box60(0,90,400,890))))
        assertNull(plan(blocked=listOf(region)))
        assertNull(plan(now=2621))
        assertNull(plan(ok=false))
    }

    @Test fun onlyALocallyMeasuredDragCanReachConfirmation() {
        val move=Move60("drag_slider",value="Skala",box=Box60(80,400,320,460),percent=75)
        val track=Track63(100,300,430,140,SliderProfile63(20,20,4,80))
        assertTrue(Visual61.proposal174(page,move))
        assertNull(Visual61.question174(page,move))
        val measured=move.copy(track=track)
        assertTrue(runCatching { Shape63.measure(move,photo(100),hybrid149=true) }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(runCatching { Shape63.measure(measured,photo(100),hybrid149=true,gesture174=true) }
            .exceptionOrNull() is IllegalArgumentException)
        assertTrue(requireNotNull(Visual61.question174(page,measured)).contains("75"))
        assertEquals(Stroke61(140,430,250,430),
            Visual61.plan174(photo(100),photo(120),page,measured,screen,emptyList(),screen,140,true))
        for (invalid in listOf(move.copy(percent=100),move.copy(track=track.copy(thumb=250)),
            move.copy(track=track.copy(profile=null)),move.copy(track=track.copy(left=60)),tap.copy(track=track)))
            assertFalse(Visual61.proposal174(page,invalid))
    }

    @Test fun neverPromptForUnsafeOrMalformedProposals() {
        for (bad in listOf(tap.copy(op="tap"),tap.copy(id="n01"),tap.copy(percent=25),
            tap.copy(chart="test"),tap.copy(box=screen),tap.copy(box=Box60(5,5,80,80)),
            tap.copy(value="Potwierdź przelew"),tap.copy(value="PIN"),tap.copy(value="Kup"),
            tap.copy(value="Ukończono"),tap.copy(value="Tak. Kontynuuj?"))) {
            assertNull(Visual61.question174(page,bad))
        }
    }

    @Test fun oneRefreshBindsTheExactRawPixelsAndWindowUntilRevocation() {
        val before=photo(100)
        val registry=PostGestureCapture()
        var consent=true
        val session=requireNotNull(registry.approval174(page,Access96.OWNER,grant) { consent })
        registry.approved(before,session)
        assertSame(session,registry.begin(before,Access96.OWNER,grant,tap,105))
        assertNull(registry.begin(before,Access96.OWNER,grant,tap,106))
        fun sample(at:Long,change:Boolean) = requireNotNull(PostGestureCapture.target(before,tap)).also {
            assertTrue(it.sample(page,emptyList(),at) { x,y,row ->
                assertEquals(region.left,x)
                assertTrue(y in region.top until region.bottom)
                row.fill(if(change) 5 else 4)
            })
        }
        val base=sample(120,false)
        assertTrue(registry.bind(before,grant,photo(120),base))
        assertSame(session,registry.take(before))
        assertNull(registry.take(before))
        assertTrue(session.eligible(before,tap,page,130))
        assertFalse(session.eligible(before,tap,page.copy(window162=Box60(0,90,400,890)),130))
        assertFalse(base.changed(before,photo(130),sample(130,false)))
        assertTrue(base.changed(before,photo(130),sample(130,true)))
        consent=false
        assertFalse(session.eligible(before,tap,page,131))
        consent=true
        assertFalse(session.current())
    }
}
