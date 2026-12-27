package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Explore83Test {
    private val grant = Grant61("org.example.demo", "signed", 3, "Demo", Access61.NAV, autoTabs = true)
    private val labels = listOf("Opis", "Mapa", "Trasy", "Widoki", "Zbiory", "Katalog",
        "Drzewa","Kwiaty","Lasy","Góry","Jeziora","Ptaki","Rzeki","Doliny","Parki","Wyspy")
    private fun screen(selected: Int = 0, count: Int = 3, system: Boolean = false) =
        View60(if (system) Apps60.packages.getValue("clock") else grant.pkg, 7, selected.toLong(),
            maxOf(600,count*90), 700, labels.take(count).mapIndexed { i, label ->
                Item60("n0${i + 1}", label, "Tab", if (i == selected) "selected" else "",
                    Box60(i * 90, 0, i * 90 + 90, 40), if (i == selected) emptyList() else listOf("click"),
                    verifiedTab = system, externalTab = !system)
            })

    private val map = Move60("click", "n02")
    private val routes = Move60("click", "n03")

    @Test fun liveOfferAndHistoryCannotIntroduceActions() {
        val x = Explore83(grant)
        val v = screen()
        assertEquals(listOf(map, routes), x.options(v))
        assertEquals(routes, x.next(v, x.options(v), setOf("n02", "n04")))
        assertNull(Explore83(grant).next(v, listOf(map.copy(value = "x"), Move60("back"), Move60("click", "n04"))))
        assertEquals(map, Explore83(grant).next(v, listOf(map), setOf("n02")))
    }
    private fun View60.replace(index: Int, change: (Item60) -> Item60) =
        copy(items = items.mapIndexed { i, item -> if (i == index) change(item) else item })

    @Test fun onlyPinnedSystemTabsCanUseNavigationWithoutExtraExternalOptIn() {
        val s = screen(system = true)
        val system = grant.copy(pkg = s.pkg, autoTabs = false)
        val x = Explore83(system)
        assertEquals(listOf(map, routes), x.options(s))
        assertTrue(x.options(s.replace(2) { it.copy(box = s.items.first().box) }).isEmpty())
        assertTrue(Explore83(grant).options(s.copy(pkg = grant.pkg)).isEmpty())
        for (invalid in listOf(grant.copy(autoTabs = false), grant.copy(network = true),
            grant.copy(mode = Access61.READ), grant.copy(pkg = "other"))) {
            assertTrue(Explore83(invalid).options(screen()).isEmpty())
        }
    }

    @Test fun rejectsUntrustedGroupsAndSensitiveViewsWithoutSpeakingCaptions() {
        val v = screen()
        val field = Item60("n04", "Dowolny tekst", "EditText", "", Box60(1, 41, 90, 90), emptyList())
        for (bad in listOf(
            v.copy(dialog = true), v.copy(items = v.items + field),
            v.copy(items = v.items + field.copy(role = "WebView")),
            v.copy(items = v.items + field.copy(role = "TextView", text = "Kod SMS")),
            v.replace(2) { it.copy(text = "Zatwierdź") },
            v.replace(2) { it.copy(text = "Adres") },
            v.replace(2) { it.copy(text = "konto@demo.example") },
            v.replace(2) { it.copy(state = "masked") },
            v.replace(2) { it.copy(role = "Button") },
            v.replace(2) { it.copy(id = "n02") },
            v.replace(2) { it.copy(text = "mapa") },
            v.replace(2) { it.copy(ops = listOf("click", "down")) },
            v.replace(2) { it.copy(state = "selected", ops = emptyList()) }
        )) {
            val x = Explore83(grant)
            assertTrue(x.options(bad).isEmpty())
            assertNull(x.next(bad, listOf(map)))
            assertFalse(x.summary().contains("Mapa"))
        }
    }

    @Test fun subsequentScreenMustConfirmTheSelectedTargetInTheSameStripAndWindow() {
        val v = screen()
        val after = screen(1)
        val x = Explore83(grant)
        assertEquals(map, x.next(v, x.options(v)))
        assertTrue(x.confirmed(v, after, map))
        assertFalse(x.confirmed(v, after, map.copy(op = "long")))
        assertFalse(x.confirmed(v, after.copy(window = 9), map))
        assertFalse(x.confirmed(v, screen(2), map))
        assertFalse(x.confirmed(v, after.replace(0) { it.copy(text = "Inny") }, map))
        assertNull(x.next(screen(2), listOf(map)))
        assertNull(x.next(after, listOf(routes)))
        assertFalse(x.summary().contains("Mapa"))
    }

    @Test fun noRetryOrReverseAndSummaryNeverContainsPageText() {
        val x = Explore83(grant)
        val extra = Item60("n04", "Nie czytaj", "Button", "", Box60(1, 41, 90, 90), listOf("click"))
        var prior:Pair<View60,Move60>?=null
        for (n in 0..2) {
            val v = screen(n).let { it.copy(items = it.items + extra) }
            prior?.let { (before,move) -> assertTrue(x.confirmed(before,v,move)) }
            val live = x.options(v)
            assertFalse(live.contains(Move60("click", "n04")))
            val chosen=x.next(v,live)
            assertEquals(listOf(map, routes, null)[n], chosen)
            prior=chosen?.let { v to it }
        }
        assertTrue(x.summary().contains("Mapa"))
        assertTrue(x.summary().contains("Trasy"))
        assertFalse(x.summary().contains(extra.text))
    }

    @Test fun atMostFourSwitchesAndNoAutomaticRestart() {
        val x = Explore83(grant)
        for (n in 0..4) {
            val v = screen(n, 6)
            val chosen = x.next(v, x.options(v))
            if (n < 4) {
                assertEquals(Move60("click", "n0${n + 2}"), chosen)
                assertTrue(x.confirmed(v,screen(n+1,6),checkNotNull(chosen)))
            }
            else assertNull(chosen)
        }
        assertTrue(x.summary().contains("wynosi 4."))
        assertNull(x.next(screen(), listOf(map)))
    }

    @Test fun selectedTitleWithoutVerifiedTransitionNeverCountsOffline() {
        val x=Explore83(grant)
        val first=screen()
        val after=screen(1)
        assertEquals(map,x.next(first,x.options(first)))
        assertNull(x.next(after,x.options(after)))
        assertFalse(x.verified())
        assertFalse(x.summary().contains("Mapa"))
    }

    private fun longer(g:Grant61=grant,steps:Int=12,list:Boolean=false)=
        Explore83(g,networkApproved=g.network,listOnly=list,extended=true,steps=steps)

    @Test fun elevenFreshTransitionsInTwelveStepsLeaveTheFinalObservationToReport() {
        val x=longer()
        val runtime=Runtime60(12,110_000) { 0L }
        for(n in 0..11){
            val v=screen(n,16)
            assertTrue(runtime.observe(v,grant))
            val offer=x.options(v).filter { runtime.allows(v,it) }
            val m=x.next(v,offer,remainingMs=100_000)
            if(n==11){
                assertNull(m)
                assertTrue(x.verified())
                assertTrue(x.summary().contains("wynosi 11."))
                assertTrue(x.summary().contains("Ptaki"))
                return
            }
            assertEquals(Move60("click","n0"+(n+2)),m)
            runtime.sent(v,checkNotNull(m))
            runtime.accepted(v,m)
            assertTrue(x.confirmed(v,screen(n+1,16),m))
        }
    }

    @Test fun longerVisitsCannotUpgradeOtherGrantsOrReuseUnverifiedViews() {
        val first=screen()
        val next=screen(1)
        for(g in listOf(grant.copy(network=true),grant.copy(mode=Access61.VISUAL),
            grant.copy(mode=Access61.READ),grant.copy(assisted95=true),grant.copy(autoTabs=false),
            grant.copy(signer=""),grant.copy(label="Bank"),grant.copy(pkg=Apps60.packages.getValue("clock"))))
            assertTrue(longer(g).options(first.copy(pkg=g.pkg)).isEmpty())
        assertTrue(longer(list=true).options(first).isEmpty())
        assertTrue(longer(steps=10).options(first).isEmpty())
        val short=longer()
        assertNull(short.next(first,short.options(first),remainingMs=1))
        assertFalse(short.verified())
        assertTrue(short.summary().contains("czasu"))
        val x=longer()
        val m=checkNotNull(x.next(first,x.options(first),remainingMs=90_000))
        assertFalse(x.confirmed(first.copy(width=700),next.copy(width=700),m))
        assertFalse(x.confirmed(first,next.copy(height=850),m))
        assertTrue(x.confirmed(first,next,m))
        assertNull(x.next(next.copy(revision=5),x.options(next),remainingMs=90_000))
        assertFalse(x.verified())
        val stopped=longer()
        stopped.next(first,stopped.options(first),remainingMs=90_000)
        stopped.stop()
        assertFalse(stopped.confirmed(first,next,map))
        assertTrue(stopped.options(next).isEmpty())
        assertFalse(stopped.summary().contains("Mapa"))
    }

    @Test fun timeReservedForReportAndNoExtraActionOnAChangedOrPrivateScreen() {
        val x=longer()
        val first=screen()
        val next=screen(1)
        val m=checkNotNull(x.next(first,x.options(first),remainingMs=80_000))
        assertTrue(x.confirmed(first,next,m))
        assertNull(x.next(next,x.options(next),remainingMs=18_000))
        assertTrue(x.summary().contains("wynosi 1."))
        assertTrue(x.summary().contains("czasu"))
        assertTrue(longer().options(first.replace(2){ it.copy(text="Profil") }).isEmpty())
    }
}
