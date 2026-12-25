package app.aurora.touch.design

import androidx.compose.runtime.Composable
import platform.UIKit.UIAccessibilityIsReduceMotionEnabled

@Composable
actual fun reducedMotion(): Boolean = UIAccessibilityIsReduceMotionEnabled()
