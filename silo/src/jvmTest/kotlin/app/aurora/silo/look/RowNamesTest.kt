package app.aurora.silo.look

import org.junit.Assert.assertEquals
import org.junit.Test

class RowNamesTest {
    @Test fun rowsReadAsOneHandWroteThem() {
        for ((server, ours) in listOf(
            "Continue Watching Films" to "Continue watching films",
            "Recently Added Movies" to "Recently added movies",
            "New Series on Your Server" to "New series on your server",
            "Just Aired on TV" to "Just aired on TV",
            "More like this" to "More like this",
            "Because You Watched New Girl" to "Because You Watched New Girl".replace("You Watched", "you watched"),
            "Top 10 Films Today" to "Top 10 films today",
            "HBO Originals" to "HBO Originals",
            "More from Harbour Pictures" to "More from Harbour Pictures",
            "Recently Added Pictures" to "Recently added pictures",
            "Best Picture Winners" to "Best Picture Winners",
        )) assertEquals(ours, RowNames.plain(server))
    }
}
