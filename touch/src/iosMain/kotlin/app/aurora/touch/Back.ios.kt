package app.aurora.touch

import androidx.compose.runtime.Composable

/** iOS has no Back key: each page carries its own Back button. */
@Composable
actual fun SystemBack(enabled: Boolean, onBack: () -> Unit) {}
