package app.aurora.tv

import android.app.Application
import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.content.res.Configuration
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The TV app on a phone offers the phone app, once. On a television it never does. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w891dp-h411dp-land-xxhdpi")
class PhoneAppTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val pm get() = shadowOf(app.packageManager)

    private fun has(feature: String, yes: Boolean = true) = pm.setSystemFeature(feature, yes)

    @Before fun aPhone() {
        has(PackageManager.FEATURE_TOUCHSCREEN)
        listOf(PackageManager.FEATURE_LEANBACK, "android.hardware.type.television", "amazon.hardware.fire_tv").forEach { has(it, false) }
    }

    @Test fun aPhoneIsTold() = assertTrue(PhoneApp.shouldTell(app))

    @Test fun aTelevisionIsNot() {
        listOf(PackageManager.FEATURE_LEANBACK, "android.hardware.type.television", "amazon.hardware.fire_tv").forEach {
            has(it); assertFalse(it, PhoneApp.shouldTell(app)); has(it, false)
        }
        shadowOf(app.getSystemService(Context.UI_MODE_SERVICE) as UiModeManager).setCurrentModeType(Configuration.UI_MODE_TYPE_TELEVISION)
        assertFalse("a box that only sets the TV mode", PhoneApp.shouldTell(app))
    }

    @Test fun aBoxWithNoTouchScreenIsNot() { has(PackageManager.FEATURE_TOUCHSCREEN, false); assertFalse(PhoneApp.shouldTell(app)) }

    @Test @Config(sdk = [25]) fun anAndroidTooOldForThePhoneAppIsNot() = assertFalse(PhoneApp.shouldTell(app))

    @Test fun theLinkIsThisBrandsPhoneFile() =
        assertTrue(Brand.PHONE_LINK, Brand.PHONE_LINK.matches(Regex("https://github\\.com/${Regex.escape(Brand.UPDATE_REPO)}/releases/latest/download/[a-z-]+_phone\\.apk")))

    @Test fun downloadThenOpen() {
        ActivityScenario.launch(MainActivity::class.java).use { s ->
            rule.onNodeWithText("This is the TV version").assertIsDisplayed()
            rule.onRoot().captureRoboImage("build/outputs/roborazzi/phone-app-1-notice.png")
            rule.onNodeWithContentDescription("Get the phone app").performClick()
            val sent = shadowOf(app).nextStartedActivity
            assertEquals(Intent.ACTION_VIEW, sent.action)
            assertEquals(Brand.PHONE_LINK, sent.dataString)
            rule.onNodeWithContentDescription("Download again").assertIsDisplayed()

            // The phone app goes in, and the viewer comes back.
            s.moveToState(Lifecycle.State.STARTED)
            val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(Brand.PHONE_APP)
            @Suppress("DEPRECATION")
            pm.addResolveInfoForIntent(main, ResolveInfo().apply { activityInfo = ActivityInfo().apply { packageName = Brand.PHONE_APP; name = "Main" } })
            s.moveToState(Lifecycle.State.RESUMED)
            rule.onNodeWithText("Your phone app is ready").assertIsDisplayed()
            rule.onRoot().captureRoboImage("build/outputs/roborazzi/phone-app-2-ready.png")
            rule.onNodeWithContentDescription("Open the phone app").performClick()
            assertEquals(Brand.PHONE_APP, shadowOf(app).nextStartedActivity.component?.packageName)
        }
    }

    @Test fun stayingIsRemembered() {
        ActivityScenario.launch(MainActivity::class.java).use {
            rule.onNodeWithContentDescription("Keep the TV version").performClick()
            rule.waitForIdle()
            assertEquals(0, rule.onAllNodesWithText("This is the TV version").fetchSemanticsNodes().size)
        }
        assertFalse("asked once", PhoneApp.shouldTell(app))
    }
}
