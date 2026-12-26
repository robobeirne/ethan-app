package app.aurora.tv.ui.screens

import kotlinx.datetime.toKotlinTimeZone

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.lounge.Badge
import app.aurora.silo.lounge.Badges
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Centered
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
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import java.time.ZoneId

/** The drawing for a badge's [Badge.icon] name. */
fun badgeIcon(name: String): ImageVector = when (name) {
    "play" -> Icons.play; "film" -> Icons.film; "star" -> Icons.star; "tv" -> Icons.tv; "grid" -> Icons.grid; "clock" -> Icons.clock
    "reel" -> Icons.reel; "globe" -> Icons.globe; "subtitles" -> Icons.subtitles; "bolt" -> Icons.bolt; "calendar" -> Icons.calendar
    "moon" -> Icons.moon; "thumb" -> Icons.thumbUp; "flag" -> Icons.flag; "trophy" -> Icons.trophy; "crown" -> Icons.crown; "gift" -> Icons.gift
    else -> Icons.star
}

private val BADGE_TINTS = listOf(0xFFF2C94C, 0xFF56CCF2, 0xFFEB5757, 0xFF6FCF97, 0xFFBB6BD9, 0xFFF2994A).map { Color(it) }

/**
 * Badges the profile earned by watching: first night, 100 titles, eight genres, a finished
 * saga and more. An earned badge is a lit medal; the others show how far along they are.
 * Counted from Silo's watch history, so they follow the profile to any TV.
 */
@Composable
fun BadgesScreen() {
    val graph = LocalGraph.current
    val loader = rememberLoader("badges" to Triple(graph.store.profile?.id, graph.demo, graph.homeTick)) { Badges.all(graph.lounge.badgeFacts(), ZoneId.systemDefault().toKotlinTimeZone()) }
    val first = remember { FocusRequester() }
    var focused by remember { mutableStateOf<Badge?>(null) }
    app.aurora.tv.ui.theme.SkyBox {
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0x33F2C94C), Color.Transparent), center = Offset(1700f, 0f), radius = 1300f)))
        when (val l = loader.load) {
            Load.Loading -> Centered { Spinner(36.dp) }
            is Load.Failed -> Centered { ErrorPanel(l.error, loader::retry) }
            is Load.Ready -> {
                val badges = l.value
                val earned = badges.count { it.earned }
                Column(Modifier.fillMaxSize().padding(start = G.contentX, end = G.safeX, top = G.safeTop + 8.dp)) {
                    MarqueeText("Badges", 40.sp)
                    T("$earned of ${badges.size} earned" + if (earned == badges.size) ". A full set." else "", Type.body)
                    Gap(h = 8.dp)
                    // The badge in focus, in words: what it asks and how far along it is.
                    val b = focused ?: badges.first()
                    T(b.name + ": " + b.how + ". " + (if (b.earned) "Earned." else (b.count ?: "Not yet") + "."), Type.meta, color = G.ink, maxLines = 1)
                    Gap(h = 12.dp)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        badges.chunked(6).forEachIndexed { r, row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                row.forEachIndexed { i, badge ->
                                    BadgeCell(badge, BADGE_TINTS[(r * 6 + i) % BADGE_TINTS.size], if (r == 0 && i == 0) first else null) { if (it) focused = badge }
                                }
                            }
                        }
                    }
                }
                LaunchedEffect(Unit) { first.focusSoon() }
            }
        }
    }
}

@Composable
private fun BadgeCell(b: Badge, tint: Color, fr: FocusRequester?, onFocus: (Boolean) -> Unit) {
    val state = if (b.earned) "earned" else b.count ?: "not yet earned"
    Focusable({ Toast.show(if (b.earned) "${b.name}: earned." else "${b.name}: ${b.how.replaceFirstChar { it.lowercase() }}.") },
        Modifier.size(128.dp, 116.dp), shape = RoundedCornerShape(G.rCard), focusRequester = fr, onFocus = onFocus, label = "${b.name}, $state. ${b.how}") { f ->
        Box(Modifier.fillMaxSize().background(if (b.earned) tint.copy(alpha = 0.16f).compositeOver(G.surface) else Color(0xFF17171A)))
        Column(Modifier.fillMaxSize().padding(top = 8.dp, start = 8.dp, end = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(58.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val w = 4.dp.toPx()
                    val inset = Offset(w / 2, w / 2)
                    val arc = Size(size.width - w, size.height - w)
                    if (b.earned) {
                        drawCircle(tint, size.minDimension / 2 - w)
                        drawCircle(tint.copy(alpha = 0.45f), size.minDimension / 2 - w / 2, style = Stroke(w))
                    } else {
                        drawCircle(Color(0xFF232327), size.minDimension / 2 - w)
                        drawArc(Color(0x26FFFFFF), 0f, 360f, false, inset, arc, style = Stroke(w))
                        // How far along, clockwise from the top.
                        if (b.progress > 0f) drawArc(tint, -90f, 360f * b.progress, false, inset, arc, style = Stroke(w, cap = StrokeCap.Round))
                    }
                }
                Icon(badgeIcon(b.icon), 24.dp, if (b.earned) Color(0xFF1A1A1C) else G.muted)
            }
            Gap(h = 8.dp)
            T(b.name, Type.label, size = 14.sp, maxLines = 1, align = TextAlign.Center, color = if (b.earned) G.ink else G.inkDim)
            T(if (b.earned) "Earned" else b.count ?: "Not yet", Type.caption, size = 14.sp, maxLines = 1, color = if (b.earned) tint else G.muted)
        }
    }
}
