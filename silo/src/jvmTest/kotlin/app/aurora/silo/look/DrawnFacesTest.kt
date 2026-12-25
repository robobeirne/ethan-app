package app.aurora.silo.look

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DrawnFacesTest {
    @Test fun everyFaceHasItsPictureAndItsOwnName() {
        val dir = File("../touch/src/commonMain/composeResources/files/faces")
        assertEquals(DrawnFaces.all.map { "${it.id}.webp" }.sorted(), dir.list()!!.sorted())
        assertEquals(DrawnFaces.all.size, DrawnFaces.all.map { it.name }.toSet().size)
    }

    @Test fun whoWearsWhatIsKeptAndTakenOff() {
        val one = DrawnFaces.write(emptyMap(), "p=1", "fox")
        assertEquals(mapOf("p=1" to "fox"), DrawnFaces.read(one))
        val two = DrawnFaces.write(DrawnFaces.read(one), "p2", "cat")
        assertEquals(mapOf("p=1" to "fox", "p2" to "cat"), DrawnFaces.read(two))
        assertEquals(mapOf("p2" to "cat"), DrawnFaces.read(DrawnFaces.write(DrawnFaces.read(two), "p=1", null)))
        assertTrue("a face no longer drawn, or nothing at all, reads as none", DrawnFaces.read("p=unicorn;;=fox").isEmpty() && DrawnFaces.read(null).isEmpty())
    }
}
