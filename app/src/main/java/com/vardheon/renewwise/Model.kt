package com.vardheon.renewwise

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * Document kinds. [leadDays] are the days before expiry when a reminder is due.
 * Defaults follow common practice in India: insurance and fitness are renewed well in advance,
 * PUC certificates are cheap and quick to get, so they get a shorter window.
 */
enum class DocType(val label: String, val short: String, val leadDays: Set<Long>) {
    INSURANCE("Insurance", "Insurance", setOf(30L, 7L, 1L, 0L)),
    PUC("PUC (pollution certificate)", "PUC", setOf(14L, 3L, 0L)),
    FITNESS("Fitness certificate", "Fitness", setOf(30L, 7L, 1L, 0L)),
    PERMIT("Permit", "Permit", setOf(30L, 7L, 1L, 0L)),
    ROAD_TAX("Road tax", "Road tax", setOf(30L, 7L, 1L, 0L)),
    OTHER("Other document", "Document", setOf(30L, 7L, 1L, 0L)),
}

/** A past expiry that was renewed: the expiry date it had, and the day it was renewed. */
data class Renewal(val expiry: LocalDate, val renewedOn: LocalDate)

data class Doc(
    val id: String,
    val type: DocType,
    val expiry: LocalDate,
    /** Policy or certificate number. Optional. */
    val number: String = "",
    /** Earlier expiries, oldest first. */
    val history: List<Renewal> = emptyList(),
)

data class Vehicle(val id: String, val name: String, val regNumber: String, val docs: List<Doc>)

enum class Status { EXPIRED, DUE_SOON, OK }

/** Renewals are flagged as due soon within this many days. */
const val DUE_SOON_DAYS = 30

/** A document that expired this many days ago or earlier gets no more reminders. */
const val EXPIRED_REMINDER_WINDOW_DAYS = 7L

val PRETTY_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM uuuu", Locale.ENGLISH)

fun Doc.daysLeft(today: LocalDate): Long = ChronoUnit.DAYS.between(today, expiry)

fun Doc.status(today: LocalDate): Status {
    val left = daysLeft(today)
    return when {
        left < 0 -> Status.EXPIRED
        left <= DUE_SOON_DAYS -> Status.DUE_SOON
        else -> Status.OK
    }
}

/** The status that matters most for a vehicle: its worst document. */
fun Vehicle.worstStatus(today: LocalDate): Status? {
    if (docs.isEmpty()) return null
    return docs.map { it.status(today) }.minBy { it.ordinal }
}

fun daysText(n: Long): String = if (n == 1L) "1 day" else "$n days"

/** Plain sentence for a document's state, e.g. "expires in 7 days". Used in the app and in notifications. */
fun Doc.statusSentence(today: LocalDate): String {
    val left = daysLeft(today)
    return when {
        left < 0 -> "expired ${daysText(-left)} ago"
        left == 0L -> "expires today"
        left <= DUE_SOON_DAYS -> "expires in ${daysText(left)}"
        else -> "valid for ${daysText(left)}"
    }
}

/** Records a renewal: the current expiry moves into history and [newExpiry] takes over. */
fun Doc.renewed(newExpiry: LocalDate, renewedOn: LocalDate): Doc =
    copy(expiry = newExpiry, history = history + Renewal(expiry, renewedOn))

/**
 * The lead day whose reminder is due today, or null when none is.
 * It is the most urgent lead day reached, so a day the phone missed (off, asleep, no permission)
 * folds into one reminder instead of several. Null once a document has been expired for a while.
 */
fun Doc.reminderStage(today: LocalDate): Long? {
    val left = daysLeft(today)
    if (left < -EXPIRED_REMINDER_WINDOW_DAYS) return null
    return type.leadDays.filter { left <= it }.minOrNull()
}

/** Identifies a reminder that was already sent, so it is never repeated. A new expiry date gets new keys. */
fun Doc.reminderKey(stage: Long): String = "$id|$expiry|$stage"

data class Upcoming(val vehicle: Vehicle, val doc: Doc)

/** The document that expires next across all vehicles, ignoring anything already expired. */
fun nextRenewal(vehicles: List<Vehicle>, today: LocalDate): Upcoming? =
    vehicles.flatMap { v -> v.docs.map { Upcoming(v, it) } }
        .filter { it.doc.daysLeft(today) >= 0 }
        .minByOrNull { it.doc.expiry }

/** Soonest expiry first, so the vehicle needing attention is on top. Vehicles without documents go last. */
fun List<Vehicle>.sortedByUrgency(): List<Vehicle> =
    sortedWith(compareBy<Vehicle> { v -> v.docs.minOfOrNull { it.expiry } ?: LocalDate.MAX }.thenBy { it.name.lowercase() })

private fun String.squash(): String = lowercase().filter { it.isLetterOrDigit() }

/**
 * Vehicles matching [query] on name, registration number, document number or document type.
 * Spaces and dashes are ignored, so "KA01AB1234" finds "KA 01 AB 1234". A blank query matches everything.
 */
fun List<Vehicle>.search(query: String): List<Vehicle> {
    val q = query.squash()
    if (q.isEmpty()) return this
    return filter { v ->
        v.name.squash().contains(q) || v.regNumber.squash().contains(q) ||
            v.docs.any { it.number.squash().contains(q) || it.type.short.squash().contains(q) }
    }
}
