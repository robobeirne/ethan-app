package app.aurora.touch

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.aurora.silo.Item
import app.aurora.silo.PlayRequest
import app.aurora.silo.lounge.Listen
import app.aurora.silo.lounge.Moment
import app.aurora.silo.lounge.Moments
import app.aurora.silo.lounge.Quotes
import app.aurora.touch.design.G
import app.aurora.touch.design.Gap
import app.aurora.touch.design.Headed
import app.aurora.touch.design.Icons
import app.aurora.touch.design.SkyBox
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import app.aurora.touch.design.clickable

/**
 * The moments this profile saved, on this device, and the three switches of the player. Silo's settings take only the
 * keys the server knows, so the list stays here: a moment saved on a phone is not on the TV.
 */
object MomentShelf {
    private var keep: Keep = Keep.Memory
    private var who: String? = null

    var all by mutableStateOf(emptyList<Moment>()); private set
    /** Moments in the player, on title pages and in the Lounge. */
    var on by mutableStateOf(true); private set
    /** Find a line in the player. */
    var lines by mutableStateOf(true); private set
    /** The Listen button in the player. */
    var listen by mutableStateOf(true); private set

    /** The shelf of whoever watches now. */
    fun of(env: TouchEnv): MomentShelf {
        val id = env.store.profile?.id ?: "none"
        if (keep !== env.keep || who != id) {
            keep = env.keep; who = id
            all = Moments.decode(keep["moments.$id"])
            on = keep["prefs.$id.moments"] != "false"
            lines = keep["prefs.$id.findLines"] != "false"
            listen = keep["prefs.$id.listen"] != "false"
        }
        return this
    }

    private fun put(list: List<Moment>) { all = list; keep["moments.$who"] = if (list.isEmpty()) null else Moments.encode(list) }

    /** Saves the place [at] of [item]. The moment, and whether that second was saved before. */
    fun save(item: Item, at: Double, now: Long = kotlin.time.Clock.System.now().toEpochMilliseconds()): Pair<Moment, Boolean> {
        val m = Moments.of(item, at, now)
        val was = all.firstOrNull { it.id == m.id }
        put(Moments.add(all, m))
        return (was ?: m) to (was != null)
    }

    fun remove(id: String) = put(Moments.remove(all, id))
    fun rename(id: String, name: String) = put(Moments.rename(all, id, name))
    /** Puts back one that was removed a moment ago, as it was. */
    fun restore(m: Moment) { if (all.none { it.id == m.id }) put(all + m) }

    fun chooseMoments(v: Boolean) { on = v; keep["prefs.$who.moments"] = v.toString() }
    fun chooseLines(v: Boolean) { lines = v; keep["prefs.$who.findLines"] = v.toString() }
    fun chooseListen(v: Boolean) { listen = v; keep["prefs.$who.listen"] = v.toString() }

    /** The door in the Lounge stands once something is saved: a door to an empty page helps nobody. */
    val door: Boolean get() = on && all.isNotEmpty()
    val doorLine: String get() = if (all.size == 1) "1 place you saved in a film" else "${all.size} places you saved"
    /** True when [item]'s page lists moments: a film's own, or those of a series' episodes. */
    fun has(item: Item): Boolean = on && Moments.ofTitle(all, item.id).isNotEmpty()
}

/** What plays when a moment is tapped: enough of the title for the player to open it. */
private fun Moment.item(): Item = Item(itemId, type = if (series != null) "episode" else "movie", title = title)

internal const val MOMENTS_HELP = "A tap plays from five seconds before. Moments are kept on this device, for this profile."
internal const val MOMENTS_NONE = "No moments yet. While a film plays, open More and choose Save this moment."

/** Every moment of this profile, the newest first. */
@Composable
fun MomentsPage(width: Int) {
    val shelf = MomentShelf.of(LocalEnv.current)
    var renaming by remember { mutableStateOf<Moment?>(null) }
    SkyBox { Headed("Moments") {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = G.gutter)) {
            T(MOMENTS_HELP, Type.body)
            Gap(h = 16.dp)
            val list = Moments.newest(shelf.all)
            if (list.isEmpty()) T(MOMENTS_NONE, Type.body, color = G.inkDim)
            Column(Modifier.widthIn(max = if (width >= 840) 720.dp else 640.dp)) { list.forEach { m -> MomentRow(m, titled = true) { renaming = m } } }
            Gap(h = foot(28))
        }
    } }
    renaming?.let { m -> RenameSheet(m) { renaming = null } }
}

/** The moments of one title, on its page, in the order they come. */
@Composable
internal fun TitleMoments(item: Item) {
    val shelf = MomentShelf.of(LocalEnv.current)
    var renaming by remember { mutableStateOf<Moment?>(null) }
    Column(Modifier.padding(horizontal = G.gutter).widthIn(max = 720.dp)) {
        Moments.ofTitle(shelf.all, item.id).forEach { m -> MomentRow(m, titled = false) { renaming = m } }
    }
    renaming?.let { m -> RenameSheet(m) { renaming = null } }
}

@Composable
private fun MomentRow(m: Moment, titled: Boolean, onRename: () -> Unit) {
    val env = LocalEnv.current
    val shelf = MomentShelf.of(env)
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(G.rCard)).background(G.fill(0.08f)), verticalAlignment = Alignment.CenterVertically) {
        Column(
            Modifier.weight(1f).heightIn(min = 64.dp)
                .clickable(onClickLabel = "Play from five seconds before", role = Role.Button) { env.start(m.item(), PlayRequest(m.itemId, startAt = Moments.startAt(m))) }
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            T(m.name, Type.title, maxLines = 2)
            T(if (titled) listOfNotNull(m.title, m.line).joinToString("  ·  ") else m.line, Type.meta, color = G.inkDim, maxLines = 2)
        }
        IconButton(onClick = onRename) { Icon(Icons.edit, contentDescription = "Rename ${m.name}", tint = G.ink) }
        IconButton(onClick = { shelf.remove(m.id); Notice.offer("Removed “${m.name}”", "Undo") { shelf.restore(m) } }) { Icon(Icons.close, contentDescription = "Remove ${m.name}", tint = G.ink) }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun RenameSheet(m: Moment, onClose: () -> Unit) {
    val shelf = MomentShelf.of(LocalEnv.current)
    var typed by remember { mutableStateOf(m.name) }
    fun save() { shelf.rename(m.id, typed); onClose() }
    LowSheet(onClose) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = G.gutter).padding(top = 32.dp, bottom = 24.dp)) {
            T("Name this moment", Type.sheet, Modifier.semantics { heading() })
            Gap(h = 8.dp)
            T(listOfNotNull(m.title, m.line).joinToString("  ·  "), Type.body)
            Gap(h = 16.dp)
            SignField(typed, { typed = it.take(Moments.NAME_MOST) }, "Name", Modifier, KeyboardOptions(imeAction = ImeAction.Done), KeyboardActions(onDone = { save() }))
            Gap(h = 16.dp)
            WideButton("Save", primary = true) { save() }
        }
    }
}

/** The player's switches on the Playback page: each takes its button out of the player. */
internal fun placeRows(env: TouchEnv): List<SRow> = buildList {
    val s = MomentShelf.of(env)
    val onOff = listOf("on" to "On", "off" to "Off")
    fun b(v: Boolean) = if (v) "on" else "off"
    add(SRow.Head("In the player"))
    add(SRow.Pick("Moments", "Save this moment, behind More in the player, keeps a place in a film. It shows on the time bar, on the title’s page and in the Lounge. Moments stay on this device.", onOff, b(s.on)) { s.chooseMoments(it == "on") })
    if (env.findsLines) add(SRow.Pick(Quotes.TITLE, "Searches the subtitles of what plays for a few letters and jumps to the line you pick. Lines still to come stay behind one more tap.", onOff, b(s.lines)) { s.chooseLines(it == "on") })
    if (env.listens) add(SRow.Pick(Listen.LABEL, Listen.HELP + " Off takes the button out of the player.", onOff, b(s.listen)) { s.chooseListen(it == "on") })
}

/** A row the player of this device has no button for is not found either. */
internal fun placeShown(f: SettingFind, env: TouchEnv): Boolean = (f.title != Quotes.TITLE || env.findsLines) && (f.title != Listen.LABEL || env.listens)

/** What the search field knows of these rows and of House lights. */
internal val placeFinds = listOf(
    SettingFind("Moments", "playback", "bookmark save place scene mark favourite"),
    SettingFind(Quotes.TITLE, "playback", "quote subtitle search words said jump"),
    SettingFind(Listen.LABEL, "playback", "audio only background lock screen sound dark podcast"),
    SettingFind("Home Assistant", LIGHTS_PAGE, "lamps dim webhook smart home automation lights"),
    SettingFind("Philips Hue", LIGHTS_PAGE, "lamps bridge dim room bulbs lights"),
    SettingFind("Send the title", LIGHTS_PAGE, "home assistant webhook name privacy"),
    SettingFind("Only between set hours", LIGHTS_PAGE, "sunset evening night lamps time lights"),
)
