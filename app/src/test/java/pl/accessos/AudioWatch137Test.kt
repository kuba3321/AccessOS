package pl.accessos

import org.junit.Assert.assertEquals
import org.junit.Test

class AudioWatch137Test {
    @Test fun onlyAnActualInspectionOfThisPendingViewCountsForTheIdlePoll() {
        val poll=AudioWatch137()
        val call=Any()
        assertEquals(0L,poll.next(1000,call,3,7))
        poll.inspected(1000,call,3,7)
        assertEquals(350L,poll.next(1000,call,3,7))
        assertEquals(1L,poll.next(1349,call,3,7))
        assertEquals(0L,poll.next(1350,call,3,7))
        assertEquals(0L,poll.next(999,call,3,7))
        assertEquals(0L,poll.next(1001,null,3,7))
        assertEquals(0L,poll.next(1001,Any(),3,7))
        assertEquals(0L,poll.next(1001,call,4,7))
        assertEquals(0L,poll.next(1001,call,3,8))
    }
}
