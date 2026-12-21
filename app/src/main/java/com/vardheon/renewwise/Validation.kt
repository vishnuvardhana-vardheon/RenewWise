package com.vardheon.renewwise

import java.time.LocalDate

/** Result of checking something as the user types. [ok] null means nothing to say yet. */
data class Check(val ok: Boolean?, val message: String)

object Registration {
    /** Indian state and union territory codes used at the start of a registration number. */
    val STATE_CODES: Set<String> = setOf(
        "AN", "AP", "AR", "AS", "BR", "CG", "CH", "DD", "DL", "DN", "GA", "GJ", "HP", "HR", "JH", "JK", "KA", "KL",
        "LA", "LD", "MH", "ML", "MN", "MP", "MZ", "NL", "OD", "PB", "PY", "RJ", "SK", "TN", "TG", "TR", "UP", "UK",
        "UA", "WB",
    )

    // Standard plate: state, RTO number, optional series, four digits. For example KA01AB1234, DL3CAB1234, KA01A1234.
    private val STANDARD = Regex("^([A-Z]{2})(\\d{1,2})([A-Z]{0,3})(\\d{4})$")

    // Bharat series for central government vehicles: year, BH, four digits, series. For example 22BH1234AA.
    private val BHARAT = Regex("^(\\d{2})BH(\\d{4})([A-Z]{1,2})$")

    /** Removes spaces, dashes and anything else that is not a letter or digit, and uppercases. */
    fun normalize(raw: String): String = raw.uppercase().filter { it.isLetterOrDigit() }

    /** Live check of a registration number. Empty input is neutral: the field is optional. */
    fun check(raw: String): Check {
        val s = normalize(raw)
        if (s.isEmpty()) return Check(null, tr("Optional. Example: KA01AB1234"))
        if (BHARAT.matches(s)) return Check(true, tr("Looks valid (BH series)"))
        val m = STANDARD.matchEntire(s) ?: return Check(false, tr("Check the format. Example: KA01AB1234"))
        val state = m.groupValues[1]
        if (state !in STATE_CODES) return Check(false, trf("“%s” is not an Indian state code", state))
        return Check(true, tr("Looks valid"))
    }

    /** True when another vehicle already uses this registration number. */
    fun isDuplicate(vehicles: List<Vehicle>, raw: String, exceptVehicleId: String?): Boolean {
        val s = normalize(raw)
        if (s.isEmpty()) return false
        return vehicles.any { it.id != exceptVehicleId && normalize(it.regNumber) == s }
    }
}

/** Live check of an expiry date: flags dates that are probably typos. Past dates are fine, they mean "expired". */
fun checkExpiry(expiry: LocalDate?, today: LocalDate): Check {
    if (expiry == null) return Check(null, tr("Pick the date printed on the document"))
    if (expiry.isAfter(today.plusYears(MAX_YEARS_AHEAD))) {
        return Check(false, trf("That is more than %d years away. Check the year.", MAX_YEARS_AHEAD))
    }
    val days = java.time.temporal.ChronoUnit.DAYS.between(today, expiry)
    val sentence = when {
        days < 0 -> trf("Already expired %s ago", daysText(-days))
        days == 0L -> tr("Expires today")
        else -> trf("Valid for %s", daysText(days))
    }
    return Check(days >= 0, sentence)
}

private const val MAX_YEARS_AHEAD = 15L
