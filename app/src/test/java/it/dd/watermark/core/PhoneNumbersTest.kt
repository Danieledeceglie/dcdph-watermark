package it.dd.watermark.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneNumbersTest {
    @Test fun italianMobileFormats() {
        assertEquals("393331234567", PhoneNumbers.forWhatsApp("333 123 4567"))
        assertEquals("393331234567", PhoneNumbers.forWhatsApp("+39 333-123-4567"))
        assertEquals("393331234567", PhoneNumbers.forWhatsApp("0039 333 1234567"))
        assertEquals("390612345678", PhoneNumbers.forWhatsApp("06 1234 5678"))
    }

    @Test fun foreignNumbersKeepTheirPrefix() {
        assertEquals("4915112345678", PhoneNumbers.forWhatsApp("+49 151 12345678"))
    }

    @Test fun invalid() {
        assertNull(PhoneNumbers.forWhatsApp(""))
        assertNull(PhoneNumbers.forWhatsApp(null))
        assertNull(PhoneNumbers.forWhatsApp("12"))
    }
}
