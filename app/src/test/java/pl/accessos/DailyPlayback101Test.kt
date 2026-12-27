package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class DailyPlayback101Test {
    private val heard = mutableListOf<String>()
    private val notices = mutableListOf<String>()
    private var done: ((Boolean)->Unit)? = null
    private var current = true
    private var failNow = false
    private val voice = object: Voice {
        override fun say(text:String,speed:Float,started:()->Unit,done:(Boolean)->Unit) {
            heard += text
            if (failNow) error("test voice unavailable")
            started()
            this@DailyPlayback101Test.done = done
        }
        override fun stop() {}
    }
    private val reading = DailyPlayback101(listOf("Pierwsze.","Drugie.","Trzecie."))
    private fun play() = reading.play(voice,{ current }) { notices += it }

    @Test fun failedClipKeepsPositionAndOffersActionWithoutSpeakingMoreContent() {
        play()
        done!!(true)
        val failed = done!!
        failed(false)
        failed(true)
        assertTrue(notices.last().contains("Wznów"))
        assertTrue(heard.last().contains("Wznów"))
        assertFalse(heard.contains("Trzecie."))
        play()
        assertEquals("Drugie.",heard.last())
        done!!(true)
        assertEquals("Trzecie.",heard.last())
        done!!(true)
        assertTrue(notices.last().contains("Koniec"))
    }
    @Test fun stopSuppressesDelayedFailureAndSuccess() {
        play()
        current=false
        done!!(false)
        done!!(true)
        assertEquals(listOf("Pierwsze."),heard)
        assertFalse(notices.any { it.contains("Wznów") })
    }
    @Test fun synchronousExceptionLeavesAccessibleStatusAndExplicitSkip() {
        failNow=true
        play()
        assertTrue(notices.last().contains("Wznów"))
        failNow=false
        reading.move(1)
        play()
        assertEquals("Drugie.",heard.last())
    }

    @Test fun locationIsReadOnlyAndTracksTheFirstUnfinishedFragment() {
        play()
        done!!(true)
        val info=reading.location()
        assertTrue(info.contains("2 z 3") && info.contains("Drugie."))
        assertFalse(info.contains("Trzecie."))
        play()
        assertEquals("Drugie.",heard.last())
        done!!(true)
        done!!(true)
        assertTrue(reading.location().contains("Koniec"))
    }
}
