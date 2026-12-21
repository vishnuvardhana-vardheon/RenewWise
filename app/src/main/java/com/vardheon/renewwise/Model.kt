package com.vardheon.renewwise

import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class DocType(val label: String) {
    INSURANCE("Insurance"),
    PUC("PUC (pollution certificate)"),
    FITNESS("Fitness certificate"),
    PERMIT("Permit"),
    ROAD_TAX("Road tax"),
    OTHER("Other"),
}

data class Doc(val id: String, val type: DocType, val expiry: LocalDate)

data class Vehicle(val id: String, val name: String, val regNumber: String, val docs: List<Doc>)

enum class Status { EXPIRED, DUE_SOON, OK }

/** Renewals are flagged as due soon within this many days. */
const val DUE_SOON_DAYS = 30

/** Free users can track this many vehicles. Pro is unlimited. */
const val FREE_VEHICLE_LIMIT = 2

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

/** Days before expiry at which a reminder notification is sent. */
val REMINDER_DAYS = setOf(30L, 7L, 1L, 0L)
