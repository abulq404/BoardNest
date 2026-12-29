package com.example.data

/**
 * Pure-JVM manager for the offline saved guest player name list.
 * Capped at 12 entries, deduplicated case-insensitively, excludes Computer labels.
 */
object SavedGuestsStore {
    const val MAX_GUESTS = 12

    fun isExcludedLabel(name: String): Boolean {
        val clean = name.trim().lowercase()
        if (clean.isEmpty()) return true
        return clean == "computer" ||
            clean.startsWith("computer ") ||
            clean == "bot" ||
            clean.startsWith("ai ") ||
            clean == "ai"
    }

    fun addName(existing: List<String>, rawName: String): List<String> {
        val clean = rawName.trim().take(16)
        if (isExcludedLabel(clean)) return existing
        val filtered = existing.filterNot { it.equals(clean, ignoreCase = true) }
        return (listOf(clean) + filtered).take(MAX_GUESTS)
    }

    fun removeName(existing: List<String>, target: String): List<String> {
        return existing.filterNot { it.equals(target.trim(), ignoreCase = true) }
    }
}
