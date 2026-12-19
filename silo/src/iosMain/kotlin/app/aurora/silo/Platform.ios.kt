package app.aurora.silo

import platform.Foundation.NSDiacriticInsensitiveSearch
import platform.Foundation.NSLocale
import platform.Foundation.NSString
import platform.Foundation.localizedStringForCountryCode
import platform.Foundation.localizedStringForLanguageCode
import platform.Foundation.stringByFoldingWithOptions

private val english = NSLocale("en_GB")

@Suppress("CAST_NEVER_SUCCEEDS")
actual fun foldAccents(s: String): String =
    (s as NSString).stringByFoldingWithOptions(NSDiacriticInsensitiveSearch, english)

actual fun languageName(code: String): String = english.localizedStringForLanguageCode(code) ?: ""

actual fun countryName(code: String): String = english.localizedStringForCountryCode(code) ?: ""

// Foundation lists two-letter codes only, so the common three-letter ones are spelt out here.
actual fun iso3Languages(): Map<String, String> = ISO3

private val ISO3 = mapOf(
    "eng" to "en", "fra" to "fr", "fre" to "fr", "deu" to "de", "ger" to "de", "spa" to "es", "ita" to "it",
    "por" to "pt", "nld" to "nl", "dut" to "nl", "swe" to "sv", "nor" to "no", "nob" to "nb", "nno" to "nn",
    "dan" to "da", "fin" to "fi", "isl" to "is", "ice" to "is", "pol" to "pl", "ces" to "cs", "cze" to "cs",
    "slk" to "sk", "slo" to "sk", "hun" to "hu", "ron" to "ro", "rum" to "ro", "bul" to "bg", "hrv" to "hr",
    "srp" to "sr", "slv" to "sl", "ell" to "el", "gre" to "el", "tur" to "tr", "rus" to "ru", "ukr" to "uk",
    "heb" to "he", "ara" to "ar", "fas" to "fa", "per" to "fa", "hin" to "hi", "ben" to "bn", "tam" to "ta",
    "tel" to "te", "urd" to "ur", "tha" to "th", "vie" to "vi", "ind" to "id", "msa" to "ms", "may" to "ms",
    "zho" to "zh", "chi" to "zh", "jpn" to "ja", "kor" to "ko", "gle" to "ga", "cym" to "cy", "wel" to "cy",
    "cat" to "ca", "eus" to "eu", "baq" to "eu", "glg" to "gl", "est" to "et", "lav" to "lv", "lit" to "lt",
    "afr" to "af", "swa" to "sw", "fil" to "tl", "tgl" to "tl", "mal" to "ml", "kan" to "kn", "mar" to "mr",
)
