package app.aurora.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.aurora.silo.lights.HuePair
import app.aurora.silo.lights.HueRoom
import app.aurora.silo.lights.LightRules
import app.aurora.tv.Brand
import app.aurora.tv.Graph
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icon
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.Keyboard
import app.aurora.tv.ui.components.PillButton
import app.aurora.tv.ui.components.Toast
import app.aurora.tv.ui.components.TypeLineDialog
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.player.TvLights
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import kotlinx.coroutines.launch

/** What the House lights page has open over it. */
internal object LightsAsk {
    const val PAGE = "lights"
    const val TITLE = "House lights"
    const val BLURB = "Lamps that dim for a film, with Home Assistant or Philips Hue. For everyone who watches on this Fire TV."
    var open by mutableStateOf<String?>(null)
}

private val ON_OFF = listOf("on" to "On", "off" to "Off")
private fun b(v: Boolean) = if (v) "on" else "off"

/** The lines of the House lights page. [changed] draws the page anew. */
internal fun lightsRows(graph: Graph, changed: () -> Unit): List<SRow> = buildList {
    val now = TvLights.setup(graph)
    fun pick(key: String, title: String, help: String, options: List<Pair<String, String>>, current: String, set: (String) -> Unit) =
        SRow.Pick(Choice(key, title, help, options, current) { set(it); changed() })
    fun set(to: (app.aurora.silo.lights.LightsSetup) -> app.aurora.silo.lights.LightsSetup) = TvLights.change(graph, to)

    add(SRow.Fact("What it does", "Lamps go down when a film starts, come up halfway on pause, and return at the credits or when you stop. Nothing is sent until you turn one of these on."))
    add(SRow.Head("Home Assistant"))
    add(pick("lights-ha", "Home Assistant", LightRules.HA_LEAVES + " " + LightRules.HA_HELP, ON_OFF, b(now.ha)) { v -> set { it.copy(ha = v == "on") } })
    add(SRow.Go("Home Assistant address", "Where your Home Assistant answers on your home network, such as http://homeassistant.local:8123.", now.haAddress.ifEmpty { "Not set" }, id = "lights-ha-address") { LightsAsk.open = "address" })
    add(SRow.Go("Webhook ID", LightRules.HA_HELP + " The ID stays on this Fire TV.", if (now.haHook.isEmpty()) "Not set" else "Set", id = "lights-ha-hook") { LightsAsk.open = "hook" })
    add(pick("lights-title", "Send the title", LightRules.TITLE_LEAVES + " Nothing watched Incognito is named.", ON_OFF, b(now.sendTitle)) { v -> set { it.copy(sendTitle = v == "on") } })
    LightRules.hookTrouble(now.haAddress, now.haHook)?.takeIf { now.ha }?.let { add(SRow.Fact("Not ready yet", it)) }
    add(SRow.Head("Philips Hue"))
    add(pick("lights-hue", "Philips Hue", LightRules.HUE_HELP, ON_OFF, b(now.hue)) { v -> set { it.copy(hue = v == "on") }; if (v == "on" && now.hueUser.isEmpty()) LightsAsk.open = "hue" })
    add(SRow.Go("Hue bridge", "Find or type the bridge’s address and pair it with one press of its button. " + LightRules.FIND_LEAVES.replace("Asks", "Find my bridge asks"), when { now.hueBridge.isEmpty() -> "Not set"; now.hueUser.isEmpty() -> "Not paired"; else -> now.hueBridge }, opens = true, id = "lights-hue-bridge") { LightsAsk.open = "hue" })
    if (now.hueUser.isNotEmpty()) add(SRow.Go("Room", "The lamps which follow your films: one room or zone of the bridge, or all of them.", now.hueGroupName, opens = true, id = "lights-hue-room") { LightsAsk.open = "room" })
    add(pick("lights-level", "During a film", "What the lamps do while a film plays. A room that was dark before stays dark.", listOf("off" to "Lamps off", "low" to "A low glow"), now.filmLevel) { v -> set { it.copy(filmLevel = v) } })
    add(SRow.Head("When"))
    add(pick("lights-hours", "Only between set hours", "Off: the lamps follow every film. On: only between the two times below, so a film at noon leaves them alone.", ON_OFF, b(now.hours)) { v -> set { it.copy(hours = v == "on") } })
    val times = LightRules.TIMES.map { it to it }
    add(pick("lights-from", "From", "The lamps follow films from this time of day.", times, now.from) { v -> set { it.copy(from = v) } })
    add(pick("lights-to", "Until", "And until this time. A time before the first one means the next morning.", times, now.to) { v -> set { it.copy(to = v) } })
    add(SRow.Head("Check"))
    add(SRow.Go("Try it now", "Dims, brings the lamps up halfway and puts them back, a few seconds apart.", if (now.any) "" else "Set up first", id = "lights-try") {
        if (!TvLights.setup(graph).any) Toast.show("Turn on Home Assistant or Philips Hue first.")
        else { Toast.show("Trying the lamps…"); graph.scope.launch { val ok = TvLights.lights(graph).tryOut(); Toast.show(if (ok) "The lamps answered." else TvLights.lights(graph).trouble.value ?: "The lamps did not answer."); changed() } }
    })
    add(SRow.Fact("Last problem", "A lamp that does not answer never stops a film, and nothing is said while it plays. The last problem is written here.", TvLights.lights(graph).trouble.value ?: "None", read = true))
}

/** The pages which open over House lights: an address to type, the bridge to pair, the room to choose. */
@Composable
internal fun LightsDialogs(changed: () -> Unit) {
    val graph = LocalGraph.current
    val now = TvLights.setup(graph)
    fun done() { LightsAsk.open = null; changed() }
    when (LightsAsk.open) {
        "address" -> TypeLineDialog("Home Assistant address", listOf("The address you open Home Assistant at, on your home network.", "Outside your home, only an https address is taken."),
            start = now.haAddress, hint = "http://homeassistant.local:8123", phoneName = "Home Assistant address",
            check = { t -> if (t.isEmpty() || LightRules.clean(t) != null) null else "This is not an address. It looks like http://homeassistant.local:8123" }) { t ->
            if (t != null) TvLights.change(graph) { it.copy(haAddress = t.let { a -> LightRules.clean(a) ?: a }) }
            done()
        }
        "hook" -> TypeLineDialog("Webhook ID", listOf("In Home Assistant: Settings, Automations, a new automation with a Webhook trigger. Copy its webhook ID here.", "Anyone who knows the ID can trigger your automation, so it stays on this Fire TV."),
            start = now.haHook, hint = "The webhook ID", phoneName = "Webhook ID",
            check = { t -> if (t.any { it.isWhitespace() || it == '/' }) "A webhook ID has no spaces or slashes." else null }) { t ->
            if (t != null) TvLights.change(graph) { it.copy(haHook = t) }
            done()
        }
        "hue", "room" -> Dialog(::done, DialogProperties(usePlatformDefaultWidth = false)) { HueSetup(graph, ::done) }
    }
}

/** Pairing with a Hue bridge, one step on screen at a time: the address, the button, the room. */
@Composable
internal fun HueSetup(graph: Graph, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val lights = remember { TvLights.lights(graph) }
    val first = remember { FocusRequester() }
    val letters = remember { FocusRequester() }
    var setup by remember { mutableStateOf(TvLights.setup(graph)) }
    fun keep(to: (app.aurora.silo.lights.LightsSetup) -> app.aurora.silo.lights.LightsSetup) { TvLights.change(graph, to); setup = TvLights.setup(graph) }
    var typing by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf(setup.hueBridge) }
    var busy by remember { mutableStateOf(false) }
    var said by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<List<String>>(emptyList()) }
    var rooms by remember { mutableStateOf<List<HueRoom>?>(null) }
    val step = when { setup.hueBridge.isEmpty() || LightRules.bridgeUrl(setup.hueBridge) == null -> 1; setup.hueUser.isEmpty() -> 2; else -> 3 }

    LaunchedEffect(step) {
        if (step == 3) { busy = true; rooms = lights.rooms(setup.hueBridge, setup.hueUser); busy = false; said = if (rooms == null) "The bridge did not answer. Check that it is on, or pair it again." else "" }
        first.focusSoon()
    }

    Box(Modifier.fillMaxSize().background(G.ground), contentAlignment = Alignment.Center) {
        Row(horizontalArrangement = Arrangement.spacedBy(48.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.width(400.dp)) {
                T("Philips Hue", Type.title)
                Gap(h = 12.dp)
                when (step) {
                    1 -> {
                        T("1.  Find the bridge. Its address is also in the Hue app, under Settings, My Hue system.", Type.body, maxLines = 4)
                        Gap(h = 8.dp)
                        T(LightRules.FIND_LEAVES, Type.body, maxLines = 4)
                    }
                    2 -> { T("2.  " + LightRules.PRESS, Type.body, maxLines = 4); Gap(h = 8.dp); T("Bridge at ${setup.hueBridge}", Type.label, maxLines = 1) }
                    else -> { T("3.  Choose the lamps which follow your films.", Type.body, maxLines = 3); Gap(h = 8.dp); T("Bridge at ${setup.hueBridge}", Type.label, maxLines = 1) }
                }
                Gap(h = 16.dp)
                T(if (busy) "Asking…" else said, Type.label, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, maxLines = 3)
                Gap(h = 16.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    when (step) {
                        1 -> {
                            if (typing) PillButton("Use this address", Icons.check, onClick = {
                                if (LightRules.bridgeUrl(typed) == null) said = "This is not an address on your home network. It looks like 192.168.1.20"
                                else { said = ""; typing = false; keep { it.copy(hueBridge = typed.trim(), hueUser = "") } }
                            }) else {
                                PillButton("Find my bridge", Icons.search, onClick = {
                                    if (!busy) { busy = true; said = ""; scope.launch {
                                        val list = lights.findBridges(); busy = false
                                        when {
                                            list == null -> said = "Philips Hue’s service gave no answer. Type the address instead."
                                            list.isEmpty() -> said = "No bridge was found. Type its address instead."
                                            list.size == 1 -> keep { it.copy(hueBridge = list[0], hueUser = "") }
                                            else -> { found = list; said = "Choose your bridge." }
                                        }
                                    } }
                                }, focusRequester = first)
                                PillButton("Type the address", onClick = { typing = true })
                            }
                        }
                        2 -> {
                            PillButton("Pair", Icons.check, onClick = {
                                if (!busy) { busy = true; said = ""; scope.launch {
                                    val a = lights.pair(setup.hueBridge, Brand.NAME, graph.info.deviceName); busy = false
                                    when (a) {
                                        is HuePair.Paired -> keep { it.copy(hueUser = a.user, hue = true) }
                                        HuePair.PressButton -> said = "The button was not pressed yet. Press it, then choose Pair again."
                                        HuePair.NoAnswer -> said = "The bridge did not answer. Check the address."
                                        HuePair.NotHome -> said = "This is not an address on your home network."
                                    }
                                } }
                            }, focusRequester = first)
                            PillButton("Another bridge", onClick = { said = ""; keep { it.copy(hueBridge = "", hueUser = "") } })
                        }
                        else -> PillButton("Pair again", onClick = { said = ""; rooms = null; keep { it.copy(hueUser = "") } }, focusRequester = if (rooms.isNullOrEmpty()) first else null)
                    }
                }
                Gap(h = 12.dp)
                PillButton(if (step == 3) "Done" else "Close", onClick = onClose)
            }
            Column(Modifier.width(320.dp)) {
                when {
                    step == 1 && typing -> {
                        T(typed.ifEmpty { "192.168.1.20" }, Type.label, color = if (typed.isEmpty()) G.muted else G.ink, maxLines = 1)
                        Gap(h = 12.dp)
                        Keyboard(onKey = { if (typed.length < 60) typed += it }, onBackspace = { typed = typed.dropLast(1) }, extended = true, firstKey = letters, onClear = { typed = "" })
                        LaunchedEffect(Unit) { letters.focusSoon() }
                    }
                    step == 1 -> found.forEach { ip -> ChoiceLine(ip, false) { found = emptyList(); said = ""; keep { it.copy(hueBridge = ip, hueUser = "") } } }
                    step == 3 -> rooms?.let { list ->
                        LazyColumn(Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(list.size, key = { list[it].id }) { i ->
                                val r = list[i]
                                ChoiceLine(r.name, r.id == setup.hueGroup, if (r.id == setup.hueGroup || (i == 0 && list.none { it.id == setup.hueGroup })) first else null) {
                                    keep { it.copy(hueGroup = r.id, hueGroupName = r.name, hue = true) }
                                    Toast.show(if (r.id == LightRules.ALL) "All lamps follow your films." else "The lamps in ${r.name} follow your films.")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChoiceLine(text: String, chosen: Boolean, fr: FocusRequester? = null, onClick: () -> Unit) {
    Focusable(onClick, Modifier.fillMaxWidth(), RoundedCornerShape(G.rCard), scale = 1f, ring = false, focusRequester = fr, label = if (chosen) "$text, chosen" else text) { f ->
        Row(Modifier.fillMaxWidth().background(if (f) G.focus else G.fill(0.07f)).heightIn(min = 40.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            T(text, Type.label, Modifier.weight(1f), color = if (f) G.onFocus else G.ink, maxLines = 1)
            if (chosen) Icon(Icons.check, 16.dp, if (f) G.onFocus else G.ink)
        }
    }
}
