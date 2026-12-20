package it.dd.watermark.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AdaptiveToneTest {
    private val black = 0xFF000000.toInt()
    private val white = 0xFFFFFFFF.toInt()
    private val sky = 0xFFD8E8F5.toInt()

    @Test fun luminance_extremes() {
        assertEquals(0f, AdaptiveTone.luminance(black), 1e-4f)
        assertEquals(1f, AdaptiveTone.luminance(white), 1e-4f)
    }

    @Test fun auto_isLightOnDark_andDarkOnBright() {
        assertEquals(AdaptiveTone.LIGHT_ARGB, AdaptiveTone.tint(LogoColor.AUTO, 0.15f))
        assertEquals(AdaptiveTone.DARK_ARGB, AdaptiveTone.tint(LogoColor.AUTO, AdaptiveTone.luminance(sky)))
        assertEquals(AdaptiveTone.LIGHT_ARGB, AdaptiveTone.tint(LogoColor.AUTO, null))
    }

    @Test fun fixedModes() {
        assertNull(AdaptiveTone.tint(LogoColor.ORIGINAL, 0.9f))
        assertEquals(AdaptiveTone.LIGHT_ARGB, AdaptiveTone.tint(LogoColor.LIGHT, 0.9f))
        assertEquals(AdaptiveTone.DARK_ARGB, AdaptiveTone.tint(LogoColor.DARK, 0.1f))
    }

    @Test fun mean_ignoresTransparentLogoPixels() {
        // Sfondo bianco ovunque tranne dove il logo è visibile (nero): conta solo il nero.
        val bg = intArrayOf(white, white, black, black)
        val alpha = intArrayOf(0, 5, 255, 255)
        assertEquals(0f, AdaptiveTone.meanUnderLogo(bg, alpha)!!, 1e-4f)
    }

    @Test fun mean_isNullForFullyTransparentLogo() {
        assertNull(AdaptiveTone.meanUnderLogo(intArrayOf(white), intArrayOf(0)))
    }
}
