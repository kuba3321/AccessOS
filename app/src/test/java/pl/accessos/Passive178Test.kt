package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Passive178Test {
    private val label = Item60("n01","Przewodnik","TextView","heading",Box60(8,24,320,76),emptyList())
    private val field = Item60("n02","","EditText","editable",Box60(10,100,330,160),
        listOf("click","long","set_text"),editable=true,vacant166=true)
    private val grant = Grant61("org.example.guide","signed",1,"Przewodnik",Access61.NAV)
    private fun page(editor:Item60=field,other:Item60=label) =
        View60(grant.pkg,8,7,360,760,listOf(other,editor))
    private fun hinted(hint:String) = field.copy(text=hint,emptyEditor=true,editorHint=hint)
    private fun unchanged(v:View60) = assertSame(v,Passive178.observe(v))

    @Test fun onlyAndroidProvedVacancyCanBecomeAnInertNonCitableRegion() {
        // A TYPE_NULL editor may have only the public hint in its native label.
        for(editor in listOf(field,hinted("Szukaj"),field.copy(text="Szukaj"))) {
            val v=page(editor)
            assertFalse(Mask62.whole171(v))
            val result=Passive178.observe(v)
            val marker=Item60(field.id,"","FrameLayout","",field.box,emptyList())
            assertEquals(v.copy(items=listOf(label,marker),localOcrVeto=true),result)
            assertTrue(Mask62.whole171(result))
            assertTrue(ImageGate104.public149(result,hybrid149=true))
            assertEquals(editor,v.items.last())
            assertSame(result,Passive178.observe(result))
            assertNull(ScreenReading60.capture(result,marker.id))
            assertFalse(Fields63.offer(result,marker))
            for(op in editor.ops)assertEquals(Decision60.DENY,Guard60.classify(marker,op,grant,result))
            assertFalse(HybridTarget151.supports(result))
            assertFalse(OwnerSurface133.eligible174(grant,result))
            assertFalse(OwnerSurface133.eligible(grant,result))
            assertNull(LocalVision104.area(result))
        }
    }

    @Test fun noInferenceFromNullOrIncompleteEditorMetadata() {
        for(editor in listOf(field.copy(vacant166=false),hinted("Szukaj").copy(vacant166=false),
            field.copy(editorText="treść"),field.copy(editorText=""),field.copy(emptyEditor=true),
            field.copy(editorHint="Szukaj"),hinted("Szukaj").copy(text="Klon"),
            field.copy(role="View"),field.copy(state="editable focused"),field.copy(state="masked editable"),
            field.copy(searchField=true),field.copy(nativeSearch152=true),field.copy(verifiedWrite=true),
            field.copy(ops=listOf("toggle")),field.copy(id=label.id),
            field.copy(box=label.box),field.copy(box=field.box.copy(right=361)))) unchanged(page(editor))
        val v=page()
        unchanged(v.copy(dialog=true))
        unchanged(v.copy(revision=-1))
        unchanged(v.copy(omitted161=listOf(label.box)))
        unchanged(v.copy(items=v.items+field.copy(id="n03")))
        unchanged(v.copy(items=v.items+field.copy(id="n03",vacant166=false)))
        unchanged(page(other=label.copy(role="WebView")))
        unchanged(page(other=label.copy(state="parent="+field.id)))
    }

    @Test fun removalCannotErasePrivacyWarningsOrUnmaskAMirroredHint() {
        for(text in listOf("Hasło","PIN","One-time code","Zaloguj się","Kod SMS","1234",
            "Nazwa użytkownika","E-mail","Token","Numer karty","Formularz","Submit")) {
            unchanged(page(hinted(text)))
            unchanged(page(field.copy(text=text)))
        }
        unchanged(page(hinted("Szukaj"),label.copy(text="Szukaj w katalogu")))
        unchanged(page(hinted("word"),label.copy(text="Pass")))
        unchanged(page(other=label.copy(text="Hasło")))
        unchanged(page(other=label.copy(text="Formularz")))
    }
}
