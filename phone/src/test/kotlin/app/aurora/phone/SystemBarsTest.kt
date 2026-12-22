package app.aurora.phone

import androidx.core.view.WindowCompat
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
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

    /**
     * Created, never shown: the marks are set before the first frame. The sign-in page's sky sways
     * for ever, and with no Compose test clock to hold it, a shown page would never come to rest.
     */
    private fun lightMarks() {
        val window = Robolectric.buildActivity(MainActivity::class.java).create().get().window
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        assertFalse("dark clock on a dark sky", bars.isAppearanceLightStatusBars)
        assertFalse("dark navigation marks on a dark page", bars.isAppearanceLightNavigationBars)
    }
}
