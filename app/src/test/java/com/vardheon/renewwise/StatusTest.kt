package com.vardheon.renewwise

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class StatusTest {
    private val today = LocalDate.of(2027, 1, 1)

    private fun doc(daysFromToday: Long) = Doc("d", DocType.PUC, today.plusDays(daysFromToday))

    @Test fun expiredWhenPastDate() = assertEquals(Status.EXPIRED, doc(-1).status(today))
    @Test fun dueSoonOnExpiryDay() = assertEquals(Status.DUE_SOON, doc(0).status(today))
    @Test fun dueSoonWithinThirtyDays() = assertEquals(Status.DUE_SOON, doc(DUE_SOON_DAYS.toLong()).status(today))
    @Test fun okBeyondThirtyDays() = assertEquals(Status.OK, doc(DUE_SOON_DAYS + 1L).status(today))

    @Test fun vehicleShowsWorstDocument() {
        val v = Vehicle("v", "Swift", "KA01", listOf(doc(100), doc(-5)))
        assertEquals(Status.EXPIRED, v.worstStatus(today))
    }

    @Test fun vehicleWithoutDocsHasNoStatus() {
        assertNull(Vehicle("v", "Swift", "KA01", emptyList()).worstStatus(today))
    }

    @Test fun storeRoundTrips() {
        val vehicles = listOf(Vehicle("v1", "Swift", "KA01AB1234", listOf(doc(10))))
        assertEquals(vehicles, Store.decode(Store.encode(vehicles)))
    }
}
