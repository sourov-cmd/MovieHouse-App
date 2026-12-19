package dev.sourovstore.moviehouse.data

import java.text.Collator
import java.util.Locale

/**
 * MH TUBE — CONTENT REGIONS
 * =============================================================================
 * The countries YouTube serves regional content to, as Flow's region
 * picker lists them: the Categories globe button and the content
 * country are one and the same choice, and it stands as the `gl` of
 * every innertube call (Flow's trendingRegion, default US). Names are
 * the device's own country names, sorted the way the device sorts.
 */
val TUBE_REGION_CODES: List<String> = listOf(
        "DZ", "AS", "AI", "AR", "AW", "AU", "AT", "AZ",
        "BH", "BD", "BY", "BE", "BM", "BO", "BA", "BR",
        "IO", "VG", "BG", "KH", "CA", "KY", "CL", "CO",
        "CR", "HR", "CY", "CZ", "DK", "DO", "EC", "EG",
        "SV", "EE", "FK", "FO", "FI", "FR", "GF", "PF",
        "GE", "DE", "GH", "GI", "GR", "GL", "GP", "GU",
        "GT", "HN", "HK", "HU", "IS", "IN", "ID", "IQ",
        "IE", "IL", "IT", "JM", "JP", "JO", "KZ", "KE",
        "KW", "LA", "LV", "LB", "LY", "LI", "LT", "LU",
        "MY", "MT", "MQ", "YT", "MX", "MD", "ME", "MS",
        "MA", "NP", "NL", "NC", "NZ", "NI", "NG", "NF",
        "MP", "NO", "OM", "PK", "PA", "PG", "PY", "PE",
        "PH", "PL", "PT", "PR", "QA", "RE", "RO", "RU",
        "SH", "PM", "SA", "SN", "RS", "SG", "SK", "SI",
        "ZA", "KR", "ES", "LK", "SJ", "SE", "CH", "TW",
        "TZ", "TH", "TN", "TR", "TC", "UG", "UA", "AE",
        "GB", "US", "VI", "UY", "VE", "VN",
    )

/** A region code made safe: upper case, and one YouTube serves, else null. */
fun tubeNormalizeRegion(raw: String?): String? =
    raw?.trim()?.uppercase(Locale.US)?.takeIf { it in TUBE_REGION_CODES }

/** [code]'s country name in [locale], or the code itself when unnamed. */
fun tubeRegionName(code: String, locale: Locale = Locale.getDefault()): String =
    Locale("", code).getDisplayCountry(locale).ifBlank { code }

/** Every region as (code, name), alphabetical by name in [locale]. */
fun tubeSortedRegions(locale: Locale = Locale.getDefault()): List<Pair<String, String>> =
    TUBE_REGION_CODES
        .map { it to tubeRegionName(it, locale) }
        .sortedWith(compareBy(Collator.getInstance(locale)) { it.second })

/** The regions a picker search leaves standing: name or code, any case. */
fun tubeFilterRegions(
    query: String,
    locale: Locale = Locale.getDefault(),
): List<Pair<String, String>> {
    val needle = query.trim().lowercase(locale)
    if (needle.isEmpty()) return tubeSortedRegions(locale)
    return tubeSortedRegions(locale).filter { (code, name) ->
        name.lowercase(locale).contains(needle) || code.lowercase(locale).contains(needle)
    }
}
