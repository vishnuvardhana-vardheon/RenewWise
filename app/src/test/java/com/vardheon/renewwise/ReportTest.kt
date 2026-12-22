package com.vardheon.renewwise

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ReportTest {
    private val today = LocalDate.of(2026, 6, 1)

    @Test fun csvCellQuotesAndNeutralisesFormulas() {
        assertEquals("plain", csvCell("plain"))
        assertEquals("\"a,b\"", csvCell("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", csvCell("say \"hi\""))
        assertEquals("'=SUM(A1)", csvCell("=SUM(A1)"))
    }

    @Test fun reportListsDocsAndRenewals() {
        val doc = Doc("d1", DocType.INSURANCE, LocalDate.of(2026, 6, 11), "P,1")
            .renewed(LocalDate.of(2027, 6, 10), LocalDate.of(2026, 6, 1), 5000)
        val csv = renewalReportCsv(listOf(Vehicle("v1", "Swift", "KA01", listOf(doc))), today)
        val lines = csv.trim().lines()
        assertEquals(3, lines.size)
        assertTrue(lines[1].contains("\"P,1\"") && lines[1].contains("2027-06-10"))
        assertTrue(lines[2].endsWith("2026-06-01,5000"))
    }

    @Test fun damagedStoreEntriesAreSkippedNotFatal() {
        val json = """[{"id":"a","name":"Good","reg":"","type":"CAR","docs":[{"id":"x","type":"PUC","expiry":"bad-date"},{"id":"y","type":"PUC","expiry":"2026-07-01"}]},{"name":"no id"}]"""
        val v = Store.decode(json)
        assertEquals(1, v.size)
        assertEquals(1, v[0].docs.size)
    }
}
