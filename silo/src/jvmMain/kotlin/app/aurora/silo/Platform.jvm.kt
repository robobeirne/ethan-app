package app.aurora.silo

import java.text.Normalizer
import java.util.Locale

actual fun foldAccents(s: String): String =
    Normalizer.normalize(s, Normalizer.Form.NFD).filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }

actual fun languageName(code: String): String = Locale.forLanguageTag(code).getDisplayLanguage(Locale.UK)

actual fun countryName(code: String): String = Locale("", code).getDisplayCountry(Locale.UK)

actual fun iso3Languages(): Map<String, String> = buildMap {
    Locale.getISOLanguages().forEach { two -> runCatching { put(Locale(two).isO3Language, two) } }
}
