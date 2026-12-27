@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package app.aurora.silo

import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUserDomainMask
import platform.Foundation.stringWithContentsOfFile
import platform.posix.fclose
import platform.posix.fopen
import platform.posix.fputs

/** The scores in one file called [name] among the app's caches: iOS takes it away when space is short, and scores are then asked for again. */
class FileShelf(name: String) : ScoreShelf {
    private val path = (NSSearchPathForDirectoriesInDomains(NSCachesDirectory, NSUserDomainMask, true).first() as String) + "/" + name
    override fun read(): String? = NSString.stringWithContentsOfFile(path, NSUTF8StringEncoding, null)
    override fun write(text: String?) { if (text == null) NSFileManager.defaultManager.removeItemAtPath(path, null) else put(text, "w") }
    override fun append(lines: String) = put(lines, "a")
    private fun put(text: String, how: String) { fopen(path, how)?.let { f -> fputs(text, f); fclose(f) } }
}
