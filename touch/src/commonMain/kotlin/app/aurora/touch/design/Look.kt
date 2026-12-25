package app.aurora.touch.design

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.aurora.touch.res.Res
import app.aurora.touch.res.demo_bebas_neue
import app.aurora.touch.res.demo_syne
import app.aurora.touch.res.demo_fraunces
import app.aurora.touch.res.demo_space_grotesk
import app.aurora.touch.res.demo_oswald
import app.aurora.touch.res.demo_dm_serif_display
import app.aurora.touch.res.demo_archivo_black
import app.aurora.touch.res.demo_abril_fatface
import app.aurora.touch.res.demo_cinzel
import app.aurora.touch.res.fredoka_medium
import app.aurora.touch.res.fredoka_semibold
import app.aurora.touch.res.inter_bold
import app.aurora.touch.res.inter_extrabold
import app.aurora.touch.res.inter_medium
import app.aurora.touch.res.inter_regular
import app.aurora.touch.res.inter_semibold
import org.jetbrains.compose.resources.Font
import kotlin.math.abs
import kotlin.math.floor

/*
 * The Fire TV app's design system, sized for a hand: the same night-sky ground, aurora green,
 * Inter and the marquee face, with type and cards scaled for a screen at reading distance.
 */

/**
 * The look of the whole app, as on the TV. Aurora: the curtain of northern light and the green
 * accent. Classic: the plain dark ground and the red accent of the TV app before 0.35.
 */
object Look {
    var classic by mutableStateOf(false)
    /** Kids mode's own look over either: a blue night sky, a sunny accent, round cards. */
    var kids by mutableStateOf(false)
}

object G {
    val ground: Color get() = if (Look.kids) Color(0xFF131E5B) else if (Look.classic) Color(0xFF0F0F10) else Color(0xFF0B0C10)
    val surface: Color get() = if (Look.kids) Color(0xFF232C7C) else Color(0xFF1C1C1E)
    val surfaceHi: Color get() = if (Look.kids) Color(0xFF323C96) else Color(0xFF2A2A2D)
    /** The floating bar and other glass over a page. */
    val glass: Color get() = if (Look.kids) Color(0xF02A3388) else Color(0xF0171C24)
    val glassLine = Color(0x24F5F5F2)
    val scrim = Color(0xD90F0F10)
    val ink = Color(0xFFF5F5F2)
    val inkDim = Color(0xFFCACAC5)
    val muted = Color(0xFFA2A2A7)
    val line = Color(0x33F5F5F2)
    val accent: Color get() = if (Look.kids) sun else if (Look.classic) Color(0xFFE8473B) else aurora
    val onAccent: Color get() = if (Look.kids) Color(0xFF2A1B7A) else if (Look.classic) Color.White else Color(0xFF04241A)
    val sun = Color(0xFFFFD23F)
    val aurora = Color(0xFF52E8B4)
    val auroraIce = Color(0xFF45C8F2)
    val auroraFar = Color(0xFF9B7BFF)
    val accentLine: Brush get() = if (Look.classic || Look.kids) SolidColor(accent) else Brush.horizontalGradient(listOf(aurora, auroraIce))
    val alert = Color(0xFFFF6B5E)
    val good = Color(0xFF46C96E)
    val fair = Color(0xFFF0B43C)
    val poor = Color(0xFFE5574B)

    // Layout for touch: a 16 dp gutter, cards a thumb can hit, room for the bottom bar.
    val gutter = 20.dp
    val cardGap = 12.dp
    val cardRadius: androidx.compose.ui.unit.Dp get() = if (Look.kids) 18.dp else 12.dp
}

/** The faces, loaded once at the root. */
class Faces(val inter: FontFamily, val rounded: FontFamily, val marquee: FontFamily, val demo: List<FontFamily> = emptyList())

val LocalFaces = staticCompositionLocalOf<Faces?> { null }

/**
 * The type scale for touch. Reading sizes: 12, 13, 15, 17, 20, 24, 30. The marquee face for page
 * headings and the Lounge's big words. Nothing a person reads is under 12.
 */
class TypeSet(f: Faces) {
    private val base = TextStyle(fontFamily = f.inter, color = G.ink, letterSpacing = 0.sp)
    val display = base.copy(fontSize = 30.sp, lineHeight = 34.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.4).sp)
    val headline = base.copy(fontSize = 24.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp)
    val lead = base.copy(fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.SemiBold)
    val title = base.copy(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)
    val body = base.copy(fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Normal, color = G.inkDim)
    val meta = base.copy(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, color = G.inkDim)
    val fact = base.copy(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, color = G.inkDim)
    val label = base.copy(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold)
    val caption = base.copy(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, color = G.muted)
    val marquee = TextStyle(fontFamily = f.marquee, color = G.ink, fontSize = 40.sp, lineHeight = 1.04.em, letterSpacing = 1.sp)
    /** Page headings in the condensed display face, as on the TV. */
    val page = TextStyle(fontFamily = f.marquee, color = G.ink, fontSize = 30.sp, lineHeight = 32.sp, letterSpacing = 0.8.sp)
    val kids = base.copy(fontFamily = f.rounded, fontWeight = FontWeight.SemiBold)
    val overArt = Shadow(Color(0x99000000), blurRadius = 8f)
}

val LocalType = staticCompositionLocalOf<TypeSet?> { null }

/** The type scale in use. */
val Type: TypeSet @Composable get() = LocalType.current ?: error("Type is set by DesignRoot")

/** Loads the faces and hands the type scale down. */
@Composable
fun DesignRoot(content: @Composable () -> Unit) {
    val inter = FontFamily(
        Font(Res.font.inter_regular, FontWeight.Normal),
        Font(Res.font.inter_medium, FontWeight.Medium),
        Font(Res.font.inter_semibold, FontWeight.SemiBold),
        Font(Res.font.inter_bold, FontWeight.Bold),
        Font(Res.font.inter_extrabold, FontWeight.ExtraBold),
    )
    val rounded = FontFamily(Font(Res.font.fredoka_medium, FontWeight.Medium), Font(Res.font.fredoka_semibold, FontWeight.SemiBold))
    val marquee = FontFamily(Font(Res.font.demo_bebas_neue, FontWeight.Normal))
    // The demo library's title faces, in the TV's order.
    val demo = listOf(
        Res.font.demo_bebas_neue, Res.font.demo_cinzel, Res.font.demo_abril_fatface, Res.font.demo_archivo_black,
        Res.font.demo_dm_serif_display, Res.font.demo_oswald, Res.font.demo_space_grotesk, Res.font.demo_fraunces, Res.font.demo_syne,
    ).map { FontFamily(Font(it)) }
    val faces = remember(inter, rounded, marquee, demo) { Faces(inter, rounded, marquee, demo) }
    val type = remember(faces) { TypeSet(faces) }
    CompositionLocalProvider(LocalFaces provides faces, LocalType provides type, content = content)
}

/** Text in the design system's style, with ellipsis on overflow. */
@Composable
fun T(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    align: TextAlign? = null,
    size: TextUnit = TextUnit.Unspecified,
    weight: FontWeight? = null,
    shadow: Boolean = false,
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = style.merge(
            TextStyle(
                color = color,
                textAlign = align ?: TextAlign.Unspecified,
                fontSize = size,
                fontWeight = weight,
                shadow = if (shadow) Shadow(Color(0x99000000), blurRadius = 8f) else null,
            ),
        ),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * The colour of the artwork in view, lifted to a light the sky and marks can wear, as on the TV.
 * Off, both stay the app's own.
 */
object Aura {
    var on by mutableStateOf(true)
    var color by mutableStateOf(G.aurora)
        private set
    var lit by mutableStateOf(false)
        private set

    fun take(mood: Color) {
        val (h, s, _) = mood.hsv()
        color = hsvColor(h, s.coerceIn(0.4f, 0.8f), 0.96f); lit = true
    }

    fun rest() { lit = false }

    val accent: Color get() = if (on && lit) color else G.accent
}

/** Hue in degrees, saturation and value, each 0 to 1 but the hue. */
fun Color.hsv(): Triple<Float, Float, Float> {
    val r = red; val g = green; val b = blue
    val max = maxOf(r, g, b); val min = minOf(r, g, b); val d = max - min
    val h = when {
        d == 0f -> 0f
        max == r -> 60f * (((g - b) / d).mod(6f))
        max == g -> 60f * (((b - r) / d) + 2f)
        else -> 60f * (((r - g) / d) + 4f)
    }
    val s = if (max == 0f) 0f else d / max
    return Triple(if (h < 0) h + 360f else h, s, max)
}

fun hsvColor(h: Float, s: Float, v: Float): Color {
    val c = v * s
    val hh = (h.mod(360f)) / 60f
    val x = c * (1 - abs(hh.mod(2f) - 1))
    val (r, g, b) = when (floor(hh).toInt()) {
        0 -> Triple(c, x, 0f); 1 -> Triple(x, c, 0f); 2 -> Triple(0f, c, x)
        3 -> Triple(0f, x, c); 4 -> Triple(x, 0f, c); else -> Triple(c, 0f, x)
    }
    val m = v - c
    return Color(r + m, g + m, b + m)
}
