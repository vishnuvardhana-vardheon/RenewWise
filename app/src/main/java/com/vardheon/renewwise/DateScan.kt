package com.vardheon.renewwise

import java.time.LocalDate

/** Dates found in scanned text. [best] is the one most likely to be the expiry; [others] are fallbacks to tap. */
data class ScanResult(val best: LocalDate?, val others: List<LocalDate>)

/**
 * Picks the expiry date out of text read from a certificate. Pure text logic, so it is tested without a camera.
 * Indian formats: 12/03/2027, 12-03-2027, 12.03.2027, 12 Mar 2027, 12-MAR-2027. Day comes before month.
 * A date that follows words like "valid upto", "expiry", "till" or "to" wins; otherwise the latest date does,
 * because a certificate also carries older dates (issue date, policy start).
 */
object DateScan {
    private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
    private val NUMERIC = Regex("""(?<!\d)(\d{1,2})\s*[/\-.]\s*(\d{1,2})\s*[/\-.]\s*(\d{4}|\d{2})(?!\d)""")
    private val NAMED = Regex("""(?<!\d)(\d{1,2})\s*[-/ .]?\s*(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\.?\s*[-/, .]?\s*(\d{4}|\d{2})(?!\d)""", RegexOption.IGNORE_CASE)
    private val KEYWORD = Regex("""valid|expir|till|until|upto|up to|\bto\b|end""", RegexOption.IGNORE_CASE)

    private data class Hit(val date: LocalDate, val index: Int, val end: Int)

    fun parse(text: String, today: LocalDate): ScanResult {
        val hits = mutableListOf<Hit>()
        NUMERIC.findAll(text).forEach { m ->
            var d = m.groupValues[1].toInt()
            var mo = m.groupValues[2].toInt()
            if (mo > 12 && d <= 12) { val t = d; d = mo; mo = t }
            toDate(d, mo, m.groupValues[3])?.let { hits += Hit(it, m.range.first, m.range.last + 1) }
        }
        NAMED.findAll(text).forEach { m ->
            val mo = MONTHS.indexOf(m.groupValues[2].lowercase()) + 1
            toDate(m.groupValues[1].toInt(), mo, m.groupValues[3])?.let { hits += Hit(it, m.range.first, m.range.last + 1) }
        }
        val plausible = hits.filter { it.date.year in 2000..today.year + 30 }
        if (plausible.isEmpty()) return ScanResult(null, emptyList())
        // Look only at the words between the previous date and this one, so a keyword belongs to the date right after it.
        val ordered = hits.sortedBy { it.index }
        val keyed = plausible.filter { h ->
            val prevEnd = ordered.lastOrNull { it.end <= h.index }?.end ?: 0
            KEYWORD.containsMatchIn(text.substring(maxOf(prevEnd, h.index - 45), h.index))
        }
        val best = (keyed.ifEmpty { plausible }).maxOf { it.date }
        val others = plausible.map { it.date }.distinct().filter { it != best }.sortedDescending().take(3)
        return ScanResult(best, others)
    }

    private fun toDate(day: Int, month: Int, year: String): LocalDate? {
        val y = if (year.length == 2) 2000 + year.toInt() else year.toInt()
        return runCatching { LocalDate.of(y, month, day) }.getOrNull()
    }
}
