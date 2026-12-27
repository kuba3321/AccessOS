package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Revision179Test {
    private val first=View60("pkg",9,5,540,960,emptyList())
    @Test fun resumedCorrectedReadAllowsThePromptThenOnlyOneInFlightCommand() {
        val window=Revision179.FinalRead()
        assertFalse(window.permits("unclear",true))
        assertFalse(window.permits("status",true))
        assertTrue(window.permits("confirm",true))
        assertTrue(window.permits("reject",true))
        assertTrue(window.accepts(asking=true,submitted=false))
        assertFalse(window.accepts(asking=false,submitted=false))
        assertTrue(window.accepts(asking=false,submitted=true))
        assertTrue(window.consume())
        assertTrue(window.permits("status",false))
        assertFalse(window.permits("correct",false))
        assertFalse(window.accepts(asking=false,submitted=true))
        assertFalse(window.accepts(asking=true,submitted=false))
        assertFalse(window.consume())
    }
    @Test fun changingThePublicWindowOrItsLocationInvalidatesSpeechEvenWithoutANode() {
        val pin=Revision179.Window(first)
        assertTrue(pin.matches(first.copy(revision=6)))
        for (next in listOf(first.copy(pkg="other"),first.copy(window=3),first.copy(dialog=true),
            first.copy(width=539),first.copy(window162=Box60(0,20,540,980))))assertFalse(pin.matches(next))
    }
    @Test fun revisionNeedsNegotiationAndARealDispatchedFrame() {
        val active=Voice61Turn("fragment",null,false)
        fun authorized(turn:Voice61Turn, sent:Boolean=true, paused:Boolean=false, opted:Boolean=true)=
            Revision179.offer(turn,opted,sent,paused)
        assertTrue(authorized(active))
        assertTrue(authorized(Voice61Turn("fragment",null,true),paused=true))
        assertFalse(authorized(active,sent=false))
        assertFalse(authorized(active,paused=true))
        assertFalse(authorized(active,opted=false))
        assertFalse(authorized(Voice61Turn("fragment","ticket",false)))
        assertFalse(authorized(Voice61Turn("fragment",null,true,true),paused=true))
    }
}
