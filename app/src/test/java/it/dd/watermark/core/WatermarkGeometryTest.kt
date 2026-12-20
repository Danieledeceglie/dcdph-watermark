package it.dd.watermark.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WatermarkGeometryTest {
    private val eps = 0.01f

    @Test fun bottomRight_landscape_usesShortSideAndMargin() {
        val r = WatermarkGeometry.compute(8160, 6144, 1000, 500, WatermarkConfig(Anchor.BOTTOM_RIGHT, 20f, 1f, 3f))
        val margin = 6144 * 0.03f
        assertEquals(6144 * 0.20f, r.width, eps)
        assertEquals(r.width / 2, r.height, eps)
        assertEquals(8160 - margin, r.right, eps)
        assertEquals(6144 - margin, r.bottom, eps)
    }

    @Test fun sameRelativeSize_inPortraitAndLandscape() {
        val cfg = WatermarkConfig(Anchor.TOP_LEFT, 15f, 1f, 2f)
        val land = WatermarkGeometry.compute(6000, 4000, 300, 300, cfg)
        val port = WatermarkGeometry.compute(4000, 6000, 300, 300, cfg)
        assertEquals(land.width, port.width, eps)
        assertEquals(80f, land.left, eps)
        assertEquals(80f, land.top, eps)
    }

    @Test fun center_isCentered() {
        val r = WatermarkGeometry.compute(1000, 800, 200, 100, WatermarkConfig(Anchor.CENTER, 50f, 1f, 5f))
        assertEquals(500f, r.left + r.width / 2, eps)
        assertEquals(400f, r.top + r.height / 2, eps)
    }

    @Test fun tallLogo_isClampedInsideImage() {
        val r = WatermarkGeometry.compute(1000, 500, 100, 1000, WatermarkConfig(Anchor.BOTTOM_LEFT, 80f, 1f, 10f))
        assertTrue(r.top >= 50f - eps)
        assertTrue(r.bottom <= 450f + eps)
        assertEquals(r.width * 10, r.height, 0.1f)
    }

    @Test fun outOfRangeValues_areCoerced() {
        val r = WatermarkGeometry.compute(1000, 1000, 100, 100, WatermarkConfig(Anchor.TOP_LEFT, 500f, 1f, -5f))
        assertEquals(0f, r.left, eps)
        assertEquals(WatermarkConfig.MAX_SIZE * 10f, r.width, eps)
    }

    @Test(expected = IllegalArgumentException::class)
    fun invalidImage_throws() {
        WatermarkGeometry.compute(0, 100, 10, 10, WatermarkConfig())
    }
}
