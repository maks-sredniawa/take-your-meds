package app.takeyourmeds.work

import android.content.Context

/**
 * What on this phone can stop the app from running (`docs/phase-2.md` §5). Read live on every resume.
 * There is no field for whether autostart is on, because no app can read that.
 */
data class PhoneLimits(
    val autostartScreen: Boolean,
    val backgroundRestricted: Boolean,
    val batteryExempt: Boolean,
) {
    val showsAutostart: Boolean get() = autostartScreen

    val showsBattery: Boolean get() = backgroundRestricted || autostartScreen

    val needsSetup: Boolean get() = showsAutostart || showsBattery

    /** The exemption does not lift *Restricted*, so an exempt app can still be limited. */
    val limitedByBattery: Boolean get() = backgroundRestricted || !batteryExempt
}

fun Context.readPhoneLimits(): PhoneLimits =
    PhoneLimits(
        autostartScreen = hasAutostartSettings(),
        backgroundRestricted = isBackgroundRestricted(),
        batteryExempt = isIgnoringBatteryOptimisations(),
    )
