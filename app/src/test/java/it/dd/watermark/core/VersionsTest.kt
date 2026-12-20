package it.dd.watermark.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionsTest {
    @Test fun newer() {
        assertTrue(Versions.isNewer("v0.3.0", "0.2.0"))
        assertTrue(Versions.isNewer("0.10.0", "0.9.9"))
        assertTrue(Versions.isNewer("1.0", "0.99.99"))
        assertTrue(Versions.isNewer("0.3.1", "0.3"))
    }

    @Test fun notNewer() {
        assertFalse(Versions.isNewer("0.3.0", "0.3.0"))
        assertFalse(Versions.isNewer("v0.2.9", "0.3.0"))
        assertFalse(Versions.isNewer("garbage", "0.1.0"))
    }
}
