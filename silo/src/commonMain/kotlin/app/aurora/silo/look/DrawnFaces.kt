package app.aurora.silo.look

/** One drawn face a profile may wear: [id] is its picture's file name too, [name] what a screen reader calls it. */
class DrawnFace(val id: String, val name: String)

/** The drawn faces, the same twelve on every screen, for children and grown-ups alike. Which one a profile wears is kept on the device. */
object DrawnFaces {
    val all = listOf(
        DrawnFace("singer", "Singer"), DrawnFace("drummer", "Drummer"), DrawnFace("dancer", "Dancer"), DrawnFace("keeper", "Goalkeeper"),
        DrawnFace("winger", "Footballer"), DrawnFace("hero", "Hero"), DrawnFace("explorer", "Explorer"), DrawnFace("maker", "Inventor"),
        DrawnFace("fox", "Fox"), DrawnFace("cat", "Cat"), DrawnFace("dragon", "Dragon"), DrawnFace("robot", "Robot"),
    )

    fun of(id: String?): DrawnFace? = all.firstOrNull { it.id == id }

    /** Who wears what, read from "profile=fox;other=cat". A face that is no longer drawn is left out. */
    fun read(saved: String?): Map<String, String> = saved.orEmpty().split(';').mapNotNull { val at = it.lastIndexOf('='); if (at <= 0) null else of(it.drop(at + 1))?.let { f -> it.take(at) to f.id } }.toMap()

    /** The same with [profile] in [face], or back in its letter when that is null. */
    fun write(worn: Map<String, String>, profile: String, face: String?): String =
        (if (face == null) worn - profile else worn + (profile to face)).entries.joinToString(";") { (k, v) -> "$k=$v" }
}
