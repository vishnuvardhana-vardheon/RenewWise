package com.vardheon.renewwise

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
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
                val left = doc.daysLeft(today)
                if (left in REMINDER_DAYS) {
                    notify(
                        id = (vehicle.id + doc.id).hashCode(),
                        title = "${doc.type.label} for ${vehicle.name}",
                        text = when {
                            left < 0L -> "Expired ${-left} day(s) ago. Renew now."
                            left == 0L -> "Expires today."
                            else -> "Expires in $left day(s) (${vehicle.regNumber})."
                        },
                    )
                }
            }
        }
        return Result.success()
    }

    private fun notify(id: Int, title: String, text: String) {
        if (ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val n = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(applicationContext).notify(id, n)
    }

    private fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(CHANNEL_ID, "Renewal reminders", NotificationManager.IMPORTANCE_DEFAULT)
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
