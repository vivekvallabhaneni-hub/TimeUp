package com.vivek.reclaim.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class BackupDecisionTest {
    private fun decide(
        accessibilityRunning: Boolean = false,
        front: String? = "com.instagram.android",
        focusActive: Boolean = false,
        allowedInFocus: Boolean = false,
        limitActive: Boolean = true,
        frontIsLimited: Boolean = true,
        limitReached: Boolean = true,
    ) = BackupDecision.coverReason(
        accessibilityRunning, front, "com.vivek.reclaim", focusActive, allowedInFocus, limitActive, frontIsLimited, limitReached,
    )

    @Test
    fun coversALimitedAppOnceTheLimitIsReached() {
        assertEquals(CoverReason.DAILY_LIMIT, decide())
    }

    @Test
    fun staysOutOfTheWayWhileAccessibilityIsRunning() {
        assertEquals(CoverReason.NONE, decide(accessibilityRunning = true))
        assertEquals(CoverReason.NONE, decide(accessibilityRunning = true, focusActive = true))
    }

    @Test
    fun leavesOtherAppsAndTimeThatIsNotUsedUpAlone() {
        assertEquals(CoverReason.NONE, decide(frontIsLimited = false))
        assertEquals(CoverReason.NONE, decide(limitReached = false))
        assertEquals(CoverReason.NONE, decide(limitActive = false))
        assertEquals(CoverReason.NONE, decide(front = null))
        assertEquals(CoverReason.NONE, decide(front = "com.vivek.reclaim"))
    }

    @Test
    fun focusSessionCoversEverythingNotAllowed() {
        assertEquals(CoverReason.FOCUS, decide(focusActive = true, frontIsLimited = false, limitReached = false))
        assertEquals(CoverReason.NONE, decide(focusActive = true, allowedInFocus = true))
    }
}
