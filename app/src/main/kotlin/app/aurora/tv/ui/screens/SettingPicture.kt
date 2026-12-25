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
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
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

/** A remote with the key of [name] lit, for the page that says what each key does. */
internal fun keyPicture(name: String): Pictured? = KEYS.firstOrNull { name.startsWith(it.first) }?.let { Pictured("remote-key", it.second, name) }
private val KEYS = listOf("Hold OK" to "ok", "OK" to "ok", "Menu" to "menu", "Play" to "play", "Fast forward" to "seek", "Back" to "back", "Left and Right" to "sides", "Up" to "up", "Down" to "down", "Sleep timer" to "down", "Any key" to "all")

/** What stands for a row of a page of words that has no picture of its own: a phone where the row is changed there, else the page's. */
internal fun pictureOr(page: String, key: String, says: String?): Pictured? = when {
    hasPicture(key) -> null
    says == "On your phone" -> Pictured("phone", "", "")
    page == "account" || page == "profiles" || page == "sessions" -> Pictured("askwho", "on", "On")
    page == "app" || page == "speed" -> Pictured("lift", "on", "On")
    else -> null
}

/** Beside the words of an empty page: a picture on the wall of a dark room, and nobody in the seats yet. */
@Composable
internal fun EmptyRoom(modifier: Modifier = Modifier) = Box(modifier.aspectRatio(4f / 3f).clearAndSetSemantics {}.graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen; clip = true }) {
    val light = G.accent; val seat = lerp(G.ground, G.ink, 0.14f); val back = lerp(G.ground, G.ink, 0.08f)
    Canvas(Modifier.fillMaxSize()) {
        // The light of the screen on the floor.
        val at = Offset(size.width / 2, size.height * 0.42f)
        drawCircle(Brush.radialGradient(0f to light.copy(alpha = 0.20f), 1f to Color.Transparent, center = at, radius = size.width * 0.42f), size.width * 0.42f, at)
    }
    Box(Modifier.align(Alignment.TopCenter).padding(top = 16.dp).fillMaxWidth(0.72f).aspectRatio(16f / 9f).clip(tiny)) { Film(dim = 0.12f) }
    Canvas(Modifier.fillMaxSize()) {
        fun row(y: Float, w: Float, n: Int, c: Color) { val step = size.width / n; for (i in -1..n) { val x = i * step + if (n % 2 == 0) step / 2 else 0f
            drawRoundRect(c, Offset(x + (step - w) / 2, y), Size(w, size.height * 0.3f), androidx.compose.ui.geometry.CornerRadius(w * 0.22f)) } }
        row(size.height * 0.78f, size.width / 9f, 7, back); row(size.height * 0.87f, size.width / 7.4f, 6, seat)
        // The rows run out softly to the sides and the floor.
        drawRect(Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black, startY = size.height * 0.84f, endY = size.height), blendMode = androidx.compose.ui.graphics.BlendMode.DstOut)
        drawRect(Brush.horizontalGradient(0f to Color.Black, 0.2f to Color.Transparent, 0.8f to Color.Transparent, 1f to Color.Black), blendMode = androidx.compose.ui.graphics.BlendMode.DstOut)
    }
}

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

/** A child's own Home at dusk: the moon over the hills, and a row of bright cards, the first of them lit. Painted in the colours of Bedtime, whatever the grown-ups wear. */
@Composable
private fun Nursery() = Canvas(Modifier.fillMaxSize()) {
    val p = app.aurora.tv.ui.theme.Look.of(app.aurora.silo.look.Looks.night); val w = size.width; val h = size.height
    fun c(x: Color) = G.tint(x)
    val sky = c(p.ground); val high = c(lerp(p.ground, p.accentTo, 0.34f)); val moon = c(lerp(p.focus, Color.White, 0.45f))
    drawRect(Brush.verticalGradient(listOf(high, sky, c(lerp(p.ground, Color.Black, 0.2f)))))
    val at = Offset(w * 0.80f, h * 0.22f); val r = h * 0.13f
    drawCircle(Brush.radialGradient(listOf(moon.copy(alpha = 0.42f), Color.Transparent), at, r * 2.6f), r * 2.6f, at)
    drawCircle(moon, r, at); for ((dx, dy, q) in listOf(Triple(-0.4f, -0.2f, 0.2f), Triple(0.3f, 0.3f, 0.26f), Triple(0.2f, -0.5f, 0.13f))) drawCircle(c(p.focus).copy(alpha = 0.4f), r * q, at + Offset(dx * r, dy * r))
    for ((x, y, q) in listOf(Triple(0.10f, 0.12f, 1f), Triple(0.24f, 0.24f, 0.7f), Triple(0.38f, 0.10f, 1.2f), Triple(0.52f, 0.22f, 0.8f), Triple(0.62f, 0.09f, 1f), Triple(0.94f, 0.44f, 0.8f))) drawCircle(Color.White.copy(alpha = 0.8f), q * density, Offset(x * w, y * h))
    fun hills(y: Float, k: Color) = drawPath(Path().apply { moveTo(0f, h); lineTo(0f, y * h); cubicTo(w * 0.22f, (y - 0.12f) * h, w * 0.36f, (y + 0.10f) * h, w * 0.56f, y * h); cubicTo(w * 0.74f, (y - 0.10f) * h, w * 0.88f, (y + 0.02f) * h, w, (y - 0.04f) * h); lineTo(w, h); close() }, k)
    hills(0.62f, c(lerp(p.ground, Color.White, 0.10f))); hills(0.80f, c(lerp(p.ground, Color.Black, 0.12f)))
    // The cards: a boat, a kite's hill and a sun, each a picture of its own.
    val cw = w * 0.21f; val ch = h * 0.50f; val round = androidx.compose.ui.geometry.CornerRadius(cw * 0.18f); val top = h * 0.40f
    val kinds = listOf(p.marks.getOrElse(0) { p.focus }, p.marks.getOrElse(1) { p.accent }, p.marks.getOrElse(2) { p.accentTo }, p.accent)
    for (i in 0..3) {
        val x = w * 0.06f + i * (cw + w * 0.035f); val k = c(kinds[i]); val box = androidx.compose.ui.geometry.RoundRect(androidx.compose.ui.geometry.Rect(Offset(x, top), Size(cw, ch)), round)
        val card = Path().apply { addRoundRect(box) }
        drawPath(card, Brush.verticalGradient(listOf(lerp(k, Color.White, 0.22f), k), top, top + ch))
        clipPath(card) {
            drawCircle(Color.White.copy(alpha = 0.72f), cw * 0.15f, Offset(x + cw * (if (i % 2 == 0) 0.68f else 0.32f), top + ch * 0.28f))
            drawPath(Path().apply { moveTo(x, top + ch); lineTo(x, top + ch * 0.66f); cubicTo(x + cw * 0.3f, top + ch * (0.46f + 0.1f * (i % 2)), x + cw * 0.6f, top + ch * 0.84f, x + cw, top + ch * (0.62f - 0.1f * (i % 2))); lineTo(x + cw, top + ch); close() }, lerp(k, Color.Black, 0.34f))
        }
        if (i == 0) drawPath(card, c(p.focus), style = androidx.compose.ui.graphics.drawscope.Stroke(2.5f * density))
    }
}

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

/** The upper half of the remote: the ring, OK in its middle, and two rows of keys under it. The key [lit] glows. */
@Composable
private fun BoxScope.RemoteDrawn(lit: String) {
    val body = lerp(G.surfaceHi, Color.Black, if (app.aurora.tv.ui.theme.Look.now.spec.light) 0.72f else 0.3f); val key = lerp(body, Color.White, 0.16f); val on = G.accent; val mark = lerp(body, Color.White, 0.7f)
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Brush.radialGradient(listOf(on.copy(alpha = 0.22f), Color.Transparent), Offset(size.width / 2, size.height * 0.42f), size.width * 0.5f))
        val w = size.height * 0.62f; val left = (size.width - w) / 2; val cx = size.width / 2; val cy = size.height * 0.42f; val r = w * 0.36f
        drawRoundRect(body, Offset(left, size.height * 0.06f), Size(w, size.height * 1.2f), androidx.compose.ui.geometry.CornerRadius(w * 0.24f))
        drawCircle(if (lit == "all") on else key, r, Offset(cx, cy))
        fun side(from: Float) = drawArc(on, from, 90f, true, Offset(cx - r, cy - r), Size(2 * r, 2 * r))
        if (lit == "sides") { side(-45f); side(135f) }; if (lit == "up") side(225f); if (lit == "down") side(45f)
        drawCircle(body, r * 0.56f, Offset(cx, cy)); drawCircle(if (lit == "ok" || lit == "all") on else key, r * 0.46f, Offset(cx, cy))
        val names = listOf(listOf("back", "home", "menu"), listOf("seek", "play", "seek"))
        names.forEachIndexed { row, l -> l.forEachIndexed { i, n ->
            val at = Offset(cx + (i - 1) * w * 0.29f, cy + r + w * (0.18f + 0.26f * row)); val c = if (n == lit || lit == "all") on else key
            drawCircle(c, w * 0.1f, at)
            val m = if (n == lit || lit == "all") body else mark; val q = w * 0.045f
            when { n == "play" || n == "seek" -> { val d = if (n == "seek" && i == 0) -1f else 1f; drawPath(Path().apply { moveTo(at.x - q * d * 0.7f, at.y - q); lineTo(at.x + q * d, at.y); lineTo(at.x - q * d * 0.7f, at.y + q); close() }, m) }
                n == "menu" -> for (k in -1..1) drawLine(m, Offset(at.x - q, at.y + k * q * 0.7f), Offset(at.x + q, at.y + k * q * 0.7f), 1.dp.toPx())
                n == "back" -> { drawLine(m, Offset(at.x + q * 0.5f, at.y - q), Offset(at.x - q * 0.6f, at.y), 1.5f.dp.toPx()); drawLine(m, Offset(at.x - q * 0.6f, at.y), Offset(at.x + q * 0.5f, at.y + q), 1.5f.dp.toPx()) }
                else -> drawCircle(m, q * 0.7f, at) }
        } }
    }
}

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
    put("Kids mode") { _ -> Nursery() }
    put("Home rows") { Many() }
    put("rows-order") { p -> Column(Modifier.align(Alignment.Center).padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { repeat(4) { i ->
        val up = i == 1 && p.value == "held"
        Row(Modifier.offset(x = if (up) 12.dp else 0.dp).fillMaxWidth().height(16.dp).background(if (i == 1) G.focus else G.surfaceHi, tiny).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) { Line(if (i % 2 == 0) 56.dp else 72.dp, if (i == 1) G.onFocus else G.muted) }
    } } }
    put("phone") { _ -> Film(dim = 0.42f); Column(Modifier.align(Alignment.Center).size(48.dp, 84.dp).background(G.artShade, tiny).border(2.dp, G.onArt.copy(alpha = 0.84f), tiny).padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.lock, 16.dp, G.onArt); Line(24.dp, G.onArt.copy(alpha = 0.5f)); Line(24.dp, G.accent) } }
    put("remote-key") { p -> RemoteDrawn(p.value) }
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
    put("text") { _ -> Film(dim = 0.30f); Column(Modifier.align(Alignment.BottomStart).padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) { T("Ninefold", Type.title, color = G.onArt, maxLines = 1, shadow = true); T("2018  2h 5m", Type.meta, color = G.onArtDim, maxLines = 1); T("Nine strangers wake", Type.caption, color = G.onArt, maxLines = 1) } }
    // Loud words beside quiet ones, and a ring: what stronger contrast lifts, on a film.
    put("contrast") { p -> Film(dim = if (on(p)) 0.62f else 0.20f); Row(Modifier.align(Alignment.BottomStart).padding(12.dp).fillMaxWidth().background(if (on(p)) G.artShade else G.artShade.copy(alpha = 0.40f), tiny).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { T("Ninefold", Type.label, color = G.onArt, maxLines = 1); T("2h 5m  2018", Type.caption, color = if (on(p)) G.onArt else G.onArt.copy(alpha = 0.62f), maxLines = 1) }
        Box(Modifier.size(28.dp, 16.dp).border(if (on(p)) 2.dp else 1.dp, G.onArt.copy(alpha = if (on(p)) 1f else 0.5f), CircleShape)) } }
    put("motion") { p -> Cards(tall = false, count = 3, over = { if (it == 1) Box(Modifier.fillMaxSize().background(G.focus.copy(alpha = 0.92f))) })
        if (!on(p)) Row(Modifier.align(Alignment.BottomCenter).offset(y = (-12).dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) { repeat(3) { Line(24.dp, G.ink.copy(alpha = 0.2f + 0.3f * it)) } } }
    put("saver") { p -> if (on(p)) { Film(dim = 0.24f); T("21:40", Type.headline, Modifier.align(Alignment.BottomStart).padding(12.dp), color = G.onArt) } else Cards(tall = false, count = 3) }
}
