package it.dd.watermark.core

/** Posizione del logo: hx/vy sono le frazioni orizzontale e verticale dello spazio libero (0 = inizio, 1 = fine). */
enum class Placement(val label: String) { SINGLE("Logo singolo"), PATTERN("Motivo casuale") }

enum class Anchor(val label: String, val hx: Float, val vy: Float) {
    TOP_LEFT("In alto a sinistra", 0f, 0f),
    TOP_CENTER("In alto al centro", 0.5f, 0f),
    TOP_RIGHT("In alto a destra", 1f, 0f),
    CENTER_LEFT("Al centro a sinistra", 0f, 0.5f),
    CENTER("Al centro", 0.5f, 0.5f),
    CENTER_RIGHT("Al centro a destra", 1f, 0.5f),
    BOTTOM_LEFT("In basso a sinistra", 0f, 1f),
    BOTTOM_CENTER("In basso al centro", 0.5f, 1f),
    BOTTOM_RIGHT("In basso a destra", 1f, 1f);
}

/**
 * @param sizePercent larghezza del logo in % del lato corto della foto (stessa resa in verticale e orizzontale)
 * @param opacity 0..1
 * @param marginPercent distanza dai bordi in % del lato corto
 */
data class WatermarkConfig(
    val anchor: Anchor = Anchor.BOTTOM_RIGHT,
    val sizePercent: Float = 20f,
    val opacity: Float = 0.85f,
    val marginPercent: Float = 3f,
    val color: LogoColor = LogoColor.AUTO,
    val placement: Placement = Placement.SINGLE,
    /** Modalità motivo: larghezza di ogni logo in % del lato corto. */
    val patternSizePercent: Float = 12f,
    /** Modalità motivo: 1 = rado … 5 = fitto. */
    val density: Int = 3,
) {
    companion object {
        const val MIN_SIZE = 3f
        const val MAX_SIZE = 80f
        const val MAX_MARGIN = 15f
    }
}
