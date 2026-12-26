package app.aurora.silo.offline

import app.aurora.silo.Account
import app.aurora.silo.AudioPassthrough
import app.aurora.silo.ClientCapabilities
import app.aurora.silo.ClientInfo
import app.aurora.silo.DeviceContext
import app.aurora.silo.DeviceProfile
import app.aurora.silo.HdrDetails
import app.aurora.silo.InMemorySessionStore
import app.aurora.silo.Item
import app.aurora.silo.discover.KidsLevel
import app.aurora.silo.OutputContext
import app.aurora.silo.PlaybackContext
import app.aurora.silo.Profile
import app.aurora.silo.SiloClient
import app.aurora.silo.SiloException
import app.aurora.silo.Version
import app.aurora.silo.VideoDecode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.io.files.Path
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import mockwebserver3.SocketEffect
import okhttp3.OkHttpClient
import okhttp3.ResponseBody.Companion.asResponseBody
import okio.Buffer
import okio.ForwardingSource
import okio.buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Collections

/**
 * Downloads against a small Silo of their own, over real sockets: what the server says, what lands
 * on disk and what goes back up. The real client sits between them.
 */
class OfflineLibraryTest {
    @get:Rule val tmp = TemporaryFolder()
    private val server = MockWebServer()
    private val store = InMemorySessionStore("aurora-test")
    /** Runs once in the middle of a file, inside the network code, a moment before it reads the socket. */
    @Volatile private var midRead: (() -> Unit)? = null
    private val http = OkHttpClient.Builder().addInterceptor { chain ->
        val res = chain.proceed(chain.request())
        if (!chain.request().url.encodedPath.endsWith("/file")) return@addInterceptor res
        val source = object : ForwardingSource(res.body.source()) {
            var got = 0L
            override fun read(sink: Buffer, byteCount: Long): Long {
                if (got > 500_000) midRead?.let { midRead = null; it() }
                return super.read(sink, byteCount).also { got += it }
            }
        }
        res.newBuilder().body(source.buffer().asResponseBody(res.body.contentType(), res.body.contentLength())).build()
    }.build()
    private val client = SiloClient(store, ClientInfo("Phone", platform = "android", version = "test"), http)
    private val root get() = File(tmp.root, "offline_downloads")

    /** The video: 3 MB that no gzip shrinks. */
    private val film = ByteArray(3_000_000).also { java.util.Random(7).nextBytes(it) }
    private val seen: MutableList<String> = Collections.synchronizedList(mutableListOf())
    private val bodies: MutableList<String> = Collections.synchronizedList(mutableListOf())

    // The server's state, changed by each test.
    @Volatile private var converts = false
    private var status = Collections.synchronizedMap(linkedMapOf<String, String>())
    @Volatile private var cutAt: Int? = null
    @Volatile private var token = "AT1"
    @Volatile private var expired = false
    @Volatile private var fileCode = 0
    @Volatile private var tag = "\"v1\""
    @Volatile private var slow = false
    @Volatile private var codec = "h264"
    @Volatile private var createCode = 0
    @Volatile private var dropCreate = false
    @Volatile private var syncCode = 200
    @Volatile private var prepareCode = 0

    // The phone's state.
    @Volatile private var net = Net.Free
    @Volatile private var free = 50_000_000_000L
    @Volatile private var opens = true
    private var starts = 0
    private val host = object : OfflineHost {
        override fun start() { starts++ }
        override fun net() = this@OfflineLibraryTest.net
        override fun freeBytes() = free
        override fun device() = phone
        override suspend fun opens(path: String) = opens
        override val carrier get() = this@OfflineLibraryTest.carrier
    }
    /** Set for a phone whose system moves the files, as an iPhone's does. */
    private var carrier: TestCarrier? = null
    private val phone = DeviceProfile(
        ClientCapabilities("exact", "exact", listOf("h264", "hevc"), listOf("h264", "hevc"), listOf("aac", "ac3"), listOf("mp4", "mkv"), "1080p", false, HdrDetails(),
            videoDecode = listOf(VideoDecode("h264", bitDepths = listOf(8), maxWidth = 1920, maxHeight = 1088), VideoDecode("hevc", bitDepths = listOf(8, 10), maxWidth = 1920, maxHeight = 1088))),
        PlaybackContext(appVersion = "test", device = DeviceContext("android"), output = OutputContext(HdrDetails(), AudioPassthrough()), deliveries = emptyMap()),
    )
    private fun library() = OfflineLibrary(client, store, Path(root.path), host, pace = OfflineLibrary.Pace(poll = 20, slowPoll = 40, retry = listOf(5, 5, 5)), pieceOf = { 1_000_000 })

    private fun json(body: String, code: Int = 200) = MockResponse.Builder().code(code).addHeader("Content-Type", "application/json").body(body).build()
    private fun problem(code: Int, type: String, detail: String = "No.") = json("""{"type":"https://silo/problems/$type","title":"$type","detail":"$detail","status":$code}""", code)
    private fun entry(id: String): String {
        val ep = id.startsWith("e")
        return """{"id":"dl-$id","content_id":"${if (ep) "s1" else id}",${if (ep) "\"episode_id\":\"$id\"," else ""}"media_file_id":"42","file_size":${film.size},"status":"${status[id]}","quality":"original","effective_quality":"original","delivery_format":"original","revision":1,"created_at":"2026-01-02T03:04:05.000Z"${if (status[id] == "preparing") ",\"preparation\":{\"state\":\"running\",\"progress\":0.42}" else ""}}"""
    }

    @Before fun up() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.url.encodedPath.removePrefix("/api/v2")
                seen += "${request.method} $path" + (request.headers["Range"]?.let { " $it" } ?: "") + (request.headers["X-Profile-Id"]?.takeIf { it != "p1" }?.let { " as $it" } ?: "")
                request.body?.utf8()?.takeIf { it.isNotEmpty() }?.let { bodies += it }
                if (path == "/auth/refresh") { token = "AT2"; return json("""{"access_token":"AT2","refresh_token":"RT2"}""") }
                if (request.headers["Authorization"] != "Bearer $token") return problem(401, "invalid_token")
                if (path == "/capabilities/downloads") return json("""{"state":"available","allowed":true,"enabled":true,"quality_presets":["original","5mbps","2mbps"],"quality_options":[{"preset":"original"},{"preset":"5mbps","bitrate_kbps":5000,"max_height":1080}],"transcode_enabled":$converts,"transcode_user_allowed":$converts,"season_download":true,"bulk_quality":true,"batch_version":true,"prepare_again":true,"revoked_removes_local":true}""")
                if (path == "/sync/progress") return if (syncCode == 200) json("""{"items":[{"index":0,"status":"success"}],"summary":{"total":1,"succeeded":1,"failed":0}}""") else problem(syncCode, "x")
                if (path == "/downloads" && request.method == "GET") return json("""{"items":[${synchronized(status) { status.keys.joinToString(",") { entry(it) } }}],"page":{"has_more":false}}""")
                if (path == "/downloads") {
                    if (createCode != 0) return problem(createCode, if (createCode == 429) "rate_limited" else "permission_denied", "Downloads are off for you.")
                    val b = bodies.last()
                    val first = if (converts) "preparing" else "ready"
                    if ("\"series\":true" in b) {
                        if (request.url.queryParameter("cursor") == null) { status["e1"] = first; return json("""{"batch_id":"b","items":[${entry("e1")}],"skipped":[],"page":{"has_more":true,"next_cursor":"2"}}""", 202) }
                        status["e2"] = first
                        return json("""{"batch_id":"b","items":[${entry("e2")}],"skipped":[{"episode_id":"e3","reason":"no_file"}],"page":{"has_more":false}}""", 202)
                    }
                    val id = Regex("\"episode_id\":\"([^\"]+)\"").find(b)?.groupValues?.get(1) ?: Regex("\"content_id\":\"([^\"]+)\"").find(b)!!.groupValues[1]
                    status[id] = first
                    if (dropCreate) { dropCreate = false; return MockResponse.Builder().onResponseStart(SocketEffect.CloseSocket()).build() }
                    return json("""{"items":[${entry(id)}],"skipped":[],"page":{"has_more":false}}""", 202)
                }
                val id = path.removePrefix("/downloads/dl-").substringBefore('/')
                val st = status[id] ?: return problem(404, "not_found")
                return when (val rest = path.substringAfter("/dl-$id", "")) {
                    "" -> when (request.method) {
                        "DELETE" -> { status.remove(id); MockResponse.Builder().code(204).build() }
                        else -> json(entry(id))
                    }
                    "/prepare" -> if (prepareCode != 0) problem(prepareCode, "invalid_token") else { expired = false; status[id] = "preparing"; json(entry(id)) }
                    "/manifest" -> json(manifest(id))
                    "/artwork/poster" -> MockResponse.Builder().body("poster").build()
                    "/subtitles/external:0" -> MockResponse.Builder().body("1\n00:00:01,000 --> 00:00:02,000\nHello\n").build()
                    "/file" -> video(request, st)
                    else -> problem(404, rest)
                }
            }
        }
        server.start()
        store.server = server.url("/").toString().trimEnd('/')
        store.accessToken = "AT1"; store.refreshToken = "RT1"
        store.account = Account(id = "a1", username = "someone")
        store.profile = Profile("p1", "Sam")
    }

    private fun manifest(id: String): String {
        val ep = id.startsWith("e")
        return """{"download_id":"dl-$id","content_id":"${if (ep) "s1" else id}","type":"${if (ep) "episode" else "movie"}","revision":1,"delivery_format":"original","media_file_id":"42","file_size":${film.size},
            "title":"${if (ep) "Episode ${id.drop(1)}" else "The Long Film"}","year":2020,${if (ep) "\"series_id\":\"s1\",\"series_title\":\"Lowtide\",\"season_number\":1,\"episode_number\":${id.drop(1)}," else ""}
            "artwork_urls":{"poster":"/api/v2/downloads/dl-$id/artwork/poster","logo":"/api/v2/downloads/dl-$id/artwork/logo"},"container":"matroska,webm","codec_video":"$codec","codec_audio":"aac","resolution":"1080p","hdr":false,
            "duration_seconds":100,"chapters":[{"index":0,"title":"One","start_seconds":0,"end_seconds":30}],"marker_segments":[{"kind":"intro","start_seconds":5,"end_seconds":20}],
            "subtitles":[{"language":"en","format":"srt","forced":false,"hearing_impaired":true,"external":true,"fetch_url":"/api/v2/downloads/dl-$id/subtitles/external:0"}],
            "integrity":{"expected_bytes":${film.size}}}"""
    }

    private fun video(request: RecordedRequest, st: String): MockResponse {
        if (expired) return problem(409, "prepared_file_expired")
        if (st == "revoked" || st == "preparing") return problem(409, "conflict")
        if (fileCode != 0) return problem(fileCode, "x")
        val (from, last) = request.headers["Range"]!!.removePrefix("bytes=").split("-").let { (a, b) -> a.toInt() to (b.toIntOrNull() ?: (film.size - 1)) }
        val whole = request.headers["If-Range"].let { it != null && it != tag }
        val start = if (whole) 0 else from
        val end = if (whole) film.size else last + 1
        val part = Buffer().write(film, start, end - start)
        val b = MockResponse.Builder().code(if (whole) 200 else 206).addHeader("ETag", tag)
        if (!whole) b.addHeader("Content-Range", "bytes $start-${end - 1}/${film.size}")
        val cut = cutAt
        if (cut != null && start < cut) {
            // Says the whole length, sends a part and hangs up.
            cutAt = null
            b.body(Buffer().write(film, start, cut - start)).setHeader("Content-Length", (film.size - start).toString())
            b.onResponseEnd(SocketEffect.ShutdownConnection)
        } else b.body(part)
        if (slow) b.throttleBody(200_000, 100, java.util.concurrent.TimeUnit.MILLISECONDS)
        return b.build()
    }

    @After fun down() { runCatching { server.close() } }

    private fun saved(l: OfflineLibrary, d: LocalDownload) = File(l.folder(d).toString(), d.media!!)
    private val m1 = Item("m1", title = "The Long Film", year = 2020)
    private fun run(block: suspend kotlinx.coroutines.CoroutineScope.() -> Unit) = runBlocking { withTimeout(20_000) { block() } }

    @Test fun aFilmComesOverWholeWithItsDetails() = run {
        val l = library()
        l.capability()
        l.add(m1, null, "original")
        assertEquals(Stage.Queued, l.mine().single().stage)
        assertEquals("the host is asked to run", 1, starts)
        assertEquals(Outcome.Finished, l.work())
        val d = l.mine().single()
        assertEquals(Stage.Done, d.stage)
        assertArrayEquals(film, saved(l, d).readBytes())
        assertTrue("the server hears it arrived", d.told && bodies.any { "\"completed\"" in it })
        val play = l.open("m1")!!
        assertEquals("Hello", File(play.subtitles.single().path).readLines()[2])
        assertEquals("intro", play.started.playing.markerSegments.single().kind)
        assertNotNull(l.picture(d, "poster"))
        assertNull("a picture the server lacks is no fault", l.picture(d, "logo"))
        assertTrue("sent with what this phone plays", bodies.first { "content_id" in it }.let { "codecs_video" in it && "\"expected_revision\":0" in it })
    }

    /** The certificate is kept with the file, so a child's screen can judge it with no server in reach. */
    @Test fun theAgeRatingStaysWithTheDownload() = run {
        val l = library()
        l.add(m1.copy(contentRating = "PG", genres = listOf("Family")), null, "original")
        val d = l.mine().single()
        assertTrue(OfflineRules.suits(d, KidsLevel.Kids)); assertFalse(OfflineRules.suits(d, KidsLevel.Little))
        l.work(); val done = library().mine().single()
        assertEquals("the file's own list of details takes nothing away", "PG", done.rated?.rating); assertTrue(OfflineRules.suits(done, KidsLevel.Kids))
    }

    /** What was kept before certificates were: unknown, so it does not pass, until the server is asked once. */
    @Test fun anOldDownloadIsUnknownUntilTheServerSays() = run {
        val l = library(); l.add(m1, null, "original"); l.work()
        assertFalse("unknown counts as not allowed", OfflineRules.suits(l.mine().single(), KidsLevel.Older))
        assertEquals(setOf("m1"), l.unrated())
        net = Net.None; l.rate { throw AssertionError("no connection, no question") }
        net = Net.Free; var asked = 0
        repeat(2) { l.rate { id -> asked++; Item(id, contentRating = "U") } }
        assertEquals(1, asked); assertTrue(l.unrated().isEmpty())
        assertTrue("it is written down", OfflineRules.suits(library().mine().single(), KidsLevel.Little))
    }

    /** The rule of the lists, for a file: an episode goes by its own certificate, then by its series'. */
    @Test fun anEpisodeGoesByItsSeries() {
        val e = LocalDownload("k", "x", Owner("s", "a", "p"), contentId = "s1", episodeId = "e1", title = "One")
        fun ok(own: Rated?, series: Rated?, level: KidsLevel = KidsLevel.Kids) = OfflineRules.suits(e.copy(rated = own, seriesRated = series), level)
        assertFalse(ok(null, null)); assertTrue(ok(null, Rated("TV-Y"))); assertFalse(ok(null, Rated("TV-MA")))
        assertFalse("its own certificate comes first", ok(Rated("TV-MA"), Rated("TV-Y")))
        assertFalse(ok(null, Rated("TV-Y", genres = listOf("Horror")))); assertTrue(ok(Rated(), Rated(genres = listOf("Family"))))
        assertFalse(ok(null, Rated(genres = listOf("Drama"))))
    }

    @Test fun aCutConnectionGoesOnFromTheLastByte() = run {
        val l = library(); l.add(m1, null, "original")
        cutAt = 1_000_000
        l.work()
        val d = l.mine().single()
        assertEquals(Stage.Done, d.stage)
        assertArrayEquals(film, saved(l, d).readBytes())
        val ranges = seen.filter { "/file" in it }.map { it.substringAfter("bytes=").removeSuffix("-").toInt() }
        assertEquals(2, ranges.size)
        assertEquals(0, ranges[0]); assertTrue("asked for the rest only, from ${ranges[1]}", ranges[1] in 1..1_000_000)
    }

    @Test fun aChangedFileIsNeverJoinedToTheOldOne() = run {
        val l = library(); l.add(m1, null, "original")
        slow = true
        val job = launch(Dispatchers.IO) { l.work() }
        l.live.first { it.isNotEmpty() }
        job.cancelAndJoin()
        slow = false; tag = "\"v2\""
        l.work()
        assertArrayEquals(film, saved(l, l.mine().single()).readBytes())
    }

    @Test fun anExpiredSignInIsRenewedMidway() = run {
        val l = library(); l.add(m1, null, "original")
        cutAt = 500_000
        token = "AT-gone"
        l.work()
        assertEquals(Stage.Done, l.mine().single().stage)
        assertTrue(seen.any { "/auth/refresh" in it })
    }

    @Test fun pauseStopsAtOnceAndResumeGoesOn() = run {
        val l = library(); l.add(m1, null, "original")
        slow = true
        val job = async(Dispatchers.IO) { l.work() }
        l.live.first { it.isNotEmpty() }
        val key = l.mine().single().key
        l.pause(listOf(key))
        assertEquals(Outcome.Finished, job.await())
        val half = l.mine().single()
        assertEquals(Stage.Paused, half.stage)
        val at = saved(l, half).length()
        assertTrue(at in 1 until film.size)
        slow = false
        l.resume(listOf(key)); l.work()
        assertArrayEquals(film, saved(l, l.mine().single()).readBytes())
        assertTrue(seen.last { "/file" in it }.endsWith("bytes=$at-"))
    }

    @Test fun aRestartedAppGoesOn() = run {
        val l = library(); l.add(m1, null, "original")
        slow = true
        val job = launch(Dispatchers.IO) { l.work() }
        l.live.first { it.isNotEmpty() }
        job.cancelAndJoin(); slow = false
        val next = library()
        assertEquals(Stage.Queued, next.mine().single().stage)
        next.work()
        assertArrayEquals(film, saved(next, next.mine().single()).readBytes())
    }

    @Test fun pausedInTheMiddleOfAReadItRests() = run {
        val l = library(); l.add(m1, null, "original")
        val key = l.mine().single().key
        midRead = { runBlocking { l.pause(listOf(key)) } }
        assertEquals(Outcome.Finished, l.work())
        assertEquals(Stage.Paused, l.mine().single().stage)
        l.resume(listOf(key))
        assertEquals(Outcome.Finished, l.work())
        assertArrayEquals(film, saved(l, l.mine().single()).readBytes())
    }

    @Test fun deletedInTheMiddleOfAReadItIsGone() = run {
        val l = library(); l.add(m1, null, "original")
        val key = l.mine().single().key
        midRead = { runBlocking { l.remove(listOf(key)) } }
        assertEquals(Outcome.Finished, l.work())
        assertTrue(l.mine().isEmpty())
        assertFalse(File(root, key).exists())
    }

    @Test fun wifiOnlyWaitsForWifi() = run {
        val l = library(); l.add(m1, null, "original")
        net = Net.Metered
        assertEquals(Outcome.NeedsNetwork, l.work())
        assertEquals("Waiting for Wi-Fi", OfflineRules.line(l.mine().single()))
        l.choose { it.copy(wifiOnly = false) }
        assertEquals(Outcome.Finished, l.work())
        assertEquals(Stage.Done, l.mine().single().stage)
    }

    @Test fun wifiOnlyChosenOnMobileDataStopsTheFileOnItsWay() = run {
        val l = library(); l.choose { it.copy(wifiOnly = false) }; l.add(m1, null, "original")
        net = Net.Metered; slow = true
        val job = async(Dispatchers.IO) { l.work() }
        l.live.first { it.isNotEmpty() }
        val asked = starts
        l.choose { it.copy(wifiOnly = true) }
        assertEquals("Waiting for Wi-Fi", OfflineRules.line(l.mine().single()))
        assertEquals("the job waits for Wi-Fi from here on", asked + 1, starts)
        assertEquals(Outcome.NeedsNetwork, job.await())
        val at = saved(l, l.mine().single()).length()
        assertTrue("$at", at in 1 until film.size)
        net = Net.Free; slow = false
        l.work()
        assertArrayEquals(film, saved(l, l.mine().single()).readBytes())
        assertTrue("the bytes stayed", seen.last { "/file" in it }.endsWith("bytes=$at-"))
    }

    @Test fun nobodyWaitsForWifiOnceItIsThere() = run {
        val l = library(); l.add(m1, null, "original"); l.add(Item("m2", title = "Another"), null, "original")
        net = Net.Metered; l.work()
        assertEquals(listOf(Why.Wifi, Why.Wifi), l.mine().map { it.why })
        net = Net.Free; slow = true
        val job = launch(Dispatchers.IO) { l.work() }
        l.live.first { it.isNotEmpty() }
        assertTrue(l.mine().map { OfflineRules.line(it) }.toString(), l.mine().any { OfflineRules.line(it) == "Waiting its turn" })
        job.cancelAndJoin()
    }

    @Test fun aFullPhoneSaysSoAndGoesOnOnceThereIsRoom() = run {
        val l = library(); l.add(m1, null, "original")
        free = 1_000_000
        assertEquals(Outcome.Finished, l.work())
        assertTrue(OfflineRules.line(l.mine().single()).startsWith("Not enough free space"))
        assertFalse(seen.any { "/file" in it })
        free = 50_000_000_000
        l.resume(l.mine().map { it.key }); l.work()
        assertEquals(Stage.Done, l.mine().single().stage)
    }

    @Test fun aFileTheServerMakesIsWaitedFor() = run {
        converts = true
        val l = library(); l.capability(); l.add(m1, null, "5mbps")
        assertEquals(Stage.Preparing, l.mine().single().stage)
        val job = async(Dispatchers.IO) { l.work() }
        l.book.first { it.items.single().made != null }
        assertEquals("Your server is making this file: 42%", OfflineRules.line(l.mine().single()))
        status["m1"] = "ready"
        job.await()
        assertEquals(Stage.Done, l.mine().single().stage)
    }

    @Test fun aPreparedFileCleanedUpIsMadeAgain() = run {
        val l = library(); l.add(m1, null, "original")
        expired = true
        val job = async(Dispatchers.IO) { l.work() }
        l.book.first { it.items.single().stage == Stage.Preparing }
        status["m1"] = "ready"
        job.await()
        assertEquals(Stage.Done, l.mine().single().stage)
        assertTrue(seen.any { it == "POST /downloads/dl-m1/prepare" })
    }

    @Test fun aSignInThatEndedIsNoReasonToDeleteTheDownload() = run {
        val l = library(); l.add(m1, null, "original")
        expired = true; prepareCode = 401
        l.work()
        assertEquals("Sign in again to go on", OfflineRules.line(l.mine().single()))
        prepareCode = 0; status["m1"] = "ready"; expired = false
        l.resume(l.mine().map { it.key }); l.work()
        assertEquals(Stage.Done, l.mine().single().stage)
    }

    @Test fun aSeasonComesPageByPageAndSaysWhatIsMissing() = run {
        val l = library(); l.capability()
        val eps = listOf(1, 2, 3).map { Item("e$it", type = "episode", title = "Episode $it", seriesId = "s1", seasonNumber = 1, episodeNumber = it) }
        val said = l.addSeason(Item("s1", type = "series", title = "Lowtide"), 1, eps, "original")
        assertEquals("1 episode was left out: your server has no file for it.", said)
        assertEquals(listOf("S1:E1", "S1:E2"), l.mine().map { it.episodeLabel })
        l.work()
        assertTrue(l.mine().all { it.stage == Stage.Done })
        val one = l.find("e1")!!
        assertEquals("e2", l.after(one)!!.itemId)
        assertNull(l.after(l.find("e2")!!))
        assertEquals("Lowtide", l.open("e1")!!.started.watch.seriesTitle)
    }

    @Test fun aLostAnswerIsReadFromTheListAndNotAskedAgain() = run {
        val l = library()
        dropCreate = true
        l.add(m1, null, "original")
        assertEquals("dl-m1", l.mine().single().entryId)
        assertEquals("one ask only", 1, seen.count { it.startsWith("POST /downloads") && it.endsWith("/downloads") })
    }

    @Test fun aRefusalIsToldInTheServersWords() = run {
        val l = library(); createCode = 403
        val e = runCatching { l.add(m1, null, "original") }.exceptionOrNull() as SiloException
        assertEquals("Downloads are off for you.", e.message)
        assertTrue(l.mine().isEmpty())
    }

    @Test fun aFileThisPhoneCannotPlayIsNotFetched() = run {
        codec = "av1"
        val l = library(); l.add(m1, null, "original"); l.work()
        val d = l.mine().single()
        assertEquals(Stage.Failed, d.stage)
        assertTrue(d.problem!!, d.problem!!.startsWith("This device cannot play AV1 video"))
        assertFalse(seen.any { "/file" in it })
    }

    @Test fun aFileThatDoesNotOpenIsNotCalledDownloaded() = run {
        opens = false
        val l = library(); l.add(m1, null, "original"); l.work()
        assertEquals(Stage.Failed, l.mine().single().stage)
        opens = true
        l.resume(l.mine().map { it.key }); l.work()
        assertEquals(Stage.Done, l.mine().single().stage)
    }

    @Test fun aTitleTakenBackLeavesThePhoneAndIsConfirmed() = run {
        val l = library(); l.capability(); l.add(m1, null, "original"); l.work()
        val folder = File(l.folder(l.mine().single()).toString())
        assertTrue(folder.exists())
        status["m1"] = "revoked"
        l.sync()
        assertTrue(l.mine().isEmpty()); assertFalse(folder.exists())
        assertTrue(seen.contains("DELETE /downloads/dl-m1"))
    }

    @Test fun aDeleteWithNoConnectionReachesTheServerLater() = run {
        val l = library(); l.add(m1, null, "original"); l.work()
        net = Net.None
        l.remove(l.mine().map { it.key })
        assertTrue(l.mine().isEmpty()); assertFalse(seen.any { it.startsWith("DELETE") })
        val next = library()
        net = Net.Free
        next.sync()
        assertTrue(seen.contains("DELETE /downloads/dl-m1"))
        assertTrue(next.book.value.farewells.isEmpty())
    }

    /** A folder in the way of the new book stands in for a phone with no byte left: the write fails the same way. */
    @Test fun aPhoneWithNoRoomForTheBookStillPausesAndDeletes() = run {
        val l = library(); l.add(m1, null, "original"); l.work()
        val key = l.mine().single().key
        val block = File(root, "book.json.new").apply { mkdirs() }; File(block, "x").writeText("x")
        l.pause(listOf(key)); l.resume(listOf(key)); l.choose { it.copy(deleteWatched = true) }
        net = Net.None
        l.remove(listOf(key))
        assertTrue("it left the list", l.mine().isEmpty())
        assertFalse("its file is gone, so there is room", File(root, key).exists())
        // The app ends here: the old book still names the film.
        val next = library()
        assertTrue("a title with no file does not come back", next.mine().isEmpty())
        assertEquals("the server still hears of it", 1, next.book.value.farewells.size)
        // The app goes on: the next change writes everything down.
        block.deleteRecursively()
        l.choose { it }
        val later = library()
        assertTrue(later.mine().isEmpty()); assertTrue(later.book.value.settings.deleteWatched)
    }

    @Test fun whatWasWatchedOfflineGoesUpBeforeAnythingComesDown() = run {
        val l = library(); l.add(m1, null, "original"); l.work()
        val key = l.mine().single().key
        net = Net.None
        l.watched(key, 30.0, 100.0); l.watched(key, 40.0, 100.0)
        assertEquals("only the last place waits", 1, l.book.value.events.size)
        assertEquals(40.0, l.open("m1")!!.started.playerStartSeconds, 0.0)
        val next = library(); net = Net.Free; seen.clear()
        next.sync()
        assertEquals("POST /sync/progress", seen.first())
        assertTrue(bodies.last { "position_ms" in it }.contains("\"position_ms\":40000"))
        assertTrue(next.book.value.events.isEmpty())
    }

    @Test fun aWatchedPlaceStaysUntilTheServerTakesIt() = run {
        val l = library(); l.add(m1, null, "original"); l.work()
        syncCode = 503
        l.watched(l.mine().single().key, 30.0, 100.0)
        assertEquals(1, l.book.value.events.size)
        syncCode = 200; l.sync()
        assertTrue(l.book.value.events.isEmpty())
    }

    @Test fun aWatchedFilmStartsOverAndGoesWhenAsked() = run {
        val l = library(); l.add(m1, null, "original"); l.work()
        val key = l.mine().single().key
        l.watched(key, 95.0, 100.0)
        assertTrue(l.mine().single().watched)
        assertEquals(0.0, l.open("m1")!!.started.playerStartSeconds, 0.0)
        l.closed(key); assertEquals("off by default", 1, l.mine().size)
        l.choose { it.copy(deleteWatched = true) }
        l.closed(key); assertTrue(l.mine().isEmpty())
    }

    @Test fun eachProfileSeesItsOwnAndItsDownloadGoesOnAfterASwitch() = run {
        val l = library(); l.add(m1, null, "original")
        store.profile = Profile("kid", "Kid", isChild = true)
        assertTrue(l.mine().isEmpty())
        assertNull(l.open("m1"))
        l.work()
        assertFalse("the calls name the owner", seen.any { "/file" in it && "as kid" in it })
        store.profile = Profile("p1", "Sam")
        assertEquals(Stage.Done, l.mine().single().stage)
    }

    @Test fun signingOutTakesTheFilesAlong() = run {
        val l = library(); l.add(m1, null, "original"); l.work()
        l.removeAccount()
        assertTrue(l.book.value.items.isEmpty())
        assertEquals(listOf("book.json"), root.list()!!.toList())
        assertTrue(seen.contains("DELETE /downloads/dl-m1"))
    }

    @Test fun theNextAccountDoesNotFindTheLastOnesFiles() = run {
        val l = library(); l.add(m1, null, "original"); l.work()
        store.account = Account(id = "a2"); store.profile = Profile("p9", "Other")
        l.sync()
        assertTrue(l.book.value.items.isEmpty())
        assertEquals(listOf("book.json"), root.list()!!.toList())
    }

    @Test fun theSameServerAtANewAddressKeepsTheDownloads() = run {
        val l = library(); l.add(m1, null, "original"); l.work()
        val d = l.mine().single(); val file = saved(l, d); val old = store.server
        val new = server.url("/").toString().trimEnd('/').replace("localhost", "127.0.0.1").let { if (it == old) it.replace("127.0.0.1", "localhost") else it }
        l.movedTo(new)
        assertEquals(new, store.server); assertEquals(listOf(new), l.mine().map { it.owner.server })
        l.sync()
        assertEquals("nothing was taken for another account's", listOf(d.key), l.mine().map { it.key })
        assertArrayEquals(film, file.readBytes())
    }

    @Test fun aServerThatStaysAwayLeavesTheDownloadWaiting() = run {
        val l = library(); l.add(m1, null, "original")
        fileCode = 503
        assertEquals(Outcome.NeedsNetwork, l.work())
        assertEquals(Why.Server, l.mine().single().why)
        fileCode = 0
        l.work()
        assertEquals(Stage.Done, l.mine().single().stage)
    }

    @Test fun aLimitWaitsAndGoesOn() = run {
        val l = library(); l.add(m1, null, "original")
        fileCode = 429
        val job = async(Dispatchers.IO) { l.work() }
        l.book.first { it.items.single().why == Why.Limit }
        fileCode = 0
        job.await()
        assertEquals(Stage.Done, l.mine().single().stage)
    }

    @Test fun theRulesPickAndName() {
        val on = DownloadCapability(enabled = true, allowed = true, presets = listOf("original", "10mbps", "5mbps"), options = listOf(QualityOption("5mbps", 5000, 1080)), transcodeEnabled = true, transcodeAllowed = true)
        val off = on.copy(transcodeEnabled = false)
        assertEquals("5mbps", OfflineRules.preset(on, "auto"))
        assertEquals("original", OfflineRules.preset(off, "auto"))
        assertEquals("original", OfflineRules.preset(off, "10mbps"))
        assertEquals(listOf("original"), OfflineRules.offered(off))
        assertEquals("5 Mbps · up to 1080p", OfflineRules.presetName("5mbps", on))
        assertFalse(on.copy(presets = emptyList()).usable)
        assertEquals("3.4 GB", OfflineRules.size(3_400_000_000)); assertEquals("820 MB", OfflineRules.size(820_400_000))
        assertNull(OfflineRules.misfit("h264", "aac", "1080p", false, phone))
        assertEquals("This device cannot play HEVC in 4K", OfflineRules.misfit("h265", "aac", "2160p", false, phone))
        assertEquals("This device cannot play TRUEHD sound", OfflineRules.misfit("hevc", "truehd", "1080p", false, phone))
        assertNull("an unknown file is given its chance", OfflineRules.misfit("", "", "", false, phone))
        val l = library()
        assertNotNull(l.misfit(Version("1", codecVideo = "av1"), "original", off))
        assertNull("the server makes a copy that plays", l.misfit(Version("1", codecVideo = "av1"), "original", on))
        assertEquals("mkv", OfflineRules.extension("matroska,webm")); assertEquals("mp4", OfflineRules.extension("mov,mp4,m4a,3gp,3g2,mj2"))
    }

    // ---------- a phone whose system moves the files ----------

    /** Stands in for the iPhone's system: takes requests, asks the server when told to, and leaves the bytes where it was told. */
    private class TestCarrier : Carrier {
        val held = java.util.concurrent.ConcurrentHashMap<Piece, Pair<app.aurora.silo.SiloRequest, Path>>()
        val taken: MutableList<Piece> = Collections.synchronizedList(mutableListOf())
        /** False keeps every piece on its way until [bring]. */
        @Volatile var quick = true
        override val landings = kotlinx.coroutines.channels.Channel<Landing>(kotlinx.coroutines.channels.Channel.UNLIMITED)
        override val counts = kotlinx.coroutines.flow.MutableStateFlow<Map<Piece, Long>>(emptyMap())
        /** A copy in one go: Kotlin's own toSet and toList count first, and fail when the last piece ends in between. */
        private fun now() = java.util.ArrayList(held.keys)
        override suspend fun moving(): Set<Piece> = now().toSet()
        override fun carry(piece: Piece, request: app.aurora.silo.SiloRequest, to: Path) {
            taken += piece; held[piece] = request to to
            if (quick) kotlin.concurrent.thread { bring(piece) }
        }
        // As on an iPhone, where one queue does both: a piece is reported before the stop, or not at all.
        // A trip ends once and only its own piece: a slow answer to an earlier one says nothing about the next with the same bytes.
        @Synchronized private fun end(p: Piece, trip: Any?, l: Landing?) { if (trip != null && held[p] === trip) { held.remove(p); if (l != null) landings.trySend(l) } }
        /** Runs once, a moment before the next stop takes effect. */
        @Volatile var beforeStop: (() -> Unit)? = null
        override suspend fun stop(key: String): Unit = synchronized(this) { beforeStop?.let { beforeStop = null; it() }; now().filter { it.key == key }.forEach { held.remove(it) } }
        /** One piece makes its trip. [heard] false: the app was closed and learns nothing. */
        fun bring(p: Piece, heard: Boolean = true) {
            val trip = held[p] ?: return
            val (req, to) = trip
            val c = java.net.URI(req.url).toURL().openConnection() as java.net.HttpURLConnection
            req.headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            val code = c.responseCode
            val body = (if (code < 400) c.inputStream else c.errorStream)?.readBytes() ?: ByteArray(0)
            if (code < 300) File("$to.tmp").apply { writeBytes(body) }.renameTo(File(to.toString()))
            end(p, trip, if (!heard) null else Landing(p, code, c.getHeaderField("ETag"), c.getHeaderField("Content-Range")?.substringAfterLast('/')?.toLongOrNull(), if (code < 300) "" else body.decodeToString()))
        }
        fun lose(p: Piece) = end(p, held[p], Landing(p, 0))
        fun pieces() = now().sortedBy { it.from }
    }

    private fun carried(quick: Boolean = true) = TestCarrier().also { it.quick = quick; carrier = it }
    private suspend fun until(what: String, ok: () -> Boolean) { runCatching { withTimeout(8_000) { while (!ok()) delay(5) } }.onFailure { throw AssertionError("never came: $what") } }
    private fun asked() = seen.filter { "/file" in it }.map { it.substringAfter("bytes=") }

    @Test fun theSystemBringsAFilmInPieces() = run {
        carried()
        val l = library(); l.add(m1, null, "original")
        assertEquals(Outcome.Finished, l.work())
        val d = l.mine().single()
        assertEquals(Stage.Done, d.stage); assertTrue(d.told)
        assertArrayEquals(film, saved(l, d).readBytes())
        assertEquals(setOf("0-999999", "1000000-1999999", "2000000-2999999"), asked().toSet())
        assertEquals("no piece is left behind", emptyList<String>(), File(root, d.key).list()!!.filter { it.startsWith("part") })
        assertNotNull(l.open("m1"))
    }

    @Test fun piecesLandInAnyOrder() = run {
        val c = carried(quick = false)
        val l = library(); l.add(m1, null, "original")
        val job = launch(Dispatchers.IO) { l.work() }
        until("all pieces are on their way at once") { c.held.size == 3 }
        c.bring(c.pieces()[2])
        until("the last third counts") { l.mine().single().done == 1_000_000L }
        assertEquals(Stage.Transferring, l.mine().single().stage)
        c.bring(c.pieces()[1]); c.bring(c.pieces()[0])
        job.join()
        assertArrayEquals(film, saved(l, l.mine().single()).readBytes())
        assertEquals("each piece was asked for once", 3, c.taken.size)
    }

    @Test fun whatLandedWithTheAppClosedIsFound() = run {
        val c = carried(quick = false)
        val l = library(); l.add(m1, null, "original")
        val job = launch(Dispatchers.IO) { l.work() }
        until("all pieces are on their way") { c.held.size == 3 }
        job.cancelAndJoin()
        c.pieces().take(2).forEach { c.bring(it, heard = false) }
        val next = library()
        val again = launch(Dispatchers.IO) { next.work() }
        until("two thirds are found") { next.mine().single().let { File(root, it.key + "/" + it.media).length() } == 2_000_000L || c.taken.size > 3 }
        assertEquals("nothing is asked for twice", 3, c.taken.size)
        c.bring(c.pieces().single())
        again.join()
        assertArrayEquals(film, saved(next, next.mine().single()).readBytes())
    }

    @Test fun allOfItLandedWithTheAppClosed() = run {
        val c = carried(quick = false)
        val l = library(); l.add(m1, null, "original")
        val job = launch(Dispatchers.IO) { l.work() }
        until("all pieces are on their way") { c.held.size == 3 }
        job.cancelAndJoin()
        c.pieces().reversed().forEach { c.bring(it, heard = false) }
        val next = library()
        next.work()
        assertEquals(Stage.Done, next.mine().single().stage)
        assertArrayEquals(film, saved(next, next.mine().single()).readBytes())
        assertEquals(3, c.taken.size)
    }

    @Test fun pauseTakesThePiecesBackAndResumeAsksForTheRest() = run {
        val c = carried(quick = false)
        val l = library(); l.add(m1, null, "original")
        val key = l.mine().single().key
        val job = launch(Dispatchers.IO) { l.work() }
        until("all pieces are on their way") { c.held.size == 3 }
        c.bring(c.pieces()[0])
        until("a third is here") { l.mine().single().done == 1_000_000L }
        l.pause(listOf(key))
        assertTrue(c.held.isEmpty()); assertEquals(Stage.Paused, l.mine().single().stage)
        job.join()
        c.quick = true; seen.clear()
        l.resume(listOf(key)); l.work()
        assertArrayEquals(film, saved(l, l.mine().single()).readBytes())
        assertEquals(setOf("1000000-1999999", "2000000-2999999"), asked().toSet())
    }

    @Test fun aSignInThatRanOutOnTheWayIsRenewed() = run {
        val c = carried(quick = false)
        val l = library(); l.add(m1, null, "original")
        val job = launch(Dispatchers.IO) { l.work() }
        until("all pieces are on their way") { c.held.size == 3 }
        c.bring(c.pieces()[0])
        token = "AT-later"; c.quick = true
        c.pieces().forEach { c.bring(it) }
        job.join()
        assertEquals("AT2", store.accessToken)
        assertArrayEquals(film, saved(l, l.mine().single()).readBytes())
        assertEquals("the first piece stayed", 1, asked().count { it == "0-999999" })
    }

    @Test fun aPieceStillBeingWrittenIsLeftAlone() = run {
        val c = carried(quick = false)
        val l = library(); l.add(m1, null, "original")
        val key = l.mine().single().key
        val job = launch(Dispatchers.IO) { l.work() }
        until("all pieces are on their way") { c.held.size == 3 }
        val half = File(File(root, key), "part-0.tmp").apply { writeBytes(ByteArray(10)) }
        delay(200) // several looks of the library at the folder
        assertTrue("not taken for a piece", half.exists())
        c.pieces().forEach { c.bring(it) }
        job.join()
        assertArrayEquals(film, saved(l, l.mine().single()).readBytes())
        assertEquals("each piece was asked for once", 3, c.taken.size)
    }

    @Test fun piecesOfAChangedFileAreNotJoined() = run {
        val c = carried(quick = false)
        val l = library(); l.add(m1, null, "original")
        val job = launch(Dispatchers.IO) { l.work() }
        until("all pieces are on their way") { c.held.size == 3 }
        c.bring(c.pieces()[0])
        until("a third is here") { l.mine().single().done == 1_000_000L }
        tag = "\"v2\""; c.quick = true
        c.bring(c.pieces()[0])
        job.join()
        assertArrayEquals(film, saved(l, l.mine().single()).readBytes())
        assertEquals("from the start again", 2, asked().count { it == "0-999999" })
        assertEquals("\"v2\"", l.mine().single().tag)
    }

    @Test fun theSystemHoldsPiecesForWifiAndTheSettingLetsThemGo() = run {
        val c = carried(quick = false)
        net = Net.Metered
        val l = library(); l.add(m1, null, "original")
        val job = launch(Dispatchers.IO) { l.work() }
        until("handed over with the app in view, for later") { c.held.size == 3 }
        assertTrue(c.pieces().all { it.wifiOnly })
        until("and it says why it waits") { OfflineRules.line(l.mine().single()) == "Waiting for Wi-Fi" }
        c.quick = true
        l.choose { it.copy(wifiOnly = false) }
        job.join()
        assertEquals(Stage.Done, l.mine().single().stage)
        assertTrue(c.taken.drop(3).all { !it.wifiOnly })
    }

    @Test fun aPieceTheSystemGaveUpOnIsHandedOverAgain() = run {
        val c = carried(quick = false)
        val l = library(); l.add(m1, null, "original")
        val job = launch(Dispatchers.IO) { l.work() }
        until("all pieces are on their way") { c.held.size == 3 }
        c.quick = true
        c.pieces().let { p -> c.lose(p[1]); c.bring(p[0]); c.bring(p[2]) }
        job.join()
        assertArrayEquals(film, saved(l, l.mine().single()).readBytes())
        assertEquals(1, asked().count { it == "1000000-1999999" })
    }

    @Test fun aSeasonGoesOverAtOnce() = run {
        val c = carried(quick = false)
        val l = library()
        l.capability()
        l.addSeason(Item("s1", type = "series", title = "Lowtide"), 1, emptyList(), "original")
        val job = launch(Dispatchers.IO) { l.work() }
        until("both episodes are on their way") { c.held.size == 6 }
        c.quick = true; c.pieces().forEach { c.bring(it) }
        job.join()
        assertEquals(2, l.mine().count { it.stage == Stage.Done })
        l.mine().forEach { assertArrayEquals(film, saved(l, it).readBytes()) }
    }

    @Test fun aSeasonThatDoesNotFitStopsAtTheOneThatDoes() = run {
        val c = carried(quick = false)
        free = OfflineRules.KEEP_FREE + 4_000_000
        val l = library()
        l.addSeason(Item("s1", type = "series", title = "Lowtide"), 1, emptyList(), "original")
        val job = launch(Dispatchers.IO) { l.work() }
        until("the second says why it waits") { l.mine().any { it.why == Why.Space } }
        assertEquals("only one is on its way", 3, c.held.size)
        c.quick = true; c.pieces().forEach { c.bring(it) }
        job.join()
        assertEquals(1, l.mine().count { it.stage == Stage.Done })
    }

    @Test fun aTitleDeletedOnItsWayLeavesNothing() = run {
        val c = carried(quick = false)
        val l = library(); l.add(m1, null, "original")
        val key = l.mine().single().key
        val job = launch(Dispatchers.IO) { l.work() }
        until("all pieces are on their way") { c.held.size == 3 }
        l.remove(listOf(key))
        job.join()
        assertTrue(c.held.isEmpty()); assertFalse(File(root, key).exists()); assertTrue(seen.contains("DELETE /downloads/dl-m1"))
    }

    @Test fun aFileTheServerMakesIsHandedOverOnceReady() = run {
        converts = true
        carried()
        val l = library(); l.capability(); l.add(m1, null, "5mbps")
        val job = launch(Dispatchers.IO) { l.work() }
        until("it says how far the server is") { l.mine().single().made == 0.42 }
        status["m1"] = "ready"
        job.join()
        assertEquals(Stage.Done, l.mine().single().stage)
    }

    @Test fun aPreparedFileCleanedUpIsMadeAgainForTheSystemToo() = run {
        carried(); expired = true
        val l = library(); l.add(m1, null, "original")
        val job = launch(Dispatchers.IO) { l.work() }
        until("asked for again") { l.mine().single().stage == Stage.Preparing }
        status["m1"] = "ready"
        job.join()
        assertEquals(Stage.Done, l.mine().single().stage)
        assertEquals("three refusals, asked for once", 1, seen.count { it == "POST /downloads/dl-m1/prepare" })
    }

    @Test fun aRefusalThatCameJustBeforeTheStopDoesNotCountAgain() = run {
        val c = carried(quick = false)
        val l = library(); l.add(m1, null, "original")
        val job = launch(Dispatchers.IO) { l.work() }
        until("all pieces are on their way") { c.held.size == 3 }
        val (one, two) = c.pieces()
        token = "AT-later"
        seen.clear()
        c.beforeStop = { c.quick = true; c.bring(two) }
        c.bring(one)
        job.join()
        assertArrayEquals(film, saved(l, l.mine().single()).readBytes())
        assertEquals("one sign-in ran out, so it was renewed by one question and its repeat", 2, seen.count { "/manifest" in it })
    }

    @Test fun aKindOfFileThisPhoneDoesNotOpenIsNotFetched() {
        assertNull(OfflineRules.misfit("matroska,webm", phone))
        val iphone = phone.copy(capabilities = phone.capabilities.copy(containers = listOf("mp4", "m4v", "mov")))
        assertEquals("This device cannot open MKV files", OfflineRules.misfit("matroska,webm", iphone))
        assertNull(OfflineRules.misfit("mov,mp4,m4a,3gp,3g2,mj2", iphone))
        assertNull("one that does not say", OfflineRules.misfit("", iphone))
    }

    @Test fun aSizeIsHeldAgainstTheRoomThereIs() {
        assertEquals(null, OfflineRules.short(5, 10)); assertEquals(2L, OfflineRules.short(12, 10)); assertEquals("nobody knows it", null, OfflineRules.short(null, 0))
        val sizes = listOf<Pair<String, Long?>>("original" to 60L, "10mbps" to 9L, "2mbps" to 2L)
        assertEquals("the wish fits", "original", OfflineRules.fitting(sizes, 100, "original"))
        assertEquals("else the best that does", "10mbps", OfflineRules.fitting(sizes, 20, "original"))
        assertEquals("a smaller wish stays", "2mbps", OfflineRules.fitting(sizes, 100, "2mbps"))
        assertEquals("nothing fits", null, OfflineRules.fitting(sizes, 1, "original"))
        assertEquals("an unknown size may be tried", "original", OfflineRules.fitting(listOf("original" to null), 1, "original"))
    }
}
