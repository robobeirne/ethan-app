package app.aurora.touch

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics

/** The whole touch app. The host draws this as its only screen. */
@Composable
fun TouchApp(env: TouchEnv) {
    val nav = remember {
        Nav(
            when {
                env.demo -> if (env.store.profile != null) Gate.Library else Gate.Profiles
                env.store.accessToken == null -> Gate.SignIn
                env.store.profile == null -> Gate.Profiles
                else -> Gate.Library
            },
        )
    }
    // The server ends a session it no longer knows: back to sign-in, from any page.
    remember(env) { env.silo.onSignedOut = { nav.reset(Gate.SignIn) }; 0 }
    TouchTheme {
        CompositionLocalProvider(LocalEnv provides env, LocalNav provides nav) {
            SystemBack(nav.canGoBack) { nav.back() }
            Surface(Modifier.fillMaxSize(), color = Sky.night) {
                when (nav.gate) {
                    Gate.SignIn -> SignInScreen()
                    Gate.Profiles -> ProfilesScreen()
                    Gate.Library -> LibraryShell(nav)
                }
            }
        }
    }
}

private fun Tab.icon(): ImageVector = when (this) {
    Tab.Home -> Icons.Filled.Home
    Tab.Films -> Icons.Filled.PlayArrow
    Tab.Series -> Icons.AutoMirrored.Filled.List
    Tab.Search -> Icons.Filled.Search
    Tab.More -> Icons.Filled.Menu
}

@Composable
private fun LibraryShell(nav: Nav) {
    val tabs = rememberSaveableStateHolder()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth.value.toInt()
        val wide = isWide(width)
        // Each tab keeps its scroll place while another is open.
        val body: @Composable () -> Unit = {
            Box(Modifier.fillMaxSize()) {
                // The tab stays under an open page, so Back returns to the same place at once. While covered it is
                // not drawn, not read by a screen reader, and gets no touch.
                val covered = nav.pages.isNotEmpty()
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (covered) 0f else 1f }.then(if (covered) Modifier.clearAndSetSemantics {} else Modifier)) {
                tabs.SaveableStateProvider(nav.tab.name) {
                    when (nav.tab) {
                        Tab.Home -> HomeScreen(width)
                        Tab.Films -> ShelfScreen("movie", width)
                        Tab.Series -> ShelfScreen("series", width)
                        Tab.Search -> SearchScreen(width)
                        Tab.More -> MoreScreen()
                    }
                }
                }
                nav.pages.lastOrNull()?.let { page ->
                    Box(Modifier.fillMaxSize().background(Sky.night).pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }) {
                        androidx.compose.runtime.key(nav.pages.size, page) {
                            when (page) {
                                is Page.Title -> TitleScreen(page.id, width)
                                is Page.Row -> RowScreen(page.sectionId, page.name, width)
                            }
                        }
                    }
                }
            }
        }
        if (wide) Row(Modifier.fillMaxSize()) {
            NavigationRail(Modifier.fillMaxHeight(), containerColor = Sky.surface) {
                Tab.entries.forEach { t ->
                    NavigationRailItem(
                        selected = nav.tab == t && nav.pages.isEmpty(),
                        onClick = { nav.pages.clear(); nav.tab = t },
                        icon = { Icon(t.icon(), contentDescription = null) }, label = { Text(t.label) },
                    )
                }
            }
            Box(Modifier.weight(1f)) { body() }
        } else Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) { body() }
            NavigationBar(containerColor = Sky.surface) {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = nav.tab == t && nav.pages.isEmpty(),
                        onClick = { nav.pages.clear(); nav.tab = t },
                        icon = { Icon(t.icon(), contentDescription = null) }, label = { Text(t.label) },
                    )
                }
            }
        }
    }
}
