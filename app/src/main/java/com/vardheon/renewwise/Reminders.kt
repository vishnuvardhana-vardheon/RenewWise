package com.vardheon.renewwise

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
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

const val EXTRA_VEHICLE_ID = "vehicle_id"
const val EXTRA_DOC_ID = "doc_id"
const val EXTRA_REMINDER_KEY = "reminder_key"
const val EXTRA_NOTIFICATION_ID = "notification_id"
const val ACTION_SNOOZE = "com.vardheon.renewwise.SNOOZE"

/**
 * Runs once a day and sends the reminder due for each document (see [reminderStage]).
 * Each reminder is sent once; the sent keys are stored so a repeat run never duplicates it.
 */
class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val today = LocalDate.now()
        val store = Store(applicationContext)
        store.saveLastCheck(System.currentTimeMillis())
        val vehicles = store.loadVehicles()

        val sent = store.loadNotified().toMutableSet()
        val liveDocIds = vehicles.flatMap { it.docs }.map { it.id }.toSet()
        sent.retainAll { key -> key.substringBefore('|') in liveDocIds }

        vehicles.forEach { vehicle ->
            vehicle.docs.forEach { doc ->
                val stage = doc.reminderStage(today) ?: return@forEach
                val key = doc.reminderKey(stage)
                if (key in sent) return@forEach
                val shown = showReminder(
                    applicationContext,
                    id = key.hashCode(),
                    title = reminderTitle(doc, today),
                    text = reminderText(vehicle, doc),
                    vehicleId = vehicle.id,
                    docId = doc.id,
                    key = key,
                )
                // Only mark sent when the notification actually showed, so a missing permission is retried later.
                if (shown) sent += key
            }
        }
        store.saveNotified(sent)
        NextRenewalWidget.refresh(applicationContext)
        return Result.success()
    }
}

fun reminderTitle(doc: Doc, today: LocalDate): String =
    "${tr(doc.type.short)} ${doc.statusSentence(today)}".replaceFirstChar { it.uppercase() }

fun reminderText(vehicle: Vehicle, doc: Doc): String {
    val vehicleLine = if (vehicle.regNumber.isBlank()) vehicle.name else "${vehicle.name} · ${vehicle.regNumber}"
    val numberLine = if (doc.number.isBlank()) "" else "\n${tr("No.")} ${doc.number}"
    return "$vehicleLine\n${tr("Expiry date:")} ${doc.expiryText()}$numberLine"
}

private fun createChannel(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val channel = NotificationChannel(CHANNEL_ID, tr("Renewal reminders"), NotificationManager.IMPORTANCE_DEFAULT).apply {
        description = tr("Reminders before a vehicle document expires, and on or after the expiry day")
    }
    context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
}

/**
 * Shows one reminder with "Renew" (opens the renew screen for that document) and "Remind tomorrow" buttons.
 * Returns false when notifications are not allowed. [vehicleId] and [docId] may be null for a test reminder.
 */
fun showReminder(context: Context, id: Int, title: String, text: String, vehicleId: String?, docId: String?, key: String?): Boolean {
    if (Build.VERSION.SDK_INT >= 33 &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) return false
    createChannel(context)
    val piFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    val open = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        if (vehicleId != null && docId != null) {
            putExtra(EXTRA_VEHICLE_ID, vehicleId)
            putExtra(EXTRA_DOC_ID, docId)
        }
    }
    val openPending = PendingIntent.getActivity(context, id, open, piFlags)
    val builder = NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_notification)
        .setColor(ContextCompat.getColor(context, R.color.brand_blue))
        .setContentTitle(title)
        .setContentText(text)
        .setStyle(NotificationCompat.BigTextStyle().bigText(text))
        .setCategory(NotificationCompat.CATEGORY_REMINDER)
        .setContentIntent(openPending)
        .setAutoCancel(true)
    if (vehicleId != null && docId != null && key != null) {
        builder.addAction(0, tr("Renew"), openPending)
        val snooze = Intent(context, SnoozeReceiver::class.java).setAction(ACTION_SNOOZE)
            .putExtra(EXTRA_REMINDER_KEY, key).putExtra(EXTRA_NOTIFICATION_ID, id)
        builder.addAction(0, tr("Remind tomorrow"), PendingIntent.getBroadcast(context, id, snooze, piFlags))
    }
    NotificationManagerCompat.from(context).notify(id, builder.build())
    return true
}

/** "Remind tomorrow": forgets that this reminder was sent, so tomorrow's daily check sends it again. */
class SnoozeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val key = intent.getStringExtra(EXTRA_REMINDER_KEY) ?: return
        Store(context).forgetNotified(key)
        NotificationManagerCompat.from(context).cancel(intent.getIntExtra(EXTRA_NOTIFICATION_ID, 0))
    }
}

/** Milliseconds from [now] to the next [hour]:00; a time already reached today means tomorrow. */
fun initialDelayMillis(hour: Int, now: LocalDateTime): Long {
    var next = now.toLocalDate().atTime(LocalTime.of(hour.coerceIn(0, 23), 0))
    if (!next.isAfter(now)) next = next.plusDays(1)
    return Duration.between(now, next).toMillis()
}

/** Hours offered in the reminder-time picker. */
val REMINDER_HOURS = listOf(7, 9, 12, 18, 20)

fun hourLabel(h: Int): String = when {
    h == 0 -> tr("12 AM")
    h < 12 -> trf("%d AM", h)
    h == 12 -> tr("12 PM")
    else -> trf("%d PM", h - 12)
}

object Reminders {
    /** Sends a sample notification now so the user can see what a reminder looks like. False if notifications are blocked. */
    fun sendTest(context: Context): Boolean = showReminder(
        context,
        id = 7001,
        title = tr("Test reminder"),
        text = tr("This is how a renewal reminder looks. Reminders arrive once a day at the time you chose."),
        vehicleId = null, docId = null, key = null,
    )

    private const val WORK_NAME = "daily-renewal-check"

    /**
     * Schedules one check a day at about [hour] (default [REMINDER_HOUR]). Safe to call on every app start:
     * it replaces the schedule so the first run lands at the next 9 AM.
     */
    fun schedule(context: Context, hour: Int = Store(context).loadReminderHour(), now: LocalDateTime = LocalDateTime.now()) {
        val request = PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(initialDelayMillis(hour, now), TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.REPLACE, request)
    }
}
