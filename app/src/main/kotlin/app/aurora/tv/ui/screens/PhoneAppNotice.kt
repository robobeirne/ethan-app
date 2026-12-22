package app.aurora.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.tv.Brand
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.SkyBox
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type

/**
 * The TV app opened on a phone or tablet. One question, sized for a thumb: get the app made for this
 * screen, or stay. [onGet] answers false when nothing on the device opens a link; the address shows then.
 */
@Composable
fun PhoneAppNotice(installed: Boolean, onGet: () -> Boolean, onStay: () -> Unit) {
    var asked by rememberSaveable { mutableStateOf(false) }
    var noBrowser by rememberSaveable { mutableStateOf(false) }
    SkyBox(drift = true) {
        Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).widthIn(max = 560.dp).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BrandMark(size = 30.dp)
                Gap(h = 22.dp)
                T(if (installed) "Your phone app is ready" else "This is the TV version", Type.page, size = 36.sp, align = TextAlign.Center)
                Gap(h = 8.dp)
                T(
                    when {
                        installed -> "Open it and sign in. You can then remove this one."
                        noBrowser -> "Type this address in a browser on this device: ${Brand.PHONE_LINK.removePrefix("https://")}"
                        asked -> "Your browser downloads the app. Open the file when it is done and allow the install, then come back here."
                        else -> "It is made for a television and a remote. ${Brand.NAME} has an app for phones and tablets, with touch controls that fit this screen."
                    },
                    Type.body, align = TextAlign.Center,
                )
                Gap(h = 24.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    NoticeButton(if (installed) "Open the phone app" else if (asked) "Download again" else "Get the phone app", primary = true) {
                        noBrowser = !onGet()
                        asked = !noBrowser
                    }
                    NoticeButton("Keep the TV version", primary = false, onClick = onStay)
                }
            }
        }
    }
}

@Composable
private fun NoticeButton(text: String, primary: Boolean, onClick: () -> Unit) {
    Focusable(onClick, shape = RoundedCornerShape(24.dp), scale = 1f, label = text) {
        Box(
            Modifier.background(if (primary) G.ink else Color(0x33F3EFE9)).heightIn(min = 48.dp).padding(horizontal = 22.dp),
            contentAlignment = Alignment.Center,
        ) { T(text, Type.label, color = if (primary) Color.Black else G.ink, maxLines = 1) }
    }
}
