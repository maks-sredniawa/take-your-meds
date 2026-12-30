package app.takeyourmeds.work

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import androidx.core.net.toUri
import app.takeyourmeds.MainActivity
import app.takeyourmeds.R
import app.takeyourmeds.data.Dose
import app.takeyourmeds.data.DoseKey
import app.takeyourmeds.data.MedicineEntity
import app.takeyourmeds.data.SNOOZE_LENGTH
import app.takeyourmeds.theme.LightColors
import java.time.LocalTime

internal fun reminderNotification(
    context: Context,
    medicine: MedicineEntity,
    dose: Dose,
    isFollowUp: Boolean,
    formatTime: (LocalTime) -> String,
): Notification {
    val time = formatTime(dose.scheduledAt.toLocalTime())
    val text = if (isFollowUp) R.string.reminder_text_followup else R.string.reminder_text
    val publicText = if (isFollowUp) R.string.reminder_text_followup_public else R.string.reminder_text_public
    // One colour for light and dark: the system darkens or lightens it for contrast.
    val accent = LightColors.primary.toArgb()
    val public =
        NotificationCompat
            .Builder(context, ReminderChannel.Reminders.id)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(accent)
            .setContentTitle(context.getString(publicText, time))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()
    return NotificationCompat
        .Builder(context, ReminderChannel.Reminders.id)
        .setSmallIcon(R.drawable.ic_notification)
        .setColor(accent)
        .setContentTitle(medicine.name)
        .setContentText(context.getString(text, medicine.amount, time))
        .setCategory(NotificationCompat.CATEGORY_REMINDER)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        // A Follow-up replaces a Reminder nobody noticed, often still in the tray, where an update is silent.
        .setOnlyAlertOnce(!isFollowUp)
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        .setPublicVersion(public)
        .setWhen(dose.timeAt.toEpochMilli())
        .setShowWhen(true)
        .setContentIntent(openToday(context))
        .addAction(
            0,
            context.getString(R.string.reminder_action_taken),
            actionIntent(context, ReminderActionReceiver.ACTION_TAKEN, dose.key),
        ).addAction(
            0,
            context.getString(R.string.reminder_action_snooze, SNOOZE_LENGTH.toMinutes()),
            actionIntent(context, ReminderActionReceiver.ACTION_SNOOZE, dose.key),
        ).addAction(
            0,
            context.getString(R.string.reminder_action_skip),
            actionIntent(context, ReminderActionReceiver.ACTION_SKIP, dose.key),
        ).build()
}

/** Not a fresh task: Today opens over whatever was left open, so an unsaved editor is still there on Back. */
private fun openToday(context: Context): PendingIntent =
    PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java)
            .setAction(MainActivity.ACTION_OPEN_TODAY)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

/** The Dose rides in the data, not an extra: `PendingIntent` equality ignores extras. */
private fun actionIntent(
    context: Context,
    action: String,
    key: DoseKey,
): PendingIntent =
    PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, ReminderActionReceiver::class.java)
            .setAction(action)
            .setData(key.tag.toUri()),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
