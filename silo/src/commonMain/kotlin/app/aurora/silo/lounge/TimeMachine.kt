package app.aurora.silo.lounge

import app.aurora.silo.CatalogQuery
import app.aurora.silo.Item
import app.aurora.silo.QueryRule
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive

/**
 * The library as it stood in one year: that year's films as the new releases, the five
 * years before as the back catalogue, and the series then on air.
 */
object TimeMachine {
    const val FIRST = 1920

    private fun years(a: Int, b: Int) = QueryRule("year", "between", JsonArray(listOf(JsonPrimitive(a), JsonPrimitive(b))))

    /** Films released in [year], best scored first. */
    fun premieres(year: Int) = CatalogQuery(type = "movie", rules = listOf(years(year, year)), sort = "rating_tmdb", limit = 40, skipTotal = true)

    /** Films from the five years before [year]: what the video shop had on its shelves. */
    fun shelf(year: Int) = CatalogQuery(type = "movie", rules = listOf(years(year - 5, year - 1)), sort = "rating_tmdb", limit = 40, skipTotal = true)

    /** Series that began in the eight years up to [year]: what was on television. */
    fun onTv(year: Int) = CatalogQuery(type = "series", rules = listOf(years(year - 7, year)), sort = "rating_tmdb", limit = 40, skipTotal = true)

    /** The year to open on: the one the library holds most films from, among [films]. */
    fun busiest(films: List<Item>, fallback: Int): Int =
        films.mapNotNull { it.year }.filter { it >= FIRST }.groupingBy { it }.eachCount().maxWithOrNull(compareBy<Map.Entry<Int, Int>> { it.value }.thenBy { -it.key })?.key ?: fallback

    /** "In cinemas: Meridian, Low Sun and 3 more." */
    fun headline(premieres: List<Item>): String = when (premieres.size) {
        0 -> "Nothing on your server came out this year."
        1 -> "In cinemas: ${premieres[0].title}."
        2 -> "In cinemas: ${premieres[0].title} and ${premieres[1].title}."
        else -> "In cinemas: ${premieres[0].title}, ${premieres[1].title} and ${premieres.size - 2} more."
    }

    /** The year [steps] away from [year], kept between [FIRST] and [last]. */
    fun move(year: Int, steps: Int, last: Int): Int = (year + steps).coerceIn(FIRST, last)
}
