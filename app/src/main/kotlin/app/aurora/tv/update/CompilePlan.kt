package app.aurora.tv.update

import android.content.Context
import androidx.profileinstaller.ProfileVerifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * The list of code Android compiles as it installs the app. A store sends it beside the app; from anywhere else the
 * system never sees it, and works through the app's code bit by bit over the first days: that is when pages move worst.
 * The list is in every release already (assets/dexopt), so an update takes it from there and hands it over as a store does.
 *
 * Android 9 to 11 (Fire OS 7 and 8) take the list as the app carries it. Newer ones want it written another way: there the
 * system finds it by itself later on, as before.
 */
object CompilePlan {
    private const val PLACE = "assets/dexopt/baseline."
    /** How the list begins that Android 9 to 11 read: the word "pro", and the number of its form. */
    private val HEAD = "pro\u0000010\u0000".toByteArray(Charsets.US_ASCII)
    fun takes(sdk: Int) = sdk in 28..30

    /** The file to lay beside [apk] for the installer, or null where the system or the app has none. */
    fun of(apk: File, sdk: Int): ByteArray? = if (!takes(sdk)) null else runCatching {
        ZipFile(apk).use { zip ->
            fun read(end: String) = zip.getEntry(PLACE + end)?.let { e -> zip.getInputStream(e).use { it.readBytes() } }
            val list = read("prof")?.takeIf { it.size > HEAD.size && it.copyOf(HEAD.size).contentEquals(HEAD) } ?: return null
            val out = ByteArrayOutputStream()
            ZipOutputStream(out).use { z ->
                z.putNextEntry(ZipEntry("primary.prof")); z.write(list); z.closeEntry()
                read("profm")?.let { z.putNextEntry(ZipEntry("primary.profm")); z.write(it); z.closeEntry() }
            }
            out.toByteArray()
        }
    }.getOrNull()

    /** Whether Android has compiled this copy of the app by its list. Null where the system does not say. */
    suspend fun compiled(): Boolean? = runCatching {
        runInterruptible(Dispatchers.IO) { ProfileVerifier.getCompilationStatusAsync().get(3, TimeUnit.SECONDS) }.let { s ->
            if (s.profileInstallResultCode == ProfileVerifier.CompilationStatus.RESULT_CODE_ERROR_UNSUPPORTED_API_VERSION) null else s.isCompiledWithProfile
        }
    }.getOrNull()

    /** This copy of the app, to be installed over itself with its list. */
    fun own(context: Context): File = File(context.applicationInfo.sourceDir)
}
