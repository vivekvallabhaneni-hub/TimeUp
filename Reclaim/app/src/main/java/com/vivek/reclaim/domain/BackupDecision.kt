package com.vivek.reclaim.domain

enum class CoverReason { NONE, DAILY_LIMIT, FOCUS }

/** What the backup blocker does about the app in front. It follows the same rules as the accessibility service. */
object BackupDecision {

    /**
     * The backup blocker only acts while the accessibility service is not running; otherwise that one is in charge.
     */
    fun coverReason(
        accessibilityRunning: Boolean,
        front: String?,
        ownPackage: String,
        focusActive: Boolean,
        allowedInFocus: Boolean,
        limitActive: Boolean,
        frontIsLimited: Boolean,
        limitReached: Boolean,
    ): CoverReason = when {
        accessibilityRunning || front == null || front == ownPackage -> CoverReason.NONE
        focusActive -> if (allowedInFocus) CoverReason.NONE else CoverReason.FOCUS
        limitActive && frontIsLimited && limitReached -> CoverReason.DAILY_LIMIT
        else -> CoverReason.NONE
    }
}
