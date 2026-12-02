package com.example.domain.model

/**
 * Supported TOPIK proficiency levels for Reading passages.
 */
enum class TopikLevel(val displayName: String, val topikTier: String) {
    LEVEL_3("3급", "TOPIK II - Intermediate Low"),
    LEVEL_4("4급", "TOPIK II - Intermediate Mid"),
    LEVEL_5_6("5–6급", "TOPIK II - Advanced");

    companion object {
        fun fromDisplayName(value: String): TopikLevel {
            return entries.firstOrNull { 
                it.displayName.equals(value.trim(), ignoreCase = true) || 
                it.name.equals(value.trim(), ignoreCase = true) 
            } ?: LEVEL_3
        }
    }
}
