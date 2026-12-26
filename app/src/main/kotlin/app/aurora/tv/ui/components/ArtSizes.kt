package app.aurora.tv.ui.components

import coil3.intercept.Interceptor
import coil3.memory.MemoryCache
import coil3.request.ImageResult
import coil3.size.Dimension
import java.util.concurrent.ConcurrentHashMap

/**
 * One address, several sizes. A film's picture fills the screen on Home and stands on a card in the row
 * below. Kept under one key, the card would draw the large one shrunk six times, with steps in every edge.
 * So each picture is kept by its size class, and [near] names a copy already in memory, to show while the
 * right one is read.
 */
object ArtSizes {
    private val CLASSES = intArrayOf(120, 180, 270, 400, 600, 900, 1350, 2000)
    private const val MARK = "@"

    /** Which classes of a picture have been loaded, by its key. A few numbers for each. */
    private val seen = ConcurrentHashMap<String, Set<Int>>()

    fun classOf(width: Int): Int = CLASSES.firstOrNull { it >= width } ?: CLASSES.last()

    fun key(base: String, width: Int): String = "$base$MARK${classOf(width)}"

    /** The largest copy of [base] still in [memory]. */
    fun near(memory: MemoryCache?, base: String): MemoryCache.Key? {
        if (memory == null) return null
        return seen[base]?.sortedDescending()?.map { MemoryCache.Key("$base$MARK$it") }?.firstOrNull { memory[it] != null }
    }

    /** Puts the size class into the key of every request [Art] makes. */
    class Keys : Interceptor {
        override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
            val base = chain.request.memoryCacheKey
            val width = (chain.size.width as? Dimension.Pixels)?.px
            if (base == null || width == null || base.endsWith(FIXED) || base.endsWith("#mood")) return chain.proceed()
            seen.merge(base, setOf(classOf(width))) { a, b -> a + b }
            return chain.withRequest(chain.request.newBuilder().memoryCacheKey(key(base, width)).build()).proceed()
        }
    }

    /** The end of a key which asks for one small size only. */
    const val FIXED = "#obscure"
}
