package com.vardheon.renewwise

import java.util.Locale

/**
 * Translation of the app's text. Every user-facing string is written in English in the code and passed through [tr];
 * the tables in Translations.kt map the English text to Hindi, Kannada, Telugu and Tamil. English is the fallback,
 * so a missing translation shows English, never a blank.
 * The language follows the phone's language (or the per-app language on Android 13+).
 */
fun tr(en: String, lang: String = Locale.getDefault().language): String = TRANSLATIONS[lang]?.get(en) ?: en

/** Like [tr], then fills %s / %d placeholders. */
fun trf(en: String, vararg args: Any, lang: String = Locale.getDefault().language): String =
    String.format(Locale.ENGLISH, tr(en, lang), *args)

val SUPPORTED_LANGUAGES = listOf("en", "hi", "kn", "te", "ta")
