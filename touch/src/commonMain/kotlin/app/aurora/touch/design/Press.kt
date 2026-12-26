package app.aurora.touch.design

import androidx.compose.foundation.Indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.requireDensity
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.roundToInt
import androidx.compose.foundation.clickable as plainClickable
import androidx.compose.foundation.combinedClickable as plainCombinedClickable
import androidx.compose.foundation.selection.toggleable as plainToggleable

// Everything a finger presses on these pages goes through here, so that the floating bar knows what it cuts.
//
// A screen reader is told of the part of a button that nothing covers. One that begins just above the bar
// would be a few points high for it, too small to point at. Such a button counts as covered instead: the
// reader scrolls to it, as it does to those further down the page. A finger is not held back.

internal fun Modifier.clickable(enabled: Boolean = true, onClickLabel: String? = null, role: Role? = null, onClick: () -> Unit): Modifier =
    then(Pressed).plainClickable(enabled, onClickLabel, role, onClick = onClick)

/** With a source and a mark of its own: the shade behind a sheet, which is no button of the page. */
internal fun Modifier.clickable(interactionSource: MutableInteractionSource, indication: Indication?, onClickLabel: String? = null, role: Role? = null, onClick: () -> Unit): Modifier =
    plainClickable(interactionSource, indication, true, onClickLabel, role, onClick)

internal fun Modifier.combinedClickable(enabled: Boolean = true, onClickLabel: String? = null, role: Role? = null, onLongClickLabel: String? = null, onLongClick: (() -> Unit)? = null, onClick: () -> Unit): Modifier =
    then(Pressed).plainCombinedClickable(enabled, onClickLabel, role, onLongClickLabel, onLongClick, onClick = onClick)

internal fun Modifier.toggleable(value: Boolean, role: Role? = null, onValueChange: (Boolean) -> Unit): Modifier =
    then(Pressed).plainToggleable(value, role = role, onValueChange = onValueChange)

/** The bar's upper edge, and the buttons near it. */
internal object BarEdge {
    /** In the root. Nought while there is no bar. */
    var top by mutableStateOf(0f)

    /** Goes up when a button near the bar has moved. */
    var moves by mutableIntStateOf(0)
    private var count = 0
    private val near = HashMap<Any, Rect>()

    fun at(who: Any, place: Rect?) {
        if (if (place == null) near.remove(who) == null else near.put(who, place) == place) return
        count++; moves = count
    }

    /** What shows of each button the bar cuts, where that is less than [least] high. */
    fun slivers(least: Float): List<Rect> = near.values.filter { top - it.top >= 0.5f && top - it.top < least && it.bottom - top >= 0.5f }.map { Rect(it.left, it.top, it.right, top) }.distinct()
}

private val LEAST = 48.dp
private val NEAR = 240.dp

private data object Pressed : ModifierNodeElement<PressedNode>() {
    override fun create() = PressedNode()
    override fun update(node: PressedNode) = Unit
}

private class PressedNode : Modifier.Node(), GlobalPositionAwareModifierNode {
    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        val y = coordinates.positionInRoot().y; val end = y + coordinates.size.height
        val foot = coordinates.findRootCoordinates().size.height
        val seen = if (y < foot && end > foot - with(requireDensity()) { NEAR.toPx() }) coordinates.boundsInRoot() else Rect.Zero
        BarEdge.at(this, if (seen.width > 0f) Rect(seen.left, y, seen.right, end) else null)
    }

    override fun onDetach() = BarEdge.at(this, null)
}

/** The bar's edge starts here. */
internal fun barEdge(): Modifier = Modifier.onGloballyPositioned { BarEdge.top = it.positionInRoot().y }

/** Lies between the page and the bar, over what the bar leaves of a button too small to point at. A page on the move has none. */
@Composable
internal fun BarSlivers() {
    val least = with(LocalDensity.current) { LEAST.toPx() }
    var over by remember { mutableStateOf(emptyList<Rect>()) }
    LaunchedEffect(least) {
        snapshotFlow { BarEdge.top to BarEdge.moves }.collectLatest { over = emptyList(); delay(80); over = BarEdge.slivers(least) }
    }
    // Read once: the parts and their places come from the same list, also when the page moves before they are laid out.
    val now = over
    if (now.isNotEmpty()) Layout({ now.forEach { _ -> Box(Modifier.selectableGroup()) } }) { parts, room ->
        val laid = parts.zip(now) { m, r -> r to m.measure(Constraints.fixed(r.width.roundToInt(), r.height.roundToInt())) }
        layout(room.maxWidth, room.maxHeight) { laid.forEach { (r, p) -> p.place(r.left.roundToInt(), r.top.roundToInt()) } }
    }
}
