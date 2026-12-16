package com.blacklauncher.app.model

import android.content.pm.ApplicationInfo

enum class AppCategory(val titleRu: String) {
    ALL("Все"),
    FREQUENT("Частые"),
    FAVORITES("Избранные"),
    SOCIAL("Связь"),
    MEDIA_GAMES("Медиа и Игры"),
    TOOLS("Инструменты")
}

object AppCategoryClassifier {

    private val socialHints = listOf(
        "telegram", "whatsapp", "viber", "signal", "discord", "vkontakte", "vk.", "messenger",
        "dialer", "phone", "contacts", "messaging", "mms", "sms", "mail", "gmail", "browser",
        "chrome", "firefox", "opera", "yandex.browser", "browser", "slack", "teams", "skype"
    )

    private val mediaHints = listOf(
        "camera", "gallery", "photos", "music", "audio", "video", "youtube", "spotify",
        "player", "twitch", "netflix", "kinopoisk", "game", "games", "minecraft", "steam",
        "soundcloud", "vlc", "podcast", "radio", "fmradio", "tiktok", "instagram", "eleven"
    )

    fun classify(packageName: String, androidCategory: Int): AppCategory {
        when (androidCategory) {
            ApplicationInfo.CATEGORY_SOCIAL,
            ApplicationInfo.CATEGORY_NEWS -> return AppCategory.SOCIAL
            ApplicationInfo.CATEGORY_GAME,
            ApplicationInfo.CATEGORY_AUDIO,
            ApplicationInfo.CATEGORY_VIDEO,
            ApplicationInfo.CATEGORY_IMAGE -> return AppCategory.MEDIA_GAMES
            ApplicationInfo.CATEGORY_PRODUCTIVITY,
            ApplicationInfo.CATEGORY_MAPS -> return AppCategory.TOOLS
        }
        val pkg = packageName.lowercase()
        if (socialHints.any { pkg.contains(it) }) return AppCategory.SOCIAL
        if (mediaHints.any { pkg.contains(it) }) return AppCategory.MEDIA_GAMES
        return AppCategory.TOOLS
    }
}
