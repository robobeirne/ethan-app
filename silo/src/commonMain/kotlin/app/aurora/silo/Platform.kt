package app.aurora.silo

import kotlinx.datetime.toLocalDateTime
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.pow
import kotlin.time.Clock
import kotlin.time.TimeSource
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

// The few things the shared core needs from the platform it runs on.
// Plain Kotlin where Kotlin has it; expect and actual where only the platform knows.

/** A random UUID in its usual text form. */
@OptIn(ExperimentalUuidApi::class)
fun randomId(): String = Uuid.random().toString()

/** Wall-clock time in milliseconds since 1970. */
fun nowMillis(): Long = Clock.System.now().toEpochMilliseconds()

private val started = TimeSource.Monotonic.markNow()

/** A steady clock in nanoseconds, for measuring how long something took. Only differences mean anything. */
fun nanoTime(): Long = started.elapsedNow().inWholeNanoseconds

/**
 * [v] with exactly [places] decimals and a dot, rounded half up, as Java's
 * String.format("%.1f") does in an English locale.
 */
fun fixed(v: Double, places: Int): String {
    if (v.isNaN()) return "NaN"
    val scale = 10.0.pow(places)
    val n = floor(abs(v) * scale + 0.5).toLong()
    val whole = n / scale.toLong()
    val frac = (n % scale.toLong()).toString().padStart(places, '0')
    val sign = if (v < 0) "-" else ""
    return if (places == 0) "$sign$whole" else "$sign$whole.$frac"
}

/** Lower case with accents taken off: "Télé" and "tele" fold to the same key. */
expect fun foldAccents(s: String): String

/** The English name of a language code such as "fr" or "pt-BR", or blank when the platform does not know it. */
expect fun languageName(code: String): String

/** The English name of a two-letter country code, or blank when the platform does not know it. */
expect fun countryName(code: String): String

/** Every three-letter ISO 639-2 language code the platform knows, mapped to its two-letter code. */
expect fun iso3Languages(): Map<String, String>

/**
 * A small map shared between threads: each write swaps in a new copy, so readers never lock.
 * For caches of a few hundred entries. Past [limit] the oldest entry goes.
 */
@OptIn(kotlin.concurrent.atomics.ExperimentalAtomicApi::class)
class SharedMap<K, V>(private val limit: Int = Int.MAX_VALUE) {
    private val ref = kotlin.concurrent.atomics.AtomicReference<Map<K, V>>(emptyMap())

    operator fun get(key: K): V? = ref.load()[key]

    operator fun set(key: K, value: V) {
        while (true) {
            val old = ref.load()
            val next = LinkedHashMap(old).apply {
                remove(key); put(key, value)
                while (size > limit) remove(keys.first())
            }
            if (ref.compareAndSet(old, next)) return
        }
    }
}

/** The day a test wants it to be. Nothing in the app sets it: pages that follow the calendar read [today]. */
object Day { var set: kotlinx.datetime.LocalDate? = null }

/** Today's date on this device's clock and time zone. */
fun today(): kotlinx.datetime.LocalDate = Day.set ?:
    Clock.System.now().toLocalDateTime(kotlinx.datetime.TimeZoneContext.System.currentTimeZone()).date

/** Short English month names, January first. */
val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
