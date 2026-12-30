package app.takeyourmeds.work

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.provider.Settings
import androidx.core.net.toUri
import app.takeyourmeds.ui.common.startActivitySafely

/**
 * Whether Android currently exempts this app from battery optimisation.
 *
 * **Readable without any permission**, which is the whole reason the honest state can lean on it.
 * `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` — the permission that would let the app pop its own
 * grant dialog — is deliberately **not declared**: Play restricts it to apps whose core function is
 * the exemption itself, and `scripts/aab-permissions.py` asserts it absent from the built artifact.
 * So the app reads the state, explains it, and opens the screen where the user decides.
 *
 * Being readable is what makes this one a `WarningBanner` case rather than a permanent row — it can
 * clear itself on the resume after the user comes back. Xiaomi's autostart grant, next door in
 * `Autostart.kt`, is the opposite and gets the opposite treatment.
 *
 * Spelled the British way like the rest of this codebase; the platform's own American spelling stays
 * where the platform put it. Pick one and be consistent — a codebase with both is a codebase where
 * every call site is a guess.
 */
fun Context.isIgnoringBatteryOptimisations(): Boolean {
    val power = getSystemService(PowerManager::class.java) ?: return false
    return power.isIgnoringBatteryOptimizations(packageName)
}

/** Whether this app is set to *Restricted*, which holds its alarms back until it is opened. */
fun Context.isBackgroundRestricted(): Boolean =
    getSystemService(ActivityManager::class.java)?.isBackgroundRestricted ?: false

/**
 * Opens this app's own battery page, where *Restricted* is lifted and the exemption is given. Android's
 * list of exempt apps leaves this app out until its filter is changed (`docs/phase-2.md` §5).
 *
 * The SDK has no constant for either action. Read on emulators: API 33 and 36 answer only the first,
 * API 30 only the second.
 *
 * @return whether anything opened, so the caller can say so rather than guess.
 */
fun Context.openAppBatterySettings(): Boolean {
    val app = "package:$packageName".toUri()
    return listOf(
        Intent("android.settings.VIEW_ADVANCED_POWER_USAGE_DETAIL", app),
        Intent("android.settings.APP_BATTERY_SETTINGS", app),
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app),
    ).any {
        // NEW_TASK, so Settings opens as its own task rather than being pushed onto this app's — without
        // it the user cannot bring the app forward again while they are in there.
        startActivitySafely(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
