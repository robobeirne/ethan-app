package app.aurora.silo.look

import app.aurora.silo.discover.Networks
import app.aurora.silo.discover.Provider

/**
 * The look a provider's page lends the app: its colour in the ground and on every line, and corners as round or as
 * square as people know them there. The letters, the marks and the way about stay the app's own: this is a room in
 * the provider's colours, not a copy of its app.
 */
fun Looks.provider(p: Provider): LookSpec {
    val room = rooms[p.name] ?: Room()
    val ground = room.ground ?: mix(0xFF07070A, p.tint, 0.14f)
    val accent = lift(room.accent ?: p.tint, ground)
    return LookSpec(
        "provider-" + Networks.fold(p.name), p.name, "",
        ground = ground, surface = mix(ground, WHITE, 0.09f), surfaceHi = mix(ground, WHITE, 0.17f), panel = mix(ground, WHITE, 0.05f) and 0x00FFFFFF or 0xFA000000,
        ink = WHITE, inkDim = mix(ground, WHITE, 0.80f), muted = mix(ground, WHITE, 0.64f),
        accent = accent, onAccent = if (contrast(accent, WHITE) >= 4.5) WHITE else 0xFF0A0A0C, line = accent,
        corner = room.corner, control = room.control, scene = Scene.Plain, haloOwn = true, halo = accent,
    )
}

/** What a provider's room has of its own. No ground: the app mixes one from the provider's colour. */
private class Room(val ground: Long? = null, val accent: Long? = null, val corner: Int = 10, val control: Int? = null)

private val rooms = mapOf(
    "Netflix" to Room(0xFF0C0A0A, 0xFFE50914, corner = 4, control = 4),
    "Disney+" to Room(0xFF0B1230, 0xFF3F7BFF, corner = 10, control = 6),
    "Prime Video" to Room(0xFF07131F, 0xFF2EA3F2, corner = 6, control = 6),
    "Apple TV" to Room(0xFF000000, 0xFFF2F2F2, corner = 14),
    "HBO" to Room(0xFF07050F, 0xFF9B7BFF, corner = 8, control = 8),
    "Hulu" to Room(0xFF08110D, 0xFF1CE783, corner = 4, control = 4),
    "Paramount+" to Room(0xFF050D26, 0xFF3D8BFF, corner = 8, control = 8),
    "Crunchyroll" to Room(0xFF0B0908, 0xFFF47521, corner = 2, control = 2),
    "BBC" to Room(0xFF0A0A0C, 0xFFFF4C98, corner = 2, control = 2),
    "Channel 4" to Room(0xFF0A0F08, 0xFFAAFF89, corner = 6, control = 6),
)

private const val WHITE = 0xFFFFFFFF

/** [c] made lighter until it stands clear of [ground] as a line and as a word. */
private fun lift(c: Long, ground: Long): Long = (0..20).map { mix(c, WHITE, it / 20f) }.first { contrast(it, ground) >= 4.5 }

/** [share] of [b] in [a], opaque. */
internal fun mix(a: Long, b: Long, share: Float): Long {
    fun part(shift: Int): Long { val x = (a shr shift) and 0xFF; val y = (b shr shift) and 0xFF; return (x + (y - x) * share).toLong().coerceIn(0, 255) shl shift }
    return 0xFF000000L or part(16) or part(8) or part(0)
}
