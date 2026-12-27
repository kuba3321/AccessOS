package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Paths82Test {
    private val grant = Grant61("org.example.reader", "a".repeat(64), 5, "Atlas", Access61.NAV)
    private val list = Item60("n01", "", "RecyclerView", "", Box60(0,100,300,600), listOf("up","down"))
    private val title = Item60("n02", "Rozdział", "TextView", "parent=n01", Box60(10,110,180,180), emptyList())
    private val view = View60(grant.pkg, 1, 7, 300, 600, listOf(list,title))
    private val next = view.copy(revision=8,items=listOf(list.copy(ops=listOf("up")),title))
    private val one = "1".repeat(32)
    private val two = "2".repeat(32)
    private val up = Move60("up",list.id)
    private val down = Move60("down",list.id)
    private val choices = listOf(up,down)
    private val day = 86_400_000L
    private val now = 100L * day
    private val empty = byteArrayOf()

    private fun record(data:ByteArray=empty, session:String=one, success:Boolean=true, at:Long=now) =
        Paths82.learn(data,grant,view,down,if (success) next else view,success,session,at)
    private fun ranked(data:ByteArray, at:Long=now) = Paths82.hints(data,grant,view,choices,at)

    @Test fun firstScreenRequiresIndependentConfirmationAndExpiresWithoutUse() {
        val once = record()
        assertEquals(1,Paths82.count(once))
        assertEquals(setOf(list.id),Paths82.known(once,grant,view,choices,now))
        assertTrue(Paths82.known(once,grant,view,listOf(up),now).isEmpty())
        assertEquals(mapOf(down to 0),Paths82.score(once,grant,view,choices,now))
        assertEquals(choices,ranked(record(once)))
        val twice = record(once,two)
        assertEquals(mapOf(down to -1),Paths82.score(twice,grant,view,listOf(down),now))
        assertEquals(listOf(down,up),ranked(twice))
        assertEquals(listOf(up),Paths82.hints(twice,grant,view,listOf(up),now))
        assertEquals(choices,ranked(twice,now-1))
        assertEquals(choices,ranked(twice,now+30*day))
        assertArrayEquals(empty,Paths82.prune(twice,now+30*day))
    }

    @Test fun twoFailuresDemoteUntilSuccessOrOneWeek() {
        val once = record(success=false)
        val twice = record(once,two,false)
        fun hint(data:ByteArray, time:Long=now) = Paths82.hints(data,grant,view,choices.reversed(),time)
        assertEquals(choices.reversed(),hint(once))
        assertEquals(mapOf(down to 1),Paths82.score(twice,grant,view,choices,now))
        assertEquals(choices,hint(twice))
        assertEquals(choices.reversed(),hint(twice,now+7*day))
        assertEquals(choices.reversed(),hint(record(twice)))
        assertArrayEquals(empty,Paths82.prune(twice,now+7*day))
    }

    @Test fun privateContentWindowCoordinatesAndIdentifiersAreAbsentEvenFromHashes() {
        val changed = view.copy(window=8,revision=9,items=listOf(
            title.copy(text="Inna treść",id="n88",state="parent=n99",box=Box60(90,120,190,190)),
            list.copy(id="n99",ops=list.ops.reversed())))
        val end = changed.copy(revision=10,items=listOf(changed.items.first(),changed.items.last().copy(ops=listOf("up"))))
        val fresh = down.copy(id="n99")
        val data = Paths82.learn(empty,grant,changed,fresh,end,true,one,now)
        assertTrue(data.isNotEmpty())
        assertArrayEquals(record(),data)
        assertEquals(listOf(fresh,up.copy(id="n99")),Paths82.hints(record(data,two),grant,changed,
            listOf(up.copy(id="n99"),fresh),now))
        assertNotEquals(Paths82.structure(grant,view),Paths82.structure(grant,view.copy(items=listOf(list,title.copy(state="")))))
    }

    @Test fun grantChangesAndUnsafeInputsNeverCarryHints() {
        val data = record(record(),two)
        assertTrue(Paths82.scope(grant).matches(Regex("[0-9a-f]{64}")))
        for (different in listOf(grant.copy(version=6),grant.copy(pkg="org.example.another"),
            grant.copy(mode=Access61.VISUAL),grant.copy(signer="b".repeat(64)),
            grant.copy(network=true),grant.copy(autoTabs=true))) {
            assertNotEquals(Paths82.scope(grant), Paths82.scope(different))
            assertEquals(choices,Paths82.hints(data,different,view.copy(pkg=different.pkg),choices,now))
        }
        for (bad in listOf(title.copy(editable=true),title.copy(state="masked"),title.copy(role="WebView"),
            title.copy(text="Kup"),title.copy(text="Hasło"),title.copy(editorText="Dane"),title.copy(state="parent=n02"),
            title.copy(id=list.id),title.copy(ops=listOf("toggle")))) {
            val unsafe = view.copy(items=listOf(list,bad))
            assertNull(Paths82.structure(grant,unsafe))
            assertArrayEquals(empty, Paths82.learn(empty,grant,view,down,unsafe,true,one,now))
        }
        assertNull(Paths82.structure(grant.copy(network=true),view))
        assertNull(Paths82.structure(grant,view.copy(dialog=true)))
        assertNull(Paths82.motion(grant,view,down.copy(value="Dane")))
        assertNull(Paths82.motion(grant,view.copy(items=listOf(list,list.copy(id="n03"))),down))
        assertEquals(choices,ranked(data.copyOf(data.size-1)))
        assertEquals(0,Paths82.count(data.copyOf(data.size-1)))
        assertEquals(0,Paths82.count(ByteArray(8193)))
    }

    @Test fun tabNeedsUnambiguousDestinationAndVerifiedSelection() {
        val a = Item60("n03","Zbiory","Tab","selected",Box60(0,0,100,90),emptyList(),verifiedTab=true)
        val b = a.copy(id="n04",text="Spis",state="",box=Box60(100,0,200,90),ops=listOf("click"))
        val before = view.copy(items=view.items+listOf(a,b))
        val after = next.copy(items=next.items+listOf(a.copy(state="",ops=b.ops),b.copy(state="selected",ops=emptyList())))
        val click = Move60("click",b.id)
        fun learn(data:ByteArray,session:String,end:View60)=Paths82.learn(data,grant,before,click,end,true,session,now)
        assertArrayEquals(empty,learn(empty,one,before))
        val data=learn(learn(empty,one,after),two,after)
        assertEquals(listOf(click,down),Paths82.hints(data,grant,before,listOf(down,click),now))
        val external = before.copy(items=view.items+listOf(a,b).map { it.copy(verifiedTab=false,externalTab=true) })
        assertNull(Paths82.motion(grant,external,click))
        assertNotNull(Paths82.motion(grant.copy(autoTabs=true),external,click))
        val third = b.copy(id="n05",text="Plan",box=Box60(200,0,300,90))
        val ambiguous = before.copy(items=before.items+third)
        assertNull(Paths82.motion(grant,ambiguous,click))
        val icon = title.copy(id="n06",role="ImageView",state="parent="+b.id)
        val unique = ambiguous.copy(items=ambiguous.items+icon)
        val end = after.copy(items=after.items+listOf(third,icon))
        fun learnThree(data:ByteArray,session:String)=Paths82.learn(data,grant,unique,click,end,true,session,now)
        val learned = learnThree(learnThree(empty,one),two)
        assertEquals(mapOf(click to -1),Paths82.score(learned,grant,unique,listOf(click),now))
        val sameIcon = icon.copy(id="n07",state="parent="+third.id,text="Inny obraz")
        assertNull(Paths82.motion(grant,unique.copy(items=unique.items+sameIcon),click))
        assertNull(Paths82.motion(grant,before.copy(items=view.items+listOf(a,b.copy(verifiedTab=false))),click))
    }
}
