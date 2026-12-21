package com.vardheon.renewwise

import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import java.time.LocalDate
import java.time.ZoneId

/** Hands the vehicle summary to the share sheet (WhatsApp, SMS, email...). The user chooses where it goes. */
fun shareVehicle(context: Context, vehicle: Vehicle, today: LocalDate) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, vehicle.summaryText(today))
    context.startActivity(Intent.createChooser(send, tr("Share vehicle summary")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** Opens the calendar app with an all-day event on the expiry date. Needs no calendar permission. */
fun addExpiryToCalendar(context: Context, vehicle: Vehicle, doc: Doc): Boolean {
    val day = doc.expiry.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val who = if (vehicle.regNumber.isBlank()) vehicle.name else "${vehicle.name} (${vehicle.regNumber})"
    val intent = Intent(Intent.ACTION_INSERT)
        .setData(CalendarContract.Events.CONTENT_URI)
        .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, day)
        .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, day)
        .putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, true)
        .putExtra(CalendarContract.Events.TITLE, trf("%s expires - %s", tr(doc.type.short), who))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return try {
        context.startActivity(intent)
        true
    } catch (e: Exception) {
        false
    }
}
