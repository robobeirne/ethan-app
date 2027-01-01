package app.aurora.silo.lights

import app.aurora.silo.SiloJson
import app.aurora.silo.SiloRequest
import app.aurora.silo.SiloTransport
import app.aurora.silo.isPrivateHost
import app.aurora.silo.urlEncode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

/**
 * How this device reaches the lamps of the room, as the viewer set it up. Nothing is on until they turn it on.
 * [haHook] and [hueUser] open the viewer's own house: they stay on the device and never reach a log or a message.
 */
@Serializable
data class LightsSetup(
    val ha: Boolean = false,
    val haAddress: String = "",
    val haHook: String = "",
    /** The name of the film goes along to Home Assistant. Off until asked for. */
    val sendTitle: Boolean = false,
    val hue: Boolean = false,
    val hueBridge: String = "",
    val hueUser: String = "",
    /** The room's number on the bridge. "0" is every lamp it knows. */
    val hueGroup: String = LightRules.ALL,
    val hueGroupName: String = LightRules.ALL_NAME,
    /** What the lamps do while the film plays: "off", or "low" for a glow. */
    val filmLevel: String = "off",
    /** Only between [from] and [to], so a film at noon leaves the lamps alone. */
    val hours: Boolean = false,
    val from: String = "18:00",
    val to: String = "06:00",
) {
    val haReady: Boolean get() = ha && LightRules.hookUrl(haAddress, haHook) != null
    val hueReady: Boolean get() = hue && hueUser.isNotBlank() && LightRules.bridgeUrl(hueBridge) != null
    val any: Boolean get() = haReady || hueReady

    fun encode(): String = SiloJson.encodeToString(serializer(), this)

    companion object {
        fun decode(text: String?): LightsSetup = if (text.isNullOrBlank()) LightsSetup() else runCatching { SiloJson.decodeFromString(serializer(), text) }.getOrDefault(LightsSetup())
    }
}

/** What happens to a film, as the lamps hear of it. [word] goes to Home Assistant. */
enum class LightEvent(val word: String) { Play("play"), Pause("pause"), Resume("resume"), Credits("credits"), Stop("stop") }

/** The lamps of a room before the film began. */
data class HueBefore(val anyOn: Boolean, val bri: Int?)

/** A room or zone of a Hue bridge. */
data class HueRoom(val id: String, val name: String)

/** What a bridge said when asked to let this app in. */
sealed interface HuePair {
    data class Paired(val user: String) : HuePair
    /** Nobody has pressed the round button on the bridge yet. */
    data object PressButton : HuePair
    data object NoAnswer : HuePair
    /** The address is not one inside the house. */
    data object NotHome : HuePair
}

object LightRules {
    const val ALL = "0"
    const val ALL_NAME = "All lights"
    /** No call to a lamp waits longer. The film never waits at all. */
    const val TIMEOUT_MS = 2_000L
    const val DISCOVERY = "https://discovery.meethue.com"
    /** Brightness on the bridge's own scale of 1 to 254. */
    const val LOW_BRI = 25
    const val HALF_BRI = 127

    const val HA_HELP = "In Home Assistant, make an automation with a Webhook trigger and copy its webhook ID here. " +
        "The app sends play, pause, resume, credits and stop as trigger.json.event, and your automation decides what the lamps do."
    const val HA_LEAVES = "Sends five words to your Home Assistant when a film plays, pauses or ends. Nothing else leaves this device."
    const val TITLE_LEAVES = "Adds the name of what you watch to each message, for automations which use it."
    const val HUE_HELP = "Lamps go down when a film starts, come up halfway on pause and return at the credits or when you stop. " +
        "The app talks to the bridge on your home network only."
    const val PRESS = "Press the round button on your Hue bridge, then choose Pair within 30 seconds."
    const val FIND_LEAVES = "Asks discovery.meethue.com, Philips Hue's own service, which bridges are in your home. It sees your internet address."

    /** The times a picker offers, every half hour. */
    val TIMES: List<String> = List(48) { i -> "${(i / 2).toString().padStart(2, '0')}:${if (i % 2 == 0) "00" else "30"}" }

    /** "18:30" as minutes of the day. Null for anything else. */
    fun minutes(time: String): Int? {
        val p = time.trim().split(':')
        val h = p.getOrNull(0)?.toIntOrNull() ?: return null
        val m = p.getOrNull(1)?.toIntOrNull() ?: return null
        return if (p.size == 2 && h in 0..23 && m in 0..59) h * 60 + m else null
    }

    /** Whether the lamps answer at [now] minutes of the day. Hours which end before they begin run over midnight. Equal ends mean the whole day. */
    fun within(setup: LightsSetup, now: Int): Boolean {
        if (!setup.hours) return true
        val from = minutes(setup.from) ?: return true
        val to = minutes(setup.to) ?: return true
        return when {
            from == to -> true
            from < to -> now in from until to
            else -> now >= from || now < to
        }
    }

    /** [address] as typed, made whole: "homeassistant.local:8123" gets its http, and a slash at the end goes. Null when it is no address. */
    fun clean(address: String): String? {
        val t = address.trim().trimEnd('/')
        if (t.isEmpty() || t.any { it.isWhitespace() }) return null
        val whole = if ("://" in t) t else "http://$t"
        val scheme = whole.substringBefore("://").lowercase()
        if (scheme != "http" && scheme != "https") return null
        val host = hostOf(whole) ?: return null
        return if (host.isEmpty()) null else scheme + "://" + whole.substringAfter("://")
    }

    private fun hostOf(url: String): String? {
        val authority = url.substringAfter("://").substringBefore('/').substringBefore('?').substringAfterLast('@')
        val host = if (authority.startsWith("[")) authority.substringAfter('[').substringBefore(']') else authority.substringBefore(':')
        return host.lowercase().takeIf { it.isNotBlank() }
    }

    /**
     * Where an event goes: `<address>/api/webhook/<id>`. Plain http only to an address inside the house: the webhook's
     * id is all that guards it, and it must not cross the internet in the clear. Null when the two do not make an address.
     */
    fun hookUrl(address: String, id: String): String? {
        val base = clean(address) ?: return null
        val hook = id.trim().takeIf { it.isNotEmpty() && it.none { c -> c.isWhitespace() || c == '/' } } ?: return null
        val host = hostOf(base) ?: return null
        if (base.startsWith("http://") && !isPrivateHost(host)) return null
        return "$base/api/webhook/${urlEncode(hook)}"
    }

    /** Why [address] and [id] make no place to send to, in words for the settings page. Null when they do. */
    fun hookTrouble(address: String, id: String): String? = when {
        address.isBlank() -> "Enter your Home Assistant address first."
        clean(address) == null -> "This is not an address. It looks like http://homeassistant.local:8123"
        id.isBlank() -> "Enter the webhook ID of your automation."
        hookUrl(address, id) == null -> if (id.any { it.isWhitespace() || it == '/' }) "A webhook ID has no spaces or slashes." else "Outside your home network, use the https address."
        else -> null
    }

    /** What Home Assistant gets. The title goes only when the viewer asked for it. */
    fun body(event: LightEvent, title: String?, kind: String, sendTitle: Boolean): String = buildJsonObject {
        put("event", event.word)
        put("title", if (sendTitle) title.orEmpty() else "")
        put("kind", if (kind == "episode") "episode" else "film")
    }.toString()

    /**
     * The Hue bridge's own address on the home network: the old local API over plain http. Only an address inside
     * the house is taken, so the bridge's key never leaves it. Null for anything else.
     */
    fun bridgeUrl(bridge: String): String? {
        val t = bridge.trim().removePrefix("http://").removePrefix("https://").trimEnd('/')
        if (t.isEmpty() || t.any { it.isWhitespace() || it == '/' || it == '@' || it == '?' || it == '#' }) return null
        val host = if (t.startsWith("[")) t.substringAfter('[').substringBefore(']') else t.substringBefore(':')
        if (!isPrivateHost(host) || host == "localhost") return null
        return "http://$t"
    }

    /** The name this app goes by on the bridge: the app, then the device, in the lengths the bridge takes. */
    fun deviceType(app: String, device: String): String {
        fun plain(s: String, most: Int) = s.filter { it.isLetterOrDigit() || it == ' ' || it == '-' || it == '_' }.trim().take(most).trim().ifEmpty { "app" }
        return plain(app, 20).replace(' ', '_') + "#" + plain(device, 19)
    }

    /** What the room is told at [event]. [before] is how it stood before the film. Null: nothing to send. */
    fun hueAction(event: LightEvent, level: String, before: HueBefore?): String? = when (event) {
        // A room which was dark stays dark: a film does not turn lamps on.
        LightEvent.Play, LightEvent.Resume -> if (level == "low" && before?.anyOn != false) """{"on":true,"bri":$LOW_BRI,"transitiontime":20}""" else """{"on":false,"transitiontime":20}"""
        LightEvent.Pause -> """{"on":true,"bri":$HALF_BRI,"transitiontime":10}"""
        LightEvent.Credits, LightEvent.Stop -> when {
            before == null -> null
            !before.anyOn -> """{"on":false,"transitiontime":20}"""
            else -> """{"on":true,"bri":${(before.bri ?: 254).coerceIn(1, 254)},"transitiontime":20}"""
        }
    }

    /** The rooms and zones in a bridge's list of groups, by name, with every lamp first. */
    fun rooms(groups: JsonElement?): List<HueRoom> {
        val o = groups as? JsonObject ?: return emptyList()
        val rooms = o.entries.mapNotNull { (id, g) ->
            val group = g as? JsonObject ?: return@mapNotNull null
            val type = (group["type"] as? JsonPrimitive)?.contentOrNull.orEmpty()
            val name = (group["name"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            if (type == "Room" || type == "Zone" || type == "LightGroup") HueRoom(id, name) else null
        }.sortedBy { it.name.lowercase() }
        return listOf(HueRoom(ALL, ALL_NAME)) + rooms
    }

    /** How a group stands, from the bridge's answer about it. */
    fun before(group: JsonElement?): HueBefore? {
        val o = group as? JsonObject ?: return null
        val any = ((o["state"] as? JsonObject)?.get("any_on") as? JsonPrimitive)?.booleanOrNull
        val action = o["action"] as? JsonObject
        val on = any ?: (action?.get("on") as? JsonPrimitive)?.booleanOrNull ?: return null
        return HueBefore(on, (action?.get("bri") as? JsonPrimitive)?.intOrNull)
    }

    /** The bridge's number for what went wrong, in its answer to anything: 1 is a key it does not know, 101 a button not pressed. */
    fun hueError(answer: JsonElement?): Int? = (answer as? JsonArray)?.firstNotNullOfOrNull { (((it as? JsonObject)?.get("error") as? JsonObject)?.get("type") as? JsonPrimitive)?.intOrNull }

    const val HA_SILENT = "Home Assistant did not answer"
    const val HA_REFUSED = "Home Assistant refused the webhook. Check its ID"
    const val HUE_SILENT = "The Hue bridge did not answer"
    const val HUE_FORGOT = "The Hue bridge no longer knows this app. Pair it again"
}

/**
 * Which event follows from how the film stands. Each is said once: a film which buffers is still playing, and
 * credits bring the lamps up for good, paused or not. Wound back out of the credits, the lamps go down again.
 */
class LightSteps {
    private var started = false
    private var paused = false
    private var credits = false

    /** [wantsPlay]: somebody asked for play, whether or not the stream has caught up. */
    fun next(wantsPlay: Boolean, inCredits: Boolean): LightEvent? {
        if (inCredits) { if (credits) return null; credits = true; started = true; return LightEvent.Credits }
        if (credits) { credits = false; paused = !wantsPlay; return if (wantsPlay) LightEvent.Resume else LightEvent.Pause }
        return when {
            wantsPlay && !started -> { started = true; paused = false; LightEvent.Play }
            wantsPlay && paused -> { paused = false; LightEvent.Resume }
            !wantsPlay && started && !paused -> { paused = true; LightEvent.Pause }
            else -> null
        }
    }

    /** The film is closed. Null when the lamps never heard of it. */
    fun stop(): LightEvent? { val had = started; started = false; paused = false; credits = false; return if (had) LightEvent.Stop else null }
}

/**
 * The lamps of the room. [send] returns at once and the call goes out on its own: a film never waits for a lamp.
 * Each call gives up after [LightRules.TIMEOUT_MS]. What fails shows nothing during a film: [trouble] keeps one line for the settings page.
 */
class HouseLights(
    private val transport: SiloTransport,
    private val scope: CoroutineScope,
    private val setup: () -> LightsSetup,
    /** Minutes of the day, on the device's own clock. */
    private val nowMinutes: () -> Int,
    private val timeoutMs: Long = LightRules.TIMEOUT_MS,
) {
    private class Order(val event: LightEvent, val title: String?, val kind: String)

    private val lastTrouble = MutableStateFlow<String?>(null)
    /** Why the last call failed, with the time of day, or null when it went through. */
    val trouble: StateFlow<String?> = lastTrouble

    // One at a time and in order: pause then play must not arrive as play then pause. A bridge which is away does not let them pile up.
    private val orders = Channel<Order>(4, BufferOverflow.DROP_OLDEST)
    private var worker = false
    private var before: HueBefore? = null
    /** Something was changed for this film, so there is something to put back. */
    private var touched = false

    fun send(event: LightEvent, title: String?, kind: String) {
        if (!setup().any) return
        if (!worker) { worker = true; scope.launch { for (o in orders) deliver(o.event, o.title, o.kind) } }
        orders.trySend(Order(event, title, kind))
    }

    /** Sends [event] and waits for it, at most [timeoutMs] a call. True when every lamp asked answered. */
    suspend fun deliver(event: LightEvent, title: String?, kind: String): Boolean {
        val s = setup()
        if (!s.any) return true
        val ends = event == LightEvent.Credits || event == LightEvent.Stop
        // Outside the chosen hours nothing goes down. What went down inside them still comes back up.
        if (!ends && !LightRules.within(s, nowMinutes())) return true
        if (ends && !touched) return true
        touched = !ends || event == LightEvent.Credits
        var ok = true
        if (s.haReady) ok = homeAssistant(s, event, title, kind) && ok
        if (s.hueReady) ok = hue(s, event) && ok
        if (event == LightEvent.Stop) before = null
        if (ok) lastTrouble.value = null
        return ok
    }

    private suspend fun homeAssistant(s: LightsSetup, event: LightEvent, title: String?, kind: String): Boolean {
        val url = LightRules.hookUrl(s.haAddress, s.haHook) ?: return false
        val a = ask("POST", url, LightRules.body(event, title, kind, s.sendTitle))
        return when {
            a == null -> fail(LightRules.HA_SILENT)
            a.code !in 200..299 -> fail(LightRules.HA_REFUSED)
            else -> true
        }
    }

    private suspend fun hue(s: LightsSetup, event: LightEvent): Boolean {
        val base = LightRules.bridgeUrl(s.hueBridge) ?: return false
        val group = "$base/api/${urlEncode(s.hueUser)}/groups/${urlEncode(s.hueGroup)}"
        if (before == null && (event == LightEvent.Play || event == LightEvent.Pause || event == LightEvent.Resume)) {
            val a = ask("GET", group) ?: return fail(LightRules.HUE_SILENT)
            if (LightRules.hueError(a.body) == 1) return fail(LightRules.HUE_FORGOT)
            // Without knowing how the room stood there is no putting it back: then it is left alone.
            before = LightRules.before(a.body) ?: return fail(LightRules.HUE_SILENT)
        }
        val action = LightRules.hueAction(event, s.filmLevel, before) ?: return true
        val a = ask("PUT", "$group/action", action) ?: return fail(LightRules.HUE_SILENT)
        return when {
            LightRules.hueError(a.body) == 1 -> fail(LightRules.HUE_FORGOT)
            a.code !in 200..299 || LightRules.hueError(a.body) != null -> fail(LightRules.HUE_SILENT)
            else -> true
        }
    }

    private fun fail(what: String): Boolean {
        val m = nowMinutes()
        lastTrouble.value = "$what at ${(m / 60).toString().padStart(2, '0')}:${(m % 60).toString().padStart(2, '0')}."
        return false
    }

    /** Bridges in this home, as Philips Hue's own service knows them. Asked only when the viewer presses "Find my bridge". Null: no answer. */
    suspend fun findBridges(): List<String>? {
        val a = ask("GET", LightRules.DISCOVERY, wait = 6_000) ?: return null
        val list = a.body as? JsonArray ?: return null
        return list.mapNotNull { ((it as? JsonObject)?.get("internalipaddress") as? JsonPrimitive)?.contentOrNull }.filter { LightRules.bridgeUrl(it) != null }.distinct()
    }

    /** Asks the bridge at [bridge] to let this app in. It says yes for thirty seconds after its button was pressed. */
    suspend fun pair(bridge: String, app: String, device: String): HuePair {
        val base = LightRules.bridgeUrl(bridge) ?: return HuePair.NotHome
        val a = ask("POST", "$base/api", buildJsonObject { put("devicetype", LightRules.deviceType(app, device)) }.toString(), wait = 5_000) ?: return HuePair.NoAnswer
        val user = (a.body as? JsonArray)?.firstNotNullOfOrNull { (((it as? JsonObject)?.get("success") as? JsonObject)?.get("username") as? JsonPrimitive)?.contentOrNull }
        return when {
            !user.isNullOrBlank() -> HuePair.Paired(user)
            LightRules.hueError(a.body) == 101 -> HuePair.PressButton
            else -> HuePair.NoAnswer
        }
    }

    /** The rooms of the bridge, for the viewer to choose one. Null: no answer, or the bridge does not know this app. */
    suspend fun rooms(bridge: String, user: String): List<HueRoom>? {
        val base = LightRules.bridgeUrl(bridge) ?: return null
        val a = ask("GET", "$base/api/${urlEncode(user)}/groups", wait = 5_000) ?: return null
        if (a.code !in 200..299 || LightRules.hueError(a.body) != null) return null
        return LightRules.rooms(a.body)
    }

    /** Shows what a film does, for the settings page: down, halfway, and back as it was. True when the lamps answered. */
    suspend fun tryOut(): Boolean {
        val was = touched to before
        touched = false; before = null
        val all = setup().copy(hours = false)
        val lights = HouseLights(transport, scope, { all }, nowMinutes, timeoutMs)
        var ok = lights.deliver(LightEvent.Play, "Test", "film")
        if (ok) { delay(2_500); ok = lights.deliver(LightEvent.Pause, "Test", "film") }
        if (ok) delay(2_500)
        ok = lights.deliver(LightEvent.Stop, "Test", "film") && ok
        lastTrouble.value = lights.trouble.value
        touched = was.first; before = was.second
        return ok
    }

    private class Answer(val code: Int, val body: JsonElement?)

    private suspend fun ask(method: String, url: String, body: String? = null, wait: Long = timeoutMs): Answer? = try {
        withTimeoutOrNull(wait) {
            withContext(Dispatchers.IO) {
                transport.send(SiloRequest(method, url, listOf("Accept" to "application/json"), body?.encodeToByteArray(), body?.let { "application/json" })).use { r ->
                    Answer(r.code, runCatching { SiloJson.parseToJsonElement(r.string()) }.getOrNull())
                }
            }
        }
    } catch (e: CancellationException) { throw e } catch (e: Exception) { null } // The message may hold the address, and the address the key: it goes nowhere.
}
