package com.incognitodevraj.sleepswitch

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build

object ReminderNotifications {
    private const val CHANNEL = "sleepswitch_reminders"
    private const val ID = 1501
    private fun manager(context: Context) = context.getSystemService(NotificationManager::class.java)
    private fun channel(context: Context) {
        if (Build.VERSION.SDK_INT >= 26) manager(context).createNotificationChannel(
            NotificationChannel(CHANNEL, "SleepSwitch reminders", NotificationManager.IMPORTANCE_HIGH).apply { description = "Periodic check-in reminders" }
        )
    }
    private fun allowed(context: Context) = Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun showPrompt(context: Context, generation: Long): Boolean {
        if (!allowed(context)) return false
        channel(context)
        val action = PendingIntent.getBroadcast(context, 71,
            Intent(context, ReminderAlarmReceiver::class.java).setAction(ReminderAlarmReceiver.ACTION_USING_IT).putExtra(AppState.GENERATION, generation),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val open = PendingIntent.getActivity(context, 72, Intent(context, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = if (Build.VERSION.SDK_INT >= 26) android.app.Notification.Builder(context, CHANNEL) else @Suppress("DEPRECATION") android.app.Notification.Builder(context)
        manager(context).notify(ID, n.setSmallIcon(android.R.drawable.ic_lock_idle_alarm).setContentTitle("Still using your phone?")
            .setContentText("Tap within ${AppState.grace(context)} seconds to restart the timer.").setContentIntent(open)
            .setAutoCancel(true).addAction(android.app.Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(context, android.R.drawable.ic_media_play), "I'm using it", action).build()).build())
        return true
    }

    fun showResult(context: Context, text: String) {
        if (!allowed(context)) return
        channel(context)
        val n = if (Build.VERSION.SDK_INT >= 26) android.app.Notification.Builder(context, CHANNEL) else @Suppress("DEPRECATION") android.app.Notification.Builder(context)
        manager(context).notify(ID, n.setSmallIcon(android.R.drawable.ic_lock_idle_alarm).setContentTitle("SleepSwitch")
            .setContentText(text).setAutoCancel(true).build())
    }

    fun cancel(context: Context) { manager(context).cancel(ID) }
}
