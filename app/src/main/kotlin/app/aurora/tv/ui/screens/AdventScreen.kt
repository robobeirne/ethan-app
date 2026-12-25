package app.aurora.tv.ui.screens

import kotlinx.datetime.toKotlinLocalDate

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.lounge.Advent
import app.aurora.silo.lounge.AdventDoor
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Art
import app.aurora.tv.ui.components.Centered
import app.aurora.tv.ui.components.EmptyNote
import app.aurora.tv.ui.components.ErrorPanel
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icon
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.Load
import app.aurora.tv.ui.components.Spinner
import app.aurora.tv.ui.components.Toast
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.components.rememberLoader
import app.aurora.tv.ui.components.runtimeText
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.Motion
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Today
import app.aurora.tv.ui.theme.Type

private val GOLD = Color(0xFFE9C46A)

/**
 * An advent calendar from the library: 24 doors, a film a night until Christmas Eve.
 * Doors up to today open on OK and show their film; OK again opens its page. Later doors
 * stay locked. Opened doors are remembered for the profile.
 */
@Composable
fun AdventScreen() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val today = Today.date
    val year = today.year
    val upTo = Advent.openUpTo(today.toKotlinLocalDate())
    val loader = rememberLoader("advent" to Triple(graph.store.profile?.id, graph.demo, year)) { graph.lounge.advent() }
    var opened by remember(graph.store.profile?.id) { mutableStateOf(Advent.opened(graph.settings.adventOpened, year)) }
    var focusedDay by remember { mutableIntStateOf(upTo.coerceIn(1, Advent.DOORS)) }
    val start = remember { FocusRequester() }

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0C1B2E), G.ground)))) {
        // Under the same sky as the rest of the app: stars, and a cold blue in the far curtain.
        if (!app.aurora.tv.ui.theme.Look.classic) app.aurora.tv.ui.theme.Sky(stars = true, tint = Color(0xFF5BA8FF))
        if (graph.settings.seasonal) Snow()
        if (!Advent.inSeason(today.toKotlinLocalDate())) app.aurora.tv.ui.components.EmptySpot("The calendar hangs in December", "Come back on 1 December for a film a night until Christmas Eve.", app.aurora.tv.ui.components.Icons.calendar)
        else when (val l = loader.load) {
            Load.Loading -> Centered { Spinner(36.dp) }
            is Load.Failed -> Centered { ErrorPanel(l.error, loader::retry) }
            is Load.Ready -> {
                val doors = l.value
                val focused = doors.getOrNull(focusedDay - 1)
                Column(Modifier.fillMaxSize().padding(start = G.contentX, end = G.safeX, top = G.safeTop + 8.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                        Column(Modifier.weight(1f)) {
                            MarqueeText("Advent $year", 40.sp)
                            T("A film a night until Christmas Eve. ${opened.size} of ${Advent.DOORS} doors opened.", Type.body)
                        }
                        // What the door in focus holds, or when it opens.
                        if (focused != null) Column(horizontalAlignment = Alignment.End) {
                            T("${focused.day} December", Type.title)
                            val item = focused.item
                            T(when {
                                focused.day > upTo -> (focused.day - today.dayOfMonth).let { if (it == 1) "Opens tomorrow" else "Opens in $it days" }
                                focused.day !in opened -> "Press OK to open"
                                item == null -> "A night off: watch anything you like"
                                else -> listOfNotNull(item.title, item.year?.toString(), runtimeText(item.totalSeconds).ifEmpty { null }).joinToString(" · ")
                            }, Type.meta, maxLines = 1)
                        }
                    }
                    Gap(h = 12.dp)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        doors.chunked(8).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row.forEach { d ->
                                    Door(d, locked = d.day > upTo, open = d.day in opened, today = d.day == today.dayOfMonth,
                                        fr = if (d.day == upTo.coerceIn(1, Advent.DOORS)) start else null, onFocus = { if (it) focusedDay = d.day }) {
                                        when {
                                            d.day > upTo -> Toast.show("Door ${d.day} opens on ${d.day} December.")
                                            d.day !in opened -> {
                                                opened = opened + d.day
                                                graph.settings.adventOpened = Advent.save(opened, year)
                                                Toast.show(d.item?.let { "Door ${d.day}: ${it.title}" } ?: "Door ${d.day}: a night off. Watch anything you like.")
                                            }
                                            else -> d.item?.let { nav.go(Route.Details(it.detailTarget)) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                LaunchedEffect(Unit) { start.focusSoon() }
            }
        }
    }
}

@Composable
private fun Door(door: AdventDoor, locked: Boolean, open: Boolean, today: Boolean, fr: FocusRequester?, onFocus: (Boolean) -> Unit, onClick: () -> Unit) {
    val item = door.item
    // The door turns on its hinge: the face swaps at the half turn.
    val turn by animateFloatAsState(if (open) 180f else 0f, tween(Motion.ms(520)), label = "door")
    val poster = item?.posterUrl ?: item?.seriesPosterUrl
    val spoken = when {
        locked -> "Door ${door.day}, locked"
        !open -> "Door ${door.day}, ready to open"
        item == null -> "Door ${door.day}, a night off"
        else -> "Door ${door.day}, ${item.title}"
    }
    Focusable(onClick, Modifier.size(88.dp, 132.dp).graphicsLayer { transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f); rotationY = if (turn <= 90f) turn else turn - 180f; cameraDistance = 14f * density },
        focusRequester = fr, onFocus = onFocus, label = spoken, aura = poster.takeIf { open }) {
        if (turn > 90f) {
            if (poster != null) Art(poster, Modifier.fillMaxSize())
            else Box(Modifier.fillMaxSize().background(Color(0xFF16283D)), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.snowflake, 26.dp, Color(0xFF9FC4E8))
                    Gap(h = 8.dp)
                    T(item?.title ?: "A night off", Type.caption, color = G.inkDim, size = 14.sp, maxLines = 3, modifier = Modifier.padding(horizontal = 8.dp), align = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
            Box(Modifier.align(Alignment.TopStart).padding(4.dp).size(22.dp).background(Color(0xD9101012), CircleShape), contentAlignment = Alignment.Center) {
                T("${door.day}", Type.label, size = 14.sp, maxLines = 1)
            }
        } else if (locked) {
            Box(Modifier.fillMaxSize().background(Color(0xFF13202F)))
            MarqueeText("${door.day}", 40.sp, Modifier.align(Alignment.Center), color = Color(0xFF55677B))
            Icon(Icons.lock, 12.dp, Color(0xFF55677B), Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp))
        } else {
            val red = door.day % 2 == 1
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(if (red) listOf(Color(0xFFA32222), Color(0xFF6B1217)) else listOf(Color(0xFF1F6B45), Color(0xFF12442C)))))
            Box(Modifier.fillMaxSize().padding(4.dp).border(1.dp, GOLD.copy(alpha = 0.65f), RoundedCornerShape(G.rSmall)))
            MarqueeText("${door.day}", 40.sp, Modifier.align(Alignment.Center), color = Color(0xFFFFF3D6))
            Box(Modifier.align(Alignment.CenterEnd).padding(end = 12.dp).size(6.dp).background(GOLD, CircleShape))
            if (today) T("Today", Type.caption, Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp), color = GOLD, size = 14.sp, maxLines = 1)
        }
    }
}
