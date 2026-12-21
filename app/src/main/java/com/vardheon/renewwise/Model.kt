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
enum class DocType(val label: String, val short: String, val leadDays: Set<Long>, val defaultMonths: Int) {
    INSURANCE("Insurance", "Insurance", setOf(30L, 7L, 1L, 0L), 12),
    PUC("PUC (pollution certificate)", "PUC", setOf(14L, 3L, 0L), 12),
    FITNESS("Fitness certificate", "Fitness", setOf(30L, 7L, 1L, 0L), 24),
    PERMIT("Permit", "Permit", setOf(30L, 7L, 1L, 0L), 60),
    ROAD_TAX("Road tax", "Road tax", setOf(30L, 7L, 1L, 0L), 12),
    SERVICE("Service due", "Service", setOf(14L, 3L, 0L), 6),
    BATTERY("Battery", "Battery", setOf(30L, 7L, 0L), 36),
    TYRES("Tyres", "Tyres", setOf(30L, 7L, 0L), 48),
    OTHER("Other document", "Document", setOf(30L, 7L, 1L, 0L), 12),
}

/** Reminder choices offered per document, in days before expiry. The day itself is always included. */
val REMIND_CHOICES = listOf(90L, 60L, 30L, 14L, 7L, 3L, 1L)

/** Documents that never expire (some permits, a lifetime road tax) use this far-off date. See [isLifetime]. */
val LIFETIME_DATE: LocalDate = LocalDate.of(9999, 12, 31)

/** What kind of vehicle it is. Decides which documents are offered: private bikes and cars need no fitness or permit. */
enum class VehicleType(val label: String, val icon: String, val docTypes: List<DocType>) {
    BIKE("Bike / scooter", "\uD83C\uDFCD\uFE0F", listOf(DocType.INSURANCE, DocType.PUC, DocType.ROAD_TAX, DocType.SERVICE, DocType.BATTERY, DocType.TYRES, DocType.OTHER)),
    CAR("Car", "\uD83D\uDE97", listOf(DocType.INSURANCE, DocType.PUC, DocType.ROAD_TAX, DocType.SERVICE, DocType.BATTERY, DocType.TYRES, DocType.OTHER)),
    COMMERCIAL("Commercial vehicle", "\uD83D\uDE9A", DocType.entries.toList()),
}

/** Expiry of a document valid for [months] months from [start]: one day short of the anniversary, as certificates are issued. */
fun expiryAfter(start: LocalDate, months: Int): LocalDate = start.plusMonths(months.toLong()).minusDays(1)

/** Validity choices offered as quick buttons when picking an expiry date, in months. */
val VALIDITY_CHOICES = listOf(6, 12, 24, 36, 60)

fun validityLabel(months: Int): String = if (months % 12 == 0) trf("%d yr", months / 12) else trf("%d mo", months)

/** A past expiry that was renewed: the expiry date it had, and the day it was renewed. */
/** [cost] is what the user paid for the renewal, in rupees, when they chose to note it. */
data class Renewal(val expiry: LocalDate, val renewedOn: LocalDate, val cost: Long? = null)

data class Doc(
    val id: String,
    val type: DocType,
    val expiry: LocalDate,
    /** Policy or certificate number. Optional. */
    val number: String = "",
    /** Earlier expiries, oldest first. */
    val history: List<Renewal> = emptyList(),
    /** File names of photos or PDFs kept in the app's private folder (see Attachments). */
    val attachments: List<String> = emptyList(),
    /** Own reminder days before expiry. Null means the document type's usual schedule. */
    val remindDays: List<Long>? = null,
    /** For a service: the odometer reading it is due at, when the owner wants to track that. */
    val dueKm: Long? = null,
)

/** True for a document that never expires. It is never due, never expired and never reminded. */
val Doc.isLifetime: Boolean get() = expiry.year >= LIFETIME_DATE.year

/** The days before expiry when this document is reminded, always including the day itself. */
fun Doc.leadDays(): Set<Long> =
    if (isLifetime) emptySet() else (remindDays?.toSet() ?: type.leadDays) + 0L

/** Expiry date as shown to people: a date, or "Lifetime". */
fun Doc.expiryText(): String = if (isLifetime) tr("Lifetime") else expiry.format(PRETTY_DATE)

/** Kilometres left until a service is due, or null when it is not tracked by distance or the odometer is unknown. */
fun Doc.kmToGo(vehicle: Vehicle): Long? {
    val due = dueKm ?: return null
    val now = vehicle.odometerKm ?: return null
    return due - now
}

data class Vehicle(
    val id: String,
    val name: String,
    val regNumber: String,
    val docs: List<Doc>,
    val type: VehicleType = VehicleType.CAR,
    /** Last odometer reading in km, if the owner keeps one. */
    val odometerKm: Long? = null,
)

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

fun daysText(n: Long): String = if (n == 1L) tr("1 day") else trf("%s days", n)

/** Plain sentence for a document's state, e.g. "expires in 7 days". Used in the app and in notifications. */
fun Doc.statusSentence(today: LocalDate): String {
    if (isLifetime) return tr("valid for life")
    val left = daysLeft(today)
    return when {
        left < 0 -> trf("expired %s ago", daysText(-left))
        left == 0L -> tr("expires today")
        left <= DUE_SOON_DAYS -> trf("expires in %s", daysText(left))
        else -> trf("valid for %s", daysText(left))
    }
}

/** Records a renewal: the current expiry moves into history and [newExpiry] takes over. */
fun Doc.renewed(newExpiry: LocalDate, renewedOn: LocalDate, cost: Long? = null): Doc =
    copy(expiry = newExpiry, history = history + Renewal(expiry, renewedOn, cost))

/** Rupees noted on renewals done in [year] across all of a vehicle's documents. */
fun Vehicle.spentIn(year: Int): Long =
    docs.flatMap { it.history }.filter { it.renewedOn.year == year }.sumOf { it.cost ?: 0L }

/** Rupees noted on all renewals of a vehicle, ever. */
fun Vehicle.spentTotal(): Long = docs.flatMap { it.history }.sumOf { it.cost ?: 0L }

/** "₹1,234" with Indian digit grouping (12,34,567). */
fun rupees(n: Long): String {
    val s = n.toString()
    if (s.length <= 3) return "\u20B9$s"
    val head = s.dropLast(3).reversed().chunked(2).joinToString(",").reversed()
    return "\u20B9$head,${s.takeLast(3)}"
}

/** Share text for one vehicle: registration, each document with its expiry date and number. */
fun Vehicle.summaryText(today: LocalDate): String = buildString {
    append(name)
    if (regNumber.isNotBlank()) append(" · ").append(regNumber)
    append('\n')
    if (docs.isEmpty()) append(tr("No documents added yet.")).append('\n')
    docs.sortedBy { it.expiry }.forEach { d ->
        append("• ").append(tr(d.type.short)).append(": ").append(d.expiryText())
        append(" (").append(d.statusSentence(today)).append(')')
        if (d.number.isNotBlank()) append(" ").append(tr("No.")).append(' ').append(d.number)
        append('\n')
    }
    append(tr("— via RenewWise"))
}

/**
 * The lead day whose reminder is due today, or null when none is.
 * It is the most urgent lead day reached, so a day the phone missed (off, asleep, no permission)
 * folds into one reminder instead of several. Null once a document has been expired for a while.
 */
fun Doc.reminderStage(today: LocalDate): Long? {
    val left = daysLeft(today)
    if (left < -EXPIRED_REMINDER_WINDOW_DAYS) return null
    return leadDays().filter { left <= it }.minOrNull()
}

/** Identifies a reminder that was already sent, so it is never repeated. A new expiry date gets new keys. */
fun Doc.reminderKey(stage: Long): String = "$id|$expiry|$stage"

data class Upcoming(val vehicle: Vehicle, val doc: Doc)

/** The document that expires next across all vehicles, ignoring anything already expired. */
fun nextRenewal(vehicles: List<Vehicle>, today: LocalDate): Upcoming? =
    vehicles.flatMap { v -> v.docs.map { Upcoming(v, it) } }
        .filter { !it.doc.isLifetime && it.doc.daysLeft(today) >= 0 }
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

/** Every document across all vehicles, soonest expiry first (expired ones come first). Used by the timeline view. */
fun timeline(vehicles: List<Vehicle>): List<Upcoming> =
    vehicles.flatMap { v -> v.docs.map { Upcoming(v, it) } }.sortedBy { it.doc.expiry }

/** How much of a document's usual validity is left, 0..1, for the progress ring. Expired is 0. */
fun Doc.remainingFraction(today: LocalDate): Float {
    if (isLifetime) return 1f
    val left = daysLeft(today)
    if (left <= 0) return 0f
    val total = (defaultMonthsDays(type)).toFloat()
    return (left / total).coerceIn(0f, 1f)
}

private fun defaultMonthsDays(t: DocType): Long = t.defaultMonths * 30L
