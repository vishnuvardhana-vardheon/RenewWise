package com.vardheon.renewwise

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

private const val CHANNEL_ID = "renewals"

/** Hour of the day (24-hour clock) when reminders go out. Android may run the check a little later. */
const val REMINDER_HOUR = 9

/**
 * Runs once a day and sends the reminder due for each document (see [reminderStage]).
 * Each reminder is sent once; the sent keys are stored so a repeat run never duplicates it.
 */
class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val today = LocalDate.now()
        val store = Store(applicationContext)
        val vehicles = store.loadVehicles()
        createChannel(applicationContext)

        val sent = store.loadNotified().toMutableSet()
        val liveDocIds = vehicles.flatMap { it.docs }.map { it.id }.toSet()
        sent.retainAll { key -> key.substringBefore('|') in liveDocIds }

        vehicles.forEach { vehicle ->
            vehicle.docs.forEach { doc ->
                val stage = doc.reminderStage(today) ?: return@forEach
                val key = doc.reminderKey(stage)
                if (key in sent) return@forEach
                val headline = "${doc.type.short} ${doc.statusSentence(today)}"
                val vehicleLine = if (vehicle.regNumber.isBlank()) vehicle.name else "${vehicle.name} · ${vehicle.regNumber}"
                val numberLine = if (doc.number.isBlank()) "" else "\nNo. ${doc.number}"
                val shown = notify(
                    id = key.hashCode(),
                    title = headline.replaceFirstChar { it.uppercase() },
                    text = "$vehicleLine\nExpiry date: ${doc.expiry.format(PRETTY_DATE)}$numberLine",
                )
                // Only mark sent when the notification actually showed, so a missing permission is retried later.
                if (shown) sent += key
            }
        }
        store.saveNotified(sent)
        return Result.success()
    }

    private fun notify(id: Int, title: String, text: String): Boolean {
        if (ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
        val openApp = PendingIntent.getActivity(
            applicationContext,
            id,
            Intent(applicationContext, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(applicationContext, R.color.brand_blue))
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(applicationContext).notify(id, n)
        return true
    }

    private fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(CHANNEL_ID, "Renewal reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Reminders before a vehicle document expires, and on or after the expiry day"
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }
}

object Reminders {
    private const val WORK_NAME = "daily-renewal-check"

    /**
     * Schedules one check a day at about [REMINDER_HOUR]. Safe to call on every app start:
     * it replaces the schedule so the first run lands at the next 9 AM.
     */
    fun schedule(context: Context, now: LocalDateTime = LocalDateTime.now()) {
        var next = now.toLocalDate().atTime(LocalTime.of(REMINDER_HOUR, 0))
        if (!next.isAfter(now)) next = next.plusDays(1)
        val request = PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(Duration.between(now, next).toMillis(), TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.REPLACE, request)
    }
}
