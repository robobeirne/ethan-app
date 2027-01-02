package app.aurora.tv.player

import android.app.Application
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.datasource.ByteArrayDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.extractor.DefaultExtractorInput
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.mkv.MatroskaExtractor
import app.aurora.stream.ChunkedSource
import app.aurora.stream.IndexGone
import app.aurora.stream.IndexShelf
import app.aurora.stream.KeptFilm
import app.aurora.stream.KeptSource
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 0.54: a film's index is cut down on the way to the player, and kept on the device for the next time. Read by the player's own Matroska reader. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class IndexKeepTest {
    @get:Rule val tmp = TemporaryFolder()

    // ---- a small Matroska file: the beginning, the film, and the index at the far end
    private fun hex(s: String) = s.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    private fun be(v: Long, n: Int) = ByteArray(n) { i -> (v shr (8 * (n - 1 - i))).toByte() }
    private fun el(id: String, body: ByteArray): ByteArray = hex(id) + byteArrayOf(1) + be(body.size.toLong(), 7) + body
    private fun num(id: String, v: Long) = el(id, be(v, 4))
    private fun small(id: String, body: ByteArray) = hex(id) + byteArrayOf((0x80 or body.size).toByte()) + body
    private fun all(parts: Iterable<ByteArray>) = java.io.ByteArrayOutputStream().also { o -> parts.forEach(o::write) }.toByteArray()

    private class Film(val bytes: ByteArray, val index: Int, val clusters: List<Int>)
    /** [seconds] of film, one place a second for the picture and [lines] of subtitles beside each. */
    private fun film(seconds: Int = 60, lines: Int = 20, weight: Int = 40_000, seed: Int = 1): Film {
        val top = el("1A45DFA3", el("4282", "matroska".toByteArray()) + num("4287", 4) + num("4285", 2))
        val info = el("1549A966", num("2AD7B1", 1_000_000) + el("4489", be(java.lang.Double.doubleToLongBits(seconds * 1000.0), 8)))
        val tracks = el("1654AE6B", el("AE", num("D7", 1) + num("73C5", 1) + num("83", 1) + el("86", "V_VP8".toByteArray()) + el("E0", num("B0", 640) + num("BA", 360))) +
            el("AE", num("D7", 2) + num("73C5", 2) + num("83", 2) + el("86", "A_AC3".toByteArray()) + el("E1", el("B5", be(java.lang.Float.floatToIntBits(48_000f).toLong(), 4)) + num("9F", 2))) +
            el("AE", num("D7", 3) + num("73C5", 3) + num("83", 17) + el("86", "S_TEXT/UTF8".toByteArray())))
        val noise = java.util.Random(seed.toLong())
        fun head(indexAt: Long) = el("114D9B74", el("4DBB", el("53AB", hex("1C53BB6B")) + num("53AC", indexAt)))
        val before = head(0).size + info.size + tracks.size
        val clusters = (0 until seconds).map { s -> el("1F43B675", num("E7", s * 1000L) + el("A3", byteArrayOf(0x81.toByte(), 0, 0, 0x80.toByte()) + ByteArray(weight).also(noise::nextBytes))) }
        val places = clusters.runningFold(before.toLong()) { a, c -> a + c.size }
        val cues = el("1C53BB6B", all((0 until seconds).flatMap { s ->
            fun entry(t: Long, ms: Long) = small("BB", small("B3", be(ms, 4)) + small("B7", small("F7", byteArrayOf(t.toByte())) + small("F1", be(places[s], 5))))
            listOf(entry(1, s * 1000L)) + (1..lines).map { entry(3, s * 1000L + it) }
        }))
        val body = head(places.last()) + info + tracks + all(clusters) + cues
        val start = top.size + 4 + 8
        return Film(top + hex("18538067") + byteArrayOf(1) + be(body.size.toLong(), 7) + body, start + places.last().toInt(), places.dropLast(1).map { start + it.toInt() })
    }

    // ---- the player's way through a file up to the first picture
    private class Net(var film: ByteArray) : DataSource.Factory {
        val asked = ArrayList<Long>(); var bytes = 0L
        override fun createDataSource(): DataSource { val inner = ByteArrayDataSource(film); return object : DataSource by inner {
            override fun open(s: DataSpec): Long { asked += s.position; return inner.open(s) }
            override fun read(b: ByteArray, o: Int, n: Int): Int = inner.read(b, o, minOf(n, 1_400)).also { if (it > 0) bytes += it }
        } }
    }
    private class Seen { val formats = LinkedHashMap<Int, Format>(); var map: SeekMap? = null; var ready = false }
    private val uri = Uri.parse("https://films.test/one")
    private fun spec(at: Long) = DataSpec.Builder().setUri(uri).setPosition(at).build()

    private fun open(net: Net, film: KeptFilm?, key: String? = "one", startMs: Long = 30_000, again: Boolean = false): Seen {
        if (!again) film?.begin(uri, key, startMs)
        val source = ChunkedSource.Factory(if (film == null) net else KeptSource.Factory(net, film)).createDataSource()
        val seen = Seen(); val x = MatroskaExtractor(androidx.media3.extractor.text.DefaultSubtitleParserFactory())
        x.init(object : androidx.media3.extractor.ExtractorOutput {
            override fun track(id: Int, type: Int) = object : androidx.media3.extractor.TrackOutput {
                private val bin = ByteArray(8192)
                override fun format(f: Format) { seen.formats[id] = f }
                override fun sampleData(i: androidx.media3.common.DataReader, n: Int, end: Boolean, part: Int) = i.read(bin, 0, minOf(n, bin.size))
                override fun sampleData(d: androidx.media3.common.util.ParsableByteArray, n: Int, part: Int) { d.skipBytes(n) }
                override fun sampleMetadata(t: Long, f: Int, s: Int, o: Int, c: androidx.media3.extractor.TrackOutput.CryptoData?) {}
            }
            override fun endTracks() { seen.ready = true }
            override fun seekMap(m: SeekMap) { seen.map = m }
        })
        var at = 0L; val to = PositionHolder()
        while (true) {
            val left = source.open(spec(at))
            val input = DefaultExtractorInput(source, at, if (left == C.LENGTH_UNSET.toLong()) left else at + left)
            var r = Extractor.RESULT_CONTINUE
            while (r == Extractor.RESULT_CONTINUE && !(seen.ready && seen.map != null && seen.formats.size == 3)) r = x.read(input, to)
            source.close()
            if (r != Extractor.RESULT_SEEK) break
            at = to.position
        }
        // The tracks are known: the player goes to the place to start and shows a picture from there.
        source.open(spec(seen.map!!.getSeekPoints(startMs * 1000).first.position))
        val b = ByteArray(20_000); var got = 0; while (got < b.size) { val n = source.read(b, got, b.size - got); if (n < 0) break; got += n }
        film?.shown(); source.close()
        return seen
    }
    private fun kept(shelf: IndexShelf?, said: MutableList<String> = ArrayList()) = KeptFilm(shelf, { said += it }) { it() }
    private fun points(s: Seen, seconds: Int = 60) = (0..seconds * 4).map { s.map!!.getSeekPoints(it * 250_000L).let { p -> Triple(p.first.timeUs, p.first.position, p.second.position) } }

    @Test fun theCutIndexLeadsToTheSamePlaces() {
        val f = film(); val plain = open(Net(f.bytes), null); val cut = open(Net(f.bytes), kept(null))
        assertEquals(points(plain), points(cut)); assertEquals(plain.formats.values.map { it.sampleMimeType }, cut.formats.values.map { it.sampleMimeType })
        assertEquals("the start is where that second stands", f.clusters[30].toLong(), cut.map!!.getSeekPoints(30_000_000).first.position)
    }

    @Test fun aReturnAsksTheServerOnceAndOnlyForTheFilm() {
        val f = film(); val shelf = IndexShelf(tmp.newFolder())
        val first = Net(f.bytes); val a = open(first, kept(shelf))
        assertTrue("a first start asks for the beginning, the index and the place: ${first.asked}", first.asked.size >= 3)
        val back = Net(f.bytes); val b = open(back, kept(shelf))
        assertEquals(listOf(f.clusters[30].toLong()), back.asked)
        assertEquals(points(a), points(b))
        // Left at another second: the same.
        val later = Net(f.bytes); open(later, kept(shelf), startMs = 45_000); assertEquals(listOf(f.clusters[45].toLong()), later.asked)
        // From the top: what follows the kept beginning comes from the server, and nothing twice.
        val top = Net(f.bytes); open(top, kept(shelf), startMs = 0); assertTrue("${top.asked}", top.asked.size <= 1)
    }

    @Test fun everyByteOfAKeptFilmIsTheFilms() {
        val f = film(); val shelf = IndexShelf(tmp.newFolder()); open(Net(f.bytes), kept(shelf))
        val k = kept(shelf); k.begin(uri, "one", 0); val net = Net(f.bytes); val s = KeptSource(net.createDataSource(), k)
        s.open(spec(0)); val b = ByteArray(f.index); var n = 0; while (n < b.size) n += s.read(b, n, b.size - n)
        assertArrayEquals(f.bytes.copyOf(f.index), b); assertEquals("one request, from where the kept part ends", 1, net.asked.size)
    }

    @Test fun aChangedFileIsReadAfresh() {
        val shelf = IndexShelf(tmp.newFolder()); val said = ArrayList<String>(); open(Net(film().bytes), kept(shelf))
        val other = film(seconds = 70, seed = 2); val net = Net(other.bytes); val k = kept(shelf, said)
        val e = runCatching { open(net, k) }.exceptionOrNull()
        assertTrue("$e", generateSequence(e) { it.cause }.any { it is IndexGone }); assertTrue(k.onKept)
        k.forget(); assertFalse(k.onKept)
        val s = open(net, k, again = true); assertEquals(other.clusters[30].toLong(), s.map!!.getSeekPoints(30_000_000).first.position)
        // And this one is kept in its place.
        val back = Net(other.bytes); open(back, kept(shelf)); assertEquals(1, back.asked.size)
    }

    /** 0.57: the index of the next episode, read while this one's credits run. No player and no decoder takes part. */
    @Test fun theNextFilmFindsItsIndexOnTheDevice() {
        val f = film(); val shelf = IndexShelf(tmp.newFolder()); val ahead = Net(f.bytes); val said = ArrayList<String>()
        val warm = app.aurora.stream.WarmIndex(org.robolectric.RuntimeEnvironment.getApplication(), shelf, ahead) { said += it }
        assertTrue("$said", kotlinx.coroutines.runBlocking { warm.read(uri, "one") })
        assertTrue("the film itself stays on the server: ${ahead.bytes} of ${f.bytes.size}", ahead.bytes < f.bytes.size / 4)
        // The beginning and the index, and no third question. Left to itself the reader goes back into the film and reads until it is closed: more on a slow day.
        assertEquals("the server is asked twice", listOf(0L, f.index.toLong()), ahead.asked)
        val sizes = (1..4).map { Net(f.bytes).also { n -> assertTrue(kotlinx.coroutines.runBlocking { app.aurora.stream.WarmIndex(org.robolectric.RuntimeEnvironment.getApplication(), IndexShelf(tmp.newFolder()), n).read(uri, "one") }) }.bytes }
        assertEquals("and each time the same is read: $sizes", setOf(ahead.bytes), sizes.toSet())
        val net = Net(f.bytes); val seen = open(net, kept(shelf), startMs = 0)
        assertEquals(points(open(Net(f.bytes), null)), points(seen)); assertTrue("the index is not asked for again: ${net.asked}", net.asked.none { it >= f.index })
        val before = ahead.asked.size; assertTrue(kotlinx.coroutines.runBlocking { warm.read(uri, "one") }); assertEquals("read once", before, ahead.asked.size)
        assertFalse("what does not read is no fault", kotlinx.coroutines.runBlocking { app.aurora.stream.WarmIndex(org.robolectric.RuntimeEnvironment.getApplication(), shelf, Net(ByteArray(5_000))) { said += it }.read(uri, "two") })
        assertNull(shelf.read("two"))
    }

    @Test fun incognitoLeavesNothing() {
        val dir = tmp.newFolder(); val shelf = IndexShelf(dir); open(Net(film().bytes), kept(shelf), key = null)
        assertEquals(0, dir.list()!!.size)
    }

    @Test fun aStreamWhichIsNotTheFileIsLeftAlone() {
        val f = film(); val net = Net(f.bytes); val k = kept(IndexShelf(tmp.newFolder())); k.begin(null, null, 0)
        val s = KeptSource(net.createDataSource(), k); s.open(spec(f.index.toLong())); val b = ByteArray(5_000); var n = 0; while (n < b.size) n += s.read(b, n, b.size - n)
        assertArrayEquals(f.bytes.copyOfRange(f.index, f.index + 5_000), b)
    }

    @Test fun aDamagedShelfIsNoShelf() {
        val dir = tmp.newFolder(); val shelf = IndexShelf(dir); open(Net(film().bytes), kept(shelf)); assertNotNull(shelf.read("one"))
        dir.listFiles()!!.single().let { f -> f.writeBytes(f.readBytes().copyOf(200)) }
        assertNull(shelf.read("one")); assertEquals("it is gone", 0, dir.list()!!.size)
    }

    @Test fun theShelfStaysUnderItsLimits() {
        val dir = tmp.newFolder(); val shelf = IndexShelf(dir); val noise = java.util.Random(3)
        fun index(mb: Double) = app.aurora.stream.KeptIndex(1L shl 34, listOf(app.aurora.stream.Stretch(0, ByteArray((mb * 1024 * 1024).toInt()).also(noise::nextBytes))))
        assertFalse("over 3 MB for one film", shelf.write("big", index(3.1)))
        repeat(40) { i -> assertTrue(shelf.write("f$i", index(2.9))); dir.listFiles()!!.maxByOrNull { it.lastModified() }; Thread.sleep(3) }
        assertTrue(dir.listFiles()!!.sumOf { it.length() } <= IndexShelf.ALL)
        assertNotNull("the newest stays", shelf.read("f39")); assertNull("the oldest went", shelf.read("f0"))
    }

    /** A long film with every subtitle line in its index: about 2.9 MB, as on the server which prompted this. */
    @Test fun aHeavyIndexIsReadFaster() {
        val f = film(seconds = 5_400, lines = 24, weight = 200); val mb = (f.bytes.size - f.index) / 1e6
        fun ms(work: () -> Unit): Double { repeat(3) { work() }; return (1..5).map { val t = System.nanoTime(); work(); (System.nanoTime() - t) / 1e6 }.sorted()[2] }
        val before = ms { open(Net(f.bytes), null) }; val cut = ms { open(Net(f.bytes), kept(null)) }
        val shelf = IndexShelf(tmp.newFolder()); open(Net(f.bytes), kept(shelf)); val size = tmp.root.walk().filter { it.isFile }.sumOf { it.length() }
        val back = ms { open(Net(f.bytes), kept(shelf)) }
        println("INDEX %.1f MB: before %.0f ms, cut %.0f ms, kept %.0f ms, %d KB on the device".format(mb, before, cut, back, size / 1024))
        assertEquals(points(open(Net(f.bytes), null), 5_400), points(open(Net(f.bytes), kept(shelf)), 5_400))
        assertTrue("cut $cut ms, before $before ms", cut < before)
    }
}
