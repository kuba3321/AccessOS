package pl.accessos

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

class HybridResume169Test {
    private val id = "a".repeat(32)
    private val otherId = "b".repeat(32)
    private val app = "x12345678_example"
    private val other = "x45678123_second"
    private val session = OwnerProtocol106.HybridSession()

    @Before fun androidJson() = assumeTrue(android.os.Build.VERSION.SDK_INT > 0)

    private fun packet(seq:Int, alias:String=app, task:String=id, image:String="/9j/2Q==") = JSONObject()
        .put("task",JSONObject().put("id",task).put("seq",seq))
        .put("screen",JSONObject().put("app",alias).put("image",image))

    @Test fun oneFreshDecisionAfterVerifiedWaitDoesNotPermitARepeatedMoveOrLoop() {
        val first=session.claim(packet(1),100)
        assertFalse(session.afterWait170(id,app,2,200,Move60("wait")))
        session.complete(first)
        assertFalse(session.afterWait170(id,app,2,200,Move60("click","n02")))
        assertFalse(session.afterWait170(id,other,2,200,Move60("wait")))
        assertTrue(session.afterWait170(id,app,2,200,Move60("wait")))
        session.complete(session.claim(packet(2),201))
        assertFalse(session.afterWait170(id,app,3,300,Move60("wait")))
        assertFalse(session.permitResume169(id,app,3,300))
        denied(packet(3),310)
    }

    private fun denied(packet:JSONObject, at:Long) {
        assertThrows(IllegalStateException::class.java) { session.claim(packet,at) }
    }

    @Test fun onlyAfterCompletionOnceForThisTaskAppAndImage() {
        assertFalse(session.permitResume169(id,app,1,90))
        val first = session.claim(packet(1),100)
        assertFalse(session.permitResume169(id,app,2,200))
        session.complete(first)
        denied(packet(2),150)
        assertFalse(session.permitResume169(otherId,app,2,200))
        assertFalse(session.permitResume169(id,other,2,200))
        assertFalse(session.permitResume169(id,app,3,200))
        assertFalse(session.permitResume169(id,app,2,100))
        assertTrue(session.permitResume169(id,app,2,200))
        assertFalse(session.permitResume169(id,app,2,210))
        session.complete(session.claim(packet(2),201))
        assertFalse(session.permitResume169(id,app,3,300))
        denied(packet(3),301)
        session.complete(session.claim(packet(3,image="/9gA/9k="),302))
        assertTrue(session.permitResume169(id,app,4,400))
        session.close()
        assertFalse(session.permitResume169(id,app,4,401))
        denied(packet(4,image="/9gA/9k="),402)
    }

    @Test fun wrongOrStaleAttemptConsumesTheExceptionEvenForChangedPixels() {
        for ((request,time) in listOf(packet(2) to 200L, packet(2,image="/9gA/9k=") to 199L,
                packet(3) to 201L, packet(2,other) to 201L, packet(2,task=otherId) to 201L)) {
            val run = OwnerProtocol106.HybridSession()
            run.complete(run.claim(packet(1),100))
            assertTrue(run.permitResume169(id,app,2,200))
            assertThrows(IllegalStateException::class.java) { run.claim(request,time) }
            assertFalse(run.permitResume169(id,app,2,202))
            assertThrows(IllegalStateException::class.java) { run.claim(packet(2),203) }
        }
    }

    @Test fun neitherExceptionCanOverwriteTheOther() {
        session.complete(session.claim(packet(1),100))
        assertTrue(session.permitResume169(id,app,2,200))
        session.verifiedReturn(id,other,app,3,210)
        session.complete(session.claim(packet(2),211))
        denied(packet(3),212)
        session.verifiedReturn(id,other,app,4,300)
        session.verifiedReturn(id,other,app,5,310)
        denied(packet(5),311)
        session.complete(session.claim(packet(4),312))
        session.verifiedReturn(id,other,app,6,400)
        assertFalse(session.permitResume169(id,app,5,410))
        denied(packet(5),411)
        session.complete(session.claim(packet(6),412))
    }
}
