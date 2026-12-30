// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.translate

/** A language meanings can be translated into. [code] is the ML Kit / BCP-47 code. */
data class AppLanguage(val code: String, val name: String, val nativeName: String)

/**
 * The languages the on-device translator supports (Japanese is left out: it is the language being learnt),
 * ordered from the most spoken in the world to the least spoken (total speakers, approximate).
 */
object Languages {
    val ranked: List<AppLanguage> = listOf(
        AppLanguage("en", "English", "English"),
        AppLanguage("zh", "Chinese", "中文"),
        AppLanguage("hi", "Hindi", "हिन्दी"),
        AppLanguage("es", "Spanish", "Español"),
        AppLanguage("fr", "French", "Français"),
        AppLanguage("ar", "Arabic", "العربية"),
        AppLanguage("bn", "Bengali", "বাংলা"),
        AppLanguage("pt", "Portuguese", "Português"),
        AppLanguage("ru", "Russian", "Русский"),
        AppLanguage("ur", "Urdu", "اردو"),
        AppLanguage("id", "Indonesian", "Bahasa Indonesia"),
        AppLanguage("de", "German", "Deutsch"),
        AppLanguage("mr", "Marathi", "मराठी"),
        AppLanguage("te", "Telugu", "తెలుగు"),
        AppLanguage("tr", "Turkish", "Türkçe"),
        AppLanguage("ta", "Tamil", "தமிழ்"),
        AppLanguage("vi", "Vietnamese", "Tiếng Việt"),
        AppLanguage("ko", "Korean", "한국어"),
        AppLanguage("it", "Italian", "Italiano"),
        AppLanguage("th", "Thai", "ไทย"),
        AppLanguage("gu", "Gujarati", "ગુજરાતી"),
        AppLanguage("fa", "Persian", "فارسی"),
        AppLanguage("pl", "Polish", "Polski"),
        AppLanguage("uk", "Ukrainian", "Українська"),
        AppLanguage("kn", "Kannada", "ಕನ್ನಡ"),
        AppLanguage("ms", "Malay", "Bahasa Melayu"),
        AppLanguage("sw", "Swahili", "Kiswahili"),
        AppLanguage("nl", "Dutch", "Nederlands"),
        AppLanguage("ro", "Romanian", "Română"),
        AppLanguage("tl", "Filipino", "Filipino"),
        AppLanguage("el", "Greek", "Ελληνικά"),
        AppLanguage("cs", "Czech", "Čeština"),
        AppLanguage("hu", "Hungarian", "Magyar"),
        AppLanguage("sv", "Swedish", "Svenska"),
        AppLanguage("he", "Hebrew", "עברית"),
        AppLanguage("bg", "Bulgarian", "Български"),
        AppLanguage("be", "Belarusian", "Беларуская"),
        AppLanguage("da", "Danish", "Dansk"),
        AppLanguage("fi", "Finnish", "Suomi"),
        AppLanguage("sk", "Slovak", "Slovenčina"),
        AppLanguage("no", "Norwegian", "Norsk"),
        AppLanguage("hr", "Croatian", "Hrvatski"),
        AppLanguage("ka", "Georgian", "ქართული"),
        AppLanguage("ca", "Catalan", "Català"),
        AppLanguage("lt", "Lithuanian", "Lietuvių"),
        AppLanguage("sl", "Slovenian", "Slovenščina"),
        AppLanguage("sq", "Albanian", "Shqip"),
        AppLanguage("lv", "Latvian", "Latviešu"),
        AppLanguage("mk", "Macedonian", "Македонски"),
        AppLanguage("et", "Estonian", "Eesti"),
        AppLanguage("af", "Afrikaans", "Afrikaans"),
        AppLanguage("gl", "Galician", "Galego"),
        AppLanguage("ht", "Haitian Creole", "Kreyòl ayisyen"),
        AppLanguage("is", "Icelandic", "Íslenska"),
        AppLanguage("cy", "Welsh", "Cymraeg"),
        AppLanguage("mt", "Maltese", "Malti"),
        AppLanguage("ga", "Irish", "Gaeilge"),
        AppLanguage("eo", "Esperanto", "Esperanto")
    )

    fun byCode(code: String): AppLanguage = ranked.firstOrNull { it.code == code } ?: ranked.first()
}
