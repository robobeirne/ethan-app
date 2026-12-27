package app.aurora.silo

import java.io.File

/** The scores in one file of the app's own. A file that cannot be read or written is no shelf: scores are then asked for again. */
class FileShelf(private val file: File) : ScoreShelf {
    override fun read(): String? = runCatching { file.takeIf { it.isFile }?.readText() }.getOrNull()
    override fun write(text: String?) { runCatching { if (text == null) file.delete() else { val new = File(file.path + ".new"); new.writeText(text); if (!new.renameTo(file)) new.delete() } } }
    override fun append(lines: String) { runCatching { file.appendText(lines) } }
}
