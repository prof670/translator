package com.nh4.translator.model

data class TranslatorLanguage(
    val key: String,
    val label: String,
    val speechCode: String,
    val isRtl: Boolean
)

val DEFAULT_TRANSLATOR_LANGUAGES: List<TranslatorLanguage> = listOf(
    TranslatorLanguage("fr", "Français", "fr-FR", false),
    TranslatorLanguage("en", "Anglais", "en-US", false),
    TranslatorLanguage("fa", "Persan (Farsi)", "fa-IR", true),
    TranslatorLanguage("prs", "Dari (Persan afghan)", "fa-AF", true),
    TranslatorLanguage("ps", "Pachtoun (Pashto)", "ps-AF", true),
    TranslatorLanguage("afghan", "Langues afghanes (Dari / Hazaragi)", "fa-AF", true),
    TranslatorLanguage("ru", "Russe", "ru-RU", false),
    TranslatorLanguage("ar-tn", "Arabe tunisien (Tounsi)", "ar-TN", true),
    TranslatorLanguage("ar-dz", "Arabe algérien (Darja)", "ar-DZ", true),
    TranslatorLanguage("ar-ma", "Arabe marocain (Darija)", "ar-MA", true),
    TranslatorLanguage("ar", "Arabe standard", "ar-SA", true),
    TranslatorLanguage("ro", "Roumain", "ro-RO", false),
    TranslatorLanguage("sarfi", "Sarfi", "ur-PK", true)
)

enum class SpeakerSide {
    ME,
    PARTNER
}

enum class PlayerState {
    IDLE,
    LOADING,
    PLAYING,
    PAUSED,
    ENDED
}

data class TranslationTurn(
    val id: String,
    val speakerSide: SpeakerSide,
    val sourceLangKey: String,
    val sourceLabel: String,
    val sourceRtl: Boolean,
    val sourceText: String,
    val targetLangKey: String,
    val targetLabel: String,
    val targetRtl: Boolean,
    val translatedText: String,
    val transliteration: String = "",
    val modelUsed: String = "",
    val latencyMs: Int = 0,
    val ttsLang: String = "fr-FR",
    val timestampMs: Long = System.currentTimeMillis()
)

data class AppSettings(
    val serverUrl: String = "http://89.187.7.4:2045",
    val username: String = "",
    val password: String = "",
    val sessionToken: String = "",
    val myLangKey: String = "fr",
    val partnerLangKey: String = "ar-tn",
    val selectedModel: String = "", // vide = Auto Haiku 4.5
    val speedMode: String = "fast",
    val registerMode: String = "oral",
    val voiceMode: String = "browser", // "browser" = Android TTS instantané 0 ms
    val speechRate: Float = 1.0f,
    val autoSpeak: Boolean = true,
    val faceToFaceRotated: Boolean = true
)

data class TranslatorConfigResult(
    val languages: List<TranslatorLanguage>,
    val availableModels: List<String>,
    val recommendedModel: String
)
