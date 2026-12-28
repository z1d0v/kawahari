package io.github.z1d0v.kawahari.core.model

import java.util.Locale

/**
 * Supported Kawahari app, voice guidance, and TFT dash languages.
 * Distinguishes European Portuguese (`pt-PT`) from Brazilian Portuguese (`pt-BR`).
 */
enum class AppLanguage(
    val tag: String,
    val nativeLabel: String,
    val osmNameKey: String,
    val acceptLanguageHeader: String,
) {
    SYSTEM("", "System", "latin", "en;q=0.9"),
    EN("en", "English", "en", "en;q=0.95"),
    ES("es", "Español", "es", "es,en;q=0.8"),
    FR("fr", "Français", "fr", "fr,en;q=0.8"),
    IT("it", "Italiano", "it", "it,en;q=0.8"),
    JA("ja", "日本語", "ja", "ja,en;q=0.8"),
    PT_PT("pt-PT", "Português (PT)", "pt", "pt-PT,pt;q=0.9,en;q=0.7"),
    PT_BR("pt-BR", "Português (BR)", "pt", "pt-BR,pt;q=0.9,en;q=0.7"),
    DE("de", "Deutsch", "de", "de,en;q=0.8"),
    ;

    fun resolve(systemLocale: Locale = Locale.getDefault()): AppLanguage {
        if (this != SYSTEM) return this
        val lang = systemLocale.language.lowercase(Locale.US)
        val country = systemLocale.country.uppercase(Locale.US)
        return when (lang) {
            "es" -> ES
            "fr" -> FR
            "it" -> IT
            "ja" -> JA
            "de" -> DE
            "pt" -> if (country == "BR") PT_BR else PT_PT
            else -> EN
        }
    }

    fun toLocale(systemLocale: Locale = Locale.getDefault()): Locale {
        val resolved = resolve(systemLocale)
        return when (resolved) {
            SYSTEM, EN -> if (systemLocale.country.equals("GB", ignoreCase = true)) Locale.UK else Locale.US
            ES -> Locale("es", "ES")
            FR -> Locale.FRANCE
            IT -> Locale.ITALY
            JA -> Locale.JAPAN
            PT_PT -> Locale("pt", "PT")
            PT_BR -> Locale("pt", "BR")
            DE -> Locale.GERMANY
        }
    }

    val isCjk: Boolean
        get() = this == JA

    companion object {
        fun fromTag(tag: String?): AppLanguage {
            val clean = tag?.trim().orEmpty()
            if (clean.isEmpty()) return SYSTEM
            return entries.firstOrNull { it.tag.equals(clean, ignoreCase = true) }
                ?: when {
                    clean.startsWith("pt-BR", ignoreCase = true) || clean.startsWith("pt_BR", ignoreCase = true) -> PT_BR
                    clean.startsWith("pt", ignoreCase = true) -> PT_PT
                    clean.startsWith("es", ignoreCase = true) -> ES
                    clean.startsWith("fr", ignoreCase = true) -> FR
                    clean.startsWith("it", ignoreCase = true) -> IT
                    clean.startsWith("ja", ignoreCase = true) -> JA
                    clean.startsWith("de", ignoreCase = true) -> DE
                    else -> EN
                }
        }
    }
}
