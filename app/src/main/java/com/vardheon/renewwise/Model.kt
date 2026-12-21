package com.vardheon.renewwise

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

enum class DocType(val label: String, val short: String) {
    INSURANCE("Insurance", "Insurance"),
    PUC("PUC (pollution certificate)", "PUC"),
    FITNESS("Fitness certificate", "Fitness"),
    PERMIT("Permit", "Permit"),
    ROAD_TAX("Road tax", "Road tax"),
    OTHER("Other document", "Document"),
}

data class Doc(val id: String, val type: DocType, val expiry: LocalDate)

data class Vehicle(val id: String, val name: String, val regNumber: String, val docs: List<Doc>)

enum class Status { EXPIRED, DUE_SOON, OK }

/** Renewals are flagged as due soon within this many days. */
const val DUE_SOON_DAYS = 30

/** Days before expiry at which a reminder notification is sent. */
val REMINDER_DAYS = setOf(30L, 7L, 1L, 0L)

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
