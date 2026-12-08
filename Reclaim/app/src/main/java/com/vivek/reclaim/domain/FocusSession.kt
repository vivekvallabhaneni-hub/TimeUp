package com.vivek.reclaim.domain

/**
 * A focus session: between [startMillis] and [endMillis] every app except a short allow-list is closed.
 *
 * The anchor fields record the wall clock, the phone's uptime clock and the boot number when the session was made.
 * While the phone has not restarted, "now" is worked out from the uptime clock, which changing the date or time in
 * Settings cannot move.
 */
data class FocusSession(
    val id: String,
    val startMillis: Long,
    val endMillis: Long,
    /** Extra apps (chosen for this session) that may stay open. */
    val allowed: Set<String> = emptySet(),
    val anchorWall: Long = 0L,
    val anchorElapsed: Long = 0L,
    val anchorBoot: Int = -1,
)

object FocusRules {
    const val MIN_MILLIS = 5 * 60_000L
    const val MAX_MILLIS = 12 * 60 * 60_000L
    const val MAX_SESSIONS = 20
    const val QUICK_START_MILLIS = 60 * 60_000L

    /** Sessions that ended more than this long ago are dropped when a new one is saved. */
    const val KEEP_FINISHED_MILLIS = 24 * 60 * 60_000L

    /** What time it is for [session]: from the uptime clock if the phone has not restarted, else the wall clock. */
    fun effectiveNow(session: FocusSession, wallNow: Long, elapsedNow: Long, bootCount: Int): Long {
        val sameBoot = session.anchorBoot >= 0 && session.anchorBoot == bootCount && elapsedNow >= session.anchorElapsed
        return if (sameBoot) session.anchorWall + (elapsedNow - session.anchorElapsed) else wallNow
    }

    fun isActive(session: FocusSession, now: Long): Boolean = now >= session.startMillis && now < session.endMillis

    fun activeSession(sessions: List<FocusSession>, wallNow: Long, elapsedNow: Long, bootCount: Int): FocusSession? =
        sessions.firstOrNull { isActive(it, effectiveNow(it, wallNow, elapsedNow, bootCount)) }

    /** Milliseconds until the soonest session that has not started yet, or null if there is none. */
    fun millisUntilNextStart(sessions: List<FocusSession>, wallNow: Long, elapsedNow: Long, bootCount: Int): Long? =
        sessions.map { it.startMillis - effectiveNow(it, wallNow, elapsedNow, bootCount) }.filter { it > 0 }.minOrNull()

    /** A running session cannot be removed or cut short. One that has not started, or has finished, can. */
    fun canRemove(session: FocusSession, now: Long): Boolean = !isActive(session, now)

    /** Why a new session is not allowed, or null if it is fine. [now] is the wall clock. */
    fun validate(startMillis: Long, endMillis: Long, now: Long, existingCount: Int): String? = when {
        existingCount >= MAX_SESSIONS -> "You can have up to $MAX_SESSIONS sessions. Remove an old one first."
        endMillis <= startMillis -> "The end must be after the start."
        endMillis - startMillis < MIN_MILLIS -> "A session needs at least 5 minutes."
        endMillis - startMillis > MAX_MILLIS -> "A session can be at most 12 hours."
        endMillis <= now -> "That time has already passed."
        startMillis < now - 60_000L -> "The start can't be in the past."
        else -> null
    }

    fun isAllowedDuring(packageName: String, session: FocusSession, alwaysAllowed: Set<String>): Boolean =
        packageName in alwaysAllowed || packageName in session.allowed

    // ---- Saving: one line per session, fields separated by "|" ----

    fun encode(s: FocusSession): String =
        listOf(s.id, s.startMillis, s.endMillis, s.anchorWall, s.anchorElapsed, s.anchorBoot, s.allowed.sorted().joinToString(","))
            .joinToString("|")

    fun decode(raw: String): FocusSession? {
        val parts = raw.split("|")
        if (parts.size != 7 || parts[0].isBlank()) return null
        return runCatching {
            FocusSession(
                id = parts[0],
                startMillis = parts[1].toLong(),
                endMillis = parts[2].toLong(),
                anchorWall = parts[3].toLong(),
                anchorElapsed = parts[4].toLong(),
                anchorBoot = parts[5].toInt(),
                allowed = parts[6].split(",").filter { it.isNotBlank() }.toSet(),
            )
        }.getOrNull()
    }
}
