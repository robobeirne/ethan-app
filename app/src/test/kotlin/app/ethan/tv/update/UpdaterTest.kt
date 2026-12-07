package app.ethan.tv.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdaterTest {
    private fun rel(tag: String, apk: Boolean = true, draft: Boolean = false, pre: Boolean = false) =
        Release(tag, draft = draft, prerelease = pre, assets = if (apk) listOf(ReleaseAsset("ethan-$tag.apk", "https://x/$tag.apk")) else emptyList())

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
}
