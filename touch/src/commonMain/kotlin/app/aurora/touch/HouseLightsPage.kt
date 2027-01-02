package app.aurora.touch

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.aurora.silo.lights.HouseLights
import app.aurora.silo.lights.LightSteps
import app.aurora.silo.lights.LightEvent
import app.aurora.silo.Item
import app.aurora.silo.lights.HuePair
import app.aurora.silo.lights.HueRoom
import app.aurora.silo.lights.LightRules
import app.aurora.silo.lights.LightsSetup
import app.aurora.touch.design.G
import app.aurora.touch.design.Gap
import app.aurora.touch.design.Icons
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import app.aurora.touch.design.clickable
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

internal const val LIGHTS_PAGE = "lights"

/**
 * House lights as this device keeps them: one setup for everyone who watches here, since the lamps are the room's.
 * The webhook's ID and the bridge's key open the viewer's house. They stay in the device's own store and are never shown.
 */
object LightsKeep {
    private const val KEY = "lights"
    private var read: String? = null
    private var held = LightsSetup()
    /** Counts changes, so a page that shows the setup is drawn anew. */
    var changes by mutableStateOf(0); private set
    /** The sheet that stands open over the page: address, hook or hue. */
    var open by mutableStateOf<String?>(null)

    fun setup(env: TouchEnv): LightsSetup {
        val raw = env.keep[KEY]
        if (raw != read) { read = raw; held = LightsSetup.decode(raw) }
        return held
    }

    fun change(env: TouchEnv, to: (LightsSetup) -> LightsSetup) { env.keep[KEY] = to(setup(env)).encode(); changes++ }

    /** Minutes of the day on this device's clock, for "only between set hours". */
    fun minutesNow(): Int = kotlin.time.Clock.System.now().toLocalDateTime(kotlinx.datetime.TimeZoneContext.System.currentTimeZone()).let { it.hour * 60 + it.minute }
}

/**
 * What a player tells the lamps. It is asked twice a second or so and speaks only when something changed:
 * play, pause, resume, the credits of the last thing to play, and the stop. Nothing here waits for a lamp.
 */
class LampWatch(private val env: TouchEnv) {
    private val steps = LightSteps()
    private var begun = false

    /**
     * [playing]: the picture moves. [wantsPlay]: somebody asked for play, buffering or not. [lastCredits]: the credits run
     * and nothing follows them. The title goes along only where the viewer asked for that, and never for what is watched [incognito].
     */
    fun tick(item: Item?, playing: Boolean, wantsPlay: Boolean, lastCredits: Boolean, incognito: Boolean) {
        val lamps = env.lights ?: return
        if (!LightsKeep.setup(env).any) return
        if (!begun) { if (!playing) return; begun = true }
        steps.next(wantsPlay, lastCredits)?.let { tell(lamps, it, item, incognito) }
    }

    /** The film is closed or put away: the lamps return. */
    fun stop(item: Item?, incognito: Boolean) {
        begun = false
        val event = steps.stop() ?: return
        val lamps = env.lights ?: return
        if (LightsKeep.setup(env).any) tell(lamps, event, item, incognito)
    }

    private fun tell(lamps: HouseLights, event: LightEvent, item: Item?, incognito: Boolean) {
        val episode = item?.isEpisode == true
        val title = item?.let { it.seriesTitle?.takeIf { s -> episode && s.isNotBlank() } ?: it.title }?.takeIf { !incognito }
        lamps.send(event, title, if (episode) "episode" else "film")
    }
}

/** The rows of Settings, House lights. Everything is off until it is set up, and nothing is sent before. */
internal fun lightRows(env: TouchEnv, lights: HouseLights, scope: kotlinx.coroutines.CoroutineScope): List<SRow> = buildList {
    LightsKeep.changes // read, so a change draws the page anew
    val now = LightsKeep.setup(env)
    val onOff = listOf("on" to "On", "off" to "Off")
    fun b(v: Boolean) = if (v) "on" else "off"
    fun set(to: (LightsSetup) -> LightsSetup) = LightsKeep.change(env, to)
    add(SRow.Go("What it does", "Lamps go down when a film starts, come up halfway on pause, and return at the credits or when you stop. Nothing is sent until you turn one of these on. One setup serves everyone who watches on this device."))
    add(SRow.Head("Home Assistant"))
    add(SRow.Pick("Home Assistant", LightRules.HA_LEAVES + " " + LightRules.HA_HELP, onOff, b(now.ha)) { v -> set { it.copy(ha = v == "on") } })
    add(SRow.Go("Home Assistant address", "Where your Home Assistant answers on your home network, such as http://homeassistant.local:8123.", now.haAddress.ifEmpty { "Not set" }, opens = true) { LightsKeep.open = "address" })
    add(SRow.Go("Webhook ID", LightRules.HA_HELP + " The ID stays on this device.", if (now.haHook.isEmpty()) "Not set" else "Set", opens = true) { LightsKeep.open = "hook" })
    add(SRow.Pick("Send the title", LightRules.TITLE_LEAVES + " Nothing watched Incognito is named.", onOff, b(now.sendTitle)) { v -> set { it.copy(sendTitle = v == "on") } })
    LightRules.hookTrouble(now.haAddress, now.haHook)?.takeIf { now.ha }?.let { add(SRow.Go("Not ready yet", it)) }
    add(SRow.Head("Philips Hue"))
    add(SRow.Pick("Philips Hue", LightRules.HUE_HELP, onOff, b(now.hue)) { v -> set { it.copy(hue = v == "on") }; if (v == "on" && now.hueUser.isEmpty()) LightsKeep.open = "hue" })
    add(SRow.Go("Hue bridge", "Find or type the bridge’s address, pair it with one press of its button and choose the lamps.",
        when { now.hueBridge.isEmpty() -> "Not set"; now.hueUser.isEmpty() -> "Not paired"; else -> now.hueGroupName }, opens = true) { LightsKeep.open = "hue" })
    add(SRow.Pick("During a film", "What the lamps do while a film plays. A room that was dark before stays dark.", listOf("off" to "Lamps off", "low" to "A low glow"), now.filmLevel) { v -> set { it.copy(filmLevel = v) } })
    add(SRow.Head("When"))
    add(SRow.Pick("Only between set hours", "Off: the lamps follow every film. On: only between the two times below, so a film at noon leaves them alone.", onOff, b(now.hours)) { v -> set { it.copy(hours = v == "on") } })
    val times = LightRules.TIMES.map { it to it }
    add(SRow.Pick("From", "The lamps follow films from this time of day.", times, now.from) { v -> set { it.copy(from = v) } })
    add(SRow.Pick("Until", "And until this time. A time before the first one means the next morning.", times, now.to) { v -> set { it.copy(to = v) } })
    add(SRow.Head("Check"))
    add(SRow.Go("Try it now", "Dims, brings the lamps up halfway and puts them back, a few seconds apart.", if (now.any) "" else "Set up first") {
        if (!LightsKeep.setup(env).any) Notice.show("Turn on Home Assistant or Philips Hue first.")
        else { Notice.show("Trying the lamps…"); scope.launch { val ok = lights.tryOut(); Notice.show(if (ok) "The lamps answered." else lights.trouble.value ?: "The lamps did not answer."); LightsKeep.change(env) { it } } }
    })
    add(SRow.Go("Last problem", "A lamp that does not answer never stops a film, and nothing is said while it plays. The last problem is written here.", lights.trouble.value ?: "None"))
}

/** The sheets that open over House lights: an address to type, and the bridge to pair. */
@Composable
internal fun LightSheets() {
    val env = LocalEnv.current
    val lights = env.lights ?: return
    val now = LightsKeep.setup(env)
    fun done() { LightsKeep.open = null }
    when (LightsKeep.open) {
        "address" -> TypeSheet("Home Assistant address", "The address you open Home Assistant at, on your home network. Outside your home, only an https address is taken.", now.haAddress, "Address", "http://homeassistant.local:8123",
            check = { t -> if (t.isEmpty() || LightRules.clean(t) != null) null else "This is not an address. It looks like http://homeassistant.local:8123" }, ::done) { t -> LightsKeep.change(env) { it.copy(haAddress = LightRules.clean(t) ?: t) } }
        "hook" -> TypeSheet("Webhook ID", "In Home Assistant: Settings, Automations, a new automation with a Webhook trigger. Copy its webhook ID here. Anyone who knows the ID can trigger your automation, so it stays on this device.", "", "Webhook ID", if (now.haHook.isEmpty()) null else "Type a new one to replace it",
            check = { t -> if (t.any { it.isWhitespace() || it == '/' }) "A webhook ID has no spaces or slashes." else null }, ::done, remove = if (now.haHook.isEmpty()) null else ({ LightsKeep.change(env) { it.copy(haHook = "") } })) { t -> if (t.isNotEmpty()) LightsKeep.change(env) { it.copy(haHook = t) } }
        "hue" -> HueSheet(env, lights, ::done)
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun TypeSheet(title: String, help: String, start: String, name: String, hint: String?, check: (String) -> String?, onClose: () -> Unit, remove: (() -> Unit)? = null, onSave: (String) -> Unit) {
    var typed by remember { mutableStateOf(start) }
    var trouble by remember { mutableStateOf("") }
    fun save() { val t = typed.trim(); val no = check(t); if (no != null) trouble = no else { onSave(t); onClose() } }
    LowSheet(onClose) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = G.gutter).padding(top = 32.dp, bottom = 24.dp)) {
            T(title, Type.sheet, Modifier.semantics { heading() })
            Gap(h = 8.dp)
            T(help, Type.body)
            Gap(h = 16.dp)
            SignField(typed, { typed = it.take(200); trouble = "" }, name, Modifier, KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done), KeyboardActions(onDone = { save() }), hint = hint)
            if (trouble.isNotEmpty()) T(trouble, Type.label, Modifier.padding(top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite })
            Gap(h = 16.dp)
            WideButton("Save", primary = true) { save() }
            remove?.let { Gap(h = 8.dp); WideButton("Remove it", danger = true) { it(); onClose() } }
        }
    }
}

/** Three steps: the bridge's address, one press of its button, and the lamps that follow the films. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun HueSheet(env: TouchEnv, lights: HouseLights, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    LightsKeep.changes
    val now = LightsKeep.setup(env)
    var typed by remember { mutableStateOf(now.hueBridge) }
    var busy by remember { mutableStateOf(false) }
    var said by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<List<String>>(emptyList()) }
    var rooms by remember { mutableStateOf<List<HueRoom>?>(null) }
    val paired = now.hueUser.isNotEmpty() && LightRules.bridgeUrl(now.hueBridge) != null
    LaunchedEffect(paired, now.hueBridge) {
        if (paired) { busy = true; rooms = lights.rooms(now.hueBridge, now.hueUser); busy = false; said = if (rooms == null) "The bridge did not answer. Check that it is on, or pair it again." else "" }
    }
    fun find() {
        if (busy) return
        busy = true; said = ""
        scope.launch {
            val list = lights.findBridges(); busy = false
            when {
                list == null -> said = "Philips Hue’s service gave no answer. Type the address instead."
                list.isEmpty() -> said = "No bridge was found. Type its address instead."
                else -> { typed = list[0]; found = list; said = if (list.size > 1) "${list.size} bridges answer. Choose yours." else "Found your bridge." }
            }
        }
    }
    fun pair() {
        val bridge = typed.trim()
        if (busy) return
        if (LightRules.bridgeUrl(bridge) == null) { said = "This is not an address on your home network. It looks like 192.168.1.20"; return }
        busy = true; said = ""
        scope.launch {
            val a = lights.pair(bridge, env.brandName, "phone or tablet"); busy = false
            when (a) {
                is HuePair.Paired -> LightsKeep.change(env) { it.copy(hue = true, hueBridge = bridge, hueUser = a.user) }
                HuePair.PressButton -> said = "The button was not pressed yet. Press it, then choose Pair again."
                HuePair.NoAnswer -> said = "No bridge answers at this address. Check it, and that this device is on your home network."
                HuePair.NotHome -> said = "This is not an address on your home network."
            }
        }
    }
    LowSheet(onClose) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = G.gutter).padding(top = 32.dp, bottom = 24.dp)) {
            T("Philips Hue", Type.sheet, Modifier.semantics { heading() })
            Gap(h = 8.dp)
            if (!paired) {
                T("1. Find the bridge. Its address is also in the Hue app, under Settings, My Hue system.", Type.body)
                Gap(h = 12.dp)
                SignField(typed, { typed = it.take(60); said = "" }, "Bridge address", Modifier, KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done), hint = "192.168.1.20")
                found.takeIf { it.size > 1 }?.forEach { a -> PickLine(a, a == typed.trim()) { typed = a } }
                Gap(h = 12.dp)
                WideButton("Find my bridge", Icons.search) { find() }
                T(LightRules.FIND_LEAVES, Type.caption, Modifier.padding(top = 8.dp), color = G.inkDim)
                Gap(h = 16.dp)
                T("2. " + LightRules.PRESS, Type.body)
                Gap(h = 12.dp)
                WideButton("Pair", primary = true) { pair() }
            } else {
                T("Choose the lamps which follow your films. Bridge at ${now.hueBridge}.", Type.body)
                Gap(h = 12.dp)
                (rooms ?: listOf(HueRoom(LightRules.ALL, LightRules.ALL_NAME))).forEach { r ->
                    PickLine(r.name, r.id == now.hueGroup) { LightsKeep.change(env) { it.copy(hueGroup = r.id, hueGroupName = r.name) } }
                }
                Gap(h = 12.dp)
                WideButton("Pair again") { LightsKeep.change(env) { it.copy(hueUser = "") }; rooms = null }
            }
            val word = if (busy) "Asking…" else said
            if (word.isNotEmpty()) T(word, Type.label, Modifier.padding(top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite })
            Gap(h = 12.dp)
            WideButton(if (paired) "Done" else "Close") { onClose() }
        }
    }
}

/** One of a few to choose from, with a tick at the one in force. */
@Composable
private fun PickLine(text: String, chosen: Boolean, onPick: () -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(G.rCard)).clickable(role = Role.RadioButton, onClick = onPick).semantics { selected = chosen }.padding(horizontal = 8.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    T(text, Type.title, Modifier.weight(1f), maxLines = 2)
    if (chosen) Icon(Icons.check, contentDescription = null, modifier = Modifier.size(24.dp), tint = G.accent)
}
