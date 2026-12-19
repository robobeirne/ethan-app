package app.aurora.touch

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Public
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** Who is signed in, a way to switch profile or sign out, and the version. */
@Composable
fun MoreScreen() {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    app.aurora.touch.design.SkyBox { Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.statusBars).padding(16.dp).widthIn(max = 560.dp),
    ) {
        app.aurora.touch.design.T("You", app.aurora.touch.design.Type.page)
        Spacer(Modifier.height(16.dp))
        Text(env.store.profile?.name ?: "No profile", style = MaterialTheme.typography.titleMedium)
        Text(
            if (env.demo) "Demo library" else listOfNotNull(env.store.account?.username?.takeIf { it.isNotBlank() }, env.store.server?.substringAfter("://")).joinToString(" on "),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        // The phone's bar holds five places: the rest open from here, as the TV's profile page leads to them.
        androidx.compose.foundation.layout.Row(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            app.aurora.touch.design.PillButton("My List", androidx.compose.material.icons.Icons.Filled.Bookmark, onClick = { nav.pages.clear(); nav.tab = Tab.MyList })
            app.aurora.touch.design.PillButton("International", androidx.compose.material.icons.Icons.Filled.Public, onClick = { nav.pages.clear(); nav.tab = Tab.World })
            app.aurora.touch.design.PillButton("Kids", androidx.compose.material.icons.Icons.Filled.ChildCare, onClick = { nav.pages.clear(); nav.tab = Tab.Kids })
        }
        Spacer(Modifier.height(16.dp))
        OutlinedButton(onClick = { env.store.profile = null; env.store.profileToken = null; nav.reset(Gate.Profiles) }, modifier = Modifier.fillMaxWidth()) {
            Text("Switch profile")
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = { scope.launch { if (env.demo) env.demo = false else env.silo.logout(); env.store.profile = null; nav.reset(Gate.SignIn) } },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (env.demo) "Leave the demo" else "Sign out") }
        Spacer(Modifier.height(24.dp))
        HorizontalDivider()
        Spacer(Modifier.height(12.dp))
        Text("${env.brandName} ${env.version}", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            "${env.brandName} is an independent app for Silo servers. It is not made by the Silo project.",
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp),
        )
    }
} }
