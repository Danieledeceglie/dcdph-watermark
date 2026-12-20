package it.dd.watermark.core

enum class LogoColor(val label: String) {
    AUTO("Automatico"), ORIGINAL("Originale"), LIGHT("Bianco"), DARK("Scuro")
}

/**
 * Colore dinamico: il logo diventa bianco sugli sfondi scuri e scuro sugli sfondi chiari.
 * La luminosità è misurata solo sui pixel di foto coperti dalle parti visibili del logo.
 */
object AdaptiveTone {
    const val LIGHT_ARGB = 0xFFFFFFFF.toInt()
    const val DARK_ARGB = 0xFF1C1C1C.toInt()
    /** Oltre questa luminosità media (0..1) lo sfondo è considerato chiaro. */
    const val THRESHOLD = 0.6f

    fun luminance(argb: Int): Float {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        return (0.2126f * r + 0.7152f * g + 0.0722f * b) / 255f
    }

    /** Media della luminosità dello sfondo, pesata con l'opacità del logo nello stesso punto. null se il logo è tutto trasparente. */
    fun meanUnderLogo(background: IntArray, logoAlpha: IntArray): Float? {
        require(background.size == logoAlpha.size)
        var sum = 0.0
        var weight = 0.0
        for (i in background.indices) {
            val a = logoAlpha[i]
            if (a < 16) continue
            sum += luminance(background[i]) * a
            weight += a
        }
        return if (weight == 0.0) null else (sum / weight).toFloat()
    }

    /** Colore con cui tingere il logo, oppure null per mantenere i colori originali. */
    fun tint(color: LogoColor, meanLuma: Float?): Int? = when (color) {
        LogoColor.ORIGINAL -> null
        LogoColor.LIGHT -> LIGHT_ARGB
        LogoColor.DARK -> DARK_ARGB
        LogoColor.AUTO -> if ((meanLuma ?: 0f) > THRESHOLD) DARK_ARGB else LIGHT_ARGB
    }
}
