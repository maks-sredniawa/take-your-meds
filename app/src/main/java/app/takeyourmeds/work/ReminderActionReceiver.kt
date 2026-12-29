package app.takeyourmeds.work

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.takeyourmeds.data.DoseAnswer
import app.takeyourmeds.data.DoseKey

/** A Reminder's Taken, Snooze and Skip, handled without opening the app. */
class ReminderActionReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val key = intent.data?.toString()?.let(DoseKey::parse) ?: return
        when (intent.action) {
            ACTION_TAKEN ->
                rebuildInBackground(context) { it.reminderPlanner()?.answerFromReminder(key, DoseAnswer.Taken) }
            ACTION_SKIP ->
                rebuildInBackground(context) { it.reminderPlanner()?.answerFromReminder(key, DoseAnswer.Skipped) }
            ACTION_SNOOZE -> rebuildInBackground(context) { it.reminderPlanner()?.snooze(key) }
        }
    }

    internal companion object {
        const val ACTION_TAKEN = "app.takeyourmeds.action.REMINDER_TAKEN"
        const val ACTION_SNOOZE = "app.takeyourmeds.action.REMINDER_SNOOZE"
        const val ACTION_SKIP = "app.takeyourmeds.action.REMINDER_SKIP"
    }
}
