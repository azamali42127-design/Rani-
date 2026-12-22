package com.example.ai

import java.util.Locale

data class TranslateLanguageOption(
    val code: String,
    val name: String,
    val nativeName: String,
    val region: String
)

object LiveTranslateCatalog {
    val languages: List<TranslateLanguageOption> = listOf(
        TranslateLanguageOption("ur", "Urdu", "اردو", "South Asia"),
        TranslateLanguageOption("ur-Latn", "Roman Urdu", "Roman Urdu", "South Asia"),
        TranslateLanguageOption("en", "English", "English", "Global"),
        TranslateLanguageOption("hi", "Hindi", "हिन्दी", "South Asia"),
        TranslateLanguageOption("ar", "Arabic", "العربية", "Middle East"),
        TranslateLanguageOption("pa", "Punjabi", "پنجابی / ਪੰਜਾਬੀ", "South Asia"),
        TranslateLanguageOption("ps", "Pashto", "پښتو", "South Asia"),
        TranslateLanguageOption("sd", "Sindhi", "سنڌي", "South Asia"),
        TranslateLanguageOption("bal", "Balochi", "بلوچی", "South Asia"),
        TranslateLanguageOption("skr", "Saraiki", "سرائیکی", "South Asia"),
        TranslateLanguageOption("fa", "Persian", "فارسی", "Middle East"),
        TranslateLanguageOption("tr", "Turkish", "Türkçe", "Europe / Asia"),
        TranslateLanguageOption("bn", "Bengali", "বাংলা", "South Asia"),
        TranslateLanguageOption("ta", "Tamil", "தமிழ்", "South Asia"),
        TranslateLanguageOption("te", "Telugu", "తెలుగు", "South Asia"),
        TranslateLanguageOption("mr", "Marathi", "मराठी", "South Asia"),
        TranslateLanguageOption("gu", "Gujarati", "ગુજરાતી", "South Asia"),
        TranslateLanguageOption("kn", "Kannada", "ಕನ್ನಡ", "South Asia"),
        TranslateLanguageOption("ml", "Malayalam", "മലയാളം", "South Asia"),
        TranslateLanguageOption("ne", "Nepali", "नेपाली", "South Asia"),
        TranslateLanguageOption("si", "Sinhala", "සිංහල", "South Asia"),
        TranslateLanguageOption("es", "Spanish", "Español", "Europe / Americas"),
        TranslateLanguageOption("fr", "French", "Français", "Europe / Africa"),
        TranslateLanguageOption("de", "German", "Deutsch", "Europe"),
        TranslateLanguageOption("it", "Italian", "Italiano", "Europe"),
        TranslateLanguageOption("pt", "Portuguese", "Português", "Europe / Americas"),
        TranslateLanguageOption("ru", "Russian", "Русский", "Europe / Asia"),
        TranslateLanguageOption("zh-CN", "Chinese (Simplified)", "简体中文", "East Asia"),
        TranslateLanguageOption("zh-TW", "Chinese (Traditional)", "繁體中文", "East Asia"),
        TranslateLanguageOption("ja", "Japanese", "日本語", "East Asia"),
        TranslateLanguageOption("ko", "Korean", "한국어", "East Asia"),
        TranslateLanguageOption("id", "Indonesian", "Bahasa Indonesia", "Southeast Asia"),
        TranslateLanguageOption("ms", "Malay", "Bahasa Melayu", "Southeast Asia"),
        TranslateLanguageOption("th", "Thai", "ไทย", "Southeast Asia"),
        TranslateLanguageOption("vi", "Vietnamese", "Tiếng Việt", "Southeast Asia"),
        TranslateLanguageOption("fil", "Filipino", "Tagalog / Filipino", "Southeast Asia"),
        TranslateLanguageOption("my", "Burmese", "မြန်မာဘာသာ", "Southeast Asia"),
        TranslateLanguageOption("km", "Khmer", "ខ្មែរ", "Southeast Asia"),
        TranslateLanguageOption("lo", "Lao", "ລາວ", "Southeast Asia"),
        TranslateLanguageOption("nl", "Dutch", "Nederlands", "Europe"),
        TranslateLanguageOption("pl", "Polish", "Polski", "Europe"),
        TranslateLanguageOption("uk", "Ukrainian", "Українська", "Europe"),
        TranslateLanguageOption("sv", "Swedish", "Svenska", "Europe"),
        TranslateLanguageOption("no", "Norwegian", "Norsk", "Europe"),
        TranslateLanguageOption("da", "Danish", "Dansk", "Europe"),
        TranslateLanguageOption("fi", "Finnish", "Suomi", "Europe"),
        TranslateLanguageOption("el", "Greek", "Ελληνικά", "Europe"),
        TranslateLanguageOption("cs", "Czech", "Čeština", "Europe"),
        TranslateLanguageOption("ro", "Romanian", "Română", "Europe"),
        TranslateLanguageOption("hu", "Hungarian", "Magyar", "Europe"),
        TranslateLanguageOption("bg", "Bulgarian", "Български", "Europe"),
        TranslateLanguageOption("sr", "Serbian", "Српски", "Europe"),
        TranslateLanguageOption("hr", "Croatian", "Hrvatski", "Europe"),
        TranslateLanguageOption("sk", "Slovak", "Slovenčina", "Europe"),
        TranslateLanguageOption("sl", "Slovenian", "Slovenščina", "Europe"),
        TranslateLanguageOption("lt", "Lithuanian", "Lietuvių", "Europe"),
        TranslateLanguageOption("lv", "Latvian", "Latviešu", "Europe"),
        TranslateLanguageOption("et", "Estonian", "Eesti", "Europe"),
        TranslateLanguageOption("is", "Icelandic", "Íslenska", "Europe"),
        TranslateLanguageOption("ga", "Irish", "Gaeilge", "Europe"),
        TranslateLanguageOption("cy", "Welsh", "Cymraeg", "Europe"),
        TranslateLanguageOption("mt", "Maltese", "Malti", "Europe"),
        TranslateLanguageOption("ca", "Catalan", "Català", "Europe"),
        TranslateLanguageOption("eu", "Basque", "Euskara", "Europe"),
        TranslateLanguageOption("gl", "Galician", "Galego", "Europe"),
        TranslateLanguageOption("he", "Hebrew", "עברית", "Middle East"),
        TranslateLanguageOption("az", "Azerbaijani", "Azərbaycan", "Caucasus"),
        TranslateLanguageOption("uz", "Uzbek", "Oʻzbek", "Central Asia"),
        TranslateLanguageOption("kk", "Kazakh", "Қазақ", "Central Asia"),
        TranslateLanguageOption("ka", "Georgian", "ქართული", "Caucasus"),
        TranslateLanguageOption("hy", "Armenian", "Հայերեն", "Caucasus"),
        TranslateLanguageOption("sw", "Swahili", "Kiswahili", "Africa"),
        TranslateLanguageOption("am", "Amharic", "አማርኛ", "Africa"),
        TranslateLanguageOption("ha", "Hausa", "Hausa", "Africa"),
        TranslateLanguageOption("yo", "Yoruba", "Yorùbá", "Africa"),
        TranslateLanguageOption("so", "Somali", "Soomaali", "Africa"),
        TranslateLanguageOption("zu", "Zulu", "isiZulu", "Africa"),
        TranslateLanguageOption("af", "Afrikaans", "Afrikaans", "Africa")
    )

    fun filter(query: String): List<TranslateLanguageOption> {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isBlank()) return languages
        return languages.filter {
            it.name.lowercase(Locale.ROOT).contains(q) ||
                it.nativeName.lowercase(Locale.ROOT).contains(q) ||
                it.code.lowercase(Locale.ROOT).contains(q) ||
                it.region.lowercase(Locale.ROOT).contains(q)
        }
    }
}
