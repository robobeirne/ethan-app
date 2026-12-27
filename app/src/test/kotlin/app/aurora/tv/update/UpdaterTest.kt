package app.aurora.tv.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdaterTest {
    private fun rel(tag: String, apk: Boolean = true, draft: Boolean = false, pre: Boolean = false) =
        Release(tag, draft = draft, prerelease = pre, assets = if (apk) listOf(ReleaseAsset("aurora-$tag.apk", "https://x/$tag.apk")) else emptyList())

    @Test fun comparesNumerically() {
        assertTrue(Updater.compare("0.10.0", "0.9.2") > 0)
        assertTrue(Updater.compare("1.0", "1.0.0") == 0)
        assertTrue(Updater.compare("0.3.0", "0.3.1") < 0)
        assertTrue(Updater.compare("0.3.0-beta", "0.2.9") > 0)
    }

    @Test fun picksNewestUsableRelease() {
        val list = listOf(rel("v0.2.0"), rel("v0.5.0", draft = true), rel("v0.4.0", pre = true), rel("v0.3.1"), rel("v0.3.2", apk = false))
        val c = Updater.pick(list, "0.3.0")
        assertTrue(c is UpdateCheck.Available)
        assertEquals("0.3.1", (c as UpdateCheck.Available).release.version)
        assertEquals(UpdateCheck.Current, Updater.pick(list, "0.3.1"))
        assertTrue(Updater.pick(emptyList(), "0.3.0") is UpdateCheck.Failed)
    }

    private val h = "a".repeat(64)

    @Test fun readsBareAndListedChecksums() {
        assertEquals(h, Updater.parseChecksum("$h\n", "aurora-0.6.0.apk"))
        assertEquals(h, Updater.parseChecksum("${"b".repeat(64)}  other.apk\n${h.uppercase()}  aurora-0.6.0.apk\n", "aurora-0.6.0.apk"))
        assertEquals(h, Updater.parseChecksum("$h *aurora-0.6.0.apk", "aurora-0.6.0.apk"))
        assertEquals(null, Updater.parseChecksum("$h  other.apk", "aurora-0.6.0.apk"))
        assertEquals(null, Updater.parseChecksum("not a hash", "aurora-0.6.0.apk"))
        assertEquals(null, Updater.parseChecksum("", "aurora-0.6.0.apk"))
    }

    @Test fun takesTheTvApkNotThePhoneApk() {
        // GitHub may list the phone file first: the updater still takes the TV file and its checksum.
        val r = Release("v0.48.0", assets = listOf(
            ReleaseAsset("aurora_phone.apk", "p"), ReleaseAsset("aurora_phone.apk.sha256", "ps"),
            ReleaseAsset("aurora.apk", "t"), ReleaseAsset("aurora.apk.sha256", "ts"),
        ))
        assertEquals("t", r.apk?.url)
        assertEquals("ts", r.checksum?.url)
        assertEquals(null, Release("v0.48.0", assets = listOf(ReleaseAsset("aurora_phone.apk", "p"))).apk)
    }

    @Test fun findsTheChecksumAsset() {
        val r = Release("v0.6.0", assets = listOf(ReleaseAsset("aurora-0.6.0.apk", "u"), ReleaseAsset("aurora-0.6.0.apk.sha256", "s")))
        assertEquals("s", r.checksum?.url)
        assertEquals(null, Release("v0.6.0", assets = listOf(ReleaseAsset("aurora-0.6.0.apk", "u"))).checksum)
        assertEquals("m", Release("v0.6.0", assets = listOf(ReleaseAsset("aurora-0.6.0.apk", "u"), ReleaseAsset("SHA256SUMS", "m"))).checksum?.url)
    }

    @Test fun requiresTheInstalledKey() {
        assertTrue(Updater.sameSigner(setOf("k1"), setOf("k1")))
        assertTrue(Updater.sameSigner(setOf("k2"), setOf("k1", "k2"))) // rotated key with history
        assertTrue(!Updater.sameSigner(setOf("k1"), setOf("evil")))
        assertTrue(!Updater.sameSigner(emptySet(), setOf("k1")))
    }

    /** Android 9 and 10 give no key for a file when only the new flag is asked for. */
    @Suppress("DEPRECATION")
    @Test fun asksForTheKeyInTheOldWayToo() {
        val old = android.content.pm.PackageManager.GET_SIGNATURES; val new = android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES
        assertEquals(old, Updater.signerFlags(25))
        for (sdk in listOf(28, 29, 30, 34)) assertEquals("$sdk", old or new, Updater.signerFlags(sdk))
    }

    @Test fun notesForATelevision() {
        val body = "# 1.2.0\n\nThree faults fixed.\n\n## Fire TV\n\n- One **bold** `mark` in 1.2.0. More on it.\n* Two.\n\n## Phone and tablet\n\n- Not here.\n\n## All apps\n\n- Three.\n\n## Empty\n\n## iPhone and iPad\n\n- Nor here.\n\nEach file comes with its `.sha256` checksum."
        assertEquals(
            listOf("Text Three faults fixed.", "Bullet One bold mark in 1.2.0.", "Bullet Two.", "Heading All apps", "Bullet Three."),
            tvNotes(body, "1.2.0").map { "${it.kind} ${it.text}" },
        )
        assertEquals(emptyList<NoteLine>(), tvNotes(null, "1.2.0"))
    }
}
