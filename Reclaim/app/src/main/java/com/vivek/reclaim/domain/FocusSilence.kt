package com.vivek.reclaim.domain

/**
 * The phone's Do Not Disturb settings as they were before a focus session, so they can be put back exactly.
 * Saved as one line of numbers separated by "|".
 */
data class DndSnapshot(
    val interruptionFilter: Int,
    val priorityCategories: Int,
    val callSenders: Int,
    val messageSenders: Int,
    val suppressedVisualEffects: Int,
) {
    fun encode(): String = listOf(interruptionFilter, priorityCategories, callSenders, messageSenders, suppressedVisualEffects).joinToString("|")

    companion object {
        fun decode(raw: String?): DndSnapshot? {
            val parts = raw?.split("|") ?: return null
            if (parts.size != 5) return null
            val n = parts.map { it.toIntOrNull() ?: return null }
            return DndSnapshot(n[0], n[1], n[2], n[3], n[4])
        }
    }
}
