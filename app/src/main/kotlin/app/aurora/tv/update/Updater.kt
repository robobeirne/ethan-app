package app.aurora.tv.update

import app.aurora.tv.Brand
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest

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
    /** The Fire TV APK. A release also carries the phone and tablet app as <name>_phone.apk: never that one. */
    val apk: ReleaseAsset? get() = assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) && !it.name.endsWith(PHONE_SUFFIX, ignoreCase = true) }

    companion object {
        /** The end of the phone app's file name in a release, as .github/scripts/brand.sh names it. */
        const val PHONE_SUFFIX = "_phone.apk"
    }
    /** The published SHA-256 of [apk]: "<name>.sha256", or a SHA256SUMS file listing it. */
    val checksum: ReleaseAsset? get() = apk?.let { a ->
        assets.firstOrNull { it.name.equals(a.name + ".sha256", ignoreCase = true) }
            ?: assets.firstOrNull { it.name.equals("SHA256SUMS", ignoreCase = true) || it.name.equals("SHA256SUMS.txt", ignoreCase = true) }
    }
}

/** Why a downloaded update was refused. Nothing is installed when this is thrown. */
class UpdateRejected(message: String) : IOException(message)

/** What a check found. */
sealed interface UpdateCheck {
    data class Available(val release: Release, val apk: ReleaseAsset) : UpdateCheck
    data object Current : UpdateCheck
    data class Failed(val reason: String) : UpdateCheck
}

/**
 * Updates from the project's GitHub releases. Fire TV has no Play Store for
 * sideloaded apps, so Aurora fetches the newest APK and hands it to the system
 * installer, after three checks:
 *  1. its size matches the release listing,
 *  2. its SHA-256 matches the checksum published with the release,
 *  3. it is this app, newer than this build, and signed with the same key as the
 *     installed app.
 * Any failure deletes the download and installs nothing.
 */
class Updater(private val context: Context, private val http: OkHttpClient, private val current: String, private val repo: String = REPO) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun check(): UpdateCheck = withContext(Dispatchers.IO) {
        if (repo.isEmpty()) return@withContext UpdateCheck.Failed("This build has no update source.")
        try {
            val req = Request.Builder().url("https://api.github.com/repos/$repo/releases?per_page=10")
                .header("Accept", "application/vnd.github+json").header("User-Agent", USER_AGENT).build()
            http.newCall(req).execute().use { r ->
                if (r.code == 404) return@withContext UpdateCheck.Failed("No releases published yet.")
                if (!r.isSuccessful) return@withContext UpdateCheck.Failed("GitHub answered ${r.code}. Try again later.")
                pick(json.decodeFromString<List<Release>>(r.body.string()), current)
            }
        } catch (e: IOException) {
            UpdateCheck.Failed("Couldn't reach GitHub. Check the Fire TV's internet connection.")
        } catch (e: SerializationException) {
            UpdateCheck.Failed("GitHub sent a reply ${Brand.NAME} doesn't understand. Try again later.")
        } catch (e: IllegalArgumentException) {
            UpdateCheck.Failed("GitHub sent a reply ${Brand.NAME} doesn't understand. Try again later.")
        }
    }

    /**
     * Downloads the APK into the cache, reporting progress from 0 to 1, then verifies it.
     * Throws [UpdateRejected] when a check fails; the file is deleted first.
     */
    suspend fun download(release: Release, progress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val apk = release.apk ?: throw UpdateRejected("This release has no APK.")
        val sumAsset = release.checksum ?: throw UpdateRejected("This release has no published checksum, so ${Brand.NAME} won't install it.")
        val expected = fetchText(sumAsset.url).let { parseChecksum(it, apk.name) }
            ?: throw UpdateRejected("The release checksum is unreadable, so ${Brand.NAME} won't install it.")
        val dir = File(context.cacheDir, "updates").apply { deleteRecursively(); mkdirs() }
        val out = File(dir, "update.apk")
        val digest = MessageDigest.getInstance("SHA-256")
        var done = 0L
        try {
            val req = Request.Builder().url(apk.url).header("User-Agent", USER_AGENT).build()
            http.newCall(req).execute().use { r ->
                if (!r.isSuccessful) throw IOException("Download failed (${r.code}).")
                val total = apk.size.takeIf { it > 0 } ?: r.body.contentLength()
                if (total > MAX_APK_BYTES) throw UpdateRejected("The update is larger than any ${Brand.NAME} build. Not installed.")
                r.body.byteStream().use { input ->
                    out.outputStream().use { o ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            ensureActive() // "Stop the download" ends it here
                            val n = input.read(buf)
                            if (n < 0) break
                            done += n
                            if (done > MAX_APK_BYTES) throw UpdateRejected("The update is larger than any ${Brand.NAME} build. Not installed.")
                            digest.update(buf, 0, n)
                            o.write(buf, 0, n)
                            if (total > 0) progress((done.toFloat() / total).coerceIn(0f, 1f))
                        }
                    }
                }
            }
            if (apk.size > 0 && done != apk.size) throw UpdateRejected("The download is incomplete. Try again.")
            if (hex(digest.digest()) != expected) throw UpdateRejected("The download doesn't match its published checksum. Not installed.")
            verifyPackage(out)
        } catch (e: Exception) {
            out.delete()
            throw e
        }
        out
    }

    private fun fetchText(url: String): String {
        val req = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
        return http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw IOException("Couldn't fetch the release checksum (${r.code}).")
            r.body.string().take(64 * 1024)
        }
    }

    /** Refuses anything that isn't a newer build of this app signed with the installed app's key. */
    private fun verifyPackage(file: File) {
        val pm = context.packageManager
        val flags = signerFlags(Build.VERSION.SDK_INT)
        val archive = pm.getPackageArchiveInfo(file.path, flags) ?: throw UpdateRejected("The download isn't a valid app. Not installed.")
        if (archive.packageName != context.packageName) throw UpdateRejected("The download is a different app. Not installed.")
        val installed = pm.getPackageInfo(context.packageName, flags)
        if (versionCode(archive) <= versionCode(installed)) throw UpdateRejected("The download is not newer than this version. Not installed.")
        val mine = signers(installed, current = true)
        val theirs = signers(archive, current = false)
        if (!sameSigner(mine, theirs)) throw UpdateRejected("The download isn't signed with ${Brand.NAME}'s key. Not installed.")
    }

    /** True when Fire OS lets Aurora install apps. Fire OS 7 and later ask once per app. */
    fun mayInstall(): Boolean = Build.VERSION.SDK_INT < 26 || context.packageManager.canRequestPackageInstalls()

    /** Opens the system screen where the viewer allows Aurora to install apps. */
    fun askToInstall() {
        if (Build.VERSION.SDK_INT < 26) return
        val i = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(i) }
    }

    /** The old way to the system installer: open the file. It gives no answer, so [InstallFlow] uses it second. */
    fun openIntent(file: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        return Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    companion object {
        const val REPO = Brand.UPDATE_REPO
        /** How this build names itself to GitHub. */
        val USER_AGENT = Brand.NAME.replace(" ", "") + "-TV"
        /** No Aurora build comes near this; a bigger file is refused unread. */
        const val MAX_APK_BYTES = 80L * 1024 * 1024

        /**
         * Reads a SHA-256 for [fileName] from a checksum file: either one bare hash, or
         * lines of "hash  name" as sha256sum writes them. Returns lower-case hex, or null.
         */
        fun parseChecksum(text: String, fileName: String): String? {
            val hexRe = Regex("^[0-9a-fA-F]{64}$")
            val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
            lines.singleOrNull()?.takeIf { hexRe.matches(it) }?.let { return it.lowercase() }
            for (l in lines) {
                val parts = l.split(Regex("\\s+"), limit = 2)
                if (parts.size == 2 && hexRe.matches(parts[0]) && parts[1].trimStart('*') == fileName) return parts[0].lowercase()
            }
            return null
        }

        /** True when the update carries at least one of the installed app's signing certificates. */
        fun sameSigner(installed: Set<String>, update: Set<String>): Boolean = installed.isNotEmpty() && installed.any { it in update }

        fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }

        private fun versionCode(p: PackageInfo): Long =
            if (Build.VERSION.SDK_INT >= 28) p.longVersionCode else @Suppress("DEPRECATION") p.versionCode.toLong()

        /**
         * What to ask the system for to read who signed a file. Android 9 and 10 (Fire OS 7) read a file's
         * certificates only when the old flag stands beside the new one. With the new one alone the answer
         * holds no key at all, and a good update looks like one with a wrong key.
         */
        @Suppress("DEPRECATION")
        fun signerFlags(sdk: Int): Int =
            if (sdk >= 28) PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES else PackageManager.GET_SIGNATURES

        /** SHA-256 of each signing certificate. For an update, the key history counts too (key rotation). */
        private fun signers(p: PackageInfo, current: Boolean): Set<String> {
            val sha = MessageDigest.getInstance("SHA-256")
            val sigs = if (Build.VERSION.SDK_INT >= 28) {
                val info = p.signingInfo ?: return emptySet()
                when {
                    info.hasMultipleSigners() -> info.apkContentsSigners
                    current -> info.apkContentsSigners
                    else -> info.signingCertificateHistory
                }
            } else @Suppress("DEPRECATION") p.signatures
            return sigs.orEmpty().map { hex(sha.digest(it.toByteArray())) }.toSet()
        }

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
