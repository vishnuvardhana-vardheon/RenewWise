package com.vardheon.renewwise

import java.time.LocalDate

/** Quotes a CSV cell. Cells starting with = + - @ get a leading apostrophe so a spreadsheet never runs them as a formula. */
fun csvCell(raw: String): String {
    val safe = if (raw.isNotEmpty() && raw[0] in "=+-@\t\r") "'$raw" else raw
    return if (safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
}

/**
 * Every document of every vehicle as CSV, soonest expiry first, plus one row per past renewal with its cost.
 * English column names on purpose: the file is for spreadsheets, not for reading in the app.
 */
fun renewalReportCsv(vehicles: List<Vehicle>, today: LocalDate): String = buildString {
    append("Vehicle,Registration,Type,Document,Number,Expiry,Status,Days left,Renewed on,Cost (INR)\n")
    timeline(vehicles).forEach { u ->
        val d = u.doc
        val row = listOf(
            u.vehicle.name, u.vehicle.regNumber, u.vehicle.type.name, d.type.short, d.number,
            if (d.isLifetime) "Lifetime" else d.expiry.toString(),
            if (d.isLifetime) "OK" else d.status(today).name,
            if (d.isLifetime) "" else d.daysLeft(today).toString(),
            "", "",
        )
        append(row.joinToString(",") { csvCell(it) }).append('\n')
        d.history.forEach { r ->
            val h = listOf(u.vehicle.name, u.vehicle.regNumber, u.vehicle.type.name, d.type.short, d.number,
                r.expiry.toString(), "RENEWED", "", r.renewedOn.toString(), r.cost?.toString() ?: "")
            append(h.joinToString(",") { csvCell(it) }).append('\n')
        }
    }
}
