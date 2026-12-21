package com.vardheon.renewwise

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ValidationTest {
    private val today = LocalDate.of(2027, 1, 1)

    @Test fun normalizeRemovesSpacesAndDashes() = assertEquals("KA01AB1234", Registration.normalize(" ka-01 ab 1234"))

    @Test fun acceptsStandardPlates() {
        listOf("KA01AB1234", "DL3CAB1234", "KA01A1234", "MH12DE1433", "ka 01 ab 1234").forEach {
            assertTrue("$it should be valid", Registration.check(it).ok == true)
        }
    }

    @Test fun acceptsBharatSeries() = assertTrue(Registration.check("22BH1234AA").ok == true)

    @Test fun rejectsUnknownStateCode() {
        val c = Registration.check("XX01AB1234")
        assertEquals(false, c.ok)
        assertTrue(c.message.contains("XX"))
    }

    @Test fun rejectsBadShapes() {
        listOf("KA01AB12", "KA01AB12345", "1234", "KAAB1234").forEach {
            assertEquals("$it should be invalid", false, Registration.check(it).ok)
        }
    }

    @Test fun emptyRegistrationIsNeutral() = assertNull(Registration.check("").ok)

    @Test fun detectsDuplicateAcrossVehicles() {
        val a = Vehicle("a", "Swift", "KA01AB1234", emptyList())
        val b = Vehicle("b", "Alto", "MH12DE1433", emptyList())
        assertTrue(Registration.isDuplicate(listOf(a, b), "ka-01 ab 1234", exceptVehicleId = "b"))
        // Editing the same vehicle must not count as a duplicate of itself.
        assertFalse(Registration.isDuplicate(listOf(a, b), "KA01AB1234", exceptVehicleId = "a"))
    }

    @Test fun expiryInThePastIsExpired() {
        val c = checkExpiry(today.minusDays(3), today)
        assertEquals(false, c.ok)
        assertEquals("Already expired 3 days ago", c.message)
    }

    @Test fun expiryTodayIsNotValidYet() = assertEquals("Expires today", checkExpiry(today, today).message)

    @Test fun futureExpiryIsValid() {
        val c = checkExpiry(today.plusDays(120), today)
        assertEquals(true, c.ok)
        assertEquals("Valid for 120 days", c.message)
    }

    @Test fun absurdFutureDateIsFlagged() = assertEquals(false, checkExpiry(today.plusYears(16), today).ok)

    @Test fun noDateYetIsNeutral() = assertNull(checkExpiry(null, today).ok)
}
