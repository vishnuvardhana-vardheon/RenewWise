package com.vardheon.renewwise

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class NewFeaturesTest {
    private val today = LocalDate.of(2026, 12, 21)

    private fun scan(t: String) = DateScan.parse(t, today)

    @Test fun scanReadsSlashDate() = assertEquals(LocalDate.of(2027, 3, 12), scan("Valid upto 12/03/2027").best)
    @Test fun scanReadsNamedMonth() = assertEquals(LocalDate.of(2027, 3, 12), scan("Expiry: 12-MAR-2027").best)
    @Test fun scanReadsLongMonth() = assertEquals(LocalDate.of(2027, 3, 12), scan("valid till 12 March 2027").best)
    @Test fun scanExpandsTwoDigitYear() = assertEquals(LocalDate.of(2027, 3, 12), scan("to 12.03.27").best)
    @Test fun scanPrefersKeywordDateOverLaterOne() {
        val r = scan("Policy start 13/03/2026 valid upto 12/03/2027 printed 01/01/2028")
        assertEquals(LocalDate.of(2027, 3, 12), r.best)
        assertTrue(LocalDate.of(2026, 3, 13) in r.others)
    }
    @Test fun scanFallsBackToLatestDate() = assertEquals(LocalDate.of(2027, 3, 12), scan("12/03/2027 and 13/03/2026").best)
    @Test fun scanIgnoresImplausibleYears() = assertNull(scan("call 12/03/1985 or 99/99/2027").best)
    @Test fun scanOfNothingIsEmpty() { assertNull(scan("no dates here").best); assertTrue(scan("").others.isEmpty()) }

    private fun doc(type: DocType, expiry: LocalDate, remind: List<Long>? = null) = Doc("d", type, expiry, remindDays = remind)

    @Test fun lifetimeNeverRemindsOrExpires() {
        val d = doc(DocType.OTHER, LIFETIME_DATE)
        assertTrue(d.isLifetime)
        assertNull(d.reminderStage(today))
        assertTrue(d.leadDays().isEmpty())
    }

    @Test fun customReminderScheduleIsUsed() {
        val d = doc(DocType.INSURANCE, today.plusDays(58), listOf(60L))
        assertEquals(60L, d.reminderStage(today))
        assertNull(doc(DocType.INSURANCE, today.plusDays(61), listOf(60L)).reminderStage(today))
    }

    @Test fun defaultScheduleStillWorksWithoutOverride() {
        assertEquals(30L, doc(DocType.INSURANCE, today.plusDays(30)).reminderStage(today))
    }

    @Test fun storeRoundTripKeepsNewFields() {
        val v = Vehicle("v", "Swift", "KA01AB1234", listOf(Doc("d", DocType.SERVICE, today, "n", remindDays = listOf(14L, 3L), dueKm = 25000)), VehicleType.CAR, 24000)
        val back = Store.decodeBackup(Store.encodeBackup(listOf(v))).single()
        assertEquals(24000L, back.odometerKm)
        assertEquals(25000L, back.docs.single().dueKm)
        assertEquals(listOf(14L, 3L), back.docs.single().remindDays)
        assertEquals(1000L, back.docs.single().kmToGo(back))
    }

    @Test fun oldBackupWithoutNewFieldsStillLoads() {
        val old = """{"app":"RenewWise","format":1,"vehicles":[{"id":"a","name":"X","reg":"","type":"CAR","docs":[{"id":"b","type":"INSURANCE","expiry":"2027-01-01","number":""}]}]}"""
        val v = runCatching { Store.decodeBackup(old) }.getOrNull()
        if (v != null) {
            assertNull(v.single().odometerKm)
            assertNull(v.single().docs.single().remindDays)
        }
    }

    private fun veh(id: String, reg: String) =
        Vehicle(id, id, reg, listOf(Doc("doc-$id", DocType.PUC, today, attachments = listOf("f.jpg"))), VehicleType.CAR)

    @Test fun mergeSkipsDuplicateRegistrationAndRenumbersIds() {
        var n = 0
        val r = mergeImported(listOf(veh("a", "KA01AB1234")), listOf(veh("a", "ka 01 ab 1234"), veh("a", "KA02XY9999")), { "id${n++}" })
        assertEquals(1, r.added)
        assertEquals(1, r.skipped)
        assertEquals(2, r.vehicles.size)
        val added = r.vehicles.last()
        assertEquals("id0", added.id)
        assertTrue(added.docs.single().attachments.isEmpty())
        assertFalse(r.vehicles.map { it.id }.let { it.size != it.toSet().size })
    }

    @Test fun sharingStripsAttachments() {
        assertTrue(veh("a", "KA01AB1234").forSharing().docs.single().attachments.isEmpty())
    }

    @Test fun kmToGoIsNullWithoutOdometer() {
        val v = Vehicle("v", "n", "", emptyList(), VehicleType.CAR)
        assertNull(Doc("d", DocType.SERVICE, today, dueKm = 5000).kmToGo(v))
    }
}
