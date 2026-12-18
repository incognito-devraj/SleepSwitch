package com.incognitodevraj.sleepswitch

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Icon
import android.os.Build
import android.widget.RemoteViews

object ReminderNotifications {
    private const val CHANNEL = "sleepswitch_reminders"
    private const val PROMPT_CHANNEL = "sleepswitch_prompt"
    private const val ID = 1501
    private fun manager(context: Context) = context.getSystemService(NotificationManager::class.java)
    private fun channel(context: Context, id: String = CHANNEL, importance: Int = NotificationManager.IMPORTANCE_HIGH) {
        if (Build.VERSION.SDK_INT >= 26) manager(context).createNotificationChannel(
            NotificationChannel(id, "SleepSwitch reminders", importance).apply {
                description = "Periodic check-in reminders"
                if (importance <= NotificationManager.IMPORTANCE_LOW) setSound(null, null)
            }
        )
    }
    private fun allowed(context: Context) = Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun prepareFirstRun(context: Context) {
        // Android 13 prompts target-32 apps after their first channel exists
        // and an activity is shown. Called from the in-app setup screen.
        channel(context, CHANNEL, NotificationManager.IMPORTANCE_HIGH)
        channel(context, PROMPT_CHANNEL, NotificationManager.IMPORTANCE_LOW)
    }

    fun showPrompt(context: Context, generation: Long): Boolean {
        if (!allowed(context)) return false
        val canOverlay = Build.VERSION.SDK_INT < 23 || android.provider.Settings.canDrawOverlays(context)
        val promptChannel = if (canOverlay) PROMPT_CHANNEL else CHANNEL
        channel(context, promptChannel, if (canOverlay) NotificationManager.IMPORTANCE_LOW else NotificationManager.IMPORTANCE_HIGH)
        val action = PendingIntent.getBroadcast(context, 71,
            Intent(context, ReminderAlarmReceiver::class.java).setAction(ReminderAlarmReceiver.ACTION_USING_IT).putExtra(AppState.GENERATION, generation),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val logo = notificationLogo(context)
        val promptIntent = Intent(context, ReminderPromptActivity::class.java)
            .putExtra(AppState.GENERATION, generation)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val fullScreenIntent = if (canOverlay) null else PendingIntent.getActivity(
            context, 73, promptIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val content = RemoteViews(context.packageName, R.layout.notification_prompt_expanded).apply {
            setTextViewText(R.id.notification_prompt_title, "Still using your phone?")
            setTextViewText(
                R.id.notification_prompt_text,
                "Tap below within ${AppState.grace(context)} seconds to restart the timer."
            )
            setTextViewText(R.id.notification_prompt_action, "I'm using it")
            setOnClickPendingIntent(R.id.notification_prompt_action, action)
        }
        val compactContent = RemoteViews(context.packageName, R.layout.notification_prompt_compact).apply {
            setTextViewText(R.id.notification_prompt_compact_title, "Still using?")
            setTextViewText(R.id.notification_prompt_compact_action, "I’m using it")
            setOnClickPendingIntent(R.id.notification_prompt_compact_action, action)
        }
        val n = builder(context, promptChannel)
        manager(context).notify(ID, n.setSmallIcon(logo)
            .setCategory(if (canOverlay) android.app.Notification.CATEGORY_REMINDER else android.app.Notification.CATEGORY_ALARM)
            .apply { if (fullScreenIntent != null) setFullScreenIntent(fullScreenIntent, true) }
            .setPriority(if (canOverlay) android.app.Notification.PRIORITY_LOW else android.app.Notification.PRIORITY_MAX)
            .setContentTitle("Still using your phone?")
            .setContentText("Tap within ${AppState.grace(context)} seconds to restart the timer.")
            .setCustomContentView(compactContent)
            .setCustomBigContentView(content)
            .setAutoCancel(true).build())
        // A heads-up notification is the normal unlocked-device behavior for a
        // full-screen notification. With explicit overlay access, Android also
        // permits this user-approved reminder activity to open over other apps.
        if (canOverlay) {
            runCatching { context.startActivity(promptIntent) }
        }
        return true
    }

    fun showResult(context: Context, text: String, openBluetooth: Boolean = false) {
        if (!allowed(context)) return
        channel(context)
        val logo = notificationLogo(context)
        val n = builder(context).setSmallIcon(logo)
            .setContentTitle("SleepSwitch")
            .setContentText(text)
            .setStyle(android.app.Notification.BigTextStyle().bigText(text))
            .setAutoCancel(true)
        if (openBluetooth) {
            val intent = bluetoothSettingsIntent()
            val pending = PendingIntent.getActivity(
                context,
                72,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            n.setContentIntent(pending)
            n.addAction(
                android.app.Notification.Action.Builder(
                    logo,
                    "Open Bluetooth",
                    pending
                ).build()
            )
        }
        manager(context).notify(ID, n.build())
    }

    fun cancel(context: Context) { manager(context).cancel(ID) }

    private fun builder(context: Context, channelId: String = CHANNEL) = if (Build.VERSION.SDK_INT >= 26) {
        android.app.Notification.Builder(context, channelId)
    } else {
        @Suppress("DEPRECATION")
        android.app.Notification.Builder(context)
    }

    private fun notificationLogo(context: Context): Icon {
        val size = (24 * context.resources.displayMetrics.density).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val drawable = context.getDrawable(R.drawable.ic_notification_small)!!
        drawable.setBounds(0, 0, size, size)
        drawable.draw(Canvas(bitmap))
        return Icon.createWithBitmap(bitmap)
    }

    private fun bluetoothSettingsIntent() = Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
