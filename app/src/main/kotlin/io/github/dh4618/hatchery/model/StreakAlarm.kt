package io.github.dh4618.hatchery.model

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.edit
import io.github.dh4618.hatchery.MainActivity
import io.github.dh4618.hatchery.R

// The reminders, left waiting with the phone: the streak's, and the missions' deadline
// reminder and Sunday nudge, each in a slot of its own.
//
// The streak reminder, left waiting with the phone. The app works out the next one whenever the
// log changes (Reminders.nextStreak in core) and sets one alarm for it, replacing any before;
// when it goes off, the receiver posts the notification. What it will say is worked out when it
// is set and kept with it, so nothing needs reading at 3pm — and kept in the preferences too, so
// a restart of the phone, which clears alarms, can set it again.

object StreakAlarm {
    const val CHANNEL = "streak"
    private const val FIRE = "io.github.dh4618.hatchery.STREAK_REMINDER"
    /** The reminders there are: each its own alarm, notification and channel. */
    const val STREAK = "streak"
    const val DEADLINE = "deadline"
    const val SUNDAY = "sunday"
    private val slots = listOf(STREAK, DEADLINE, SUNDAY)

    private fun prefsName(slot: String) = "$slot-alarm"
    private fun number(slot: String) = slots.indexOf(slot) + 1

    fun schedule(context: Context, at: Long, title: String, body: String, channelName: String, slot: String = STREAK) {
        context.getSharedPreferences(prefsName(slot), Context.MODE_PRIVATE).edit {
            putLong("at", at); putString("title", title); putString("body", body); putString("channel", channelName)
        }
        arm(context, at, slot)
    }

    fun cancel(context: Context, slot: String = STREAK) {
        context.getSharedPreferences(prefsName(slot), Context.MODE_PRIVATE).edit { clear() }
        context.getSystemService(AlarmManager::class.java)?.cancel(pending(context, slot))
    }

    /** What is waiting, if anything: when, and what it will say. */
    fun waiting(context: Context, slot: String = STREAK): Triple<Long, String, String>? {
        val prefs = context.getSharedPreferences(prefsName(slot), Context.MODE_PRIVATE)
        val at = prefs.getLong("at", 0L).takeIf { it > 0 } ?: return null
        return Triple(at, prefs.getString("title", "") ?: "", prefs.getString("body", "") ?: "")
    }

    private fun arm(context: Context, at: Long, slot: String) {
        // Not to the second: allowed while the phone dozes, it can come a few minutes late,
        // which a reminder can afford and which needs no special permission.
        context.getSystemService(AlarmManager::class.java)?.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(context, slot))
    }

    private fun pending(context: Context, slot: String): PendingIntent = PendingIntent.getBroadcast(
        context, number(slot) - 1, Intent(context, StreakReminderReceiver::class.java).setAction(FIRE).putExtra("slot", slot),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** It's time: say it, if the phone lets the app. */
    internal fun fire(context: Context, slot: String) {
        val prefs = context.getSharedPreferences(prefsName(slot), Context.MODE_PRIVATE)
        val title = prefs.getString("title", null) ?: return
        val body = prefs.getString("body", null) ?: return
        val channelName = prefs.getString("channel", null) ?: title
        prefs.edit { clear() }
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (!manager.areNotificationsEnabled()) return
        val channel = if (slot == STREAK) CHANNEL else slot
        manager.createNotificationChannel(NotificationChannel(channel, channelName, NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = android.app.Notification.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(android.app.Notification.BigTextStyle().bigText(body))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        manager.notify(number(slot), notification)
    }

    /** After a restart: alarms are gone, but what was waiting is written down. */
    internal fun rearm(context: Context) {
        for (slot in slots) {
            val (at, _, _) = waiting(context, slot) ?: continue
            if (at > System.currentTimeMillis()) arm(context, at, slot)
            else context.getSharedPreferences(prefsName(slot), Context.MODE_PRIVATE).edit { clear() }
        }
    }

    /** Whether the app may post notifications at all (Android 13 asks; earlier ones allow). */
    fun permitted(context: Context): Boolean =
        context.getSystemService(NotificationManager::class.java)?.areNotificationsEnabled() ?: false

    val needsAsking: Boolean get() = Build.VERSION.SDK_INT >= 33
}

/** The alarm going off, and the phone starting up again. */
class StreakReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED -> StreakAlarm.rearm(context)
            else -> StreakAlarm.fire(context, intent.getStringExtra("slot") ?: StreakAlarm.STREAK)
        }
    }
}
