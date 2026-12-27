package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Identity90Test {
    @Test fun rebindAndLockInvalidateOldProof() {
        val scope = Epoch90()
        val lease = scope.now()
        assertTrue(lease.current)
        scope.advance()
        assertFalse(lease.current)
        assertTrue(scope.now().current)
    }

    @Test fun interruptedOperationsAreNotReusable() {
        val scope = Epoch90()
        val proof = Permit90(scope.now(), 100, "operation-a")
        assertFalse(proof.consume(101, "operation-b"))
        assertFalse(proof.consume(102, "operation-a"))
        assertFalse(Permit90(scope.now(), 100, "a").consume(120101, "a"))
        val once=Permit90(scope.now(),1,"a")
        assertTrue(once.consume(2,"a"))
        assertFalse(once.consume(3,"a"))
        val pending=Permit90(scope.now(),1,"a")
        scope.advance()
        assertFalse(pending.consume(4,"a"))
    }
}
