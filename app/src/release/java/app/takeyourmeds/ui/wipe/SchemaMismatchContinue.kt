package app.takeyourmeds.ui.wipe

import androidx.compose.runtime.Composable

/**
 * No button: a release build has no destructive fallback, so only [SchemaMismatchScreen]'s own way
 * to start over is left. A source set rather than a flag, for the reason in `DebugSettings.kt`.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun SchemaMismatchContinue(onContinue: () -> Unit) = Unit
