package app.aurora.silo.titles

import app.aurora.silo.Trickplay
import app.aurora.silo.TrickplaySheet
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BarcodeTest {
    /** A film of [count] thumbnails on sheets of ten by ten, as Silo makes them. */
    private fun trick(count: Int, width: Int = 320, height: Int = 180, columns: Int = 10, rows: Int = 10) =
        Trickplay(10_000, width, height, columns, rows, count, List((count + columns * rows - 1) / (columns * rows)) { TrickplaySheet(it, "sheet-$it.jpg") })

    /** The colour the thumbnail numbered [i] is painted in: each its own. */
    private fun paint(i: Int) = ((i * 37) % 256 shl 16) or ((i * 11) % 256 shl 8) or ((255 - i) and 255)

    /** One sheet as a device would read it, [by] times smaller, each tile in one flat colour. */
    private fun sheet(t: Trickplay, index: Int, by: Int, rowsThere: Int = t.rows): SheetPixels {
        val w = t.width * t.columns / by; val h = t.height * rowsThere / by
        val px = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) px[y * w + x] = 0xFF000000.toInt() or paint(index * t.columns * t.rows + (y * by / t.height) * t.columns + x * by / t.width)
        return SheetPixels(w, h, px)
    }

    @Test fun aBandIsFourLettersAndReadsBackTheSame() {
        val code = Barcode(IntArray(160) { paint(it) })
        val text = code.text()
        assertEquals(640, text.length)
        assertEquals(code, Barcode.of(text))
        assertTrue("letters a file line can hold", text.all { it.isLetterOrDigit() || it == '-' || it == '_' })
    }

    @Test fun nonsenseIsNoBarcode() {
        assertNull(Barcode.of(""))
        assertNull(Barcode.of("AAAA"))
        assertNull("a letter outside the alphabet", Barcode.of("AAA*".repeat(20)))
        assertNull("half a band", Barcode.of("A".repeat(81)))
        assertNull("more bands than are ever made", Barcode.of("A".repeat(4 * 161)))
    }

    @Test fun aLongFilmGivesOneHundredAndSixtyBandsEvenlyThroughIt() = runBlocking {
        val t = trick(720) // two hours, a picture every ten seconds
        assertEquals(8, BarcodeMaker.shrink(t))
        val read = mutableListOf<Int>()
        val code = BarcodeMaker.make(t) { s, by -> read += s.index; sheet(t, s.index, by) }!!
        assertEquals(160, code.size)
        assertEquals("every sheet once, in the film's order", (0..7).toList(), read)
        // Band b shows the thumbnail in the middle of its stretch of the film.
        for (b in 0 until 160) assertEquals("band $b", paint(((b + 0.5) * 720 / 160).toInt()), code.bands[b])
    }

    @Test fun aShortEpisodeGivesABandForEachPicture() = runBlocking {
        val t = trick(132)
        val code = BarcodeMaker.make(t) { s, by -> sheet(t, s.index, by) }!!
        assertEquals(132, code.size)
        assertEquals(0xFF000000.toInt() or paint(0), 0xFF000000.toInt() or code.bands.first()); assertEquals(paint(131), code.bands.last())
    }

    @Test fun smallThumbnailsAreReadLessShrunk() {
        assertEquals(4, BarcodeMaker.shrink(trick(100, width = 160, height = 90)))
        assertEquals(1, BarcodeMaker.shrink(trick(100, width = 48, height = 27)))
        assertEquals(8, BarcodeMaker.shrink(trick(100, width = 480, height = 270)))
    }

    @Test fun aSheetReadAtAnotherSizeThanAskedStillFindsItsTiles() = runBlocking {
        val t = trick(300)
        // The decoder was asked for an eighth and gave a quarter: tiles are found by proportion.
        val code = BarcodeMaker.make(t) { s, _ -> sheet(t, s.index, 4) }!!
        for (b in 0 until 160) assertEquals(paint(((b + 0.5) * 300 / 160).toInt()), code.bands[b])
    }

    @Test fun aLastSheetCutShortAtItsFootIsRead() = runBlocking {
        val t = trick(230)
        // The third sheet holds thirty pictures: three rows, not ten.
        val code = BarcodeMaker.make(t) { s, by -> sheet(t, s.index, by, if (s.index == 2) 3 else 10) }!!
        assertEquals(paint(229), code.bands.last())
    }

    @Test fun aSheetThatCannotBeReadGivesNoBarcode() = runBlocking {
        val t = trick(720)
        assertNull(BarcodeMaker.make(t) { s, by -> if (s.index == 5) null else sheet(t, s.index, by) })
        assertNull("a sheet the server does not list", BarcodeMaker.make(t.copy(sheets = t.sheets.drop(1))) { s, by -> sheet(t, s.index, by) })
    }

    @Test fun nothingIsMadeOfAFileTooShortOrOfNonsense() = runBlocking {
        assertNull(BarcodeMaker.make(trick(5)) { _, _ -> error("not asked") })
        assertNull(BarcodeMaker.make(trick(100).copy(columns = 0)) { _, _ -> error("not asked") })
        assertNull("sheets with nothing in them", BarcodeMaker.make(trick(100)) { _, _ -> SheetPixels(0, 0, IntArray(0)) })
        assertNull("fewer pixels than it says", BarcodeMaker.make(trick(100)) { _, _ -> SheetPixels(400, 225, IntArray(10)) })
    }

    @Test fun aTileIsTheMeanOfItsPixels() {
        val t = trick(100, width = 16, height = 16, columns = 2, rows = 1)
        val px = IntArray(32 * 16) { i -> if (i % 32 < 16) (if ((i / 32) % 2 == 0) 0xFF0000 else 0x0000FF) else 0x00FF00 }
        val left = BarcodeMaker.average(SheetPixels(32, 16, px), t, BarcodeMaker.Tile(0, 0, 0))
        assertEquals("half red rows and half blue rows", 0x7F007F, left)
        assertEquals(0x00FF00, BarcodeMaker.average(SheetPixels(32, 16, px), t, BarcodeMaker.Tile(1, 1, 0)))
        assertEquals("a row the sheet does not have", -1, BarcodeMaker.average(SheetPixels(32, 16, px), t, BarcodeMaker.Tile(2, 0, 1)))
    }

    /**
     * What a barcode costs: a two-hour film is eight sheets of 3200 by 1800, read at an eighth. Only the sum over the
     * pixels is timed here; TV and phone time the unpacking of a real sheet in tests of their own.
     */
    @Test fun theCostOfATwoHourFilm() = runBlocking {
        val t = trick(720)
        val by = BarcodeMaker.shrink(t)
        val sheets = List(8) { sheet(t, it, by) }
        var held = 0; var most = 0; var bytes = 0L
        repeat(3) { BarcodeMaker.make(t) { s, _ -> sheets[s.index] } } // warm
        val from = System.nanoTime()
        val code = BarcodeMaker.make(t) { s, _ ->
            // One sheet at a time: the maker asks for the next only when it has done with the one before.
            held++; most = maxOf(most, held); bytes = maxOf(bytes, sheets[s.index].argb.size * 4L)
            sheets[s.index].also { held-- }
        }
        val ms = (System.nanoTime() - from) / 1e6
        println("BARCODE-COST silo: 160 bands from 8 sheets of ${sheets[0].width}x${sheets[0].height}: ${"%.2f".format(ms)} ms, ${bytes / 1024} KB a sheet in memory, ${code!!.text().length} bytes kept")
        assertEquals(1, most)
        assertTrue("a sheet at an eighth is well under a megabyte: $bytes", bytes < 512 * 1024)
        assertTrue("the sum is quick: $ms ms", ms < 500)
        assertEquals(640, code.text().length)
    }

    @Test fun aDeviceKeepsEachFilmsBarcodeOnce() = runBlocking {
        val shelf = Shelf()
        val a = Barcode(IntArray(160) { paint(it) }); val b = Barcode(IntArray(40) { paint(it * 3) })
        val first = Barcodes(shelf)
        assertNull(first.of("m1"))
        first.keep("m1", a); first.keep("m2", b)
        assertEquals(2, first.kept.value)
        val again = Barcodes(shelf)
        assertEquals(a, again.of("m1")); assertEquals(b, again.of("m2")); assertNull(again.of("m3"))
        assertTrue("about 650 bytes a film: ${shelf.t!!.length}", shelf.t!!.length < 900)
        var made = 0
        assertEquals("kept already: not made again", a, again.ensure("m1") { made++; b })
        assertEquals(b, again.ensure("m3") { made++; b }); assertEquals(1, made)
        assertNull("nothing to be had is not kept", again.ensure("m4") { null }); assertNull(again.of("m4"))
    }

    @Test fun aBrokenFileOrAnOddNameHarmsNothing() = runBlocking {
        val shelf = Shelf().apply { t = "rubbish\nm1|short\n|AAAA\nm2|${Barcode(IntArray(8) { 0x102030 }).text()}\n" }
        val books = Barcodes(shelf)
        assertNull(books.of("m1")); assertNotNull(books.of("m2"))
        books.keep("a|b", Barcode(IntArray(8)) ); assertNull(books.of("a|b"))
    }

    @Test fun theShelfLetsTheOldestGoWhenItIsFull() = runBlocking {
        val shelf = Shelf(); val books = Barcodes(shelf)
        val code = Barcode(IntArray(8) { 0x445566 })
        repeat(Barcodes.MOST + 1) { books.keep("m$it", code) }
        assertNull(books.of("m0")); assertNotNull(books.of("m${Barcodes.MOST}"))
        assertTrue(shelf.t!!.lines().size <= Barcodes.MOST)
    }

    @Test fun theDemoBarcodeIsTheSameEachTimeAndLooksLikeAFilm() {
        val a = Barcode.demo("m0")
        assertEquals(a, Barcode.demo("m0")); assertNotEquals(a, Barcode.demo("m1"))
        assertEquals(160, a.size)
        fun light(c: Int) = (c shr 16 and 255) + (c shr 8 and 255) + (c and 255)
        assertTrue("it ends in dark credits", light(a.bands.last()) < 200)
        assertTrue("and has more than a handful of colours", a.bands.toSet().size > 40)
        assertFalse(a.bands.any { it < 0 || it > 0xFFFFFF })
    }
}
