package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Fields108Test {
    private val page = Item60("n01","","ScrollView","",Box60(0,0,320,480),listOf("down"))
    private val search = Item60("n02","Szukaj","View","parent=n01 editable focused",
        Box60(16,60,304,120),listOf("click","set_text"),editable=true,emptyEditor=true,
        searchField=true,editorHint="Szukaj")
    private val form = View60("org.lab",7,1,320,480,listOf(page,search))
    private val grant = Grant61(form.pkg,"sha",1,"Lab",Access61.NAV)

    @Test fun verticalScrollParentDoesNotObscureAnEmptyFieldOrReplaceConfirmation() {
        for (field in listOf(search,search.copy(role="EditText",searchField=false,
            text="Tytuł",editorHint="Tytuł",state="parent=n01 editable"))) {
            val view = form.copy(items=listOf(page,field))
            assertEquals(Decision60.ASK,Guard60.classify(field,"set_text",grant,view))
            assertEquals(Decision60.DENY,Guard60.classify(field,"set_text",grant.copy(network=true),view))
            assertEquals(Decision60.DENY,Guard60.classify(field,"set_text",grant,view.copy(dialog=true)))
            val write = Move60("set_text",field.id,"Łąka")
            val filled = field.copy(emptyEditor=false,editorText="Łąka",text="Łąka · "+field.text)
            val fresh = view.copy(items=listOf(page,filled),revision=2)
            assertTrue(Guard60.applied(view,fresh,write))
            assertFalse(Fields63.offer(fresh,filled))
            assertFalse(HandsPolicy60.permits(view,view.copy(revision=2),write))
        }
    }

    @Test fun ambiguousParentAndInconsistentOrProtectedMetadataNeverExposeTheEditor() {
        for (bad in listOf(page.copy(id="n03"),page.copy(role="WebView"),page.copy(text="Logowanie"),
            page.copy(state="masked"),page.copy(ops=listOf("down","click")),page.copy(box=search.box),
            page.copy(box=page.box.copy(top=65)))) {
            assertFalse(Fields63.offer(form.copy(items=listOf(bad,search)),search))
        }
        val overlay = Item60("n03","","Button","",search.box,listOf("click"))
        assertFalse(Fields63.offer(form.copy(items=form.items+overlay),search))
        assertFalse(Fields63.offer(form.copy(items=form.items+page),search))
        for (field in listOf(search.copy(editorText="Treść"),search.copy(editorHint="Hasło"),
            search.copy(state="editable parent=n01"),search.copy(state="parent=n01 editable masked"),
            search.copy(text="Kod dostępu",editorHint="Kod dostępu"))) {
            assertFalse(Fields63.offer(form.copy(items=listOf(page,field)),field))
        }
    }

    @Test fun aShortWriteAlsoRequiresAnExactCompleteQuote() {
        val goal = "Wpisz „Żółta łąka” w polu."
        assertTrue(Fields63.fromGoal("Żółta łąka",goal))
        assertFalse(Fields63.fromGoal("Żółta",goal))
        assertFalse(Fields63.fromGoal("żółta łąka",goal))
        assertFalse(Fields63.fromGoal("łąka",goal))
    }

    @Test fun anOrdinaryLookingFragmentDoesNotMakeASecretGoalSafe() {
        val goal = "Wpisz hasło „Żółta łąka”"
        val value = "Żółta łąka"
        val start = goal.indexOf(value)
        assertFalse(Fields63.fromGoal(value,goal))
        assertFalse(Fields63.fromGoal101(value,goal))
        assertNull(Fields63.fragment101(goal,start,start+value.length))
    }
}
