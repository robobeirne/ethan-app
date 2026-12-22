package app.aurora.phone

import androidx.core.view.WindowCompat
import androidx.test.core.app.ActivityScenario
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The app is always dark, so the phone's clock and battery stay light on it, in light mode too. */
@RunWith(RobolectricTestRunner::class)
// Real drawing: the aurora is a bitmap, which the legacy shadows cannot make.
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SystemBarsTest {
    @Test @Config(sdk = [34], qualifiers = "notnight") fun lightPhone() = lightMarks()

    @Test @Config(sdk = [34], qualifiers = "night") fun darkPhone() = lightMarks()

    private fun lightMarks() {
        ActivityScenario.launch(MainActivity::class.java).use { s ->
            s.onActivity {
                val bars = WindowCompat.getInsetsController(it.window, it.window.decorView)
                assertFalse("dark clock on a dark sky", bars.isAppearanceLightStatusBars)
                assertFalse("dark navigation marks on a dark page", bars.isAppearanceLightNavigationBars)
            }
        }
    }
}
