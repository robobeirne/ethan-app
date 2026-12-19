package app.aurora.silo

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive

/** Builders for the catalog query rules the filter browser uses. Field names follow Silo's query definition. */
object Rules {
    fun genre(name: String) = QueryRule("genre", "is", JsonPrimitive(name))
    fun country(code: String) = QueryRule("country", "is", JsonPrimitive(code))
    fun language(code: String) = QueryRule("original_language", "is", JsonPrimitive(code))
    fun years(from: Int, to: Int) = QueryRule("year", "between", JsonArray(listOf(JsonPrimitive(from), JsonPrimitive(to))))
    fun imdbAtLeast(score: Double) = QueryRule("rating_imdb", "gte", JsonPrimitive(score))
    fun imdbBelow(score: Double) = QueryRule("rating_imdb", "lt", JsonPrimitive(score))
    fun imdbBetween(from: Double, to: Double) = QueryRule("rating_imdb", "between", JsonArray(listOf(JsonPrimitive(from), JsonPrimitive(to))))
    /** A score range on [field], with either end open: at least [min], below [max]. Tomatometer and audience are 0 to 100. */
    fun scoreRange(field: String, min: Double?, max: Double?): QueryRule? = when {
        min != null && max != null -> QueryRule(field, "between", JsonArray(listOf(JsonPrimitive(min), JsonPrimitive(max))))
        min != null -> QueryRule(field, "gte", JsonPrimitive(min))
        max != null -> QueryRule(field, "lt", JsonPrimitive(max))
        else -> null
    }
    fun watched(on: Boolean) = QueryRule("watched", "is", JsonPrimitive(on))
    fun inProgress(on: Boolean) = QueryRule("in_progress", "is", JsonPrimitive(on))
    fun hdr() = QueryRule("hdr", "is", JsonPrimitive(true))
    fun resolution(value: String) = QueryRule("resolution", "is", JsonPrimitive(value))
}
