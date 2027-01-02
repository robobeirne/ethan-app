package app.aurora.tv.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.tint as asShown
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type

/**
 * The Lounge's own drawings, one for each game, on a grid of 96. [solid] parts are laid down first at a third of the
 * light, [line] parts over them at full strength, so every sign has a body and an edge. [number] is written on the sign.
 */
class LoungeSign(val tint: Color, val solid: String, val line: String, val number: Boolean = false)

internal val LOUNGE_SIGNS: Map<String, LoungeSign> = mapOf(
    "Sagas" to LoungeSign(Color(0xFFF0B45A), "M6 88C34 70 14 56 46 48S66 26 90 12L90 26C72 36 80 52 54 60S46 78 30 88z",
        "M6 88C34 70 14 56 46 48S66 26 90 12M30 88C46 78 28 68 54 60S72 36 90 26M20 40a8 8 0 1 0 0-16 8 8 0 0 0 0 16zM20 40v12M66 86a8 8 0 1 0 0-16 8 8 0 0 0 0 16z"),
    "Directors" to LoungeSign(Color(0xFFFF8A6B), "M14 42h68v38a4 4 0 0 1-4 4H18a4 4 0 0 1-4-4z",
        "M14 42h68v38a4 4 0 0 1-4 4H18a4 4 0 0 1-4-4zM14 42L11 29 77 13l3 13zM29 25l9 11M47 20l9 11M65 16l9 11"),
    "Actors" to LoungeSign(Color(0xFFFF9DB2), "M12 16h40v24c0 16-9 26-20 26S12 56 12 40z",
        "M12 16h40v24c0 16-9 26-20 26S12 56 12 40zM22 32h6M36 32h6M22 46c5 7 15 7 20 0M62 30h22v24c0 16-9 26-20 26-6 0-11-3-15-8M66 48h.5M78 48h.5M60 68c4-6 10-6 14 0"),
    "Channels" to LoungeSign(Color(0xFF7FD0F5), "M12 32h72a4 4 0 0 1 4 4v42a4 4 0 0 1-4 4H12a4 4 0 0 1-4-4V36a4 4 0 0 1 4-4z",
        "M12 32h72a4 4 0 0 1 4 4v42a4 4 0 0 1-4 4H12a4 4 0 0 1-4-4V36a4 4 0 0 1 4-4zM48 32L32 12M48 32l16-20M20 44h40v26H20zM74 46v.5M74 58v.5"),
    "Movie Night" to LoungeSign(Color(0xFFF7D154), "M62 32h24v14a12 12 0 0 1-24 0z",
        "M10 16h16v20H10M10 60h16v20H10M26 26h14v44H26M40 48h12M62 32h24v14a12 12 0 0 1-24 0zM74 58v10M64 72h20"),
    "Quiz Night" to LoungeSign(Color(0xFFB79CFF), "M18 12h60a8 8 0 0 1 8 8v40a8 8 0 0 1-8 8H46L30 84V68H18a8 8 0 0 1-8-8V20a8 8 0 0 1 8-8z",
        "M18 12h60a8 8 0 0 1 8 8v40a8 8 0 0 1-8 8H46L30 84V68H18a8 8 0 0 1-8-8V20a8 8 0 0 1 8-8zM39 32a9.500 9.500 0 1 1 14 8.500c-3.500 2-5 3.500-5 7.500M48 57v.5"),
    "Blind Ticket" to LoungeSign(Color(0xFFFF7A70), "M8 30l70-12 3 16a8 8 0 0 0 3 16l3 16-70 12-3-16a8 8 0 0 0-3-16z",
        "M8 30l70-12 3 16a8 8 0 0 0 3 16l3 16-70 12-3-16a8 8 0 0 0-3-16zM60 23l1 6M62 35l1 6M64 47l1 6M66 59l1 6M22 46c8 7 20 5 26-4M27 53l-2 6M37 53l1 6M45 48l4 5"),
    "Time Machine" to LoungeSign(Color(0xFFF2B36B), "M8 68a40 40 0 0 1 80 0z",
        "M8 68a40 40 0 0 1 80 0zM48 68l16-22M48 36v-1M25 45l-1-1M71 45l1-1M16 62h-1M80 62h1M20 82h56"),
    "Moments" to LoungeSign(Color(0xFF8FE3C0), "M26 12h44v72L48 66 26 84z", "M26 12h44v72L48 66 26 84zM38 30h20M38 42h12"),
    "Advent Calendar" to LoungeSign(Color(0xFF7FE0B0), "M14 12h48v72H14z", "M14 12h48v72H14zM62 12l22 9v70l-22-7M76 52v5", number = true),
    "Year" to LoungeSign(Color(0xFF8FDB8A), "M12 62h14v22H12zM34 46h14v38H34zM56 54h14v30H56zM78 26h10v58H78z",
        "M12 62h14v22H12zM34 46h14v38H34zM56 54h14v30H56zM78 26h10v58H78zM12 40L38 22l22 10L86 10"),
    "Badges" to LoungeSign(Color(0xFFF7D154), "M48 60a24 24 0 1 0 0-48 24 24 0 0 0 0 48z",
        "M48 60a24 24 0 1 0 0-48 24 24 0 0 0 0 48zM34 56l-8 30 14-6 8 10 8-10 14 6-8-30M48 23l4 8.500 9 1-6.500 6.500 1.500 9-8-4.500-8 4.500 1.500-9L35 32.500l9-1z"),
    "Can’t Decide?" to LoungeSign(Color(0xFFB8A5FF), "M10 40l38-10 10 38-38 10z",
        "M10 40l38-10 10 38-38 10zM24 47v.5M44 42v.5M34 54.500v.5M29 67v.5M48 61v.5M54 22l28-8 8 30-24 7M74 24v.5M80 36v.5"),
    "Cinema Passport" to LoungeSign(Color(0xFF5FD3B3), "M48 10a38 38 0 1 0 0 76 38 38 0 0 0 0-76z", "M48 10a38 38 0 1 0 0 76 38 38 0 0 0 0-76zM10 48h76M48 10c-20 20-20 56 0 76M48 10c20 20 20 56 0 76M17 28h62M17 68h62"),
    "Seen It?" to LoungeSign(Color(0xFF8CC8FF), "M28 14h40a6 6 0 0 1 6 6v56a6 6 0 0 1-6 6H28a6 6 0 0 1-6-6V20a6 6 0 0 1 6-6z", "M28 14h40a6 6 0 0 1 6 6v56a6 6 0 0 1-6 6H28a6 6 0 0 1-6-6V20a6 6 0 0 1 6-6zM36 50l9 9 16-20M12 40l-7 8 7 8M84 40l7 8-7 8"),
    "Poster Duels" to LoungeSign(Color(0xFFFFA36B), "M8 22h30v52H8zM58 22h30v52H58z", "M8 22h30v52H8zM58 22h30v52H58zM52 30l-8 16h8l-8 16"),
    "Quests" to LoungeSign(Color(0xFF6FCF97), "M16 12h64v72H16z", "M16 12h64v72H16zM27 30l5 5 9-10M50 30h20M27 48l5 5 9-10M50 48h20M27 66l5 5 9-10M50 66h20"),
    "On This Day" to LoungeSign(Color(0xFFF2994A), "M12 22h72v62H12z", "M12 22h72v62H12zM12 38h72M30 12v16M66 12v16M36 50h24v22H36zM48 50v22"),
    "Six Degrees" to LoungeSign(Color(0xFF56CCF2), "M20 32a10 10 0 1 0 0-20 10 10 0 0 0 0 20zM76 84a10 10 0 1 0 0-20 10 10 0 0 0 0 20z",
        "M20 32a10 10 0 1 0 0-20 10 10 0 0 0 0 20zM76 84a10 10 0 1 0 0-20 10 10 0 0 0 0 20zM48 58a10 10 0 1 0 0-20 10 10 0 0 0 0 20zM27 29l14 12M55 55l14 12"),
)

/** One sign, drawn [size] square. */
@Composable
internal fun SignArt(name: String, size: Dp, number: String? = null, strength: Float = 1f) {
    val s = LOUNGE_SIGNS[if (name.startsWith("Your ")) "Year" else name] ?: return
    val solid = remember(name) { PathParser().parsePathString(s.solid).toPath() }
    val line = remember(name) { PathParser().parsePathString(s.line).toPath() }
    // In a black and white look a sign takes its colour only while you stand on it, as a picture does.
    val tint = if (app.aurora.tv.ui.components.LocalLit.current) s.tint else G.asShown(s.tint)
    val ink = lerp(tint, Color.White, 0.25f)
    Box(Modifier.size(size)) {
        Canvas(Modifier.fillMaxSize()) {
            scale(this.size.width / 96f, this.size.height / 96f, androidx.compose.ui.geometry.Offset.Zero) {
                drawPath(solid, tint.copy(alpha = 0.32f * strength))
                drawPath(line, ink.copy(alpha = strength), style = Stroke(3.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
        if (s.number && number != null) MarqueeText(number, if (app.aurora.tv.ui.theme.Look.now.spec.names == app.aurora.silo.look.Face.Wide) 16.sp else 28.sp, Modifier.align(Alignment.Center).offset(x = -size * 0.105f), color = Color.White)
    }
}

/** A small door of the Lounge: its own sign on a ground of its own colour, the name, and where the profile stands. */
/** A door's name at its smallest: in the look's own letters where those are the wide ones, so the page speaks in one hand. */
private fun small(): androidx.compose.ui.text.TextStyle = if (app.aurora.tv.ui.theme.Look.now.spec.headings != app.aurora.silo.look.Face.Wide) Type.label
    else Type.heading.copy(fontSize = 14.sp, lineHeight = 18.sp, letterSpacing = 0.sp, textGeometricTransform = androidx.compose.ui.text.style.TextGeometricTransform(scaleX = 0.72f))

@Composable
internal fun SignTile(name: String, line: String, number: String?, modifier: Modifier, fr: FocusRequester?, onFocus: () -> Unit, among: List<String> = emptyList(), onClick: () -> Unit) {
    val own = LOUNGE_SIGNS[if (name.startsWith("Your ")) "Year" else name]?.tint ?: G.accent
    Focusable(onClick, modifier, onFocus = { if (it) onFocus() }, shape = RoundedCornerShape(G.rCard), focusRequester = fr, label = "$name. $line") { f ->
        val tint = if (f) own else G.asShown(own)
        // Lit from the sign's corner, dark at the foot where the words stand: a picture's own light, without a picture.
        Box(Modifier.fillMaxSize().background(G.artShade).background(Brush.linearGradient(0f to tint.copy(alpha = 0.44f), 0.55f to tint.copy(alpha = 0.16f), 1f to tint.copy(alpha = 0.06f))))
        // Grown letters take the room of a smaller sign, so the line under the name keeps both its lines.
        val grown = app.aurora.tv.ui.theme.TextSize.now != app.aurora.tv.ui.theme.TextSize.Normal
        Box(Modifier.padding(start = 12.dp, top = 8.dp)) { SignArt(name, if (grown) 36.dp else 48.dp, number) }
        // The names stand on one line along the row, whatever the line under them needs.
        Column(Modifier.padding(start = 12.dp, top = if (grown) 48.dp else 64.dp, end = 8.dp)) {
            app.aurora.tv.ui.components.FitLine(name, Type.marquee, listOf(20.sp, 16.sp), color = G.onArt, with = among, plain = small())
            Gap(h = 2.dp)
            T(line.replace(" of ", "\u00A0of\u00A0"), Type.caption, color = G.onArtDim, maxLines = 2)
        }
    }
}
