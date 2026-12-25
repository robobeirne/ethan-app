package app.aurora.tv.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * How large the app's letters are, as the profile chose under Accessibility. The small sizes grow most: they are the
 * ones which are hard to read, and a page's name has size enough. Every size of the scale is drawn through this one
 * table, so no screen knows about it.
 */
enum class TextSize(val key: String, val label: String, private val steps: List<Pair<Float, Float>>, private val scale: Float) {
    Normal("normal", "Normal", emptyList(), 1f),
    Large("large", "Large", listOf(14f to 16f, 16f to 18f, 20f to 22f, 28f to 30f, 40f to 42f, 84f to 84f), 1.125f),
    Largest("largest", "Largest", listOf(14f to 18f, 16f to 20f, 20f to 24f, 28f to 32f, 40f to 44f, 84f to 84f), 1.25f);

    /** The size a letter of [size] is drawn at. Between two steps it lies between them. */
    fun of(size: Float): Float = walk(size, steps)
    private fun back(size: Float): Float = walk(size, steps.map { it.second to it.first })

    private fun walk(v: Float, line: List<Pair<Float, Float>>): Float {
        val (first, last) = (line.firstOrNull() ?: return v) to line.last()
        if (v <= first.first) return v * first.second / first.first
        if (v >= last.first) return v * last.second / last.first
        val i = line.indexOfLast { it.first <= v }
        val (a, b) = line[i] to line[i + 1]
        return a.second + (b.second - a.second) * (v - a.first) / (b.first - a.first)
    }

    /** [base], with letters of this size. The measuring of words goes through it too, so what fits is worked out as it is drawn. */
    fun on(base: Density): Density = if (this == Normal) base else Grown(base, this)

    private data class Grown(val base: Density, val size: TextSize) : Density {
        override val density get() = base.density
        // Over 1.05 the text engine keeps each line's height in step with its letters.
        override val fontScale get() = base.fontScale * size.scale
        override fun TextUnit.toDp(): Dp = (size.of(value) * base.fontScale).dp
        override fun Dp.toSp(): TextUnit = size.back(value / base.fontScale).sp
    }

    companion object {
        var now by mutableStateOf(Normal)
        /** The lines a short text takes where one is enough at Normal: grown letters go on to a second. */
        val shortLines: Int get() = if (now == Normal) 1 else 2
        fun of(key: String): TextSize = entries.firstOrNull { it.key == key } ?: Normal
    }
}
