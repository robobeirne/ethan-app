package app.aurora.touch

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import platform.UIKit.UIApplication
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.UIWindow

/** The clock follows the window's own style: a light window writes it dark. Sheets and the keyboard follow too. */
@Composable
actual fun StatusInk(dark: Boolean) = SideEffect {
    val style = if (dark) UIUserInterfaceStyle.UIUserInterfaceStyleLight else UIUserInterfaceStyle.UIUserInterfaceStyleDark
    UIApplication.sharedApplication.windows.forEach { (it as? UIWindow)?.overrideUserInterfaceStyle = style }
}
