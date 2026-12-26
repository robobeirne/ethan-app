package app.aurora.tv.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.PlayRequest
import app.aurora.silo.lounge.BlindTicket
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Art
import app.aurora.tv.ui.components.Centered
import app.aurora.tv.ui.components.EmptyNote
import app.aurora.tv.ui.components.ErrorPanel
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icon
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.Load
import app.aurora.tv.ui.components.PillButton
import app.aurora.tv.ui.components.Spinner
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.components.rememberLoader
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type

private val Paper = Color(0xFFF3E9D2)
private val PaperInk = Color(0xFF2A2018)
private val StubRed = Color(0xFFB3261E)

/**
 * A film picked for you with its name kept back: the ticket gives the age rating, the
 * length, the decade and a few clues, and nothing else. Start it and find out, draw
 * another, or give in and look.
 */
@Composable
fun BlindTicketScreen() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    var n by rememberSaveable { mutableIntStateOf(0) }
    var revealed by rememberSaveable(n) { mutableStateOf(false) }
    val loader = rememberLoader(Triple("ticket", n, graph.store.profile?.id to graph.demo)) { graph.lounge.ticket(n) }
    val play = remember { FocusRequester() }

    Box(Modifier.fillMaxSize().background(G.ground)) {
        // The sky, with the ticket stub's red in the far curtain.
        app.aurora.tv.ui.theme.Sky(tint = StubRed)
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(StubRed.copy(alpha = 0.3f), Color.Transparent), center = Offset(960f, 1080f), radius = 1300f)))
        when (val l = loader.load) {
            Load.Loading -> Centered { Spinner(36.dp) }
            is Load.Failed -> Centered { ErrorPanel(l.error, { loader.retry() }) }
            is Load.Ready -> {
                val ticket = l.value
                if (ticket == null) app.aurora.tv.ui.components.EmptySpot("No tickets left", "A blind ticket needs a film this profile has not seen. Add more to Silo and come back.", app.aurora.tv.ui.components.Icons.film)
                else {
                    Column(Modifier.fillMaxSize().padding(start = G.contentX, end = G.safeX, top = G.safeTop + 8.dp)) {
                        MarqueeText("Blind Ticket", 40.sp)
                        T("A film picked for you. No name, no poster, no trailer. Take your seat and find out.", Type.body)
                        Gap(h = 24.dp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Stub(ticket, revealed)
                            if (revealed) {
                                Gap(w = 24.dp)
                                Art(ticket.item.posterUrl, Modifier.width(150.dp).height(225.dp).clip(RoundedCornerShape(G.rCard)))
                            }
                        }
                        Gap(h = 24.dp)
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            PillButton("Start the film", Icons.play, focusRequester = play, onClick = { nav.go(Route.Player(PlayRequest(ticket.item.playTarget))) })
                            PillButton("Another ticket", Icons.shuffle, onClick = { n += 1 })
                            // One button that changes its job, so focus stays put when the name comes out.
                            PillButton(
                                if (revealed) "More info" else "Reveal", if (revealed) Icons.info else Icons.eyeOff,
                                onClick = { if (revealed) nav.go(Route.Details(ticket.item.detailTarget)) else revealed = true },
                            )
                        }
                    }
                    LaunchedEffect(ticket.item.id) { play.focusSoon() }
                }
            }
        }
    }
}

/** The ticket itself: a red stub, a tear line and the clues on cream paper. */
@Composable
private fun Stub(ticket: BlindTicket, revealed: Boolean) {
    val number = "%04d".format(Math.floorMod(ticket.item.id.hashCode(), 10000))
    Row(Modifier.width(600.dp).height(280.dp).clip(RoundedCornerShape(G.rCard)).background(Paper)) {
        Column(Modifier.width(150.dp).fillMaxHeight().background(StubRed), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.ticket, 38.dp, Color.White)
            Gap(h = 8.dp)
            MarqueeText("Admit", 28.sp, color = Color.White)
            MarqueeText("One", 28.sp, color = Color.White)
            Gap(h = 8.dp)
            T("No. $number", Type.label, color = Color(0xFFF6D9D6))
        }
        Canvas(Modifier.width(2.dp).fillMaxHeight()) {
            drawLine(Color(0x662A2018), Offset(size.width / 2, 8f), Offset(size.width / 2, size.height - 8f), strokeWidth = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 9f)))
        }
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp).padding(bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            T(if (revealed) "Tonight’s film is" else "Tonight’s film", Type.label, color = StubRed)
            MarqueeText(if (revealed) ticket.item.title else "? ? ?", 40.sp, color = PaperInk, maxLines = 2)
            Gap(h = 2.dp)
            // Whole lines or none: a clue the ticket has no room for is left off.
            Whole(4.dp) { ticket.clues.forEach { T(it, Type.title, color = PaperInk, maxLines = 2, size = 16.sp) } }
        }
    }
}

/** Lines under one another, [gap] apart, as many as fit whole. */
@Composable
private fun Whole(gap: androidx.compose.ui.unit.Dp, lines: @Composable () -> Unit) = androidx.compose.ui.layout.Layout(lines) { found, c ->
    val g = gap.roundToPx(); var y = 0
    val put = ArrayList<Pair<androidx.compose.ui.layout.Placeable, Int>>()
    for (m in found) {
        val p = m.measure(c.copy(minWidth = 0, minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity))
        if (y + p.height > c.maxHeight) break
        put += p to y; y += p.height + g
    }
    layout(c.maxWidth, (y - g).coerceAtLeast(0)) { put.forEach { (p, at) -> p.place(0, at) } }
}
