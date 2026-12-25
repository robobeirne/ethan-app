package app.aurora.tv.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.SettingKeys
import app.aurora.tv.ServerFeatures
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icon
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.tint
import app.aurora.tv.ui.theme.Type

/*
 * What a setting does, seen before it is read: a television as wide as the help's column, showing the setting as it
 * stands now. It is painted from the look in use, so it is right in every one. A setting which changes nothing on
 * the screen has no picture.
 */

/** Names the setting a picture is wanted for: its [key], the [value] it stands at, and that value as the row [says] it. */
class Pictured(val key: String, val value: String, val says: String)

private typealias Scene = @Composable BoxScope.(Pictured) -> Unit

/** The picture of [p], or nothing where there is none to paint. */
@Composable
internal fun SettingPicture(p: Pictured, modifier: Modifier = Modifier) {
    val scene = SCENES[p.key] ?: return
    Box(modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(G.rCard)).background(G.surface).clearAndSetSemantics {}) {
        scene(p)
        Box(Modifier.fillMaxSize().border(1.dp, G.ink.copy(alpha = 0.12f), RoundedCornerShape(G.rCard)))
    }
}

/** The look's own small corner, for cards as small as these. */
private val tiny get() = RoundedCornerShape(G.rSmall * 0.5f)

internal fun hasPicture(key: String) = key in SCENES

/** The picture that stands for a whole group of settings, while nobody is on one of its lines yet. */
internal fun hubPicture(hub: String?): Pictured? = when (hub) {
    "watching" -> "next"; "sound" -> "Subtitle style"; "people" -> "Kids mode"; "looks" -> "Look"; "access" -> "text"; "homes" -> "Home rows"; "yours" -> "logos"; "about" -> "lift"; else -> null
}?.takeIf(::hasPicture)?.let { Pictured(it, "on", "On") }

private fun on(p: Pictured) = p.says != "Off" && p.value != "off" && p.value != "false"

/** A film: an evening sky, the moon, and hills. [dim] takes the light down. */
@Composable
private fun Film(modifier: Modifier = Modifier, dim: Float = 0f) = Canvas(modifier.fillMaxSize()) {
    val dark = G.artShade
    drawRect(Brush.verticalGradient(listOf(lerp(dark, G.accent, 0.62f), lerp(dark, G.accentTo(), 0.34f), dark)))
    drawCircle(G.onArt.copy(alpha = 0.92f), size.height * 0.11f, Offset(size.width * 0.72f, size.height * 0.28f))
    fun hill(from: Float, top: Float, to: Float, c: Color) = drawPath(Path().apply {
        moveTo(0f, size.height); lineTo(0f, size.height * from)
        cubicTo(size.width * 0.3f, size.height * top, size.width * 0.6f, size.height * 1.02f, size.width, size.height * to); lineTo(size.width, size.height); close()
    }, c)
    hill(0.62f, 0.34f, 0.56f, lerp(dark, G.accent, 0.28f)); hill(0.86f, 0.62f, 0.78f, lerp(dark, Color.Black, 0.35f))
    if (dim > 0f) drawRect(dark.copy(alpha = dim))
}
private fun G.accentTo(): Color = app.aurora.tv.ui.theme.Look.now.accentTo

/** A line of words, as a bar of light. */
@Composable
private fun Line(width: Dp, c: Color = G.ink, h: Dp = 4.dp) = Box(Modifier.size(width, h).background(c, CircleShape))

@Composable
private fun BoxScope.Words(text: String, at: Alignment = Alignment.Center) = T(text, Type.label, Modifier.align(at).padding(12.dp), color = G.onArt, maxLines = 1, shadow = true)

/** A button on the film. */
@Composable
private fun BoxScope.Pill(text: String, at: Alignment = Alignment.BottomEnd, light: Boolean = true) =
    Box(Modifier.align(at).padding(12.dp).background(if (light) Color.White else G.artShade.copy(alpha = 0.72f), CircleShape).padding(horizontal = 12.dp, vertical = 4.dp)) { T(text, Type.caption, color = if (light) Color.Black else G.onArt, maxLines = 1) }

/** One row of cards on a page, [i] of them special. */
@Composable
private fun BoxScope.Cards(tall: Boolean = true, count: Int = 4, under: @Composable (Int) -> Unit = {}, over: @Composable BoxScope.(Int) -> Unit = {}) =
    Row(Modifier.align(Alignment.Center).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(count) { i ->
            Column(Modifier.weight(1f)) {
                Box(Modifier.fillMaxWidth().aspectRatio(if (tall) 2f / 3f else 16f / 9f).clip(tiny).background(Brush.verticalGradient(listOf(lerp(G.surfaceHi, G.accent, 0.2f + 0.16f * i), G.surfaceHi)))) { over(i) }
                under(i)
            }
        }
    }

/** A page as the whole app has it: row under row of small cards. */
@Composable
private fun BoxScope.Many() = Column(Modifier.align(Alignment.Center).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    repeat(3) { r -> Line(32.dp, G.muted); Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { repeat(5) { i -> Box(Modifier.weight(1f).height(20.dp).background(lerp(G.surfaceHi, G.accent, 0.12f * ((i + r) % 4)), tiny)) } } }
}

/** A line of subtitles, or none. */
private val subtitles: Scene = { p -> Film(); if (on(p) && p.value != "never") Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp).background(Color.Black.copy(alpha = 0.72f), tiny).padding(horizontal = 8.dp, vertical = 2.dp)) { T("Where were you?", Type.caption, color = Color.White, maxLines = 1) } }

private val nextOne: Scene = { p ->
    Film(dim = 0.3f)
    Column(Modifier.align(Alignment.BottomEnd).padding(12.dp).width(84.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(tiny)) { Film() }
        Gap(h = 4.dp)
        Box(Modifier.fillMaxWidth().height(12.dp).clip(CircleShape).background(G.onArt.copy(alpha = 0.32f))) { if (on(p)) Box(Modifier.fillMaxHeight().fillMaxWidth(0.6f).background(Color.White)) }
    }
    if (p.says.any(Char::isDigit)) Words(p.says, Alignment.TopStart)
}

private fun skips(what: String): Scene = { p -> Film(dim = 0.12f); if (p.value == "auto" || p.value == "always" || p.says in setOf("On", "Always")) Pill("$what skipped", light = false) else Pill("Skip ${what.lowercase()}") }

/** A jump along the film's line, [back] or on. */
private fun jumps(back: Boolean): Scene = { p ->
    Film(dim = 0.3f)
    Words((if (back) "−" else "+") + p.says)
    Box(Modifier.align(Alignment.BottomCenter).padding(12.dp).fillMaxWidth().height(4.dp).clip(CircleShape).background(G.onArt.copy(alpha = 0.32f))) { Box(Modifier.fillMaxHeight().fillMaxWidth(if (back) 0.38f else 0.66f).background(Color.White)) }
}

/** What stands in the middle of the film, dimmed under it. */
private fun says(text: (Pictured) -> String, off: Boolean = true): Scene = { p -> Film(dim = if (on(p) || !off) 0.5f else 0f); if (on(p) || !off) Words(text(p)) }

/** The picture as sharp as the setting lets it be: blocks for a small one. */
private val sharp: Scene = { p ->
    Film()
    val rows = when { Regex("480|360|Small").containsMatchIn(p.says) -> 9; Regex("720").containsMatchIn(p.says) -> 18; else -> 0 }
    if (rows > 0) Canvas(Modifier.fillMaxSize()) { val s = size.height / rows; var y = 0f; var k = 0; while (y < size.height) { var x = 0f; while (x < size.width) { if ((k * 7 + (x / s).toInt() * 5) % 3 == 0) drawRect(G.artShade.copy(alpha = 0.22f), Offset(x, y), Size(s, s)); x += s }; y += s; k++ } }
    Words(p.says, Alignment.BottomStart)
}

/** Lines of a page: its name, its facts and its story, some of them held back. */
@Composable
private fun BoxScope.Story(facts: Boolean = false, more: Boolean = false, hidden: Boolean = false) = Column(Modifier.align(Alignment.CenterStart).padding(start = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Line(96.dp, G.onArt, 12.dp)
    if (facts) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { repeat(3) { Line(24.dp, G.onArtDim) } }
    if (more) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { repeat(5) { Line(16.dp, G.accent) } }
    val c = if (hidden) G.onArt.copy(alpha = 0.16f) else G.onArt.copy(alpha = 0.72f)
    listOf(132.dp, 120.dp, 72.dp).forEach { Line(it, c, if (hidden) 8.dp else 4.dp) }
}

private val posters: Scene = { p -> Cards(under = { if (on(p)) { Gap(h = 4.dp); Line(28.dp, G.inkDim) } }) }

private val SCENES: Map<String, Scene> = buildMap {
    // While a film plays.
    put(SettingKeys.QUALITY, sharp); put(SettingKeys.MAX_BITRATE, sharp); put("version", sharp)
    put(ServerFeatures.SKIP_MODE, skips("Intro")); put("intro", skips("Intro")); put(ServerFeatures.SKIP_RECAP, skips("Recap")); put("recap", skips("Recap"))
    put(SettingKeys.SKIP_BACK, jumps(back = true)); put("rewind", jumps(back = true)); put(SettingKeys.SKIP_FORWARD, jumps(back = false))
    put(SettingKeys.AUTO_NEXT, nextOne); put(SettingKeys.NEXT_PROMPT, nextOne); put("next", nextOne)
    put("credits") { p ->
        if (on(p)) { Film(dim = 0.72f); Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) { listOf(72, 96, 60, 84).forEach { Line(it.dp, G.onArt) } } }
        else { Box(Modifier.fillMaxSize().background(G.artShade)); Box(Modifier.align(Alignment.CenterStart).padding(start = 16.dp).width(96.dp).aspectRatio(16f / 9f).clip(tiny)) { Film() } }
    }
    put("stinger", says({ "Stay seated" })); put("intermission", says({ "Intermission" })); put("filmend", says({ "The end" }))
    put("still", says({ "Still watching?" })); put("still-count", says({ "Still watching?" })); put("still-bed", says({ "Still watching?" }))
    put("house", says({ if (it.says.isBlank()) "Tonight" else "${it.says} presents" }))
    listOf("peek", "foreign-subs", SettingKeys.SUB_MODE, SettingKeys.SUB_LANG, SettingKeys.FORCED, "Subtitle style").forEach { put(it, subtitles) }
    // Cards and pages.
    put("titles", posters); put("shelf") { p -> Cards(tall = on(p), count = if (on(p)) 4 else 3) }
    put("cardscore") { p -> Cards(over = { if (on(p)) Box(Modifier.align(Alignment.BottomStart).padding(4.dp).background(G.artShade.copy(alpha = 0.82f), tiny).padding(horizontal = 4.dp)) { T("${9 - it}", Type.caption, color = G.onArt) } }) }
    put("hide") { p -> Cards(count = if (on(p)) 3 else 4, over = { if (it == 3) { Box(Modifier.fillMaxSize().background(G.artShade.copy(alpha = 0.5f))); Icon(Icons.check, 16.dp, G.onArt, Modifier.align(Alignment.Center)) } }) }
    put("facts") { p -> Film(dim = 0.42f); Story(facts = true, more = p.says == "Everything") }
    put("scores") { p -> Film(dim = 0.42f); Story(facts = on(p)) }
    put("plots") { p -> Film(dim = 0.42f); Story(hidden = on(p)) }
    put("spoil") { p -> Cards(tall = false, count = 3, over = { if (it == 2 && on(p)) { Box(Modifier.fillMaxSize().background(G.surfaceHi)); Icon(Icons.eyeOff, 16.dp, G.muted, Modifier.align(Alignment.Center)) } }, under = { Gap(h = 4.dp); Line(36.dp, G.inkDim.copy(alpha = if (it == 2 && on(p)) 0.24f else 1f)) }) }
    put("colour") { p -> Box(Modifier.fillMaxSize().background(if (on(p)) lerp(G.ground, G.accent, 0.36f) else G.ground)); Cards(tall = false, count = 3) }
    put("Look") { Film(); Row(Modifier.align(Alignment.BottomStart).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(G.accent, G.accentTo(), G.focus).forEach { Box(Modifier.size(16.dp).background(it, CircleShape)) } } }
    put("Simple mode") { _ -> Cards(tall = false, count = 3, over = { if (it == 0) Icon(Icons.play, 16.dp, G.onArt, Modifier.align(Alignment.Center)) }) }
    put("askwho") { p -> if (p.value == app.aurora.tv.Door.NEVER) Film() else Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Line(64.dp, G.ink)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { repeat(3) { Box(Modifier.size(32.dp).then(if (it == 0) Modifier.border(2.dp, G.focus, CircleShape).padding(4.dp) else Modifier).background(lerp(G.surfaceHi, G.accent, 0.72f - 0.28f * it), CircleShape)) } }
    } }
    put("Kids mode") { _ -> Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(12.dp)) { listOf(Color(0xFFFFC83D), Color(0xFF4FC3F7), Color(0xFFFF8A80)).forEach { Box(Modifier.size(48.dp).background(G.tint(it), CircleShape)) } } }
    put("Home rows") { Many() }
    // A card, and the page it has grown into: outlines on the way there, or a page that is simply there.
    put("lift") { p -> Box(Modifier.align(Alignment.Center).size(152.dp, 88.dp).clip(tiny)) { Film() }
        if (on(p)) listOf(112.dp, 72.dp, 40.dp).forEach { w -> Box(Modifier.align(Alignment.Center).size(w, w * 9 / 16).border(1.dp, G.onArt.copy(alpha = 0.64f), tiny)) } }
    put("logos") { p -> Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(12.dp)) { listOf("N", "S", "K").forEachIndexed { i, c ->
        Box(Modifier.size(40.dp).background(if (on(p)) lerp(G.surfaceHi, G.accent, 0.3f + 0.2f * i) else G.surfaceHi, CircleShape), contentAlignment = Alignment.Center) { if (on(p)) T(c, Type.title, color = G.ink) else Line(20.dp, G.muted) } } } }
    put("season") { p -> Film(dim = 0.24f); if (on(p)) Canvas(Modifier.fillMaxSize()) { repeat(26) { i -> drawCircle(G.onArt.copy(alpha = 0.4f + 0.12f * (i % 5)), (1.2f + i % 3) * density, Offset(size.width * ((i * 37) % 100) / 100f, size.height * ((i * 61) % 97) / 97f)) } } }
    put("ok") { p -> Film(dim = 0.42f); if (p.value == "play") Icon(Icons.play, 32.dp, G.onArt, Modifier.align(Alignment.Center)) else Story(facts = true) }
    put("advice") { p -> Film(dim = 0.42f); Story(facts = true); if (on(p)) Pill("13+", Alignment.TopEnd, light = false) }
    put("tonight") { p -> Column(Modifier.align(Alignment.Center).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (on(p)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { repeat(3) { Box(Modifier.weight(1f).height(20.dp).background(G.accent.copy(alpha = 0.72f), tiny)) } }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { repeat(3) { Box(Modifier.weight(1f).height(40.dp).background(G.surfaceHi, tiny)) } }
    } }
    put(SettingKeys.TITLE_ART) { p -> Film(dim = 0.3f); T("Ninefold", if (on(p)) Type.display else Type.title, Modifier.align(Alignment.BottomStart).padding(12.dp), color = G.onArt, size = if (on(p)) 28.sp else 20.sp, maxLines = 1) }
    // What everybody has to read and follow: these two are the thing itself, in the letters and colours chosen.
    put("text") { _ -> Column(Modifier.align(Alignment.CenterStart).padding(start = 16.dp)) { T("Aa", Type.headline, maxLines = 1); T("Ninefold", Type.label, maxLines = 1) } }
    // Loud words beside quiet ones, and the ring: what stronger contrast lifts.
    put("contrast") { _ -> Column(Modifier.align(Alignment.CenterStart).padding(start = 16.dp)) { T("Ninefold", Type.label, maxLines = 1); T("2h 5m  2018", Type.caption, color = G.muted, maxLines = 1) }
        Box(Modifier.align(Alignment.CenterEnd).padding(end = 16.dp).size(48.dp, 32.dp).border(G.focusRing, G.focus, tiny).padding(4.dp).background(G.surfaceHi, tiny)) }
    put("motion") { p -> Cards(tall = false, count = 3, over = { if (it == 1) Box(Modifier.fillMaxSize().background(G.focus.copy(alpha = 0.92f))) })
        if (!on(p)) Row(Modifier.align(Alignment.BottomCenter).offset(y = (-12).dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) { repeat(3) { Line(24.dp, G.ink.copy(alpha = 0.2f + 0.3f * it)) } } }
    put("saver") { p -> if (on(p)) { Film(dim = 0.24f); T("21:40", Type.headline, Modifier.align(Alignment.BottomStart).padding(12.dp), color = G.onArt) } else Cards(tall = false, count = 3) }
}
