package app.takeyourmeds.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.takeyourmeds.MainApplication
import app.takeyourmeds.data.SampleData
import app.takeyourmeds.work.Replan
import app.takeyourmeds.work.pretendAutostartScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Seeds the sample data on demand, so a driver script can put the phone into a known state without
 * walking the UI to do it. **Debug source set only** — it does not exist in a release build.
 *
 * ```bash
 * adb shell am broadcast -n <pkg>.debug/app.takeyourmeds.debug.SeedReceiver -f 0x00000020 --es variant ""
 * ```
 *
 * `today`, `late`, `soon` (`--ei minutes 3`) and `setup` go on top of the plain seed; `listing` replaces it.
 * Every seed re-plans the alarm.
 *
 * ## The two things that make this work from `adb`
 *
 * **`-f 0x00000020` is `FLAG_INCLUDE_STOPPED_PACKAGES`.** A package is in the *stopped* state after
 * `pm clear` until something launches it, and a broadcast to a stopped package is dropped in
 * silence — which looks exactly like a receiver that seeded nothing. Without this flag the whole
 * mechanism appears to work and does nothing.
 *
 * **It reports through the broadcast result**, so the caller can fail on what actually happened
 * rather than on a timeout. `am broadcast` prints `result=0` and the result data, so a driver can
 * assert on it. Without a result there is no way to tell "seeded" from "the process died first".
 *
 * ⚠️ On Xiaomi's HyperOS, **an explicit broadcast to a manifest receiver may not start the process**
 * unless *autostart* is granted for the app: `pidof` stays empty with `stopped=false`, and
 * the broadcast is simply never delivered. A run against an unknown autostart state proves nothing
 * either way — read it first with `scripts/device-gate.py`.
 */
class SeedReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val variant = intent.getStringExtra("variant").orEmpty()
        val pending = goAsync()
        val app = context.applicationContext as MainApplication
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (variant) {
                    // The plain sample data. **Never edit what this produces** once screenshots
                    // rest on it — add a named variant instead, applied on top. Every scene, every
                    // before/after comparison and every listing screenshot depends on this fixture
                    // being the same fixture it was last week.
                    "" -> SampleData.seed(app.container.medicines)
                    "today" -> SampleData.seedToday(app.container.medicines, app.container.doses)
                    "late" -> SampleData.seedLate(app.container.medicines, app.container.doses)
                    "setup" -> {
                        app.pretendAutostartScreen(true)
                        SampleData.seedToday(app.container.medicines, app.container.doses)
                        app.preferences.markReminderSeen()
                    }
                    "listing" -> {
                        val language =
                            context.resources.configuration.locales[0]
                                .language
                        SampleData.seedListing(app.container.medicines, app.container.doses, language)
                    }
                    "soon" ->
                        SampleData.seedSoon(
                            app.container.medicines,
                            app.container.doses,
                            intent.getIntExtra("minutes", 3).toLong(),
                        )
                    else -> {
                        pending.setResult(1, "unknown variant: $variant", null)
                        return@launch
                    }
                }
                app.container.reminders.replanNow(Replan.Arm)
                pending.setResult(0, "seeded", null)
            } catch (e: Throwable) {
                pending.setResult(1, e.toString(), null)
            } finally {
                pending.finish()
            }
        }
    }
}
