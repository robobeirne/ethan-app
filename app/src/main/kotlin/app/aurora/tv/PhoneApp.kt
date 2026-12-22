package app.aurora.tv

import android.app.UiModeManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build

/**
 * The TV app installs on a phone too, and works there after a fashion: small rows, buttons made for a
 * remote. Its owner takes it for the phone app. So on a phone or tablet the first launch says so, and
 * offers the right one.
 */
object PhoneApp {
    private const val FILE = "phone-app"
    private const val STAY = "stay"
    /** The phone app runs on Android 8 and later. */
    private const val OLDEST = Build.VERSION_CODES.O

    /** A television says so in one of several ways. A touch screen alone proves nothing: some TV boxes claim one. */
    fun isTelevision(ctx: Context): Boolean {
        val pm = ctx.packageManager
        val mode = (ctx.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager)?.currentModeType
        return mode == Configuration.UI_MODE_TYPE_TELEVISION ||
            listOf(PackageManager.FEATURE_LEANBACK, "android.hardware.type.television", "amazon.hardware.fire_tv").any(pm::hasSystemFeature)
    }

    fun shouldTell(ctx: Context): Boolean =
        Brand.PHONE_LINK.isNotEmpty() && Build.VERSION.SDK_INT >= OLDEST && !isTelevision(ctx) &&
            ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN) && !prefs(ctx).getBoolean(STAY, false)

    /** Keeps the TV app on this device and never asks again. */
    fun stay(ctx: Context) = prefs(ctx).edit().putBoolean(STAY, true).apply()

    fun installed(ctx: Context): Boolean = ctx.packageManager.getLaunchIntentForPackage(Brand.PHONE_APP) != null

    /** Opens the phone app, or its download in the browser. False when the device has no browser. */
    fun get(ctx: Context): Boolean {
        val go = ctx.packageManager.getLaunchIntentForPackage(Brand.PHONE_APP) ?: Intent(Intent.ACTION_VIEW, Uri.parse(Brand.PHONE_LINK))
        return try { ctx.startActivity(go.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true } catch (e: ActivityNotFoundException) { false }
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)
}
