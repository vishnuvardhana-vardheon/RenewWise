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
import java.time.LocalDate
import java.util.concurrent.TimeUnit

private const val CHANNEL_ID = "renewals"

/** Runs once a day, checks every document and notifies on the reminder days (30, 7, 1 and 0 days before expiry). */
class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val today = LocalDate.now()
        val vehicles = Store(applicationContext).loadVehicles()
        createChannel(applicationContext)
        vehicles.forEach { vehicle ->
            vehicle.docs.forEach { doc ->
                if (doc.daysLeft(today) in REMINDER_DAYS) {
                    val headline = "${doc.type.short} ${doc.statusSentence(today)}"
                    val vehicleLine = if (vehicle.regNumber.isBlank()) vehicle.name else "${vehicle.name} · ${vehicle.regNumber}"
                    notify(
                        id = (vehicle.id + doc.id).hashCode(),
                        title = headline.replaceFirstChar { it.uppercase() },
                        text = "$vehicleLine\nExpiry date: ${doc.expiry.format(PRETTY_DATE)}",
                    )
                }
            }
        }
        return Result.success()
    }

    private fun notify(id: Int, title: String, text: String) {
        if (ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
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
    }

    private fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(CHANNEL_ID, "Renewal reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Reminders 30, 7 and 1 day before a vehicle document expires, and on the expiry day"
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }
}

object Reminders {
    private const val WORK_NAME = "daily-renewal-check"

    /** Schedules one check per day. Safe to call on every app start: keeps the existing schedule. */
    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }
}
