package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Transit82Test {
    private val move=Move60("click","n03")
    private val cells=(1..3).map{n->Item60("n0$n","Karta $n","Tab",if(n==1)"selected" else "",
        Box60(n*80,0,n*80+80,40),if(n==1)emptyList() else listOf("click"),verifiedTab=true)}
    private val v=View60("org.reader",4,1,400,480,cells)
    @Test fun neverReportAnUnobservedTabOrAssumeSuccessFromChangedTree() {
        fun selected(n:Int)=v.copy(revision=2,items=cells.mapIndexed{i,k->k.copy(
            state=if(i==n)"selected" else "",ops=if(i==n)emptyList() else listOf("click"))})
        assertNull(Transit82.verdict(v,move,v))
        assertNull(Transit82.verdict(v,move,v.copy(revision=2)))
        assertEquals(false,Transit82.verdict(v,move,v.copy(revision=2),true))
        assertNull(Transit82.verdict(v,move,selected(1)))
        assertNull(Transit82.verdict(v,move,selected(2).copy(window=5)))
        assertEquals(true,Transit82.verdict(v,move,selected(2)))
    }
    @Test fun hintContainsOnlyIdentifiersOfOfferedMovesWithIndependentEvidence(){
        val foreign=move.copy(id="n09")
        val write=Move60("set_text","n04","sekret")
        val ranked=listOf(foreign,write,move)
        val scores=ranked.associateWith{-1}
        assertNull(Transit82.message(listOf(write),ranked,scores))
        assertNull(Transit82.message(listOf(move),ranked,mapOf(move to 0)))
        val message=Transit82.message(listOf(move),ranked,scores)!!
        assertTrue("n03" in message && "n09" !in message && "sekret" !in message)
    }
}
