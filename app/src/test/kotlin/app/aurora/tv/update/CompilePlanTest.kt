package app.aurora.tv.update

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class CompilePlanTest {
    @get:Rule val dir = TemporaryFolder()
    private fun apk(vararg files: Pair<String, ByteArray>): File = dir.newFile().also { f ->
        ZipOutputStream(f.outputStream()).use { z -> files.forEach { (n, b) -> z.putNextEntry(ZipEntry(n)); z.write(b); z.closeEntry() } }
    }
    private val list = "pro\u0000010\u0000the list".toByteArray()

    @Test fun theListIsTakenFromTheAppAsItStandsThere() {
        val app = apk("classes.dex" to ByteArray(9), "assets/dexopt/baseline.prof" to list, "assets/dexopt/baseline.profm" to byteArrayOf(1, 2))
        for (sdk in 28..30) {
            val got = LinkedHashMap<String, ByteArray>()
            ZipInputStream(CompilePlan.of(app, sdk)!!.inputStream()).use { z -> while (true) { val e = z.nextEntry ?: break; got[e.name] = z.readBytes() } }
            assertEquals(listOf("primary.prof", "primary.profm"), got.keys.toList())
            assertArrayEquals(list, got["primary.prof"])
        }
    }

    @Test fun whereTheSystemOrTheAppHasNoneTheUpdateGoesAlone() {
        val app = apk("assets/dexopt/baseline.prof" to list)
        assertNull(CompilePlan.of(app, 27)); assertNull(CompilePlan.of(app, 31))
        assertNull(CompilePlan.of(apk("classes.dex" to ByteArray(9)), 28))
        assertNull(CompilePlan.of(apk("assets/dexopt/baseline.prof" to "pro\u0000015\u0000x".toByteArray()), 28))
        assertNull(CompilePlan.of(dir.newFile(), 28))
    }
}
