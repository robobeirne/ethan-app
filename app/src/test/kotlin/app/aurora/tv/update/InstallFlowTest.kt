package app.aurora.tv.update

import android.content.Intent
import android.content.pm.PackageInstaller
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
class InstallFlowTest {
    private val confirm = Intent("confirm")
    private val file = File("update.apk")
    private val ask = InstallStatus(PackageInstaller.STATUS_PENDING_USER_ACTION, confirm = confirm)

    private class Sessions(vararg answers: InstallStatus?, val fails: Exception? = null) : InstallSessions {
        val left = answers.toMutableList()
        var abandoned = false
        val plans = mutableListOf<Boolean>()
        override suspend fun commit(file: File, plan: Boolean) { plans += plan; fails?.let { throw it } }
        override suspend fun next(ms: Long): InstallStatus? = left.removeFirstOrNull()
        override fun abandon() { abandoned = true }
    }

    /** [covers] says which windows show up; an action in [missing] has no window at all. */
    private class Host(val covers: Set<String>, val missing: Set<String> = emptySet()) : InstallHost {
        val opened = mutableListOf<String>()
        override fun open(intent: Intent): Boolean { opened += intent.action!!; return intent.action !in missing }
        override suspend fun covered(ms: Long) = opened.last() in covers
        override suspend fun back() = Unit
    }

    private suspend fun run(s: Sessions, h: Host, installing: () -> Unit = {}) = InstallFlow(s, h) { Intent("old") }.run(file, installing)

    @Test fun cancelInTheSystemWindowSaysTheInstallDidNotHappen() = runTest {
        val h = Host(setOf("confirm"))
        var installing = false
        assertEquals(InstallFlow.CLOSED, run(Sessions(ask, InstallStatus(PackageInstaller.STATUS_FAILURE_ABORTED, "INSTALL_FAILED_ABORTED")), h) { installing = true })
        assertEquals(listOf("confirm"), h.opened)
        assertFalse(installing)
    }

    @Test fun anInstallUnderWaySaysSoAndReportsALateRefusal() = runTest {
        var installing = false
        val text = run(Sessions(ask, null, InstallStatus(PackageInstaller.STATUS_FAILURE_STORAGE, "no room")), Host(setOf("confirm"))) { installing = true }
        assertTrue(installing)
        assertEquals("This Fire TV has too little free space for the update. It says: no room", text)
    }

    /** The report behind this: the download ended, no window came, and the page said nothing. */
    @Test fun aWindowThatNeverComesTriesTheOldWayThenSaysWhatToDo() = runTest {
        val s = Sessions(ask); val h = Host(emptySet())
        assertEquals(InstallFlow.NO_WINDOW, run(s, h))
        assertEquals(listOf("confirm", "old"), h.opened)
        assertTrue(s.abandoned)
    }

    @Test fun theOldWayStepsInWhenTheSystemGivesNoAnswerOrNoWindow() = runTest {
        for (s in listOf(Sessions(null), Sessions(InstallStatus(PackageInstaller.STATUS_PENDING_USER_ACTION)))) {
            val h = Host(setOf("old"))
            assertEquals(InstallFlow.CLOSED, run(s, h))
            assertEquals(listOf("old"), h.opened)
        }
        val h = Host(setOf("old"), missing = setOf("confirm"))
        assertEquals(InstallFlow.CLOSED, run(Sessions(ask), h))
    }

    @Test fun aRefusalBeforeTheWindowIsPassedOn() = runTest {
        val h = Host(emptySet())
        assertEquals("Fire TV blocked the install. It says: blocked by policy", run(Sessions(InstallStatus(PackageInstaller.STATUS_FAILURE_BLOCKED, "blocked by policy")), h))
        assertTrue(h.opened.isEmpty())
    }

    /** The list of code to compile makes the app faster. A system that does not take it still gets the update. */
    @Test fun anUpdateRefusedWithItsCompilePlanGoesInWithoutIt() = runTest {
        val bad = InstallStatus(PackageInstaller.STATUS_FAILURE_INVALID, "INSTALL_FAILED_BAD_DEX_METADATA")
        val done = InstallStatus(PackageInstaller.STATUS_SUCCESS)
        val early = Sessions(bad, ask, null, done); val late = Sessions(ask, null, bad, ask, null, done)
        for (s in listOf(early, late)) {
            assertTrue(run(s, Host(setOf("confirm"))).startsWith("The update is installed."))
            assertEquals(listOf(true, false), s.plans)
        }
        // Refused without it as well: said once, and not tried a third time.
        val never = Sessions(bad, bad)
        assertEquals("Fire TV refused the update. It says: INSTALL_FAILED_BAD_DEX_METADATA", run(never, Host(emptySet())))
        assertEquals(listOf(true, false), never.plans)
        // Any other refusal is final.
        val full = Sessions(InstallStatus(PackageInstaller.STATUS_FAILURE_STORAGE)); run(full, Host(emptySet()))
        assertEquals(listOf(true), full.plans)
    }

    @Test fun aFileThatCannotBeHandedOverSaysWhy() = runTest {
        assertEquals("The update could not be handed to Fire TV. disk full", run(Sessions(fails = IOException("disk full")), Host(emptySet())))
        assertTrue(run(Sessions(fails = SecurityException("no")), Host(emptySet())).startsWith("Fire TV does not let"))
    }

    @Test fun theAnswerGoesAheadOfTheSystemsBackgroundMessages() {
        val to = SystemSessions.answerTo(org.robolectric.RuntimeEnvironment.getApplication())
        assertEquals(InstallReceiver::class.java.name, to.component?.className)
        assertTrue(to.flags and Intent.FLAG_RECEIVER_FOREGROUND != 0)
    }
}
