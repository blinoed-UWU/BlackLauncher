package com.blacklauncher.app.model

import java.util.Locale

data class AppEntry(
    val key: ComponentKey,
    val label: String,
    val customLabel: String? = null,
    val isHidden: Boolean = false,
    val isFavorite: Boolean = false,
    val favoriteRank: Int = 0,
    val launchCount: Int = 0,
    val hasNotification: Boolean = false,
    val notificationCount: Int = 0,
    val notificationPreview: String? = null,
    val versionCode: Long = 0L,
    val category: AppCategory = AppCategory.TOOLS,
    val focusBucket: AppFocusBucket = AppFocusBucket.ANY
) {
    val displayLabel: String
        get() = customLabel?.takeIf { it.isNotBlank() } ?: label

    val sortKey: String
        get() = displayLabel.lowercase(Locale.getDefault())

    val sectionLetter: String
        get() = computeSectionLetter(displayLabel)

    val stableId: Long
        get() = key.flatten().hashCode().toLong() and 0xFFFFFFFFL

    val badgeCount: Int
        get() = if (notificationCount > 0) notificationCount else if (hasNotification) 1 else 0

    companion object {
        fun computeSectionLetter(title: String): String {
            val first = title.trim().firstOrNull()?.uppercaseChar() ?: return "#"
            return when {
                first == 'Ё' -> "Е"
                first in 'А'..'Я' -> first.toString()
                first in 'A'..'Z' -> first.toString()
                else -> "#"
            }
        }
    }
}
