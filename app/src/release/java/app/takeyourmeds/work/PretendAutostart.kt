package app.takeyourmeds.work

import android.content.Context

/** A release build shows autostart only on a phone that has it. A source set, for the reason in `DebugSettings.kt`. */
@Suppress("UnusedReceiverParameter")
internal fun Context.pretendsAutostartScreen(): Boolean = false
