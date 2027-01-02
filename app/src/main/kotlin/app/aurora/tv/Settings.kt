package app.aurora.tv

import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateOf
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/**
 * Per-profile viewing preferences. Each one answers a standing complaint
 * about big streaming apps: spoilers in episode lists, prompts that cannot be
 * turned off, credits cut short, watched titles crowding the rows.
 * Assigning a value saves it for the current profile.
 */
class Settings(private val prefs: SharedPreferences) {
    private var profile = "none"
    private val all = mutableListOf<Pref<*>>()

    /** Blur stills and hide synopses of episodes after the one you're on. */
    var spoilerSafe by Pref(true)
    /**
     * Foreign-language titles in their own category: Films, Series, genre lists and Home's
     * discovery rows hold English titles only. False mixes them back in everywhere.
     */
    var foreignApart by Pref(true)
    /** Leave titles you've finished out of Home and genre rows. */
    var hideWatched by Pref(false)
    /** Seconds before the next episode starts. 0 turns autoplay off. */
    var nextCountdown by Pref(10)
    /** Keep the credits full screen; offer Next Episode in the corner instead. */
    var keepCredits by Pref(false)
    /** How the picture sits on the TV: fit, fill or stretch, as Silo names them. */
    var pictureFit by Pref("fit")
    /** The live stream readout in the corner of the player. */
    var liveStats by Pref(false)
    /** Hours of no input before "Still watching?". 0 never asks. */
    var stillWatchingHours by Pref(4)
    /** "ask" shows a Skip button; "auto" skips by itself. */
    var skipIntro by Pref("ask")
    /** "ask", "auto" or "never". Silo knows on and off alone: the wish for no button at all is kept on this Fire TV. */
    var skipRecap by Pref("ask")
    /** "never" takes the Skip credits button away. The rest is the server's own switch. */
    var skipCredits by Pref("ask")
    /** The OK button on a card: "details" opens the title page, "play" starts it. */
    var okAction by Pref("details")
    /** Show critic and audience scores on the billboard and title pages. */
    var showScores by Pref(true)
    /** The scores a title page shows: [app.aurora.silo.ScoreSource] ids apart by commas, or "all". */
    var scoreSources by Pref("all")
    /** The viewer's own MDBList key, one for this television. Empty: no question goes to MDBList. */
    private val scoreKey = mutableStateOf(prefs.getString("mdblist_key", "").orEmpty())
    var mdbKey: String
        get() = scoreKey.value
        set(v) { scoreKey.value = v.trim(); prefs.edit().putString("mdblist_key", v.trim()).apply() }
    /** The score drawn on every poster and card: "off", "imdb", "rt" or "best". */
    var scoreOnCards by Pref("off")
    /** Under each name of a title page's cast, how old they were in it and are now; on the player's pause card, what else of theirs you have seen. */
    var castAges by Pref(true)
    /** On series posters: New episode, Returns 12 Jan, Ended. */
    var posterRibbons by Pref(true)
    /** One word a title has earned from its scores, on its page: Acclaimed, Cult classic. */
    var titleVerdict by Pref(true)
    /** Academy Award wins and nominations on title pages, from the table that ships with the app. */
    var titleAwards by Pref(true)
    /** Show "92% match" and the reason for a pick on the billboard and title pages. */
    var showMatch by Pref(true)
    /** Scores, match, moods and faces on Home and title pages. Off, one line of facts, and the rest under Details. */
    var fullFacts by Pref(false)
    /** Add Aurora's Because You Watched rows to Home. */
    var recsOnHome by Pref(true)
    /** How far back "New on" and "New Episodes" rows look, in days. */
    var newWindowDays by Pref(90)
    /** Sort for the All Series grid: latest episode aired first by default. */
    var seriesSort by Pref("last_air_date")
    /** Sort for the All Films grid. */
    var filmsSort by Pref("added_at")
    /** One row for Continue Watching and Next Up, most recent first. */
    var mergeRows by Pref(false)
    /** What Home's billboard opens on: "resume" (the title in progress, when there is one) or "pick" (the server's pick). */
    var homeOpens by Pref("resume")
    /** Tonight's programme on Home: what is on air, a film for the evening, today's advent door and the Lounge's games. */
    var tonightStrip by Pref(true)
    /** The streaming services and channels of the library as a row of tiles on Home. */
    var providerRow by Pref(true)
    /** That row as it last stood, so Home opens with it in place. As Providers saves it. */
    var providersKept by Pref("")
    /** Home shows its row of new arrivals as posters. */
    var posterShelf by Pref(true)
    /** Title under each poster in grids, for libraries where art alone isn't enough to tell films apart. */
    var posterTitles by Pref(false)
    /** Play a title's theme song softly on its page, when Silo has one. */
    var themeMusic by Pref(false)
    /** Minutes without a button press before the artwork screensaver. 0 leaves it to Fire OS. */
    var screensaverMinutes by Pref(3)
    /** Seconds to go back when resuming, so you catch the line you stopped on. */
    var resumeRewind by Pref(5)
    /** "off", "rate" (match the film's frame rate) or "rate_res" (frame rate and resolution). */
    var matchFrameRate by Pref("off")
    /** Which file of a title plays on this Fire TV when none is picked by hand: one of VersionPick.choices. */
    var versionDefault by Pref("best")
    /** What plays when the line is too slow for the best file: one of VersionPick.lines. Asked once, on the first such film. */
    var thinLine by Pref("ask")
    /**
     * Lossless sound (Dolby TrueHD, DTS-HD) decoded by the app itself, so such a file plays as the file.
     * Off hands these back to the server, which converts them. See [app.aurora.silo.lounge.OwnSound].
     */
    var ownSound by Pref(true)
    /** No focus zoom, drifting artwork or autoplaying previews. */
    /** The part of the player's Playback sheet used last, by its name: the sheet opens there. */
    var playbackPart by Pref("Speed")
    var reduceMotion by Pref(false)
    /** How large the app's letters are, as TextSize keys them, and whether quiet words, lines and rings stand out more. */
    var textSize by Pref("normal")
    var strongContrast by Pref(false)
    /** The focus halo and the rail's marker take the colour of the artwork in focus. */
    var artColour by Pref(true)
    /** "aurora": northern light on every ground and a green accent. "classic": the plain ground and red accent of every release before 0.35. */
    var look by Pref("aurora")
    /** The look of Kids mode: one of the children's places. */
    var kidsLook by Pref("night")
    /** A page opens out of the card that was pressed. Off: pages fade. */
    var pageLift by Pref(true)
    /** How often the side menu has shown its names by itself, on the first few openings of the app. */
    var railShown by Pref(0)
    /** Networks, studios and kids' makers show their logo, and directors their face. Off: names in type. */
    var brandLogos by Pref(true)
    /** Snow in December, and other touches that follow the calendar. */
    var seasonal by Pref(true)
    /** Advent doors opened this year, as "2026:1,2,5". */
    var adventOpened by Pref("")
    /** Movie Night winners crowned on this profile. */
    var movieNights by Pref(0)
    /** A ten-minute break offered halfway through films of two and a half hours or more. */
    var intermission by Pref(false)
    /** Moments: a place in a film saved to find again, from the player's bar. */
    var moments by Pref(true)
    /** Find a line: a search through what was said, in the player. */
    var findLines by Pref(true)
    /** This profile's saved moments, as [app.aurora.silo.lounge.Moments] writes them. They stay on this television. */
    var momentsSaved by Pref("")
    /** How this television reaches the lamps of its room, as [app.aurora.silo.lights.LightsSetup] writes it. One for everyone who watches here. */
    private val lightsText = mutableStateOf(prefs.getString("house_lights", "").orEmpty())
    var lights: String
        get() = lightsText.value
        set(v) { lightsText.value = v; prefs.edit().putString("house_lights", v).apply() }
    /** A note at the credits when the film holds a scene during or after them. */
    var stingerNotes by Pref(true)
    /** Subtitles for the lines just missed, after a jump back with subtitles off. */
    var subsOnSkipBack by Pref(true)
    /** A page at a film's end: rate it, and a second feature to follow. */
    var filmEndPage by Pref(true)
    /** The cinema's name on the curtain before a film: one of House.choices. */
    var cinemaName by Pref("name")
    /** The best Quiz Night score on this profile. */
    var quizBest by Pref(0)
    /** Sagas this profile follows in story order, ids apart by commas. The rest go by release. */
    var sagaStory by Pref("")

    /** Playback speeds kept per series, as SpeedBook saves them. */
    var seriesSpeeds by Pref("")
    /** Episodes in a row with no button pressed before "Still watching?". 0 leaves it to the hours. */
    var stillWatchingEpisodes by Pref(0)
    /** "Still watching?" once a night, at an episode change after this hour. -1 is off. */
    var stillWatchingBedtime by Pref(-1)
    /** Subtitles on by themselves when a title's sound is in another language than yours. */
    var subsForForeignAudio by Pref(true)
    /** Series and films where subtitles were turned off by hand, newest last, ids apart by commas. They stay off. */
    var subsOffFor by Pref("")
    /** Keep the plot of a film back until it has been watched. */
    var hideFilmPlots by Pref(false)
    /** Series pages: the "Episode scores" grid, the best episodes, and each season's average. */
    var episodeScores by Pref(true)
    /** Series pages say how much is left to watch, and Continue Watching cards how long. */
    var seriesTimeLeft by Pref(true)
    /** Back to a series after three weeks: the last episodes watched are shown before the next one starts. */
    var previouslyOn by Pref(true)
    /** Seasons are checked against TVmaze's episode lists. Off until asked for: the series' IMDb number leaves the house. */
    var tvmazeCheck by Pref(false)
    /** Episodes watched lately, as PaceBook saves them: the pace behind "done by". */
    var paceBook by Pref("")
    /** "Your next film" on Home: the next film of each saga part-watched. */
    var nextFilmRow by Pref(true)
    /** Sagas dropped from Your next film, as NextFilms saves them. */
    var nextFilmDropped by Pref("")
    /** Home rows this profile made on this Fire TV, one per line, as OwnRows saves them. */
    var ownRows by Pref("")
    /** Simple mode: big cards, OK plays, no menus. For small children and for anyone who finds the full app hard. */
    var simpleMode by Pref(false)
    /** The four digits that leave Simple mode, kept as a hash. */
    var simplePin by Pref("")
    /** This profile's own PIN out of Kids mode, from before one PIN served the whole house. */
    private var ownKidsPin by Pref("", saved = "kidsPin")
    /** The PIN that leaves Kids mode, kept as a hash: one for every child on this television. Empty: a sum asks instead. */
    private val housePin = mutableStateOf(prefs.getString("kids_pin", "").orEmpty())
    var kidsPin: String
        get() = housePin.value.ifEmpty { ownKidsPin }
        set(v) { ownKidsPin = ""; housePin.value = v; prefs.edit().putString("kids_pin", v).apply() }
    /** True once a grown-up was asked for a PIN as a child's profile opened here, whatever they said: asked once for the whole house. */
    var pinOffered: Boolean
        get() = prefs.getBoolean("kids_pin_offered", false)
        set(v) = prefs.edit().putBoolean("kids_pin_offered", v).apply()
    /** Somebody has left Kids mode by its sum since a PIN was last set. That may have been a child, so a first PIN asks for the account from then on. */
    var leftBySum: Boolean
        get() = prefs.getBoolean("kids_left_by_sum", false)
        set(v) = prefs.edit().putBoolean("kids_left_by_sum", v).apply()
    /** Wrong tries at this profile's PINs, and until when the pad pauses, as PinTries saves them. */
    var pinTries by Pref("")
    /** Kids mode: "auto" turns it on for a kids profile, "on" and "off" say so for this profile whatever its kind. */
    /** True once this profile has seen the taste picker, or said not now: it is offered once, never pressed. */
    var tasteAsked by Pref(false)
    var kidsMode by Pref("auto")
    /** The age band Kids mode checks against: little, kids or older, as KidsLevel keys them. */
    var kidsLevel by Pref("kids")

    fun keepSubsOff(id: String, off: Boolean) {
        val l = subsOffFor.split(',').filter { it.isNotBlank() && it != id }
        subsOffFor = (if (off) l + id else l).takeLast(80).joinToString(",")
    }
    fun subsKeptOff(id: String?): Boolean = id != null && id in subsOffFor.split(',')

    /** The last few searches that led somewhere, newest first, one per line. */
    var recentSearches by Pref("")
    fun forgetSearch(q: String) { recentSearches = recentSearches.lines().filter { it.isNotBlank() && !it.equals(q, ignoreCase = true) }.joinToString("\n") }

    fun rememberSearch(q: String) {
        val t = q.trim().takeIf { it.length >= 2 } ?: return
        recentSearches = (listOf(t) + recentSearches.lines().filter { it.isNotBlank() && !it.equals(t, ignoreCase = true) }).take(6).joinToString("\n")
    }
    /** The browse page's last filter, so it opens the way you left it. */
    var browseFilter by Pref("")
    /** Poster Duels: the profile's ladder as Ladder.encode writes it, and whether finished series take part. */
    var duelLadder by Pref("")
    var duelSeries by Pref(false)
    /** "Seen it?": the films passed over, so they wait at the back of the deck. */
    var seenSkipped by Pref("")
    /** This week's three quests as Quests keeps them, so they stay the same three all week. */
    var questsWeek by Pref("")
    /** The weeks this profile finished three of three, as QuestBook keeps them. */
    var questStamps by Pref("")
    /** "On this day" as a row on Home. */
    var onThisDay by Pref(true)
    /** The rows above "On this day" on Home, as OwnPlace keeps them. Empty is its own place. */
    var onThisDayAfter by Pref("")
    /** "On this day" hidden on the Home rows page, while its setting stays on. */
    var onThisDayHidden by Pref(false)

    /** Length of the last PIN that unlocked [profileId] on this TV; lets the pad send it when complete. */
    fun pinLength(profileId: String): Int? = prefs.getInt("pinlen:$profileId", 0).takeIf { it > 0 }
    fun rememberPinLength(profileId: String, length: Int) = prefs.edit().putInt("pinlen:$profileId", length).apply()

    /** The colour of each profile's face, the same for whoever is watching on this TV. See Faces. */
    var faces: String
        get() = prefs.getString("faces", "").orEmpty()
        set(v) { prefs.edit().putString("faces", v).apply() }

    /** The drawn face each profile wears on this TV, by its id: see DrawnFaces. Whoever has none shows the letter of their name. */
    private val faced = mutableStateOf(app.aurora.silo.look.DrawnFaces.read(prefs.getString("drawn", null)))
    val drawn: Map<String, String> get() = faced.value
    fun draw(profileId: String, face: String?) {
        val now = app.aurora.silo.look.DrawnFaces.write(drawn, profileId, face)
        faced.value = app.aurora.silo.look.DrawnFaces.read(now); prefs.edit().putString("drawn", now).apply()
    }

    /** When this television asks who is watching: one of [Door.choices], the same for everyone. */
    private val asked = mutableStateOf(prefs.getString("ask_who", null) ?: Door.BREAK)
    var askWho: String
        get() = asked.value
        set(v) { asked.value = v; prefs.edit().putString("ask_who", v).apply() }

    fun load(profileId: String?) {
        profile = profileId ?: "none"
        all.forEach { it.reload() }
    }

    private inner class Pref<T : Any>(private val default: T, private val saved: String? = null) : ReadWriteProperty<Settings, T> {
        private val state = mutableStateOf(default)
        private var name = ""
        init { all += this }

        operator fun provideDelegate(thisRef: Settings, property: KProperty<*>): Pref<T> { name = saved ?: property.name; reload(); return this }

        @Suppress("UNCHECKED_CAST")
        fun reload() {
            if (name.isEmpty()) return
            val k = "$profile.$name"
            state.value = when (default) {
                is Boolean -> prefs.getBoolean(k, default)
                is Int -> prefs.getInt(k, default)
                else -> prefs.getString(k, default as String) ?: default
            } as T
        }

        override fun getValue(thisRef: Settings, property: KProperty<*>): T = state.value
        override fun setValue(thisRef: Settings, property: KProperty<*>, value: T) {
            state.value = value
            val k = "$profile.$name"
            prefs.edit().apply {
                when (value) { is Boolean -> putBoolean(k, value); is Int -> putInt(k, value); else -> putString(k, value.toString()) }
            }.apply()
        }
    }
}
