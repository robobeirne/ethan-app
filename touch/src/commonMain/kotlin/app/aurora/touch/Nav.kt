package app.aurora.touch

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/** Where the app stands before the library opens. */
enum class Gate { SignIn, Profiles, Library }

enum class Tab(val label: String) { Home("Home"), Films("Films"), Series("Series"), Search("Search"), More("More") }

/** A page laid over the tabs. The tabs stay underneath, so Back returns to the same scroll place. */
sealed interface Page {
    data class Title(val id: String, val name: String) : Page
    data class Row(val sectionId: String, val name: String) : Page
}

class Nav(gate: Gate) {
    var gate by mutableStateOf(gate)
    var tab by mutableStateOf(Tab.Home)
    val pages = mutableStateListOf<Page>()

    fun open(p: Page) { pages += p }

    /** Steps back once. False when there is nothing left to close, so the system may leave the app. */
    fun back(): Boolean {
        if (pages.isNotEmpty()) { pages.removeAt(pages.lastIndex); return true }
        if (gate == Gate.Library && tab != Tab.Home) { tab = Tab.Home; return true }
        return false
    }

    val canGoBack: Boolean get() = pages.isNotEmpty() || (gate == Gate.Library && tab != Tab.Home)

    fun reset(to: Gate) { pages.clear(); tab = Tab.Home; Memo.clear(); gate = to }
}

val LocalEnv = staticCompositionLocalOf<TouchEnv> { error("No TouchEnv") }
val LocalNav = staticCompositionLocalOf<Nav> { error("No Nav") }

/** The system Back gesture or key. Android hands it to [onBack]; iOS has no such key and ignores it. */
@Composable
expect fun SystemBack(enabled: Boolean, onBack: () -> Unit)
