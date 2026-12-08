package com.vivek.reclaim.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FocusRulesTest {
    private val minute = 60_000L
    private val hour = 60 * minute

    private fun session(start: Long, end: Long, anchorWall: Long = 0L, anchorElapsed: Long = 0L, boot: Int = -1) =
        FocusSession("a", start, end, setOf("com.x.pdf"), anchorWall, anchorElapsed, boot)

    @Test
    fun encodeAndDecode_roundTrip() {
        val s = session(1_000, 2_000_000, anchorWall = 500, anchorElapsed = 700, boot = 12)
        assertEquals(s, FocusRules.decode(FocusRules.encode(s)))
    }

    @Test
    fun decode_rejectsBrokenLines() {
        assertNull(FocusRules.decode(""))
        assertNull(FocusRules.decode("a|b|c"))
        assertNull(FocusRules.decode("a|x|2|3|4|5|"))
    }

    @Test
    fun decode_acceptsNoExtraApps() {
        val s = FocusSession("id", 1, 2, emptySet(), 3, 4, 5)
        assertEquals(emptySet<String>(), FocusRules.decode(FocusRules.encode(s))?.allowed)
    }

    @Test
    fun active_onlyBetweenStartAndEnd() {
        val s = session(10 * hour, 12 * hour)
        assertFalse(FocusRules.isActive(s, 10 * hour - 1))
        assertTrue(FocusRules.isActive(s, 10 * hour))
        assertTrue(FocusRules.isActive(s, 12 * hour - 1))
        assertFalse(FocusRules.isActive(s, 12 * hour))
    }

    @Test
    fun effectiveNow_ignoresWallClockChangesWhileTheSamePhoneBootRuns() {
        // Made at wall 9h / uptime 1h. Two hours later the wall clock was set back to 1h, but uptime says 3h.
        val s = session(10 * hour, 11 * hour, anchorWall = 9 * hour, anchorElapsed = 1 * hour, boot = 7)
        val now = FocusRules.effectiveNow(s, wallNow = 1 * hour, elapsedNow = 3 * hour, bootCount = 7)
        assertEquals(11 * hour, now)
    }

    @Test
    fun effectiveNow_usesWallClockAfterARestart() {
        val s = session(10 * hour, 11 * hour, anchorWall = 9 * hour, anchorElapsed = 1 * hour, boot = 7)
        assertEquals(10 * hour + 30 * minute, FocusRules.effectiveNow(s, wallNow = 10 * hour + 30 * minute, elapsedNow = 5 * hour, bootCount = 8))
    }

    @Test
    fun activeSession_findsTheRunningOne() {
        val past = session(1 * hour, 2 * hour).copy(id = "past")
        val running = session(9 * hour, 11 * hour).copy(id = "running")
        val later = session(20 * hour, 21 * hour).copy(id = "later")
        val found = FocusRules.activeSession(listOf(past, running, later), wallNow = 10 * hour, elapsedNow = 0, bootCount = 1)
        assertEquals("running", found?.id)
        assertNull(FocusRules.activeSession(listOf(past, later), 10 * hour, 0, 1))
    }

    @Test
    fun millisUntilNextStart_isTheSoonestFutureStart() {
        val a = session(12 * hour, 13 * hour)
        val b = session(11 * hour, 12 * hour)
        assertEquals(1 * hour, FocusRules.millisUntilNextStart(listOf(a, b), 10 * hour, 0, 1))
        assertNull(FocusRules.millisUntilNextStart(listOf(a), 14 * hour, 0, 1))
    }

    @Test
    fun canRemove_notWhileRunning() {
        val s = session(10 * hour, 12 * hour)
        assertTrue(FocusRules.canRemove(s, 9 * hour))
        assertFalse(FocusRules.canRemove(s, 11 * hour))
        assertTrue(FocusRules.canRemove(s, 12 * hour))
    }

    @Test
    fun validate_checksLengthAndTime() {
        val now = 10 * hour
        assertNull(FocusRules.validate(now, now + hour, now, 0))
        assertNull(FocusRules.validate(now + hour, now + 3 * hour, now, 5))
        assertNotNull(FocusRules.validate(now + hour, now + hour, now, 0))
        assertNotNull(FocusRules.validate(now + hour, now + hour + 2 * minute, now, 0))
        assertNotNull(FocusRules.validate(now, now + 13 * hour, now, 0))
        assertNotNull(FocusRules.validate(now - 2 * hour, now - hour, now, 0))
        assertNotNull(FocusRules.validate(now - 10 * minute, now + hour, now, 0))
        assertNotNull(FocusRules.validate(now, now + hour, now, FocusRules.MAX_SESSIONS))
    }

    @Test
    fun allowed_isAlwaysAllowedOrChosenForTheSession() {
        val s = session(0, hour)
        assertTrue(FocusRules.isAllowedDuring("com.x.pdf", s, setOf("launcher")))
        assertTrue(FocusRules.isAllowedDuring("launcher", s, setOf("launcher")))
        assertFalse(FocusRules.isAllowedDuring("com.instagram.android", s, setOf("launcher")))
    }
}
