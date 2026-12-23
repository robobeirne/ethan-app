package app.aurora.silo

import java.text.Normalizer
import java.util.Locale

actual fun foldAccents(s: String): String =
    Normalizer.normalize(s, Normalizer.Form.NFD).filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }

actual fun languageName(code: String): String = Locale.forLanguageTag(code).getDisplayLanguage(Locale.UK)

actual fun countryName(code: String): String = Locale("", code).getDisplayCountry(Locale.UK)

actual fun iso3Languages(): Map<String, String> = buildMap {
    Locale.getISOLanguages().forEach { two -> runCatching { put(Locale(two).isO3Language, two) } }
    // Java knows a language by its own name for itself: "fra". Video files often carry the library code: "fre".
    putAll(LIBRARY_CODES)
}

private val LIBRARY_CODES = mapOf(
    "alb" to "sq", "arm" to "hy", "baq" to "eu", "bur" to "my", "chi" to "zh", "cze" to "cs", "dut" to "nl", "fre" to "fr", "geo" to "ka", "ger" to "de",
    "gre" to "el", "ice" to "is", "mac" to "mk", "mao" to "mi", "may" to "ms", "per" to "fa", "rum" to "ro", "slo" to "sk", "tib" to "bo", "wel" to "cy",
)
