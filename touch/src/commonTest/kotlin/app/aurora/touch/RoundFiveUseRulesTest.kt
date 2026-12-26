package app.aurora.touch

import androidx.compose.ui.graphics.Color
import app.aurora.silo.CastMember
import app.aurora.silo.CrewMember
import app.aurora.silo.Item
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RoundFiveUseRulesTest {
    private val film = Item("m1", "movie", "Café Meridian", cast = listOf(CastMember("Noor Haddad", "Kit")), crew = listOf(CrewMember("Ida Sol", "Director")), genres = listOf("Science Fiction"))

    /** A find whose name does not hold the words says in one line why it is there. */
    @Test fun aFindSaysWhyItIsThere() {
        assertNull(whyFound(film, "cafe"), "the name says it, accents or not")
        assertEquals("With Noor Haddad", whyFound(film, "haddad"))
        assertEquals("Directed by Ida Sol", whyFound(film, "ida"))
        assertEquals("Noor Haddad as Kit", whyFound(film, "kit"))
        assertEquals("Science Fiction", whyFound(film, "science"))
        assertNull(whyFound(film, "nothing here"))
    }

    @Test fun theTypedLettersAreBold() {
        val s = typedIn("Low Tide", "tid", Color.White)
        assertEquals("Low Tide", s.text); assertEquals(listOf(4 to 7), s.spanStyles.map { it.start to it.end })
        assertEquals(0, typedIn("Low Tide", "zz", Color.White).spanStyles.size)
    }
}
