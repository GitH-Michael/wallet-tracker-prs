package app.wallettracker.data

import app.wallettracker.ui.label
import app.wallettracker.ui.allNames
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import app.wallettracker.MainActivity
import app.wallettracker.R
import app.wallettracker.WalletApp
import app.wallettracker.domain.Recurrence
import app.wallettracker.ui.displayName
import app.wallettracker.ui.formatMoney
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Reminders for recurring entries: once a day, at the time the user chose, a phone notification
 * lists the recurring bills/income due today (or tomorrow). Everything happens on the phone with
 * Android's own alarm clock: no internet, no other app involved.
 */
object Reminders {
    const val ACTION_REMIND = "app.wallettracker.REMIND"
    private const val CHANNEL = "reminders"
    private const val NOTIFICATION_ID = 4201
    private const val DEBT_CHANNEL = "debts"
    private const val DEBT_NOTIFICATION_ID = 4202

    /** Sets (or cancels) the next daily alarm. Called on app start, settings changes, reboot. */
    fun schedule(context: Context, prefs: Prefs) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = alarmIntent(context)
        am.cancel(pi)
        if (!prefs.remindersOn.value && !prefs.debtAlerts.value) return
        // Not to the second (no special permission needed); Android may delay it by a few minutes.
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextTime(System.currentTimeMillis(), prefs.reminderTime.value), pi)
    }

    /** The next moment at [minutes] after midnight: today if still ahead, otherwise tomorrow. */
    fun nextTime(now: Long, minutes: Int, zone: ZoneId = ZoneId.systemDefault()): Long {
        val nowZ = Instant.ofEpochMilli(now).atZone(zone)
        var t = nowZ.toLocalDate().atTime(minutes / 60, minutes % 60).atZone(zone)
        if (!t.isAfter(nowZ)) t = t.plusDays(1)
        return t.toInstant().toEpochMilli()
    }

    /** Recurring entries falling on [today] + [daysBefore] (0 = today, 1 = tomorrow). */
    fun due(data: AppData, today: LocalDate, daysBefore: Int): List<Recurring> =
        data.recurring.filter { Recurrence.fallsOn(it, today.plusDays(daysBefore.toLong())) }

    /** Credits/debts past their due date and not repaid yet. */
    fun overdueDebts(data: AppData, today: LocalDate): List<Debt> =
        data.openDebts.filter { d -> d.dueDate != null && d.dueDate <= today.toEpochDay() }

    /** The alarm went off: recurring entries due, and credits/debts past their due date (each at most once a day). */
    fun remindNow(context: Context, prefs: Prefs, data: AppData) {
        remindRecurring(context, prefs, data)
        remindDebts(context, prefs, data)
    }

    private fun canNotify(context: Context) = Build.VERSION.SDK_INT < 33 ||
        context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun remindDebts(context: Context, prefs: Prefs, data: AppData) {
        if (!prefs.debtAlerts.value) return
        val today = LocalDate.now()
        if (prefs.lastDebtAlertDay == today.toEpochDay()) return
        val list = overdueDebts(data, today)
        if (list.isEmpty() || !canNotify(context)) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(NotificationChannel(DEBT_CHANNEL, context.getString(R.string.debts_channel), NotificationManager.IMPORTANCE_DEFAULT))
        val lines = list.map { d ->
            val who = data.personById[d.personId]?.name ?: "?"
            val money = if (prefs.privacy.value) "" else " · " + formatMoney(data.debtRemaining(d), d.currency, false)
            context.getString(if (d.direction == DebtDirection.OWED_TO_ME) R.string.debt_alert_owes_me else R.string.debt_alert_i_owe, who) + money
        }
        val open = PendingIntent.getActivity(
            context, 1, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val public = Notification.Builder(context, DEBT_CHANNEL).setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(context.resources.getQuantityString(R.plurals.reminder_count, list.size, list.size)).build()
        val n = Notification.Builder(context, DEBT_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.debts_overdue_title))
            .setContentText(lines.joinToString(", "))
            .setStyle(Notification.InboxStyle().also { s -> lines.forEach { s.addLine(it) } })
            .setContentIntent(open).setAutoCancel(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(public)
            .build()
        nm.notify(DEBT_NOTIFICATION_ID, n)
        prefs.lastDebtAlertDay = today.toEpochDay()
    }

    private fun remindRecurring(context: Context, prefs: Prefs, data: AppData) {
        if (!prefs.remindersOn.value) return
        val today = LocalDate.now()
        if (prefs.lastReminderDay == today.toEpochDay()) return
        val list = due(data, today, prefs.reminderDaysBefore.value)
        if (list.isEmpty()) return
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.reminders_channel), NotificationManager.IMPORTANCE_DEFAULT)
        )
        // Amounts are left out when the user keeps them hidden in the app.
        val lines = list.map { r ->
            val name = r.note.trim().ifEmpty {
                r.subcategoryId?.let { data.subcategoryById[it]?.label(context) }
                    ?: r.categoryId?.let { data.categoryById[it]?.displayName(context) }
                    ?: context.getString(R.string.recurring)
            }
            val currency = r.accountId?.let { data.accountById[it]?.currency } ?: data.mainCurrency
            if (prefs.privacy.value) name else "$name · ${formatMoney(r.amount, currency, false)}"
        }
        val title = context.getString(
            if (prefs.reminderDaysBefore.value == 0) R.string.reminder_title_today else R.string.reminder_title_tomorrow,
        )
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        // On the lock screen only "Wallet Tracker: 2 reminders" shows, not the details.
        val public = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(context.resources.getQuantityString(R.plurals.reminder_count, list.size, list.size))
            .build()
        val n = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(lines.joinToString(", "))
            .setStyle(Notification.InboxStyle().also { s -> lines.forEach { s.addLine(it) } })
            .setContentIntent(open)
            .setAutoCancel(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(public)
            .build()
        nm.notify(NOTIFICATION_ID, n)
        prefs.lastReminderDay = today.toEpochDay()
    }

    private fun alarmIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, NOTIFICATION_ID,
        Intent(context, ReminderReceiver::class.java).setAction(ACTION_REMIND),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}

/** Receives the daily alarm (and phone restart / app update / clock change, to set the alarm again). */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as WalletApp
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (intent.action == Reminders.ACTION_REMIND) {
                    Reminders.remindNow(app, app.prefs, app.repo.data.first { it.loaded })
                }
                Reminders.schedule(app, app.prefs)
            } finally {
                pending.finish()
            }
        }
    }
}
