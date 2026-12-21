package com.vardheon.renewwise

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class FeaturesTest {
    private val today = LocalDate.of(2027, 1, 15)

    @Test fun expiryAfterIsOneDayShortOfAnniversary() {
        assertEquals(LocalDate.of(2028, 1, 14), expiryAfter(today, 12))
        assertEquals(LocalDate.of(2027, 7, 14), expiryAfter(today, 6))
        // Month-end: 31 Jan + 1 month clamps to 28 Feb, then one day short.
        assertEquals(LocalDate.of(2027, 2, 27), expiryAfter(LocalDate.of(2027, 1, 31), 1))
    }

    @Test fun privateVehiclesDoNotOfferFitnessOrPermit() {
        assertFalse(DocType.FITNESS in VehicleType.CAR.docTypes)
        assertFalse(DocType.PERMIT in VehicleType.BIKE.docTypes)
        assertTrue(DocType.FITNESS in VehicleType.COMMERCIAL.docTypes)
        assertTrue(DocType.PERMIT in VehicleType.COMMERCIAL.docTypes)
    }

    @Test fun defaultValidityPerType() {
        assertEquals(12, DocType.INSURANCE.defaultMonths)
        assertEquals(24, DocType.FITNESS.defaultMonths)
        assertEquals(60, DocType.PERMIT.defaultMonths)
    }

    @Test fun renewalCostIsRecordedAndSummed() {
        val d = Doc("d", DocType.INSURANCE, today)
            .renewed(today.plusYears(1), LocalDate.of(2027, 1, 10), 8500)
            .renewed(today.plusYears(2), LocalDate.of(2028, 1, 10), null)
        val v = Vehicle("v", "Swift", "", listOf(d, Doc("e", DocType.PUC, today).renewed(today.plusYears(1), LocalDate.of(2027, 3, 1), 150)))
        assertEquals(8650L, v.spentIn(2027))
        assertEquals(0L, v.spentIn(2028))
        assertEquals(8650L, v.spentTotal())
    }

    @Test fun rupeesUseIndianGrouping() {
        assertEquals("\u20B9950", rupees(950))
        assertEquals("\u20B91,234", rupees(1234))
        assertEquals("\u20B912,345", rupees(12345))
        assertEquals("\u20B91,23,456", rupees(123456))
        assertEquals("\u20B912,34,567", rupees(1234567))
    }

    @Test fun summaryListsDocsSoonestFirst() {
        val v = Vehicle("v", "Swift", "KA01AB1234", listOf(
            Doc("1", DocType.PUC, today.plusDays(100), "P-9"),
            Doc("2", DocType.INSURANCE, today.plusDays(5)),
        ))
        val t = v.summaryText(today)
        assertTrue(t.startsWith("Swift · KA01AB1234"))
        assertTrue(t.indexOf("Insurance") < t.indexOf("PUC"))
        assertTrue("No. P-9" in t)
        assertTrue(t.endsWith("via RenewWise"))
    }

    @Test fun timelineIsSortedAcrossVehicles() {
        val a = Vehicle("a", "A", "", listOf(Doc("1", DocType.PUC, today.plusDays(50))))
        val b = Vehicle("b", "B", "", listOf(Doc("2", DocType.INSURANCE, today.plusDays(-2)), Doc("3", DocType.ROAD_TAX, today.plusDays(10))))
        assertEquals(listOf("2", "3", "1"), timeline(listOf(a, b)).map { it.doc.id })
    }

    @Test fun remainingFractionIsBoundedAndZeroWhenExpired() {
        assertEquals(0f, Doc("1", DocType.INSURANCE, today.minusDays(1)).remainingFraction(today), 0f)
        assertEquals(1f, Doc("1", DocType.INSURANCE, today.plusDays(900)).remainingFraction(today), 0f)
        val half = Doc("1", DocType.INSURANCE, today.plusDays(180)).remainingFraction(today)
        assertTrue(half in 0.4f..0.6f)
    }

    @Test fun backupKeepsTypeCostAndAttachmentNames() {
        val d = Doc("d", DocType.INSURANCE, today, "N1", attachments = listOf("a.jpg", "b.pdf"))
            .renewed(today.plusYears(1), today, 9000)
        val v = Vehicle("v", "Truck", "KA01AB1234", listOf(d), VehicleType.COMMERCIAL)
        val back = Store.decodeBackup(Store.encodeBackup(listOf(v))).single()
        assertEquals(VehicleType.COMMERCIAL, back.type)
        assertEquals(listOf("a.jpg", "b.pdf"), back.docs[0].attachments)
        assertEquals(9000L, back.docs[0].history[0].cost)
    }

    @Test fun oldBackupWithoutNewFieldsStillLoads() {
        val old = """[{"id":"v","name":"Old","reg":"","docs":[{"id":"d","type":"PUC","expiry":"2027-05-01","number":"",
            "history":[{"expiry":"2026-05-01","renewed":"2026-04-20"}]}]}]"""
        val v = Store.decodeBackup(old).single()
        assertEquals(VehicleType.CAR, v.type)
        assertNull(v.docs[0].history[0].cost)
        assertTrue(v.docs[0].attachments.isEmpty())
    }
}
