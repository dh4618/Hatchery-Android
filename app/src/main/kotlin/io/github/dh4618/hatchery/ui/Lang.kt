package io.github.dh4618.hatchery.ui

import androidx.compose.runtime.staticCompositionLocalOf
import io.github.dh4618.hatchery.core.DateKey
import io.github.dh4618.hatchery.core.Dates
import io.github.dh4618.hatchery.core.Translate
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

// The two languages, and the words and dates in each.

enum class Language(val raw: String) {
    EN("en"), ZH_CN("zh-CN");

    /** Its name in its own language, never translated: a language you can't read is exactly
     *  the one you're looking for. */
    val nativeName: String get() = when (this) {
        EN -> "English"
        ZH_CN -> "简体中文"
    }

    /** British English for the month and weekday names, as the iOS app's dates read. */
    val locale: Locale get() = if (this == EN) Locale.UK else Locale.SIMPLIFIED_CHINESE

    companion object {
        fun of(raw: String?): Language? = entries.firstOrNull { it.raw == raw }

        /** The language a phone set to Chinese starts in; anything else starts in English. */
        val fallback: Language get() = if (Locale.getDefault().language == "zh") ZH_CN else EN
    }
}

data class Lang(val language: Language) {
    val isEnglish: Boolean get() = language == Language.EN

    /** A string, with its {name} placeholders filled in. Falls back to English for a key
     *  Chinese lacks, and to the key itself for one neither has. */
    fun t(key: String, vars: Map<String, String> = emptyMap()): String {
        val table = if (isEnglish) Strings.en else Strings.zhCN
        var text = table[key] ?: Strings.en[key] ?: key
        for ((name, value) in vars) text = text.replace("{$name}", value)
        return text
    }

    fun t(key: String, n: Int): String = t(key, mapOf("n" to n.toString()))

    /** A string only if there is one: for text that is simply left out when it doesn't
     *  exist, such as a line about a pet drawn without one. */
    fun maybe(key: String): String? = (if (isEnglish) Strings.en else Strings.zhCN)[key] ?: Strings.en[key]

    /** For the rules that need words: the repeat summaries. */
    val translate: Translate get() = { key, vars -> t(key, vars) }

    /** Monday-first, as the week strip and the weekday chips show them. */
    val weekdayLetters: List<String> get() = t("days.letters").split(",")
    val weekdayAbbr: List<String> get() = t("days.abbr").split(",")

    // ---- dates ----

    /** "Wednesday, 18 November" · "11月18日 星期三" */
    fun headline(key: DateKey): String = format(key, if (isEnglish) "EEEE, d MMMM" else "M月d日 EEEE")
    /** "18 Nov" · "11月18日" */
    fun shortDate(key: DateKey): String = format(key, if (isEnglish) "d MMM" else "M月d日")
    /** "November 2026" · "2026年11月" */
    fun monthYear(key: DateKey): String = format(key, if (isEnglish) "MMMM yyyy" else "yyyy年M月")

    private fun format(key: DateKey, pattern: String): String = try {
        val p = Dates.parse(key)
        LocalDate.of(p.year, p.month, p.day).format(DateTimeFormatter.ofPattern(pattern, language.locale))
    } catch (e: RuntimeException) {
        key
    }
}

val LocalLang = staticCompositionLocalOf { Lang(Language.EN) }
