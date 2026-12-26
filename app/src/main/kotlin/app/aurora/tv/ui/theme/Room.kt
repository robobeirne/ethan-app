package app.aurora.tv.ui.theme

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.unit.dp
import app.aurora.silo.look.Scene
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.nav.Tab

/** The room a look makes round the pages: how clear its picture stands behind the one in view, and what lies before a film. */
object Room {
    /** True while a child's Home stands at its top, where the picture is what the page shows. */
    var large by mutableStateOf(false)
    /** The arrow that moved focus last. Colour floods into a black and white picture from the side focus came from. */
    var went: Key? = null

    /** How clear the look's picture stands behind a page, 0 to 1: whole where it is the page's own picture, less behind words, least under rows of cards. */
    @Composable
    internal fun clear(): Float {
        if (large) return 1f
        val nav = app.aurora.tv.ui.nav.LocalNav.current
        return when (nav.current) {
            Route.Profiles, is Route.SignIn, is Route.Looks -> 1f
            else -> if (words(nav.current, nav.tab)) behindWords(Look.now.scene) else 0.24f
        }
    }

    /** How clear the picture of [scene] stands behind words: less where it is bright water, so quiet words stay readable on it. */
    internal fun behindWords(scene: Scene): Float = if (scene == Scene.Sea) 0.36f else 0.62f

    /** Pages that hold words and no cards. */
    internal fun words(route: Route, tab: Tab): Boolean = when (route) {
        is Route.Main -> tab == Tab.Settings
        is Route.SettingsPage, Route.HomeRows, Route.Reports, Route.Quiz, Route.Inbox, Route.Connect, Route.Faces -> true
        else -> false
    }

    /** What a main page keeps of the room over its big picture: in Aurora, where the page is [bare] of a picture, a little northern light along the top. */
    @Composable
    fun Over(rows: Boolean, bare: Boolean) { if (rows && bare && Look.now.scene == Scene.Aurora) Crown() }

    /** What stands before every page: in a theatre with the lights down Daylight's paper stays as the white edge of a print. It steps back while a panel is open. */
    @Composable
    fun Front(shown: Boolean) {
        val clear = animateFloatAsState(if (shown) 1f else 0f, tween(Motion.ms(G.normal)), label = "front")
        if (Look.now.id != "daylight-stage" || !shown && clear.value == 0f) return
        PrintEdge(Modifier.graphicsLayer { alpha = clear.value })
    }

    /** The white edge of a photograph, all round a page made of one: the light of the day stays in the room. */
    @Composable
    private fun PrintEdge(modifier: Modifier) = Canvas(modifier.fillMaxSize()) {
        val e = EDGE.toPx(); val r = 14.dp.toPx()
        val inner = RoundRect(Rect(e, e, size.width - e, size.height - e), CornerRadius(r))
        val p = Path().apply { fillType = PathFillType.EvenOdd; addRect(Rect(0f, 0f, size.width, size.height)); addRoundRect(inner) }
        drawPath(p, Brush.verticalGradient(listOf(Color(0xFFFCF8EF), Color(0xFFEFE6D6))))
        drawPath(Path().apply { addRoundRect(inner) }, Color(0x40000000), style = Stroke(1.dp.toPx()))
    }
    private val EDGE = 8.dp
}
