package it.dd.watermark.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PatternGeometryTest {
    private fun cfg(density: Int, size: Float = 12f) =
        WatermarkConfig(placement = Placement.PATTERN, density = density, patternSizePercent = size)

    @Test fun deterministicForSameSeed() {
        val a = PatternGeometry.compute(6000, 4000, 900, 300, cfg(3), 42)
        val b = PatternGeometry.compute(6000, 4000, 900, 300, cfg(3), 42)
        assertEquals(a, b)
        assertNotEquals(a, PatternGeometry.compute(6000, 4000, 900, 300, cfg(3), 43))
    }

    @Test fun densityIncreasesCount() {
        val sparse = PatternGeometry.compute(6000, 4000, 900, 300, cfg(1), 1).size
        val dense = PatternGeometry.compute(6000, 4000, 900, 300, cfg(5), 1).size
        assertTrue("rado=$sparse fitto=$dense", dense > sparse * 2)
        assertTrue(sparse >= 4)
    }

    @Test fun stampsCoverImageAndRespectLimits() {
        val list = PatternGeometry.compute(4000, 6000, 800, 500, cfg(3), 7)
        assertTrue(list.all { it.cx >= -it.width && it.cx <= 4000 + it.width })
        assertTrue(list.all { kotlin.math.abs(it.rotation) <= PatternGeometry.MAX_ROTATION })
        // copertura: almeno un logo in ogni quarto della foto
        val quads = list.map { (if (it.cx < 2000) 0 else 1) + (if (it.cy < 3000) 0 else 2) }.toSet()
        assertEquals(setOf(0, 1, 2, 3), quads)
    }
}
