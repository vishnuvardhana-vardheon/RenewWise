package com.vardheon.renewwise

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.LocalDate

class ReminderLogicTest {
    private val today = LocalDate.of(2027, 1, 1)

    private fun doc(type: DocType, daysFromToday: Long, number: String = "") =
        Doc("d1", type, today.plusDays(daysFromToday), number)

    // ---- Reminder stages ----

    @Test fun insuranceRemindsAtThirtyDays() = assertEquals(30L, doc(DocType.INSURANCE, 30).reminderStage(today))

    @Test fun insuranceFoldsMissedDaysIntoSevenDayReminder() {
        // Phone was off for three weeks: the 30 and 7 day stages were both reached, only one reminder is due.
        assertEquals(7L, doc(DocType.INSURANCE, 5).reminderStage(today))
    }

    @Test fun pucUsesItsOwnLeadDays() {
        assertNull(doc(DocType.PUC, 20).reminderStage(today))
        assertEquals(14L, doc(DocType.PUC, 14).reminderStage(today))
        assertEquals(3L, doc(DocType.PUC, 2).reminderStage(today))
        assertEquals(0L, doc(DocType.PUC, 0).reminderStage(today))
    }

    @Test fun noReminderBeforeFirstLeadDay() = assertNull(doc(DocType.INSURANCE, 31).reminderStage(today))

    @Test fun expiryDayRemindsOnce() = assertEquals(0L, doc(DocType.FITNESS, 0).reminderStage(today))

    @Test fun recentlyExpiredStillGetsOneReminder() = assertEquals(0L, doc(DocType.INSURANCE, -3).reminderStage(today))

    @Test fun longExpiredGetsNoReminder() = assertNull(doc(DocType.INSURANCE, -8).reminderStage(today))

    @Test fun reminderKeyChangesWithExpiryAndStage() {
        val d = doc(DocType.INSURANCE, 7)
        assertNotEquals(d.reminderKey(7), d.reminderKey(1))
        val renewed = d.renewed(today.plusYears(1), today)
        assertNotEquals(d.reminderKey(7), renewed.reminderKey(7))
    }

    // ---- Renewals ----

    @Test fun renewKeepsOldExpiryInHistory() {
        val d = doc(DocType.INSURANCE, -2)
        val renewed = d.renewed(today.plusYears(1), today)
        assertEquals(today.plusYears(1), renewed.expiry)
        assertEquals(listOf(Renewal(today.plusDays(-2), today)), renewed.history)
        assertEquals(Status.OK, renewed.status(today))
    }

    @Test fun renewTwiceAppendsHistoryInOrder() {
        val first = doc(DocType.PUC, 10).renewed(today.plusYears(1), today)
        val second = first.renewed(today.plusYears(2), today.plusYears(1))
        assertEquals(2, second.history.size)
        assertEquals(today.plusDays(10), second.history[0].expiry)
        assertEquals(today.plusYears(1), second.history[1].expiry)
    }

    // ---- Next renewal ----

    @Test fun nextRenewalPicksSoonestNotExpired() {
        val expiredCar = Vehicle("v1", "Old", "", listOf(doc(DocType.INSURANCE, -5)))
        val car = Vehicle("v2", "Swift", "", listOf(doc(DocType.PUC, 40), doc(DocType.INSURANCE, 12)))
        val next = nextRenewal(listOf(expiredCar, car), today)
        assertEquals("v2", next?.vehicle?.id)
        assertEquals(DocType.INSURANCE, next?.doc?.type)
    }

    @Test fun nextRenewalIsNullWhenEverythingExpired() {
        val v = Vehicle("v1", "Old", "", listOf(doc(DocType.INSURANCE, -1)))
        assertNull(nextRenewal(listOf(v), today))
    }

    // ---- Backup and storage ----

    @Test fun backupRoundTripKeepsNumberAndHistory() {
        val d = doc(DocType.INSURANCE, 20, number = "POL-123").renewed(today.plusYears(1), today)
        val vehicles = listOf(Vehicle("v1", "Swift", "KA01AB1234", listOf(d)))
        assertEquals(vehicles, Store.decodeBackup(Store.encodeBackup(vehicles)))
    }

    @Test fun decodesOldPlainListWithoutNumberOrHistory() {
        val legacy = """[{"id":"v1","name":"Swift","reg":"KA01","docs":[{"id":"d1","type":"PUC","expiry":"2027-03-01"}]}]"""
        val vehicles = Store.decodeBackup(legacy)
        assertEquals("", vehicles[0].docs[0].number)
        assertTrue(vehicles[0].docs[0].history.isEmpty())
    }

    @Test fun rejectsFilesThatAreNotBackups() {
        try {
            Store.decodeBackup("""{"hello":"world"}""")
            fail("expected a rejected backup")
        } catch (e: IllegalArgumentException) {
            assertFalse(e.message.isNullOrBlank())
        }
    }
}
