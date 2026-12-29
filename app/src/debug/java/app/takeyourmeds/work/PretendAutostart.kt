package app.takeyourmeds.work

import android.content.Context
import androidx.core.content.edit

private const val STORE = "debug_autostart"
private const val PRETEND = "pretend"

/** No emulator has the autostart screen, so a debug build can claim one to show what a phone with it gets. */
internal fun Context.pretendsAutostartScreen(): Boolean =
    getSharedPreferences(STORE, Context.MODE_PRIVATE).getBoolean(PRETEND, false)

internal fun Context.pretendAutostartScreen(pretend: Boolean) =
    getSharedPreferences(STORE, Context.MODE_PRIVATE).edit(commit = true) { putBoolean(PRETEND, pretend) }
