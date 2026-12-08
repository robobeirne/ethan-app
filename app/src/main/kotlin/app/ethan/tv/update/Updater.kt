package app.ethan.tv.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException

@Serializable
data class ReleaseAsset(val name: String, @SerialName("browser_download_url") val url: String, val size: Long = 0)

@Serializable
data class Release(
    @SerialName("tag_name") val tag: String,
    val name: String? = null,
    val body: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<ReleaseAsset> = emptyList(),
) {
    val version: String get() = tag.trimStart('v', 'V')
    val apk: ReleaseAsset? get() = assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
}

/** What a check found. */
sealed interface UpdateCheck {
    data class Available(val release: Release, val apk: ReleaseAsset) : UpdateCheck
    data object Current : UpdateCheck
    data class Failed(val reason: String) : UpdateCheck
}

/**
 * Updates from the project's GitHub releases. Fire TV has no Play Store for
 * sideloaded apps, so Ethan fetches the newest signed APK and hands it to the
 * system installer. Every build is signed with the same key, so it installs
 * over the old one and keeps sign-in and settings.
 */
class Updater(private val context: Context, private val http: OkHttpClient, private val current: String, private val repo: String = REPO) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun check(): UpdateCheck = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder().url("https://api.github.com/repos/$repo/releases?per_page=10")
                .header("Accept", "application/vnd.github+json").header("User-Agent", "Ethan-TV").build()
            http.newCall(req).execute().use { r ->
                if (r.code == 404) return@withContext UpdateCheck.Failed("No releases published yet.")
                if (!r.isSuccessful) return@withContext UpdateCheck.Failed("GitHub answered ${r.code}. Try again later.")
                pick(json.decodeFromString<List<Release>>(r.body.string()), current)
            }
        } catch (e: IOException) {
            UpdateCheck.Failed("Couldn't reach GitHub. Check the Fire TV's internet connection.")
        }
    }

    /** Downloads the APK into the cache, reporting progress from 0 to 1. */
    suspend fun download(apk: ReleaseAsset, progress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { deleteRecursively(); mkdirs() }
        val out = File(dir, "ethan.apk")
        val req = Request.Builder().url(apk.url).header("User-Agent", "Ethan-TV").build()
        http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw IOException("Download failed (${r.code}).")
            val total = r.body.contentLength().takeIf { it > 0 } ?: apk.size
            r.body.byteStream().use { input ->
                out.outputStream().use { o ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        o.write(buf, 0, n)
                        done += n
                        if (total > 0) progress((done.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
            }
        }
        out
    }

    /** True when Fire OS lets Ethan install apps. Fire OS 7 and later ask once per app. */
    fun mayInstall(): Boolean = Build.VERSION.SDK_INT < 26 || context.packageManager.canRequestPackageInstalls()

    /** Opens the system screen where the viewer allows Ethan to install apps. */
    fun askToInstall() {
        if (Build.VERSION.SDK_INT < 26) return
        val i = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(i) }
    }

    /** Hands the APK to the system installer. */
    fun install(file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val i = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(i)
    }

    companion object {
        const val REPO = "robobeirne/ethan-app"

        /** The newest published, non-draft release with an APK, if newer than [current]. */
        fun pick(releases: List<Release>, current: String): UpdateCheck {
            val best = releases.filter { !it.draft && !it.prerelease && it.apk != null }.maxWithOrNull { a, b -> compare(a.version, b.version) }
                ?: return UpdateCheck.Failed("No releases with an APK yet.")
            return if (compare(best.version, current) > 0) UpdateCheck.Available(best, best.apk!!) else UpdateCheck.Current
        }

        /** Compares dotted versions numerically: 0.10.0 is newer than 0.9.2. */
        fun compare(a: String, b: String): Int {
            fun parts(v: String) = v.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
            val x = parts(a); val y = parts(b)
            for (i in 0 until maxOf(x.size, y.size)) {
                val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }
                if (d != 0) return d
            }
            return 0
        }
    }
}
